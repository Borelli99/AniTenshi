package eu.kanade.tachiyomi.data.download.anime

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.lifecycle.asFlow
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.activeNetworkState
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import mihon.app.di.AppGraph
import mihon.core.metro.metroGraph
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.i18n.R
import kotlin.time.Duration.Companion.seconds

/**
 * This worker is used to manage the downloader. The system can decide to stop the worker, in
 * which case the downloader is also stopped. It's also stopped while there's no network available.
 */
class AnimeDownloadJob(context: Context, workerParams: WorkerParameters) : CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject private lateinit var downloadManager: AnimeDownloadManager

    @Inject private lateinit var downloadPreferences: DownloadPreferences

    init {
        graph.inject(this)
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val notification = applicationContext.notificationBuilder(Notifications.CHANNEL_DOWNLOADER_PROGRESS) {
            setContentTitle(applicationContext.getString(R.string.download_notifier_downloader_title))
            setSmallIcon(android.R.drawable.stat_sys_download)
        }.build()
        return ForegroundInfo(
            Notifications.ID_DOWNLOAD_EPISODE_PROGRESS,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    override suspend fun doWork(): Result {
        // After the app is updated or killed, WorkManager runs this job again before the queue is
        // restored. Starting with the queue still empty would end the job and leave it paused.
        downloadManager.awaitQueueRestored()

        // AniTenshi: this job may be the one queued to wait for the network (see startWhenOnline).
        val waitedForNetwork = inputData.getBoolean(KEY_WAITED_FOR_NETWORK, false)

        var stopIssue = networkIssue()
        if (stopIssue != null) {
            downloadManager.stopForNetwork(noWifi = stopIssue == NetworkIssue.NO_WIFI)
            // Waited for the network and it's still not right (e.g. an unmetered network that isn't
            // Wi-Fi): stop here instead of queueing again, which would start this job again at once.
            if (!waitedForNetwork) startWhenOnline(applicationContext, stopIssue == NetworkIssue.NO_WIFI)
            return Result.success()
        }

        if (!downloadManager.downloaderStart()) return Result.failure()

        // AniTenshi: the anime job used to stay alive after the network went away (its network
        // listener never ended), so the queue kept showing "Downloading" while nothing ran. It now
        // works like the manga job: it checks the network every second and ends with the downloader.
        try {
            setForegroundSafely()

            var offlineSince = 0L
            while (stopIssue == null && downloadManager.isRunning && !isStopped) {
                delay(1.seconds)
                val issue = networkIssue()
                when {
                    issue == null -> if (offlineSince != 0L) {
                        offlineSince = 0L
                        downloadManager.setWaitingForNetwork(false)
                    }
                    // A short drop (Wi-Fi off and on again, a tunnel) is waited out: the download relay
                    // keeps trying meanwhile, so the episode goes on from where it was. The queue and
                    // the notification say it's waiting for the network.
                    issue == NetworkIssue.OFFLINE -> {
                        val now = System.currentTimeMillis()
                        if (offlineSince == 0L) {
                            offlineSince = now
                            downloadManager.setWaitingForNetwork(true)
                        }
                        if (now - offlineSince >= OFFLINE_GRACE_MILLIS) stopIssue = issue
                    }
                    // Wi-Fi only and now on mobile data: stop right away.
                    else -> stopIssue = issue
                }
            }
        } finally {
            if (downloadManager.isRunning) {
                val issue = stopIssue
                when {
                    issue != null -> downloadManager.stopForNetwork(noWifi = issue == NetworkIssue.NO_WIFI)
                    isStopped -> downloadManager.downloaderStop()
                }
            }
            downloadManager.setWaitingForNetwork(false)
        }

        // AniTenshi: the queue starts again by itself once the network is back.
        stopIssue?.let { startWhenOnline(applicationContext, it == NetworkIssue.NO_WIFI) }

        return Result.success()
    }

    private enum class NetworkIssue { OFFLINE, NO_WIFI }

    private fun networkIssue(): NetworkIssue? {
        val state = applicationContext.activeNetworkState()
        return when {
            !state.isOnline -> NetworkIssue.OFFLINE
            downloadPreferences.downloadOnlyOverWifi.get() && !state.isWifi -> NetworkIssue.NO_WIFI
            else -> null
        }
    }

    companion object {
        private const val TAG = "AnimeDownloader"
        private const val KEY_WAITED_FOR_NETWORK = "waited_for_network"

        // How long the network may be gone before the queue stops (and starts again when it's back).
        private const val OFFLINE_GRACE_MILLIS = 2 * 60 * 1000L

        fun start(context: Context) {
            val request = OneTimeWorkRequestBuilder<AnimeDownloadJob>()
                .addTag(TAG)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(TAG, ExistingWorkPolicy.REPLACE, request)
        }

        /**
         * AniTenshi: queues this job to run again as soon as there is a network (Wi-Fi, i.e. an
         * unmetered one, when downloads are Wi-Fi only). Pausing or clearing the queue cancels it.
         */
        private fun startWhenOnline(context: Context, requireWifi: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (requireWifi) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<AnimeDownloadJob>()
                .addTag(TAG)
                .setConstraints(constraints)
                .setInputData(workDataOf(KEY_WAITED_FOR_NETWORK to true))
                .build()
            // Appended after this (running) job, it waits for the network once this one has ended.
            WorkManager.getInstance(context)
                .enqueueUniqueWork(TAG, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        fun stop(context: Context) {
            WorkManager.getInstance(context)
                .cancelUniqueWork(TAG)
        }

        fun isRunning(context: Context): Boolean {
            return WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(TAG)
                .get()
                .let { list -> list.count { it.state == WorkInfo.State.RUNNING } == 1 }
        }

        fun isRunningFlow(context: Context): Flow<Boolean> {
            return WorkManager.getInstance(context)
                .getWorkInfosForUniqueWorkLiveData(TAG)
                .asFlow()
                .map { list -> list.count { it.state == WorkInfo.State.RUNNING } == 1 }
        }
    }
}
