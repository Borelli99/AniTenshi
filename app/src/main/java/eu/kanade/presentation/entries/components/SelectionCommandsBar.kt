package eu.kanade.presentation.entries.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.AniTenshiSheet
import eu.kanade.presentation.components.AniTenshiSheetRow
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.secondaryInk
import tachiyomi.presentation.core.util.FocusHaloRipple
import tachiyomi.presentation.core.util.focusHaloInside
import tachiyomi.presentation.core.util.selectionBar

/**
 * AniTenshi: something to do with the selected elements.
 *
 * @param name the word under the icon, in the bar.
 * @param label what it does, in the panel and for who has the screen read aloud.
 * @param hint a line under [label], for what isn't clear from it.
 * @param isOn gold, for what the selected elements already have and a tap takes away (the bookmark).
 * @param isDestructive red in the panel, for what deletes.
 * @param menu opened by the command in place of [onClick], when there is a choice to make.
 */
internal class SelectionCommand(
    val icon: ImageVector,
    val name: String,
    val label: String,
    val hint: String? = null,
    val isOn: Boolean = false,
    val isDestructive: Boolean = false,
    val menu: (@Composable (expanded: Boolean, onDismissRequest: () -> Unit) -> Unit)? = null,
    val onClick: () -> Unit = {},
)

/** What the bar shows, and what the panel behind its last button does. */
internal data class SelectionCommands<T>(
    val title: String,
    val inBar: List<T>,
    val inPanel: List<T>,
) {
    companion object {
        /** A panel for one command alone would only be a tap more: that one stays in the bar. */
        fun <T> of(title: String, main: List<T>, others: List<T>): SelectionCommands<T> =
            if (others.size > 1) {
                SelectionCommands(title, main, others)
            } else {
                SelectionCommands(title, main + others, emptyList())
            }
    }
}

/**
 * AniTenshi: the bar at the bottom while elements are selected (Angelo, 25 December 2026: 1A 2A 3A). It used to have
 * up to eight icons without a name. Now the few commands used most have their name under the icon, and the others are
 * in a panel that explains them.
 */
@Composable
internal fun SelectionCommandsBar(
    visible: Boolean,
    commands: SelectionCommands<SelectionCommand>,
    modifier: Modifier = Modifier,
) {
    var isPanelOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (!visible) isPanelOpen = false
    }

    // While the bar closes nothing is selected any more, and its commands would change under the eyes
    val lastShown = remember { arrayOf(commands) }
    if (visible) lastShown[0] = commands
    val shown = lastShown[0]

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(expandFrom = Alignment.Bottom),
        exit = shrinkVertically(shrinkTowards = Alignment.Bottom),
    ) {
        Surface(
            modifier = modifier.selectionBar(visible),
            shape = MaterialTheme.shapes.large.copy(
                bottomEnd = ZeroCornerSize,
                bottomStart = ZeroCornerSize,
            ),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                shown.inBar.forEach { command -> BarCommand(command, isEnabled = visible) }
                if (shown.inPanel.isNotEmpty()) {
                    val more = stringResource(MR.strings.label_more)
                    BarCommand(
                        command = SelectionCommand(
                            icon = Icons.Outlined.MoreHoriz,
                            name = more,
                            label = more,
                            onClick = { isPanelOpen = true },
                        ),
                        isEnabled = visible,
                    )
                }
            }
        }
    }

    if (visible && isPanelOpen) {
        CommandsPanel(commands = shown, onDismissRequest = { isPanelOpen = false })
    }
}

@Composable
private fun RowScope.BarCommand(
    command: SelectionCommand,
    isEnabled: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    var isMenuOpen by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier.weight(1f),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // AniTenshi: the focus halo (remote control, keyboard)
                .focusHaloInside(CommandShape)
                .clip(CommandShape)
                .clickable(
                    interactionSource = null,
                    indication = FocusHaloRipple,
                    enabled = isEnabled,
                    onClick = { if (command.menu != null) isMenuOpen = true else command.onClick() },
                )
                .semantics { contentDescription = command.label }
                .heightIn(min = 60.dp)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = command.icon,
                contentDescription = null,
                tint = if (command.isOn) colors.secondaryInk else colors.onSurfaceVariant,
            )
            // With big system fonts the name shrinks instead of being cut
            BasicText(
                text = command.name,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = colors.onSurface,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp),
            )
        }
        command.menu?.invoke(isMenuOpen) { isMenuOpen = false }
    }
}

@Composable
private fun CommandsPanel(
    commands: SelectionCommands<SelectionCommand>,
    onDismissRequest: () -> Unit,
) {
    AniTenshiSheet(onDismissRequest = onDismissRequest) {
        Text(
            text = commands.title,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        // A phone on its side has no room for all of them
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            commands.inPanel.forEach { command ->
                AniTenshiSheetRow(
                    icon = command.icon,
                    label = command.label,
                    hint = command.hint,
                    onClick = {
                        onDismissRequest()
                        command.onClick()
                    },
                    isDestructive = command.isDestructive,
                )
            }
        }
    }
}

private val CommandShape = RoundedCornerShape(16.dp)
