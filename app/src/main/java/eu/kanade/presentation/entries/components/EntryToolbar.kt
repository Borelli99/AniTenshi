package eu.kanade.presentation.entries.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.AppBarTitle
import eu.kanade.presentation.components.EntryDownloadDropdownMenu
import eu.kanade.presentation.components.settingsOverflowAction
import eu.kanade.presentation.entries.DownloadAction
import mihon.app.di.appGraph
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.BrowseAnimeSourceRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.SourceFeedRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.rounded.FilterList
import mihon.icons.materialsymbols.rounded.FlipToBack
import mihon.icons.materialsymbols.rounded.SelectAll
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.active

@Composable
fun EntryToolbar(
    title: String,
    hasFilters: Boolean,
    navigateUp: () -> Unit,
    onClickFilter: () -> Unit,
    onClickShare: (() -> Unit)?,
    onClickDownload: ((DownloadAction) -> Unit)?,
    onClickEditCategory: (() -> Unit)?,
    onClickRefresh: () -> Unit,
    onClickMigrate: (() -> Unit)?,
    onClickEditNotes: () -> Unit,
    onClickSettings: (() -> Unit)?,
    // Anime only
    changeAnimeSkipIntro: (() -> Unit)?,
    changeAnimeAudioLanguage: (() -> Unit)?,
    // SY -->
    onClickEditInfo: (() -> Unit)?,
    // KMK -->
    onClickRelatedAnimes: (() -> Unit)?,
    // KMK <--
    // SY <--
    // For action mode
    actionModeCounter: Int,
    onCancelActionMode: () -> Unit,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
    titleAlphaProvider: () -> Float,
    backgroundAlphaProvider: () -> Float,
    isManga: Boolean,
    modifier: Modifier = Modifier,
) {
    val navigator = LocalNavigator.current
    fun onHomeClicked() = navigator.popTo { route ->
        route is SourceFeedRoute || route is BrowseAnimeSourceRoute
    }
    val context = LocalContext.current
    val isHomeEnabled = remember(context) { context.appGraph.uiPreferences.showHomeOnRelatedAnimes.get() }

    val isActionMode = actionModeCounter > 0
    AppBar(
        titleContent = {
            if (isActionMode) {
                AppBarTitle(actionModeCounter.toString())
            } else {
                AppBarTitle(title, modifier = Modifier.alpha(titleAlphaProvider()))
            }
        },
        modifier = modifier,
        backgroundColor = MaterialTheme.colorScheme
            .surfaceColorAtElevation(3.dp)
            .copy(alpha = if (isActionMode) 1f else backgroundAlphaProvider()),
        navigateUp = {
            if (isActionMode) {
                onCancelActionMode()
            } else {
                navigateUp()

                if (isHomeEnabled) {
                    val routes = navigator.routes
                    if ((routes.size >= 2 && routes[routes.size - 2] is AnimeRoute) ||
                        routes.size >= 5
                    ) {
                        onHomeClicked()
                    }
                }
            }
        },
        actions = {
            var downloadExpanded by remember { mutableStateOf(false) }
            if (onClickDownload != null) {
                val onDismissRequest = { downloadExpanded = false }
                EntryDownloadDropdownMenu(
                    expanded = downloadExpanded,
                    onDismissRequest = onDismissRequest,
                    onDownloadClicked = onClickDownload,
                    isManga = isManga,
                )
            }

            val filterTint = if (hasFilters) MaterialTheme.colorScheme.active else LocalContentColor.current
            AppBarActions(
                actions = buildList {
                    if (isActionMode) {
                        add(
                            AppBar.Action(
                                title = stringResource(MR.strings.action_select_all),
                                icon = MaterialSymbols.Rounded.SelectAll,
                                onClick = onSelectAll,
                            ),
                        )
                        add(
                            AppBar.Action(
                                title = stringResource(MR.strings.action_select_inverse),
                                icon = MaterialSymbols.Rounded.FlipToBack,
                                onClick = onInvertSelection,
                            ),
                        )
                        return@buildList
                    }
                    if (onClickDownload != null) {
                        add(
                            AppBar.Action(
                                title = stringResource(MR.strings.manga_download),
                                icon = MaterialSymbols.Rounded.Download,
                                onClick = { downloadExpanded = !downloadExpanded },
                            ),
                        )
                    }
                    add(
                        AppBar.Action(
                            title = stringResource(MR.strings.action_filter),
                            icon = MaterialSymbols.Rounded.FilterList,
                            iconTint = filterTint,
                            onClick = onClickFilter,
                        ),
                    )
                    // AniTenshi: the ⋮ menu with a gold icon per item and in groups split by a line (preview
                    // "AniTenshi – Menu ⋮ e azioni della pagina", 6 December 2026, choices 1A, 3A and 4A): what you
                    // change about the title, the player (anime only), what comes from the source, then the
                    // source's settings with the gear of every other menu
                    val iconTint = MaterialTheme.colorScheme.primary
                    fun item(title: String, icon: ImageVector, onClick: () -> Unit) = AppBar.OverflowAction(
                        title = title,
                        onClick = onClick,
                        icon = icon,
                        iconTint = iconTint,
                        emphasized = false,
                    )
                    val titleGroup = buildList {
                        // SY -->
                        if (onClickEditInfo != null) {
                            add(
                                item(
                                    stringResource(TLMR.strings.action_edit_info),
                                    Icons.Outlined.Edit,
                                    onClickEditInfo,
                                ),
                            )
                        }
                        // SY <--
                        if (onClickEditCategory != null) {
                            add(
                                item(
                                    stringResource(MR.strings.action_edit_categories),
                                    Icons.AutoMirrored.Outlined.Label,
                                    onClickEditCategory,
                                ),
                            )
                        }
                        add(
                            item(
                                stringResource(MR.strings.action_notes),
                                Icons.AutoMirrored.Outlined.StickyNote2,
                                onClickEditNotes,
                            ),
                        )
                    }
                    val playerGroup = buildList {
                        if (changeAnimeSkipIntro != null) {
                            // Same words as the player's settings ("Durata della sigla"), on one line
                            add(
                                item(
                                    stringResource(TLMR.strings.anitenshi_player_opening_length),
                                    Icons.Outlined.Timer,
                                    changeAnimeSkipIntro,
                                ),
                            )
                        }
                        if (changeAnimeAudioLanguage != null) {
                            add(
                                item(
                                    stringResource(TLMR.strings.action_audio_language),
                                    Icons.AutoMirrored.Outlined.VolumeUp,
                                    changeAnimeAudioLanguage,
                                ),
                            )
                        }
                    }
                    val sourceGroup = buildList {
                        add(
                            item(
                                stringResource(MR.strings.action_webview_refresh),
                                Icons.Outlined.Refresh,
                                onClickRefresh,
                            ),
                        )
                        if (onClickMigrate != null) {
                            add(
                                item(
                                    stringResource(MR.strings.action_migrate),
                                    Icons.Outlined.SwapHoriz,
                                    onClickMigrate,
                                ),
                            )
                        }
                        if (onClickShare != null) {
                            add(item(stringResource(MR.strings.action_share), Icons.Outlined.Share, onClickShare))
                        }
                        // KMK -->
                        if (onClickRelatedAnimes != null) {
                            add(
                                item(
                                    stringResource(TLMR.strings.pref_source_related_mangas),
                                    Icons.Outlined.AutoAwesome,
                                    onClickRelatedAnimes,
                                ),
                            )
                        }
                        // KMK <--
                    }
                    listOf(titleGroup, playerGroup, sourceGroup)
                        .filter { it.isNotEmpty() }
                        .forEachIndexed { groupIndex, group ->
                            group.forEachIndexed { index, action ->
                                add(if (groupIndex > 0 && index == 0) action.copy(dividerBefore = true) else action)
                            }
                        }
                    if (onClickSettings != null) {
                        add(settingsOverflowAction(stringResource(AYMR.strings.settings), onClickSettings))
                    }
                },
            )
        },
        isActionMode = isActionMode,
        onCancelActionMode = onCancelActionMode,
    )
}
