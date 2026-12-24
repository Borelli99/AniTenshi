package eu.kanade.tachiyomi.ui.player

import android.content.pm.ActivityInfo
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

    @Test
    fun `the screen follows the shape of the video`() {
        assertEquals(LYING, orientationForVideo(frameAspect(1920, 1080, 0), UNSET))
        assertEquals(UPRIGHT, orientationForVideo(frameAspect(1080, 1920, 0), LYING))
        assertEquals(LYING, orientationForVideo(frameAspect(1920, 1080, 0), UPRIGHT))
    }

    @Test
    fun `a video marked as rotated is seen with its sides swapped`() {
        listOf(90, 270).forEach { assertEquals(UPRIGHT, orientationForVideo(frameAspect(1920, 1080, it), LYING)) }
        listOf(0, 180).forEach { assertEquals(LYING, orientationForVideo(frameAspect(1920, 1080, it), UPRIGHT)) }
    }

    @Test
    fun `without a size yet the screen lies down at the start and then stays as it is`() {
        listOf(null to null, 0 to 0, 1920 to null).forEach { (width, height) ->
            val unknown = frameAspect(width, height, 0)
            assertEquals(LYING, orientationForVideo(unknown, UNSET))
            assertEquals(LYING, orientationForVideo(unknown, LYING))
            assertEquals(UPRIGHT, orientationForVideo(unknown, UPRIGHT))
        }
    }

    private companion object {
        const val UNSET = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        const val LYING = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        const val UPRIGHT = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    }
}
