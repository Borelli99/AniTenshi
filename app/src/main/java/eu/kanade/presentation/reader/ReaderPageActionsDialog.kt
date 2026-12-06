package eu.kanade.presentation.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.reader.settings.ReaderSettingsCard
import eu.kanade.presentation.reader.settings.ReaderSettingsDivider
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.AdaptiveSheet
import tachiyomi.presentation.core.i18n.stringResource

/** AniTenshi: from this width the actions go on two columns, so the panel stays low and the page in sight. */
private val TWO_COLUMNS_MIN_WIDTH = 480.dp

/** AniTenshi: which page the actions are for, when two pages are shown side by side. */
private enum class PageActionsTarget { First, Second, Combined }

private class PageAction(val title: String, val icon: ImageVector, val onClick: () -> Unit)

/**
 * The actions on a page of the reader (long press on a page).
 *
 * AniTenshi: in the look of the reader's settings panel (preview "AniTenshi – Menu ⋮ e azioni della pagina",
 * 6 December 2026, choices 5A and 6A): from the bottom on phones and tablets alike, at most 560 dp wide; the
 * actions are full-width rows in a card, a gold icon and the text on one line, instead of four narrow buttons that
 * broke the words in half ("Condivid-i"); from 480 dp of width they go on two columns. With two pages side by side,
 * three pills choose the page (first, second, the two combined) and the same actions follow; copying to the
 * clipboard now works for the second and the combined page too. A combined page cannot be a cover.
 */
@Composable
@Suppress("ParameterNaming")
fun ReaderPageActionsDialog(
    onDismissRequest: () -> Unit,
    // SY -->
    onSetAsCover: (useExtraPage: Boolean) -> Unit,
    onShare: (copy: Boolean, useExtraPage: Boolean) -> Unit,
    onSave: (useExtraPage: Boolean) -> Unit,
    onShareCombined: (copy: Boolean) -> Unit,
    onSaveCombined: () -> Unit,
    hasExtraPage: Boolean,
    // SY <--
) {
    var showSetCoverDialog by remember { mutableStateOf(false) }
    // SY -->
    var useExtraPage by remember { mutableStateOf(false) }
    // SY <--
    var target by rememberSaveable { mutableStateOf(PageActionsTarget.First) }

    val setAsCover = stringResource(MR.strings.set_as_cover)
    val copy = stringResource(MR.strings.action_copy_to_clipboard)
    val share = stringResource(MR.strings.action_share)
    val save = stringResource(MR.strings.action_save)
    val actions = when (if (hasExtraPage) target else PageActionsTarget.First) {
        PageActionsTarget.First, PageActionsTarget.Second -> {
            val second = hasExtraPage && target == PageActionsTarget.Second
            listOf(
                PageAction(setAsCover, Icons.Outlined.Image) {
                    useExtraPage = second
                    showSetCoverDialog = true
                },
                PageAction(copy, Icons.Outlined.ContentCopy) {
                    onShare(true, second)
                    onDismissRequest()
                },
                PageAction(share, Icons.Outlined.Share) {
                    onShare(false, second)
                    onDismissRequest()
                },
                PageAction(save, Icons.Outlined.Save) {
                    onSave(second)
                    onDismissRequest()
                },
            )
        }

        PageActionsTarget.Combined -> listOf(
            PageAction(copy, Icons.Outlined.ContentCopy) {
                onShareCombined(true)
                onDismissRequest()
            },
            PageAction(share, Icons.Outlined.Share) {
                onShareCombined(false)
                onDismissRequest()
            },
            PageAction(save, Icons.Outlined.Save) {
                onSaveCombined()
                onDismissRequest()
            },
        )
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true,
        ),
    ) {
        AdaptiveSheet(
            isTabletUi = false,
            enableImplicitDismiss = true,
            onDismissRequest = onDismissRequest,
            sheetMaxWidth = 560.dp,
            containerColor = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 32.dp, height = 4.dp)
                        .background(MaterialTheme.colorScheme.outline, CircleShape),
                )
                if (hasExtraPage) {
                    PageActionsTabs(selected = target, onSelect = { target = it })
                }
                ReaderSettingsCard {
                    BoxWithConstraints {
                        val columns = if (maxWidth >= TWO_COLUMNS_MIN_WIDTH) 2 else 1
                        Column {
                            actions.chunked(columns).forEachIndexed { index, rowActions ->
                                if (index > 0) ReaderSettingsDivider()
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    rowActions.forEach { action ->
                                        PageActionRow(action = action, modifier = Modifier.weight(1f))
                                    }
                                    if (rowActions.size < columns) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSetCoverDialog) {
        SetCoverDialog(
            onConfirm = {
                // SY -->
                onSetAsCover(useExtraPage)
                showSetCoverDialog = false
                useExtraPage = false
                // SY <--
            },
            onDismiss = { showSetCoverDialog = false },
        )
    }
}

/** AniTenshi: the three pills that choose the page, like the ones at the top of the reader's settings. */
@Composable
private fun PageActionsTabs(
    selected: PageActionsTarget,
    onSelect: (PageActionsTarget) -> Unit,
) {
    val tabs = listOf(
        PageActionsTarget.First to stringResource(TLMR.strings.anitenshi_reader_page_actions_first),
        PageActionsTarget.Second to stringResource(TLMR.strings.anitenshi_reader_page_actions_second),
        PageActionsTarget.Combined to stringResource(TLMR.strings.anitenshi_reader_page_actions_combined),
    )
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tabs.forEach { (tab, title) ->
            val isSelected = tab == selected
            Surface(
                onClick = { onSelect(tab) },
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
                Box(
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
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

/** AniTenshi: one action, a gold icon and its text on a full-width row. */
@Composable
private fun PageActionRow(
    action: PageAction,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = action.onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = action.icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = action.title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SetCoverDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        text = {
            Text(stringResource(MR.strings.confirm_set_image_as_cover))
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(MR.strings.action_cancel))
            }
        },
        onDismissRequest = onDismiss,
    )
}
