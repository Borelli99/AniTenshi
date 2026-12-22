package eu.kanade.presentation.reader

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type

/**
 * AniTenshi: the focus of the remote control in the reader's menu, on a TV only. The menu opens with the focus on the
 * settings button, the one tool that is always there, and keeps it until it closes.
 */
@Stable
class ReaderMenuFocus {

    /** On the settings button. */
    val start = FocusRequester()

    /** True while a button of the menu has the focus. */
    var hasFocus by mutableStateOf(false)
        internal set

    /** Gives the focus to [start], waiting a few frames for the menu to appear on screen. */
    suspend fun requestStart() {
        repeat(FOCUS_TRIES) {
            withFrameNanos { }
            // Not yet on screen: the requester is not attached yet
            if (runCatching { start.requestFocus(FocusDirection.Enter) }.getOrDefault(false)) return
        }
    }

    private companion object {
        const val FOCUS_TRIES = 6
    }
}

/**
 * AniTenshi: around the bars of the reader's menu on a TV. While the menu is [visible] the arrows move between its
 * buttons and never leave it for the page behind.
 */
internal fun Modifier.readerMenuFocus(
    menuFocus: ReaderMenuFocus,
    focusManager: FocusManager,
    visible: () -> Boolean,
): Modifier = this
    .onFocusChanged { menuFocus.hasFocus = it.hasFocus }
    .onKeyEvent { event ->
        val direction = when (event.key) {
            Key.DirectionUp -> FocusDirection.Up
            Key.DirectionDown -> FocusDirection.Down
            Key.DirectionLeft -> FocusDirection.Left
            Key.DirectionRight -> FocusDirection.Right
            else -> return@onKeyEvent false
        }
        if (event.type == KeyEventType.KeyDown) focusManager.moveFocus(direction)
        true
    }
    .focusProperties { onExit = { if (visible()) cancelFocusChange() } }
    .focusGroup()
