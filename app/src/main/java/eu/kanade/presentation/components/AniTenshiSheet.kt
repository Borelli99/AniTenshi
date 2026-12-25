package eu.kanade.presentation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import tachiyomi.presentation.core.util.TelevisionPanelFocus
import tachiyomi.presentation.core.util.rememberIsTelevisionDevice

/*
 * AniTenshi: the panel that comes up from the bottom for what a long press offers (a title in Home, a source in
 * Browse): opened all the way, narrow and centred on tablets, closed by tapping outside or dragging it down.
 */

@Composable
fun AniTenshiSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Dark icons (clock, battery) only on a light theme. Left alone, the library looks at the text color it finds for
    // the panel: in the dark AniTenshi theme that is lavender, taken for a dark color, and the icons disappeared
    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    // Nothing to drag on a TV, and the panel opened with the handle selected, where OK closes it
    val isTelevision = rememberIsTelevisionDevice()
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = 560.dp,
        // On a TV the list inside moves to follow the selection: at its top the panel took that for a finger dragging
        // it down, and its last rows stayed off the screen
        sheetGesturesEnabled = !isTelevision,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        dragHandle = if (isTelevision) null else ({ BottomSheetDefaults.DragHandle() }),
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = isLightTheme,
            isAppearanceLightNavigationBars = isLightTheme,
        ),
    ) {
        TelevisionPanelFocus {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (isTelevision) 24.dp else 0.dp, bottom = 16.dp),
                content = content,
            )
        }
    }
}

/**
 * One choice of the panel: an icon, what it does and, under it, a line on what follows.
 *
 * @param isDestructive red, for a choice that takes something away (disable, delete).
 * @param showArrow an arrow at the end, for a choice that opens another screen.
 */
@Composable
fun AniTenshiSheetRow(
    icon: ImageVector,
    label: String,
    hint: String?,
    onClick: () -> Unit,
    isDestructive: Boolean = false,
    showArrow: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val color = if (isDestructive) colors.error else colors.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = color,
            )
            if (hint != null) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (showArrow) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.outline,
            )
        }
    }
}
