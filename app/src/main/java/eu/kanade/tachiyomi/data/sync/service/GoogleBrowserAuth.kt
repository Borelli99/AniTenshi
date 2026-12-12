package eu.kanade.tachiyomi.data.sync.service

import android.content.Context
import eu.kanade.tachiyomi.BuildConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.i18n.tail.TLMR
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * AniTenshi: the Google sign-in through the browser, for devices without Google Play services (Fire OS), where the
 * sign-in built into Android is missing. It is Google's OAuth for installed apps, with a "Desktop app" client:
 * - the app opens Google's sign-in page ([authorizationUrl]) in the browser, with a redirect to a small server of its
 *   own on the device ([LoopbackRedirect], http://127.0.0.1:port);
 * - after the sign-in Google sends the browser back there with a one-time code, which the app trades for tokens
 *   ([exchangeCode]). PKCE (S256) ties the code to this app, `state` to this sign-in;
 * - the refresh token, kept on the device, gives a short access token before each sync ([refresh]); disconnecting
 *   revokes it ([revoke]).
 *
 * Same two scopes as on the phone, so the TV finds the phone's sync file in Drive's app folder. (The sign-in with a
 * code for TVs doesn't allow `drive.appdata`.)
 *
 * The client comes from the build, out of the GitHub secrets GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET. Google's token
 * requests need the secret, so it ends up in the APK: for this kind of client Google doesn't treat it as secret. It
 * is never written in the repository nor in logs.
 */
class GoogleBrowserAuth(
    private val clientId: String,
    private val clientSecret: String,
    private val http: Http = OkHttpForms,
) {

    /** Sends a form to Google and gives back the HTTP status and the body; throws [IOException] without network. */
    fun interface Http {
        suspend fun postForm(url: String, form: Map<String, String>): Reply
    }

    data class Reply(val code: Int, val body: String)

    data class Tokens(val accessToken: String, val refreshToken: String)

    /** PKCE: [verifier] stays in the app, [challenge] (its SHA-256) goes in the sign-in address. */
    data class Pkce(val verifier: String, val challenge: String)

    sealed interface Refresh {
        data class Granted(val accessToken: String) : Refresh

        /** The access was removed in the Google account, or the token expired: the person has to connect again. */
        data object Revoked : Refresh
        data class Failed(val error: String) : Refresh
    }

    /** Google refused a request; [error] is its OAuth error code (`invalid_client`…). */
    class GoogleAuthException(val error: String) : Exception("Google: $error")

    /**
     * Google's sign-in page, coming back to [redirectUri] with the code and [state]. It asks for a refresh token
     * (offline access) and for the consent every time, so Google gives a new refresh token at each sign-in.
     */
    fun authorizationUrl(redirectUri: String, state: String, codeChallenge: String): String {
        return AUTHORIZATION_URL.toHttpUrl().newBuilder()
            .addQueryParameter("client_id", clientId)
            .addQueryParameter("redirect_uri", redirectUri)
            .addQueryParameter("response_type", "code")
            .addQueryParameter("scope", SCOPES)
            .addQueryParameter("code_challenge", codeChallenge)
            .addQueryParameter("code_challenge_method", "S256")
            .addQueryParameter("state", state)
            .addQueryParameter("access_type", "offline")
            .addQueryParameter("prompt", "consent")
            .build()
            .toString()
    }

    /**
     * Trades the one-time [code] the browser brought back for the tokens. Throws [GoogleAuthException] when Google
     * refuses, [IOException] without network.
     */
    suspend fun exchangeCode(code: String, codeVerifier: String, redirectUri: String): Tokens {
        val form = mapOf(
            "code" to code,
            "client_id" to clientId,
            "client_secret" to clientSecret,
            "redirect_uri" to redirectUri,
            "grant_type" to "authorization_code",
            "code_verifier" to codeVerifier,
        )
        return parseTokens(http.postForm(TOKEN_URL, form))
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
        const val AUTHORIZATION_URL = "https://accounts.google.com/o/oauth2/v2/auth"
        const val TOKEN_URL = "https://oauth2.googleapis.com/token"
        const val REVOKE_URL = "https://oauth2.googleapis.com/revoke"

        // The same two scopes as the sign-in through Play services: the app's own files and its data folder
        const val SCOPES = "https://www.googleapis.com/auth/drive.file https://www.googleapis.com/auth/drive.appdata"

        private val HTTP_OK = 200..299
        private const val RANDOM_BYTES = 32

        /** This build has the "Desktop app" client: without Play services, Drive can be connected in the browser. */
        val isConfigured: Boolean
            get() = BuildConfig.GOOGLE_CLIENT_ID.isNotBlank() && BuildConfig.GOOGLE_CLIENT_SECRET.isNotBlank()

        /** The sign-in with this build's client, null when the build has none (local builds, forks). */
        fun fromBuild(): GoogleBrowserAuth? {
            if (!isConfigured) return null
            return GoogleBrowserAuth(BuildConfig.GOOGLE_CLIENT_ID, BuildConfig.GOOGLE_CLIENT_SECRET)
        }

        /** A new PKCE pair: a random verifier (43 characters) and its S256 challenge. */
        fun newPkce(random: SecureRandom = SecureRandom()): Pkce {
            val verifier = randomText(random)
            return Pkce(verifier, challengeFor(verifier))
        }

        /** A random `state` for one sign-in: the answer must bring it back unchanged. */
        fun newState(random: SecureRandom = SecureRandom()): String = randomText(random)

        internal fun challengeFor(verifier: String): String {
            return base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
        }

        private fun randomText(random: SecureRandom): String {
            return base64Url(ByteArray(RANDOM_BYTES).also(random::nextBytes))
        }

        private fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        /** What Google's [error] means, in words for the person. */
        fun errorMessage(context: Context, error: String): String {
            return when (error) {
                // The client is missing, deleted or wrong in the Google Cloud project
                "invalid_client", "unauthorized_client", "deleted_client" ->
                    context.stringResource(TLMR.strings.anitenshi_google_drive_not_configured)

                else -> context.stringResource(TLMR.strings.google_drive_login_failed, error)
            }
        }

        internal fun parseTokens(reply: Reply): Tokens {
            val json = parseObject(reply.body)
            val accessToken = json?.text("access_token")
            if (reply.code !in HTTP_OK || accessToken == null) {
                throw GoogleAuthException(json?.text("error") ?: "http_${reply.code}")
            }
            // Asked with offline access and consent: without it the connection wouldn't outlive the hour
            val refreshToken = json.text("refresh_token") ?: throw GoogleAuthException("no_refresh_token")
            return Tokens(accessToken, refreshToken)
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
    }
}

/**
 * Plain OkHttp for Google's sign-in, without the app's interceptors: the forms carry the client secret and the
 * tokens, which must not end up in a network log.
 */
private object OkHttpForms : GoogleBrowserAuth.Http {
    private val client by lazy {
        OkHttpClient.Builder()
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    override suspend fun postForm(url: String, form: Map<String, String>): GoogleBrowserAuth.Reply = withIOContext {
        val body = FormBody.Builder().apply { form.forEach { (name, value) -> add(name, value) } }.build()
        val request = Request.Builder().url(url).post(body).build()
        client.newCall(request).execute().use { response ->
            GoogleBrowserAuth.Reply(response.code, response.body.string())
        }
    }
}
