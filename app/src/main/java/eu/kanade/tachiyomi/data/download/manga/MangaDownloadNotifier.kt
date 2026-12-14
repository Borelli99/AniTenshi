package eu.kanade.tachiyomi.data.download.manga

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.BitmapFactory
import androidx.core.app.NotificationCompat
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.data.download.formatDownloadSpeed
import eu.kanade.tachiyomi.data.download.manga.model.MangaDownload
import eu.kanade.tachiyomi.data.notification.NotificationHandler
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.lang.chop
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notify
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import java.util.regex.Pattern

/**
 * DownloadNotifier is used to show notifications when downloading one or multiple chapters.
 *
 * Parallel downloads report from several threads while the builders are shared, so every method
 * that changes a builder is synchronized: building one mid-change threw and failed the download.
 *
 * @param context context of application
 */
@Inject
class MangaDownloadNotifier(
    private val context: Context,
    private val preferences: SecurityPreferences,
) {

    private val progressNotificationBuilder by lazy {
        context.notificationBuilder(Notifications.CHANNEL_DOWNLOADER_PROGRESS) {
            setLargeIcon(BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher))
            setAutoCancel(false)
            setOnlyAlertOnce(true)
        }
    }

    private val errorNotificationBuilder by lazy {
        context.notificationBuilder(Notifications.CHANNEL_DOWNLOADER_ERROR) {
            setAutoCancel(false)
        }
    }

    /**
     * Status of download. Used for correct notification icon.
     */
    private var isDownloading = false

    /** AniTenshi: the network went away; the chapter waits for it (see MangaDownloader.setWaitingForNetwork). */
    @Volatile
    var waitingForNetwork = false

    /**
     * AniTenshi: what the progress notification shows now, null once dismissed. The user-initiated download job
     * uses it as its own notification (see DownloadTransferJobService).
     */
    @Volatile
    var progressNotification: Notification? = null
        private set

    /**
     * Shows a notification from this builder.
     *
     * @param id the id of the notification.
     */
    private fun NotificationCompat.Builder.show(id: Int) {
        val notification = build()
        if (id == Notifications.ID_DOWNLOAD_CHAPTER_PROGRESS) progressNotification = notification
        context.notify(id, notification)
    }

    /**
     * Dismiss the downloader's notification. Downloader error notifications use a different id, so
     * those can only be dismissed by the user.
     */
    fun dismissProgress() {
        progressNotification = null
        context.cancelNotification(Notifications.ID_DOWNLOAD_CHAPTER_PROGRESS)
    }

    /**
     * AniTenshi: the notification of a download job that starts: the progress one if a chapter is downloading,
     * otherwise the plain one WorkManager showed too, which the progress then replaces.
     */
    fun jobNotification(): Notification {
        progressNotification?.takeIf { (it.flags and Notification.FLAG_ONGOING_EVENT) != 0 }?.let { return it }
        return context.notificationBuilder(Notifications.CHANNEL_DOWNLOADER_PROGRESS) {
            setContentTitle(context.stringResource(MR.strings.download_notifier_downloader_title))
            setSmallIcon(android.R.drawable.stat_sys_download)
            setContentIntent(NotificationHandler.openDownloadManagerPendingActivity(context))
            setOngoing(true)
            setOnlyAlertOnce(true)
        }.build().also { progressNotification = it }
    }

    /**
     * Called when download progress changes.
     *
     * @param download download object containing download information.
     */
    @Synchronized
    fun onProgressChange(download: MangaDownload) {
        with(progressNotificationBuilder) {
            if (!isDownloading) {
                setSmallIcon(android.R.drawable.stat_sys_download)
                // AniTenshi: drop the long text of a "stopped by the network" notification
                setStyle(null)
                clearActions()
                // Open download manager when clicked
                setContentIntent(NotificationHandler.openDownloadManagerPendingActivity(context))
                isDownloading = true
                // Pause action
                addAction(
                    R.drawable.ic_pause_24dp,
                    context.stringResource(MR.strings.action_pause),
                    NotificationReceiver.pauseDownloadsPendingBroadcast(context),
                )
                addAction(
                    R.drawable.ic_book_24dp,
                    context.stringResource(AYMR.strings.action_show_manga),
                    NotificationReceiver.openMangaEntryPendingActivity(context, download.manga.id),
                )
            }

            val pageCount = download.pages!!.size
            // AniTenshi: while the network is gone it says so, with how far the chapter had got
            val downloadingProgressText = if (waitingForNetwork) {
                context.stringResource(
                    TLMR.strings.anitenshi_download_notif_waiting_network_progress,
                    download.downloadedImages * 100 / pageCount.coerceAtLeast(1),
                )
            } else {
                val progress = context.stringResource(
                    MR.strings.chapter_downloading_progress,
                    download.downloadedImages,
                    pageCount,
                )
                // AniTenshi: "Downloading (12/34) · 1,1 MB/s" once the speed can be trusted
                download.transferMeter.snapshot()?.bytesPerSecond
                    ?.let { "$progress · ${context.formatDownloadSpeed(it)}" }
                    ?: progress
            }

            if (preferences.hideNotificationContent.get()) {
                setContentTitle(downloadingProgressText)
                setContentText(null)
            } else {
                val title = download.manga.title.chop(15)
                val quotedTitle = Pattern.quote(title)
                val chapter = download.chapter.name.replaceFirst(
                    "$quotedTitle[\\s]*[-]*[\\s]*".toRegex(RegexOption.IGNORE_CASE),
                    "",
                )
                setContentTitle("$title - $chapter".chop(30))
                setContentText(downloadingProgressText)
            }

            setProgress(pageCount, download.downloadedImages, false)
            setOngoing(true)

            show(Notifications.ID_DOWNLOAD_CHAPTER_PROGRESS)
        }
    }

    /**
     * Show notification when download is paused.
     */
    @Synchronized
    fun onPaused() {
        with(progressNotificationBuilder) {
            setStyle(null)
            setContentTitle(context.stringResource(AYMR.strings.download_paused))
            setContentText(context.stringResource(AYMR.strings.download_notifier_download_paused_chapters))
            setSmallIcon(R.drawable.ic_pause_24dp)
            setProgress(0, 0, false)
            setOngoing(false)
            clearActions()
            // Open download manager when clicked
            setContentIntent(NotificationHandler.openDownloadManagerPendingActivity(context))
            // Resume action
            addAction(
                R.drawable.ic_play_arrow_24dp,
                context.stringResource(MR.strings.action_resume),
                NotificationReceiver.resumeDownloadsPendingBroadcast(context),
            )
            // Clear action
            addAction(
                R.drawable.ic_close_24dp,
                context.stringResource(MR.strings.action_cancel_all),
                NotificationReceiver.clearDownloadsPendingBroadcast(context),
            )

            show(Notifications.ID_DOWNLOAD_CHAPTER_PROGRESS)
        }

        // Reset initial values
        isDownloading = false
    }

    /**
     * AniTenshi: the downloader stopped because of the network. One notification takes the place of the
     * progress one: the queue starts again by itself when the network is back, with Resume and Cancel all.
     * The chapters go on from the pages already saved, so there's nothing about starting over.
     */
    @Synchronized
    fun onStoppedByNetwork(noWifi: Boolean) {
        with(progressNotificationBuilder) {
            setContentTitle(context.stringResource(MR.strings.download_notifier_downloader_title))
            val text = context.stringResource(
                if (noWifi) TLMR.strings.anitenshi_download_waiting_wifi else TLMR.strings.anitenshi_download_waiting_network,
            )
            setContentText(text)
            setStyle(NotificationCompat.BigTextStyle().bigText(text))
            setSmallIcon(R.drawable.ic_warning_white_24dp)
            setProgress(0, 0, false)
            setOngoing(false)
            clearActions()
            setContentIntent(NotificationHandler.openDownloadManagerPendingActivity(context))
            addAction(
                R.drawable.ic_play_arrow_24dp,
                context.stringResource(MR.strings.action_resume),
                NotificationReceiver.resumeDownloadsPendingBroadcast(context),
            )
            addAction(
                R.drawable.ic_close_24dp,
                context.stringResource(MR.strings.action_cancel_all),
                NotificationReceiver.clearDownloadsPendingBroadcast(context),
            )

            show(Notifications.ID_DOWNLOAD_CHAPTER_PROGRESS)
        }

        isDownloading = false
    }

    /**
     * AniTenshi: the network is back, but the queue couldn't start again by itself with the app in the
     * background (see MangaDownloader.waitForUser). Tapping the notification opens the queue and starts it.
     */
    @Synchronized
    fun onNetworkBack() {
        with(progressNotificationBuilder) {
            setContentTitle(context.stringResource(TLMR.strings.anitenshi_download_notif_network_back))
            val text = context.stringResource(TLMR.strings.anitenshi_download_notif_network_back_text)
            setContentText(text)
            setStyle(NotificationCompat.BigTextStyle().bigText(text))
            setSmallIcon(R.drawable.ic_play_arrow_24dp)
            setProgress(0, 0, false)
            setOngoing(false)
            clearActions()
            setContentIntent(NotificationHandler.resumeDownloadsPendingActivity(context))
            addAction(
                R.drawable.ic_play_arrow_24dp,
                context.stringResource(MR.strings.action_resume),
                NotificationReceiver.resumeDownloadsPendingBroadcast(context),
            )
            addAction(
                R.drawable.ic_close_24dp,
                context.stringResource(MR.strings.action_cancel_all),
                NotificationReceiver.clearDownloadsPendingBroadcast(context),
            )

            show(Notifications.ID_DOWNLOAD_CHAPTER_PROGRESS)
        }

        isDownloading = false
    }

    /**
     * Resets the state once downloads are completed.
     */
    @Synchronized
    fun onComplete() {
        dismissProgress()

        // Reset states to default
        isDownloading = false
    }

    /**
     * Called when the downloader receives a warning.
     *
     * @param reason the text to show.
     * @param timeout duration after which to automatically dismiss the notification.
     * @param mangaId the id of the entry being warned about
     * Only works on Android 8+.
     */
    @Synchronized
    fun onWarning(reason: String, timeout: Long? = null, contentIntent: PendingIntent? = null, mangaId: Long? = null) {
        with(errorNotificationBuilder) {
            setContentTitle(context.stringResource(MR.strings.download_notifier_downloader_title))
            setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            setSmallIcon(R.drawable.ic_warning_white_24dp)
            setAutoCancel(true)
            clearActions()
            setContentIntent(NotificationHandler.openDownloadManagerPendingActivity(context))
            if (mangaId != null) {
                addAction(
                    R.drawable.ic_book_24dp,
                    context.stringResource(AYMR.strings.action_show_manga),
                    NotificationReceiver.openMangaEntryPendingActivity(context, mangaId),
                )
            }
            setProgress(0, 0, false)
            timeout?.let { setTimeoutAfter(it) }
            contentIntent?.let { setContentIntent(it) }

            show(Notifications.ID_DOWNLOAD_CHAPTER_ERROR)
        }

        // Reset download information
        isDownloading = false
    }

    /**
     * Called when the downloader receives an error. It's shown as a separate notification to avoid
     * being overwritten.
     *
     * @param error string containing error information.
     * @param chapter string containing chapter title.
     * @param mangaId the id of the entry that the error occurred on
     */
    @Synchronized
    fun onError(error: String? = null, chapter: String? = null, mangaTitle: String? = null, mangaId: Long? = null) {
        // Create notification
        with(errorNotificationBuilder) {
            setContentTitle(
                mangaTitle?.plus(": $chapter") ?: context.stringResource(
                    MR.strings.download_notifier_downloader_title,
                ),
            )
            setContentText(error ?: context.stringResource(MR.strings.download_notifier_unknown_error))
            setSmallIcon(R.drawable.ic_warning_white_24dp)
            clearActions()
            setContentIntent(NotificationHandler.openDownloadManagerPendingActivity(context))
            if (mangaId != null) {
                addAction(
                    R.drawable.ic_book_24dp,
                    context.stringResource(AYMR.strings.action_show_manga),
                    NotificationReceiver.openMangaEntryPendingActivity(context, mangaId),
                )
            }
            setProgress(0, 0, false)

            show(Notifications.ID_DOWNLOAD_CHAPTER_ERROR)
        }

        // Reset download information
        isDownloading = false
    }
}
