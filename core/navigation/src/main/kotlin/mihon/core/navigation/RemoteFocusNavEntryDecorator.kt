package mihon.core.navigation

import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.semantics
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

    /** What was selected in each screen that has another one above it. */
    val leftAt = mutableStateMapOf<Any, FocusSpot>()

    /** What is selected in a screen that another one is about to cover. */
    var leaving: Pair<Any, FocusSpot>? = null

    /** The back stack changed to [keys]. */
    fun onScreensChanged(keys: List<Any>) {
        leftAt.keys.retainAll(keys.toSet())
        leaving?.let { (key, spot) -> if (key in keys && key != keys.last()) leftAt[key] = spot }
        leaving = null
    }
}

/** How often and how many times a screen with nothing to select yet is asked again. */
private const val FOCUS_RETRY_MS = 100L
private const val MAX_FOCUS_TRIES = 50

/** How many times the element left behind is looked for, first only where it was, then anywhere on the screen. */
private const val MAX_RETURN_TRIES = 12
private const val IN_PLACE_TRIES = 7

/** True inside a screen of a [NavigatorDisplay]. */
private val LocalInsideNavigatorDisplay = compositionLocalOf { false }

/** Whether this [NavigatorDisplay] sits inside a screen of another one. */
internal val isNestedNavigatorDisplay: Boolean
    @Composable get() = LocalInsideNavigatorDisplay.current

/**
 * AniTenshi: with a remote control (Android TV) or a keyboard, the selection is never left on nothing. When no
 * element of the screens has it (the selected element went away, or a screen was just shown) the first screen shown,
 * once it finished coming in, selects its first element: the list, when it sits beside a page of the settings. Only
 * in keyboard input mode: with touch the focus is never moved. A screen the user comes back to selects what was
 * selected when it was left. [state] is given by the outermost [NavigatorDisplay] only, the inner ones just pass
 * through.
 */
@Composable
internal fun <T : Any> rememberRemoteFocusNavEntryDecorator(
    state: RemoteFocusState?,
    keys: List<Any>,
): NavEntryDecorator<T> {
    val currentKeys by rememberUpdatedState(keys)
    SideEffect { state?.onScreensChanged(keys) }
    return remember(state) {
        NavEntryDecorator { entry ->
            if (state == null) {
                entry.Content()
                return@NavEntryDecorator
            }
            val requester = remember { FocusRequester() }
            val transition = LocalNavAnimatedContentScope.current.transition
            val inputModeManager = LocalInputModeManager.current
            val semanticsOwner = (LocalView.current as? RootForTest)?.semanticsOwner
            val key = entry.contentKey
            val settled = transition.currentState == EnterExitState.Visible &&
                transition.targetState == EnterExitState.Visible
            DisposableEffect(settled, key) {
                if (settled) state.settledKeys += key
                onDispose { state.settledKeys -= key }
            }
            fun isBack() = state.enabled && inputModeManager.inputMode == InputMode.Keyboard &&
                key in state.leftAt && key in state.settledKeys && currentKeys.lastOrNull() == key
            LaunchedEffect(key, semanticsOwner) {
                snapshotFlow { isBack() }.collectLatest { back ->
                    val spot = state.leftAt[key]
                    if (!back || spot == null) return@collectLatest
                    // Its lists may still load
                    for (attempt in 1..MAX_RETURN_TRIES) {
                        if (semanticsOwner?.selectAgain(key, spot, settled = attempt > IN_PLACE_TRIES) != false) break
                        delay(FOCUS_RETRY_MS)
                    }
                    state.leftAt -= key
                }
            }
            LaunchedEffect(key) {
                snapshotFlow {
                    state.enabled &&
                        inputModeManager.inputMode == InputMode.Keyboard &&
                        !state.displayHasFocus &&
                        !isBack() &&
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
                        .semantics { this[NavScreenKey] = key }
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
