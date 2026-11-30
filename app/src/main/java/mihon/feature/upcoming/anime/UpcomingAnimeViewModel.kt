package mihon.feature.upcoming.anime

import androidx.compose.runtime.Immutable
import androidx.compose.ui.util.fastMapIndexedNotNull
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.airing.AiringEntry
import eu.kanade.tachiyomi.data.airing.AnimeAirings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth
import mihon.domain.upcoming.anime.interactor.GetUpcomingAnime
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.upcoming.service.UpcomingPreferences
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class UpcomingAnimeViewModel(
    private val getUpcomingAnime: GetUpcomingAnime,
    val getCategories: GetAnimeCategories,
    val upcomingPreferences: UpcomingPreferences,
    // AniTenshi: the real dates (AniList) of the library, and whether the sources are checked after they air
    private val animeAirings: AnimeAirings,
    val trackPreferences: TrackPreferences,
) : ViewModel() {

    val excludedCategories = upcomingPreferences.animeFilterExcludedCategories
    val includedCategories = upcomingPreferences.animeFilterIncludedCategories

    private val selectedYearMonth = MutableStateFlow(
        value = Clock.System.now()
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .date
            .yearMonth,
    )

    private val dialog = MutableStateFlow<Dialog?>(null)

    private val hasActiveFilters = getUpcomingItemPreferenceFlow()
        .map { prefs ->
            listOf(
                prefs.filterIncludedCategories,
                prefs.filterExcludedCategories,
            )
                .any { it.isNotEmpty() }
        }
        .distinctUntilChanged()

    // AniTenshi: the episodes with an AniList date first-hand; the day guessed from how often the source updates
    // (Mihon's "Upcoming") only for the anime that have no AniList date
    private val upcoming = getUpcomingItemPreferenceFlow()
        .distinctUntilChanged()
        .flatMapLatest { prefs ->
            combine(
                animeAirings.subscribe(),
                getUpcomingAnime.subscribe(
                    excludedCategories = prefs.filterExcludedCategories,
                    includedCategories = prefs.filterIncludedCategories,
                ),
            ) { airings, estimated -> merge(airings.filter { it.matches(prefs) }, estimated) }
                .distinctUntilChanged()
                .map { entries -> entries.toUpcomingAnimeUIModels() }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), emptyList())

    val state: StateFlow<State> = combine(
        upcoming,
        selectedYearMonth,
        dialog,
        hasActiveFilters,
    ) { upcoming, selectedYearMonth, dialog, hasActiveFilters ->
        State(
            selectedYearMonth = selectedYearMonth,
            items = upcoming,
            events = upcoming.toEvents(),
            dots = upcoming.toDots(),
            headerIndexes = upcoming.getHeaderIndexes(),
            hasActiveFilters = hasActiveFilters,
            dialog = dialog,
        )
    }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5.seconds),
            State(selectedYearMonth = selectedYearMonth.value),
        )

    private fun merge(real: List<AiringEntry>, estimated: List<Anime>): List<AiringEntry> {
        val withDates = real.mapTo(HashSet()) { it.anime.id }
        val guesses = estimated
            .filter { it.id !in withDates }
            .mapNotNull { anime ->
                anime.expectedNextUpdate?.let { at ->
                    AiringEntry(
                        anime = anime,
                        episode = null,
                        airingAt = at.toEpochMilliseconds(),
                        isEstimate = true,
                        state = AiringEntry.State.UPCOMING,
                    )
                }
            }
        return (real + guesses).sortedBy { it.airingAt }
    }

    /** The category filter of "Upcoming", as [GetUpcomingAnime] applies it to the guessed days. */
    private fun AiringEntry.matches(prefs: ItemPreferences): Boolean {
        val included = prefs.filterIncludedCategories
        val excluded = prefs.filterExcludedCategories
        return (included.isEmpty() || categories.any { it in included }) && categories.none { it in excluded }
    }

    private fun List<AiringEntry>.toUpcomingAnimeUIModels(): List<UpcomingAnimeUIModel> {
        return groupBy { it.date }.flatMap { (date, entries) ->
            listOf(UpcomingAnimeUIModel.Header(date, entries.size)) + entries.map(UpcomingAnimeUIModel::Item)
        }
    }

    private fun List<UpcomingAnimeUIModel>.toEvents(): Map<LocalDate, Int> {
        return filterIsInstance<UpcomingAnimeUIModel.Header>()
            .associate { it.date to it.animeCount }
    }

    private fun List<UpcomingAnimeUIModel>.toDots(): Map<LocalDate, UpcomingDayDots> {
        return filterIsInstance<UpcomingAnimeUIModel.Item>()
            .groupBy { it.entry.date }
            .mapValues { (_, items) ->
                val estimated = items.count { it.entry.isEstimate }
                UpcomingDayDots(real = items.size - estimated, estimated = estimated)
            }
    }

    private fun List<UpcomingAnimeUIModel>.getHeaderIndexes(): Map<LocalDate, Int> {
        return fastMapIndexedNotNull { index, upcomingUIModel ->
            if (upcomingUIModel is UpcomingAnimeUIModel.Header) {
                upcomingUIModel.date to index
            } else {
                null
            }
        }
            .toMap()
    }

    fun setSelectedYearMonth(yearMonth: YearMonth) {
        selectedYearMonth.update { yearMonth }
    }

    private fun getUpcomingItemPreferenceFlow(): Flow<ItemPreferences> {
        return combine(
            upcomingPreferences.animeFilterExcludedCategories.changes(),
            upcomingPreferences.animeFilterIncludedCategories.changes(),
        ) { excluded, included ->
            ItemPreferences(
                filterExcludedCategories = excluded,
                filterIncludedCategories = included,
            )
        }
    }

    fun resetDialog() {
        dialog.update { null }
    }

    fun showFilterDialog() {
        dialog.update { Dialog.FilterSheet }
    }

    fun cycleCategory(category: Category) {
        when (category.id) {
            in includedCategories.get() -> {
                includedCategories.getAndSet { it - category.id }
                excludedCategories.getAndSet { it + category.id }
            }

            in excludedCategories.get() -> excludedCategories.getAndSet { it - category.id }

            else -> includedCategories.getAndSet { it + category.id }
        }
    }

    @Immutable
    private data class ItemPreferences(
        val filterExcludedCategories: List<Long>,
        val filterIncludedCategories: List<Long>,
    )

    data class State(
        val selectedYearMonth: YearMonth,
        val items: List<UpcomingAnimeUIModel> = listOf(),
        val events: Map<LocalDate, Int> = mapOf(),
        val dots: Map<LocalDate, UpcomingDayDots> = mapOf(),
        val headerIndexes: Map<LocalDate, Int> = mapOf(),
        val hasActiveFilters: Boolean = false,
        val dialog: Dialog? = null,
    )

    sealed interface Dialog {
        data object FilterSheet : Dialog
    }
}
