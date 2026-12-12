package eu.kanade.tachiyomi.data.sync.service

import android.content.Context
import eu.kanade.tachiyomi.BuildConfig
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.i18n.tail.TLMR
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * AniTenshi: the Google sign-in "with a code", for devices without Google Play services (Fire OS), where the
 * sign-in built into Android is missing. It is Google's OAuth for TVs and limited-input devices
 * (https://developers.google.com/identity/protocols/oauth2/limited-input-device):
 * - the app asks Google for a code ([requestCode]) and shows it with the address to open;
 * - on a phone the person opens the address, types the code and picks the account;
 * - meanwhile the app asks Google, at the pace Google sets, whether access was given ([awaitApproval]);
 * - Google then gives a refresh token, kept on the device, from which a short access token is asked before each
 *   sync ([refresh]). Disconnecting revokes it ([revoke]).
 *
 * The client ("TVs and Limited Input devices" OAuth client of the Google Cloud project) comes from the build, out of
 * the GitHub secrets GOOGLE_TV_CLIENT_ID and GOOGLE_TV_CLIENT_SECRET. Google's token requests need the secret, so it
 * ends up in the APK: for this kind of client Google doesn't treat it as secret. It is never written in the
 * repository nor in logs.
 */
class GoogleDeviceAuth(
    private val clientId: String,
    private val clientSecret: String,
    private val http: Http = OkHttpForms,
) {

    /** Sends a form to Google and gives back the HTTP status and the body; throws [IOException] without network. */
    fun interface Http {
        suspend fun postForm(url: String, form: Map<String, String>): Reply
    }

    data class Reply(val code: Int, val body: String)

    /** What to show: open [verificationUrl] and type [userCode]. [deviceCode] is for the app only. */
    data class DeviceCode(
        val deviceCode: String,
        val userCode: String,
        val verificationUrl: String,
        val expiresInSeconds: Long,
        val intervalSeconds: Long,
    )

    data class Tokens(val accessToken: String, val refreshToken: String)

    /** One answer of Google while the person is on the phone. */
    sealed interface Poll {
        data object Pending : Poll
        data object SlowDown : Poll
        data object Denied : Poll
        data object Expired : Poll
        data class Granted(val tokens: Tokens) : Poll
        data class Failed(val error: String) : Poll
    }

    /** How the wait for the person ended. */
    sealed interface Approval {
        data class Granted(val tokens: Tokens) : Approval
        data object Denied : Approval
        data object Expired : Approval
        data class Failed(val error: String) : Approval
    }

    sealed interface Refresh {
        data class Granted(val accessToken: String) : Refresh

        /** The access was removed in the Google account, or the token expired: the person has to connect again. */
        data object Revoked : Refresh
        data class Failed(val error: String) : Refresh
    }

    /** Google refused a request; [error] is its OAuth error code (`invalid_client`…). */
    class GoogleAuthException(val error: String) : Exception("Google: $error")

    /** Asks Google for a new code. Throws [GoogleAuthException] when Google refuses, [IOException] without network. */
    suspend fun requestCode(): DeviceCode {
        return parseDeviceCode(http.postForm(DEVICE_CODE_URL, mapOf("client_id" to clientId, "scope" to SCOPES)))
    }

    /** Asks once whether the person allowed access on the phone. */
    suspend fun poll(deviceCode: String): Poll {
        val form = mapOf(
            "client_id" to clientId,
            "client_secret" to clientSecret,
            "device_code" to deviceCode,
            "grant_type" to DEVICE_GRANT_TYPE,
        )
        return parsePoll(http.postForm(TOKEN_URL, form))
    }

    /**
     * Asks Google every few seconds (as many as it says, a few more when it says to slow down) until the person
     * allows or refuses access on the phone, or the code expires. A network drop now and then is waited out;
     * [MAX_NETWORK_FAILURES] in a row throw the [IOException].
     */
    suspend fun awaitApproval(
        code: DeviceCode,
        now: () -> Long = System::currentTimeMillis,
        wait: suspend (Long) -> Unit = { delay(it) },
    ): Approval {
        val deadline = now() + code.expiresInSeconds * MILLIS
        var interval = code.intervalSeconds.coerceAtLeast(MIN_INTERVAL_SECONDS) * MILLIS
        var networkFailures = 0
        while (true) {
            wait(interval)
            if (now() >= deadline) return Approval.Expired
            val answer = try {
                poll(code.deviceCode).also { networkFailures = 0 }
            } catch (e: IOException) {
                if (++networkFailures >= MAX_NETWORK_FAILURES) throw e
                continue
            }
            when (answer) {
                Poll.Pending -> Unit
                Poll.SlowDown -> interval += SLOW_DOWN_SECONDS * MILLIS
                Poll.Denied -> return Approval.Denied
                Poll.Expired -> return Approval.Expired
                is Poll.Granted -> return Approval.Granted(answer.tokens)
                is Poll.Failed -> return Approval.Failed(answer.error)
            }
        }
    }

    /** A new short access token from the [refreshToken] kept on the device. */
    suspend fun refresh(refreshToken: String): Refresh {
        val form = mapOf(
            "client_id" to clientId,
            "client_secret" to clientSecret,
            "refresh_token" to refreshToken,
            "grant_type" to "refresh_token",
        )
        return parseRefresh(http.postForm(TOKEN_URL, form))
    }

    /** Asks Google to drop the app's access; true when Google confirmed it. */
    suspend fun revoke(token: String): Boolean {
        return http.postForm(REVOKE_URL, mapOf("token" to token)).code in HTTP_OK
    }

    companion object {
        const val DEVICE_CODE_URL = "https://oauth2.googleapis.com/device/code"
        const val TOKEN_URL = "https://oauth2.googleapis.com/token"
        const val REVOKE_URL = "https://oauth2.googleapis.com/revoke"

        // The same two scopes as the sign-in through Play services: the app's own files and its data folder
        const val SCOPES = "https://www.googleapis.com/auth/drive.file https://www.googleapis.com/auth/drive.appdata"
        private const val DEVICE_GRANT_TYPE = "urn:ietf:params:oauth:grant-type:device_code"

        private const val MILLIS = 1000L
        private const val MIN_INTERVAL_SECONDS = 5L
        private const val SLOW_DOWN_SECONDS = 5L
        private const val DEFAULT_EXPIRES_SECONDS = 1800L
        const val MAX_NETWORK_FAILURES = 3
        private val HTTP_OK = 200..299

        /** This build has the TV client: without Play services, Drive can be connected with a code. */
        val isConfigured: Boolean
            get() = BuildConfig.GOOGLE_TV_CLIENT_ID.isNotBlank() && BuildConfig.GOOGLE_TV_CLIENT_SECRET.isNotBlank()

        /** The sign-in with this build's TV client, null when the build has none (local builds, forks). */
        fun fromBuild(): GoogleDeviceAuth? {
            if (!isConfigured) return null
            return GoogleDeviceAuth(BuildConfig.GOOGLE_TV_CLIENT_ID, BuildConfig.GOOGLE_TV_CLIENT_SECRET)
        }

        /** What Google's [error] means, in words for the person. */
        fun errorMessage(context: Context, error: String): String {
            return when (error) {
                // The TV client is missing, deleted or wrong in the Google Cloud project
                "invalid_client", "unauthorized_client", "deleted_client" ->
                    context.stringResource(TLMR.strings.anitenshi_google_drive_not_configured)

                else -> context.stringResource(TLMR.strings.google_drive_login_failed, error)
            }
        }

        internal fun parseDeviceCode(reply: Reply): DeviceCode {
            val json = parseObject(reply.body)
            val error = json?.text("error")
            if (reply.code !in HTTP_OK || error != null) throw GoogleAuthException(error ?: "http_${reply.code}")
            val deviceCode = json?.text("device_code")
            val userCode = json?.text("user_code")
            // Google calls it verification_url; the OAuth standard calls it verification_uri
            val verificationUrl = json?.text("verification_url") ?: json?.text("verification_uri")
            if (deviceCode == null || userCode == null || verificationUrl == null) {
                throw GoogleAuthException("invalid_response")
            }
            return DeviceCode(
                deviceCode = deviceCode,
                userCode = userCode,
                verificationUrl = verificationUrl,
                expiresInSeconds = json.number("expires_in") ?: DEFAULT_EXPIRES_SECONDS,
                intervalSeconds = json.number("interval") ?: MIN_INTERVAL_SECONDS,
            )
        }

        internal fun parsePoll(reply: Reply): Poll {
            val json = parseObject(reply.body)
            val accessToken = json?.text("access_token")
            if (reply.code in HTTP_OK && accessToken != null) {
                // The device flow always gives one; without it the connection wouldn't outlive the hour
                val refreshToken = json.text("refresh_token") ?: return Poll.Failed("no_refresh_token")
                return Poll.Granted(Tokens(accessToken, refreshToken))
            }
            return when (val error = json?.text("error")) {
                "authorization_pending" -> Poll.Pending
                "slow_down" -> Poll.SlowDown
                "access_denied" -> Poll.Denied
                "expired_token" -> Poll.Expired
                else -> Poll.Failed(error ?: "http_${reply.code}")
            }
        }

        internal fun parseRefresh(reply: Reply): Refresh {
            val json = parseObject(reply.body)
            val accessToken = json?.text("access_token")
            if (reply.code in HTTP_OK && accessToken != null) return Refresh.Granted(accessToken)
            return when (val error = json?.text("error")) {
                "invalid_grant" -> Refresh.Revoked
                else -> Refresh.Failed(error ?: "http_${reply.code}")
            }
        }

        private val json = Json { ignoreUnknownKeys = true }

        private fun parseObject(body: String): JsonObject? {
            return runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        }

        private fun JsonObject.text(key: String): String? {
            return runCatching { get(key)?.jsonPrimitive?.contentOrNull }.getOrNull()?.takeIf { it.isNotBlank() }
        }

        private fun JsonObject.number(key: String): Long? {
            return runCatching { get(key)?.jsonPrimitive?.longOrNull }.getOrNull()?.takeIf { it > 0 }
        }
    }
}

/**
 * Plain OkHttp for Google's sign-in, without the app's interceptors: the forms carry the client secret and the
 * refresh token, which must not end up in a network log.
 */
private object OkHttpForms : GoogleDeviceAuth.Http {
    private val client by lazy {
        OkHttpClient.Builder()
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    override suspend fun postForm(url: String, form: Map<String, String>): GoogleDeviceAuth.Reply = withIOContext {
        val body = FormBody.Builder().apply { form.forEach { (name, value) -> add(name, value) } }.build()
        val request = Request.Builder().url(url).post(body).build()
        client.newCall(request).execute().use { response ->
            GoogleDeviceAuth.Reply(response.code, response.body.string())
        }
    }
}
