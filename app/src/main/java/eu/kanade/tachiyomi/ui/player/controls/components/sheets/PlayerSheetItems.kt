package eu.kanade.tachiyomi.ui.player.controls.components.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.player.components.LocalSheetInitialFocus
import tachiyomi.presentation.core.util.FocusHaloDefaults
import tachiyomi.presentation.core.util.FocusHaloRipple
import tachiyomi.presentation.core.util.focusHalo
import tachiyomi.presentation.core.util.focusHaloInside

/*
 * AniTenshi: the pieces of the player's sheets, in the look of the reader's settings panel (rounded cards, gold
 * pills, switches, gold sliders), approved with the preview "AniTenshi – Pannelli del player" of 2 December 2026.
 * Cards, choice pills and simple switches are the reader's own (ReaderSettingsCard and the rest, in
 * presentation/reader/settings); these are what only the player needs. They expect PlayerSheetTheme around them,
 * which PlayerSheet sets.
 */

/** The title of a sheet with its buttons on the right. */
@Composable
fun PlayerSheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

/** The scrolling part of a sheet, under its header: cards one under the other. */
@Composable
fun PlayerSheetBody(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** A round button with just an icon, in the header or next to a gold button. */
@Composable
fun PlayerSheetIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconTint: Color? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
    FilledIconButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = containerColor,
            contentColor = iconTint ?: MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
        ),
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, modifier = Modifier.size(20.dp))
    }
}

/** An outlined pill with a gold icon, for the buttons in a header ("Style", "Delay"). */
@Composable
fun PlayerSheetPillButton(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 40.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(start = 10.dp, end = 14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.secondary,
        )
        Text(
            text = text,
            modifier = Modifier.padding(start = 6.dp),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

/** A big button in a card with a gold icon, for the actions at the top of More and in the screenshot sheet. */
@Composable
fun PlayerSheetTile(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showArrow: Boolean = false,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.secondary,
            )
            Text(
                text = text,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
            )
            if (showArrow) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * A row of a list in a card: a track, a chapter, a video. The one in use is gold, on a lighter band, with a tick
 * (or what [leading] draws).
 */
@Composable
fun PlayerSheetRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    role: Role = Role.RadioButton,
    leading: @Composable () -> Unit = {
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
            )
        }
    },
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    // AniTenshi: on a TV the first selected row takes the focus when the panel opens (SheetInitialFocus)
    val initialFocus = LocalSheetInitialFocus.current
    val takesInitialFocus = remember(initialFocus) { selected && initialFocus?.claim() == true }
    Row(
        modifier = modifier
            .fillMaxWidth()
            // AniTenshi: the gold focus halo (remote control, keyboard), inside the row
            .focusHaloInside(RoundedCornerShape(14.dp))
            .then(
                if (takesInitialFocus && initialFocus != null) {
                    Modifier.focusRequester(initialFocus.requester)
                } else {
                    Modifier
                },
            )
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) colors.surfaceContainerHigh else Color.Transparent)
            .selectable(
                selected = selected,
                interactionSource = null,
                indication = FocusHaloRipple,
                role = role,
                onClick = onClick,
            )
            .heightIn(min = 48.dp)
            .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            leading()
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = if (selected) colors.secondary else colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}

/** A small gold circle with a number: which of the two chosen subtitles is the main one. */
@Composable
fun PlayerSheetBadge(text: String) {
    Box(
        modifier = Modifier
            .widthIn(min = 24.dp)
            .heightIn(min = 22.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondary)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSecondary,
        )
    }
}

/** The row that adds something (an external track), with a dashed border. */
@Composable
fun PlayerSheetAddRow(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val outline = MaterialTheme.colorScheme.outline
    Row(
        modifier = modifier
            .fillMaxWidth()
            .focusHaloInside(RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    color = outline,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(16.dp.toPx()),
                    style = Stroke(
                        width = stroke,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                    ),
                )
            }
            .clickable(
                interactionSource = null,
                indication = FocusHaloRipple,
                role = Role.Button,
                onClick = onClick,
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** A short explanation under a list, with the "i" icon. */
@Composable
fun PlayerSheetNote(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** An on/off setting with an explanation under its name. */
@Composable
fun PlayerSheetSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .focusHaloInside(RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .toggleable(
                value = checked,
                interactionSource = null,
                indication = FocusHaloRipple,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** An outlined pill that runs an action on a tap and another on a long press (the custom buttons). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerSheetActionPill(
    text: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .focusHalo(CircleShape)
            .clip(CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .combinedClickable(
                interactionSource = null,
                indication = FocusHaloRipple,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .heightIn(min = 36.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** A pill that can be picked (gold when picked) and has a small ✕ that removes it (the quick speeds). */
@Composable
fun PlayerSheetRemovablePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    removeDescription: String,
) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (selected) colors.onSecondary else colors.onSurface
    // AniTenshi: the pill and its ✕ are selected one at a time, so each has its own halo, dark on the gold pill
    val haloColor = if (selected) colors.onSecondary else FocusHaloDefaults.Gold
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) colors.secondary else colors.surfaceContainerHigh),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .focusHaloInside(CircleShape, haloColor)
                .selectable(
                    selected = selected,
                    interactionSource = null,
                    indication = FocusHaloRipple,
                    role = Role.RadioButton,
                    onClick = onClick,
                )
                .heightIn(min = 36.dp)
                .padding(start = 14.dp, end = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
            )
        }
        Box(
            modifier = Modifier
                .focusHaloInside(CircleShape, haloColor)
                .clickable(
                    interactionSource = null,
                    indication = FocusHaloRipple,
                    role = Role.Button,
                    onClick = onRemove,
                )
                .semantics { contentDescription = removeDescription }
                .size(width = 30.dp, height = 36.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = if (selected) colors.onSecondary else colors.onSurfaceVariant,
            )
        }
    }
}
