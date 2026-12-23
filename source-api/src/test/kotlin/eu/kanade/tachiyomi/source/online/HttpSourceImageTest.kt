package eu.kanade.tachiyomi.source.online

import eu.kanade.tachiyomi.source.model.Page
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class HttpSourceImageTest {

    /** Sends the start of an image and then nothing more, as a stalled connection does. */
    @Test
    fun `cancelling a stalled image ends its read at once`() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            thread(isDaemon = true) {
                server.accept().run {
                    getInputStream().bufferedReader().run { while (readLine().isNotEmpty()) Unit }
                    getOutputStream().run {
                        write("HTTP/1.1 200 OK\r\nContent-Length: 1000\r\n\r\nstart".toByteArray())
                        flush()
                    }
                }
            }
            val source = mockk<HttpSource> {
                every { client } returns OkHttpClient()
                every { this@mockk["imageRequest"](any<Page>(), any<Long>()) } returns
                    Request.Builder().url("http://127.0.0.1:${server.localPort}/image").build()
                coEvery { getImage(any(), any()) } coAnswers { callOriginal() }
            }

            runBlocking(Dispatchers.IO) {
                val reading = CompletableDeferred<Unit>()
                val failure = CompletableDeferred<Throwable?>()
                val job = async {
                    val body = source.getImage(Page(0, imageUrl = "image"), 0L).body.source()
                    assertEquals("start", body.readUtf8(5))
                    reading.complete(Unit)
                    failure.complete(runCatching { body.readByte() }.exceptionOrNull())
                }
                withTimeout(5.seconds) { reading.await() }
                delay(100.milliseconds)
                assertTrue(failure.isActive)

                job.cancel()

                // The read timeout is 10 seconds
                assertTrue(withTimeout(2.seconds) { failure.await() } is IOException)
            }
        }
    }
}
