package eu.kanade.tachiyomi.data.player.service

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.ui.player.cache.VideoCacheProxy
import eu.kanade.tachiyomi.util.system.notificationBuilder
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR

/**
 * AniTenshi: keeps the app awake while another player shows a video that goes through the app, see
 * [VideoCacheProxy]. Since Android 15 an app in the background is cut off from
 * the network after a few seconds, and the video stopped there.
 */
class ExternalPlayerService : Service() {

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_STOP || !showNotification()) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        VideoCacheProxy.forgetStart()
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    private fun showNotification(): Boolean {
        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, ExternalPlayerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = notificationBuilder(Notifications.CHANNEL_COMMON) {
            setSmallIcon(R.drawable.ic_play_arrow_24dp)
            setContentTitle(stringResource(TLMR.strings.anitenshi_external_player_running))
            setContentText(stringResource(TLMR.strings.anitenshi_external_player_running_summary))
            setOngoing(true)
            setShowWhen(false)
            addAction(R.drawable.ic_close_24dp, stringResource(MR.strings.action_close), stopIntent)
        }.build()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    Notifications.ID_EXTERNAL_PLAYER,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(Notifications.ID_EXTERNAL_PLAYER, notification)
            }
            true
        } catch (e: IllegalStateException) {
            // The app was already in the background: the video plays until Android cuts the network
            logcat(LogPriority.WARN, e) { "Couldn't stay awake for the external player" }
            false
        }
    }

    companion object {
        private const val ACTION_STOP = "${BuildConfig.APPLICATION_ID}.ExternalPlayerService.ACTION_STOP"

        fun start(context: Context) {
            try {
                context.startService(Intent(context, ExternalPlayerService::class.java))
            } catch (e: IllegalStateException) {
                logcat(LogPriority.WARN, e) { "Couldn't stay awake for the external player" }
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ExternalPlayerService::class.java))
        }
    }
}
