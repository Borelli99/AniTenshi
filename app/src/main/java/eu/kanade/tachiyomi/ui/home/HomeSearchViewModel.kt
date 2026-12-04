package eu.kanade.tachiyomi.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryItem
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import mihon.domain.library.model.search.QueryNode
import mihon.feature.library.matches
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.source.local.entries.anime.isLocal
import tachiyomi.source.local.entries.manga.isLocal
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * AniTenshi: the "Search" page that the field of Home opens (Angelo, 4 December 2026: choice 8 A): Anime or Manga on
 * top, then the matching titles of the whole library (no filter, no category) and below them the extensions, as the
 * libraries' lens does. This holds the text, the choice and the library's matches; the extensions are searched by
 * the lens' own view models (LibraryAnimeSearchViewModel, LibraryMangaSearchViewModel).
 */
@OptIn(FlowPreview::class)
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class HomeSearchViewModel(
    getLibraryAnime: GetLibraryAnime,
    getLibraryManga: GetLibraryManga,
    private val animeSourceManager: AnimeSourceManager,
    private val mangaSourceManager: MangaSourceManager,
    private val animeDownloadManager: AnimeDownloadManager,
    private val mangaDownloadManager: MangaDownloadManager,
    private val uiPreferences: UiPreferences,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _isManga = MutableStateFlow(uiPreferences.homeSearchManga.get())
    val isManga: StateFlow<Boolean> = _isManga.asStateFlow()

    private var started = false

    /** The library anime whose title (or other field, as in the lens) matches the text; empty without a text. */
    val animeItems: StateFlow<List<AnimeLibraryItem>> = combine(
        _query.debounce(LIBRARY_DEBOUNCE),
        getLibraryAnime.subscribe(),
    ) { query, library ->
        if (query.isBlank()) return@combine emptyList()
        val node = QueryNode.from(query)
        library.distinctBy { it.id }
            .map { libraryAnime ->
                val anime = libraryAnime.anime
                val source = animeSourceManager.getOrStub(anime.source)
                AnimeLibraryItem(
                    libraryAnime = libraryAnime,
                    downloadCount = animeDownloadManager.getDownloadCount(anime),
                    unseenCount = libraryAnime.unseenCount,
                    isLocal = anime.isLocal(),
                    sourceName = source.name.lowercase(),
                    sourceLanguage = source.lang,
                    badges = AnimeLibraryItem.Badges(
                        downloadCount = 0,
                        unseenCount = 0L,
                        isLocal = false,
                        sourceLanguage = "",
                    ),
                )
            }
            .filter { node.matches(it) }
            .sortedBy { it.anime.title.lowercase() }
    }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), emptyList())

    val mangaItems: StateFlow<List<MangaLibraryItem>> = combine(
        _query.debounce(LIBRARY_DEBOUNCE),
        getLibraryManga.subscribe(),
    ) { query, library ->
        if (query.isBlank()) return@combine emptyList()
        val node = QueryNode.from(query)
        library.distinctBy { it.id }
            .map { libraryManga ->
                val manga = libraryManga.manga
                val source = mangaSourceManager.getOrStub(manga.source)
                MangaLibraryItem(
                    libraryManga = libraryManga,
                    downloadCount = mangaDownloadManager.getDownloadCount(manga),
                    unreadCount = libraryManga.unreadCount,
                    isLocal = manga.isLocal(),
                    sourceName = source.name.lowercase(),
                    sourceLanguage = source.lang,
                    badges = MangaLibraryItem.Badges(
                        downloadCount = 0,
                        unreadCount = 0L,
                        isLocal = false,
                        sourceLanguage = "",
                    ),
                )
            }
            .filter { node.matches(it) }
            .sortedBy { it.manga.title.lowercase() }
    }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), emptyList())

    /** The text and the choice the page opens with, once (not again when coming back from a title). */
    fun start(query: String, manga: Boolean?) {
        if (started) return
        started = true
        _query.value = query
        if (manga != null) _isManga.value = manga
    }

    fun setQuery(query: String) {
        _query.value = query
    }

    /** Anime or Manga: the text stays and the search starts again on the other kind; the choice is remembered. */
    fun setManga(manga: Boolean) {
        _isManga.value = manga
        uiPreferences.homeSearchManga.set(manga)
    }

    companion object {
        // The library is filtered at every letter, without waiting as long as the extensions do
        private val LIBRARY_DEBOUNCE = 150.milliseconds
    }
}
