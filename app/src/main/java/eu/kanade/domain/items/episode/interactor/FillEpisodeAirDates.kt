package eu.kanade.domain.items.episode.interactor

import dev.zacsweers.metro.Inject
import eu.kanade.domain.items.dateSentForAll
import eu.kanade.domain.items.isUnknownUploadDate
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.util.EpisodeAirDatesApi
import eu.kanade.tachiyomi.util.isDubTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks

/**
 * AniTenshi: gives the episodes whose extension sends no release date their original (Japanese) air date,
 * from AniList / MyAnimeList. The anime's entry there is the one linked in Tracking, or else the one found
 * by its title (only when it clearly matches). Read-only public data: no login, nothing added to any list.
 * Episodes with a date of their own from the extension, or a date set by the user, are never touched.
 */
@Inject
class FillEpisodeAirDates(
    private val getAnime: GetAnime,
    private val findAnilistAnime: FindAnilistAnime,
    private val getEpisodesByAnimeId: GetEpisodesByAnimeId,
    private val getAnimeTracks: GetAnimeTracks,
    private val updateEpisode: UpdateEpisode,
    private val trackPreferences: TrackPreferences,
) {

    suspend fun await(animeId: Long) = withIOContext {
        mutex.withLock {
            try {
                fill(animeId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "AniTenshi: air dates for anime $animeId" }
            }
        }
    }

    private suspend fun fill(animeId: Long) {
        val episodes = removeSharedDate(getEpisodesByAnimeId.await(animeId))
        if (!trackPreferences.anitenshiEpisodeAirDates.get()) return
        val anime = getAnime.await(animeId) ?: return
        // The newest one's date goes with the others when the source gave it to all of them (they have 0 then): one
        // calendar for the whole list, not the day a site added an old series. A dub has only that date of its own
        val newest = episodes.minByOrNull { it.sourceOrder }
            ?.takeIf { episodes.any { episode -> episode.dateUpload == 0L } && !isDubTitle(anime.title) }
        val missing = episodes.filter {
            it.dateUploadOverride <= 0L && it.wholeEpisodeNumber() != null &&
                (it.id == newest?.id || isUnknownUploadDate(it.dateUpload, it.dateFetch))
        }
        if (missing.none { it.id != newest?.id }) return

        val tracks = getAnimeTracks.await(animeId)
        var anilistId = tracks.firstOrNull { it.trackerId == TrackerManager.ANILIST }?.remoteId?.takeIf { it > 0 }
        var malId = tracks.firstOrNull { it.trackerId == MYANIMELIST_TRACKER_ID }?.remoteId?.takeIf { it > 0 }

        if (anilistId == null && malId == null) {
            // Not linked in Tracking: the AniList entry found by the anime's titles
            if (!trackPreferences.anitenshiTitleSearch.get()) return
            val match = findAnilistAnime.await(anime) ?: return
            anilistId = match.id
            malId = match.malId
        }

        // Ask the sites once per app session for the same episodes and entry
        val key = "$animeId|$anilistId|$malId|${missing.map { it.id }.sorted().hashCode()}"
        val dates = loaded[key] ?: run {
            val result = api.load(
                anilistId = anilistId,
                malId = malId,
                newestEpisode = episodes.maxOfOrNull { it.wholeEpisodeNumber() ?: 0 } ?: 0,
            )
            // Without any because a site was busy or offline: try again the next time the anime is opened
            if (result.dates.isNotEmpty() || result.complete) loaded[key] = result.dates
            result.dates
        }

        val updates = missing.mapNotNull { episode ->
            dates[episode.wholeEpisodeNumber()]?.let { EpisodeUpdate(id = episode.id, dateUpload = it) }
        }
        if (updates.isNotEmpty()) updateEpisode.awaitAll(updates)
    }

    /**
     * Takes the last episode's date away from the others, when all of [episodes] have it: the source gives them only
     * that one (see [dateSentForAll]) and it was stored so before the refresh told them apart.
     */
    private suspend fun removeSharedDate(episodes: List<Episode>): List<Episode> {
        val listed = episodes.sortedBy { it.sourceOrder }
        if (dateSentForAll(listed.map { it.dateUpload }, System.currentTimeMillis()) == 0L) return episodes
        val older = listed.drop(1)
        updateEpisode.awaitAll(older.map { EpisodeUpdate(id = it.id, dateUpload = 0L) })
        return listed.take(1) + older.map { it.copy(dateUpload = 0L) }
    }

    companion object {
        /** MyAnimeList's id in [TrackerManager] (`MyAnimeList(1L)`). */
        private const val MYANIMELIST_TRACKER_ID = 1L

        private val api = EpisodeAirDatesApi()
        private val mutex = Mutex()

        /** The dates already asked for: a refresh running meanwhile can take them off the episodes again. */
        private val loaded = mutableMapOf<String, Map<Int, Long>>()
    }
}
