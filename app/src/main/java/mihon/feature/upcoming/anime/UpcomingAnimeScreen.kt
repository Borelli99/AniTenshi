package mihon.feature.upcoming.anime

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.components.TabbedDialog
import eu.kanade.presentation.components.TabbedDialogPaddings
import eu.kanade.tachiyomi.data.airing.AnimeAiringRefreshJob
import eu.kanade.tachiyomi.ui.main.MainActivity
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.LocalNavigator
import tachiyomi.core.common.preference.TriState
import tachiyomi.i18n.MR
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // AniTenshi: the AniList dates of the library are fetched again if they are a few hours old, and the number
    // of today's episodes on the calendar icon in Home goes away for today
    LaunchedEffect(Unit) {
        AnimeAiringRefreshJob.runIfStale(context)
        viewModel.trackPreferences.anitenshiCalendarSeenDay.set(java.time.LocalDate.now().toEpochDay())
    }

    when (state.dialog) {
        is UpcomingAnimeViewModel.Dialog.FilterSheet -> {
            UpcomingFilterDialog(
                viewModel = viewModel,
            )
        }

        null -> {}
    }

    UpcomingAnimeScreenContent(
        state = state,
        releaseCheck = releaseCheck,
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

@Composable
fun UpcomingFilterDialog(
    viewModel: UpcomingAnimeViewModel,
) {
    TabbedDialog(
        onDismissRequest = viewModel::resetDialog,
        tabTitles = listOf(
            stringResource(MR.strings.categories),
        ),
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = TabbedDialogPaddings.Vertical)
                .verticalScroll(rememberScrollState()),
        ) {
            CategoryFilterSheet(viewModel = viewModel)
        }
    }
}
