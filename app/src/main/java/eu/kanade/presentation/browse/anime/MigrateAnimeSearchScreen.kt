package eu.kanade.presentation.browse.anime

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import eu.kanade.presentation.browse.anime.components.GlobalAnimeSearchToolbar
import eu.kanade.presentation.browse.globalSearchMessage
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.ui.browse.anime.source.globalsearch.AnimeSearchViewModel
import eu.kanade.tachiyomi.ui.browse.anime.source.globalsearch.AnimeSourceFilter
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.presentation.core.components.material.Scaffold

@Composable
fun MigrateAnimeSearchScreen(
    state: AnimeSearchViewModel.State,
    fromSourceId: Long?,
    pinnedSourceIds: Set<String>,
    navigateUp: () -> Unit,
    onChangeSearchQuery: (String?) -> Unit,
    onSearch: (String) -> Unit,
    onChangeSearchFilter: (AnimeSourceFilter) -> Unit,
    onToggleResults: () -> Unit,
    getAnime: @Composable (Anime) -> State<Anime>,
    onClickSource: (AnimeSource) -> Unit,
    onClickItem: (Anime) -> Unit,
    onLongClickItem: (Anime) -> Unit,
    // AniTenshi: "Retry" on a source that did not answer
    onRetrySource: (AnimeSource) -> Unit,
) {
    // AniTenshi: the look of the global search; the sources were chosen on the screen before, so no "Pinned" pill
    val found = state.foundCount()
    Scaffold(
        topBar = {
            GlobalAnimeSearchToolbar(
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
            getAnime = getAnime,
            onClickSource = onClickSource,
            onClickItem = onClickItem,
            onLongClickItem = onLongClickItem,
            onRetrySource = onRetrySource,
        )
    }
}
