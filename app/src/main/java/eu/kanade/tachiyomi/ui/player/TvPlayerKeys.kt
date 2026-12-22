package eu.kanade.tachiyomi.ui.player

import android.view.KeyEvent

/** AniTenshi: what a remote-control key does in the player on a TV, when no button on screen took it. */
enum class TvPlayerAction {
    /** Pause and show the controls (OK while the video plays with the controls hidden). */
    PauseAndShowControls,

    /** Show the controls without touching playback. */
    ShowControls,

    /** Play or pause (OK with the controls shown but no button in focus). */
    PlayPause,

    /** The double-tap action of the left side (by default: back 10 seconds). */
    SeekBackward,

    /** The double-tap action of the right side (by default: forward 10 seconds). */
    SeekForward,

    /** Eat the key: with the controls shown an arrow that found no button must not seek. */
    Consume,

    /** Not a remote key of ours: the player handles it as before (media keys, volume, mpv bindings). */
    PassThrough,
}

/**
 * AniTenshi: the remote control in the player on a TV (preview «Versione per Android TV», choices 6 and 7 A).
 * The buttons on screen take the keys first (OK presses the button in focus, the arrows move between buttons);
 * this decides about the keys they leave.
 *
 * - Controls hidden: OK pauses and shows the controls, up and down show them, left and right do the double-tap
 *   action (seek 10 seconds by default).
 * - Controls shown: an arrow at the edge of the buttons does nothing (it must not seek), OK plays or pauses.
 * - A panel or a dialog open: it takes the arrows and OK first, and what it leaves does nothing.
 */
object TvPlayerKeys {

    fun actionFor(
        keyCode: Int,
        controlsShown: Boolean,
        overlayOpen: Boolean,
        paused: Boolean,
        repeatCount: Int = 0,
    ): TvPlayerAction {
        val isOk = keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        // The panel had the key already: past its last row the arrow down reached mpv, which went back a minute
        if (overlayOpen) {
            return if (isOk || keyCode.isArrow()) TvPlayerAction.Consume else TvPlayerAction.PassThrough
        }
        // Holding OK repeats the key: only the first press counts
        if (isOk && repeatCount > 0) return TvPlayerAction.Consume
        return if (controlsShown) {
            when {
                isOk -> TvPlayerAction.PlayPause
                keyCode.isArrow() -> TvPlayerAction.Consume
                else -> TvPlayerAction.PassThrough
            }
        } else {
            when {
                isOk -> if (paused) TvPlayerAction.ShowControls else TvPlayerAction.PauseAndShowControls

                keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN ->
                    TvPlayerAction.ShowControls

                keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> TvPlayerAction.SeekBackward

                keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> TvPlayerAction.SeekForward

                else -> TvPlayerAction.PassThrough
            }
        }
    }

    private fun Int.isArrow(): Boolean = this == KeyEvent.KEYCODE_DPAD_UP ||
        this == KeyEvent.KEYCODE_DPAD_DOWN ||
        this == KeyEvent.KEYCODE_DPAD_LEFT ||
        this == KeyEvent.KEYCODE_DPAD_RIGHT
}
