package eu.kanade.tachiyomi.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.domain.entries.manga.model.toDomainManga
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.airing.AiringEntry
import eu.kanade.tachiyomi.data.airing.AnimeAirings
import eu.kanade.tachiyomi.data.home.HomeLatestStore
import eu.kanade.tachiyomi.data.home.LatestProblem
import eu.kanade.tachiyomi.data.home.SavedTitle
import eu.kanade.tachiyomi.data.season.AniListSeason
import eu.kanade.tachiyomi.data.season.SeasonProblem
import eu.kanade.tachiyomi.data.season.SeasonState
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.system.LocaleHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import logcat.LogPriority
import mihon.domain.upcoming.anime.interactor.GetUpcomingAnime
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.EntryCover
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.asAnimeCover
import tachiyomi.domain.entries.anime.model.withSourceCover
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.domain.entries.manga.model.withSourceCover
import tachiyomi.domain.history.anime.interactor.GetNextEpisodes
import tachiyomi.domain.history.manga.interactor.GetNextChapters
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.domain.upcoming.service.UpcomingPreferences
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * AniTenshi Home: what to continue (anime and manga history) and the latest releases
 * of the pinned anime and manga sources.
 *
 * AniTenshi: the new Home (Angelo, 4 December 2026: proposal A with choices 1–6 A, then the search field and
 * "Seasonal anime" with choices 8–15 A): the two continue rows, the library's next 7 days, "Seasonal anime" from
 * AniList, and the latest of the pinned sources, one source at a time behind pills (only the chosen one loads).
 * The card on top and "New episodes" are gone (Angelo, 5 December 2026: choices 19–21 A): "Continue watching" puts
 * first the anime whose episode just came in, and the full list stays in the bell of the Anime library.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class HomeViewModel(
    private val getLibraryAnime: GetLibraryAnime,
    private val getLibraryManga: GetLibraryManga,
    private val getNextEpisodes: GetNextEpisodes,
    private val getNextChapters: GetNextChapters,
    private val getAnime: GetAnime,
    private val getManga: GetManga,
    private val networkToLocalAnime: NetworkToLocalAnime,
    private val networkToLocalManga: NetworkToLocalManga,
    private val animeSourceManager: AnimeSourceManager,
    private val mangaSourceManager: MangaSourceManager,
    private val sourcePreferences: SourcePreferences,
    private val uiPreferences: UiPreferences,
    // AniTenshi: the number on the calendar icon
    private val animeAirings: AnimeAirings,
    private val trackPreferences: TrackPreferences,
    // AniTenshi: the new Home
    private val getUpcomingAnime: GetUpcomingAnime,
    private val upcomingPreferences: UpcomingPreferences,
    private val aniListSeason: AniListSeason,
    // AniTenshi: the last rows of "Latest anime" / "Latest manga", for offline (choices 34–37 A)
    private val latestStore: HomeLatestStore,
    // AniTenshi: which repos and extensions there are, for the guide of a new user
    private val extensionSetup: ExtensionSetup,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    /** Bumped by [refresh] to fetch the latest releases again. */
    private val refreshTrigger = MutableStateFlow(0)

    // AniTenshi: the pinned sources, the one chosen with the pills, and the rows already loaded (until a refresh)
    private val animeSources = MutableStateFlow<List<AnimeCatalogueSource>?>(null)
    private val mangaSources = MutableStateFlow<List<CatalogueSource>?>(null)
    private val selectedAnimeSource = MutableStateFlow<Long?>(null)
    private val selectedMangaSource = MutableStateFlow<Long?>(null)
    private val loadedAnimeRows = HashMap<Long, LatestRow<Anime>>()
    private val loadedMangaRows = HashMap<Long, LatestRow<Manga>>()

    // AniTenshi: bumped by "Retry" under a row that didn't load, and when the phone comes back online (choice 37 A)
    private val retryAnime = MutableStateFlow(0)
    private val retryManga = MutableStateFlow(0)

    private var seasonRetry: Job? = null

    // AniTenshi: the library's airings, worked out once for the calendar badge and "This week"
    private val airings = animeAirings.subscribe()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), replay = 1)

    init {
        // Continue watching: library anime already started with episodes left, unless hidden by the user.
        // An anime leaves the row when everything is watched and comes back with a new episode.
        viewModelScope.launch {
            combine(
                getLibraryAnime.subscribe(),
                uiPreferences.homeHiddenContinueAnime.changes(),
            ) { library, hidden ->
                // The library has one row per category: keep one per anime
                val entries = library.distinctBy { it.id }
                // AniTenshi: the same choice as the «Continue watching» widget (ContinueSelection.kt)
                val visible = entries
                    .continueWatching(hidden, MAX_CONTINUE_ITEMS)
                    .mapTogether { it.toContinueEntry(withNext = true) }
                val hiddenEntries = entries
                    .filter { it.id.toString() in hidden }
                    .sortedBy { it.anime.title.lowercase() }
                    .map { it.toContinueEntry() }
                Triple(visible, hiddenEntries, entries.isNotEmpty())
            }
                .collectLatest { (visible, hiddenEntries, hasLibrary) ->
                    _state.update {
                        it.copy(continueAnime = visible, hiddenAnime = hiddenEntries, hasAnimeLibrary = hasLibrary)
                    }
                }
        }
        // Continue reading: the same for manga and unread chapters
        viewModelScope.launch {
            combine(
                getLibraryManga.subscribe(),
                uiPreferences.homeHiddenContinueManga.changes(),
            ) { library, hidden ->
                val entries = library.distinctBy { it.id }
                val visible = entries
                    .continueReading(hidden, MAX_CONTINUE_ITEMS)
                    .mapTogether { it.toContinueEntry(withNext = true) }
                val hiddenEntries = entries
                    .filter { it.id.toString() in hidden }
                    .sortedBy { it.manga.title.lowercase() }
                    .map { it.toContinueEntry() }
                Triple(visible, hiddenEntries, entries.isNotEmpty())
            }
                .collectLatest { (visible, hiddenEntries, hasLibrary) ->
                    _state.update {
                        it.copy(continueManga = visible, hiddenManga = hiddenEntries, hasMangaLibrary = hasLibrary)
                    }
                }
        }
        // AniTenshi: the number on the calendar icon: the library episodes airing today (AniList time), until
        // "Upcoming" is opened today
        viewModelScope.launch {
            combine(
                airings,
                trackPreferences.anitenshiCalendarSeenDay.changes(),
            ) { airings, seenDay ->
                val today = java.time.LocalDate.now()
                if (seenDay == today.toEpochDay()) {
                    0
                } else {
                    airings.count { !it.isEstimate && it.date.toJavaLocalDate() == today }
                }
            }
                .distinctUntilChanged()
                .collectLatest { count -> _state.update { it.copy(calendarBadge = count) } }
        }
        observeExtensionSetup()
        observeLatestAnime()
        observeLatestManga()
        observeWeek()
        viewModelScope.launch {
            aniListSeason.state.collectLatest { season -> _state.update { it.copy(season = season) } }
        }
        refreshSeason(force = false)
        // AniTenshi: the saved rows of the sources no longer pinned are dropped
        viewModelScope.launch {
            sourcePreferences.pinnedAnimeSources.changes().collectLatest { pinned ->
                latestStore.keepOnly(isAnime = true, sourceIds = pinned.mapNotNullTo(HashSet()) { it.toLongOrNull() })
            }
        }
        viewModelScope.launch {
            sourcePreferences.pinnedMangaSources.changes().collectLatest { pinned ->
                latestStore.keepOnly(isAnime = false, sourceIds = pinned.mapNotNullTo(HashSet()) { it.toLongOrNull() })
            }
        }
        observeBackOnline()
    }

    /**
     * AniTenshi: when the phone comes back online, what stopped for lack of network loads again by itself, once:
     * the chosen source of each latest section and "Seasonal anime" (choice 37 A). Nothing happens when nothing
     * failed, and only a new connection triggers it, so a failure can't start a loop.
     */
    private fun observeBackOnline() {
        viewModelScope.launch {
            latestStore.backOnline().collect {
                val state = _state.value
                if (state.latestAnime.selectedProblem(state.selectedAnimeSource) == LatestProblem.NO_NETWORK) {
                    retryAnime.update { it + 1 }
                }
                if (state.latestManga.selectedProblem(state.selectedMangaSource) == LatestProblem.NO_NETWORK) {
                    retryManga.update { it + 1 }
                }
                if (aniListSeason.state.value.problem == SeasonProblem.NO_NETWORK) refreshSeason(force = true)
            }
        }
    }

    private fun <T> List<LatestRow<T>>?.selectedProblem(selected: Long?): LatestProblem? =
        this?.firstOrNull { it.sourceId == selected }?.problem

    /** AniTenshi: "Retry" under "Latest anime": loads the chosen source again. */
    fun retryLatestAnime() {
        retryAnime.update { it + 1 }
    }

    /** AniTenshi: "Retry" under "Latest manga". */
    fun retryLatestManga() {
        retryManga.update { it + 1 }
    }

    fun refresh() {
        refreshTrigger.update { it + 1 }
        // AniTenshi: the refresh button also asks AniList again
        refreshSeason(force = true)
    }

    /** AniTenshi: Home is back in sight: AniList is asked again only if its lists are old or another day began. */
    fun onResume() {
        refreshSeason(force = false)
    }

    /**
     * AniTenshi: asks AniList for "Seasonal anime". When it fails and nothing is saved, it tries once more a minute
     * later, never in a burst.
     */
    fun refreshSeason(force: Boolean) {
        viewModelScope.launch {
            aniListSeason.refresh(force)
            val season = aniListSeason.state.value
            if (season.lists == null && season.problem != null && seasonRetry?.isActive != true) {
                seasonRetry = viewModelScope.launch {
                    delay(SEASON_RETRY_DELAY)
                    aniListSeason.refresh(force = false)
                }
            }
        }
    }

    /** AniTenshi: the English synopsis of an AniList title, for its panel. */
    suspend fun seasonDescription(id: Long): String? = aniListSeason.description(id)

    fun selectAnimeSource(sourceId: Long) {
        selectedAnimeSource.value = sourceId
    }

    fun selectMangaSource(sourceId: Long) {
        selectedMangaSource.value = sourceId
    }

    /**
     * AniTenshi: "This week": the next 7 days of the library, with the same data and category filter as "Upcoming":
     * AniList dates first-hand, the day guessed from the source only for anime without one.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeWeek() {
        viewModelScope.launch {
            combine(
                upcomingPreferences.animeFilterExcludedCategories.changes(),
                upcomingPreferences.animeFilterIncludedCategories.changes(),
            ) { excluded, included -> excluded to included }
                .distinctUntilChanged()
                .flatMapLatest { (excluded, included) ->
                    combine(
                        airings,
                        getUpcomingAnime.subscribe(excludedCategories = excluded, includedCategories = included),
                    ) { airings, estimated ->
                        val real = airings.filter { entry ->
                            (included.isEmpty() || entry.categories.any { it in included }) &&
                                entry.categories.none { it in excluded }
                        }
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
                        weekOf(real + guesses)
                    }
                }
                .distinctUntilChanged()
                .collectLatest { week -> _state.update { it.copy(week = week) } }
        }
    }

    private fun weekOf(entries: List<AiringEntry>): List<WeekDay> {
        val today = java.time.LocalDate.now()
        val byDay = entries.sortedBy { it.airingAt }.groupBy { it.date }
        return (0 until WEEK_DAYS).map { offset ->
            val date = today.plusDays(offset.toLong()).toKotlinLocalDate()
            val items = byDay[date].orEmpty()
            WeekDay(
                date = date,
                covers = items.distinctBy { it.anime.id }.take(WEEK_COVERS).map { it.anime.asAnimeCover() },
                count = items.size,
            )
        }
    }

    /**
     * AniTenshi: whether there are repos and extensions, for the card on top of Home ([homeTopCard]) and for "Latest
     * anime" / "Latest manga", which without an extension offer to install one (choice 30 A).
     */
    private fun observeExtensionSetup() {
        viewModelScope.launch {
            extensionSetup.hasExtension(isManga = false)
                .collectLatest { has -> _state.update { it.copy(hasAnimeSources = has) } }
        }
        viewModelScope.launch {
            extensionSetup.hasExtension(isManga = true)
                .collectLatest { has -> _state.update { it.copy(hasMangaSources = has) } }
        }
        viewModelScope.launch {
            extensionSetup.hasRepo(isManga = false)
                .collectLatest { has -> _state.update { it.copy(hasAnimeRepo = has) } }
        }
        viewModelScope.launch {
            extensionSetup.hasRepo(isManga = true)
                .collectLatest { has -> _state.update { it.copy(hasMangaRepo = has) } }
        }
    }

    /**
     * AniTenshi: the pinned anime sources, one pill each (choice 5 A): only the chosen one loads, the first one at
     * the start. A row loaded once stays until the refresh button; a row that failed loads again when chosen again.
     */
    private fun observeLatestAnime() {
        viewModelScope.launch {
            combine(
                animeSourceManager.isInitialized,
                animeSourceManager.sources,
                sourcePreferences.pinnedAnimeSources.changes(),
                sourcePreferences.disabledAnimeSources.changes(),
            ) { initialized, sources, pinned, disabled ->
                // Wait for the extensions to be loaded, or every pinned source would look missing
                if (!initialized) return@combine null
                sources
                    .filterIsInstance<AnimeCatalogueSource>()
                    .filter { it.id.toString() in pinned && it.id.toString() !in disabled }
                    .sortedBy { it.name.lowercase() }
            }
                .filterNotNull()
                .distinctUntilChanged { old, new -> old.map { it.id } == new.map { it.id } }
                .collectLatest { animeSources.value = it }
        }
        viewModelScope.launch {
            var lastRefresh = refreshTrigger.value
            combine(
                animeSources.filterNotNull(),
                selectedAnimeSource,
                refreshTrigger,
                retryAnime,
            ) { sources, selected, refresh, _ ->
                Triple(sources, sources.firstOrNull { it.id == selected } ?: sources.firstOrNull(), refresh)
            }
                .collectLatest { (sources, source, refresh) ->
                    if (refresh != lastRefresh) {
                        lastRefresh = refresh
                        loadedAnimeRows.clear()
                    }
                    _state.update { state ->
                        state.copy(
                            latestAnime = sources.map { loadedAnimeRows[it.id] ?: it.toLoadingRow() },
                            selectedAnimeSource = source?.id,
                        )
                    }
                    if (source == null || loadedAnimeRows.containsKey(source.id)) return@collectLatest
                    val row = loadAnimeRow(source)
                    if (row.problem == null) loadedAnimeRows[source.id] = row
                    _state.update { state ->
                        state.copy(
                            latestAnime = state.latestAnime?.map { if (it.sourceId == row.sourceId) row else it },
                        )
                    }
                }
        }
    }

    /** AniTenshi: the same pills for the pinned manga sources. */
    private fun observeLatestManga() {
        viewModelScope.launch {
            combine(
                mangaSourceManager.catalogueSources,
                sourcePreferences.pinnedMangaSources.changes(),
                sourcePreferences.disabledMangaSources.changes(),
            ) { sources, pinned, disabled ->
                sources
                    .filter { it.id.toString() in pinned && it.id.toString() !in disabled }
                    .sortedBy { it.name.lowercase() }
            }
                .distinctUntilChanged { old, new -> old.map { it.id } == new.map { it.id } }
                .collectLatest { mangaSources.value = it }
        }
        viewModelScope.launch {
            var lastRefresh = refreshTrigger.value
            combine(
                mangaSources.filterNotNull(),
                selectedMangaSource,
                refreshTrigger,
                retryManga,
            ) { sources, selected, refresh, _ ->
                Triple(sources, sources.firstOrNull { it.id == selected } ?: sources.firstOrNull(), refresh)
            }
                .collectLatest { (sources, source, refresh) ->
                    if (refresh != lastRefresh) {
                        lastRefresh = refresh
                        loadedMangaRows.clear()
                    }
                    _state.update { state ->
                        state.copy(
                            latestManga = sources.map { loadedMangaRows[it.id] ?: it.toLoadingRow() },
                            selectedMangaSource = source?.id,
                        )
                    }
                    if (source == null || loadedMangaRows.containsKey(source.id)) return@collectLatest
                    val row = loadMangaRow(source)
                    if (row.problem == null) loadedMangaRows[source.id] = row
                    _state.update { state ->
                        state.copy(
                            latestManga = state.latestManga?.map { if (it.sourceId == row.sourceId) row else it },
                        )
                    }
                }
        }
    }

    private suspend fun loadAnimeRow(source: AnimeCatalogueSource): LatestRow<Anime> {
        val loading = source.toLoadingRow<Anime>()
        return try {
            val page = withIOContext {
                if (source.supportsLatest) source.getLatestUpdates(1) else source.getPopularAnime(1)
            }
            latestStore.save(
                isAnime = true,
                sourceId = source.id,
                titles = page.animes.map { SavedTitle(url = it.url, title = it.title, cover = it.thumbnail_url) },
            )
            loading.copy(items = page.animes.map { it.toDomainAnime(source.id) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Home: could not load the latest anime of ${source.name}" }
            val problem = latestStore.problemOf(e)
            val saved = if (problem == LatestProblem.NO_NETWORK) latestStore.saved(true, source.id) else null
            loading.copy(
                items = saved?.titles?.map { it.toSAnime().toDomainAnime(source.id) } ?: emptyList(),
                problem = problem,
                savedAt = saved?.fetchedAt,
            )
        }
    }

    private suspend fun loadMangaRow(source: CatalogueSource): LatestRow<Manga> {
        val loading = source.toLoadingRow<Manga>()
        return try {
            val page = withIOContext {
                if (source.supportsLatest) source.getLatestUpdates(1) else source.getPopularManga(1)
            }
            latestStore.save(
                isAnime = false,
                sourceId = source.id,
                titles = page.mangas.map { SavedTitle(url = it.url, title = it.title, cover = it.thumbnail_url) },
            )
            loading.copy(items = page.mangas.map { it.toDomainManga(source.id) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Home: could not load the latest manga of ${source.name}" }
            val problem = latestStore.problemOf(e)
            val saved = if (problem == LatestProblem.NO_NETWORK) latestStore.saved(false, source.id) else null
            loading.copy(
                items = saved?.titles?.map { it.toSManga().toDomainManga(source.id) } ?: emptyList(),
                problem = problem,
                savedAt = saved?.fetchedAt,
            )
        }
    }

    private fun SavedTitle.toSAnime(): SAnime = SAnime.create().also {
        it.url = url
        it.title = title
        it.thumbnail_url = cover
    }

    private fun SavedTitle.toSManga(): SManga = SManga.create().also {
        it.url = url
        it.title = title
        it.thumbnail_url = cover
    }

    private fun <T> AnimeCatalogueSource.toLoadingRow(): LatestRow<T> = LatestRow(
        sourceId = id,
        name = name,
        language = LocaleHelper.getLocalizedDisplayName(lang),
        supportsLatest = supportsLatest,
    )

    private fun <T> CatalogueSource.toLoadingRow(): LatestRow<T> = LatestRow(
        sourceId = id,
        name = name,
        language = LocaleHelper.getLocalizedDisplayName(lang),
        supportsLatest = supportsLatest,
    )

    /** Keeps a title from a source in sync with the database (in library, cover). */
    @Composable
    fun anime(initial: Anime): State<Anime> {
        return produceState(initialValue = initial) {
            getAnime.subscribe(initial.url, initial.source)
                // Outside the library, show the cover the source lists now (Animetail #526)
                .collectLatest { value = it?.withSourceCover(initial) ?: initial }
        }
    }

    @Composable
    fun manga(initial: Manga): State<Manga> {
        return produceState(initialValue = initial) {
            getManga.subscribe(initial.url, initial.source)
                .collectLatest { value = it?.withSourceCover(initial) ?: initial }
        }
    }

    /** Saves a title from a source in the database, so its page can be opened. */
    suspend fun localAnime(anime: Anime): Anime = withIOContext { networkToLocalAnime.getLocal(anime) }

    suspend fun localManga(manga: Manga): Manga = withIOContext { networkToLocalManga.getLocal(manga) }

    /** The first episode left to watch, or null when there is nothing left. */
    suspend fun nextEpisode(animeId: Long): Episode? = withIOContext {
        getNextEpisodes.await(animeId, onlyUnseen = true).firstOrNull()
    }

    /** The first chapter left to read, or null when there is nothing left. */
    suspend fun nextChapter(mangaId: Long): Chapter? = withIOContext {
        getNextChapters.await(mangaId, onlyUnread = true).firstOrNull()
    }

    fun hideAnime(animeId: Long) {
        uiPreferences.homeHiddenContinueAnime.getAndSet { it + animeId.toString() }
    }

    fun showAnime(animeId: Long) {
        uiPreferences.homeHiddenContinueAnime.getAndSet { it - animeId.toString() }
    }

    fun hideManga(mangaId: Long) {
        uiPreferences.homeHiddenContinueManga.getAndSet { it + mangaId.toString() }
    }

    fun showManga(mangaId: Long) {
        uiPreferences.homeHiddenContinueManga.getAndSet { it - mangaId.toString() }
    }

    /**
     * AniTenshi: a few titles at a time. The next chapter of each comes from the whole list of its chapters: looked up
     * one title after the other, on a TV stick "Continue reading" came more than a second after the rest of Home.
     */
    private suspend fun <T> List<T>.mapTogether(transform: suspend (T) -> ContinueEntry): List<ContinueEntry> =
        coroutineScope {
            val slots = Semaphore(CONTINUE_LOOKUPS)
            map { async { slots.withPermit { transform(it) } } }.awaitAll()
        }

    /** [withNext]: also look up the number of the episode to watch next (only for the visible row). */
    private suspend fun LibraryAnime.toContinueEntry(withNext: Boolean = false): ContinueEntry {
        val next = if (withNext) nextEpisode(id) else null
        return ContinueEntry(
            id = id,
            title = anime.title,
            cover = anime.asAnimeCover(),
            remaining = unseenCount,
            nextNumber = next?.episodeNumber,
            progress = next?.takeIf { it.totalSeconds > 0 && it.lastSecondSeen > 0 }
                ?.let { (it.lastSecondSeen.toFloat() / it.totalSeconds).coerceIn(0f, 1f) },
        )
    }

    /** [withNext]: also look up the number of the chapter to read next (only for the visible row). */
    private suspend fun LibraryManga.toContinueEntry(withNext: Boolean = false) = ContinueEntry(
        id = id,
        title = manga.title,
        cover = manga.asMangaCover(),
        remaining = unreadCount,
        nextNumber = if (withNext) nextChapter(id)?.chapterNumber else null,
    )

    companion object {
        private const val MAX_CONTINUE_ITEMS = 30
        private const val CONTINUE_LOOKUPS = 4
        private const val WEEK_DAYS = 7
        private const val WEEK_COVERS = 2
        private val SEASON_RETRY_DELAY = 1.minutes
    }
}

@Immutable
data class HomeState(
    val continueAnime: List<ContinueEntry> = emptyList(),
    val continueManga: List<ContinueEntry> = emptyList(),
    /** Library anime the user hid from "Continue watching". */
    val hiddenAnime: List<ContinueEntry> = emptyList(),
    /** Library manga the user hid from "Continue reading". */
    val hiddenManga: List<ContinueEntry> = emptyList(),
    /** AniTenshi: the number on the calendar icon: episodes airing today, 0 once "Upcoming" was opened today. */
    val calendarBadge: Int = 0,
    /** One row per pinned anime source; null until the sources are loaded. */
    val latestAnime: List<LatestRow<Anime>>? = null,
    /** One row per pinned manga source; null until the sources are loaded. */
    val latestManga: List<LatestRow<Manga>>? = null,
    // AniTenshi: the new Home
    /** The source chosen with the pills of "Latest anime" (the only one loaded). */
    val selectedAnimeSource: Long? = null,
    val selectedMangaSource: Long? = null,
    /** Whether an anime / manga extension is installed (the local source doesn't count); null until known. */
    val hasAnimeSources: Boolean? = null,
    val hasMangaSources: Boolean? = null,
    /** Whether there is an anime / manga repo; null until known. */
    val hasAnimeRepo: Boolean? = null,
    val hasMangaRepo: Boolean? = null,
    /** Whether the library has anime / manga; null until known. */
    val hasAnimeLibrary: Boolean? = null,
    val hasMangaLibrary: Boolean? = null,
    /** The next 7 days of the library, today first; null until loaded. */
    val week: List<WeekDay>? = null,
    /** "Seasonal anime", from AniList. */
    val season: SeasonState = SeasonState(),
) {
    /** Nothing in the library at all; null until known. */
    private val isLibraryEmpty: Boolean?
        get() = when {
            hasAnimeLibrary == true || hasMangaLibrary == true -> false
            hasAnimeLibrary == null || hasMangaLibrary == null -> null
            else -> true
        }

    /** With an empty library, Home shows the guide of the first steps or a welcome card on top. */
    val topCard: HomeTopCard
        get() = homeTopCard(
            isLibraryEmpty = isLibraryEmpty,
            hasAnimeExtension = hasAnimeSources,
            hasMangaExtension = hasMangaSources,
            hasAnimeRepo = hasAnimeRepo,
            hasMangaRepo = hasMangaRepo,
        )

    /** "Latest anime" and "Latest manga" would only repeat the guide while it shows (choice 3A). */
    val showLatest: Boolean
        get() = !topCard.isGuide && topCard != HomeTopCard.Waiting
}

/** AniTenshi: a day of "This week": up to two covers and how many episodes air that day. */
@Immutable
data class WeekDay(
    val date: LocalDate,
    val covers: List<EntryCover>,
    val count: Int,
)

/**
 * The latest releases of one source. [items] is null while loading.
 *
 * AniTenshi: [problem] says why it didn't load (choice 35 A); offline, [items] are the titles saved the last time
 * and [savedAt] when they came (choice 34 A).
 */
@Immutable
data class LatestRow<T>(
    val sourceId: Long,
    val name: String,
    val language: String,
    val supportsLatest: Boolean,
    val items: List<T>? = null,
    val problem: LatestProblem? = null,
    val savedAt: Long? = null,
)

/** A library title in "Continue watching" or "Continue reading". */
@Immutable
data class ContinueEntry(
    val id: Long,
    val title: String,
    val cover: EntryCover,
    /** Episodes left to watch or chapters left to read. */
    val remaining: Long,
    /** Number of the next episode or chapter (as the source numbers it), when known. */
    val nextNumber: Double? = null,
    /** How far into the next episode the user got (0..1), when it was started. */
    val progress: Float? = null,
)
