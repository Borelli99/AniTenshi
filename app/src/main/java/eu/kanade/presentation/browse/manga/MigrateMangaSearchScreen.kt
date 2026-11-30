package eu.kanade.presentation.browse.manga

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import eu.kanade.presentation.browse.globalSearchMessage
import eu.kanade.presentation.browse.manga.components.GlobalMangaSearchToolbar
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSearchViewModel
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSourceFilter
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.presentation.core.components.material.Scaffold

@Composable
fun MigrateMangaSearchScreen(
    state: MangaSearchViewModel.State,
    fromSourceId: Long?,
    pinnedSourceIds: Set<String>,
    navigateUp: () -> Unit,
    onChangeSearchQuery: (String?) -> Unit,
    onSearch: (String) -> Unit,
    onChangeSearchFilter: (MangaSourceFilter) -> Unit,
    onToggleResults: () -> Unit,
    getManga: @Composable (Manga) -> State<Manga>,
    onClickSource: (CatalogueSource) -> Unit,
    onClickItem: (Manga) -> Unit,
    onLongClickItem: (Manga) -> Unit,
    // AniTenshi: "Retry" on a source that did not answer
    onRetrySource: (CatalogueSource) -> Unit,
) {
    // AniTenshi: the look of the global search; the sources were chosen on the screen before, so no "Pinned" pill
    val found = state.foundCount()
    Scaffold(
        topBar = {
            GlobalMangaSearchToolbar(
                searchQuery = state.searchQuery,
                progress = state.progress,
                total = state.total,
                found = found,
                navigateUp = navigateUp,
                onChangeSearchQuery = onChangeSearchQuery,
                onSearch = onSearch,
                sourceFilter = state.sourceFilter,
                onChangeSearchFilter = onChangeSearchFilter,
                onlyShowHasResults = state.onlyShowHasResults,
                onToggleResults = onToggleResults,
                pinnedCount = null,
                allCount = state.total.takeIf { it > 0 },
            )
        },
    ) { paddingValues ->
        GlobalSearchContent(
            fromSourceId = fromSourceId,
            pinnedSourceIds = pinnedSourceIds,
            items = state.items,
            onlyShowHasResults = state.onlyShowHasResults,
            message = globalSearchMessage(
                searchedQuery = state.searchedQuery,
                sourceCount = null,
                pinnedOnly = false,
                progress = state.progress,
                total = state.total,
                found = found,
            ),
            searchedQuery = state.searchedQuery,
            onSearchAll = {},
            contentPadding = paddingValues,
            getManga = getManga,
            onClickSource = onClickSource,
            onClickItem = onClickItem,
            onLongClickItem = onLongClickItem,
            onRetrySource = onRetrySource,
        )
    }
}
