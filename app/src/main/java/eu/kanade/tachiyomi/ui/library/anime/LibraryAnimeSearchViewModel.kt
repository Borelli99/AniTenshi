package eu.kanade.tachiyomi.ui.library.anime

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.ui.browse.anime.source.globalsearch.AnimeSearchViewModel
import eu.kanade.tachiyomi.ui.browse.anime.source.globalsearch.AnimeSourceFilter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.source.anime.service.AnimeSourceManager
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
class LibraryAnimeSearchViewModel(
    sourcePreferences: SourcePreferences,
    private val sourceManager: AnimeSourceManager,
    extensionManager: AnimeExtensionManager,
    networkToLocalAnime: NetworkToLocalAnime,
    getAnime: GetAnime,
    preferences: SourcePreferences,
) : AnimeSearchViewModel(
    sourcePreferences = sourcePreferences,
    sourceManager = sourceManager,
    extensionManager = extensionManager,
    networkToLocalAnime = networkToLocalAnime,
    getAnime = getAnime,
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
        // The anime extensions load after the app starts; until then there would be no source to count
        sourceManager.isInitialized.first { it }
        readSourcePreferences()
        countSources(super.getEnabledSources())
    }

    override fun getEnabledSources(): List<AnimeSource> {
        return super.getEnabledSources()
            .filter { state.value.sourceFilter != AnimeSourceFilter.PinnedOnly || "${it.id}" in pinnedSources }
    }

    companion object {
        /** Shorter texts are searched only with the search key or the row. */
        const val AUTO_SEARCH_MIN_LENGTH = 2
        private val AUTO_SEARCH_DELAY = 1.seconds
    }
}
