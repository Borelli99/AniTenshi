package eu.kanade.tachiyomi.ui.reader.setting

import android.content.res.Configuration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ReaderOrientationTest {

    @Test
    fun `a vertical choice is refused only by a horizontal screen`() {
        val vertical = listOf(
            ReaderOrientation.PORTRAIT,
            ReaderOrientation.LOCKED_PORTRAIT,
            ReaderOrientation.REVERSE_PORTRAIT,
        )
        vertical.forEach {
            assertEquals(true, it.isShownBy(Configuration.ORIENTATION_PORTRAIT), it.name)
            assertEquals(false, it.isShownBy(Configuration.ORIENTATION_LANDSCAPE), it.name)
        }
    }

    @Test
    fun `a horizontal choice is refused only by a vertical screen`() {
        listOf(ReaderOrientation.LANDSCAPE, ReaderOrientation.LOCKED_LANDSCAPE).forEach {
            assertEquals(true, it.isShownBy(Configuration.ORIENTATION_LANDSCAPE), it.name)
            assertEquals(false, it.isShownBy(Configuration.ORIENTATION_PORTRAIT), it.name)
        }
    }

    @Test
    fun `free and default never count as refused`() {
        listOf(ReaderOrientation.DEFAULT, ReaderOrientation.FREE).forEach {
            assertEquals(true, it.isShownBy(Configuration.ORIENTATION_LANDSCAPE), it.name)
            assertEquals(true, it.isShownBy(Configuration.ORIENTATION_PORTRAIT), it.name)
        }
    }
}
