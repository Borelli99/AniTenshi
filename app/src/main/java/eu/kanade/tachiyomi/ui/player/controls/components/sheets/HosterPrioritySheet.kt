package eu.kanade.tachiyomi.ui.player.controls.components.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.player.components.PlayerSheet
import eu.kanade.presentation.reader.settings.ReaderSettingsCard
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * Lets the user reorder the hosters of the current episode and turn some of them off.
 *
 * AniTenshi: "Save" is the gold button; the hosters sit in a card with their place in the order. The list in
 * Settings › Player (HosterPriorityList) stays as it was.
 *
 * @param hosterNames the hosters in their current order.
 * @param onSave receives every hoster name, highest priority first, and the disabled ones.
 */
@Composable
fun HosterPrioritySheet(
    hosterNames: List<String>,
    disabledNames: Set<String>,
    onSave: (List<String>, Set<String>) -> Unit,
    onDismissRequest: () -> Unit,
    dismissSheet: Boolean,
    modifier: Modifier = Modifier,
) {
    var order by remember { mutableStateOf(hosterNames) }
    var disabled by remember { mutableStateOf(disabledNames) }

    PlayerSheet(
        onDismissRequest = onDismissRequest,
        dismissEvent = dismissSheet,
        modifier = modifier,
    ) {
        Column {
            // AniTenshi: "server" instead of "hoster", as in the settings (settings texts, round 2)
            PlayerSheetHeader(title = stringResource(TLMR.strings.anitenshi_player_server_priority)) {
                Button(onClick = { onSave(order, disabled) }) {
                    Text(text = stringResource(MR.strings.action_save))
                }
            }
            PlayerSheetBody {
                Text(
                    text = stringResource(TLMR.strings.anitenshi_player_server_priority_info),
                    modifier = Modifier.padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ReaderSettingsCard {
                    order.forEachIndexed { index, name ->
                        PlayerHosterPriorityRow(
                            position = index + 1,
                            name = name,
                            enabled = name !in disabled,
                            canMoveUp = index > 0,
                            canMoveDown = index < order.lastIndex,
                            onToggle = {
                                disabled = if (name in disabled) disabled - name else disabled + name
                            },
                            onMoveUp = { order = order.swapped(index, index - 1) },
                            onMoveDown = { order = order.swapped(index, index + 1) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerHosterPriorityRow(
    position: Int,
    name: String,
    enabled: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(start = 4.dp, end = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = position.toString(),
            modifier = Modifier.width(22.dp),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .toggleable(value = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
                .heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = enabled, onCheckedChange = null, modifier = Modifier.padding(horizontal = 8.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        PlayerSheetIconButton(
            icon = Icons.Outlined.ArrowUpward,
            contentDescription = null,
            onClick = onMoveUp,
            modifier = Modifier.size(36.dp),
            enabled = canMoveUp,
            containerColor = colors.surfaceContainerHigh,
        )
        PlayerSheetIconButton(
            icon = Icons.Outlined.ArrowDownward,
            contentDescription = null,
            onClick = onMoveDown,
            modifier = Modifier.size(36.dp),
            enabled = canMoveDown,
            containerColor = colors.surfaceContainerHigh,
        )
    }
}

private fun <T> List<T>.swapped(from: Int, to: Int): List<T> = toMutableList().apply {
    this[from] = this[to].also { this[to] = this[from] }
}
