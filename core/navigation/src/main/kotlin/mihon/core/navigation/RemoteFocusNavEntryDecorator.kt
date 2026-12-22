package mihon.core.navigation

import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * AniTenshi: what the outermost [NavigatorDisplay] knows about the selection of a remote control or a keyboard.
 */
internal class RemoteFocusState {
    /** Whether the screens may take the selection: not while something covers them. */
    var enabled by mutableStateOf(true)

    /** Whether an element of the screens shown has the selection. */
    var displayHasFocus by mutableStateOf(false)

    /** The screens shown that finished coming in. */
    val settledKeys = mutableStateListOf<Any>()
}

/** How often and how many times a screen with nothing to select yet is asked again. */
private const val FOCUS_RETRY_MS = 100L
private const val MAX_FOCUS_TRIES = 50

/** True inside a screen of a [NavigatorDisplay]. */
private val LocalInsideNavigatorDisplay = compositionLocalOf { false }

/** Whether this [NavigatorDisplay] sits inside a screen of another one. */
internal val isNestedNavigatorDisplay: Boolean
    @Composable get() = LocalInsideNavigatorDisplay.current

/**
 * AniTenshi: with a remote control (Android TV) or a keyboard, the selection is never left on nothing. When no
 * element of the screens has it (the selected element went away, or a screen was just shown) the first screen shown,
 * once it finished coming in, selects its first element: the list, when it sits beside a page of the settings. Only
 * in keyboard input mode: with touch the focus is never moved. [state] is given by the outermost [NavigatorDisplay]
 * only, the inner ones just pass through.
 */
@Composable
internal fun <T : Any> rememberRemoteFocusNavEntryDecorator(
    state: RemoteFocusState?,
    keys: List<Any>,
): NavEntryDecorator<T> {
    val currentKeys by rememberUpdatedState(keys)
    return remember(state) {
        NavEntryDecorator { entry ->
            if (state == null) {
                entry.Content()
                return@NavEntryDecorator
            }
            val requester = remember { FocusRequester() }
            val transition = LocalNavAnimatedContentScope.current.transition
            val inputModeManager = LocalInputModeManager.current
            val key = entry.contentKey
            val settled = transition.currentState == EnterExitState.Visible &&
                transition.targetState == EnterExitState.Visible
            DisposableEffect(settled, key) {
                if (settled) state.settledKeys += key
                onDispose { state.settledKeys -= key }
            }
            LaunchedEffect(key) {
                snapshotFlow {
                    state.enabled &&
                        inputModeManager.inputMode == InputMode.Keyboard &&
                        !state.displayHasFocus &&
                        currentKeys.firstOrNull { it in state.settledKeys } == key
                }.collectLatest { pick ->
                    if (!pick) return@collectLatest
                    // A screen just shown may have nothing to select yet (its lists still load): asked again then
                    var tries = 0
                    while (!requester.requestFocus() && tries++ < MAX_FOCUS_TRIES) delay(FOCUS_RETRY_MS)
                }
            }

            CompositionLocalProvider(LocalInsideNavigatorDisplay provides true) {
                Box(
                    modifier = Modifier
                        .focusRequester(requester)
                        .focusGroup(),
                    propagateMinConstraints = true,
                ) {
                    entry.Content()
                }
            }
        }
    }
}
