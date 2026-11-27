package eu.kanade.tachiyomi.ui.updates.anime

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.LocalResultEventBus
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.TabContent
import eu.kanade.presentation.components.settingsOverflowAction
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.presentation.more.settings.screen.SettingsLibraryScreen
import eu.kanade.presentation.more.settings.screen.openSettings
import eu.kanade.presentation.updates.UpdatesDeleteConfirmationDialog
import eu.kanade.presentation.updates.anime.AnimeUpdateScreen
import eu.kanade.tachiyomi.data.connections.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connections.discord.DiscordScreen
import eu.kanade.tachiyomi.ui.home.ShowBottomNavEvent
import eu.kanade.tachiyomi.ui.main.MainActivity
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.collectLatest
import eu.kanade.tachiyomi.ui.updates.failed.rememberFailedUpdatesCount
import mihon.app.di.appGraph
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.EpisodeOptionsDialogRoute
import mihon.core.navigation.FailedUpdatesRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.UpcomingAnimeRoute
import mihon.presentation.core.util.isTabletUi
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun animeUpdatesTab(
    context: Context,
    fromMore: Boolean,
): TabContent {
    val navigator = LocalNavigator.current
    val resultEventBus = LocalResultEventBus.current
    val isTabletUi = isTabletUi()
    val automaticUpdatesKey = stringResource(MR.strings.pref_library_update_interval)
    val failedUpdatesCount = rememberFailedUpdatesCount()
    val viewModel = metroViewModel<AnimeUpdatesViewModel>()
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()

    val navigateUp: (() -> Unit)? = if (fromMore) {
        { navigator.pop() }
    } else {
        null
    }

    suspend fun openEpisode(updateItem: AnimeUpdatesItem, altPlayer: Boolean = false) {
        val playerPreferences = context.appGraph.playerPreferences
        val update = updateItem.update
        val extPlayer = playerPreferences.alwaysUseExternalPlayer().get() != altPlayer
        MainActivity.startPlayerActivity(context, update.animeId, update.episodeId, extPlayer, update.sourceId)
    }

    return TabContent(
        titleRes = AYMR.strings.label_anime_updates,
        searchEnabled = false,
        content = { contentPadding, _ ->
            AnimeUpdateScreen(
                state = state,
                snackbarHostState = viewModel.snackbarHostState,
                lastUpdated = viewModel.lastUpdated,
                onClickCover = { item -> navigator.push(AnimeRoute(item.update.animeId)) },
                onSelectAll = viewModel::toggleAllSelection,
                onInvertSelection = viewModel::invertSelection,
                onUpdateLibrary = viewModel::updateLibrary,
                onDownloadEpisode = viewModel::downloadEpisodes,
                onMultiBookmarkClicked = viewModel::bookmarkUpdates,
                onMultiFillermarkClicked = viewModel::fillermarkUpdates,
                onMultiMarkAsSeenClicked = viewModel::markUpdatesSeen,
                onMultiDeleteClicked = viewModel::showConfirmDeleteEpisodes,
                onUpdateSelected = viewModel::toggleSelection,
                onOpenEpisode = { updateItem: AnimeUpdatesItem, altPlayer: Boolean ->
                    scope.launchIO {
                        openEpisode(updateItem, altPlayer)
                    }
                },
            )

            val onDismissDialog = { viewModel.setDialog(null) }
            when (val dialog = state.dialog) {
                is AnimeUpdatesViewModel.Dialog.DeleteConfirmation -> {
                    UpdatesDeleteConfirmationDialog(
                        onDismissRequest = onDismissDialog,
                        onConfirm = { viewModel.deleteEpisodes(dialog.toDelete) },
                        isManga = false,
                    )
                }

                is AnimeUpdatesViewModel.Dialog.ShowQualities -> {
                    LaunchedEffect(dialog) {
                        onDismissDialog()
                        navigator.push(
                            EpisodeOptionsDialogRoute(
                                useExternalDownloader = viewModel.useExternalDownloader,
                                episodeTitle = dialog.episodeTitle,
                                episodeId = dialog.episodeId,
                                animeId = dialog.animeId,
                                sourceId = dialog.sourceId,
                            ),
                        )
                    }
                }

                null -> {}
            }

            LaunchedEffect(Unit) {
                // AM (DISCORD) -->
                DiscordRPCService.setScreen(context, DiscordScreen.UPDATES)
                // <-- AM (DISCORD)
                viewModel.events.collectLatest { event ->
                    when (event) {
                        AnimeUpdatesViewModel.Event.InternalError -> viewModel.snackbarHostState.showSnackbar(
                            context.stringResource(
                                MR.strings.internal_error,
                            ),
                        )

                        is AnimeUpdatesViewModel.Event.LibraryUpdateTriggered -> {
                            val msg = if (event.started) {
                                MR.strings.updating_library
                            } else {
                                MR.strings.update_already_running
                            }
                            viewModel.snackbarHostState.showSnackbar(context.stringResource(msg))
                        }
                    }
                }
            }

            LaunchedEffect(state.selectionMode) {
                resultEventBus.sendResult(result = ShowBottomNavEvent(!state.selectionMode))
            }

            LaunchedEffect(state.isLoading) {
                if (!state.isLoading) {
                    (context as? MainActivity)?.ready = true
                }
            }
            DisposableEffect(Unit) {
                viewModel.resetNewUpdatesCount()

                onDispose {
                    viewModel.resetNewUpdatesCount()
                }
            }
        },
        actions =
        if (state.selected.isNotEmpty()) {
            persistentListOf(
                AppBar.Action(
                    title = stringResource(MR.strings.action_select_all),
                    icon = Icons.Outlined.SelectAll,
                    onClick = { viewModel.toggleAllSelection(true) },
                ),
                AppBar.Action(
                    title = stringResource(MR.strings.action_select_inverse),
                    icon = Icons.Outlined.FlipToBack,
                    onClick = { viewModel.invertSelection() },
                ),
            )
        } else {
            listOfNotNull(
                // AniTenshi: only while titles failed to update, with how many (the same count as the notification)
                if (failedUpdatesCount > 0) {
                    AppBar.OverflowAction(
                        title = stringResource(TLMR.strings.anitenshi_failed_updates_title),
                        icon = Icons.Outlined.ErrorOutline,
                        iconTint = MaterialTheme.colorScheme.error,
                        badge = failedUpdatesCount,
                        onClick = { navigator.push(FailedUpdatesRoute) },
                    )
                } else {
                    null
                },
                // AniTenshi: the automatic updates are in the library's page of the settings
                settingsOverflowAction(
                    title = stringResource(TLMR.strings.anitenshi_settings_updates),
                    onClick = {
                        SearchableSettings.highlightKey = automaticUpdatesKey
                        navigator.openSettings(SettingsLibraryScreen, isTabletUi)
                    },
                ),
                AppBar.Action(
                    title = stringResource(MR.strings.action_view_upcoming),
                    icon = Icons.Outlined.CalendarMonth,
                    onClick = { navigator.push(UpcomingAnimeRoute) },
                ),
                AppBar.Action(
                    title = stringResource(MR.strings.action_update_library),
                    icon = Icons.Outlined.Refresh,
                    onClick = { viewModel.updateLibrary() },
                ),
            )
        },
        navigateUp = navigateUp,
    )
}
