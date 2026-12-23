package eu.kanade.tachiyomi.network.interceptor

import eu.kanade.tachiyomi.network.NetworkPreferences
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.InMemoryPreferenceStore.InMemoryPreference

class FlareSolverrInterceptorTest {

    private val request = Request.Builder().url("https://example.org/video").build()
    private var asked = 0

    private fun response(code: Int, vararg headers: Pair<String, String>) = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("")
        .apply { headers.forEach { (name, value) -> header(name, value) } }
        .body("".toResponseBody())
        .build()

    private fun interceptor(enabled: Boolean = true) = FlareSolverrInterceptor(
        preferences = NetworkPreferences(
            InMemoryPreferenceStore(sequenceOf(InMemoryPreference("enable_flare_solverr", enabled, false))),
        ),
        json = Json,
        // Asked for only when the request goes to FlareSolverr
        clientProvider = {
            asked++
            error("sent to FlareSolverr")
        },
        cookieJar = mockk(),
    )

    private fun chainOf(response: Response) = mockk<Interceptor.Chain> {
        every { request() } returns request
        every { proceed(any()) } returns response
    }

    @Test
    fun `a refusal by the site itself comes back as it is`() {
        val refusal = response(403, "Server" to "cloudflare")

        assertSame(refusal, interceptor().intercept(chainOf(refusal)))
        assertEquals(0, asked)
    }

    @Test
    fun `a Cloudflare challenge goes to FlareSolverr`() {
        val challenge = response(403, "Server" to "cloudflare", "cf-mitigated" to "challenge")

        assertThrows(IOException::class.java) { interceptor().intercept(chainOf(challenge)) }
        assertEquals(1, asked)
    }

    @Test
    fun `nothing goes to FlareSolverr while it is off`() {
        val challenge = response(403, "Server" to "cloudflare", "cf-mitigated" to "challenge")

        assertSame(challenge, interceptor(enabled = false).intercept(chainOf(challenge)))
        assertEquals(0, asked)
    }
}
