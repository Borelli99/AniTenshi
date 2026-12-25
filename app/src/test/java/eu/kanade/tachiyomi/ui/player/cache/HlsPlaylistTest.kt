package eu.kanade.tachiyomi.ui.player.cache

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HlsPlaylistTest {

    private val base = "https://cdn.example/hls/720/index.m3u8?token=abc".toHttpUrl()

    @Test
    fun `segments keys and variants are sent through the proxy`() {
        val playlist = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="key.bin",IV=0x1
            #EXT-X-MAP:URI="/init.mp4"
            #EXTINF:4.0,
            seg-1.ts?token=abc

            #EXTINF:4.0,
            https://other.example/seg-2.ts
        """.trimIndent()

        val rewritten = HlsPlaylist.rewrite(playlist, base) { url, _ -> "proxy:$url" }

        assertEquals(
            """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="proxy:https://cdn.example/hls/720/key.bin",IV=0x1
            #EXT-X-MAP:URI="proxy:https://cdn.example/init.mp4"
            #EXTINF:4.0,
            proxy:https://cdn.example/hls/720/seg-1.ts?token=abc

            #EXTINF:4.0,
            proxy:https://other.example/seg-2.ts
            """.trimIndent(),
            rewritten,
        )
    }

    @Test
    fun `non http uris are kept`() {
        val playlist = "#EXT-X-KEY:METHOD=SAMPLE-AES,URI=\"skd://key\"\n#EXT-X-KEY:URI=\"data:text/plain;base64,AA==\""

        assertEquals(playlist, HlsPlaylist.rewrite(playlist, base) { url, _ -> "proxy:$url" })
    }

    @Test
    fun `playlists are recognized by type, extension or content`() {
        assertTrue(HlsPlaylist.isPlaylist("application/vnd.apple.mpegurl", "https://a.b/x".toHttpUrl()))
        assertTrue(HlsPlaylist.isPlaylist(null, "https://a.b/master.M3U8?x=1".toHttpUrl()))
        assertFalse(HlsPlaylist.isPlaylist("video/mp4", "https://a.b/video.mp4".toHttpUrl()))
        assertTrue(HlsPlaylist.startsLikePlaylist("\uFEFF#EXTM3U\n#EXT"))
        assertFalse(HlsPlaylist.startsLikePlaylist("\u0000\u0000\u0000 ftyp"))
    }

    @Test
    fun `only finished and master playlists are kept for offline use`() {
        assertTrue(HlsPlaylist.isStatic("#EXTM3U\n#EXTINF:4,\na.ts\n#EXT-X-ENDLIST"))
        assertTrue(HlsPlaylist.isStatic("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\n720.m3u8"))
        assertFalse(HlsPlaylist.isStatic("#EXTM3U\n#EXTINF:4,\nlive-1.ts"))
    }

    @Test
    fun `media segments are listed in order and master playlists have none`() {
        val media = "#EXTM3U\n#EXTINF:10,\nseg-1.ts\n#EXTINF:10,\nhttps://other.example/seg-2.ts\n#EXT-X-ENDLIST"
        val master = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\n720.m3u8"

        assertEquals(
            listOf("https://cdn.example/hls/720/seg-1.ts", "https://other.example/seg-2.ts"),
            HlsPlaylist.mediaSegments(media, base).map { it.toString() },
        )
        assertEquals(emptyList<Any>(), HlsPlaylist.mediaSegments(master, base))
    }

    @Test
    fun `the variant with the highest bandwidth is picked`() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=9000000,BANDWIDTH=800000,RESOLUTION=640x360
            360.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2800000,RESOLUTION=1280x720
            720.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1400000,RESOLUTION=854x480
            480.m3u8
        """.trimIndent()

        assertEquals("https://cdn.example/hls/720/720.m3u8", HlsPlaylist.highestVariant(master, base).toString())
        assertEquals(null, HlsPlaylist.highestVariant("#EXTM3U\n#EXTINF:10,\nseg-1.ts", base))
    }

    @Test
    fun `segments disguised as web pages, images or fonts are named after what they are`() {
        val fmp4 = "#EXTM3U\n#EXT-X-MAP:URI=\"init.html\"\n#EXTINF:4.0,\n000.html"
        val ts = "#EXTM3U\n#EXTINF:4.0,\nseg-1.jpg"
        val master = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nindex.php"

        assertEquals("000.mp4", HlsPlaylist.segmentFileName("000.html", fmp4))
        assertEquals("init.mp4", HlsPlaylist.segmentFileName("init.html", fmp4))
        assertEquals("seg-1.ts", HlsPlaylist.segmentFileName("seg-1.jpg", ts))
        assertEquals("seg-1-v1.mp4", HlsPlaylist.segmentFileName("seg-1-v1.woff2", fmp4))
        assertEquals("init-v1.mp4", HlsPlaylist.segmentFileName("init-v1.woff", fmp4))
        assertEquals("seg-1.m4s", HlsPlaylist.segmentFileName("seg-1.m4s", fmp4))
        assertEquals("key.bin", HlsPlaylist.segmentFileName("key.bin", fmp4))
        assertEquals("index.php", HlsPlaylist.segmentFileName("index.php", master))
    }

    @Test
    fun `only segments and the init section are media, keys are not`() {
        val playlist = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="key.html"
            #EXT-X-MAP:URI="init.html"
            #EXTINF:4.0,
            000.html
        """.trimIndent()

        val rewritten = HlsPlaylist.rewrite(playlist, base) { url, isMedia ->
            val name = url.pathSegments.last()
            if (isMedia) HlsPlaylist.segmentFileName(name, playlist) else name
        }

        assertEquals(
            """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="key.html"
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:4.0,
            000.mp4
            """.trimIndent(),
            rewritten,
        )
    }

    @Test
    fun `a media playlist starts from its first segment and what comes before it`() {
        val base = "https://cdn.example/a/index.m3u8".toHttpUrl()
        fun start(playlist: String) = HlsPlaylist.start(playlist, base).map { it.toString() }

        assertEquals(
            listOf("https://cdn.example/a/key", "https://cdn.example/a/init.mp4", "https://cdn.example/a/0.m4s"),
            start(
                "#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key\"\n#EXT-X-MAP:URI=\"init.mp4\"\n" +
                    "#EXTINF:4,\n0.m4s\n#EXT-X-KEY:METHOD=AES-128,URI=\"key2\"\n#EXTINF:4,\n1.m4s\n",
            ),
        )
        // The whole file isn't the start
        assertEquals(emptyList<String>(), start("#EXTM3U\n#EXTINF:4,\n#EXT-X-BYTERANGE:100@0\nall.ts\n"))
        assertEquals(emptyList<String>(), start("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nv.m3u8\n"))
        assertEquals(emptyList<String>(), start("#EXTM3U\n"))
    }

    @Test
    fun `the video and its languages go in one playlist, the first one being the default`() {
        val playlist = HlsPlaylist.withAudio(
            "http://proxy/video.m3u8",
            listOf(
                HlsAudio("http://proxy/it.m3u8", "Italian", "it"),
                HlsAudio("http://proxy/en.m3u8", "English \"5.1\"\n", "en"),
                HlsAudio("http://proxy/en2.m3u8", "Italian", null),
                HlsAudio("http://proxy/x.m3u8", "", null),
            ),
        )

        assertEquals(
            """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio",NAME="Italian",LANGUAGE="it",DEFAULT=YES,AUTOSELECT=YES,URI="http://proxy/it.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio",NAME="English  5.1",LANGUAGE="en",DEFAULT=NO,AUTOSELECT=YES,URI="http://proxy/en.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio",NAME="Italian 2",DEFAULT=NO,AUTOSELECT=YES,URI="http://proxy/en2.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio",NAME="Audio 4",DEFAULT=NO,AUTOSELECT=YES,URI="http://proxy/x.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=5000000,AUDIO="audio"
            http://proxy/video.m3u8

            """.trimIndent(),
            playlist,
        )
        assertTrue(HlsPlaylist.listsAudio(playlist))
        assertFalse(HlsPlaylist.listsAudio("#EXTM3U\n#EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID=\"s\"\n"))
    }
}
