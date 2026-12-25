package eu.kanade.presentation.more.storage

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import eu.kanade.presentation.browse.components.FilterPill
import eu.kanade.presentation.components.AniTenshiSheet
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarTitle
import eu.kanade.presentation.components.SearchToolbar
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.presentation.util.formatEpisodeNumber
import eu.kanade.tachiyomi.ui.storage.DownloadedItem
import eu.kanade.tachiyomi.ui.storage.DownloadedSort
import eu.kanade.tachiyomi.ui.storage.DownloadedState
import eu.kanade.tachiyomi.ui.storage.DownloadedTitle
import kotlinx.coroutines.launch
import tachiyomi.domain.category.model.Category
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.TabText
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.secondaryInk
import tachiyomi.presentation.core.util.selectionBar

/**
 * AniTenshi: one tab of the "Downloaded" page, anime or manga: what it shows and what it does.
 */
@Immutable
class DownloadedPage(
    val isManga: Boolean,
    val state: DownloadedState,
    val onOpenItem: (DownloadedItem) -> Unit,
    val onOpenTitle: (titleId: Long) -> Unit,
    val onOpenLibrary: () -> Unit,
    val onSortChange: (DownloadedSort) -> Unit,
    val onReversedChange: (Boolean) -> Unit,
    val onCategoryChange: (Long) -> Unit,
    val onSearchQueryChange: (String?) -> Unit,
    val onToggleItem: (itemId: Long) -> Unit,
    val onToggleTitle: (titleId: Long) -> Unit,
    val onSelectAll: () -> Unit,
    val onInvertSelection: () -> Unit,
    val onClearSelection: () -> Unit,
    val onDeleteSelected: () -> Unit,
    val onDeleteAll: (titleId: Long) -> Unit,
)

/** What the delete dialog asks about: the selected items, or every download of a title. */
private sealed interface DeleteRequest {
    data object Selected : DeleteRequest
    data class All(val title: DownloadedTitle) : DeleteRequest
}

/**
 * AniTenshi: the "Downloaded" page, which took the place of Storage: every downloaded episode and chapter one by
 * one, grouped by title, with the space it takes. Two tabs, anime and manga; a tap opens the player or the reader,
 * a long press selects.
 */
@Composable
fun DownloadedScreen(
    pages: List<DownloadedPage>,
    pagerState: PagerState,
    navigateUp: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val page = pages[pagerState.currentPage.coerceIn(0, pages.lastIndex)]
    val state = page.state

    var showSortSheet by remember { mutableStateOf(false) }
    var deleteRequest by remember { mutableStateOf<DeleteRequest?>(null) }

    BackHandler(enabled = state.selectionMode, onBack = page.onClearSelection)
    BackHandler(enabled = !state.selectionMode && state.searchQuery != null) { page.onSearchQueryChange(null) }

    Scaffold(
        topBar = {
            if (state.selectionMode) {
                AppBar(
                    titleContent = {
                        AppBarTitle(
                            pluralStringResource(
                                TLMR.plurals.anitenshi_downloaded_selected,
                                state.selection.size,
                                state.selection.size,
                            ),
                        )
                    },
                    actions = {
                        IconButton(onClick = page.onSelectAll) {
                            Icon(Icons.Outlined.SelectAll, stringResource(MR.strings.action_select_all))
                        }
                        IconButton(onClick = page.onInvertSelection) {
                            Icon(Icons.Outlined.FlipToBack, stringResource(MR.strings.action_select_inverse))
                        }
                    },
                    isActionMode = true,
                    onCancelActionMode = page.onClearSelection,
                )
            } else {
                SearchToolbar(
                    searchQuery = state.searchQuery,
                    onChangeSearchQuery = page.onSearchQueryChange,
                    titleContent = { AppBarTitle(stringResource(TLMR.strings.anitenshi_downloaded_title)) },
                    navigateUp = navigateUp,
                    searchEnabled = state.hasDownloads,
                )
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = state.selectionMode,
                enter = expandVertically(expandFrom = Alignment.Top),
                exit = shrinkVertically(shrinkTowards = Alignment.Top),
            ) {
                SelectionBar(
                    page = page,
                    onDelete = { deleteRequest = DeleteRequest.Selected },
                )
            }
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier.padding(
                top = contentPadding.calculateTopPadding(),
                start = contentPadding.calculateStartPadding(LocalLayoutDirection.current),
                end = contentPadding.calculateEndPadding(LocalLayoutDirection.current),
            ),
        ) {
            PrimaryTabRow(
                selectedTabIndex = pagerState.currentPage.coerceIn(0, pages.lastIndex),
                modifier = Modifier.zIndex(1f),
            ) {
                pages.forEachIndexed { index, tab ->
                    Tab(
                        selected = pagerState.currentPage == index,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                        text = {
                            val label = if (tab.isManga) AYMR.strings.label_manga else AYMR.strings.label_anime
                            TabText(text = stringResource(label))
                        },
                        unselectedContentColor = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.Top,
                userScrollEnabled = !state.selectionMode,
            ) { index ->
                DownloadedPageContent(
                    page = pages[index],
                    contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                    onClickSort = { showSortSheet = true },
                    onDeleteAll = { deleteRequest = DeleteRequest.All(it) },
                )
            }
        }
    }

    if (showSortSheet) {
        SortSheet(
            state = state,
            onSortChange = page.onSortChange,
            onReversedChange = page.onReversedChange,
            onCategoryChange = page.onCategoryChange,
            onDismissRequest = { showSortSheet = false },
        )
    }

    deleteRequest?.let { request ->
        DeleteDialog(
            request = request,
            page = page,
            onDismissRequest = { deleteRequest = null },
        )
    }
}

/** At the bottom while selecting: how many, how much space they free, and the one button that deletes them. */
@Composable
private fun SelectionBar(
    page: DownloadedPage,
    onDelete: () -> Unit,
) {
    val selected = page.state.selectedByTitle.flatMap { it.second }
    Surface(
        modifier = Modifier.selectionBar(page.state.selectionMode),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = itemCount(page.isManga, selected.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(
                        TLMR.strings.anitenshi_downloaded_frees,
                        formatSize(selected.sumOf { it.size.coerceAtLeast(0L) }),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = onDelete,
                enabled = selected.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(TLMR.strings.anitenshi_action_delete))
            }
        }
    }
}

/** Asks before deleting, saying what goes and how much space comes back. */
@Composable
private fun DeleteDialog(
    request: DeleteRequest,
    page: DownloadedPage,
    onDismissRequest: () -> Unit,
) {
    val isManga = page.isManga
    val groups = when (request) {
        DeleteRequest.Selected -> page.state.selectedByTitle
        is DeleteRequest.All -> listOf(request.title to request.title.items)
    }
    val items = groups.flatMap { it.second }
    if (items.isEmpty()) {
        // Gone meanwhile (deleted from somewhere else)
        LaunchedEffect(Unit) { onDismissRequest() }
        return
    }
    val which = when {
        request is DeleteRequest.All -> stringResource(
            if (isManga) {
                TLMR.strings.anitenshi_downloaded_which_all_chapters
            } else {
                TLMR.strings.anitenshi_downloaded_which_all_episodes
            },
            request.title.title,
        )

        groups.size > 1 -> stringResource(TLMR.strings.anitenshi_downloaded_which_titles, groups.size)

        else -> {
            val (title, titleItems) = groups.first()
            val res = when {
                isManga && titleItems.size == 1 -> TLMR.strings.anitenshi_downloaded_which_chapter
                isManga -> TLMR.strings.anitenshi_downloaded_which_chapters
                titleItems.size == 1 -> TLMR.strings.anitenshi_downloaded_which_episode
                else -> TLMR.strings.anitenshi_downloaded_which_episodes
            }
            stringResource(res, title.title, numberList(isManga, titleItems))
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
        iconContentColor = MaterialTheme.colorScheme.secondaryInk,
        title = {
            Text(
                text = pluralStringResource(
                    if (isManga) {
                        TLMR.plurals.anitenshi_downloaded_delete_chapters
                    } else {
                        TLMR.plurals.anitenshi_downloaded_delete_episodes
                    },
                    items.size,
                    items.size,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = which + " " + stringResource(
                        TLMR.strings.anitenshi_downloaded_frees_sentence,
                        formatSize(items.sumOf { it.size.coerceAtLeast(0L) }),
                    ),
                )
                Text(
                    text = stringResource(
                        if (isManga) {
                            TLMR.strings.anitenshi_downloaded_delete_note_manga
                        } else {
                            TLMR.strings.anitenshi_downloaded_delete_note_anime
                        },
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when (request) {
                        DeleteRequest.Selected -> page.onDeleteSelected()
                        is DeleteRequest.All -> page.onDeleteAll(request.title.id)
                    }
                    onDismissRequest()
                },
            ) {
                Text(stringResource(TLMR.strings.anitenshi_action_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(MR.strings.action_cancel))
            }
        },
    )
}

/** "1, 2 and 3", or "1, 2, 3, 4, 5 and 4 more" when there are many. */
@Composable
private fun numberList(isManga: Boolean, items: List<DownloadedItem>): String {
    val names = items.map { if (it.number >= 0) formatNumber(isManga, it.number) else it.name }
    val shown = if (names.size > MAX_NUMBERS) names.take(MAX_NUMBERS - 1) else names.dropLast(1)
    val last = if (names.size > MAX_NUMBERS) {
        val others = names.size - shown.size
        pluralStringResource(TLMR.plurals.anitenshi_downloaded_others, others, others)
    } else {
        names.last()
    }
    if (shown.isEmpty()) return last
    return stringResource(TLMR.strings.anitenshi_downloaded_list_last, shown.joinToString(", "), last)
}

private const val MAX_NUMBERS = 6

/** Sort and filter: the order of the titles and the category shown. The choice is kept. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SortSheet(
    state: DownloadedState,
    onSortChange: (DownloadedSort) -> Unit,
    onReversedChange: (Boolean) -> Unit,
    onCategoryChange: (Long) -> Unit,
    onDismissRequest: () -> Unit,
) {
    AniTenshiSheet(onDismissRequest = onDismissRequest) {
        Text(
            text = stringResource(TLMR.strings.anitenshi_downloaded_sort_filter),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        SheetSection(stringResource(TLMR.strings.anitenshi_downloaded_sort_by)) {
            DownloadedSort.entries.forEach { sort ->
                FilterPill(
                    text = sortLabel(sort),
                    selected = state.sort == sort,
                    onClick = { onSortChange(sort) },
                )
            }
        }

        SheetSection(stringResource(TLMR.strings.anitenshi_downloaded_order)) {
            val (usual, other) = when (state.sort) {
                DownloadedSort.Size ->
                    TLMR.strings.anitenshi_downloaded_biggest_first to TLMR.strings.anitenshi_downloaded_smallest_first

                DownloadedSort.Name ->
                    TLMR.strings.anitenshi_downloaded_a_to_z to TLMR.strings.anitenshi_downloaded_z_to_a

                DownloadedSort.Date ->
                    TLMR.strings.anitenshi_downloaded_newest_first to TLMR.strings.anitenshi_downloaded_oldest_first
            }
            FilterPill(
                text = stringResource(usual),
                selected = !state.reversed,
                onClick = { onReversedChange(false) },
            )
            FilterPill(
                text = stringResource(other),
                selected = state.reversed,
                onClick = { onReversedChange(true) },
            )
        }

        if (state.hasCategories()) {
            SheetSection(stringResource(TLMR.strings.anitenshi_downloaded_category)) {
                FilterPill(
                    text = stringResource(TLMR.strings.anitenshi_downloaded_all),
                    selected = state.category == DownloadedState.ALL_CATEGORIES,
                    onClick = { onCategoryChange(DownloadedState.ALL_CATEGORIES) },
                )
                state.categories.forEach { category ->
                    FilterPill(
                        text = categoryName(category),
                        selected = state.category == category.id,
                        onClick = { onCategoryChange(category.id) },
                    )
                }
            }
        }

        Text(
            text = stringResource(TLMR.strings.anitenshi_downloaded_choice_kept),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SheetSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp),
    )
    FlowRow(
        modifier = Modifier.padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

/** True when there's a category to choose besides the default one. */
internal fun DownloadedState.hasCategories(): Boolean = categories.any { !it.isSystemCategory }

@Composable
internal fun categoryName(category: Category): String {
    return if (category.isSystemCategory) stringResource(MR.strings.label_default) else category.name
}

@Composable
internal fun sortLabel(sort: DownloadedSort): String {
    return stringResource(
        when (sort) {
            DownloadedSort.Size -> TLMR.strings.anitenshi_downloaded_sort_size
            DownloadedSort.Name -> TLMR.strings.anitenshi_downloaded_sort_name
            DownloadedSort.Date -> TLMR.strings.anitenshi_downloaded_sort_date
        },
    )
}

/** "4 episodes", "1 chapter". */
@Composable
internal fun itemCount(isManga: Boolean, count: Int): String {
    return if (isManga) {
        pluralStringResource(MR.plurals.manga_num_chapters, count, count)
    } else {
        pluralStringResource(AYMR.plurals.anime_num_episodes, count, count)
    }
}

/** "1,24 GB", "486 MB": as Android writes sizes, in the language of the phone. */
@Composable
internal fun formatSize(bytes: Long): String {
    return Formatter.formatFileSize(LocalContext.current, bytes)
}

internal fun formatNumber(isManga: Boolean, number: Double): String {
    return if (isManga) formatChapterNumber(number) else formatEpisodeNumber(number)
}
