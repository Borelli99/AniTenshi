package eu.kanade.tachiyomi.data.sync.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.api.client.http.HttpResponseException
import eu.kanade.tachiyomi.data.sync.SyncDataJob
import eu.kanade.tachiyomi.data.sync.SyncManager
import eu.kanade.tachiyomi.util.system.hasGooglePlayServices
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.app.di.appGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.tail.TLMR
import java.io.IOException

/**
 * AniTenshi: connecting Google Drive with the sign-in built into Android (Google Play services).
 *
 * [start] asks for access. The first time Google shows its own screen on top of the app, where the person picks
 * the account and allows it; its answer comes back through [finish]. When access was already given on this device
 * there is nothing to show and Drive is connected right away.
 *
 * It replaces the sign-in through the browser, which needed the app's client secret inside the APK.
 *
 * Devices without Google Play services (Fire OS) connect with a code instead ([usesCode], [signInWithCode]), when
 * the build has the TV client.
 */
object GoogleDriveSignIn {

    // Not tied to a screen: the sign-in finishes even if the person leaves the settings meanwhile
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Starts the sign-in. When Google has to show its screen it is handed to [showGoogleScreen], which opens it
     * and passes what it returns to [finish].
     */
    @Suppress("TooGenericExceptionCaught")
    fun start(context: Context, showGoogleScreen: (PendingIntent) -> Unit) {
        val appContext = context.applicationContext
        if (!GoogleDriveService.isAvailable(appContext)) {
            appContext.toast(TLMR.strings.anitenshi_google_drive_needs_play_services, Toast.LENGTH_LONG)
            return
        }

        scope.launch {
            try {
                val result = GoogleDriveService(appContext).authorize()
                val googleScreen = result.pendingIntent
                if (result.hasResolution() && googleScreen != null) {
                    withUIContext { showGoogleScreen(googleScreen) }
                } else {
                    connect(appContext, result)
                }
            } catch (e: Exception) {
                fail(appContext, e)
            }
        }
    }

    /**
     * The answer of the Google screen opened by [start]: [allowed] is false when the person closed it, [data] is
     * what the screen returned.
     */
    @Suppress("TooGenericExceptionCaught")
    fun finish(context: Context, allowed: Boolean, data: Intent?) {
        val appContext = context.applicationContext
        if (!allowed || data == null) {
            appContext.toast(TLMR.strings.anitenshi_google_drive_cancelled, Toast.LENGTH_LONG)
            return
        }

        scope.launch {
            try {
                val result = Identity.getAuthorizationClient(appContext).getAuthorizationResultFromIntent(data)
                connect(appContext, result)
            } catch (e: Exception) {
                fail(appContext, e)
            }
        }
    }

    private suspend fun connect(context: Context, result: AuthorizationResult) {
        val token = result.accessToken ?: error("Google Play services gave no access token")
        GoogleDriveService(context).connect(token)
        connected(context)
    }

    // Signing in also picks Google Drive as the sync service (the first launch has no menu for it), then the first
    // sync starts right away
    private suspend fun connected(context: Context) {
        context.appGraph.syncPreferences.syncService().set(SyncManager.SyncService.GOOGLE_DRIVE.value)
        SyncDataJob.startNow(context)
        withUIContext { context.toast(TLMR.strings.google_drive_login_success, Toast.LENGTH_LONG) }
    }

    /**
     * No Google Play services, but this build has the TV client: Drive is connected with a code shown on screen
     * ([signInWithCode]). Where Play services are, nothing changes.
     */
    fun usesCode(context: Context): Boolean = !context.hasGooglePlayServices() && GoogleDeviceAuth.isConfigured

    /** Google Drive can be connected on this device, through Play services or with a code. */
    fun isOffered(context: Context): Boolean = context.hasGooglePlayServices() || GoogleDeviceAuth.isConfigured

    /**
     * The sign-in with a code, from start to end: asks Google for a code, hands it to [showCode] to put on screen,
     * waits for the person to allow access on the phone, then connects Drive like the other sign-in. Gives null when
     * Drive is connected, otherwise what went wrong, in words for the person. Cancelling the caller (the window
     * closed) stops the wait.
     */
    @Suppress("TooGenericExceptionCaught")
    suspend fun signInWithCode(context: Context, showCode: (GoogleDeviceAuth.DeviceCode) -> Unit): String? {
        val appContext = context.applicationContext
        val auth = GoogleDeviceAuth.fromBuild()
            ?: return appContext.stringResource(TLMR.strings.anitenshi_google_drive_not_configured)
        return try {
            val code = auth.requestCode()
            withUIContext { showCode(code) }
            when (val approval = auth.awaitApproval(code)) {
                is GoogleDeviceAuth.Approval.Granted -> {
                    GoogleDriveService(appContext).connectWithCode(approval.tokens)
                    connected(appContext)
                    null
                }

                GoogleDeviceAuth.Approval.Denied ->
                    appContext.stringResource(TLMR.strings.anitenshi_google_drive_code_denied)

                GoogleDeviceAuth.Approval.Expired ->
                    appContext.stringResource(TLMR.strings.anitenshi_google_drive_code_expired)

                is GoogleDeviceAuth.Approval.Failed -> GoogleDeviceAuth.errorMessage(appContext, approval.error)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GoogleDeviceAuth.GoogleAuthException) {
            logcat(LogPriority.ERROR, e) { "AniTenshi: Google Drive sign-in with a code" }
            GoogleDeviceAuth.errorMessage(appContext, e.error)
        } catch (e: HttpResponseException) {
            // Drive answered, but refused (an IOException too, though not a network problem)
            logcat(LogPriority.ERROR, e) { "AniTenshi: Google Drive sign-in with a code" }
            appContext.stringResource(TLMR.strings.google_drive_login_failed, e.statusCode.toString())
        } catch (e: IOException) {
            logcat(LogPriority.ERROR, e) { "AniTenshi: Google Drive sign-in with a code" }
            appContext.stringResource(TLMR.strings.anitenshi_google_drive_offline)
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "AniTenshi: Google Drive sign-in with a code" }
            appContext.stringResource(TLMR.strings.google_drive_login_failed, e.message ?: e.javaClass.simpleName)
        }
    }

    private suspend fun fail(context: Context, e: Exception) {
        logcat(LogPriority.ERROR, e) { "AniTenshi: Google Drive sign-in" }
        val message = GoogleDriveService.errorMessage(context, e)
        withUIContext { context.toast(message, Toast.LENGTH_LONG) }
    }
}
