package eu.kanade.tachiyomi.ui.browse.anime

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.presentation.more.settings.screen.SettingsBrowseScreen
import eu.kanade.presentation.more.settings.screen.openSettings
import mihon.core.navigation.AnimeExtensionDetailsRoute
import mihon.core.navigation.AnimeExtensionFilterRoute
import mihon.core.navigation.AnimeSourcesFilterRoute
import mihon.core.navigation.BrowseAnimeSourceRoute
import mihon.core.navigation.ExtensionStoresRoute
import mihon.core.navigation.GlobalAnimeSearchRoute
import mihon.core.navigation.LocalNavigator
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.browse.anime.AnimeSourceOptionsSheet
import eu.kanade.presentation.browse.anime.AnimeSourcesAndExtensionsScreen
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.TabContent
import eu.kanade.presentation.components.settingsOverflowAction
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.ui.browse.anime.extension.AnimeExtensionsViewModel
import eu.kanade.tachiyomi.ui.browse.anime.source.AnimeSourcesViewModel
import eu.kanade.tachiyomi.ui.browse.anime.source.browse.BrowseAnimeSourceViewModel
import eu.kanade.tachiyomi.util.system.isPackageInstalled
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.navigation.SourceFeedRoute
import mihon.core.navigation.WebViewRoute
import mihon.presentation.core.util.isTabletUi
import tachiyomi.domain.source.anime.model.AnimeSource
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import eu.kanade.presentation.browse.anime.PrivateAnimeExtensionUninstallDialog

/**
 * AniTenshi: the "Sources" page of anime Browse, with sources and extensions in a single list.
 * The search bar filters both; the badge counts the extensions waiting for an update.
 */
@Composable
fun animeSourcesAndExtensionsTab(
    extensionsViewModel: AnimeExtensionsViewModel,
): TabContent {
    val navigator = LocalNavigator.current
    val isTabletUi = isTabletUi()
    val context = LocalContext.current
    val sourcesViewModel = metroViewModel<AnimeSourcesViewModel>()
    val sourcesState by sourcesViewModel.state.collectAsStateWithLifecycle()
    val updatesCount by extensionsViewModel.updatesCount.collectAsStateWithLifecycle()
    val repoCount: Int? by remember {
        context.appGraph.getAnimeExtensionStoreCountAsFlow.subscribe().map { it.toInt() }
    }.collectAsState(initial = null)
    var privateExtensionToUninstall by remember { mutableStateOf<AnimeExtension.Installed?>(null) }

    return TabContent(
        titleRes = MR.strings.label_sources,
        badgeNumber = updatesCount.takeIf { it > 0 },
        searchEnabled = true,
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
            AppBar.OverflowAction(
                title = stringResource(TLMR.strings.anitenshi_extension_languages),
                onClick = { navigator.push(AnimeExtensionFilterRoute) },
            ),
            AppBar.OverflowAction(
                title = stringResource(MR.strings.extensionStores),
                onClick = { navigator.push(ExtensionStoresRoute(isManga = false)) },
            ),
            // AniTenshi: last item of the ⋮ menu
            settingsOverflowAction(
                title = stringResource(TLMR.strings.anitenshi_settings_browse),
                onClick = { navigator.openSettings(SettingsBrowseScreen, isTabletUi) },
            ),
        ),
        content = { contentPadding, snackbarHostState ->
            val extensionsState by extensionsViewModel.state.collectAsStateWithLifecycle()

            BackHandler(enabled = extensionsState.searchQuery != null) {
                extensionsViewModel.search(null)
            }

            // AniTenshi: the same from the list and from the panel of a long press
            val openSource: (AnimeSource, BrowseAnimeSourceViewModel.Listing) -> Unit = { source, listing ->
                // SY -->
                val screen = when {
                    listing == BrowseAnimeSourceViewModel.Listing.Popular &&
                        sourcesViewModel.useNewSourceNavigation -> SourceFeedRoute(source.id)

                    else -> BrowseAnimeSourceRoute(source.id, listing.query)
                }
                navigator.push(screen)
                // SY <--
            }
            AnimeSourcesAndExtensionsScreen(
                sourcesState = sourcesState,
                extensionsState = extensionsState,
                contentPadding = contentPadding,
                repoCount = repoCount,
                onClickRepos = { navigator.push(ExtensionStoresRoute(isManga = false)) },
                onAddRepo = { navigator.push(ExtensionStoresRoute(isManga = false, openCreate = true)) },
                onClickSource = openSource,
                onClickPin = sourcesViewModel::togglePin,
                onLongClickSource = sourcesViewModel::showSourceDialog,
                onLongClickExtension = { extension ->
                    when (extension) {
                        is AnimeExtension.Available -> extensionsViewModel.installExtension(extension)

                        is AnimeExtension.Installed -> {
                            if (context.isPackageInstalled(extension.pkgName)) {
                                extensionsViewModel.uninstallExtension(extension)
                            } else {
                                privateExtensionToUninstall = extension
                            }
                        }
                    }
                },
                onClickItemCancel = extensionsViewModel::cancelInstallUpdateExtension,
                onOpenWebView = { extension ->
                    extension.sources.getOrNull(0)?.let {
                        navigator.push(
                            WebViewRoute(
                                url = it.baseUrl,
                                initialTitle = it.name,
                                sourceId = it.id,
                            ),
                        )
                    }
                },
                onInstallExtension = extensionsViewModel::installExtension,
                onUninstallExtension = { extensionsViewModel.uninstallExtension(it) },
                onUpdateExtension = extensionsViewModel::updateExtension,
                onTrustExtension = { extensionsViewModel.trustExtension(it) },
                onOpenExtension = { navigator.push(AnimeExtensionDetailsRoute(it.pkgName)) },
                onClickUpdateAll = extensionsViewModel::updateAllExtensions,
                onRefresh = extensionsViewModel::findAvailableExtensions,
            )

            sourcesState.dialog?.let { dialog ->
                val source = dialog.source
                AnimeSourceOptionsSheet(
                    source = source,
                    onClickBrowse = {
                        sourcesViewModel.closeDialog()
                        openSource(source, BrowseAnimeSourceViewModel.Listing.Popular)
                    },
                    onClickLatest = {
                        sourcesViewModel.closeDialog()
                        openSource(source, BrowseAnimeSourceViewModel.Listing.Latest)
                    },
                    onClickPin = {
                        sourcesViewModel.togglePin(source)
                        sourcesViewModel.closeDialog()
                    },
                    onClickDisable = {
                        sourcesViewModel.toggleSource(source)
                        sourcesViewModel.closeDialog()
                    },
                    onDismiss = sourcesViewModel::closeDialog,
                )
            }

            privateExtensionToUninstall?.let { extension ->
                PrivateAnimeExtensionUninstallDialog(
                    extension = extension,
                    onConfirm = {
                        extensionsViewModel.uninstallExtension(extension)
                    },
                    onDismissRequest = {
                        privateExtensionToUninstall = null
                    },
                )
            }

            val internalErrString = stringResource(MR.strings.internal_error)
            LaunchedEffect(Unit) {
                sourcesViewModel.events.collectLatest { event ->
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
