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
import eu.kanade.tachiyomi.data.airing.AniListLinks
import eu.kanade.tachiyomi.data.airing.AnimeAirings
import eu.kanade.tachiyomi.data.season.AniListSeason
import eu.kanade.tachiyomi.data.season.SeasonMedia
import eu.kanade.tachiyomi.data.season.WeekAiring
import eu.kanade.tachiyomi.data.season.WeekLists
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth
import mihon.domain.upcoming.anime.interactor.GetUpcomingAnime
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.upcoming.service.UpcomingPreferences
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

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
    // AniTenshi: the seasonal anime of the week (AniList) and what tells the library's apart from them
    private val aniListSeason: AniListSeason,
    private val getLibraryAnime: GetLibraryAnime,
    private val aniListLinks: AniListLinks.Finder,
) : ViewModel() {

    val excludedCategories = upcomingPreferences.animeFilterExcludedCategories
    val includedCategories = upcomingPreferences.animeFilterIncludedCategories

    // AniTenshi: the seasonal anime in the calendar, in the Filter menu (choice 26 A)
    val showSeason = upcomingPreferences.anitenshiAnimeShowSeason

    private val selectedYearMonth = MutableStateFlow(
        value = Clock.System.now()
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .date
            .yearMonth,
    )

    private val dialog = MutableStateFlow<Dialog?>(null)

    // AniTenshi: the days whose seasonal anime are all shown ("Show N more", choice 24 A)
    private val expandedDays = MutableStateFlow<Set<LocalDate>>(emptySet())

    // AniTenshi: the seasonal anime turned off count as a filter, so the filter icon turns gold
    private val hasActiveFilters = combine(
        getUpcomingItemPreferenceFlow(),
        showSeason.changes(),
    ) { prefs, season ->
        prefs.filterIncludedCategories.isNotEmpty() || prefs.filterExcludedCategories.isNotEmpty() || !season
    }
        .distinctUntilChanged()

    // AniTenshi: the library's airings, worked out once for its list and to leave it out of the seasonal anime
    private val airings = animeAirings.subscribe()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), replay = 1)

    // AniTenshi: the episodes with an AniList date first-hand; the day guessed from how often the source updates
    // (Mihon's "Upcoming") only for the anime that have no AniList date
    private val library = getUpcomingItemPreferenceFlow()
        .distinctUntilChanged()
        .flatMapLatest { prefs ->
            combine(
                airings,
                getUpcomingAnime.subscribe(
                    excludedCategories = prefs.filterExcludedCategories,
                    includedCategories = prefs.filterIncludedCategories,
                ),
            ) { airings, estimated -> merge(airings.filter { it.matches(prefs) }, estimated) }
        }
        .distinctUntilChanged()

    // AniTenshi: the AniList anime of the whole library (whatever the category filter): those aren't seasonal
    private val links = combine(
        getLibraryAnime.subscribe().map { library -> library.mapTo(HashSet()) { it.id } }.distinctUntilChanged(),
        trackPreferences.anitenshiTitleLinks.changes(),
    ) { ids, _ -> ids }
        .mapLatest { aniListLinks.of(it) }

    // AniTenshi: the seasonal anime still to show (the 30 trending ones airing now), when they're turned on (choices
    // 22–23 A)
    private val season: Flow<List<WeekAiring>> = showSeason.changes()
        .distinctUntilChanged()
        .flatMapLatest { show ->
            if (!show) {
                flowOf(emptyList())
            } else {
                combine(aniListSeason.week, links, airings) { week, links, airings ->
                    visibleSeason(week.lists, links, airings)
                }
            }
        }

    private val content = combine(library, season, expandedDays, ::toContent)
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), Content())

    // AniTenshi: offline, or AniList not answering, while the seasonal anime are on (choice 28 A)
    private val seasonNotice = combine(showSeason.changes(), aniListSeason.week) { show, week ->
        week.problem?.takeIf { show }?.let { SeasonNotice(it, week.lists?.fetchedAt) }
    }
        .distinctUntilChanged()

    val state: StateFlow<State> = combine(
        content,
        selectedYearMonth,
        dialog,
        hasActiveFilters,
        seasonNotice,
    ) { content, selectedYearMonth, dialog, hasActiveFilters, seasonNotice ->
        State(
            selectedYearMonth = selectedYearMonth,
            items = content.items,
            events = content.events,
            dots = content.dots,
            headerIndexes = content.headerIndexes,
            hasActiveFilters = hasActiveFilters,
            dialog = dialog,
            seasonNotice = seasonNotice,
        )
    }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5.seconds),
            State(selectedYearMonth = selectedYearMonth.value),
        )

    init {
        // AniTenshi: AniList is asked for the seasonal anime only here, when "Upcoming" opens with them turned on
        // (or they are turned on), and only when the saved ones are a few hours old or of another day
        viewModelScope.launch {
            showSeason.changes()
                .distinctUntilChanged()
                .collectLatest { show -> if (show) aniListSeason.refreshWeek(force = false) }
        }
    }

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

    /**
     * AniTenshi: the seasonal episodes of today and the next 6 days, without the library's anime: the ones linked to
     * the same AniList anime, and the ones with the same episode at the same second as a library anime (its AniList
     * date came from the same place, so it's that anime even before its link is known).
     */
    private fun visibleSeason(lists: WeekLists?, links: AniListLinks, library: List<AiringEntry>): List<WeekAiring> {
        if (lists == null) return emptyList()
        val zone = ZoneId.systemDefault()
        val today = java.time.LocalDate.now(zone)
        val start = today.atStartOfDay(zone).toEpochSecond()
        val end = today.plusDays(SEASON_DAYS).atStartOfDay(zone).toEpochSecond()
        val week = lists.airings.filter { it.airingAt in start until end }
        val libraryTimes = library
            .filter { !it.isEstimate && it.episode != null }
            .mapTo(HashSet()) { it.episode to it.airingAt / 1000 }
        val sameAsLibrary = week
            .filter { (it.episode to it.airingAt) in libraryTimes }
            .mapTo(HashSet()) { it.media.id }
        return week.filter { airing ->
            airing.media.id !in links.aniList &&
                airing.media.id !in sameAsLibrary &&
                (airing.malId == null || airing.malId !in links.mal)
        }
    }

    /**
     * AniTenshi: the list of days: each with the library's episodes, then (choices 23–24 A) its seasonal anime in a
     * card of their own, the [SEASON_FOLDED] most followed (by AniList popularity, in order of time) until the day is
     * opened. The month and the strip count the library alone.
     */
    private fun toContent(
        library: List<AiringEntry>,
        season: List<WeekAiring>,
        expanded: Set<LocalDate>,
    ): Content {
        val zone = TimeZone.currentSystemDefault()
        val libraryByDay = library.groupBy { it.date }
        val seasonByDay = season.groupBy { Instant.fromEpochSeconds(it.airingAt).toLocalDateTime(zone).date }
        val items = (libraryByDay.keys + seasonByDay.keys).sorted().flatMap { date ->
            buildList {
                val entries = libraryByDay[date].orEmpty()
                add(UpcomingAnimeUIModel.Header(date, entries.size))
                entries.mapTo(this, UpcomingAnimeUIModel::Item)
                val airings = seasonByDay[date].orEmpty()
                if (airings.isEmpty()) return@buildList
                add(UpcomingAnimeUIModel.SeasonHeader(date, airings.size))
                val folded = airings.size > SEASON_FOLDED
                val shown = if (!folded || date in expanded) {
                    airings
                } else {
                    airings.sortedByDescending { it.popularity }.take(SEASON_FOLDED).sortedBy { it.airingAt }
                }
                shown.mapTo(this, UpcomingAnimeUIModel::SeasonItem)
                if (folded) {
                    add(UpcomingAnimeUIModel.SeasonMore(date, airings.size - SEASON_FOLDED, date in expanded))
                }
            }
        }
        return Content(
            items = items,
            events = libraryByDay.mapValues { (_, entries) -> entries.size },
            dots = libraryByDay.mapValues { (_, entries) ->
                val estimated = entries.count { it.isEstimate }
                UpcomingDayDots(real = entries.size - estimated, estimated = estimated)
            },
            headerIndexes = items.getHeaderIndexes(),
        )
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

    // AniTenshi: the panel of a seasonal anime (choice 25 A), as in "Seasonal anime" of Home
    fun showSeasonDialog(media: SeasonMedia) {
        dialog.update { Dialog.Season(media) }
    }

    suspend fun seasonDescription(id: Long): String? = aniListSeason.description(id)

    fun toggleSeasonDay(date: LocalDate) {
        expandedDays.update { if (date in it) it - date else it + date }
    }

    fun retrySeason() {
        viewModelScope.launch { aniListSeason.refreshWeek(force = true) }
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

    private data class Content(
        val items: List<UpcomingAnimeUIModel> = listOf(),
        val events: Map<LocalDate, Int> = mapOf(),
        val dots: Map<LocalDate, UpcomingDayDots> = mapOf(),
        val headerIndexes: Map<LocalDate, Int> = mapOf(),
    )

    data class State(
        val selectedYearMonth: YearMonth,
        val items: List<UpcomingAnimeUIModel> = listOf(),
        val events: Map<LocalDate, Int> = mapOf(),
        val dots: Map<LocalDate, UpcomingDayDots> = mapOf(),
        val headerIndexes: Map<LocalDate, Int> = mapOf(),
        val hasActiveFilters: Boolean = false,
        val dialog: Dialog? = null,
        // AniTenshi: why the seasonal anime can't be updated now, if they can't
        val seasonNotice: SeasonNotice? = null,
    )

    sealed interface Dialog {
        data object FilterSheet : Dialog

        data class Season(val media: SeasonMedia) : Dialog
    }

    private companion object {
        // AniTenshi: today and the next 6 days, the days of the strip
        const val SEASON_DAYS = 7L

        // AniTenshi: the seasonal anime shown in a day before "Show N more"
        const val SEASON_FOLDED = 5
    }
}
