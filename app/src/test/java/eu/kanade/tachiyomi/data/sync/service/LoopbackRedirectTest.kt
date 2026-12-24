package eu.kanade.tachiyomi.data.sync.service

import eu.kanade.tachiyomi.data.sync.service.LoopbackRedirect.Answer
import eu.kanade.tachiyomi.data.sync.service.LoopbackRedirect.Request
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URI

class LoopbackRedirectTest {

    private val pages = LoopbackRedirect.Pages(done = "Signed in. Go back.", refused = "Not completed. Go back.")

    @Test
    fun answerWithThisStateCarriesTheCode() {
        assertEquals(
            Request.Code("4/0Abc-def"),
            LoopbackRedirect.parseRequest("GET /?state=s1&code=4%2F0Abc-def&scope=x HTTP/1.1", "s1"),
        )
    }

    @Test
    fun cancelledSignInIsRefused() {
        assertEquals(
            Request.Refused("access_denied"),
            LoopbackRedirect.parseRequest("GET /?error=access_denied&state=s1 HTTP/1.1", "s1"),
        )
    }

    @Test
    fun answerForAnotherSignInIsNotTrusted() {
        assertEquals(Request.WrongState, LoopbackRedirect.parseRequest("GET /?code=c1&state=other HTTP/1.1", "s1"))
        assertEquals(Request.WrongState, LoopbackRedirect.parseRequest("GET /?code=c1 HTTP/1.1", "s1"))
        assertEquals(Request.WrongState, LoopbackRedirect.parseRequest("GET /?error=access_denied HTTP/1.1", "s1"))
    }

    @Test
    fun otherRequestsAreIgnored() {
        assertEquals(Request.Other, LoopbackRedirect.parseRequest("GET /favicon.ico HTTP/1.1", "s1"))
        assertEquals(Request.Other, LoopbackRedirect.parseRequest("GET /?state=s1 HTTP/1.1", "s1"))
        assertEquals(Request.Other, LoopbackRedirect.parseRequest("GET /?code=&state=s1 HTTP/1.1", "s1"))
        assertEquals(Request.Other, LoopbackRedirect.parseRequest("", "s1"))
        assertEquals(Request.Other, LoopbackRedirect.parseRequest(null, "s1"))
    }

    @Test
    fun pageEscapesItsText() {
        val page = LoopbackRedirect.page("<b>AniTenshi</b> & co")

        assertTrue(page.contains("&lt;b&gt;AniTenshi&lt;/b&gt; &amp; co"))
        assertFalse(page.contains("<b>"))
    }

    @Test
    fun serverListensOnlyOnTheDeviceAddress() {
        LoopbackRedirect.open(pages).use { redirect ->
            assertTrue(Regex("http://127\\.0\\.0\\.1:\\d+").matches(redirect.redirectUri))
        }
    }

    @Test
    fun browserComingBackWithTheCodeEndsTheWaitAndSeesThePage() = runBlocking {
        LoopbackRedirect.open(pages).use { redirect ->
            val answer = async(Dispatchers.IO) { redirect.awaitAnswer("s1", timeoutMillis = 10_000) }

            // A browser may ask for its icon first, or come back with an answer of another sign-in
            assertEquals(404, get("${redirect.redirectUri}/favicon.ico").first)
            assertEquals(400, get("${redirect.redirectUri}/?code=stolen&state=other").first)
            val (status, body) = get("${redirect.redirectUri}/?state=s1&code=4%2F0Abc")

            assertEquals(200, status)
            assertTrue(body.contains("Signed in. Go back."))
            assertEquals(Answer.Code("4/0Abc"), withTimeout(5_000) { answer.await() })
        }
    }

    @Test
    fun refusalEndsTheWaitWithGooglesError() = runBlocking {
        LoopbackRedirect.open(pages).use { redirect ->
            val answer = async(Dispatchers.IO) { redirect.awaitAnswer("s1", timeoutMillis = 10_000) }

            val (status, body) = get("${redirect.redirectUri}/?error=access_denied&state=s1")

            assertEquals(200, status)
            assertTrue(body.contains("Not completed. Go back."))
            assertEquals(Answer.Refused("access_denied"), withTimeout(5_000) { answer.await() })
        }
    }

    @Test
    fun noAnswerInTime() = runBlocking {
        LoopbackRedirect.open(pages).use { redirect ->
            assertEquals(Answer.NoAnswer, redirect.awaitAnswer("s1", timeoutMillis = 200))
        }
    }

    @Test
    fun cancellingTheWaitClosesTheServer() = runBlocking<Unit> {
        val redirect = LoopbackRedirect.open(pages)
        val port = URI(redirect.redirectUri).port
        val waiting = async(Dispatchers.IO) { redirect.awaitAnswer("s1", timeoutMillis = 60_000) }
        delay(200)

        withTimeout(5_000) {
            waiting.cancel()
            waiting.join()
        }

        assertTrue(waiting.isCancelled)
        assertThrows(IOException::class.java) { Socket("127.0.0.1", port).close() }
    }

    /** One request like the browser's: the status and the page. */
    private suspend fun get(url: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            val status = connection.responseCode
            val stream = if (status < 400) connection.inputStream else connection.errorStream
            status to (stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } finally {
            connection.disconnect()
        }
    }
}
