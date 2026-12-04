package eu.kanade.tachiyomi.ui.home

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.home.HomeContent
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.app.di.appGraph
import mihon.core.navigation.AnimeBrowseRoute
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.AnimeUpdatesRoute
import mihon.core.navigation.BrowseAnimeSourceRoute
import mihon.core.navigation.BrowseMangaSourceRoute
import mihon.core.navigation.HomeSearchRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.core.navigation.UpcomingAnimeDayRoute
import mihon.core.navigation.UpcomingAnimeRoute
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.source.anime.interactor.GetRemoteAnime
import tachiyomi.domain.source.manga.interactor.GetRemoteManga
import tachiyomi.i18n.tail.TLMR

/**
 * First entry of the bottom bar, shown with the AniTenshi logo.
 */
@Composable
fun HomeTab() {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel = metroViewModel<HomeViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // AniTenshi: a title from a source is saved before its page opens. A second tap while that happens is
    // ignored, and if saving fails a message says so instead of the app closing.
    var isOpening by remember { mutableStateOf(false) }
    fun openFromSource(open: suspend () -> Unit) {
        if (isOpening) return
        isOpening = true
        scope.launch {
            try {
                open()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
                context.toast(TLMR.strings.anitenshi_home_open_failed)
            } finally {
                isOpening = false
            }
        }
    }

    HomeContent(
        state = state,
        snackbarHostState = snackbarHostState,
        getAnime = { viewModel.anime(it) },
        getManga = { viewModel.manga(it) },
        onClickContinueAnime = { entry ->
            // Plays the first episode left; without one, opens the anime page
            scope.launch {
                val episode = viewModel.nextEpisode(entry.id)
                if (episode != null) {
                    val extPlayer = context.appGraph.playerPreferences.alwaysUseExternalPlayer().get()
                    MainActivity.startPlayerActivity(context, episode.animeId, episode.id, extPlayer)
                } else {
                    navigator.push(AnimeRoute(entry.id))
                }
            }
        },
        onOpenAnime = { navigator.push(AnimeRoute(it)) },
        onHideAnime = viewModel::hideAnime,
        onShowAnime = viewModel::showAnime,
        onClickContinueManga = { entry ->
            // Opens the first chapter left; without one, opens the manga page
            scope.launch {
                val chapter = viewModel.nextChapter(entry.id)
                if (chapter != null) {
                    context.startActivity(ReaderActivity.newIntent(context, chapter.mangaId, chapter.id))
                } else {
                    navigator.push(MangaRoute(entry.id))
                }
            }
        },
        onOpenManga = { navigator.push(MangaRoute(it)) },
        onHideManga = viewModel::hideManga,
        onShowManga = viewModel::showManga,
        onClickAnimeSource = { row ->
            navigator.push(
                BrowseAnimeSourceRoute(
                    row.sourceId,
                    if (row.supportsLatest) GetRemoteAnime.QUERY_LATEST else GetRemoteAnime.QUERY_POPULAR,
                ),
            )
        },
        onClickMangaSource = { row ->
            navigator.push(
                BrowseMangaSourceRoute(
                    row.sourceId,
                    if (row.supportsLatest) GetRemoteManga.QUERY_LATEST else GetRemoteManga.QUERY_POPULAR,
                ),
            )
        },
        onClickAnime = { anime ->
            openFromSource {
                val local = viewModel.localAnime(anime)
                navigator.push(AnimeRoute(local.id, true))
            }
        },
        onClickManga = { manga ->
            openFromSource {
                val local = viewModel.localManga(manga)
                navigator.push(MangaRoute(local.id, true))
            }
        },
        onClickRefresh = viewModel::refresh,
        onClickMore = { navigator.push(TopLevelRoute.More) },
        onClickCalendar = { navigator.push(UpcomingAnimeRoute) },
        // AniTenshi: the new Home
        onClickSearch = { navigator.push(HomeSearchRoute()) },
        onWatchEpisode = { animeId, episodeId ->
            scope.launch {
                val extPlayer = context.appGraph.playerPreferences.alwaysUseExternalPlayer().get()
                MainActivity.startPlayerActivity(context, animeId, episodeId, extPlayer)
            }
        },
        onClickSeeAllNew = { navigator.push(AnimeUpdatesRoute) },
        onClickWeekDay = { day -> navigator.push(UpcomingAnimeDayRoute(day.date.toEpochDays())) },
        onFindAnime = { navigator.push(AnimeBrowseRoute()) },
        onSelectAnimeSource = viewModel::selectAnimeSource,
        onSelectMangaSource = viewModel::selectMangaSource,
        onRetrySeason = { viewModel.refreshSeason(force = true) },
        loadSeasonDescription = viewModel::seasonDescription,
        onSearchExtensions = { media -> navigator.push(HomeSearchRoute(query = media.title, manga = media.isManga)) },
    )

    LaunchedEffect(Unit) {
        (context as? MainActivity)?.ready = true
    }

    // AniTenshi: back on Home, "Seasonal anime" is asked again if its lists are old or another day began
    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose {}
    }
}
