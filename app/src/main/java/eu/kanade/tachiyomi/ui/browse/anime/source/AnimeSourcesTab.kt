package eu.kanade.tachiyomi.ui.browse.anime.source

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mihon.core.navigation.AnimeSourcesFilterRoute
import mihon.core.navigation.BrowseAnimeSourceRoute
import mihon.core.navigation.GlobalAnimeSearchRoute
import mihon.core.navigation.LocalNavigator
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.browse.anime.AnimeSourceOptionsSheet
import eu.kanade.presentation.browse.anime.AnimeSourcesScreen
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.TabContent
import eu.kanade.tachiyomi.ui.browse.anime.source.browse.BrowseAnimeSourceViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import mihon.core.navigation.SourceFeedRoute
import tachiyomi.domain.source.anime.model.AnimeSource
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun animeSourcesTab(
    onGoToExtensions: (() -> Unit)? = null,
): TabContent {
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<AnimeSourcesViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()

    return TabContent(
        titleRes = AYMR.strings.label_anime_sources,
        actions = persistentListOf(
            AppBar.Action(
                title = stringResource(MR.strings.action_global_search),
                icon = Icons.Outlined.TravelExplore,
                onClick = { navigator.push(GlobalAnimeSearchRoute()) },
            ),
            AppBar.Action(
                title = stringResource(MR.strings.action_filter),
                icon = Icons.Outlined.FilterList,
                onClick = { navigator.push(AnimeSourcesFilterRoute) },
            ),
        ),
        content = { contentPadding, snackbarHostState ->
            // AniTenshi: the same from the list and from the panel of a long press
            val openSource: (AnimeSource, BrowseAnimeSourceViewModel.Listing) -> Unit = { source, listing ->
                // SY -->
                val screen = when {
                    listing == BrowseAnimeSourceViewModel.Listing.Popular &&
                        viewModel.useNewSourceNavigation -> SourceFeedRoute(source.id)

                    else -> BrowseAnimeSourceRoute(source.id, listing.query)
                }
                navigator.push(screen)
                // SY <--
            }
            AnimeSourcesScreen(
                state = state,
                contentPadding = contentPadding,
                onClickItem = openSource,
                onClickPin = viewModel::togglePin,
                onLongClickItem = viewModel::showSourceDialog,
                onGoToExtensions = onGoToExtensions,
            )

            state.dialog?.let { dialog ->
                val source = dialog.source
                AnimeSourceOptionsSheet(
                    source = source,
                    onClickBrowse = {
                        viewModel.closeDialog()
                        openSource(source, BrowseAnimeSourceViewModel.Listing.Popular)
                    },
                    onClickLatest = {
                        viewModel.closeDialog()
                        openSource(source, BrowseAnimeSourceViewModel.Listing.Latest)
                    },
                    onClickPin = {
                        viewModel.togglePin(source)
                        viewModel.closeDialog()
                    },
                    onClickDisable = {
                        viewModel.toggleSource(source)
                        viewModel.closeDialog()
                    },
                    onDismiss = viewModel::closeDialog,
                )
            }

            val internalErrString = stringResource(MR.strings.internal_error)
            LaunchedEffect(Unit) {
                viewModel.events.collectLatest { event ->
                    when (event) {
                        AnimeSourcesViewModel.Event.FailedFetchingSources -> {
                            launch { snackbarHostState.showSnackbar(internalErrString) }
                        }
                    }
                }
            }
        },
    )
}
