package eu.kanade.presentation.entries.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Input
import androidx.compose.material.icons.automirrored.outlined.LabelOff
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.NewLabel
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import eu.kanade.presentation.components.EntryDownloadDropdownMenu
import eu.kanade.presentation.entries.DownloadAction
import eu.kanade.tachiyomi.R
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.Label
import mihon.icons.materialsymbols.rounded.BookmarkAdd
import mihon.icons.materialsymbols.rounded.Delete
import mihon.icons.materialsymbols.rounded.DoneAll
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.rounded.RemoveDone
import mihon.icons.materialsymbols.rounded.SwapCalls
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The bar for the selected episodes or chapters. A command that is null has nothing to do on them.
 *
 * @param selectedCount how many are selected.
 * @param selectedName the name of the one selected, null when there are more.
 */
@Composable
fun EntryBottomActionMenu(
    visible: Boolean,
    isManga: Boolean,
    selectedCount: Int,
    selectedName: String?,
    modifier: Modifier = Modifier,
    onBookmarkClicked: (() -> Unit)? = null,
    onRemoveBookmarkClicked: (() -> Unit)? = null,
    onFillermarkClicked: (() -> Unit)? = null,
    onRemoveFillermarkClicked: (() -> Unit)? = null,
    onMarkAsViewedClicked: (() -> Unit)? = null,
    onMarkAsUnviewedClicked: (() -> Unit)? = null,
    onMarkPreviousAsViewedClicked: (() -> Unit)? = null,
    onDownloadClicked: (() -> Unit)? = null,
    onDeleteClicked: (() -> Unit)? = null,
    onExternalClicked: (() -> Unit)? = null,
    onInternalClicked: (() -> Unit)? = null,
    onSetDateClicked: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val playerPreferences = remember(context) { context.appGraph.playerPreferences }
    val usesExternalPlayer = playerPreferences.alwaysUseExternalPlayer().get()

    val viewed = onMarkAsViewedClicked?.let { viewedCommand(isManga, selectedCount, it) }
    val unviewed = onMarkAsUnviewedClicked?.let { unviewedCommand(isManga, selectedCount, it) }
    val download = onDownloadClicked?.let { onClick ->
        SelectionCommand(
            icon = MaterialSymbols.Rounded.Download,
            name = stringResource(MR.strings.action_download),
            label = stringResource(MR.strings.action_download),
            onClick = onClick,
        )
    }
    val delete = onDeleteClicked?.let { onClick ->
        SelectionCommand(
            icon = MaterialSymbols.Rounded.Delete,
            name = stringResource(MR.strings.action_delete),
            label = stringResource(TLMR.strings.anitenshi_selection_delete_downloads),
            isDestructive = true,
            onClick = onClick,
        )
    }
    val bookmark = when {
        onBookmarkClicked != null -> SelectionCommand(
            icon = MaterialSymbols.Rounded.BookmarkAdd,
            name = stringResource(TLMR.strings.anitenshi_selection_bookmark),
            label = stringResource(MR.strings.action_bookmark),
            onClick = onBookmarkClicked,
        )
        onRemoveBookmarkClicked != null -> SelectionCommand(
            icon = Icons.Filled.Bookmark,
            name = stringResource(TLMR.strings.anitenshi_selection_bookmark),
            label = stringResource(MR.strings.action_remove_bookmark),
            isOn = true,
            onClick = onRemoveBookmarkClicked,
        )
        else -> null
    }

    val play = when {
        isManga -> null
        onExternalClicked != null && !usesExternalPlayer -> SelectionCommand(
            icon = Icons.AutoMirrored.Outlined.OpenInNew,
            name = stringResource(TLMR.strings.anitenshi_selection_player),
            label = stringResource(TLMR.strings.anitenshi_selection_play_external),
            hint = stringResource(TLMR.strings.anitenshi_selection_play_external_hint),
            onClick = onExternalClicked,
        )
        onInternalClicked != null && usesExternalPlayer -> SelectionCommand(
            icon = Icons.AutoMirrored.Outlined.Input,
            name = stringResource(TLMR.strings.anitenshi_selection_player),
            label = stringResource(TLMR.strings.anitenshi_selection_play_internal),
            onClick = onInternalClicked,
        )
        else -> null
    }
    val previous = onMarkPreviousAsViewedClicked?.let { onClick ->
        SelectionCommand(
            icon = ImageVector.vectorResource(R.drawable.ic_done_prev_24dp),
            name = stringResource(TLMR.strings.anitenshi_selection_previous),
            label = stringResource(
                if (isManga) {
                    TLMR.strings.anitenshi_selection_previous_read
                } else {
                    TLMR.strings.anitenshi_selection_previous_seen
                },
            ),
            hint = stringResource(
                if (isManga) {
                    TLMR.strings.anitenshi_selection_previous_read_hint
                } else {
                    TLMR.strings.anitenshi_selection_previous_seen_hint
                },
            ),
            onClick = onClick,
        )
    }
    val filler = when {
        onFillermarkClicked != null -> SelectionCommand(
            icon = Icons.Outlined.NewLabel,
            name = stringResource(TLMR.strings.anitenshi_selection_filler),
            label = stringResource(TLMR.strings.anitenshi_selection_mark_filler),
            hint = stringResource(TLMR.strings.anitenshi_selection_mark_filler_hint),
            onClick = onFillermarkClicked,
        )
        onRemoveFillermarkClicked != null -> SelectionCommand(
            icon = Icons.AutoMirrored.Outlined.LabelOff,
            name = stringResource(TLMR.strings.anitenshi_selection_filler),
            label = stringResource(TLMR.strings.anitenshi_selection_unmark_filler),
            isOn = true,
            onClick = onRemoveFillermarkClicked,
        )
        else -> null
    }
    val date = onSetDateClicked?.let { onClick ->
        SelectionCommand(
            icon = Icons.Outlined.EditCalendar,
            name = stringResource(TLMR.strings.anitenshi_selection_date),
            label = stringResource(TLMR.strings.anitenshi_selection_change_date),
            onClick = onClick,
        )
    }

    val main = listOfNotNull(viewed ?: unviewed, download ?: delete, bookmark)
    SelectionCommandsBar(
        visible = visible,
        commands = SelectionCommands.of(
            title = selectedName ?: pluralStringResource(
                if (isManga) MR.plurals.manga_num_chapters else AYMR.plurals.anime_num_episodes,
                selectedCount,
                selectedCount,
            ),
            main = main,
            others = listOfNotNull(play, previous, unviewed, filler, date, delete) - main.toSet(),
        ),
        modifier = modifier,
    )
}

/** The bar for the titles selected in the library, or the one title when [selectedName] isn't null. */
@Composable
fun LibraryBottomActionMenu(
    visible: Boolean,
    selectedCount: Int,
    selectedName: String?,
    onChangeCategoryClicked: () -> Unit,
    onMarkAsViewedClicked: () -> Unit,
    onMarkAsUnviewedClicked: () -> Unit,
    onDownloadClicked: ((DownloadAction) -> Unit)?,
    onDeleteClicked: () -> Unit,
    onMigrateClicked: (() -> Unit)? = null,
    // SY -->
    onClickResetInfo: (() -> Unit)?,
    // SY <--
    isManga: Boolean,
    modifier: Modifier = Modifier,
) {
    val download = onDownloadClicked?.let { onDownload ->
        SelectionCommand(
            icon = MaterialSymbols.Rounded.Download,
            name = stringResource(MR.strings.action_download),
            label = stringResource(MR.strings.action_download),
            menu = { expanded, onDismissRequest ->
                EntryDownloadDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = onDismissRequest,
                    onDownloadClicked = onDownload,
                    isManga = isManga,
                )
            },
        )
    }
    val category = SelectionCommand(
        icon = MaterialSymbols.AutoMirroredRounded.Label,
        name = stringResource(MR.strings.categories),
        label = stringResource(MR.strings.action_move_category),
        onClick = onChangeCategoryClicked,
    )
    val migrate = onMigrateClicked?.let { onClick ->
        SelectionCommand(
            icon = MaterialSymbols.Rounded.SwapCalls,
            name = stringResource(MR.strings.action_migrate),
            label = stringResource(TLMR.strings.anitenshi_failed_updates_migrate),
            hint = stringResource(TLMR.strings.anitenshi_selection_migrate_hint),
            onClick = onClick,
        )
    }
    val resetInfo = onClickResetInfo?.let { onClick ->
        SelectionCommand(
            icon = Icons.Outlined.Restore,
            name = stringResource(TLMR.strings.reset_info),
            label = stringResource(TLMR.strings.reset_info),
            hint = stringResource(TLMR.strings.anitenshi_selection_reset_info_hint),
            onClick = onClick,
        )
    }
    val delete = SelectionCommand(
        icon = MaterialSymbols.Rounded.Delete,
        name = stringResource(MR.strings.action_delete),
        label = stringResource(MR.strings.action_delete),
        hint = stringResource(TLMR.strings.anitenshi_selection_delete_title_hint),
        isDestructive = true,
        onClick = onDeleteClicked,
    )

    SelectionCommandsBar(
        visible = visible,
        commands = SelectionCommands.of(
            title = selectedName
                ?: pluralStringResource(TLMR.plurals.anitenshi_library_titles, selectedCount, selectedCount),
            // All the episodes of a title: always more than one
            main = listOfNotNull(viewedCommand(isManga, 2, onMarkAsViewedClicked), download, category),
            others = listOfNotNull(
                unviewedCommand(isManga, 2, onMarkAsUnviewedClicked),
                migrate,
                resetInfo,
                delete,
            ),
        ),
        modifier = modifier,
    )
}

@Composable
private fun viewedCommand(isManga: Boolean, count: Int, onClick: () -> Unit) = SelectionCommand(
    icon = MaterialSymbols.Rounded.DoneAll,
    name = pluralStringResource(
        if (isManga) TLMR.plurals.anitenshi_selection_read else TLMR.plurals.anitenshi_selection_seen,
        count,
    ),
    label = stringResource(if (isManga) MR.strings.action_mark_as_read else AYMR.strings.action_mark_as_seen),
    onClick = onClick,
)

@Composable
private fun unviewedCommand(isManga: Boolean, count: Int, onClick: () -> Unit) = SelectionCommand(
    icon = MaterialSymbols.Rounded.RemoveDone,
    name = pluralStringResource(
        if (isManga) TLMR.plurals.anitenshi_selection_unread else TLMR.plurals.anitenshi_selection_unseen,
        count,
    ),
    label = pluralStringResource(
        if (isManga) TLMR.plurals.anitenshi_selection_mark_unread else TLMR.plurals.anitenshi_selection_mark_unseen,
        count,
    ),
    hint = stringResource(TLMR.strings.anitenshi_selection_mark_unseen_hint),
    onClick = onClick,
)
