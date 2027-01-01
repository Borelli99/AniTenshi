package mihon.feature.upcoming.anime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.components.TabbedDialog
import eu.kanade.presentation.components.TabbedDialogPaddings
import eu.kanade.presentation.home.SeasonSheet
import eu.kanade.tachiyomi.data.airing.AnimeAiringRefreshJob
import eu.kanade.tachiyomi.ui.main.MainActivity
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.HomeSearchRoute
import mihon.core.navigation.LocalNavigator
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.TriState
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.SettingsItemsPaddings
import tachiyomi.presentation.core.components.TriStateItem
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState

/** AniTenshi: [initialDay] (epoch day): the list starts scrolled to that day, from a day of "This week" in Home. */
@Composable
fun UpcomingAnimeScreen(initialDay: Long? = null) {
    val navigator = LocalNavigator.current

    val viewModel = metroViewModel<UpcomingAnimeViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    // AniTenshi: whether a notification will come for an episode that aired and isn't on its source yet
    val releaseCheck by viewModel.trackPreferences.anitenshiReleaseCheck.collectAsState()
    // AniTenshi: without the guessed days, the line at the bottom says so
    val showEstimates by viewModel.showEstimates.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // AniTenshi: the AniList dates of the library are fetched again if they are a few hours old, and the number
    // of today's episodes on the calendar icon in Home goes away for today
    LaunchedEffect(Unit) {
        AnimeAiringRefreshJob.runIfStale(context)
        viewModel.trackPreferences.anitenshiCalendarSeenDay.set(java.time.LocalDate.now().toEpochDay())
    }

    when (val dialog = state.dialog) {
        is UpcomingAnimeViewModel.Dialog.FilterSheet -> {
            UpcomingFilterDialog(
                viewModel = viewModel,
            )
        }

        // AniTenshi: the panel of a seasonal anime, as in Home (choice 25 A)
        is UpcomingAnimeViewModel.Dialog.Season -> SeasonSheet(
            media = dialog.media,
            loadDescription = viewModel::seasonDescription,
            onSearchExtensions = {
                viewModel.resetDialog()
                navigator.push(HomeSearchRoute(query = it.title, manga = false))
            },
            onDismissRequest = viewModel::resetDialog,
        )

        null -> {}
    }

    UpcomingAnimeScreenContent(
        state = state,
        releaseCheck = releaseCheck,
        showEstimates = showEstimates,
        setSelectedYearMonth = viewModel::setSelectedYearMonth,
        onClickUpcoming = { navigator.push(AnimeRoute(it.id)) },
        onWatch = { entry ->
            val episodeId = entry.episodeId
            if (episodeId != null) {
                scope.launch {
                    val extPlayer = context.appGraph.playerPreferences.alwaysUseExternalPlayer().get()
                    MainActivity.startPlayerActivity(context, entry.anime.id, episodeId, extPlayer)
                }
            }
        },
        hasActiveFilters = state.hasActiveFilters,
        onClickFilter = viewModel::showFilterDialog,
        initialDay = initialDay,
        onClickSeason = viewModel::showSeasonDialog,
        onToggleSeasonDay = viewModel::toggleSeasonDay,
        onRetrySeason = viewModel::retrySeason,
    )
}

@Composable
private fun ColumnScope.CategoryFilterSheet(
    viewModel: UpcomingAnimeViewModel,
) {
    Text(
        stringResource(MR.strings.pref_filter_upcoming_categories_details),
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = SettingsItemsPaddings.Horizontal,
                vertical = SettingsItemsPaddings.Vertical,
            ),
    )

    HorizontalDivider(modifier = Modifier.padding(MaterialTheme.padding.extraSmall))

    val allCategories by viewModel.getCategories.subscribe().collectAsState(initial = emptyList())

    if (allCategories.isEmpty()) {
        LoadingScreen(modifier = Modifier.padding(16.dp))
        return
    }

    val excluded by viewModel.upcomingPreferences.animeFilterExcludedCategories.collectAsState()
    val included by viewModel.upcomingPreferences.animeFilterIncludedCategories.collectAsState()

    val selected = remember(allCategories, included, excluded) {
        allCategories.map { category ->
            when (category.id) {
                in included -> TriState.ENABLED_IS
                in excluded -> TriState.ENABLED_NOT
                else -> TriState.DISABLED
            }
        }.toMutableStateList()
    }

    Column {
        allCategories.fastForEachIndexed { idx, category ->
            val state = selected[idx]
            TriStateItem(
                label = category.visualName,
                state = state,
                onClick = {
                    selected[idx] = state.next()
                    viewModel.cycleCategory(category)
                },
            )
        }
    }
}

/**
 * AniTenshi: something the calendar shows, on or off; off, the filter icon turns gold. The seasonal anime (choice 26 A;
 * off, nothing is asked of AniList) and the guessed days of the anime without an AniList date ("about").
 */
@Composable
private fun FilterSwitch(
    preference: Preference<Boolean>,
    title: String,
    summary: String,
) {
    val checked by preference.collectAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = { preference.set(it) })
            .padding(
                horizontal = SettingsItemsPaddings.Horizontal,
                vertical = SettingsItemsPaddings.Vertical,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
fun UpcomingFilterDialog(
    viewModel: UpcomingAnimeViewModel,
) {
    TabbedDialog(
        onDismissRequest = viewModel::resetDialog,
        // AniTenshi: "Filter", now that it holds the seasonal anime too, not only the categories
        tabTitles = listOf(
            stringResource(MR.strings.action_filter),
        ),
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = TabbedDialogPaddings.Vertical)
                .verticalScroll(rememberScrollState()),
        ) {
            FilterSwitch(
                preference = viewModel.showSeason,
                title = stringResource(TLMR.strings.anitenshi_home_season),
                summary = stringResource(TLMR.strings.anitenshi_upcoming_season_filter_summary),
            )
            FilterSwitch(
                preference = viewModel.showEstimates,
                title = stringResource(TLMR.strings.anitenshi_pref_estimated_dates),
                summary = stringResource(TLMR.strings.anitenshi_pref_estimated_dates_summary),
            )
            HorizontalDivider(modifier = Modifier.padding(MaterialTheme.padding.extraSmall))
            CategoryFilterSheet(viewModel = viewModel)
        }
    }
}
