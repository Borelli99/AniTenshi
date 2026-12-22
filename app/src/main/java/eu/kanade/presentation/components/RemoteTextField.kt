package eu.kanade.presentation.components

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController

/**
 * AniTenshi: a text field with a button in it, for the remote control of a TV. The keyboard opens with OK, not when the
 * arrows pass over the field: a Fire TV's covers the page, and closing it sent the selection back to the top, so what
 * is under the field could not be reached. Give [keyboardAsked] to `KeyboardOptions.showKeyboardOnFocus`, [field] to
 * the text field and [button] to the button.
 */
@Stable
class RemoteTextField internal constructor(
    private val text: TextFieldState,
    private val focusManager: FocusManager,
    private val keyboard: SoftwareKeyboardController?,
) {
    var keyboardAsked by mutableStateOf(false)
        private set

    private var fieldFocused = false
    private var buttonFocused = false
    private val fieldFocus = FocusRequester()
    private val buttonFocus = FocusRequester()

    /** The button is inside the field, where the arrows would not find it: it is on the right of the text. */
    fun field(buttonEnabled: Boolean = true): Modifier = Modifier
        .focusRequester(fieldFocus)
        .focusProperties { if (buttonEnabled) right = buttonFocus }
        .onFocusChanged {
            fieldFocused = it.isFocused
            if (!it.isFocused) keyboardAsked = false
        }
        .onPreviewKeyEvent { event ->
            if (!fieldFocused || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val atEnd = text.selection.collapsed && text.selection.end == text.text.length
            when {
                event.key == Key.DirectionRight && atEnd && buttonEnabled -> {
                    buttonFocus.requestFocus()
                    true
                }

                event.key == Key.DirectionCenter -> {
                    keyboardAsked = true
                    keyboard?.show()
                    true
                }

                else -> false
            }
        }

    /** The arrows would move the cursor of the field around the button, and never leave it. */
    fun button(): Modifier = Modifier
        .focusRequester(buttonFocus)
        .onFocusChanged { buttonFocused = it.isFocused }
        .onKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
            when (event.key) {
                Key.DirectionLeft -> fieldFocus.requestFocus()
                Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                else -> return@onKeyEvent false
            }
            true
        }

    /** For a button that goes away or turns off when it is chosen: the selection goes back to its field. */
    fun leaveButton() {
        if (buttonFocused) fieldFocus.requestFocus()
    }
}

@Composable
fun rememberRemoteTextField(text: TextFieldState): RemoteTextField {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    return remember(text, focusManager, keyboard) { RemoteTextField(text, focusManager, keyboard) }
}
