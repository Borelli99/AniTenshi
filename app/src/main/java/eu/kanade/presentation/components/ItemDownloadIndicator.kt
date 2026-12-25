package eu.kanade.presentation.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import tachiyomi.presentation.core.components.material.IconButtonTokens
import tachiyomi.presentation.core.util.FocusHaloDefaults
import tachiyomi.presentation.core.util.focusHalo

internal fun Modifier.commonClickable(
    enabled: Boolean,
    hapticFeedback: HapticFeedback,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
) = this
    // AniTenshi: inside the edges of the icon, as the rows are clipped
    .focusHalo(CircleShape, scale = 1f, gap = -FocusHaloDefaults.StrokeWidth)
    .combinedClickable(
        enabled = enabled,
        onLongClick = {
            onLongClick()
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        },
        onClick = onClick,
        role = Role.Button,
        interactionSource = null,
        indication = ripple(
            bounded = false,
            radius = IconButtonTokens.StateLayerSize / 2,
        ),
    )

internal val IndicatorSize = 26.dp
internal val IndicatorPadding = 1.dp
internal val IndicatorWavelength = 7.dp
internal const val INDICATOR_AMPLITUDE = 0.6f
internal const val TRACK_ALPHA = 0.25f

internal val IndicatorStrokeWidth = 2.dp

internal val IndicatorModifier = Modifier
    .size(IndicatorSize)
    .padding(IndicatorPadding)
internal val ArrowModifier = Modifier
    .size(IndicatorSize - 7.dp)
