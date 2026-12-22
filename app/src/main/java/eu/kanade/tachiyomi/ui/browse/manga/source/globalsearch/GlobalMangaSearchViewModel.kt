package eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch

import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.source.CatalogueSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.source.manga.service.MangaSourceManager

@AssistedInject
class GlobalMangaSearchViewModel(
    @Assisted initialQuery: String,
    @Assisted initialExtensionFilter: String?,
    sourcePreferences: SourcePreferences,
    sourceManager: MangaSourceManager,
    extensionManager: MangaExtensionManager,
    networkToLocalManga: NetworkToLocalManga,
    getManga: GetManga,
    preferences: SourcePreferences,
) : MangaSearchViewModel(
    initialState = State(searchQuery = initialQuery),
    sourcePreferences = sourcePreferences,
    sourceManager = sourceManager,
    extensionManager = extensionManager,
    networkToLocalManga = networkToLocalManga,
    getManga = getManga,
    preferences = preferences,
) {

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(initialQuery: String, initialExtensionFilter: String?): GlobalMangaSearchViewModel
    }

    init {
        extensionFilter = initialExtensionFilter
        viewModelScope.launch {
            // AniTenshi: counts the sources for the filter pills and picks the filter to start from ("All" with an
            // extension filter, as before, or with no source pinned); then the search, as before. The counts and
            // the search start on the main thread one after the other, so the page never shows "Start" in between.
            val sources = withContext(Dispatchers.IO) { allEnabledSources() }
            countSources(sources)
            if (initialQuery.isNotBlank() || !initialExtensionFilter.isNullOrBlank()) {
                search()
            }
        }
        whenSourcesAppear {
            readSourcePreferences()
            val sources = withContext(Dispatchers.IO) { allEnabledSources() }
            countSources(sources)
            if (state.value.allSourceCount == 0) return@whenSourcesAppear
            clearSearch()
            search()
        }
    }

    override suspend fun getEnabledSources(): List<CatalogueSource> {
        return allEnabledSources()
            .filter { state.value.sourceFilter != MangaSourceFilter.PinnedOnly || "${it.id}" in pinnedSources }
    }

    // AniTenshi: every enabled source, whatever the filter
    private suspend fun allEnabledSources(): List<CatalogueSource> {
        return super.getEnabledSources()
    }
}
