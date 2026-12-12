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
        .onFocusChanged { if (it.isFocused) tvFocus.lastFocused = id }
} else {
    this
}
