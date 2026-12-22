package tachiyomi.presentation.core.util

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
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

private const val PANEL_FOCUS_WAIT = 2
private const val PANEL_FOCUS_TRIES = 6
