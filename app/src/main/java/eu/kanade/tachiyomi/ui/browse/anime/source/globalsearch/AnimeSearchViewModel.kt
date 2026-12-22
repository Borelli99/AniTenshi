package eu.kanade.tachiyomi.ui.browse.anime.source.globalsearch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.produceState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.mutate
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.core.common.preference.toggle
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.source.anime.service.AnimeSourceManager

abstract class AnimeSearchViewModel(
    initialState: State = State(),
    sourcePreferences: SourcePreferences,
    private val sourceManager: AnimeSourceManager,
    private val extensionManager: AnimeExtensionManager,
    private val networkToLocalAnime: NetworkToLocalAnime,
    private val getAnime: GetAnime,
    private val preferences: SourcePreferences,
) : ViewModel() {

    val state: StateFlow<State>
        field = MutableStateFlow<State>(initialState)

    // Subclasses can't touch the backing field (Kotlin forbids a visibility modifier on one),
    // so state writes from them go through here.
    protected fun updateState(function: (State) -> State) {
        state.update(function)
    }

    private val coroutineDispatcher = Dispatchers.IO.limitedParallelism(5)
    private var searchJob: Job? = null

    // AniTenshi: the sources searched again on their own; a new search stops them
    private val retryJobs = mutableListOf<Job>()

    // AniTenshi: read again before each count and search (readSourcePreferences), for the search of the library,
    // which lives as long as the library does
    private var enabledLanguages = sourcePreferences.enabledLanguages.get()
    private var disabledSources = sourcePreferences.disabledAnimeSources.get()
    protected var pinnedSources = sourcePreferences.pinnedAnimeSources.get()
        private set

    private var lastQuery: String? = null
    private var lastSourceFilter: AnimeSourceFilter? = null

    protected var extensionFilter: String? = null

    /** AniTenshi: the ids of the pinned sources, for the screen to mark them. */
    val pinnedSourceIds: Set<String>
        get() = pinnedSources

    /**
     * AniTenshi: the pinned sources come first even when they have no results. The global search lists the sources
     * with results first; the migration, whose sources were chosen beforehand, the pinned ones.
     */
    protected open val pinnedFirst: Boolean
        get() = false

    private val sortComparator = { map: Map<AnimeSource, AnimeSearchItemResult> ->
        val hasNoResults = { source: AnimeSource -> (map[source] as? AnimeSearchItemResult.Success)?.isEmpty ?: true }
        val isNotPinned = { source: AnimeSource -> "${source.id}" !in pinnedSources }
        compareBy<AnimeSource>(
            { if (pinnedFirst) isNotPinned(it) else hasNoResults(it) },
            { if (pinnedFirst) hasNoResults(it) else isNotPinned(it) },
            { "${it.name.lowercase()} (${it.lang})" },
        )
    }

    init {
        viewModelScope.launch {
            preferences.globalSearchFilterState.changes().collectLatest { onlyShowHasResults ->
                state.update { it.copy(onlyShowHasResults = onlyShowHasResults) }
            }
        }
    }

    @Composable
    fun getAnime(initialAnime: Anime): androidx.compose.runtime.State<Anime> {
        return produceState(initialValue = initialAnime) {
            getAnime.subscribe(initialAnime.url, initialAnime.source)
                .filterNotNull()
                .collectLatest { anime ->
                    value = anime
                }
        }
    }

    open fun getEnabledSources(): List<AnimeSource> {
        return sourceManager.getAll()
            .filter { it.lang in enabledLanguages && "${it.id}" !in disabledSources }
            .sortedWith(
                compareBy(
                    { "${it.id}" !in pinnedSources },
                    { "${it.name.lowercase()} (${it.lang})" },
                ),
            )
    }

    private suspend fun getSelectedSources(): List<AnimeSource> {
        return filterByExtension(getEnabledSources())
    }

    // AniTenshi: split from getSelectedSources, to count the sources behind the filter pills too
    private suspend fun filterByExtension(enabledSources: List<AnimeSource>): List<AnimeSource> {
        val filter = extensionFilter
        if (filter.isNullOrEmpty()) {
            return enabledSources
        }

        return extensionManager.getLoadedExtensions()
            .filter { it.pkgName == filter }
            .flatMap { it.sources }
            .filter { it in enabledSources }
    }

    /**
     * AniTenshi: counts the sources behind the filter pills, the extension filter included: all those a search can
     * go through, and the pinned ones among them. A search starts from "Pinned" only when one of them is pinned and
     * no extension filter is set: with none pinned, it searched nothing and the page stayed empty.
     */
    // AniTenshi: languages, sources turned off and pinned ones as they are now
    protected fun readSourcePreferences() {
        enabledLanguages = preferences.enabledLanguages.get()
        disabledSources = preferences.disabledAnimeSources.get()
        pinnedSources = preferences.pinnedAnimeSources.get()
    }

    protected suspend fun countSources(enabledSources: List<AnimeSource>) {
        val sources = filterByExtension(enabledSources)
        val pinnedCount = sources.count { "${it.id}" in pinnedSources }
        state.update { currentState ->
            currentState.copy(
                allSourceCount = sources.size,
                pinnedSourceCount = pinnedCount,
                sourceFilter = if (extensionFilter != null || pinnedCount == 0) {
                    AnimeSourceFilter.All
                } else {
                    currentState.sourceFilter
                },
            )
        }
    }

    /**
     * AniTenshi: with no source to search, the page offers to add a repo, install an extension or turn on a source.
     * Once there is a source, [searchAgain] runs: back on the page, the search goes on by itself instead of still
     * saying that there is nothing to search.
     */
    protected fun whenSourcesAppear(searchAgain: suspend () -> Unit) {
        viewModelScope.launch {
            combine(
                sourceManager.sources,
                preferences.enabledLanguages.changes(),
                preferences.disabledAnimeSources.changes(),
            ) { _, _, _ -> }
                .collectLatest {
                    if (state.value.allSourceCount == 0) searchAgain()
                }
        }
    }

    fun updateSearchQuery(query: String?) {
        state.update { it.copy(searchQuery = query) }
    }

    fun setSourceFilter(filter: AnimeSourceFilter) {
        state.update { it.copy(sourceFilter = filter) }
        search()
    }

    fun toggleFilterResults() {
        preferences.globalSearchFilterState.toggle()
    }

    fun search() {
        val query = state.value.searchQuery
        val sourceFilter = state.value.sourceFilter

        if (query.isNullOrBlank()) return
        val sameQuery = this.lastQuery == query
        if (sameQuery && this.lastSourceFilter == sourceFilter) return

        this.lastQuery = query
        this.lastSourceFilter = sourceFilter
        readSourcePreferences()
        state.update { it.copy(searchedQuery = query) }

        searchJob?.cancel()
        retryJobs.forEach { it.cancel() }
        retryJobs.clear()

        searchJob = viewModelScope.launch {
            val sources = getSelectedSources()

            // Reuse previous results if possible
            if (sameQuery) {
                val existingResults = state.value.items
                updateItems(
                    sources
                        .associateWith { existingResults[it] ?: AnimeSearchItemResult.Loading }
                        .toPersistentMap(),
                )
            } else {
                updateItems(
                    sources
                        .associateWith { AnimeSearchItemResult.Loading }
                        .toPersistentMap(),
                )
            }
            sources.map { source ->
                async {
                    if (state.value.items[source] !is AnimeSearchItemResult.Loading) {
                        return@async
                    }
                    searchSource(source, query)
                }
            }
                .awaitAll()
        }
    }

    /** AniTenshi: searches one source again, for the "Retry" of a source that did not answer. */
    fun retrySource(source: AnimeSource) {
        val query = lastQuery ?: return
        if (state.value.items[source] !is AnimeSearchItemResult.Error) return

        updateItem(source, AnimeSearchItemResult.Loading)
        retryJobs.removeAll { it.isCompleted }
        retryJobs += viewModelScope.launch {
            searchSource(source, query)
        }
    }

    /**
     * AniTenshi: stops the search and forgets it, so that the same text can be searched again: the search of the
     * library follows the text typed there.
     */
    fun clearSearch() {
        searchJob?.cancel()
        retryJobs.forEach { it.cancel() }
        retryJobs.clear()
        lastQuery = null
        lastSourceFilter = null
        state.update { it.copy(items = persistentMapOf(), searchedQuery = null) }
    }

    // AniTenshi: one source's search, taken out of search() so that retrySource can run it alone
    private suspend fun searchSource(source: AnimeSource, query: String) {
        try {
            val filterList = try {
                source.getFilterList()
            } catch (_: LinkageError) {
                AnimeFilterList()
            } catch (_: AbstractMethodError) {
                AnimeFilterList()
            }
            val page = withContext(coroutineDispatcher) {
                source.getSearchAnime(1, query, filterList)
            }

            val titles = page.animes.map {
                networkToLocalAnime.await(it.toDomainAnime(source.id))
            }

            if (currentCoroutineContext().isActive) {
                // AniTenshi: hasNextPage tells "20+ results" from "20 results"
                updateItem(source, AnimeSearchItemResult.Success(titles, page.hasNextPage))
            }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            if (currentCoroutineContext().isActive) {
                updateItem(source, AnimeSearchItemResult.Error(e))
            }
        }
    }

    private fun updateItems(items: PersistentMap<AnimeSource, AnimeSearchItemResult>) {
        state.update {
            it.copy(
                items = items
                    .toSortedMap(sortComparator(items))
                    .toPersistentMap(),
            )
        }
    }

    private fun updateItem(source: AnimeSource, result: AnimeSearchItemResult) {
        state.update { currentState ->
            val newItems = currentState.items.mutate {
                it[source] = result
            }
            currentState.copy(
                items = newItems.toSortedMap(sortComparator(newItems)).toPersistentMap(),
            )
        }
    }

    @Immutable
    data class State(
        val fromSourceId: Long? = null,
        val searchQuery: String? = null,
        val sourceFilter: AnimeSourceFilter = AnimeSourceFilter.PinnedOnly,
        val onlyShowHasResults: Boolean = false,
        val items: PersistentMap<AnimeSource, AnimeSearchItemResult> = persistentMapOf(),
        // AniTenshi: the query of the last search, for "No results for …"; null before the first one
        val searchedQuery: String? = null,
        // AniTenshi: how many sources the filter pills stand for; null until they are counted
        val allSourceCount: Int? = null,
        val pinnedSourceCount: Int = 0,
    ) {
        val progress: Int = items.count { it.value !is AnimeSearchItemResult.Loading }
        val total: Int = items.size
        val filteredItems = items.filter { (_, result) -> result.isVisible(onlyShowHasResults) }
    }
}

enum class AnimeSourceFilter {
    All,
    PinnedOnly,
}

sealed interface AnimeSearchItemResult {
    data object Loading : AnimeSearchItemResult

    data class Error(
        val throwable: Throwable,
    ) : AnimeSearchItemResult

    data class Success(
        val result: List<Anime>,
        // AniTenshi: the source has more than this first page
        val hasNextPage: Boolean = false,
    ) : AnimeSearchItemResult {
        val isEmpty: Boolean
            get() = result.isEmpty()
    }

    fun isVisible(onlyShowHasResults: Boolean): Boolean {
        return !onlyShowHasResults || (this is Success && !this.isEmpty)
    }
}
