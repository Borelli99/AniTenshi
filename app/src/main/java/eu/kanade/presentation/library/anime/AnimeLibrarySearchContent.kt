package eu.kanade.presentation.library.anime

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.util.fastAny
import eu.kanade.presentation.browse.GlobalSearchGrid
import eu.kanade.presentation.browse.anime.globalAnimeSearchResults
import eu.kanade.presentation.library.components.DownloadsBadge
import eu.kanade.presentation.library.components.EntryComfortableGridItem
import eu.kanade.presentation.library.components.LanguageBadge
import eu.kanade.presentation.library.components.LibrarySearchExtensionsHeader
import eu.kanade.presentation.library.components.LibrarySearchSection
import eu.kanade.presentation.library.components.MissingExtensionBadge
import eu.kanade.presentation.library.components.UnviewedBadge
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.ui.browse.anime.source.globalsearch.AnimeSearchItemResult
import eu.kanade.tachiyomi.ui.browse.anime.source.globalsearch.AnimeSearchViewModel
import eu.kanade.tachiyomi.ui.browse.anime.source.globalsearch.AnimeSourceFilter
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryItem
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeCover
import tachiyomi.domain.library.anime.LibraryAnime

/**
 * AniTenshi: the anime library while its lens searches: the matches of every category in «In your library», then
 * «From your extensions» with the cards of the global search. The extensions are searched about a second after the
 * typing stops, or at once with the search key or the row.
 */
@Composable
fun AnimeLibrarySearchContent(
    query: String,
    libraryItems: List<AnimeLibraryItem>,
    hasActiveFilters: Boolean,
    selection: List<LibraryAnime>,
    onClickLibraryAnime: (LibraryAnime) -> Unit,
    onLongClickLibraryAnime: (LibraryAnime) -> Unit,
    onContinueWatchingClicked: ((LibraryAnime) -> Unit)?,
    searchState: AnimeSearchViewModel.State,
    pinnedSourceIds: Set<String>,
    getAnime: @Composable (Anime) -> State<Anime>,
    onChangeSearchFilter: (AnimeSourceFilter) -> Unit,
    onToggleResults: () -> Unit,
    onSearchNow: () -> Unit,
    onAddSources: () -> Unit,
    onClickSource: (AnimeSource) -> Unit,
    onClickSourceAnime: (Anime) -> Unit,
    onRetrySource: (AnimeSource) -> Unit,
    contentPadding: PaddingValues,
) {
    val found = searchState.items.values.count { it is AnimeSearchItemResult.Success && !it.isEmpty }
    val pinnedOnly = searchState.sourceFilter == AnimeSourceFilter.PinnedOnly
    val nothingFound = searchState.total > 0 && searchState.progress == searchState.total && found == 0

    GlobalSearchGrid(contentPadding = contentPadding) { wide, compact ->
        item(key = "library", span = { GridItemSpan(maxLineSpan) }) {
            LibrarySearchSection(
                count = libraryItems.size,
                query = query,
                hasActiveFilters = hasActiveFilters,
                modifier = Modifier.animateItem(),
            ) { index, modifier ->
                val libraryItem = libraryItems[index]
                Box(modifier = modifier) {
                    AnimeLibrarySearchCover(
                        libraryItem = libraryItem,
                        isSelected = selection.fastAny { it.id == libraryItem.libraryAnime.id },
                        onClick = onClickLibraryAnime,
                        onLongClick = onLongClickLibraryAnime,
                        onClickContinueWatching = onContinueWatchingClicked,
                    )
                }
            }
        }
        item(key = "extensions", span = { GridItemSpan(maxLineSpan) }) {
            LibrarySearchExtensionsHeader(
                query = query,
                searchedQuery = searchState.searchedQuery,
                sourceCount = searchState.allSourceCount,
                pinnedCount = searchState.pinnedSourceCount,
                pinnedOnly = pinnedOnly,
                onSelectPinnedOnly = { onChangeSearchFilter(if (it) AnimeSourceFilter.PinnedOnly else AnimeSourceFilter.All) },
                onlyShowHasResults = searchState.onlyShowHasResults,
                onToggleResults = onToggleResults,
                progress = searchState.progress,
                total = searchState.total,
                found = found,
                onSearchNow = onSearchNow,
                onSearchAll = { onChangeSearchFilter(AnimeSourceFilter.All) },
                onAddSources = onAddSources,
                modifier = Modifier.animateItem(),
            )
        }
        if (searchState.searchedQuery == null || searchState.allSourceCount == 0) return@GlobalSearchGrid
        globalAnimeSearchResults(
            items = searchState.items,
            onlyShowHasResults = searchState.onlyShowHasResults,
            // When nothing was found at all, the message above already says so
            showNoResultsGroup = !nothingFound,
            wide = wide,
            compact = compact,
            getAnime = getAnime,
            onClickSource = onClickSource,
            onClickItem = onClickSourceAnime,
            onLongClickItem = onClickSourceAnime,
            onRetrySource = onRetrySource,
            pinnedSourceIds = pinnedSourceIds,
        )
    }
}

/** A cover of «In your library», with the same badges as the library's grid. */
@Composable
private fun AnimeLibrarySearchCover(
    libraryItem: AnimeLibraryItem,
    isSelected: Boolean,
    onClick: (LibraryAnime) -> Unit,
    onLongClick: (LibraryAnime) -> Unit,
    onClickContinueWatching: ((LibraryAnime) -> Unit)?,
) {
    val anime = libraryItem.libraryAnime.anime
    EntryComfortableGridItem(
        isSelected = isSelected,
        title = anime.title,
        coverData = AnimeCover(
            animeId = anime.id,
            sourceId = anime.source,
            isAnimeFavorite = anime.favorite,
            url = anime.thumbnailUrl,
            lastModified = anime.coverLastModified,
        ),
        coverBadgeStart = {
            DownloadsBadge(count = libraryItem.downloadCount)
            UnviewedBadge(count = libraryItem.unseenCount)
        },
        coverBadgeEnd = {
            MissingExtensionBadge(isMissing = libraryItem.badges.isMissingExtension)
            LanguageBadge(
                isLocal = libraryItem.isLocal,
                sourceLanguage = libraryItem.badges.sourceLanguage,
            )
        },
        onLongClick = { onLongClick(libraryItem.libraryAnime) },
        onClick = { onClick(libraryItem.libraryAnime) },
        onClickContinueViewing = if (onClickContinueWatching != null && libraryItem.unseenCount > 0) {
            { onClickContinueWatching(libraryItem.libraryAnime) }
        } else {
            null
        },
    )
}
