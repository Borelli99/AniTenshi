package eu.kanade.tachiyomi.data.download

import android.app.Notification
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadJob
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadJob
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notificationManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.app.di.appGraph
import tachiyomi.core.common.util.system.logcat
import java.util.concurrent.atomic.AtomicInteger

/**
 * AniTenshi: from Android 14, the downloads the user starts in the app run as a "user-initiated data transfer
 * job" (https://developer.android.com/develop/background-work/background-tasks/uidt) instead of a WorkManager
 * job with a foreground service. Android keeps such a job going in the background (no 10 minutes limit, and
 * no foreground service that Android 12+ may refuse), stops it when the network goes away and starts it again
 * by itself when the network is back, even with the app closed. It can only be scheduled while the app is in
 * front of the user: [DownloadTransferJobs.schedule] returns false otherwise, and the WorkManager job runs the
 * downloads as before.
 *
 * The queue itself runs as in the WorkManager jobs ([runUntilDone]): a drop shorter than 2 minutes is waited
 * out, then the queue stops for the network. The notification of the job is the downloader's progress one.
 */
class DownloadTransferJobService : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        val kind = DownloadTransferJobs.Kind.of(params.jobId) ?: return false
        DownloadTransferJobs.host(kind).onStartJob(this, params)
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        val kind = DownloadTransferJobs.Kind.of(params.jobId) ?: return false
        return DownloadTransferJobs.host(kind).onStopJob(params)
    }
}

/** AniTenshi: schedules, cancels and runs the user-initiated download jobs (see [DownloadTransferJobService]). */
internal object DownloadTransferJobs {

    enum class Kind(val jobId: Int, val notificationId: Int) {
        ANIME(1, Notifications.ID_DOWNLOAD_EPISODE_PROGRESS),
        MANGA(2, Notifications.ID_DOWNLOAD_CHAPTER_PROGRESS),
        ;

        fun control(context: Context): DownloadQueueControl = when (this) {
            ANIME -> context.appGraph.animeDownloadManager.queueControl
            MANGA -> context.appGraph.mangaDownloadManager.queueControl
        }

        /** Hands the wait for the network over to the WorkManager job. */
        fun startWhenOnline(context: Context, requireWifi: Boolean) = when (this) {
            ANIME -> AnimeDownloadJob.startWhenOnline(context, requireWifi)
            MANGA -> MangaDownloadJob.startWhenOnline(context, requireWifi)
        }

        companion object {
            fun of(jobId: Int) = entries.find { it.jobId == jobId }
        }
    }

    // Our own namespace, so the job ids can't clash with the ones WorkManager gives to its jobs.
    private const val NAMESPACE = "anitenshi.downloads"

    private const val BACKOFF_MILLIS = 10_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val hosts = Kind.entries.associateWith { Host(it) }

    fun host(kind: Kind) = hosts.getValue(kind)

    /** Whether the job is running the queue (or waiting a moment for the network inside the app). */
    fun isRunning(kind: Kind): Boolean = host(kind).running.value

    fun runningFlow(kind: Kind): StateFlow<Boolean> = host(kind).running

    /**
     * Asks Android to run the queue as a user-initiated job, on a network the downloads can use.
     *
     * @return false when that's not possible (before Android 14, the app isn't in front of the user, or the
     * permission was taken away): the WorkManager job runs the queue then.
     */
    fun schedule(context: Context, kind: Kind, requireWifi: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        val scheduler = scheduler(context) ?: return false
        return try {
            if (!scheduler.canRunUserInitiatedJobs()) return false
            val job = JobInfo.Builder(kind.jobId, ComponentName(context, DownloadTransferJobService::class.java))
                .setUserInitiated(true)
                .setRequiredNetworkType(
                    if (requireWifi) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY,
                )
                // Like the WorkManager job, the queue goes on after a reboot.
                .setPersisted(true)
                .setBackoffCriteria(BACKOFF_MILLIS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build()
            // Counted first: the job may start before schedule() returns.
            host(kind).startRequests.incrementAndGet()
            scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Couldn't schedule the user-initiated $kind download job" }
            false
        }
    }

    /**
     * Whether Android has the job, running or waiting (e.g. for the network to come back). A start that can't
     * schedule a new one (the app is in the background) leaves the queue to it.
     */
    fun isScheduled(context: Context, kind: Kind): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        return try {
            scheduler(context)?.getPendingJob(kind.jobId) != null
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Couldn't look for the user-initiated $kind download job" }
            false
        }
    }

    /**
     * Cancels the job, running or waiting for the network (pause, cancel all, queue done, or the WorkManager
     * job taking over). The notification stays only if the downloader left one to read (paused, stopped
     * for the network).
     */
    fun cancel(context: Context, kind: Kind) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        host(kind).forgetJob()
        try {
            scheduler(context)?.cancel(kind.jobId)
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Couldn't cancel the user-initiated $kind download job" }
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun scheduler(context: Context): JobScheduler? =
        context.getSystemService(JobScheduler::class.java)?.forNamespace(NAMESPACE)

    /**
     * Runs the queue for one kind. One run of the queue ([Run]) may go through more than one start of the
     * job: when the network goes away Android stops the job at once, but the run goes on in the app for the
     * 2 minutes the downloads wait for the network, and takes over the job Android starts again when it's back.
     */
    class Host(private val kind: Kind) {

        private class Run(var service: JobService?, var params: JobParameters?) {
            /** Finishing: a new start of the job needs a new run. */
            var ending = false

            /** Cancelled by the app (pause, cancel all, queue done…) or stopped by the user. */
            @Volatile var cancelled = false

            /** Stopped by the system for something other than the network. */
            @Volatile var stopped = false
        }

        private val lock = Any()
        private var current: Run? = null

        private val _running = MutableStateFlow(false)
        val running = _running.asStateFlow()

        /** Starts asked through [schedule], so a start that comes while a run is ending isn't lost. */
        val startRequests = AtomicInteger()

        @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        fun onStartJob(service: JobService, params: JobParameters) {
            val context = service.applicationContext
            val control = kind.control(context)
            // Required within 10 seconds, or Android stops the job. The downloader's progress then updates it.
            try {
                service.setNotification(
                    params,
                    kind.notificationId,
                    control.jobNotification(),
                    JobService.JOB_END_NOTIFICATION_POLICY_DETACH,
                )
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Couldn't show the notification of the $kind download job" }
            }
            synchronized(lock) {
                val run = current
                if (run != null && !run.ending) {
                    // The network came back before the 2 minutes were over (the downloads went on in the app),
                    // or the queue is started again just as it stopped: this job keeps the run going.
                    run.service = service
                    run.params = params
                    run.cancelled = false
                    run.stopped = false
                    _running.value = true
                    return
                }
                val newRun = Run(service, params)
                current = newRun
                _running.value = true
                scope.launch { execute(context, control, newRun) }
            }
        }

        @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        fun onStopJob(params: JobParameters): Boolean {
            val run = synchronized(lock) { current?.takeIf { it.params === params } } ?: return false
            // AniTenshi: in the app log ("Share crash logs"), to tell why a queue stopped
            logcat(LogPriority.INFO) { "User-initiated $kind download job stopped, reason ${params.stopReason}" }
            return when (params.stopReason) {
                // Android stops the job as soon as the network goes away. The run waits for it in the app for
                // the usual 2 minutes, and Android starts the job again once it's back (true = reschedule).
                JobParameters.STOP_REASON_CONSTRAINT_CONNECTIVITY -> synchronized(lock) {
                    if (run.params === params) run.params = null
                    !run.ending
                }
                JobParameters.STOP_REASON_CANCELLED_BY_APP, JobParameters.STOP_REASON_USER -> {
                    synchronized(lock) {
                        if (run.params === params) {
                            run.params = null
                            run.cancelled = true
                            _running.value = false
                        }
                    }
                    false
                }
                // Stopped by the system (device too hot, ran too long…): the queue pauses, as when the system
                // stops the WorkManager job.
                else -> {
                    run.stopped = true
                    run.service?.applicationContext?.let { context ->
                        val control = kind.control(context)
                        if (control.isRunning) control.stop()
                    }
                    synchronized(lock) {
                        if (run.params === params) {
                            run.service?.let { setEndPolicy(it, params) }
                            run.params = null
                        }
                    }
                    false
                }
            }
        }

        /** See [cancel]. The job is over then: it doesn't need [JobService.jobFinished]. */
        fun forgetJob() {
            synchronized(lock) {
                val run = current ?: return
                run.cancelled = true
                // Over for the app at once: starting the queue again schedules a new job.
                _running.value = false
                val params = run.params ?: return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    run.service?.let { setEndPolicy(it, params) }
                }
                run.params = null
            }
        }

        @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        private suspend fun execute(context: Context, control: DownloadQueueControl, run: Run) {
            val preferences = context.appGraph.downloadPreferences
            var handledStarts = startRequests.get()
            var reschedule = false
            try {
                control.awaitQueueRestored()
                while (!run.cancelled && !run.stopped) {
                    val issue = context.downloadNetworkIssue(preferences)
                    if (issue != null) {
                        // Android starts the job only on a network it can use, but it isn't one for the
                        // downloads (e.g. a network without a working connection, or Wi-Fi only turned on
                        // meanwhile). Stop as the WorkManager job does and let it wait for the right network,
                        // unless Android is going to start this job again by itself.
                        val noWifi = issue == DownloadNetworkIssue.NO_WIFI
                        control.stopForNetwork(noWifi = noWifi)
                        val systemStartsAgain = synchronized(lock) {
                            run.params == null && !run.cancelled && !run.stopped
                        }
                        if (!systemStartsAgain) kind.startWhenOnline(context, requireWifi = noWifi)
                        break
                    }
                    val started = control.isRunning || control.start()
                    val stopIssue = if (started) {
                        control.runUntilDone(
                            context,
                            preferences,
                            isStopped = { run.stopped },
                            // Paused, done, or handed over to the WorkManager job: leave the queue as it is.
                            isDetached = { run.cancelled },
                        )
                    } else {
                        null
                    }
                    if (stopIssue != null) {
                        // Stopped for the network: Android starts the job again once it's back. If the job is
                        // still on, Android didn't see the network go, and is asked to.
                        reschedule = true
                        break
                    }
                    // Downloads started again just as the queue was ending go on in this run.
                    val starts = startRequests.get()
                    if (starts == handledStarts) break
                    handledStarts = starts
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logcat(LogPriority.ERROR, e) { "The user-initiated $kind download job failed" }
            } finally {
                synchronized(lock) {
                    run.ending = true
                    val params = run.params
                    val service = run.service
                    if (params != null && service != null) {
                        setEndPolicy(service, params)
                        service.jobFinished(params, reschedule)
                    }
                    run.params = null
                    if (current === run) {
                        current = null
                        _running.value = false
                    }
                }
            }
        }

        /**
         * How the job's notification ends: it stays if the downloader left one to read (paused, stopped for the
         * network: nothing ongoing), otherwise it goes away with the job. While the job runs the app can't remove
         * it, so this is what takes the progress away once the queue is done.
         */
        @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        private fun setEndPolicy(service: JobService, params: JobParameters) {
            try {
                val shown = kind.control(service.applicationContext).progressNotification
                val final = shown?.takeIf { (it.flags and Notification.FLAG_ONGOING_EVENT) == 0 }
                if (final != null) {
                    service.setNotification(
                        params,
                        kind.notificationId,
                        final,
                        JobService.JOB_END_NOTIFICATION_POLICY_DETACH,
                    )
                } else {
                    service.setNotification(
                        params,
                        kind.notificationId,
                        displayed(service) ?: shown ?: placeholder(service),
                        JobService.JOB_END_NOTIFICATION_POLICY_REMOVE,
                    )
                }
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Couldn't update the notification of the $kind download job" }
            }
        }

        private fun displayed(context: Context): Notification? =
            context.notificationManager.activeNotifications.find { it.id == kind.notificationId }?.notification

        private fun placeholder(context: Context): Notification =
            context.notificationBuilder(Notifications.CHANNEL_DOWNLOADER_PROGRESS) {
                setSmallIcon(android.R.drawable.stat_sys_download)
            }.build()
    }
}
