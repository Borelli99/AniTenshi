package eu.kanade.tachiyomi.ui.library.manga

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSearchViewModel
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSourceFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.source.manga.service.MangaSourceManager
import kotlin.time.Duration.Companion.seconds

/**
 * AniTenshi: the search in the installed extensions under the library's own results, when the library's lens is
 * used (approved by Angelo on 2 December 2026: «1. A, 2.B, 3.A»).
 *
 * It follows the text typed in the library: about a second after the typing stops it searches by itself, as the
 * search key or a tap on «Search … in your extensions» do at once. A new text stops the search under way. The pills
 * work as in the global search, so "Pinned" keeps the search to the pinned sources.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class LibraryMangaSearchViewModel(
    sourcePreferences: SourcePreferences,
    sourceManager: MangaSourceManager,
    extensionManager: MangaExtensionManager,
    networkToLocalManga: NetworkToLocalManga,
    getManga: GetManga,
    preferences: SourcePreferences,
) : MangaSearchViewModel(
    sourcePreferences = sourcePreferences,
    sourceManager = sourceManager,
    extensionManager = extensionManager,
    networkToLocalManga = networkToLocalManga,
    getManga = getManga,
    preferences = preferences,
) {

    // The text of the library this search stands for; null when the library isn't searching
    private var libraryQuery: String? = null
    private var startJob: Job? = null

    init {
        whenSourcesAppear {
            val query = libraryQuery
            if (query.isNullOrBlank()) return@whenSourcesAppear
            countSources()
            if (state.value.allSourceCount == 0) return@whenSourcesAppear
            if (query.trim().length < AUTO_SEARCH_MIN_LENGTH) return@whenSourcesAppear
            clearSearch()
            search()
        }
    }

    /** Follows the text typed in the library's lens, or set from elsewhere (a genre tapped on an entry). */
    fun onLibraryQueryChange(query: String?) {
        // Back from an entry the library tells the same text again: the results stay
        if (query == libraryQuery) return
        libraryQuery = query
        startJob?.cancel()
        clearSearch()
        updateSearchQuery(query)

        if (query.isNullOrBlank()) return
        startJob = viewModelScope.launch {
            // The pills show how many sources they search before anything is searched
            countSources()
            if (query.trim().length < AUTO_SEARCH_MIN_LENGTH) return@launch
            delay(AUTO_SEARCH_DELAY)
            search()
        }
    }

    /** The search key of the keyboard or the row «Search … in your extensions»: at once. */
    fun searchNow() {
        if (libraryQuery.isNullOrBlank()) return
        startJob?.cancel()
        startJob = viewModelScope.launch {
            countSources()
            search()
        }
    }

    private suspend fun countSources() {
        readSourcePreferences()
        // The manga sources are waited for by the source manager itself
        val sources = withContext(Dispatchers.IO) { allEnabledSources() }
        countSources(sources)
    }

    // Every enabled source, whatever the pill
    private suspend fun allEnabledSources(): List<CatalogueSource> {
        return super.getEnabledSources()
    }

    override suspend fun getEnabledSources(): List<CatalogueSource> {
        return super.getEnabledSources()
            .filter { state.value.sourceFilter != MangaSourceFilter.PinnedOnly || "${it.id}" in pinnedSources }
    }

    companion object {
        /** Shorter texts are searched only with the search key or the row. */
        const val AUTO_SEARCH_MIN_LENGTH = 2
        private val AUTO_SEARCH_DELAY = 1.seconds
    }
}
