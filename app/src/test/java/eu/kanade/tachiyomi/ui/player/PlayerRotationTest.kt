package eu.kanade.tachiyomi.ui.player

import android.content.res.Configuration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlayerRotationTest {

    @Test
    fun `the button always asks for the other way from how the screen is`() {
        assertEquals(PlayerOrientation.SensorPortrait, rotationAwayFrom(Configuration.ORIENTATION_LANDSCAPE))
        assertEquals(PlayerOrientation.SensorLandscape, rotationAwayFrom(Configuration.ORIENTATION_PORTRAIT))
    }

    @Test
    fun `a screen that stays as it was has refused the request`() {
        listOf(Configuration.ORIENTATION_LANDSCAPE, Configuration.ORIENTATION_PORTRAIT).forEach { before ->
            assertFalse(rotationAwayFrom(before).isShownBy(before))
        }
    }

    @Test
    fun `a screen that turned has followed the request`() {
        assertTrue(PlayerOrientation.SensorPortrait.isShownBy(Configuration.ORIENTATION_PORTRAIT))
        assertTrue(PlayerOrientation.SensorLandscape.isShownBy(Configuration.ORIENTATION_LANDSCAPE))
    }
}
