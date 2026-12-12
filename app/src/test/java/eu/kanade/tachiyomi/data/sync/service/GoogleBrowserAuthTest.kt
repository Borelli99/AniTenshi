package eu.kanade.tachiyomi.data.sync.service

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

class GoogleBrowserAuthTest {

    /** Answers Google's requests in order and remembers them; null in [replies] stands for a network drop. */
    private class FakeGoogle(vararg replies: GoogleBrowserAuth.Reply?) : GoogleBrowserAuth.Http {
        private val queue = ArrayDeque(replies.toList())
        val requests = mutableListOf<Pair<String, Map<String, String>>>()

        override suspend fun postForm(url: String, form: Map<String, String>): GoogleBrowserAuth.Reply {
            requests += url to form
            return queue.removeFirst() ?: throw IOException("offline")
        }
    }

    private fun auth(google: FakeGoogle = FakeGoogle()) = GoogleBrowserAuth("client-id", "client-secret", google)

    private fun ok(body: String) = GoogleBrowserAuth.Reply(200, body)

    private fun googleError(code: Int, error: String) = GoogleBrowserAuth.Reply(code, """{"error":"$error"}""")

    private val redirectUri = "http://127.0.0.1:51234"

    @Test
    fun signInAddressAsksForBothScopesWithPkceStateAndARefreshToken() {
        val url = auth().authorizationUrl(redirectUri, state = "state-1", codeChallenge = "challenge-1").toHttpUrl()

        assertEquals("https", url.scheme)
        assertEquals("accounts.google.com", url.host)
        assertEquals("/o/oauth2/v2/auth", url.encodedPath)
        assertEquals("client-id", url.queryParameter("client_id"))
        assertEquals(redirectUri, url.queryParameter("redirect_uri"))
        assertEquals("code", url.queryParameter("response_type"))
        assertEquals(
            "https://www.googleapis.com/auth/drive.file https://www.googleapis.com/auth/drive.appdata",
            url.queryParameter("scope"),
        )
        assertEquals("challenge-1", url.queryParameter("code_challenge"))
        assertEquals("S256", url.queryParameter("code_challenge_method"))
        assertEquals("state-1", url.queryParameter("state"))
        assertEquals("offline", url.queryParameter("access_type"))
        assertEquals("consent", url.queryParameter("prompt"))
        // The secret never goes to the browser
        assertFalse(url.toString().contains("client-secret"))
    }

    @Test
    fun pkceChallengeIsTheS256OfTheVerifier() {
        // The example of RFC 7636, appendix B
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            GoogleBrowserAuth.challengeFor("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun newPkceAndStateAreRandomAndUrlSafe() {
        val first = GoogleBrowserAuth.newPkce()
        val second = GoogleBrowserAuth.newPkce()
        val urlSafe = Regex("[A-Za-z0-9_-]{43}")

        assertTrue(urlSafe.matches(first.verifier))
        assertEquals(GoogleBrowserAuth.challengeFor(first.verifier), first.challenge)
        assertNotEquals(first.verifier, second.verifier)
        assertTrue(urlSafe.matches(GoogleBrowserAuth.newState()))
        assertNotEquals(GoogleBrowserAuth.newState(), GoogleBrowserAuth.newState())
    }

    @Test
    fun codeIsTradedWithTheVerifierForBothTokens() = runTest {
        val google = FakeGoogle(
            ok("""{"access_token":"access-1","expires_in":3599,"refresh_token":"refresh-1","token_type":"Bearer"}"""),
        )

        val tokens = auth(google).exchangeCode("code-1", codeVerifier = "verifier-1", redirectUri = redirectUri)

        assertEquals(GoogleBrowserAuth.Tokens("access-1", "refresh-1"), tokens)
        val (url, form) = google.requests.single()
        assertEquals(GoogleBrowserAuth.TOKEN_URL, url)
        assertEquals(
            mapOf(
                "code" to "code-1",
                "client_id" to "client-id",
                "client_secret" to "client-secret",
                "redirect_uri" to redirectUri,
                "grant_type" to "authorization_code",
                "code_verifier" to "verifier-1",
            ),
            form,
        )
    }

    @Test
    fun refusedCodeThrowsGooglesError() {
        val google = FakeGoogle(googleError(400, "invalid_grant"))

        val error = assertThrows(GoogleBrowserAuth.GoogleAuthException::class.java) {
            runBlocking { auth(google).exchangeCode("code-1", "verifier-1", redirectUri) }
        }

        assertEquals("invalid_grant", error.error)
    }

    @Test
    fun codeWithoutRefreshTokenIsAnError() {
        val google = FakeGoogle(ok("""{"access_token":"access-1","expires_in":3599}"""))

        val error = assertThrows(GoogleBrowserAuth.GoogleAuthException::class.java) {
            runBlocking { auth(google).exchangeCode("code-1", "verifier-1", redirectUri) }
        }

        assertEquals("no_refresh_token", error.error)
    }

    @Test
    fun unreadableReplyGivesTheHttpStatus() {
        val error = assertThrows(GoogleBrowserAuth.GoogleAuthException::class.java) {
            GoogleBrowserAuth.parseTokens(GoogleBrowserAuth.Reply(502, "<html>Bad gateway</html>"))
        }

        assertEquals("http_502", error.error)
    }

    @Test
    fun networkDropDuringTheTradeIsAnIOException() {
        assertThrows(IOException::class.java) {
            runBlocking { auth(FakeGoogle(null)).exchangeCode("code-1", "verifier-1", redirectUri) }
        }
    }

    @Test
    fun refreshGivesANewAccessToken() = runTest {
        val google = FakeGoogle(ok("""{"access_token":"access-2","expires_in":3599,"token_type":"Bearer"}"""))

        val result = auth(google).refresh("refresh-1")

        assertEquals(GoogleBrowserAuth.Refresh.Granted("access-2"), result)
        val (url, form) = google.requests.single()
        assertEquals(GoogleBrowserAuth.TOKEN_URL, url)
        assertEquals("refresh-1", form["refresh_token"])
        assertEquals("refresh_token", form["grant_type"])
        assertEquals("client-secret", form["client_secret"])
    }

    @Test
    fun refreshAfterAccessRemovedIsRevoked() = runTest {
        val result = auth(FakeGoogle(googleError(400, "invalid_grant"))).refresh("refresh-1")

        assertEquals(GoogleBrowserAuth.Refresh.Revoked, result)
    }

    @Test
    fun refreshWithAnotherErrorFails() = runTest {
        val result = auth(FakeGoogle(googleError(401, "invalid_client"))).refresh("refresh-1")

        assertEquals(GoogleBrowserAuth.Refresh.Failed("invalid_client"), result)
    }

    @Test
    fun revokeSendsTheTokenAndSaysWhetherGoogleConfirmed() = runTest {
        val google = FakeGoogle(ok(""), googleError(400, "invalid_token"))

        assertTrue(auth(google).revoke("refresh-1"))
        assertFalse(auth(google).revoke("refresh-1"))
        assertEquals(GoogleBrowserAuth.REVOKE_URL to mapOf("token" to "refresh-1"), google.requests.first())
    }
}
