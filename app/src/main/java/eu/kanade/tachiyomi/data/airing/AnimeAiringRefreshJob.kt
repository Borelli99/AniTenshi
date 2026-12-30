package eu.kanade.tachiyomi.data.airing

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import eu.kanade.domain.items.episode.interactor.FindAnilistAnime
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.util.AniListAiring
import eu.kanade.tachiyomi.util.AniListAiringApi
import eu.kanade.tachiyomi.util.isDubTitle
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import logcat.LogPriority
import mihon.app.di.appGraph
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.model.Anime
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/**
 * AniTenshi: keeps the next episode (number and air time, from AniList) of every library anime still airing, so the
 * "Upcoming" calendar has real dates without opening each anime. Before, the date was only fetched on the anime's
 * page. Runs every 12 hours, after a library update and when the calendar opens with old dates; then it plans the
 * check of the sources after the episodes air (see [AnimeReleaseCheckJob]).
 *
 * The AniList entry comes from Tracking (AniList, or MyAnimeList: 50 anime per request either way) or, for anime that
 * aren't linked, from the search by title used by the anime page (one at a time). Dubs are left out, as on the page:
 * they air on their own schedule.
 */
class AnimeAiringRefreshJob(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val graph = applicationContext.appGraph
        val preferences = graph.trackPreferences
        if (!preferences.showNextEpisodeAiringTime.get()) return Result.success()

        try {
            refresh()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "AniTenshi: next episode dates of the library" }
        }
        AnimeReleaseCheckJob.schedule(applicationContext)
        return Result.success()
    }

    private suspend fun refresh() {
        val graph = applicationContext.appGraph
        val preferences = graph.trackPreferences
        val library = graph.getLibraryAnime.await()
            .distinctBy { it.anime.id }
            .map { it.anime }
            .filter { it.status.toInt() !in FINISHED && !isDubTitle(it.title) && !isDubTitle(it.ogTitle) }
        if (library.isEmpty()) return

        val tracks = graph.getAnimeTracks.await(library.map { it.id })
        val aniListId = graph.trackerManager.aniList.id
        val malId = graph.trackerManager.myAnimeList.id
        val byAnilist = mutableMapOf<Long, MutableList<Anime>>()
        val byMal = mutableMapOf<Long, MutableList<Anime>>()
        val untracked = mutableListOf<Anime>()
        library.forEach { anime ->
            val animeTracks = tracks[anime.id].orEmpty()
            val aniList = animeTracks.firstOrNull { it.trackerId == aniListId && it.remoteId > 0 }
            val mal = animeTracks.firstOrNull { it.trackerId == malId && it.remoteId > 0 }
            when {
                aniList != null -> byAnilist.getOrPut(aniList.remoteId) { mutableListOf() }.add(anime)
                mal != null -> byMal.getOrPut(mal.remoteId) { mutableListOf() }.add(anime)
                else -> untracked.add(anime)
            }
        }
        // AniTenshi: what the search by title finds is also kept, so "Upcoming" doesn't show those anime again
        // among the seasonal ones
        val titleLinks = mutableMapOf<Long, Long>()
        if (preferences.anitenshiTitleSearch.get()) {
            val findAnilistAnime = FindAnilistAnime(graph.getEpisodesByAnimeId)
            untracked.forEachIndexed { index, anime ->
                if (index > 0) delay(TITLE_SEARCH_GAP)
                findAnilistAnime.await(anime)?.id?.let {
                    titleLinks[anime.id] = it
                    byAnilist.getOrPut(it) { mutableListOf() }.add(anime)
                }
            }
        }
        AniListLinks.saveTitleLinks(preferences, titleLinks)

        val api = AniListAiringApi()
        val found = mutableMapOf<Anime, AniListAiring>()
        if (byAnilist.isNotEmpty()) {
            api.byAnilistIds(byAnilist.keys)?.forEach { (id, airing) -> byAnilist[id]?.forEach { found[it] = airing } }
        }
        if (byMal.isNotEmpty()) {
            api.byMalIds(byMal.keys)?.forEach { (id, airing) -> byMal[id]?.forEach { found[it] = airing } }
        }
        found.forEach { (anime, info) ->
            val airing = info.next ?: AniListAiringApi.NO_NEXT_EPISODE
            if (anime.nextEpisodeToAir to anime.nextEpisodeAiringAt == airing) return@forEach
            AnimeAirings.rememberAired(preferences, anime, airing)
            graph.setAnimeViewerFlags.awaitSetNextEpisodeAiring(anime.id, airing)
        }
        // AniTenshi: the ones AniList says are over get no guessed day. What it didn't answer about stays as it was
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val over = found.filter { (anime, info) ->
            info.next == null && info.isOver(graph.getEpisodesByAnimeId.await(anime.id), today, zone)
        }
        val answered = found.keys.mapTo(HashSet()) { it.id }
        val kept = AnimeAirings.readOver(preferences).filter { id -> id !in answered && library.any { it.id == id } }
        AnimeAirings.saveOver(preferences, over.keys.mapTo(HashSet(kept)) { it.id })
        preferences.anitenshiAiringRefreshedAt.set(System.currentTimeMillis())
    }

    companion object {
        private const val WORK_NAME_AUTO = "AnimeAiringRefresh-auto"
        private const val WORK_NAME_NOW = "AnimeAiringRefresh-now"

        private val FINISHED = setOf(SAnime.COMPLETED, SAnime.PUBLISHING_FINISHED, SAnime.CANCELLED)
        private val TITLE_SEARCH_GAP = 1.seconds
        private val STALE_AFTER = 6.hours

        private val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        /** Every 12 hours, while the app is installed. */
        fun setupTask(context: Context) {
            val request = PeriodicWorkRequestBuilder<AnimeAiringRefreshJob>(12, TimeUnit.HOURS, 1, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            context.workManager.enqueueUniquePeriodicWork(WORK_NAME_AUTO, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Now (once there is a network), unless it's already waiting to run. */
        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<AnimeAiringRefreshJob>()
                .setConstraints(constraints)
                .build()
            context.workManager.enqueueUniqueWork(WORK_NAME_NOW, ExistingWorkPolicy.KEEP, request)
        }

        /** Now if the dates are older than a few hours (the calendar opened), or don't say what is over yet. */
        fun runIfStale(context: Context) {
            val preferences = context.appGraph.trackPreferences
            val age = System.currentTimeMillis() - preferences.anitenshiAiringRefreshedAt.get()
            if (age > STALE_AFTER.inWholeMilliseconds || !preferences.anitenshiOverAnime.isSet()) runNow(context)
        }
    }
}
