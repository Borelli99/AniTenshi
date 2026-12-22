package tachiyomi.presentation.core.util

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
        val requester = remember { FocusRequester() }
        Box(
            modifier = Modifier
                .focusRequester(requester)
                .focusGroup(),
            propagateMinConstraints = true,
        ) {
            content()
        }
        LaunchedEffect(Unit) {
            // A grid shows its elements a frame later than the rest: by then Android had chosen the button under it
            repeat(PANEL_FOCUS_WAIT) { withFrameNanos { } }
            repeat(PANEL_FOCUS_TRIES) {
                withFrameNanos { }
                val focused = runCatching { requester.requestFocus(FocusDirection.Enter) }.getOrDefault(false)
                if (focused) return@LaunchedEffect
            }
        }
    } else {
        content()
    }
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
 * focus, and OK goes into the field. From there up and down leave it, instead of moving its cursor. Elsewhere they
 * change nothing.
 */
@Stable
class TelevisionTextField internal constructor(
    val modifier: Modifier,
    val interactionSource: MutableInteractionSource,
)

@Composable
fun rememberTelevisionTextField(): TelevisionTextField {
    val isTelevision = rememberIsTelevisionDevice()
    val inputModeManager = LocalInputModeManager.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    return remember(isTelevision, inputModeManager, focusManager, keyboard) {
        val interactionSource = MutableInteractionSource()
        if (!isTelevision) return@remember TelevisionTextField(Modifier, interactionSource)
        val frame = FocusRequester()
        val field = FocusRequester()
        var typing = false
        fun leave(direction: FocusDirection) {
            frame.requestFocus()
            focusManager.moveFocus(direction)
        }
        val modifier = Modifier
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
                if (event.key != Key.DirectionCenter && event.key != Key.Enter) return@onKeyEvent false
                typing = true
                field.requestFocus()
                true
            }
            .focusRequester(frame)
            .focusable(interactionSource = interactionSource)
            .focusRequester(field)
            // A pointer still goes straight into the field
            .focusProperties { canFocus = typing || inputModeManager.inputMode == InputMode.Touch }
            .onFocusChanged { if (!it.isFocused) typing = false }
        TelevisionTextField(modifier, interactionSource)
    }
}

private const val PANEL_FOCUS_WAIT = 2
private const val PANEL_FOCUS_TRIES = 6
