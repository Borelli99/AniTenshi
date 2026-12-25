package eu.kanade.tachiyomi.ui.player.cache

import kotlinx.coroutines.runBlocking
import okhttp3.Headers.Companion.headersOf
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

class VideoCacheProxyTest {

    @TempDir
    lateinit var dir: File

    private val cachedContent = ByteArray(30) { it.toByte() }

    // Same size as the cached video, other bytes: a different file behind the new link.
    private val newContent = ByteArray(30) { (100 + it).toByte() }

    @Test
    fun `a new link of the same size isn't trusted when the cached start is missing`() {
        val store = VideoCacheStore(dir, { Long.MAX_VALUE }, blockSize = 10)
        store.resource(CACHE_KEY).apply {
            writeInfo(CachedResourceInfo(cachedContent.size.toLong(), "video/mp4", "https://cdn.example/old.mp4"))
            writeBlock(1, cachedContent.copyOfRange(10, 20), 10)
        }
        // Its server runs on a daemon thread, so it doesn't outlive the test run.
        val videoProxy = VideoCacheProxy(upstreamServing(newContent), store)

        val proxyUrl = videoProxy.proxyUrl("https://cdn.example/new.mp4", CACHE_KEY)!!
        // Seeking into the cached block, the stale bytes would be served from disk.
        val request = Request.Builder().url(proxyUrl).header("Range", "bytes=10-19").build()
        val played = OkHttpClient().newCall(request).execute().use { it.body.bytes() }

        assertArrayEquals(newContent.copyOfRange(10, 20), played)
    }

    @Test
    fun `reading goes on when the server answers a range with the whole file`() {
        val store = VideoCacheStore(dir, { Long.MAX_VALUE }, blockSize = 10)
        val url = "http://localhost:4000/segment.ts"
        store.resource(CACHE_KEY).apply {
            writeInfo(CachedResourceInfo(cachedContent.size.toLong(), "video/mp4", url))
            writeBlock(0, cachedContent.copyOfRange(0, 10), 10)
        }
        val videoProxy = VideoCacheProxy(upstreamServing(cachedContent, ignoresRange = true), store)

        val proxyUrl = videoProxy.proxyUrl(url, CACHE_KEY)!!
        val played = OkHttpClient().newCall(Request.Builder().url(proxyUrl).build()).execute()
            .use { it.body.bytes() }

        assertArrayEquals(cachedContent, played)
    }

    @Test
    fun `a video without sound is given together with its languages`() = runBlocking<Unit> {
        val media = "#EXTM3U\n#EXTINF:4,\npart.ts\n#EXT-X-ENDLIST\n"
        val asked = CopyOnWriteArrayList<Pair<String, String?>>()
        val videoProxy = VideoCacheProxy(
            answering { request ->
                asked += request.url.encodedPath to request.header("Referer")
                media.takeUnless { request.url.encodedPath == "/gone.m3u8" }
            },
            VideoCacheStore(dir, { Long.MAX_VALUE }, blockSize = 10),
        )

        val url = videoProxy.playlistWithAudio(
            "https://cdn.example/video.m3u8",
            listOf("it", "gone", "en").map { HlsAudio("https://cdn.example/$it.m3u8", it, it) },
            headersOf("Referer", "https://site.example/"),
        )!!
        val playlist = read(url)
        val audioUrls = Regex("URI=\"([^\"]+)\"").findAll(playlist).map { it.groupValues[1] }.toList()

        assertEquals(listOf("it.m3u8", "en.m3u8"), audioUrls.map { it.substringAfterLast('/') })
        assertEquals("video.m3u8", playlist.trim().lines().last().substringAfterLast('/'))
        // What's listed goes through the proxy too, with the headers the host wants
        assertTrue(read(audioUrls.first()).contains("http://127.0.0.1"))
        assertEquals(setOf("https://site.example/"), asked.map { it.second }.toSet())
    }

    @Test
    fun `a video that can't be joined with its languages is left as it is`() = runBlocking<Unit> {
        val media = "#EXTM3U\n#EXTINF:4,\npart.ts\n"
        val withItsOwnAudio = "#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"a\",NAME=\"x\",URI=\"x.m3u8\"\n" +
            "#EXT-X-STREAM-INF:BANDWIDTH=1,AUDIO=\"a\"\nv.m3u8\n"
        val videoProxy = VideoCacheProxy(
            answering { request ->
                when (request.url.encodedPath) {
                    "/film.mp4", "/track.m4a" -> "not a playlist"
                    "/master.m3u8" -> withItsOwnAudio
                    else -> media
                }
            },
            VideoCacheStore(dir, { Long.MAX_VALUE }, blockSize = 10),
        )
        suspend fun joined(video: String, audio: String) = videoProxy.playlistWithAudio(
            "https://cdn.example/$video",
            listOf(HlsAudio("https://cdn.example/$audio", "Italian", "it")),
            headersOf(),
        )

        assertNull(joined("film.mp4", "it.m3u8"))
        assertNull(joined("video.m3u8", "track.m4a"))
        assertNull(joined("master.m3u8", "it.m3u8"))
        assertNotNull(joined("video.m3u8", "it.m3u8"))
    }

    @Test
    fun `the start of the picture and of the first language is ready before the player asks for it`() =
        runBlocking<Unit> {
            val asked = CopyOnWriteArrayList<String>()
            val videoProxy = VideoCacheProxy(
                answering { request ->
                    val path = request.url.encodedPath
                    asked += path
                    when {
                        path == "/master.m3u8" -> "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nvideo.m3u8\n"
                        path.endsWith(".m3u8") -> media(path.removeSurrounding("/", ".m3u8"))
                        else -> "bytes of $path"
                    }
                },
                VideoCacheStore(dir, { Long.MAX_VALUE }, blockSize = 10),
                // As in incognito mode
                cachingEnabled = { false },
            )
            val url = videoProxy.playlistWithAudio(
                "https://cdn.example/master.m3u8",
                listOf("it", "en").map { HlsAudio("https://cdn.example/$it.m3u8", it, it) },
                headersOf(),
            )!!
            val playlist = read(url)
            val italian = Regex("URI=\"([^\"]+)\"").find(playlist)!!.groupValues[1]
            val video = playlist.trim().lines().last()
            fun parts(list: String) = read(list).lines().filter { it.startsWith("http") }
            asked.clear()

            assertEquals("bytes of /it0.ts", read(parts(italian).first()))
            assertEquals("bytes of /video0.ts", read(parts(video).first()))
            assertEquals("of", read(parts(video).first(), range = "bytes=6-7"))
            assertEquals(emptyList<String>(), asked)

            assertEquals("bytes of /video1.ts", read(parts(video)[1]))
            assertEquals(listOf("/video1.ts"), asked)

            videoProxy.forgetStart()
            assertEquals("bytes of /it0.ts", read(parts(italian).first()))
            assertEquals(listOf("/video1.ts", "/it.m3u8", "/it0.ts"), asked)
            assertEquals(emptyList<File>(), dir.walk().filter { it.isFile }.toList())
        }

    @Test
    fun `the sound isn't made ready alone when the picture can't be`() = runBlocking<Unit> {
        val asked = CopyOnWriteArrayList<String>()
        val videoProxy = VideoCacheProxy(
            answering { request ->
                val path = request.url.encodedPath
                asked += path
                when {
                    path.endsWith(".m3u8") -> media(path.removeSurrounding("/", ".m3u8"))
                    path == "/video0.ts" -> null
                    else -> "bytes of $path"
                }
            },
            VideoCacheStore(dir, { Long.MAX_VALUE }, blockSize = 10),
            cachingEnabled = { false },
        )
        val url = videoProxy.playlistWithAudio(
            "https://cdn.example/video.m3u8",
            listOf(HlsAudio("https://cdn.example/it.m3u8", "it", "it")),
            headersOf(),
        )!!
        val italian = Regex("URI=\"([^\"]+)\"").find(read(url))!!.groupValues[1]
        asked.clear()

        assertEquals("bytes of /it0.ts", read(read(italian).lines().first { it.startsWith("http") }))
        assertEquals(listOf("/it.m3u8", "/it0.ts"), asked)
    }

    @Test
    fun `subtitles are served as SubRip, read with the headers of the video`() = runBlocking<Unit> {
        val asked = mutableListOf<String?>()
        val videoProxy = VideoCacheProxy(
            answering { request ->
                asked += request.header("Referer")
                when (request.url.encodedPath) {
                    "/it.vtt" -> "WEBVTT\n\n00:01.000 --> 00:02.000\nPerché così è\n"
                    "/page" -> "<html></html>"
                    else -> null
                }
            },
            VideoCacheStore(dir, { Long.MAX_VALUE }, blockSize = 10),
        )
        suspend fun subrip(name: String) =
            videoProxy.subtitlesAsSubrip("https://cdn.example/$name", headersOf("Referer", "https://site.example/"))

        val url = subrip("it.vtt")!!
        assertTrue(url.startsWith("http://127.0.0.1") && url.endsWith(".srt"))
        assertEquals("1\n00:00:01,000 --> 00:00:02,000\nPerché così è\n", read(url))
        assertNull(subrip("page"))
        assertNull(subrip("gone.vtt"))
        assertEquals(setOf<String?>("https://site.example/"), asked.toSet())
    }

    @Test
    fun `a playlist is also served at a link that doesn't end like one`() = runBlocking<Unit> {
        val videoProxy = VideoCacheProxy(
            answering { "#EXTM3U\n#EXTINF:4,\npart.ts\n" },
            VideoCacheStore(dir, { Long.MAX_VALUE }, blockSize = 10),
        )
        val url = videoProxy.proxyUrl("https://cdn.example/video.m3u8", requiredHeaders = headersOf())!!
        val plain = videoProxy.withoutPlaylistName(url)

        assertTrue(plain.endsWith("video.m3u8/video"))
        assertEquals(read(url), read(plain))
        val film = videoProxy.proxyUrl("https://cdn.example/film.mp4", requiredHeaders = headersOf())!!
        assertEquals(film, videoProxy.withoutPlaylistName(film))
        // The links of others don't answer there
        assertEquals("https://cdn.example/a.m3u8", videoProxy.withoutPlaylistName("https://cdn.example/a.m3u8"))
    }

    private fun read(url: String, range: String? = null): String {
        val request = Request.Builder().url(url).apply { range?.let { header("Range", it) } }.build()
        return OkHttpClient().newCall(request).execute().use { it.body.string() }
    }

    private fun media(name: String) =
        "#EXTM3U\n#EXTINF:4,\n${name}0.ts\n#EXTINF:4,\n${name}1.ts\n#EXT-X-ENDLIST\n"

    // Answers with the text given for a request, or 404 when there's none.
    private fun answering(text: (Request) -> String?): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(
            Interceptor { chain ->
                val body = text(chain.request())
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).message("")
                    .code(if (body == null) 404 else 200)
                    .body(body.orEmpty().toResponseBody("text/plain".toMediaType()))
                    .build()
            },
        )
        .build()

    // Answers HEAD and range requests for [content] the way video hosts do, without a network.
    private fun upstreamServing(
        content: ByteArray,
        ignoresRange: Boolean = false,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(
            Interceptor { chain ->
                val request = chain.request()
                val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("")
                if (request.method == "HEAD") {
                    return@Interceptor response.code(200)
                        .header("Content-Length", content.size.toString())
                        .body(ByteArray(0).toResponseBody(VIDEO))
                        .build()
                }
                if (ignoresRange) {
                    return@Interceptor response.code(200).body(content.toResponseBody(VIDEO)).build()
                }
                val range = request.header("Range")?.let(ByteRange::parse) ?: ByteRange(0, null)
                val end = minOf(range.end ?: content.lastIndex.toLong(), content.lastIndex.toLong())
                response.code(206)
                    .header("Content-Range", "bytes ${range.start}-$end/${content.size}")
                    .body(content.copyOfRange(range.start.toInt(), end.toInt() + 1).toResponseBody(VIDEO))
                    .build()
            },
        )
        .build()

    companion object {
        private const val CACHE_KEY = "source|episode|Voe|Voe"
        private val VIDEO = "video/mp4".toMediaType()
    }
}
