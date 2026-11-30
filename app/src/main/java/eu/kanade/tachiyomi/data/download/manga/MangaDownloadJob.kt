package eu.kanade.tachiyomi.data.download.manga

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
import eu.kanade.tachiyomi.data.download.DownloadNetworkIssue
import eu.kanade.tachiyomi.data.download.DownloadTransferJobs
import eu.kanade.tachiyomi.data.download.downloadNetworkIssue
import eu.kanade.tachiyomi.data.download.runUntilDone
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import mihon.app.di.AppGraph
import mihon.app.di.appGraph
import mihon.core.metro.metroGraph
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.i18n.R

/**
 * This worker owns the lifecycle of the downloader: it starts the downloader and stops it when the
 * worker is stopped by the system or there's no suitable network available.
 */
class MangaDownloadJob(context: Context, workerParams: WorkerParameters) : CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject private lateinit var downloader: MangaDownloader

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
            Notifications.ID_DOWNLOAD_CHAPTER_PROGRESS,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    override suspend fun doWork(): Result {
        // AniTenshi: the queue runs as in DownloadTransferJobService (see DownloadQueueRunner)
        val control = downloader.queueControl

        // After the app is updated or killed, WorkManager runs this job again before the queue is
        // restored. Starting with the queue still empty would end the job and leave it paused.
        control.awaitQueueRestored()

        // AniTenshi: works like the anime job. A lost connection no longer fails the chapters and stops the
        // queue for good: it's waited out for 2 minutes (the pages wait for it), then the queue stops and
        // starts again by itself when the network is back, going on from the pages already saved.
        // This job may be the one queued to wait for the network (see startWhenOnline).
        val waitedForNetwork = inputData.getBoolean(KEY_WAITED_FOR_NETWORK, false)

        val issue = applicationContext.downloadNetworkIssue(downloadPreferences)
        if (issue != null) {
            control.stopForNetwork(noWifi = issue == DownloadNetworkIssue.NO_WIFI)
            // Waited for the network and it's still not right (e.g. an unmetered network that isn't
            // Wi-Fi): stop here instead of queueing again, which would start this job again at once.
            if (!waitedForNetwork) startWhenOnline(applicationContext, issue == DownloadNetworkIssue.NO_WIFI)
            return Result.success()
        }

        // AniTenshi: a run that starts by itself (the network is back, or WorkManager runs the job again after
        // the app was closed or updated) usually has the app in the background, where Android 12+ may refuse
        // the foreground service. Without it the system stops the job after about 10 minutes: the queue waits
        // for a tap on its notification instead. Nothing changes when the service is allowed (e.g. battery
        // optimization turned off for the app).
        val startedByItself = waitedForNetwork || runAttemptCount > 0
        if (startedByItself && !setForegroundSafely()) {
            return if (control.waitForUser(networkBack = waitedForNetwork)) Result.success() else Result.failure()
        }

        if (!control.start()) return Result.failure()

        val stopIssue = control.runUntilDone(applicationContext, downloadPreferences, isStopped = { isStopped }) {
            if (!startedByItself) setForegroundSafely()
        }

        // AniTenshi: the queue starts again by itself once the network is back.
        stopIssue?.let { startWhenOnline(applicationContext, it == DownloadNetworkIssue.NO_WIFI) }

        return Result.success()
    }

    companion object {
        private const val TAG = "MangaDownloader"
        private const val KEY_WAITED_FOR_NETWORK = "waited_for_network"

        fun start(context: Context) {
            // AniTenshi: from Android 14, a user-initiated data transfer job when Android allows it (the app
            // is in front of the user): it keeps going in the background and Android starts it again by
            // itself when the network is back, even with the app closed. Otherwise WorkManager, as before.
            val requireWifi = context.appGraph.downloadPreferences.downloadOnlyOverWifi.get()
            if (DownloadTransferJobs.schedule(context, DownloadTransferJobs.Kind.MANGA, requireWifi)) {
                WorkManager.getInstance(context).cancelUniqueWork(TAG)
                return
            }
            // Android already has the job (e.g. "Resume" from the notification while the network is still
            // away): it starts the queue when it can.
            if (DownloadTransferJobs.isScheduled(context, DownloadTransferJobs.Kind.MANGA)) return
            // Only one of the two runs the queue.
            DownloadTransferJobs.cancel(context, DownloadTransferJobs.Kind.MANGA)

            val request = OneTimeWorkRequestBuilder<MangaDownloadJob>()
                .addTag(TAG)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(TAG, ExistingWorkPolicy.REPLACE, request)
        }

        /**
         * AniTenshi: queues this job to run again as soon as there is a network (Wi-Fi, i.e. an
         * unmetered one, when downloads are Wi-Fi only). Pausing or clearing the queue cancels it.
         */
        internal fun startWhenOnline(context: Context, requireWifi: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (requireWifi) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<MangaDownloadJob>()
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
            // AniTenshi: and the user-initiated job, running or waiting for the network
            DownloadTransferJobs.cancel(context, DownloadTransferJobs.Kind.MANGA)
        }

        fun isRunning(context: Context): Boolean {
            // AniTenshi: or the user-initiated job runs the queue
            if (DownloadTransferJobs.isRunning(DownloadTransferJobs.Kind.MANGA)) return true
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
                // AniTenshi: or the user-initiated job runs the queue
                .combine(DownloadTransferJobs.runningFlow(DownloadTransferJobs.Kind.MANGA)) { work, job -> work || job }
        }
    }
}
