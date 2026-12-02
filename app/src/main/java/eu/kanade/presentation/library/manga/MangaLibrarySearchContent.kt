package eu.kanade.presentation.library.manga

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.util.fastAny
import eu.kanade.presentation.browse.GlobalSearchGrid
import eu.kanade.presentation.browse.manga.globalMangaSearchResults
import eu.kanade.presentation.library.components.DownloadsBadge
import eu.kanade.presentation.library.components.EntryComfortableGridItem
import eu.kanade.presentation.library.components.LanguageBadge
import eu.kanade.presentation.library.components.LibrarySearchExtensionsHeader
import eu.kanade.presentation.library.components.LibrarySearchSection
import eu.kanade.presentation.library.components.MissingExtensionBadge
import eu.kanade.presentation.library.components.UnviewedBadge
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSearchItemResult
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSearchViewModel
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSourceFilter
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryItem
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaCover
import tachiyomi.domain.library.manga.LibraryManga

/**
 * AniTenshi: the manga library while its lens searches: the matches of every category in «In your library», then
 * «From your extensions» with the cards of the global search. The extensions are searched about a second after the
 * typing stops, or at once with the search key or the row.
 */
@Composable
fun MangaLibrarySearchContent(
    query: String,
    libraryItems: List<MangaLibraryItem>,
    hasActiveFilters: Boolean,
    selection: List<LibraryManga>,
    onClickLibraryManga: (LibraryManga) -> Unit,
    onLongClickLibraryManga: (LibraryManga) -> Unit,
    onContinueReadingClicked: ((LibraryManga) -> Unit)?,
    searchState: MangaSearchViewModel.State,
    pinnedSourceIds: Set<String>,
    getManga: @Composable (Manga) -> State<Manga>,
    onChangeSearchFilter: (MangaSourceFilter) -> Unit,
    onToggleResults: () -> Unit,
    onSearchNow: () -> Unit,
    onAddSources: () -> Unit,
    onClickSource: (CatalogueSource) -> Unit,
    onClickSourceManga: (Manga) -> Unit,
    onRetrySource: (CatalogueSource) -> Unit,
    contentPadding: PaddingValues,
) {
    val found = searchState.items.values.count { it is MangaSearchItemResult.Success && !it.isEmpty }
    val pinnedOnly = searchState.sourceFilter == MangaSourceFilter.PinnedOnly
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
                    MangaLibrarySearchCover(
                        libraryItem = libraryItem,
                        isSelected = selection.fastAny { it.id == libraryItem.libraryManga.id },
                        onClick = onClickLibraryManga,
                        onLongClick = onLongClickLibraryManga,
                        onClickContinueReading = onContinueReadingClicked,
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
                onSelectPinnedOnly = { onChangeSearchFilter(if (it) MangaSourceFilter.PinnedOnly else MangaSourceFilter.All) },
                onlyShowHasResults = searchState.onlyShowHasResults,
                onToggleResults = onToggleResults,
                progress = searchState.progress,
                total = searchState.total,
                found = found,
                onSearchNow = onSearchNow,
                onSearchAll = { onChangeSearchFilter(MangaSourceFilter.All) },
                onAddSources = onAddSources,
                modifier = Modifier.animateItem(),
            )
        }
        if (searchState.searchedQuery == null || searchState.allSourceCount == 0) return@GlobalSearchGrid
        globalMangaSearchResults(
            items = searchState.items,
            onlyShowHasResults = searchState.onlyShowHasResults,
            // When nothing was found at all, the message above already says so
            showNoResultsGroup = !nothingFound,
            wide = wide,
            compact = compact,
            getManga = getManga,
            onClickSource = onClickSource,
            onClickItem = onClickSourceManga,
            onLongClickItem = onClickSourceManga,
            onRetrySource = onRetrySource,
            pinnedSourceIds = pinnedSourceIds,
        )
    }
}

/** A cover of «In your library», with the same badges as the library's grid. */
@Composable
private fun MangaLibrarySearchCover(
    libraryItem: MangaLibraryItem,
    isSelected: Boolean,
    onClick: (LibraryManga) -> Unit,
    onLongClick: (LibraryManga) -> Unit,
    onClickContinueReading: ((LibraryManga) -> Unit)?,
) {
    val manga = libraryItem.libraryManga.manga
    EntryComfortableGridItem(
        isSelected = isSelected,
        title = manga.title,
        coverData = MangaCover(
            mangaId = manga.id,
            sourceId = manga.source,
            isMangaFavorite = manga.favorite,
            url = manga.thumbnailUrl,
            lastModified = manga.coverLastModified,
        ),
        coverBadgeStart = {
            DownloadsBadge(count = libraryItem.badges.downloadCount)
            UnviewedBadge(count = libraryItem.badges.unreadCount)
        },
        coverBadgeEnd = {
            MissingExtensionBadge(isMissing = libraryItem.badges.isMissingExtension)
            LanguageBadge(
                isLocal = libraryItem.badges.isLocal,
                sourceLanguage = libraryItem.badges.sourceLanguage,
            )
        },
        onLongClick = { onLongClick(libraryItem.libraryManga) },
        onClick = { onClick(libraryItem.libraryManga) },
        onClickContinueViewing = if (onClickContinueReading != null && libraryItem.unreadCount > 0) {
            { onClickContinueReading(libraryItem.libraryManga) }
        } else {
            null
        },
    )
}
