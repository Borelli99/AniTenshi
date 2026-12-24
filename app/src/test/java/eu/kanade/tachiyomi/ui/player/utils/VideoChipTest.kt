package eu.kanade.tachiyomi.ui.player.utils

import eu.kanade.tachiyomi.ui.player.utils.VideoChip.alignedTo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VideoChipTest {

    @Test
    fun `a codec that chips don't read has no type`() {
        assertEquals("video/avc", VideoChip.mimeTypeOf("h264"))
        assertEquals("video/hevc", VideoChip.mimeTypeOf("hevc"))
        assertNull(VideoChip.mimeTypeOf("mjpeg"))
    }

    @Test
    fun `an odd size is rounded up like decoders do`() {
        assertEquals(1088, 1080.alignedTo(16))
        assertEquals(1080, 1080.alignedTo(2))
        assertEquals(1440, 1440.alignedTo(1))
        assertEquals(720, 719.alignedTo(2))
    }

    @Test
    fun `Android's own decoders use the processor`() {
        assertTrue(VideoChip.isAndroidSoftwareDecoder("OMX.google.h264.decoder"))
        assertTrue(VideoChip.isAndroidSoftwareDecoder("c2.android.avc.decoder"))
        assertFalse(VideoChip.isAndroidSoftwareDecoder("OMX.MTK.VIDEO.DECODER.AVC"))
        assertFalse(VideoChip.isAndroidSoftwareDecoder("c2.qti.avc.decoder"))
    }
}
