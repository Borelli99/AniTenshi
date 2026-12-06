package eu.kanade.tachiyomi.ui.storage

import android.content.Context
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.LocalResultEventBus
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.more.storage.DownloadedPage
import eu.kanade.presentation.more.storage.DownloadedScreen
import eu.kanade.tachiyomi.ui.home.TabEvent
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.storage.anime.AnimeDownloadedViewModel
import eu.kanade.tachiyomi.ui.storage.manga.MangaDownloadedViewModel
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute

/**
 * AniTenshi: the "Downloaded" page (it took the place of Storage, at the same route): every downloaded episode
 * and chapter, from More › Library and from Data and storage.
 */
@Composable
fun StorageTab() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val resultEventBus = LocalResultEventBus.current
    val scope = rememberCoroutineScope()

    val animeViewModel = metroViewModel<AnimeDownloadedViewModel>()
    val mangaViewModel = metroViewModel<MangaDownloadedViewModel>()
    val animeState by animeViewModel.state.collectAsStateWithLifecycle()
    val mangaState by mangaViewModel.state.collectAsStateWithLifecycle()

    val pages = listOf(
        page(
            isManga = false,
            state = animeState,
            viewModel = animeViewModel,
            onOpenItem = { item -> scope.launch { openEpisode(context, item) } },
            onOpenTitle = { navigator.push(AnimeRoute(it)) },
            onOpenLibrary = {
                navigator.popToRoot()
                resultEventBus.sendResult<TabEvent>(TabEvent.AnimeLibrary())
            },
        ),
        page(
            isManga = true,
            state = mangaState,
            viewModel = mangaViewModel,
            onOpenItem = { item ->
                context.startActivity(ReaderActivity.newIntent(context, item.titleId, item.id))
            },
            onOpenTitle = { navigator.push(MangaRoute(it)) },
            onOpenLibrary = {
                navigator.popToRoot()
                resultEventBus.sendResult<TabEvent>(TabEvent.MangaLibrary())
            },
        ),
    )

    DownloadedScreen(
        pages = pages,
        pagerState = rememberPagerState { pages.size },
        navigateUp = navigator::pop,
    )

    LaunchedEffect(Unit) {
        (context as? MainActivity)?.ready = true
    }
}

private suspend fun openEpisode(context: Context, item: DownloadedItem) {
    MainActivity.startPlayerActivity(
        context,
        item.titleId,
        item.id,
        context.appGraph.playerPreferences.alwaysUseExternalPlayer().get(),
    )
}

private fun page(
    isManga: Boolean,
    state: DownloadedState,
    viewModel: DownloadedViewModel<*>,
    onOpenItem: (DownloadedItem) -> Unit,
    onOpenTitle: (Long) -> Unit,
    onOpenLibrary: () -> Unit,
) = DownloadedPage(
    isManga = isManga,
    state = state,
    onOpenItem = onOpenItem,
    onOpenTitle = onOpenTitle,
    onOpenLibrary = onOpenLibrary,
    onSortChange = viewModel::setSort,
    onReversedChange = viewModel::setReversed,
    onCategoryChange = viewModel::setCategory,
    onSearchQueryChange = viewModel::setSearchQuery,
    onToggleItem = viewModel::toggleSelection,
    onToggleTitle = viewModel::toggleTitleSelection,
    onSelectAll = viewModel::selectAll,
    onInvertSelection = viewModel::invertSelection,
    onClearSelection = viewModel::clearSelection,
    onDeleteSelected = viewModel::deleteSelected,
    onDeleteAll = viewModel::deleteAll,
)
