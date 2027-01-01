package eu.kanade.tachiyomi.data.airing

import androidx.compose.runtime.Immutable
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.items.episode.interactor.wholeEpisodeNumber
import eu.kanade.domain.track.service.TrackPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import mihon.domain.upcoming.anime.interactor.GetUpcomingAnime
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import java.time.ZoneId
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * AniTenshi: one episode in the "Upcoming" calendar or in the "Airing today" row of Home.
 *
 * @param episode the episode number, as AniList counts it.
 * @param airingAt when it airs or aired (ms since the epoch).
 * @param isEstimate true for a day guessed from how often the source updates (no AniList date): no time then.
 * @param episodeId for [State.AVAILABLE], the episode to play.
 * @param categories the library categories of the anime, for the calendar's filter.
 */
@Immutable
data class AiringEntry(
    val anime: Anime,
    val episode: Int?,
    val airingAt: Long,
    val isEstimate: Boolean,
    val state: State,
    val episodeId: Long? = null,
    val sourceName: String? = null,
    val categories: Set<Long> = emptySet(),
) {
    enum class State {
        /** Not out yet. */
        UPCOMING,

        /** Out, but not on its source yet: the source is checked for it (see AnimeReleaseCheckJob). */
        WAITING,

        /** Out and on its source: it can be watched. */
        AVAILABLE,
    }

    val date: LocalDate
        get() = Instant.fromEpochMilliseconds(airingAt).toLocalDateTime(TimeZone.currentSystemDefault()).date
}

/** AniTenshi: an episode that aired lately, kept after AniList moved on to the next one (see [AnimeAirings]). */
@Serializable
data class RecentAiring(
    val animeId: Long,
    val episode: Int,
    /** Seconds since the epoch, as AniList gives it. */
    val airingAt: Long,
)

/**
 * AniTenshi: the real next episodes of the library (from AniList, see AnimeAiringRefreshJob) and the ones that aired
 * lately, with whether they are on their source yet.
 *
 * AniList only gives the next episode: once one airs it moves on to the following one. So the episode that just
 * aired is kept for a while in [TrackPreferences.anitenshiRecentAirings] ([rememberAired]), long enough for the
 * calendar to say "aired at 17:30" and for the source to be checked for it.
 */
@Inject
@SingleIn(AppScope::class)
class AnimeAirings(
    private val getLibraryAnime: GetLibraryAnime,
    private val getUpcomingAnime: GetUpcomingAnime,
    private val getEpisodesByAnimeId: GetEpisodesByAnimeId,
    private val sourceManager: AnimeSourceManager,
    private val trackPreferences: TrackPreferences,
) {

    /** [entries] of the library, again when the library, its episodes or the recent airings change. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun subscribe(): Flow<List<AiringEntry>> = combine(
        getLibraryAnime.subscribe(),
        trackPreferences.anitenshiRecentAirings.changes(),
        ticker(),
    ) { library, _, _ -> library }
        .mapLatest { entries(it) }

    /**
     * The day guessed from the usual pace of the episodes, for the library anime of the category filter that may still
     * have episodes coming ([expectedEpisodeAt]). For the ones without an AniList date only: the others are in
     * [subscribe], and whoever shows both leaves them out of these. None while the estimated dates are turned off.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun subscribeEstimates(
        excludedCategories: List<Long>,
        includedCategories: List<Long>,
    ): Flow<List<AiringEntry>> = trackPreferences.anitenshiEstimatedDates.changes()
        .distinctUntilChanged()
        .flatMapLatest { shown ->
            if (shown) estimates(excludedCategories, includedCategories) else flowOf(emptyList())
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun estimates(
        excludedCategories: List<Long>,
        includedCategories: List<Long>,
    ): Flow<List<AiringEntry>> = combine(
        getUpcomingAnime.subscribe(excludedCategories, includedCategories),
        trackPreferences.anitenshiOverAnime.changes(),
    ) { expected, _ -> expected }
        .mapLatest { expected ->
            val over = readOver(trackPreferences)
            val zone = ZoneId.systemDefault()
            val today = java.time.LocalDate.now(zone)
            expected.mapNotNull { anime ->
                if (anime.id in over) return@mapNotNull null
                val at = expectedEpisodeAt(anime, getEpisodesByAnimeId.await(anime.id), today, zone)
                at?.let { AiringEntry(anime, null, it, isEstimate = true, state = AiringEntry.State.UPCOMING) }
            }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    /**
     * The episodes of [library] that have an AniList date: the ones still to come, the ones that aired today and the
     * ones that aired within the check window and aren't on their source yet. Sorted by time.
     */
    suspend fun entries(library: List<LibraryAnime>): List<AiringEntry> = withIOContext {
        val now = System.currentTimeMillis()
        val startOfToday = startOfToday()
        val window = checkWindow()
        val recent = readRecent(trackPreferences).groupBy { it.animeId }
        library.groupBy { it.anime.id }.flatMap { (animeId, rows) ->
            val anime = rows.first().anime
            val airings = buildList {
                recent[animeId].orEmpty().forEach { add(it.episode to it.airingAt * 1000) }
                if (anime.nextEpisodeAiringAt > 0) add(anime.nextEpisodeToAir to anime.nextEpisodeAiringAt * 1000)
            }
                .distinct()
                .filter { (_, at) -> at > now || at >= startOfToday || now - at <= window }
            if (airings.isEmpty()) return@flatMap emptyList()

            val categories = rows.mapTo(HashSet()) { it.category }
            val episodes = if (airings.any { (_, at) -> at <= now }) getEpisodesByAnimeId.await(animeId) else emptyList()
            airings.mapNotNull { (number, at) ->
                if (at > now) {
                    return@mapNotNull AiringEntry(anime, number, at, false, AiringEntry.State.UPCOMING, categories = categories)
                }
                val found = episodes.foundFor(number, at)
                when {
                    found != null -> AiringEntry(
                        anime = anime,
                        episode = number,
                        airingAt = at,
                        isEstimate = false,
                        state = AiringEntry.State.AVAILABLE,
                        episodeId = found.id,
                        sourceName = sourceManager.getOrStub(anime.source).name,
                        categories = categories,
                    )
                    // Out of the check window and still not there: the source may number it differently
                    at < startOfToday -> null
                    else -> AiringEntry(anime, number, at, false, AiringEntry.State.WAITING, categories = categories)
                }
            }
        }
            .sortedBy { it.airingAt }
    }

    /** The library anime with an episode out within the check window and not on their source yet. */
    suspend fun pendingChecks(): List<Long> {
        val now = System.currentTimeMillis()
        val window = checkWindow()
        return entries(getLibraryAnime.await())
            .filter { it.state == AiringEntry.State.WAITING && now - it.airingAt <= window }
            .map { it.anime.id }
            .distinct()
    }

    /**
     * When the sources should be checked next (ms since the epoch): soon while an episode that aired isn't there yet,
     * otherwise a little after the next episode airs. Null when nothing is coming.
     */
    suspend fun nextCheckAt(): Long? {
        val now = System.currentTimeMillis()
        val entries = entries(getLibraryAnime.await())
        if (entries.any { it.state == AiringEntry.State.WAITING && now - it.airingAt <= checkWindow() }) {
            return now + CHECK_INTERVAL.inWholeMilliseconds
        }
        return entries
            .filter { it.state == AiringEntry.State.UPCOMING && it.airingAt - now <= LOOK_AHEAD.inWholeMilliseconds }
            .minOfOrNull { it.airingAt }
            ?.plus(FIRST_CHECK_DELAY.inWholeMilliseconds)
    }

    private fun checkWindow(): Long =
        trackPreferences.anitenshiReleaseCheckHours.get().coerceIn(1, MAX_WINDOW_HOURS).hours.inWholeMilliseconds

    /**
     * The episode that came out for [number], aired at [airedAt] (ms): one with that number added around then or
     * later, else the newest one added after it aired (a source may count episodes differently from AniList).
     */
    private fun List<Episode>.foundFor(number: Int, airedAt: Long): Episode? {
        val byNumber = firstOrNull { it.wholeEpisodeNumber() == number && it.dateFetch >= airedAt - NUMBER_MARGIN }
        return byNumber ?: filter { it.dateFetch >= airedAt }.maxByOrNull { it.dateFetch }
    }

    /** Emits now and then every few minutes, so "airs in 3 h" turns into "aired" without anything else changing. */
    private fun ticker(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(TICK)
        }
    }

    companion object {
        private val CHECK_INTERVAL = 30.minutes
        private val FIRST_CHECK_DELAY = 20.minutes
        private val LOOK_AHEAD = (8 * 24).hours
        private val TICK = 5.minutes
        private const val NUMBER_MARGIN = 24 * 60 * 60 * 1000L
        private const val MAX_WINDOW_HOURS = 24
        private val json = Json { ignoreUnknownKeys = true }

        fun readRecent(preferences: TrackPreferences): List<RecentAiring> {
            val raw = preferences.anitenshiRecentAirings.get()
            if (raw.isBlank()) return emptyList()
            return try {
                json.decodeFromString<List<RecentAiring>>(raw)
            } catch (e: Exception) {
                emptyList()
            }
        }

        /** The library anime with nothing more coming, says AniList. */
        fun readOver(preferences: TrackPreferences): Set<Long> {
            val raw = preferences.anitenshiOverAnime.get()
            if (raw.isBlank()) return emptySet()
            return try {
                json.decodeFromString<Set<Long>>(raw)
            } catch (e: Exception) {
                emptySet()
            }
        }

        fun saveOver(preferences: TrackPreferences, animeIds: Set<Long>) {
            preferences.anitenshiOverAnime.set(json.encodeToString(animeIds))
        }

        /**
         * Before [anime]'s next episode is replaced by [next]: keeps the current one as a recent airing if it has
         * aired (within a day), so it's still shown and looked for after AniList moved on.
         */
        fun rememberAired(preferences: TrackPreferences, anime: Anime, next: Pair<Int, Long>) {
            val oldAt = anime.nextEpisodeAiringAt
            val nowSec = System.currentTimeMillis() / 1000
            val keepSec = MAX_WINDOW_HOURS * 60 * 60L
            if (oldAt <= 0 || oldAt > nowSec || nowSec - oldAt > keepSec) return
            if (anime.nextEpisodeToAir to oldAt == next) return
            val kept = readRecent(preferences).filter { nowSec - it.airingAt <= keepSec }
            val aired = RecentAiring(anime.id, anime.nextEpisodeToAir, oldAt)
            if (aired in kept) return
            preferences.anitenshiRecentAirings.set(json.encodeToString(kept + aired))
        }

        private fun startOfToday(): Long {
            val zone = java.time.ZoneId.systemDefault()
            return java.time.LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        }
    }
}
