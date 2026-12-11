package eu.kanade.tachiyomi.ui.player.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * AniTenshi: after a seek the video restarted a second or two before the audio when the audio was a
 * separate file. Then every seek is exact; audio inside the video file keeps the precise seeking setting.
 */
class SeekFlagsTest {

    @Test
    fun `separate audio always seeks exactly`() {
        assertEquals("relative+exact", SeekFlags.relative(precise = false, separateAudio = true))
        assertEquals("relative+exact", SeekFlags.relative(precise = true, separateAudio = true))
        assertEquals("absolute+exact", SeekFlags.absolute(precise = false, separateAudio = true))
        assertEquals("absolute+exact", SeekFlags.absolute(precise = true, separateAudio = true))
    }

    @Test
    fun `audio inside the video keeps the precise seeking setting`() {
        assertEquals("relative", SeekFlags.relative(precise = false, separateAudio = false))
        assertEquals("relative+exact", SeekFlags.relative(precise = true, separateAudio = false))
        assertEquals("absolute+keyframes", SeekFlags.absolute(precise = false, separateAudio = false))
        assertEquals("absolute", SeekFlags.absolute(precise = true, separateAudio = false))
    }
}
