package eu.kanade.tachiyomi.ui.player.controls.components.panels

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import eu.kanade.presentation.player.components.RepeatingIconButton
import eu.kanade.presentation.theme.colorscheme.AniTenshiColorScheme
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlayerSheetHeader
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlayerSheetIconButton
import mihon.app.di.appGraph
import mihon.presentation.core.util.isTabletUi
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.focusHaloInside
import tachiyomi.presentation.core.util.rememberIsTelevisionDevice
import tachiyomi.presentation.core.util.rememberTelevisionTextField

/*
 * AniTenshi: the player's side panels (subtitle settings, subtitle and audio delay, video filters) in the look of
 * the preview "AniTenshi – Pannelli del player" (2 December 2026, part 2). Same place as the sheets of part 1: on
 * the right with the screen sideways, from the bottom with the screen upright. Unlike the sheets they don't dim
 * the video and they are see-through ("Panel opacity" in Settings › Player), so the change shows on the video
 * while you make it; a tap on the video still closes them, as before.
 */

private val SIDE_PANEL_WIDTH = 400.dp
private val SIDE_PANEL_WIDTH_TABLET = 420.dp
private val BOTTOM_PANEL_MAX_WIDTH = 560.dp
private val BOTTOM_PANEL_MIN_HEIGHT = 240.dp
private const val USUAL_VIDEO_ASPECT = 16f / 9f

/**
 * The AniTenshi night blue and gold, with the panel and its cards as see-through as "Panel opacity" says (60% at
 * first): the cards stay a little more solid than the panel, so the text on them reads well.
 */
@Composable
fun PlayerPanelTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val opacity = remember(context) {
        (context.appGraph.playerPreferences.panelOpacity().get() / 100f).coerceIn(0f, 1f)
    }
    val base = AniTenshiColorScheme.darkScheme
    val cardOpacity = opacity + (1f - opacity) / 2f
    MaterialTheme(
        colorScheme = base.copy(
            surface = base.surface.copy(alpha = opacity),
            surfaceContainer = base.surfaceContainer.copy(alpha = cardOpacity),
        ),
        content = content,
    )
}

/**
 * The container of a side panel: its title with the ✕ (and [actions] before it), then [content]. Sideways it is
 * as high as the screen on the right; upright it comes from the bottom and stops under a 16:9 video in the middle
 * of the screen, so the video and its subtitles stay in sight.
 */
@Composable
fun PlayerSidePanel(
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onDismissRequest)
    val configuration = LocalConfiguration.current
    val onSide = configuration.orientation == ORIENTATION_LANDSCAPE
    val sidePanelWidth = min(
        if (isTabletUi()) SIDE_PANEL_WIDTH_TABLET else SIDE_PANEL_WIDTH,
        configuration.screenWidthDp.dp * 0.7f,
    )
    val screenHeight = configuration.screenHeightDp.dp
    val videoHeight = configuration.screenWidthDp.dp / USUAL_VIDEO_ASPECT
    val bottomPanelMaxHeight = ((screenHeight - videoHeight) / 2).coerceAtLeast(BOTTOM_PANEL_MIN_HEIGHT)

    PlayerPanelTheme {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = if (onSide) Alignment.CenterEnd else Alignment.BottomCenter,
        ) {
            Surface(
                modifier = Modifier
                    .then(
                        if (onSide) {
                            Modifier
                                .fillMaxHeight()
                                .width(sidePanelWidth)
                        } else {
                            Modifier
                                .widthIn(max = BOTTOM_PANEL_MAX_WIDTH)
                                .fillMaxWidth()
                                .heightIn(max = bottomPanelMaxHeight)
                        },
                    )
                    .then(modifier)
                    .windowInsetsPadding(
                        WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    ),
                shape = if (onSide) {
                    RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
                } else {
                    RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                },
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column {
                    PlayerSheetHeader(title = title) {
                        actions()
                        PlayerSheetIconButton(
                            icon = Icons.Outlined.Close,
                            contentDescription = stringResource(MR.strings.action_close),
                            onClick = onDismissRequest,
                        )
                    }
                    content()
                }
            }
        }
    }
}

/** Pills at the top of a panel, one per page, like the reader's «Lettura · Generale · Colori». */
@Composable
fun PlayerPanelTabs(
    tabs: List<Pair<String, ImageVector>>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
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

/**
 * A number with − and + (they repeat while held) and the value in gold in the middle, which can also be typed.
 * An Int version of the old outlined chooser.
 */
@Composable
fun PlayerIntStepper(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
    step: Int,
    modifier: Modifier = Modifier,
    suffix: String? = null,
) {
    var valueString by remember { mutableStateOf("$value") }
    LaunchedEffect(value) {
        if (valueString.isBlank() && value == 0) return@LaunchedEffect
        valueString = value.toString()
    }
    PlayerStepperRow(
        label = label,
        valueString = valueString,
        onValueStringChange = { newValue ->
            if (newValue.isBlank()) {
                valueString = newValue
                onChange(0)
            }
            runCatching {
                val intValue = if (newValue.trimStart() == "-") -0 else newValue.toInt()
                onChange(intValue)
                valueString = newValue
            }
        },
        onMinus = { onChange(value - step) },
        onPlus = { onChange(value + step) },
        numberFilter = INT_INPUT,
        modifier = modifier,
        suffix = suffix,
    )
}

/** The Float version of [PlayerIntStepper]; under it the old "value too big / too small" when out of range. */
@Composable
fun PlayerFloatStepper(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
    step: Float,
    min: Float,
    max: Float,
    modifier: Modifier = Modifier,
) {
    var valueString by remember { mutableStateOf("$value") }
    LaunchedEffect(value) {
        if (valueString.isBlank() && value == 0f) return@LaunchedEffect
        valueString = value.toString().dropLastWhile { it == '0' }.dropLastWhile { it == '.' }
    }
    val isError = value > max || value < min
    Column(modifier = modifier) {
        PlayerStepperRow(
            label = label,
            valueString = valueString,
            onValueStringChange = { newValue ->
                if (newValue.isBlank()) {
                    valueString = newValue
                    onChange(0f)
                }
                runCatching {
                    if (newValue.startsWith('.')) return@runCatching
                    val floatValue = if (newValue.trimStart() == "-") -0f else newValue.toFloat()
                    onChange(floatValue)
                    valueString = newValue
                }
            },
            onMinus = { onChange(value - step) },
            onPlus = { onChange(value + step) },
            numberFilter = DECIMAL_INPUT,
            isError = isError,
        )
        if (isError) {
            Text(
                text = stringResource(
                    if (value > max) {
                        AYMR.strings.numeric_chooser_value_too_big
                    } else {
                        AYMR.strings.numeric_chooser_value_too_small
                    },
                ),
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(end = 52.dp, bottom = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

private val INT_INPUT = Regex("-?[0-9]*")
private val DECIMAL_INPUT = Regex("-?([0-9]+\\.?[0-9]*)?")

@Composable
private fun PlayerStepperRow(
    label: String,
    valueString: String,
    onValueStringChange: (String) -> Unit,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    numberFilter: Regex,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    isError: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val valueColor = if (isError) colors.error else colors.secondary
    val textState = rememberTextFieldState(valueString)
    val currentValueString by rememberUpdatedState(valueString)
    // The value changed from outside (− and +, the reset, a measure): show it
    LaunchedEffect(valueString) {
        if (textState.text.toString() != valueString) textState.setTextAndPlaceCursorAtEnd(valueString)
    }
    // What is typed goes to the stepper (only numbers get in, see numberFilter)
    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }.collect { typed ->
            if (typed != currentValueString) onValueStringChange(typed)
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 10.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        RepeatingIconButton(
            onClick = onMinus,
            modifier = Modifier.background(colors.surfaceContainerHigh, CircleShape),
        ) {
            Icon(imageVector = Icons.Outlined.Remove, contentDescription = null)
        }
        val television = rememberTelevisionTextField()
        // Only on a TV: typing with some keyboards would show the halo on a phone too
        val halo = if (rememberIsTelevisionDevice()) {
            Modifier.focusHaloInside(RoundedCornerShape(12.dp))
        } else {
            Modifier
        }
        Row(
            modifier = halo
                .then(television.modifier)
                .widthIn(min = 104.dp)
                .heightIn(min = 40.dp)
                .background(colors.surfaceContainerHigh, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                state = textState,
                modifier = Modifier
                    .width(if (suffix != null) 56.dp else 72.dp)
                    .semantics { contentDescription = label },
                inputTransformation = InputTransformation {
                    if (!numberFilter.matches(asCharSequence())) revertAllChanges()
                },
                textStyle = MaterialTheme.typography.titleSmall.copy(
                    color = valueColor,
                    fontWeight = FontWeight.Bold,
                    textAlign = if (suffix != null) TextAlign.End else TextAlign.Center,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(colors.secondary),
            )
            if (suffix != null) {
                Text(
                    text = suffix,
                    modifier = Modifier.padding(start = 4.dp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = valueColor,
                )
            }
        }
        RepeatingIconButton(
            onClick = onPlus,
            modifier = Modifier.background(colors.surfaceContainerHigh, CircleShape),
        ) {
            Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
        }
    }
}
