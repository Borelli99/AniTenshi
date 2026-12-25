package eu.kanade.tachiyomi.ui.player.controls

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/**
 * AniTenshi: where the focus goes in the player with a remote control (Android TV).
 * The controls open with the focus on play/pause; when a panel closes, the focus goes back to the button that
 * opened it. The buttons are removed while the controls are hidden, so they are found again by name.
 * [enabled] is false off TV, where nothing here does anything.
 */
@Stable
class PlayerTvFocus(val enabled: Boolean) {
    private val requesters = mutableMapOf<String, FocusRequester>()

    /** The control that had the focus last, while the controls were shown or a panel they opened is open. */
    var lastFocused: String? = null

    /** The control that has the focus now, if it is one with a name. */
    private var focused: String? = null

    private var middleOwed = false

    fun onFocusChanged(id: String, isFocused: Boolean) {
        if (isFocused) {
            focused = id
            lastFocused = id
        } else if (focused == id) {
            focused = null
        }
    }

    /**
     * Whether the control in focus is about to go away: play/pause when the loading circle takes its place (or the
     * circle, when it leaves), previous and next on the first and the last episode. The focus would go to the first
     * control on screen, the arrow that closes the player. Asked while composing, when it still has the focus; it
     * stays true until [settleMiddle].
     */
    fun isLeavingMiddle(hasPrevious: Boolean, hasNext: Boolean): Boolean {
        middleOwed = middleOwed ||
            focused == PLAY_PAUSE ||
            (focused == PREVIOUS && !hasPrevious) ||
            (focused == NEXT && !hasNext)
        return middleOwed
    }

    /** Puts the focus back in the middle of the screen, on play/pause or on the loading circle. */
    suspend fun settleMiddle() {
        if (!request(PLAY_PAUSE)) focused = null
        middleOwed = false
    }

    /** The controls were hidden: they start again from play/pause. */
    fun reset() {
        lastFocused = null
        focused = null
        middleOwed = false
    }

    fun requester(id: String): FocusRequester = requesters.getOrPut(id) { FocusRequester() }

    /**
     * Gives the focus to the control [id], waiting a few frames for it to appear on screen.
     * Returns false if it never showed up.
     */
    suspend fun request(id: String): Boolean {
        repeat(FOCUS_TRIES) {
            withFrameNanos { }
            // Not yet on screen: the requester is not attached yet
            if (runCatching { requester(id).requestFocus(FocusDirection.Enter) }.getOrDefault(false)) return true
        }
        return false
    }

    companion object {
        const val PLAY_PAUSE = "playPause"
        const val PREVIOUS = "previous"
        const val NEXT = "next"
        const val ALONE = "alone"
        private const val FOCUS_TRIES = 6
    }
}

@Suppress("CompositionLocalAllowlist")
val LocalPlayerTvFocus = staticCompositionLocalOf { PlayerTvFocus(enabled = false) }

/** AniTenshi: names a player control for the remote control (see [PlayerTvFocus]); nothing off TV. */
fun Modifier.playerTvFocus(tvFocus: PlayerTvFocus, id: String): Modifier = if (tvFocus.enabled) {
    this
        .focusRequester(tvFocus.requester(id))
        .onFocusChanged { tvFocus.onFocusChanged(id, it.isFocused) }
} else {
    this
}
