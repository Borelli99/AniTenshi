package eu.kanade.tachiyomi.data.track.kitsu

import eu.kanade.tachiyomi.data.track.kitsu.dto.KitsuOAuth
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.util.Collections
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.time.Clock

class KitsuInterceptorTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val refreshes = Collections.synchronizedList(mutableListOf<Request>())
    private val authorizations = Collections.synchronizedList(mutableListOf<String?>())

    @Test
    fun `requests that find the token expired together refresh it once`() {
        val kitsu = kitsuWith(expired)
        val client = client(kitsu, refreshCode = 200)
        val pool = Executors.newFixedThreadPool(6)
        try {
            pool.invokeAll(List(6) { Callable { client.get() } }).forEach { it.get() }
        } finally {
            pool.shutdownNow()
        }

        assertEquals(1, refreshes.size)
        assertEquals(List(6) { "Bearer new" }, authorizations.toList())
        verify(exactly = 1) { kitsu.saveToken(match { it?.accessToken == "new" }) }
    }

    @Test
    fun `a refused refresh says that the session ended instead of asking as a guest`() {
        val error = assertThrows(IOException::class.java) { client(kitsuWith(expired), refreshCode = 401).get() }

        assertTrue(error.message!!.contains("log in again"))
        assertTrue(authorizations.isEmpty())
    }

    @Test
    fun `a server problem during the refresh doesn't end the session`() {
        client(kitsuWith(expired), refreshCode = 503).get()

        assertEquals(listOf<String?>("Bearer old"), authorizations.toList())
    }

    @Test
    fun `a valid token is used as it is`() {
        client(kitsuWith(expired.copy(createdAt = Clock.System.now().epochSeconds)), refreshCode = 200).get()

        assertTrue(refreshes.isEmpty())
        assertEquals(listOf<String?>("Bearer old"), authorizations.toList())
    }

    private val expired = KitsuOAuth(accessToken = "old", createdAt = 0L, expiresIn = 86_400L, refreshToken = "refresh")

    private fun kitsuWith(token: KitsuOAuth) = mockk<Kitsu>(relaxed = true) { every { restoreToken() } returns token }

    private fun OkHttpClient.get() = newCall(Request.Builder().url("https://kitsu.test/library").build()).execute().close()

    private fun client(kitsu: Kitsu, refreshCode: Int) = OkHttpClient.Builder()
        .addInterceptor(KitsuInterceptor(kitsu, json))
        .addInterceptor(
            Interceptor { chain ->
                val request = chain.request()
                val isRefresh = request.url.encodedPath.endsWith("/token")
                if (isRefresh) {
                    refreshes += request
                    Thread.sleep(50)
                } else {
                    authorizations += request.header("Authorization")
                }
                val now = Clock.System.now().epochSeconds
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (isRefresh) refreshCode else 200)
                    .message("")
                    .body(
                        """{"access_token":"new","created_at":$now,"expires_in":86400,"refresh_token":"next"}"""
                            .toResponseBody("application/json".toMediaType()),
                    )
                    .build()
            },
        )
        .build()
}
