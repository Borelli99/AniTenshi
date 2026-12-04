package eu.kanade.tachiyomi.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.browse.GlobalSearchField
import eu.kanade.presentation.components.UpIcon
import eu.kanade.presentation.library.anime.AnimeLibrarySearchContent
import eu.kanade.presentation.library.manga.MangaLibrarySearchContent
import eu.kanade.tachiyomi.ui.library.anime.LibraryAnimeSearchViewModel
import eu.kanade.tachiyomi.ui.library.manga.LibraryMangaSearchViewModel
import mihon.core.navigation.AnimeBrowseRoute
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.BrowseAnimeSourceRoute
import mihon.core.navigation.BrowseMangaSourceRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaBrowseRoute
import mihon.core.navigation.MangaRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Search
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.TabText
import tachiyomi.presentation.core.i18n.stringResource

/**
 * AniTenshi: the "Search" page that the field of Home opens (Angelo, 4 December 2026: choices 8 and 14 A). It is the
 * libraries' lens in a page of its own: Anime or Manga on top, then the matches of the whole library, then the
 * extensions, searched about a second after the typing stops (or at once with the search key). Back goes to Home;
 * the text isn't kept.
 *
 * @param initialQuery the text it opens with ("Search my extensions" of a seasonal title); empty from the field.
 * @param initialManga Anime or Manga to open on; null for the last choice (Anime the first time).
 */
@Composable
fun HomeSearchScreen(initialQuery: String, initialManga: Boolean?) {
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<HomeSearchViewModel>()
    val animeSearch = metroViewModel<LibraryAnimeSearchViewModel>()
    val mangaSearch = metroViewModel<LibraryMangaSearchViewModel>()
    // Before the field is first drawn, so the keyboard opens only on an empty search
    remember(viewModel) {
        viewModel.start(initialQuery, initialManga)
        true
    }
    val query by viewModel.query.collectAsStateWithLifecycle()
    val isManga by viewModel.isManga.collectAsStateWithLifecycle()
    val animeItems by viewModel.animeItems.collectAsStateWithLifecycle()
    val mangaItems by viewModel.mangaItems.collectAsStateWithLifecycle()
    val animeState by animeSearch.state.collectAsStateWithLifecycle()
    val mangaState by mangaSearch.state.collectAsStateWithLifecycle()

    // The extensions of the chosen kind follow the text
    LaunchedEffect(query, isManga) {
        val text = query.takeIf { it.isNotBlank() }
        if (isManga) mangaSearch.onLibraryQueryChange(text) else animeSearch.onLibraryQueryChange(text)
    }

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .windowInsetsPadding(TopAppBarDefaults.windowInsets),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .padding(start = 4.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(onClick = navigator::pop) {
                        UpIcon()
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        GlobalSearchField(
                            searchQuery = query,
                            onChangeSearchQuery = { viewModel.setQuery(it.orEmpty()) },
                            onSearch = { if (isManga) mangaSearch.searchNow() else animeSearch.searchNow() },
                            placeholder = stringResource(TLMR.strings.anitenshi_home_search_hint),
                            modifier = Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxWidth(),
                        )
                    }
                }
                // AniTenshi: Anime or Manga as tabs, drawn as in TabbedScreen (Angelo, 4 December 2026: choice 16 A).
                // Only a tap changes them: the extensions' rows already scroll sideways (choice 17 A).
                PrimaryTabRow(selectedTabIndex = if (isManga) 1 else 0) {
                    Tab(
                        selected = !isManga,
                        onClick = { viewModel.setManga(false) },
                        text = { TabText(text = stringResource(MR.strings.label_anime)) },
                        unselectedContentColor = MaterialTheme.colorScheme.onSurface,
                    )
                    Tab(
                        selected = isManga,
                        onClick = { viewModel.setManga(true) },
                        text = { TabText(text = stringResource(MR.strings.label_manga)) },
                        unselectedContentColor = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
    ) { contentPadding ->
        when {
            query.isBlank() -> SearchStart(contentPadding)

            isManga -> MangaLibrarySearchContent(
                query = query,
                libraryItems = mangaItems,
                hasActiveFilters = false,
                selection = emptyList(),
                onClickLibraryManga = { navigator.push(MangaRoute(it.manga.id)) },
                onLongClickLibraryManga = { navigator.push(MangaRoute(it.manga.id)) },
                onContinueReadingClicked = null,
                searchState = mangaState,
                pinnedSourceIds = mangaSearch.pinnedSourceIds,
                getManga = { mangaSearch.getManga(it) },
                onChangeSearchFilter = mangaSearch::setSourceFilter,
                onToggleResults = mangaSearch::toggleFilterResults,
                onSearchNow = mangaSearch::searchNow,
                onAddSources = { navigator.push(MangaBrowseRoute()) },
                onClickSource = { navigator.push(BrowseMangaSourceRoute(it.id, mangaState.searchedQuery)) },
                onClickSourceManga = { navigator.push(MangaRoute(it.id, true)) },
                onRetrySource = mangaSearch::retrySource,
                contentPadding = contentPadding,
            )

            else -> AnimeLibrarySearchContent(
                query = query,
                libraryItems = animeItems,
                hasActiveFilters = false,
                selection = emptyList(),
                onClickLibraryAnime = { navigator.push(AnimeRoute(it.anime.id)) },
                onLongClickLibraryAnime = { navigator.push(AnimeRoute(it.anime.id)) },
                onContinueWatchingClicked = null,
                searchState = animeState,
                pinnedSourceIds = animeSearch.pinnedSourceIds,
                getAnime = { animeSearch.getAnime(it) },
                onChangeSearchFilter = animeSearch::setSourceFilter,
                onToggleResults = animeSearch::toggleFilterResults,
                onSearchNow = animeSearch::searchNow,
                onAddSources = { navigator.push(AnimeBrowseRoute()) },
                onClickSource = { navigator.push(BrowseAnimeSourceRoute(it.id, animeState.searchedQuery)) },
                onClickSourceAnime = { navigator.push(AnimeRoute(it.id, true)) },
                onRetrySource = animeSearch::retrySource,
                contentPadding = contentPadding,
            )
        }
    }
}

/** The page before anything is typed: the gold lens and what the search looks in. */
@Composable
private fun SearchStart(contentPadding: PaddingValues) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = MaterialSymbols.Rounded.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(40.dp),
        )
        Text(
            text = stringResource(TLMR.strings.anitenshi_home_search_start),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(TLMR.strings.anitenshi_home_search_start_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
