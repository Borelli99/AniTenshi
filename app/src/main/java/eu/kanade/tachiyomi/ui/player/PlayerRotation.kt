package eu.kanade.tachiyomi.ui.player

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import kotlin.time.Duration.Companion.seconds

/** How long the system gets to turn the screen after the rotate button, before its request counts as refused. */
internal val ROTATION_TIMEOUT = 2.seconds

/** What the rotate button asks for: the other way from how the screen is now, whatever the setting says. */
internal fun rotationAwayFrom(screenOrientation: Int): PlayerOrientation =
    if (screenOrientation == Configuration.ORIENTATION_LANDSCAPE) {
        PlayerOrientation.SensorPortrait
    } else {
        PlayerOrientation.SensorLandscape
    }

/** Whether a screen turned like [screenOrientation] is what the rotate button asked for. */
internal fun PlayerOrientation.isShownBy(screenOrientation: Int): Boolean = when (this) {
    PlayerOrientation.SensorPortrait -> screenOrientation == Configuration.ORIENTATION_PORTRAIT
    PlayerOrientation.SensorLandscape -> screenOrientation == Configuration.ORIENTATION_LANDSCAPE
    else -> true
}

/** The shape of a video as it is seen: a [rotation] of 90 or 270 degrees swaps the sides. Null without a size. */
internal fun frameAspect(width: Int?, height: Int?, rotation: Int): Double? {
    if (width == null || height == null || width <= 0 || height <= 0) return null
    val aspect = width.toDouble() / height
    return if (rotation % 180 == 0) aspect else 1 / aspect
}

/**
 * The way to hold the screen for "Same as the video". Until the size is known the screen stays as it is now for a video
 * ([current]), or lies down at the start, as nearly every video does: guessing "tall" left the wide ones upright.
 */
internal fun orientationForVideo(aspect: Double?, current: Int): Int = when {
    aspect != null && aspect <= 1.0 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    aspect == null && current == ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT -> current
    else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
}
