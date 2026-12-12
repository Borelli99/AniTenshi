package eu.kanade.tachiyomi.ui.player.controls.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.AniTenshiPalette
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.FocusHaloDefaults
import kotlin.math.roundToInt

private val TabShape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)

/** How far to the left the arrow has to be pulled to open the list. */
private val OPEN_DISTANCE = 24.dp

/** How far it follows the finger. */
private val MAX_PULL = 40.dp

/**
 * AniTenshi: the arrow on the right edge of the player that opens the episode list, approved with the preview
 * "Episodi nel player" (10 December 2026), choices 1A and 2A: it shows only with the controls, and a tap or a pull
 * to the left on it opens the panel. Android's back gesture is turned off on the arrow alone (48 × 80 dp, Android
 * allows up to 200 dp per edge), so the pull reaches it; the rest of the edge works as before.
 */
@Composable
fun EpisodeListTab(
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestOnOpen by rememberUpdatedState(onOpen)
    var pulled by remember { mutableFloatStateOf(0f) }
    // AniTenshi: with a remote control or a keyboard the tab in focus gets a gold edge (the arrow sits at the edge
    // of the screen, where a halo outside it would not show)
    val interactionSource = remember { MutableInteractionSource() }
    val focused = interactionSource.collectIsFocusedAsState().value &&
        LocalInputModeManager.current.inputMode == InputMode.Keyboard
    Box(
        modifier = modifier
            // The touch area is a bit larger than the arrow: 20 dp more to the left, 8 above and below
            .size(width = 48.dp, height = 80.dp)
            .systemGestureExclusion()
            .pointerInput(Unit) {
                val openAt = OPEN_DISTANCE.toPx()
                val maxPull = MAX_PULL.toPx()
                var opened = false
                detectHorizontalDragGestures(
                    onDragStart = { opened = false },
                    onDragEnd = { pulled = 0f },
                    onDragCancel = { pulled = 0f },
                ) { change, amount ->
                    change.consume()
                    pulled = (pulled + amount).coerceIn(-maxPull, 0f)
                    if (pulled <= -openAt && !opened) {
                        opened = true
                        latestOnOpen()
                    }
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onOpen,
            ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(pulled.roundToInt(), 0) }
                .size(width = 28.dp, height = 64.dp)
                .background(PlayerPillColor, TabShape)
                .border(
                    if (focused) FocusHaloDefaults.StrokeWidth else 1.dp,
                    if (focused) FocusHaloDefaults.Gold else PlayerPillBorder,
                    TabShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                contentDescription = stringResource(TLMR.strings.anitenshi_player_episodes_show),
                modifier = Modifier.size(24.dp),
                tint = AniTenshiPalette.Gold,
            )
        }
    }
}
