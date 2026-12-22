package eu.kanade.presentation.reader.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tachiyomi.core.common.preference.Preference
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.Slider
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.secondaryInk
import tachiyomi.presentation.core.util.FocusHaloRipple
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.presentation.core.util.focusHalo
import tachiyomi.presentation.core.util.focusHaloInside

/*
 * AniTenshi: the pieces of the reader's settings panel, in the look of the settings pages and of "More": entries in
 * rounded cards, choices as pills (gold = the one in use, like the filters in Browse), switches instead of
 * checkboxes, gold sliders. Approved with the preview of 2 December 2026.
 */

internal const val READER_SETTINGS_COLORS_PAGE = 2

/** The three pills at the top of the panel: Reading, General, Colors. Icons are dropped on narrow screens. */
@Composable
internal fun ReaderSettingsTabs(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf(
        stringResource(TLMR.strings.anitenshi_reader_settings_tab_reading) to Icons.AutoMirrored.Outlined.MenuBook,
        stringResource(MR.strings.pref_category_general) to Icons.Outlined.Tune,
        stringResource(TLMR.strings.anitenshi_reader_settings_tab_colors) to Icons.Outlined.Palette,
    )
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val showIcons = maxWidth >= 340.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tabs.forEachIndexed { index, (title, icon) ->
                val isSelected = index == selected
                Surface(
                    onClick = { onSelect(index) },
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            role = Role.Tab
                            this.selected = isSelected
                        },
                    shape = CircleShape,
                    color = if (isSelected) colors.secondary else Color.Transparent,
                    contentColor = if (isSelected) colors.onSecondary else colors.onSurfaceVariant,
                    border = if (isSelected) null else BorderStroke(1.dp, colors.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showIcons) {
                            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** A gold name above a group of cards, like the title of a [eu.kanade.presentation.components.CardGroup]. */
@Composable
internal fun ReaderSettingsGroupTitle(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .padding(start = 12.dp, end = 12.dp, top = 6.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.secondaryInk,
    )
}

@Composable
internal fun ReaderSettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content,
        )
    }
}

@Composable
internal fun ReaderSettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 10.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

/** A setting picked among a few values: its name and, under it, one pill per value. */
@Composable
internal fun ReaderChoiceGroup(
    label: String,
    content: @Composable FlowRowScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/**
 * One value of a [ReaderChoiceGroup].
 *
 * @param multiple the setting takes more than one value: a chosen pill also shows a tick.
 * @param swatch a small dot with the color the value stands for (background, flash).
 */
@Composable
internal fun ReaderChoicePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    multiple: Boolean = false,
    swatch: Brush? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        // AniTenshi: as a Surface with onClick, but with room for the focus halo (remote control, keyboard) around the
        // pill itself, which is smaller than the area that takes the touch
        modifier = modifier
            .minimumInteractiveComponentSize()
            .focusHalo(CircleShape)
            .clip(CircleShape)
            .clickable(
                interactionSource = null,
                indication = FocusHaloRipple,
                onClick = onClick,
            )
            .semantics {
                role = if (multiple) Role.Checkbox else Role.RadioButton
                this.selected = selected
            },
        shape = CircleShape,
        color = if (selected) colors.secondary else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onSecondary else colors.onSurface,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (multiple && selected) {
                Icon(imageVector = Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            if (swatch != null) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(1.dp, colors.outline, CircleShape),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

/**
 * A setting that is on or off.
 *
 * @param indented it only shows while the entry above it is on, so it sits a little to the right.
 */
@Composable
internal fun ReaderSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    indented: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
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
            .padding(start = if (indented) 34.dp else 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = if (indented) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
            color = if (indented) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun ReaderSwitchRow(
    label: String,
    pref: Preference<Boolean>,
    indented: Boolean = false,
) {
    val checked by pref.collectAsState()
    ReaderSwitchRow(
        label = label,
        checked = checked,
        onCheckedChange = { pref.set(it) },
        indented = indented,
    )
}

/** A setting with a range of numbers: its name and the value on one line, the gold bar under them. */
@Composable
internal fun ReaderSliderRow(
    label: String,
    value: Int,
    valueRange: IntProgression,
    onChange: (Int) -> Unit,
    valueText: String = value.toString(),
    steps: Int = with(valueRange) { (last - first) - 1 },
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 4.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
            )
            ReaderValuePill(valueText)
        }
        ReaderSlider(
            value = value,
            valueRange = valueRange,
            steps = steps,
            onChange = onChange,
        )
    }
}

/**
 * A bar on one line, for the color filter: what it is on the left (a name or an icon), the bar, the value.
 *
 * @param markAt a value marked on the bar (the zero of the brightness, where the phone's own brightness is used).
 */
@Composable
internal fun ReaderCompactSliderRow(
    value: Int,
    valueRange: IntProgression,
    onChange: (Int) -> Unit,
    contentDescription: String,
    leading: @Composable () -> Unit,
    color: Color = MaterialTheme.colorScheme.secondary,
    trailing: (@Composable () -> Unit)? = null,
    steps: Int = 0,
    markAt: Int? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        ReaderSlider(
            value = value,
            valueRange = valueRange,
            steps = steps,
            onChange = onChange,
            color = color,
            markAt = markAt,
            modifier = Modifier
                .weight(1f)
                .semantics { this.contentDescription = contentDescription },
        )
        trailing?.invoke()
        ReaderValuePill(value.toString(), modifier = Modifier.widthIn(min = 44.dp))
    }
}

/** The name on the left of a [ReaderCompactSliderRow], the same width on every row so the bars line up. */
@Composable
internal fun ReaderCompactSliderLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier.width(84.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ReaderValuePill(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelMedium,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ReaderSlider(
    value: Int,
    valueRange: IntProgression,
    steps: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.secondary,
    markAt: Int? = null,
) {
    val haptic = LocalHapticFeedback.current
    val sliderColors = SliderDefaults.colors(
        thumbColor = color,
        activeTrackColor = color,
        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        activeTickColor = Color.Transparent,
        inactiveTickColor = Color.Transparent,
    )
    val markColor = MaterialTheme.colorScheme.outline
    Slider(
        value = value,
        onValueChange = f@{
            if (it == value) return@f
            onChange(it)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        },
        modifier = modifier,
        valueRange = valueRange,
        steps = steps,
        colors = sliderColors,
        track = { sliderState ->
            SliderDefaults.Track(
                sliderState = sliderState,
                colors = sliderColors,
                modifier = if (markAt == null) {
                    Modifier
                } else {
                    val span = (valueRange.last - valueRange.first).toFloat()
                    val fraction = ((markAt - valueRange.first) / span).coerceIn(0f, 1f)
                    Modifier.drawWithContent {
                        drawContent()
                        val markWidth = 2.dp.toPx()
                        val markHeight = 12.dp.toPx()
                        drawRect(
                            color = markColor,
                            topLeft = Offset(size.width * fraction - markWidth / 2, (size.height - markHeight) / 2),
                            size = Size(markWidth, markHeight),
                        )
                    }
                },
            )
        },
    )
}

/**
 * The card of the settings used less often (choice 2B of the preview): closed at first, with how many settings
 * it holds; a tap opens it.
 */
@Composable
internal fun ReaderMoreOptionsCard(
    count: Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    ReaderSettingsCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics {
                    if (expanded) {
                        collapse {
                            expanded = false
                            true
                        }
                    } else {
                        expand {
                            expanded = true
                            true
                        }
                    }
                }
                .heightIn(min = 64.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreHoriz,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = colors.primary,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(TLMR.strings.anitenshi_reader_settings_more_options),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = pluralStringResource(TLMR.plurals.anitenshi_reader_settings_more_options_count, count, count),
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 13.sp,
                    color = colors.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = if (expanded) colors.secondaryInk else colors.onSurfaceVariant,
            )
        }
        androidx.compose.animation.AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ReaderSettingsDivider()
                content()
            }
        }
    }
}

/** A small dot with a color, for [ReaderChoicePill.swatch] and the color filter. */
internal fun solidSwatch(color: Color): Brush = SolidColor(color)

/** Half of each color, for the "Auto" background and the "White and black" flash. */
internal fun halfSwatch(left: Color, right: Color): Brush = Brush.horizontalGradient(
    0f to left,
    0.5f to left,
    0.5f to right,
    1f to right,
)
