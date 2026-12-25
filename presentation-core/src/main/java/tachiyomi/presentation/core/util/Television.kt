package tachiyomi.presentation.core.util

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * AniTenshi: strict TV check (Android TV, Google TV, Fire TV): a TV ui mode, the leanback feature or Amazon's Fire TV
 * feature, so phones and tablets never match. Nothing here needs Google services: Fire OS has none. Here so the
 * shared components can use it too; the app's isTelevision() is this same check.
 */
fun Context.isTelevisionDevice(): Boolean {
    val uiModeType = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    return uiModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        packageManager.hasSystemFeature(FIRE_TV_FEATURE)
}

/** Amazon's system feature of every Fire TV. */
const val FIRE_TV_FEATURE = "amazon.hardware.fire_tv"

/** AniTenshi: Compose helper for [isTelevisionDevice]; the answer cannot change while the app runs. */
@Composable
fun rememberIsTelevisionDevice(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.isTelevisionDevice() }
}

/**
 * AniTenshi: for the backdrop of a panel, that closes it on a tap: with [skip] the remote control never selects it.
 * It cannot be seen, and OK on it closed the panel. Put it right before the clickable.
 */
fun Modifier.skipFocus(skip: Boolean): Modifier = if (skip) focusProperties { canFocus = false } else this

/** AniTenshi: on a TV a panel opens with the focus on its first element. */
@Composable
fun TelevisionPanelFocus(content: @Composable () -> Unit) {
    if (rememberIsTelevisionDevice()) {
        Box(
            modifier = Modifier
                .ignoreHeldConfirm()
                .televisionFirstFocus(),
            propagateMinConstraints = true,
        ) {
            content()
        }
    } else {
        content()
    }
}

/**
 * AniTenshi: on a TV what has this gets the focus on its first element when it appears: a panel, or a part of it that
 * comes later, as a list that was loading. Without it nothing was selected there until the first arrow.
 */
@Composable
fun Modifier.televisionFirstFocus(): Modifier {
    if (!rememberIsTelevisionDevice()) return this
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // A grid shows its elements a frame later than the rest: by then Android had chosen the button under it
        repeat(PANEL_FOCUS_WAIT) { withFrameNanos { } }
        repeat(PANEL_FOCUS_TRIES) {
            withFrameNanos { }
            val focused = runCatching { requester.requestFocus(FocusDirection.Enter) }.getOrDefault(false)
            if (focused) return@LaunchedEffect
        }
    }
    return focusRequester(requester).focusGroup()
}

/**
 * AniTenshi: whether this is OK repeated by Android because it is held down. The repeats go to whatever is selected by
 * then: what a long press had just opened took them for a new press, and the release for its click. A panel chose its
 * first entry by itself, and the menu of a downloaded episode, which only has "Delete", deleted it.
 */
val KeyEvent.isRepeatedConfirm: Boolean
    get() = isRepeatedConfirm(keyCode, repeatCount)

fun isRepeatedConfirm(keyCode: Int, repeatCount: Int): Boolean = repeatCount > 0 && keyCode in ConfirmKeyCodes

private val ConfirmKeyCodes =
    setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)

/** AniTenshi: for the windows a long press opens, before their content: see [isRepeatedConfirm]. */
fun Modifier.ignoreHeldConfirm(): Modifier = onPreviewKeyEvent { it.nativeKeyEvent.isRepeatedConfirm }

/**
 * AniTenshi: for a row with a button in it, as an episode with its download icon. The arrows go from an element to
 * those around it, never to one inside it, so a remote control couldn't reach the button. With [row] before the
 * clickable of the row and [button] before that of the button, the arrow towards the end of the row selects the button
 * and the one back selects the row.
 */
@Stable
class RowButtonFocus internal constructor() {
    private val rowRequester = FocusRequester()
    private val buttonRequester = FocusRequester()

    internal var isButtonSelected = false
        private set

    val row: Modifier = Modifier
        .focusRequester(rowRequester)
        .focusProperties { end = buttonRequester }
        // The button is inside: its repeats would reach the row, then held down too, and those of the row the button
        .ignoreHeldConfirm()

    val button: Modifier = Modifier
        .onFocusChanged { isButtonSelected = it.isFocused }
        .focusRequester(buttonRequester)
        .focusProperties { start = rowRequester }

    internal fun selectButton() {
        runCatching { buttonRequester.requestFocus() }
    }
}

/** @param state what the button shows: with another state it's another button, selected again if the old one was. */
@Composable
fun rememberRowButtonFocus(state: Any?): RowButtonFocus {
    val focus = remember { RowButtonFocus() }
    // Read while composing the new button: the old one is still there
    val wasSelected = remember(state) { focus.isButtonSelected }
    LaunchedEffect(state) {
        if (wasSelected) focus.selectButton()
    }
    return focus
}

/**
 * AniTenshi: on a TV the arrows up and down leave a slider. Material's slider changes its value with them too, so with
 * a remote control there was no way out of it.
 */
@Composable
fun Modifier.televisionSlider(): Modifier {
    if (!rememberIsTelevisionDevice()) return this
    val focusManager = LocalFocusManager.current
    return this
        .focusHalo(RoundedCornerShape(50), scale = 1f, gap = 0.dp)
        .onPreviewKeyEvent { event ->
            val direction = when (event.key) {
                Key.DirectionUp -> FocusDirection.Up
                Key.DirectionDown -> FocusDirection.Down
                else -> return@onPreviewKeyEvent false
            }
            if (event.type == KeyEventType.KeyDown) focusManager.moveFocus(direction)
            true
        }
}

/**
 * AniTenshi: a text field that on a TV opens the keyboard with OK, not when the arrows pass over it: a Fire TV's covers
 * the page, and closing it sent the selection back to the top, so what is under the field could not be reached. Give
 * [modifier] and [interactionSource] to the field: the arrows select a frame around it, which looks like the field in
 * focus, and OK goes into the field. From there up and down leave it, instead of moving its cursor, and back closes the
 * keyboard and selects the frame, so the next back leaves the page. Elsewhere they change nothing.
 */
@Stable
class TelevisionTextField internal constructor(
    val isTelevision: Boolean,
    private val inputModeManager: InputModeManager,
    private val focusManager: FocusManager,
    private val keyboard: SoftwareKeyboardController?,
) {
    val interactionSource = MutableInteractionSource()

    private val frame = FocusRequester()
    private val field = FocusRequester()
    private val button = FocusRequester()
    private var typing = false
    private var stoppedAt = 0L

    /** Goes into the field, as OK on its frame. */
    fun startTyping() {
        if (!isTelevision) return
        typing = true
        field.requestFocus()
        keyboard?.show()
    }

    /** Closes the keyboard and selects the frame; false when nobody is typing in the field. */
    fun stopTyping(): Boolean {
        if (!typing) return false
        stoppedAt = SystemClock.uptimeMillis()
        keyboard?.hide()
        frame.requestFocus()
        return true
    }

    private fun leave(direction: FocusDirection) {
        frame.requestFocus()
        focusManager.moveFocus(direction)
    }

    val modifier: Modifier = if (!isTelevision) {
        Modifier
    } else {
        Modifier
            // Before the keyboard gets the key: a Fire TV's doesn't always tell that it closed, and the field, still in
            // focus, opened it again at the next key
            .onPreInterceptKeyBeforeSoftKeyboard { event ->
                event.key == Key.Back && event.type == KeyEventType.KeyDown && stopTyping()
            }
            .onPreviewKeyEvent { event ->
                if (!typing || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> leave(FocusDirection.Up)
                    Key.DirectionDown -> leave(FocusDirection.Down)
                    Key.DirectionCenter -> keyboard?.show()
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
            .onKeyEvent { event ->
                if (typing || event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionCenter, Key.Enter -> {
                        // Not with the same press that closed the keyboard: some send its search key here as well
                        if (event.nativeKeyEvent.downTime > stoppedAt) startTyping()
                        true
                    }

                    // False when the field has no button of its own
                    Key.DirectionRight -> runCatching { button.requestFocus() }.getOrDefault(false)

                    else -> false
                }
            }
            .focusRequester(frame)
            .focusable(interactionSource = interactionSource)
            .focusRequester(field)
            // A pointer still goes straight into the field
            .focusProperties { canFocus = typing || inputModeManager.inputMode == InputMode.Touch }
            .onFocusChanged { if (!it.isFocused) typing = false }
    }

    /** As [modifier], with the gold ring around the selected frame: for a field in a bar, that has no look of its own. */
    fun framed(shape: Shape, gap: Dp): Modifier = if (isTelevision) {
        Modifier.focusHalo(shape, scale = 1f, gap = gap).then(modifier)
    } else {
        modifier
    }

    /** For a button inside the field, on the right of its text: the field would take the arrows pressed on it. */
    val buttonModifier: Modifier = if (!isTelevision) {
        Modifier
    } else {
        Modifier
            .focusRequester(button)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> frame.requestFocus()
                    Key.DirectionUp -> leave(FocusDirection.Up)
                    Key.DirectionDown -> leave(FocusDirection.Down)
                    Key.DirectionRight -> leave(FocusDirection.Right)
                    else -> return@onKeyEvent false
                }
                true
            }
    }
}

/** @param typeAtOnce the page opens with the keyboard, as an empty search does; not again when it comes back. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun rememberTelevisionTextField(typeAtOnce: Boolean = false): TelevisionTextField {
    val isTelevision = rememberIsTelevisionDevice()
    val inputModeManager = LocalInputModeManager.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val textField = remember(isTelevision, inputModeManager, focusManager, keyboard) {
        TelevisionTextField(isTelevision, inputModeManager, focusManager, keyboard)
    }
    if (isTelevision) {
        // The keyboards that do tell it, closed in another way than with the back key
        val imeVisible = WindowInsets.isImeVisible
        var wasVisible by remember { mutableStateOf(false) }
        LaunchedEffect(imeVisible) {
            if (!imeVisible && wasVisible) textField.stopTyping()
            wasVisible = imeVisible
        }
        var openKeyboard by rememberSaveable { mutableStateOf(typeAtOnce) }
        LaunchedEffect(textField) {
            if (openKeyboard) {
                openKeyboard = false
                textField.startTyping()
            }
        }
    }
    return textField
}

private const val PANEL_FOCUS_WAIT = 2
private const val PANEL_FOCUS_TRIES = 6
