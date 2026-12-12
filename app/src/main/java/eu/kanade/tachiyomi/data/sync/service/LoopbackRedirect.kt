package eu.kanade.tachiyomi.data.sync.service

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.io.BufferedReader
import java.io.Closeable
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLDecoder

/**
 * AniTenshi: the small server on the device's own address (http://127.0.0.1:port) where Google sends the browser
 * back after the sign-in ([GoogleBrowserAuth]). It waits for the one request that carries Google's answer for this
 * sign-in, answers the browser with a short page in the app's language ([Pages]) and closes. Nothing leaves the
 * device: only the browser on the same device can reach it.
 */
class LoopbackRedirect private constructor(
    private val server: ServerSocket,
    private val pages: Pages,
) : Closeable {

    /** The texts of the page the browser shows afterwards: after the sign-in, or after a refusal. */
    class Pages(val done: String, val refused: String)

    /** How the wait ended. */
    sealed interface Answer {
        /** The one-time code to trade for the tokens. */
        data class Code(val code: String) : Answer

        /** Google's error, `access_denied` when the person cancelled. */
        data class Refused(val error: String) : Answer

        /** No answer in time, or the wait was stopped. */
        data object NoAnswer : Answer
    }

    /** What one request of the browser is. */
    internal sealed interface Request {
        data class Code(val code: String) : Request
        data class Refused(val error: String) : Request

        /** An answer, but for another sign-in: not trusted. */
        data object WrongState : Request

        /** Anything else (an icon, an empty connection). */
        data object Other : Request
    }

    /** The address to give Google as redirect. */
    val redirectUri: String = "http://127.0.0.1:${server.localPort}"

    /**
     * Waits up to [timeoutMillis] for Google's answer carrying [state]. Requests with another state are refused and
     * the wait goes on. Cancelling the caller closes the server and ends the wait.
     */
    suspend fun awaitAnswer(state: String, timeoutMillis: Int = WAIT_MILLIS): Answer = coroutineScope {
        val waiting = async(Dispatchers.IO) { awaitBlocking(state, timeoutMillis) }
        try {
            waiting.await()
        } catch (e: CancellationException) {
            // accept() doesn't notice cancellation: closing the server unblocks it
            close()
            throw e
        }
    }

    override fun close() {
        runCatching { server.close() }
    }

    private fun awaitBlocking(state: String, timeoutMillis: Int): Answer {
        val deadline = System.currentTimeMillis() + timeoutMillis
        repeat(MAX_CONNECTIONS) {
            val left = deadline - System.currentTimeMillis()
            if (left <= 0) return Answer.NoAnswer
            server.soTimeout = left.toInt()
            val connection = try {
                server.accept()
            } catch (_: SocketTimeoutException) {
                return Answer.NoAnswer
            } catch (_: IOException) {
                // Closed: the wait was stopped
                return Answer.NoAnswer
            }
            connection.use {
                when (val request = parseRequest(readRequestLine(it), state)) {
                    is Request.Code -> {
                        respond(it, "200 OK", page(pages.done))
                        return Answer.Code(request.code)
                    }

                    is Request.Refused -> {
                        respond(it, "200 OK", page(pages.refused))
                        return Answer.Refused(request.error)
                    }

                    Request.WrongState -> respond(it, "400 Bad Request", "")

                    Request.Other -> respond(it, "404 Not Found", "")
                }
            }
        }
        return Answer.NoAnswer
    }

    /** The request line ("GET /?code=…&state=… HTTP/1.1"), or null when the browser sent nothing in time. */
    private fun readRequestLine(connection: Socket): String? {
        connection.soTimeout = READ_REQUEST_MILLIS
        return runCatching {
            BufferedReader(InputStreamReader(connection.getInputStream(), Charsets.UTF_8)).readLine()
        }.getOrNull()
    }

    private fun respond(connection: Socket, status: String, body: String) {
        runCatching {
            val bytes = body.toByteArray(Charsets.UTF_8)
            val head = "HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
            connection.getOutputStream().apply {
                write(head.toByteArray(Charsets.US_ASCII))
                write(bytes)
                flush()
            }
        }
    }

    companion object {
        /** How long the app waits for the sign-in: typing with a remote control takes a while. */
        const val WAIT_MILLIS = 10 * 60_000

        /** How long one browser connection may take to send its request line. */
        private const val READ_REQUEST_MILLIS = 10_000

        /** Browsers can open a few extra connections (pre-connect, icon); this many are tolerated. */
        private const val MAX_CONNECTIONS = 20

        private const val BACKLOG = 10

        /** Starts listening on a free port of 127.0.0.1. Throws [IOException] when no port can be opened. */
        fun open(pages: Pages): LoopbackRedirect {
            return LoopbackRedirect(ServerSocket(0, BACKLOG, InetAddress.getByName("127.0.0.1")), pages)
        }

        /** Reads one request of the browser: Google's answer only counts with this sign-in's [state]. */
        internal fun parseRequest(requestLine: String?, state: String): Request {
            val target = requestLine?.split(' ')?.getOrNull(1) ?: return Request.Other
            val query = target.substringAfter('?', missingDelimiterValue = "")
            if (query.isEmpty()) return Request.Other
            val params = query.split('&').mapNotNull { pair ->
                val name = pair.substringBefore('=')
                val value = pair.substringAfter('=', missingDelimiterValue = "")
                runCatching { decode(name) to decode(value) }.getOrNull()
            }.toMap()
            val code = params["code"]?.takeIf { it.isNotEmpty() }
            val error = params["error"]?.takeIf { it.isNotEmpty() }
            if (code == null && error == null) return Request.Other
            if (params["state"] != state) return Request.WrongState
            return code?.let { Request.Code(it) } ?: Request.Refused(error.orEmpty())
        }

        /** The page the browser shows: [text] in the app's colours, big enough to read from the sofa. */
        internal fun page(text: String): String {
            val safeText = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            return """
                <!DOCTYPE html><html><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1"><title>AniTenshi</title></head>
                <body style="background:#100B2C;color:#F6F2EA;font-family:sans-serif;display:flex;
                align-items:center;justify-content:center;height:90vh;margin:0;text-align:center;padding:24px">
                <p style="font-size:28px;line-height:1.4">$safeText</p></body></html>
            """.trimIndent()
        }

        private fun decode(text: String): String = URLDecoder.decode(text, "UTF-8")
    }
}
