package eu.kanade.tachiyomi.data.sync.service

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.google.api.client.http.HttpResponseException
import eu.kanade.tachiyomi.ui.main.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.tail.TLMR
import java.io.IOException

/**
 * AniTenshi: connecting Google Drive through the browser, on devices without Google Play services (Fire OS).
 *
 * [start] opens a small server on the device ([LoopbackRedirect]) and Google's sign-in page in the browser (Silk on
 * a Fire TV). After the sign-in Google sends the browser back to the server; the app comes back to the front by
 * itself, trades the code for the tokens ([GoogleBrowserAuth]) and connects Drive like the other sign-in. [step]
 * says where it is, for the window that follows it ([GoogleDriveBrowserDialog]); the sign-in goes on even if that
 * window is gone meanwhile (the activity recreated while the browser was in front).
 */
object GoogleDriveBrowserSignIn {

    /** Where the sign-in is. */
    sealed interface Step {
        data object Idle : Step

        /** The browser is open: waiting for the person to sign in there. */
        data object Waiting : Step

        /** Google answered: getting the tokens and connecting Drive. */
        data object Connecting : Step

        /** Drive is connected. */
        data object Done : Step

        /** It didn't work: [message] says why, in words for the person. */
        data class Failed(val message: String) : Step
    }

    // Not tied to a screen: the browser covers the app, which may be recreated meanwhile
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val mutableStep = MutableStateFlow<Step>(Step.Idle)
    val step: StateFlow<Step> = mutableStep.asStateFlow()

    private var job: Job? = null

    /** Silk, the browser of Fire OS. Other apps there (Amazon Music) take web links too. */
    private const val SILK = "com.amazon.cloud9"

    private const val ACCESS_DENIED = "access_denied"

    /** Starts a sign-in, dropping one still waiting. */
    fun start(context: Context) {
        val appContext = context.applicationContext
        job?.cancel()
        mutableStep.value = Step.Waiting
        job = scope.launch {
            val failure = signIn(appContext)
            mutableStep.value = if (failure == null) Step.Done else Step.Failed(failure)
        }
    }

    /** Stops a sign-in still waiting (its server closes) and forgets how the last one went. */
    fun reset() {
        job?.cancel()
        job = null
        mutableStep.value = Step.Idle
    }

    /** The whole sign-in. Gives null when Drive is connected, otherwise what went wrong. */
    @Suppress("TooGenericExceptionCaught", "ReturnCount")
    private suspend fun signIn(context: Context): String? {
        val auth = GoogleBrowserAuth.fromBuild()
            ?: return context.stringResource(TLMR.strings.anitenshi_google_drive_not_configured)
        val pages = LoopbackRedirect.Pages(
            done = context.stringResource(TLMR.strings.anitenshi_google_drive_page_done),
            refused = context.stringResource(TLMR.strings.anitenshi_google_drive_page_refused),
        )
        val redirect = try {
            LoopbackRedirect.open(pages)
        } catch (e: IOException) {
            logcat(LogPriority.ERROR, e) { "AniTenshi: Google sign-in, local server" }
            return context.stringResource(TLMR.strings.google_drive_login_failed, e.message ?: e.javaClass.simpleName)
        }

        return try {
            redirect.use {
                val pkce = GoogleBrowserAuth.newPkce()
                val state = GoogleBrowserAuth.newState()
                val url = auth.authorizationUrl(redirect.redirectUri, state, pkce.challenge)
                if (!withUIContext { openBrowser(context, url) }) {
                    return context.stringResource(TLMR.strings.anitenshi_google_drive_no_browser)
                }

                val answer = redirect.awaitAnswer(state)
                if (answer != LoopbackRedirect.Answer.NoAnswer) bringAppBack(context)
                when (answer) {
                    is LoopbackRedirect.Answer.Code -> {
                        mutableStep.value = Step.Connecting
                        val tokens = auth.exchangeCode(answer.code, pkce.verifier, redirect.redirectUri)
                        GoogleDriveService(context).connectWithBrowser(tokens)
                        GoogleDriveSignIn.connected(context)
                        null
                    }

                    is LoopbackRedirect.Answer.Refused -> if (answer.error == ACCESS_DENIED) {
                        context.stringResource(TLMR.strings.anitenshi_google_drive_cancelled)
                    } else {
                        GoogleBrowserAuth.errorMessage(context, answer.error)
                    }

                    LoopbackRedirect.Answer.NoAnswer ->
                        context.stringResource(TLMR.strings.anitenshi_google_drive_no_answer)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GoogleBrowserAuth.GoogleAuthException) {
            logcat(LogPriority.ERROR, e) { "AniTenshi: Google sign-in in the browser" }
            GoogleBrowserAuth.errorMessage(context, e.error)
        } catch (e: HttpResponseException) {
            // Drive answered, but refused (an IOException too, though not a network problem)
            logcat(LogPriority.ERROR, e) { "AniTenshi: Google sign-in in the browser" }
            context.stringResource(TLMR.strings.google_drive_login_failed, e.statusCode.toString())
        } catch (e: IOException) {
            logcat(LogPriority.ERROR, e) { "AniTenshi: Google sign-in in the browser" }
            context.stringResource(TLMR.strings.anitenshi_google_drive_offline)
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "AniTenshi: Google sign-in in the browser" }
            context.stringResource(TLMR.strings.google_drive_login_failed, e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * Opens [url] in Silk when it is there, so Fire OS doesn't ask which app should open it, otherwise in the
     * default browser. False when there is no browser at all.
     */
    @Suppress("SwallowedException")
    private fun openBrowser(context: Context, url: String): Boolean {
        val view = Intent(Intent.ACTION_VIEW, url.toUri())
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        for (intent in listOf(Intent(view).setPackage(SILK), view)) {
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
                // Not this one: next
            }
        }
        return false
    }

    /**
     * Brings the app back to the front once the browser has Google's answer. Android 9 (Fire OS 7) allows it; newer
     * Android may not, and then the page in the browser says to go back.
     */
    private suspend fun bringAppBack(context: Context) = withUIContext {
        runCatching {
            context.startActivity(
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            )
        }.onFailure { e -> logcat(LogPriority.WARN, e) { "AniTenshi: back to the app after Google sign-in" } }
    }
}
