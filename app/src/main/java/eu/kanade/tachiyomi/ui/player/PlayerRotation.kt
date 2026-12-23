package eu.kanade.tachiyomi.ui.player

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
