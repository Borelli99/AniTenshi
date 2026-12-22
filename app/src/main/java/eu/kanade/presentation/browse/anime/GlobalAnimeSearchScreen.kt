package eu.kanade.presentation.browse.anime

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import eu.kanade.presentation.browse.GlobalSearchErrorGroup
import eu.kanade.presentation.browse.GlobalSearchErrorRow
import eu.kanade.presentation.browse.GlobalSearchGrid
import eu.kanade.presentation.browse.GlobalSearchMessage
import eu.kanade.presentation.browse.GlobalSearchNoResultsGroup
import eu.kanade.presentation.browse.GlobalSearchPageMessage
import eu.kanade.presentation.browse.GlobalSearchPendingGroup
import eu.kanade.presentation.browse.GlobalSearchSourceCard
import eu.kanade.presentation.browse.GlobalSearchSourceIcon
import eu.kanade.presentation.browse.anime.components.GlobalAnimeSearchCardRow
import eu.kanade.presentation.browse.anime.components.GlobalAnimeSearchToolbar
import eu.kanade.presentation.browse.globalSearchGroups
import eu.kanade.presentation.browse.globalSearchMessage
import eu.kanade.presentation.browse.globalSearchSourceSubtitle
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.ui.browse.anime.source.globalsearch.AnimeSearchItemResult
import eu.kanade.tachiyomi.ui.browse.anime.source.globalsearch.AnimeSearchViewModel
import eu.kanade.tachiyomi.ui.browse.anime.source.globalsearch.AnimeSourceFilter
import eu.kanade.tachiyomi.util.system.LocaleHelper
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.source.local.entries.anime.LocalAnimeSource

@Composable
fun GlobalAnimeSearchScreen(
    state: AnimeSearchViewModel.State,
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
    val found = state.foundCount()
    val pinnedOnly = state.sourceFilter == AnimeSourceFilter.PinnedOnly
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
                pinnedCount = state.pinnedSourceCount,
                allCount = state.allSourceCount,
            )
        },
    ) { paddingValues ->
        GlobalSearchContent(
            items = state.items,
            onlyShowHasResults = state.onlyShowHasResults,
            message = globalSearchMessage(
                searchedQuery = state.searchedQuery,
                sourceCount = state.allSourceCount,
                pinnedOnly = pinnedOnly,
                progress = state.progress,
                total = state.total,
                found = found,
            ),
            searchedQuery = state.searchedQuery,
            onSearchAll = { onChangeSearchFilter(AnimeSourceFilter.All) },
            contentPadding = paddingValues,
            getAnime = getAnime,
            onClickSource = onClickSource,
            onClickItem = onClickItem,
            onLongClickItem = onLongClickItem,
            onRetrySource = onRetrySource,
        )
    }
}

/** AniTenshi: how many sources found something. */
internal fun AnimeSearchViewModel.State.foundCount(): Int {
    return items.values.count { it is AnimeSearchItemResult.Success && !it.isEmpty }
}

/**
 * AniTenshi: a card for each source with results, then the others gathered at the bottom (still searching, no
 * results, no answer); "Has results" hides those groups. Also the list of the migration's search.
 */
@Composable
internal fun GlobalSearchContent(
    items: Map<AnimeSource, AnimeSearchItemResult>,
    onlyShowHasResults: Boolean,
    message: GlobalSearchMessage,
    searchedQuery: String?,
    onSearchAll: () -> Unit,
    contentPadding: PaddingValues,
    getAnime: @Composable (Anime) -> State<Anime>,
    onClickSource: (AnimeSource) -> Unit,
    onClickItem: (Anime) -> Unit,
    onLongClickItem: (Anime) -> Unit,
    onRetrySource: (AnimeSource) -> Unit,
    fromSourceId: Long? = null,
    // AniTenshi: marked with a gold pin
    pinnedSourceIds: Set<String> = emptySet(),
) {
    GlobalSearchGrid(contentPadding = contentPadding) { wide, compact ->
        if (message != GlobalSearchMessage.None) {
            item(key = "message", span = { GridItemSpan(maxLineSpan) }) {
                GlobalSearchPageMessage(
                    message = message,
                    isManga = false,
                    searchedQuery = searchedQuery,
                    onSearchAll = onSearchAll,
                )
            }
        }
        globalAnimeSearchResults(
            items = items,
            onlyShowHasResults = onlyShowHasResults,
            // When nothing was found at all, the message above already says so
            showNoResultsGroup = message == GlobalSearchMessage.None,
            wide = wide,
            compact = compact,
            getAnime = getAnime,
            onClickSource = onClickSource,
            onClickItem = onClickItem,
            onLongClickItem = onLongClickItem,
            onRetrySource = onRetrySource,
            fromSourceId = fromSourceId,
            pinnedSourceIds = pinnedSourceIds,
        )
    }
}

/**
 * AniTenshi: the sources of a search, for the global search and for the library's: a card for each source with
 * results, then the groups at the bottom (still searching, no results, no answer), which "Has results" hides.
 *
 * @param showNoResultsGroup false when a message already says that nothing was found.
 */
fun LazyGridScope.globalAnimeSearchResults(
    items: Map<AnimeSource, AnimeSearchItemResult>,
    onlyShowHasResults: Boolean,
    showNoResultsGroup: Boolean,
    wide: Boolean,
    compact: Boolean,
    getAnime: @Composable (Anime) -> State<Anime>,
    onClickSource: (AnimeSource) -> Unit,
    onClickItem: (Anime) -> Unit,
    onLongClickItem: (Anime) -> Unit,
    onRetrySource: (AnimeSource) -> Unit,
    fromSourceId: Long? = null,
    pinnedSourceIds: Set<String> = emptySet(),
) {
    val results = items.mapNotNull { (source, result) ->
        (result as? AnimeSearchItemResult.Success)?.takeIf { !it.isEmpty }?.let { source to it }
    }
    val pending = items.filterValues { it is AnimeSearchItemResult.Loading }.keys.toList()
    val empty = items.filterValues { it is AnimeSearchItemResult.Success && it.isEmpty }.keys.toList()
    val errors = items.mapNotNull { (source, result) ->
        (result as? AnimeSearchItemResult.Error)?.let { source to it }
    }
    val sourceIcon: @Composable (AnimeSource) -> Unit = { source ->
        GlobalSearchSourceIcon(sourceId = source.id, isLocal = source.id == LocalAnimeSource.ID)
    }

    results.forEach { (source, result) ->
        item(key = "source-${source.id}") {
            GlobalSearchSourceCard(
                name = source.name,
                subtitle = globalSearchSourceSubtitle(
                    language = LocaleHelper.getLocalizedDisplayName(source.lang),
                    count = result.result.size,
                    hasNextPage = result.hasNextPage,
                ),
                isPinned = "${source.id}" in pinnedSourceIds,
                isCurrent = source.id == fromSourceId,
                onClick = { onClickSource(source) },
                icon = { sourceIcon(source) },
                modifier = Modifier.animateItem(),
            ) {
                GlobalAnimeSearchCardRow(
                    titles = result.result,
                    getAnime = getAnime,
                    onClick = onClickItem,
                    onLongClick = onLongClickItem,
                )
            }
        }
    }

    if (onlyShowHasResults) return
    val pendingGroup: (@Composable (Modifier) -> Unit)? = if (pending.isEmpty()) {
        null
    } else {
        { modifier -> GlobalSearchPendingGroup(names = pending.map { it.name }, modifier = modifier) }
    }
    val noResultsGroup: (@Composable (Modifier) -> Unit)? = if (empty.isEmpty() || !showNoResultsGroup) {
        null
    } else {
        { modifier ->
            GlobalSearchNoResultsGroup(
                sources = empty,
                name = { it.name },
                onClick = onClickSource,
                modifier = modifier,
            )
        }
    }
    val errorsGroup: (@Composable (Modifier) -> Unit)? = if (errors.isEmpty()) {
        null
    } else {
        { modifier ->
            GlobalSearchErrorGroup(count = errors.size, modifier = modifier) {
                errors.forEach { (source, error) ->
                    GlobalSearchErrorRow(
                        name = source.name,
                        message = error.throwable.message,
                        isCurrent = source.id == fromSourceId,
                        compact = compact,
                        onClick = { onClickSource(source) },
                        onRetry = { onRetrySource(source) },
                        icon = { sourceIcon(source) },
                    )
                }
            }
        }
    }
    globalSearchGroups(wide = wide, pending = pendingGroup, noResults = noResultsGroup, errors = errorsGroup)
}
