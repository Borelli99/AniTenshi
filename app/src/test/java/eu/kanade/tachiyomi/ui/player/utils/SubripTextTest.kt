package eu.kanade.tachiyomi.ui.player.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SubripTextTest {

    @Test
    fun `WebVTT keeps its times and its text`() {
        val vtt = """
            WEBVTT
            X-TIMESTAMP-MAP=LOCAL:00:00:00.000,MPEGTS:0

            STYLE
            ::cue { color: white }

            NOTE nothing to see

            intro
            00:01.500 --> 00:03.000 align:middle line:90%
            <v Anna><i.loud>Perché</i> <c.yellow>no</c>?</v>
            Tom &amp; Jerry

            01:02:03.004 --> 01:02:05.000
            - Così.
        """.trimIndent()

        assertEquals(
            """
            1
            00:00:01,500 --> 00:00:03,000
            <i>Perché</i> no?
            Tom & Jerry

            2
            01:02:03,004 --> 01:02:05,000
            - Così.

            """.trimIndent(),
            SubripText.from(vtt.replace("\n", "\r\n")),
        )
    }

    @Test
    fun `SubRip stays as it is, but for the tags players show as text`() {
        val srt = "\uFEFF1\n00:00:01,000 --> 00:00:02,000\n{\\an8}3 < 5 <font color=\"#fff\">e</font> <b>basta</b>\n"

        assertEquals("1\n00:00:01,000 --> 00:00:02,000\n3 < 5 e <b>basta</b>\n", SubripText.from(srt))
    }

    @Test
    fun `ASS gives its lines without comments, drawings and effects`() {
        val ass = """
            [Script Info]
            ScriptType: v4.00+

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Comment: 0,0:00:01.00,0:00:09.00,Default,,0,0,0,,un commento
            Dialogue: 0,0:00:05.25,0:00:06.00,Default,,0,0,0,,{\i1}Sì, certo{\i0}\Nva\hbene
            Dialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,{\p1\pos(1,1)}m 0 0 l 100 0{\p0}
            Dialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,{\pos(320,40)}Ciao
        """.trimIndent()

        assertEquals(
            "1\n00:00:01,000 --> 00:00:02,000\nCiao\n\n2\n00:00:05,250 --> 00:00:06,000\nSì, certo\nva bene\n",
            SubripText.from(ass),
        )
    }

    @Test
    fun `texts shown together are joined, and a repeated one is shown once`() {
        fun line(start: Int, end: Int, text: String) =
            "Dialogue: 0,0:00:0$start.00,0:00:0$end.00,Default,,0,0,0,,$text"
        val ass = listOf("[Events]", line(1, 5, "Parlo"), line(2, 3, "CARTELLO"), line(3, 4, "CARTELLO"))

        assertEquals(
            "1\n00:00:01,000 --> 00:00:02,000\nParlo\n\n" +
                "2\n00:00:02,000 --> 00:00:04,000\nParlo\nCARTELLO\n\n" +
                "3\n00:00:04,000 --> 00:00:05,000\nParlo\n",
            SubripText.from(ass.joinToString("\n")),
        )
    }

    @Test
    fun `what isn't a subtitle gives nothing`() {
        assertNull(SubripText.from("#EXTM3U\n#EXTINF:4,\npart.vtt\n"))
        assertNull(SubripText.from("<html>404</html>"))
        assertNull(SubripText.from("WEBVTT\n"))
    }
}
