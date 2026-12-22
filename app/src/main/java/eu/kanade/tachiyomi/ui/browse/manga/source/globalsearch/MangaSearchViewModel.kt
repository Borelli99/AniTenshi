package eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.produceState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.kanade.domain.entries.manga.model.toDomainManga
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.core.common.preference.toggle
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.source.manga.service.MangaSourceManager

abstract class MangaSearchViewModel(
    initialState: State = State(),
    sourcePreferences: SourcePreferences,
    private val sourceManager: MangaSourceManager,
    private val extensionManager: MangaExtensionManager,
    private val networkToLocalManga: NetworkToLocalManga,
    private val getManga: GetManga,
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
    private var disabledSources = sourcePreferences.disabledMangaSources.get()
    protected var pinnedSources = sourcePreferences.pinnedMangaSources.get()
        private set

    private var lastQuery: String? = null
    private var lastSourceFilter: MangaSourceFilter? = null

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

    private val sortComparator = { map: Map<CatalogueSource, MangaSearchItemResult> ->
        val hasNoResults = { source: CatalogueSource -> (map[source] as? MangaSearchItemResult.Success)?.isEmpty ?: true }
        val isNotPinned = { source: CatalogueSource -> "${source.id}" !in pinnedSources }
        compareBy<CatalogueSource>(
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
    fun getManga(initialManga: Manga): androidx.compose.runtime.State<Manga> {
        return produceState(initialValue = initialManga) {
            getManga.subscribe(initialManga.url, initialManga.source)
                .filterNotNull()
                .collectLatest { manga ->
                    value = manga
                }
        }
    }

    open suspend fun getEnabledSources(): List<CatalogueSource> {
        return sourceManager.getCatalogueSources()
            .filter { it.lang in enabledLanguages && "${it.id}" !in disabledSources }
            .sortedWith(
                compareBy(
                    { "${it.id}" !in pinnedSources },
                    { "${it.name.lowercase()} (${it.lang})" },
                ),
            )
    }

    private suspend fun getSelectedSources(): List<CatalogueSource> {
        return filterByExtension(getEnabledSources())
    }

    // AniTenshi: split from getSelectedSources, to count the sources behind the filter pills too
    private suspend fun filterByExtension(enabledSources: List<CatalogueSource>): List<CatalogueSource> {
        val filter = extensionFilter
        if (filter.isNullOrEmpty()) {
            return enabledSources
        }

        return extensionManager.getLoadedExtensions()
            .filter { it.pkgName == filter }
            .flatMap { it.sources }
            .filterIsInstance<CatalogueSource>()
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
        disabledSources = preferences.disabledMangaSources.get()
        pinnedSources = preferences.pinnedMangaSources.get()
    }

    protected suspend fun countSources(enabledSources: List<CatalogueSource>) {
        val sources = filterByExtension(enabledSources)
        val pinnedCount = sources.count { "${it.id}" in pinnedSources }
        state.update { currentState ->
            currentState.copy(
                allSourceCount = sources.size,
                pinnedSourceCount = pinnedCount,
                sourceFilter = if (extensionFilter != null || pinnedCount == 0) {
                    MangaSourceFilter.All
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
                sourceManager.catalogueSources,
                preferences.enabledLanguages.changes(),
                preferences.disabledMangaSources.changes(),
            ) { _, _, _ -> }
                .collectLatest {
                    if (state.value.allSourceCount == 0) searchAgain()
                }
        }
    }

    fun updateSearchQuery(query: String?) {
        state.update { it.copy(searchQuery = query) }
    }

    fun setSourceFilter(filter: MangaSourceFilter) {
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

        searchJob = viewModelScope.launchIO {
            val sources = getSelectedSources()

            // Reuse previous results if possible
            if (sameQuery) {
                val existingResults = state.value.items
                updateItems(
                    sources
                        .associateWith { existingResults[it] ?: MangaSearchItemResult.Loading },
                )
            } else {
                updateItems(
                    sources
                        .associateWith { MangaSearchItemResult.Loading },
                )
            }

            sources.map { source ->
                async {
                    if (state.value.items[source] !is MangaSearchItemResult.Loading) {
                        return@async
                    }
                    searchSource(source, query)
                }
            }
                .awaitAll()
        }
    }

    /** AniTenshi: searches one source again, for the "Retry" of a source that did not answer. */
    fun retrySource(source: CatalogueSource) {
        val query = lastQuery ?: return
        if (state.value.items[source] !is MangaSearchItemResult.Error) return

        updateItem(source, MangaSearchItemResult.Loading)
        retryJobs.removeAll { it.isCompleted }
        retryJobs += viewModelScope.launchIO {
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
        state.update { it.copy(items = mapOf(), searchedQuery = null) }
    }

    // AniTenshi: one source's search, taken out of search() so that retrySource can run it alone
    private suspend fun searchSource(source: CatalogueSource, query: String) {
        try {
            val filterList = try {
                source.getFilterList()
            } catch (_: LinkageError) {
                FilterList()
            } catch (_: AbstractMethodError) {
                FilterList()
            }
            val page = withContext(coroutineDispatcher) {
                source.getSearchManga(1, query, filterList)
            }

            val titles = page.mangas.map {
                networkToLocalManga.await(it.toDomainManga(source.id))
            }

            if (currentCoroutineContext().isActive) {
                // AniTenshi: hasNextPage tells "20+ results" from "20 results"
                updateItem(source, MangaSearchItemResult.Success(titles, page.hasNextPage))
            }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            if (currentCoroutineContext().isActive) {
                updateItem(source, MangaSearchItemResult.Error(e))
            }
        }
    }

    private fun updateItems(items: Map<CatalogueSource, MangaSearchItemResult>) {
        state.update {
            it.copy(
                items = items
                    .toSortedMap(sortComparator(items))
                    .toMap(),
            )
        }
    }

    private fun updateItem(source: CatalogueSource, result: MangaSearchItemResult) {
        state.update { currentState ->
            val newItems = currentState.items + (source to result)
            currentState.copy(
                items = newItems.toSortedMap(sortComparator(newItems)),
            )
        }
    }

    fun setMigrateDialog(currentId: Long, target: Manga) {
        viewModelScope.launchIO {
            val current = getManga.await(currentId) ?: return@launchIO
            state.update { it.copy(dialog = Dialog.Migrate(target, current)) }
        }
    }

    fun clearDialog() {
        state.update { it.copy(dialog = null) }
    }

    @Immutable
    data class State(
        val fromSourceId: Long? = null,
        val searchQuery: String? = null,
        val sourceFilter: MangaSourceFilter = MangaSourceFilter.PinnedOnly,
        val onlyShowHasResults: Boolean = false,
        val items: Map<CatalogueSource, MangaSearchItemResult> = mapOf(),
        val dialog: Dialog? = null,
        // AniTenshi: the query of the last search, for "No results for …"; null before the first one
        val searchedQuery: String? = null,
        // AniTenshi: how many sources the filter pills stand for; null until they are counted
        val allSourceCount: Int? = null,
        val pinnedSourceCount: Int = 0,
    ) {
        val progress: Int = items.count { it.value !is MangaSearchItemResult.Loading }
        val total: Int = items.size
        val filteredItems = items.filter { (_, result) -> result.isVisible(onlyShowHasResults) }
    }

    sealed interface Dialog {
        data class Migrate(val target: Manga, val current: Manga) : Dialog
    }
}

enum class MangaSourceFilter {
    All,
    PinnedOnly,
}

sealed interface MangaSearchItemResult {
    data object Loading : MangaSearchItemResult

    data class Error(
        val throwable: Throwable,
    ) : MangaSearchItemResult

    data class Success(
        val result: List<Manga>,
        // AniTenshi: the source has more than this first page
        val hasNextPage: Boolean = false,
    ) : MangaSearchItemResult {
        val isEmpty: Boolean
            get() = result.isEmpty()
    }

    fun isVisible(onlyShowHasResults: Boolean): Boolean {
        return !onlyShowHasResults || (this is Success && !this.isEmpty)
    }
}
