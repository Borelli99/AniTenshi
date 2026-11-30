package eu.kanade.tachiyomi.data.airing

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import eu.kanade.tachiyomi.data.library.anime.AnimeLibraryUpdateJob
import eu.kanade.tachiyomi.util.system.workManager
import mihon.app.di.appGraph
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes

/**
 * AniTenshi: once an episode has aired (AniList time), its anime is updated now and then for a few hours (the
 * setting "For how long"), until the episode is on its source. The update is the usual one, limited to those anime,
 * so the usual "New episodes found" notification (and the automatic download, if set) comes as soon as it's there,
 * not at the next library update. Off with the setting "Look for new episodes when they air".
 *
 * Only one run is planned at a time: soon while something aired and isn't there yet, otherwise a little after the
 * next episode airs.
 */
class AnimeReleaseCheckJob(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val graph = applicationContext.appGraph
        if (!graph.trackPreferences.anitenshiReleaseCheck.get()) return Result.success()

        val animeIds = graph.animeAirings.pendingChecks()
        if (animeIds.isNotEmpty()) AnimeLibraryUpdateJob.startNow(applicationContext, animeIds = animeIds)
        // This run is still going: the next one is queued after it
        schedule(applicationContext, fromCheck = true)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "AnimeReleaseCheck"
        private val MIN_DELAY = 1.minutes

        /** Plans the next check of the sources, or drops it when there is nothing to check for. */
        suspend fun schedule(context: Context, fromCheck: Boolean = false) {
            val graph = context.appGraph
            val nextAt = if (graph.trackPreferences.anitenshiReleaseCheck.get()) graph.animeAirings.nextCheckAt() else null
            if (nextAt == null) {
                if (!fromCheck) context.workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val delay = (nextAt - System.currentTimeMillis()).coerceAtLeast(MIN_DELAY.inWholeMilliseconds)
            val request = OneTimeWorkRequestBuilder<AnimeReleaseCheckJob>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            context.workManager.enqueueUniqueWork(
                WORK_NAME,
                // Replacing the run that's going would stop it: from inside, the next one waits for it to end
                if (fromCheck) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
