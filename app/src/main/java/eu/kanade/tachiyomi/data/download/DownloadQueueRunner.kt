package eu.kanade.tachiyomi.data.download

import android.app.Notification
import android.content.Context
import eu.kanade.tachiyomi.util.system.activeNetworkState
import kotlinx.coroutines.delay
import tachiyomi.domain.download.service.DownloadPreferences
import kotlin.time.Duration.Companion.seconds

/**
 * AniTenshi: what the download jobs (the WorkManager ones and, from Android 14, [DownloadTransferJobService])
 * need from the anime or the manga downloader. One loop ([runUntilDone]) serves all of them, so the
 * network handling approved for the queue is the same wherever the downloads run.
 */
internal interface DownloadQueueControl {
    val isRunning: Boolean

    suspend fun awaitQueueRestored()

    /** @return true if the downloader started with something to download. */
    fun start(): Boolean

    fun stop()

    fun setWaitingForNetwork(waiting: Boolean)

    fun stopForNetwork(noWifi: Boolean)

    /**
     * The queue can't run now (it would be stopped after a few minutes): it stays stopped and the
     * notification asks to tap it to go on ("the network is back" with [networkBack]).
     *
     * @return false if there's nothing to download.
     */
    fun waitForUser(networkBack: Boolean): Boolean

    /** The progress notification shown now, null once it's been dismissed. */
    val progressNotification: Notification?

    /**
     * The notification for a job that starts running the queue: the progress one if it's going on, otherwise a
     * plain "Downloader" one (then shown as [progressNotification]) that the progress replaces.
     */
    fun jobNotification(): Notification
}

internal enum class DownloadNetworkIssue { OFFLINE, NO_WIFI }

/** AniTenshi: how long the network may be gone before the queue stops (and starts again when it's back). */
internal const val DOWNLOAD_OFFLINE_GRACE_MILLIS = 2 * 60 * 1000L

/** AniTenshi: null when the downloads can use the network there is now. */
internal fun Context.downloadNetworkIssue(preferences: DownloadPreferences): DownloadNetworkIssue? {
    val state = activeNetworkState()
    return when {
        !state.isOnline -> DownloadNetworkIssue.OFFLINE
        preferences.downloadOnlyOverWifi.get() && !state.isWifi -> DownloadNetworkIssue.NO_WIFI
        else -> null
    }
}

/**
 * AniTenshi: watches the started downloader until it ends, checking the network every second (it was the
 * loop of AnimeDownloadJob and MangaDownloadJob). A short drop is waited out for 2 minutes while the
 * downloads wait for the network; after that, or right away off Wi-Fi with downloads set to Wi-Fi only,
 * the downloader stops for the network. A stop from the system ([isStopped]) stops the downloader.
 *
 * @param isDetached another job took the queue over: this one leaves it as it is.
 * @param onStarted runs first, inside the same try: what the job does once the downloader started.
 * @return what stopped the downloader for the network, if anything: the caller starts it again when
 * the network is back.
 */
internal suspend fun DownloadQueueControl.runUntilDone(
    context: Context,
    preferences: DownloadPreferences,
    isStopped: () -> Boolean,
    isDetached: () -> Boolean = { false },
    onStarted: suspend () -> Unit = {},
): DownloadNetworkIssue? {
    var stopIssue: DownloadNetworkIssue? = null
    try {
        onStarted()

        var offlineSince = 0L
        while (stopIssue == null && isRunning && !isStopped() && !isDetached()) {
            delay(1.seconds)
            val issue = context.downloadNetworkIssue(preferences)
            when {
                issue == null -> if (offlineSince != 0L) {
                    offlineSince = 0L
                    setWaitingForNetwork(false)
                }
                // A short drop (Wi-Fi off and on again, a tunnel) is waited out: the downloads wait for the
                // network meanwhile. The queue and the notification say so.
                issue == DownloadNetworkIssue.OFFLINE -> {
                    val now = System.currentTimeMillis()
                    if (offlineSince == 0L) {
                        offlineSince = now
                        setWaitingForNetwork(true)
                    }
                    if (now - offlineSince >= DOWNLOAD_OFFLINE_GRACE_MILLIS) stopIssue = issue
                }
                // Wi-Fi only and now on mobile data: stop right away.
                else -> stopIssue = issue
            }
        }
    } finally {
        if (!isDetached()) {
            if (isRunning) {
                val issue = stopIssue
                when {
                    issue != null -> stopForNetwork(noWifi = issue == DownloadNetworkIssue.NO_WIFI)
                    isStopped() -> stop()
                }
            }
            setWaitingForNetwork(false)
        }
    }
    return stopIssue
}
