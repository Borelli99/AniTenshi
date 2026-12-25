package eu.kanade.tachiyomi.ui.library.manga

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastAny
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.LocalResultEventBus
import androidx.navigation3.runtime.result.ResultEffect
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.category.components.ChangeCategoryDialog
import eu.kanade.presentation.entries.components.LibraryBottomActionMenu
import eu.kanade.presentation.library.DeleteLibraryEntryDialog
import eu.kanade.presentation.library.components.LibraryAddButton
import eu.kanade.presentation.library.components.LibraryToolbar
import eu.kanade.presentation.library.manga.MangaLibraryContent
import eu.kanade.presentation.library.manga.MangaLibrarySearchContent
import eu.kanade.presentation.library.manga.MangaLibrarySettingsDialog
import eu.kanade.presentation.more.settings.screen.SettingsLibraryScreen
import eu.kanade.presentation.more.settings.screen.openSettings
import eu.kanade.tachiyomi.data.connections.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connections.discord.DiscordScreen
import eu.kanade.tachiyomi.data.library.manga.MangaLibraryUpdateJob
import eu.kanade.tachiyomi.data.sync.SyncDataJob
import eu.kanade.tachiyomi.ui.category.CategoriesShowMangaEvent
import eu.kanade.tachiyomi.ui.home.LocalBottomNavPadding
import eu.kanade.tachiyomi.ui.home.ShowBottomNavEvent
import eu.kanade.tachiyomi.ui.home.TopLevelRoute
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.navigation.BrowseMangaSourceRoute
import mihon.core.navigation.CategoryRoute
import mihon.core.navigation.GlobalMangaSearchRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaBrowseRoute
import mihon.core.navigation.MangaMigrationConfigRoute
import mihon.core.navigation.MangaRoute
import mihon.core.navigation.MangaUpdatesRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.Help
import mihon.presentation.core.util.isTabletUi
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.domain.library.manga.model.MangaLibraryGroup
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.presentation.core.util.plus
import tachiyomi.source.local.entries.manga.isLocal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaLibraryTab() {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val resultEventBus = LocalResultEventBus.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val viewModel = metroViewModel<MangaLibraryViewModel>()
    val settingsViewModel = metroViewModel<MangaLibrarySettingsViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    // AniTenshi: the search in the extensions under the library's own results, while the lens searches
    val searchViewModel = metroViewModel<LibraryMangaSearchViewModel>()
    val searchState by searchViewModel.state.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val isTabletUi = isTabletUi()

    val extensionUpdates by context.appGraph.sourcePreferences.extensionUpdatesCount.collectAsState()
    // AniTenshi: the number on the round manga button, also on the bell, where it is clear what it counts
    val showUpdatesCount by context.appGraph.libraryPreferences.newShowUpdatesCount.collectAsState()
    val newUpdates by context.appGraph.libraryPreferences.newMangaUpdatesCount.collectAsState()

    val onClickRefresh: (Category?) -> Boolean = { category ->
        // SY -->
        val started = MangaLibraryUpdateJob.startNow(
            context = context,
            category = if (state.groupType == MangaLibraryGroup.BY_DEFAULT) category else null,
            group = state.groupType,
            groupExtra = when (state.groupType) {
                MangaLibraryGroup.BY_DEFAULT -> null

                MangaLibraryGroup.BY_SOURCE,
                MangaLibraryGroup.BY_TRACK_STATUS, MangaLibraryGroup.BY_TAG,
                -> category?.id?.toString()

                MangaLibraryGroup.BY_STATUS -> category?.id?.minus(1)?.toString()

                else -> null
            },
        )
        // SY <--
        scope.launch {
            val msgRes = if (started) MR.strings.updating_category else MR.strings.update_already_running
            snackbarHostState.showSnackbar(context.stringResource(msgRes))
        }
        started
    }

    val defaultTitle = stringResource(AYMR.strings.label_manga_library)

    // AniTenshi: also used by the library's search
    val onContinueReading = { it: LibraryManga ->
        scope.launchIO {
            val chapter = viewModel.getNextUnreadChapter(it.manga)
            if (chapter != null) {
                context.startActivity(
                    ReaderActivity.newIntent(
                        context,
                        chapter.mangaId,
                        chapter.id,
                    ),
                )
            } else {
                snackbarHostState.showSnackbar(
                    context.stringResource(MR.strings.no_next_chapter),
                )
            }
        }
        Unit
    }.takeIf { state.showMangaContinueButton }

    // AniTenshi: the search field under the library's title slides away while the library scrolls down and comes
    // back when it scrolls up; it takes no scroll while the search is open or titles are selected
    val searchFieldInBar by rememberUpdatedState(state.searchQuery == null && !state.selectionMode)
    val searchFieldScrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(
        state = rememberTopAppBarState(initialHeightOffsetLimit = 0f),
        canScroll = remember { { searchFieldInBar } },
    )

    Scaffold(
        modifier = Modifier.nestedScroll(searchFieldScrollBehavior.nestedScrollConnection),
        topBar = { scrollBehavior ->
            // AniTenshi: "42 titles · 22 chapters to read" under the title
            val librarySummary = remember(state.library) {
                val entries = state.library.values.flatten().distinctBy { it.libraryManga.manga.id }
                entries.size to entries.sumOf { it.libraryManga.unreadCount }
            }
            val librarySubtitle = librarySummary.let { (titleCount, leftCount) ->
                if (titleCount == 0) return@let null
                val titles = pluralStringResource(TLMR.plurals.anitenshi_library_titles, titleCount, titleCount)
                if (leftCount <= 0) return@let titles
                val left = leftCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                titles + " · " + pluralStringResource(TLMR.plurals.anitenshi_library_chapters_to_read, left, left)
            }
            val title = state.getToolbarTitle(
                defaultTitle = defaultTitle,
                defaultCategoryTitle = stringResource(MR.strings.label_default),
                page = viewModel.activeCategoryIndex,
            ).copy(subtitle = librarySubtitle)
            val tabVisible = state.showCategoryTabs && state.categories.size > 1
            LibraryToolbar(
                hasActiveFilters = state.hasActiveFilters,
                selectedCount = state.selection.size,
                title = title,
                onClickUnselectAll = viewModel::clearSelection,
                onClickSelectAll = { viewModel.selectAll(viewModel.activeCategoryIndex) },
                onClickInvertSelection = {
                    viewModel.invertSelection(
                        viewModel.activeCategoryIndex,
                    )
                },
                onClickFilter = viewModel::showSettingsDialog,
                onClickRefresh = {
                    onClickRefresh(
                        state.categories[viewModel.activeCategoryIndex],
                    )
                },
                onClickGlobalUpdate = { onClickRefresh(null) },
                onClickOpenRandomEntry = {
                    scope.launch {
                        val randomItem = viewModel.getRandomLibraryItemForCurrentCategory()
                        if (randomItem != null) {
                            navigator.push(MangaRoute(randomItem.libraryManga.manga.id))
                        } else {
                            snackbarHostState.showSnackbar(
                                context.stringResource(MR.strings.information_no_entries_found),
                            )
                        }
                    }
                },
                onClickSyncNow = {
                    if (!SyncDataJob.isRunning(context)) {
                        SyncDataJob.startNow(context)
                    } else {
                        context.toast(TLMR.strings.sync_in_progress)
                    }
                },
                searchQuery = state.searchQuery,
                onSearchQueryChange = viewModel::search,
                scrollBehavior = scrollBehavior.takeIf { !tabVisible }, // For scroll overlay when no tab
                onClickUpdates = { navigator.push(MangaUpdatesRoute) },
                // AniTenshi: last item of the ⋮ menu
                onClickSettings = { navigator.openSettings(SettingsLibraryScreen, isTabletUi) },
                updatesBadge = if (showUpdatesCount) newUpdates else 0,
                onSearch = { searchViewModel.searchNow() },
                searchFieldScrollBehavior = searchFieldScrollBehavior,
            )
        },
        bottomBar = {
            LibraryBottomActionMenu(
                visible = state.selectionMode,
                selectedCount = state.selection.size,
                selectedName = state.selection.singleOrNull()?.manga?.title,
                onChangeCategoryClicked = viewModel::openChangeCategoryDialog,
                onMarkAsViewedClicked = { viewModel.markReadSelection(true) },
                onMarkAsUnviewedClicked = { viewModel.markReadSelection(false) },
                onDownloadClicked = viewModel::runDownloadActionSelection
                    .takeIf { state.selection.fastAll { !it.manga.isLocal() } },
                onDeleteClicked = viewModel::openDeleteMangaDialog,
                onMigrateClicked = {
                    val selection = state.selection.map { it.manga.id }
                    navigator.push(MangaMigrationConfigRoute(selection))
                },
                // SY -->
                onClickResetInfo = viewModel::resetInfo.takeIf { state.showResetInfo },
                // SY <--
                isManga = true,
            )
        },
        floatingActionButton = {
            LibraryAddButton(
                // AniTenshi: hidden while searching, where the extensions are already on the page
                visible = !state.selectionMode && !state.isSearching,
                extensionUpdates = extensionUpdates,
                onClick = { navigator.push(MangaBrowseRoute()) },
                // Above the round buttons of the main screens
                modifier = Modifier.padding(bottom = LocalBottomNavPadding.current),
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { contentPadding ->
        when {
            state.isLoading -> LoadingScreen(Modifier.padding(contentPadding))

            // AniTenshi: one page for the library and the installed extensions (Angelo, 2 December 2026)
            state.isSearching -> {
                MangaLibrarySearchContent(
                    query = state.searchQuery.orEmpty(),
                    libraryItems = state.searchItems,
                    hasActiveFilters = state.hasActiveFilters,
                    selection = state.selection,
                    onClickLibraryManga = {
                        if (state.selectionMode) {
                            viewModel.toggleSelection(it)
                        } else {
                            navigator.push(MangaRoute(it.manga.id))
                        }
                    },
                    // The matches of every category together: one at a time, not a range of a category
                    onLongClickLibraryManga = {
                        viewModel.toggleSelection(it)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onContinueReadingClicked = onContinueReading,
                    searchState = searchState,
                    pinnedSourceIds = searchViewModel.pinnedSourceIds,
                    getManga = { searchViewModel.getManga(it) },
                    onChangeSearchFilter = searchViewModel::setSourceFilter,
                    onToggleResults = searchViewModel::toggleFilterResults,
                    onSearchNow = searchViewModel::searchNow,
                    onClickSource = { navigator.push(BrowseMangaSourceRoute(it.id, searchState.searchedQuery)) },
                    onClickSourceManga = { navigator.push(MangaRoute(it.id, true)) },
                    onRetrySource = searchViewModel::retrySource,
                    contentPadding = contentPadding + PaddingValues(bottom = LocalBottomNavPadding.current),
                )
            }

            state.searchQuery.isNullOrEmpty() && !state.hasActiveFilters && state.isLibraryEmpty -> {
                EmptyScreen(
                    stringRes = MR.strings.information_empty_library,
                    modifier = Modifier.padding(contentPadding),
                    actions = listOf(
                        EmptyScreenAction(
                            stringRes = TLMR.strings.anitenshi_add_entries,
                            icon = Icons.Outlined.Add,
                            onClick = { navigator.push(MangaBrowseRoute()) },
                        ),
                    ),
                )
            }

            else -> {
                MangaLibraryContent(
                    categories = state.categories,
                    searchQuery = state.searchQuery,
                    selection = state.selection,
                    contentPadding = contentPadding,
                    currentPage = { viewModel.activeCategoryIndex },
                    hasActiveFilters = state.hasActiveFilters,
                    showPageTabs = state.showCategoryTabs || !state.searchQuery.isNullOrEmpty(),
                    onChangeCurrentPage = { viewModel.activeCategoryIndex = it },
                    onMangaClicked = { navigator.push(MangaRoute(it)) },
                    onContinueReadingClicked = onContinueReading,
                    onToggleSelection = viewModel::toggleSelection,
                    onToggleRangeSelection = {
                        viewModel.toggleRangeSelection(it)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onRefresh = onClickRefresh,
                    onGlobalSearchClicked = {
                        navigator.push(
                            GlobalMangaSearchRoute(viewModel.state.value.searchQuery ?: ""),
                        )
                    },
                    getNumberOfMangaForCategory = { state.getMangaCountForCategory(it) },
                    getDisplayMode = { viewModel.getDisplayMode() },
                    getColumnsForOrientation = {
                        viewModel.getColumnsPreferenceForCurrentOrientation(
                            it,
                        )
                    },
                ) { state.getLibraryItemsByPage(it) }
            }
        }
    }

    val onDismissRequest = viewModel::closeDialog
    when (val dialog = state.dialog) {
        is MangaLibraryViewModel.Dialog.SettingsSheet -> run {
            val category = state.categories.getOrNull(viewModel.activeCategoryIndex)
            MangaLibrarySettingsDialog(
                onDismissRequest = onDismissRequest,
                viewModel = settingsViewModel,
                category = category,
                // SY -->
                hasCategories = state.categories.fastAny { !it.isSystemCategory },
                // SY <--
            )
        }

        is MangaLibraryViewModel.Dialog.ChangeCategory -> {
            ChangeCategoryDialog(
                initialSelection = dialog.initialSelection,
                onDismissRequest = onDismissRequest,
                onEditCategories = {
                    viewModel.clearSelection()
                    navigator.push(CategoryRoute)
                    resultEventBus.sendResult(result = CategoriesShowMangaEvent)
                },
                onConfirm = { include, exclude ->
                    viewModel.clearSelection()
                    viewModel.setMangaCategories(dialog.manga, include, exclude)
                },
            )
        }

        is MangaLibraryViewModel.Dialog.DeleteManga -> {
            DeleteLibraryEntryDialog(
                containsLocalEntry = dialog.manga.any(Manga::isLocal),
                onDismissRequest = onDismissRequest,
                onConfirm = { deleteManga, deleteChapter ->
                    viewModel.removeMangas(dialog.manga, deleteManga, deleteChapter)
                    viewModel.clearSelection()
                },
                isManga = true,
            )
        }

        null -> {}
    }

    BackHandler(enabled = state.selectionMode || state.searchQuery != null) {
        when {
            state.selectionMode -> viewModel.clearSelection()
            state.searchQuery != null -> viewModel.search(null)
        }
    }

    // AniTenshi: the extensions follow the text of the lens, typed or set from an entry's genre
    LaunchedEffect(state.searchQuery) {
        searchViewModel.onLibraryQueryChange(state.searchQuery)
    }

    LaunchedEffect(state.selectionMode, state.dialog) {
        resultEventBus.sendResult(result = ShowBottomNavEvent(!state.selectionMode))
    }

    LaunchedEffect(state.isLoading) {
        if (!state.isLoading) {
            (context as? MainActivity)?.ready = true
            // AM (DISCORD) -->
            DiscordRPCService.setScreen(context, DiscordScreen.LIBRARY)
            // <-- AM (DISCORD)
        }
    }

    ResultEffect<MangaLibrarySearchEvent> {
        viewModel.search(it.query)
    }

    ResultEffect<Unit>(resultKey = TopLevelRoute.MangaLibrary.reselectEventKey) {
        viewModel.showSettingsDialog()
    }
}

data class MangaLibrarySearchEvent(val query: String)
