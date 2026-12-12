package eu.kanade.tachiyomi.data.sync.service

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

class GoogleDeviceAuthTest {

    /** Answers Google's requests in order and remembers them; null in [replies] stands for a network drop. */
    private class FakeGoogle(vararg replies: GoogleDeviceAuth.Reply?) : GoogleDeviceAuth.Http {
        private val queue = ArrayDeque(replies.toList())
        val requests = mutableListOf<Pair<String, Map<String, String>>>()

        override suspend fun postForm(url: String, form: Map<String, String>): GoogleDeviceAuth.Reply {
            requests += url to form
            return queue.removeFirst() ?: throw IOException("offline")
        }
    }

    /** A clock that moves only when the code waits. */
    private class FakeClock {
        var now = 1_000_000L
        val waits = mutableListOf<Long>()
        val wait: suspend (Long) -> Unit = { millis ->
            waits += millis
            now += millis
        }
    }

    private fun auth(google: FakeGoogle) = GoogleDeviceAuth("client-id", "client-secret", google)

    private fun ok(body: String) = GoogleDeviceAuth.Reply(200, body)

    private fun googleError(code: Int, error: String) = GoogleDeviceAuth.Reply(code, """{"error":"$error"}""")

    private val pending = googleError(428, "authorization_pending")

    private val granted = ok(
        """{"access_token":"access-1","expires_in":3599,"refresh_token":"refresh-1","scope":"x","token_type":"Bearer"}""",
    )

    private val code = GoogleDeviceAuth.DeviceCode(
        deviceCode = "device-1",
        userCode = "ABCD-EFGH",
        verificationUrl = "https://www.google.com/device",
        expiresInSeconds = 1800,
        intervalSeconds = 5,
    )

    @Test
    fun codeRequestSendsTheClientAndBothScopesButNotTheSecret() = runTest {
        val google = FakeGoogle(
            ok(
                """{"device_code":"device-1","user_code":"ABCD-EFGH","expires_in":1800,"interval":5,
                "verification_url":"https://www.google.com/device"}""",
            ),
        )

        val result = auth(google).requestCode()

        assertEquals(code, result)
        val (url, form) = google.requests.single()
        assertEquals("https://oauth2.googleapis.com/device/code", url)
        assertEquals("client-id", form["client_id"])
        assertEquals(
            "https://www.googleapis.com/auth/drive.file https://www.googleapis.com/auth/drive.appdata",
            form["scope"],
        )
        assertFalse("client_secret" in form)
    }

    @Test
    fun codeRequestTakesTheStandardAddressNameAndDefaults() {
        val result = GoogleDeviceAuth.parseDeviceCode(
            ok("""{"device_code":"d","user_code":"U","verification_uri":"https://example.com/device"}"""),
        )

        assertEquals("https://example.com/device", result.verificationUrl)
        assertEquals(1800, result.expiresInSeconds)
        assertEquals(5, result.intervalSeconds)
    }

    @Test
    fun codeRequestRefusedByGoogleSaysWhy() {
        val refused = assertThrows(GoogleDeviceAuth.GoogleAuthException::class.java) {
            GoogleDeviceAuth.parseDeviceCode(googleError(401, "invalid_client"))
        }
        assertEquals("invalid_client", refused.error)

        val broken = assertThrows(GoogleDeviceAuth.GoogleAuthException::class.java) {
            GoogleDeviceAuth.parseDeviceCode(ok("""{"device_code":"d"}"""))
        }
        assertEquals("invalid_response", broken.error)

        val notJson = assertThrows(GoogleDeviceAuth.GoogleAuthException::class.java) {
            GoogleDeviceAuth.parseDeviceCode(GoogleDeviceAuth.Reply(503, "<html>"))
        }
        assertEquals("http_503", notJson.error)
    }

    @Test
    fun pollSendsTheDeviceCodeWithClientAndSecret() = runTest {
        val google = FakeGoogle(pending)

        assertEquals(GoogleDeviceAuth.Poll.Pending, auth(google).poll("device-1"))

        val (url, form) = google.requests.single()
        assertEquals("https://oauth2.googleapis.com/token", url)
        assertEquals(
            mapOf(
                "client_id" to "client-id",
                "client_secret" to "client-secret",
                "device_code" to "device-1",
                "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
            ),
            form,
        )
    }

    @Test
    fun pollReadsEveryAnswerOfGoogle() {
        assertEquals(GoogleDeviceAuth.Poll.Pending, GoogleDeviceAuth.parsePoll(pending))
        assertEquals(GoogleDeviceAuth.Poll.SlowDown, GoogleDeviceAuth.parsePoll(googleError(403, "slow_down")))
        assertEquals(GoogleDeviceAuth.Poll.Denied, GoogleDeviceAuth.parsePoll(googleError(403, "access_denied")))
        assertEquals(GoogleDeviceAuth.Poll.Expired, GoogleDeviceAuth.parsePoll(googleError(400, "expired_token")))
        assertEquals(
            GoogleDeviceAuth.Poll.Granted(GoogleDeviceAuth.Tokens("access-1", "refresh-1")),
            GoogleDeviceAuth.parsePoll(granted),
        )
        assertEquals(
            GoogleDeviceAuth.Poll.Failed("invalid_client"),
            GoogleDeviceAuth.parsePoll(googleError(401, "invalid_client")),
        )
        assertEquals(
            GoogleDeviceAuth.Poll.Failed("http_500"),
            GoogleDeviceAuth.parsePoll(GoogleDeviceAuth.Reply(500, "")),
        )
        // Without a refresh token the connection wouldn't outlive the hour
        assertEquals(
            GoogleDeviceAuth.Poll.Failed("no_refresh_token"),
            GoogleDeviceAuth.parsePoll(ok("""{"access_token":"access-1","expires_in":3599}""")),
        )
    }

    @Test
    fun waitKeepsGooglesPaceSlowsDownWhenToldAndEndsWithTheTokens() = runTest {
        val google = FakeGoogle(pending, googleError(403, "slow_down"), pending, granted)
        val clock = FakeClock()

        val result = auth(google).awaitApproval(code, now = { clock.now }, wait = clock.wait)

        assertEquals(GoogleDeviceAuth.Approval.Granted(GoogleDeviceAuth.Tokens("access-1", "refresh-1")), result)
        assertEquals(listOf(5_000L, 5_000L, 10_000L, 10_000L), clock.waits)
        assertEquals(4, google.requests.size)
    }

    @Test
    fun waitNeverAsksFasterThanEveryFiveSeconds() = runTest {
        val google = FakeGoogle(granted)
        val clock = FakeClock()

        auth(google).awaitApproval(code.copy(intervalSeconds = 1), now = { clock.now }, wait = clock.wait)

        assertEquals(listOf(5_000L), clock.waits)
    }

    @Test
    fun waitEndsWhenThePersonRefusesOrTheCodeExpires() = runTest {
        val clock = FakeClock()
        val denied = auth(FakeGoogle(pending, googleError(403, "access_denied")))
            .awaitApproval(code, now = { clock.now }, wait = clock.wait)
        assertEquals(GoogleDeviceAuth.Approval.Denied, denied)

        val expired = auth(FakeGoogle(googleError(400, "expired_token")))
            .awaitApproval(code, now = { clock.now }, wait = clock.wait)
        assertEquals(GoogleDeviceAuth.Approval.Expired, expired)

        val failed = auth(FakeGoogle(googleError(401, "invalid_client")))
            .awaitApproval(code, now = { clock.now }, wait = clock.wait)
        assertEquals(GoogleDeviceAuth.Approval.Failed("invalid_client"), failed)
    }

    @Test
    fun waitStopsAtTheCodesExpiryWithoutAskingAgain() = runTest {
        val google = FakeGoogle(pending, pending)
        val clock = FakeClock()

        val result = auth(google).awaitApproval(
            code.copy(expiresInSeconds = 12),
            now = { clock.now },
            wait = clock.wait,
        )

        assertEquals(GoogleDeviceAuth.Approval.Expired, result)
        // Asked at 5 s and 10 s; at 15 s the code is already gone
        assertEquals(2, google.requests.size)
    }

    @Test
    fun waitRidesOutANetworkDropButNotAStreakOfThem() = runTest {
        val clock = FakeClock()
        val result = auth(FakeGoogle(null, pending, null, null, granted))
            .awaitApproval(code, now = { clock.now }, wait = clock.wait)
        assertTrue(result is GoogleDeviceAuth.Approval.Granted)

        assertThrows(IOException::class.java) {
            kotlinx.coroutines.runBlocking {
                auth(FakeGoogle(null, null, null)).awaitApproval(code, now = { clock.now }, wait = clock.wait)
            }
        }
    }

    @Test
    fun refreshSendsTheRefreshTokenAndReadsTheAnswer() = runTest {
        val google = FakeGoogle(ok("""{"access_token":"access-2","expires_in":3599}"""))

        assertEquals(GoogleDeviceAuth.Refresh.Granted("access-2"), auth(google).refresh("refresh-1"))
        assertEquals(
            mapOf(
                "client_id" to "client-id",
                "client_secret" to "client-secret",
                "refresh_token" to "refresh-1",
                "grant_type" to "refresh_token",
            ),
            google.requests.single().second,
        )

        // invalid_grant: the access was removed in the Google account, or the token is no longer valid
        assertEquals(GoogleDeviceAuth.Refresh.Revoked, GoogleDeviceAuth.parseRefresh(googleError(400, "invalid_grant")))
        assertEquals(
            GoogleDeviceAuth.Refresh.Failed("invalid_client"),
            GoogleDeviceAuth.parseRefresh(googleError(401, "invalid_client")),
        )
    }

    @Test
    fun revokeSendsTheTokenToGoogle() = runTest {
        val google = FakeGoogle(GoogleDeviceAuth.Reply(200, ""), googleError(400, "invalid_token"))

        assertTrue(auth(google).revoke("refresh-1"))
        assertFalse(auth(google).revoke("refresh-1"))
        assertEquals("https://oauth2.googleapis.com/revoke" to mapOf("token" to "refresh-1"), google.requests.first())
    }
}
