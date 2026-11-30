package eu.kanade.presentation.browse.manga.components

import androidx.compose.runtime.Composable
import eu.kanade.presentation.browse.GlobalSearchTopBar
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSourceFilter

/**
 * AniTenshi: the AniTenshi bar of the global search (rounded field, filter pills as in Browse with how many sources
 * each one searches, the gold progress line), see [GlobalSearchTopBar].
 *
 * @param pinnedCount null in the migration, whose sources are chosen on the screen before; there "Pinned" only
 * narrowed that choice down, to nothing when none of the chosen sources was pinned.
 */
@Composable
fun GlobalMangaSearchToolbar(
    searchQuery: String?,
    progress: Int,
    total: Int,
    found: Int,
    navigateUp: () -> Unit,
    onChangeSearchQuery: (String?) -> Unit,
    onSearch: (String) -> Unit,
    sourceFilter: MangaSourceFilter,
    onChangeSearchFilter: (MangaSourceFilter) -> Unit,
    onlyShowHasResults: Boolean,
    onToggleResults: () -> Unit,
    pinnedCount: Int?,
    allCount: Int?,
) {
    GlobalSearchTopBar(
        searchQuery = searchQuery,
        onChangeSearchQuery = onChangeSearchQuery,
        onSearch = onSearch,
        navigateUp = navigateUp,
        pinnedOnly = sourceFilter == MangaSourceFilter.PinnedOnly,
        pinnedCount = pinnedCount,
        allCount = allCount,
        onSelectPinnedOnly = { pinnedOnly ->
            onChangeSearchFilter(if (pinnedOnly) MangaSourceFilter.PinnedOnly else MangaSourceFilter.All)
        },
        onlyShowHasResults = onlyShowHasResults,
        onToggleResults = onToggleResults,
        progress = progress,
        total = total,
        found = found,
    )
}
