package eu.kanade.tachiyomi.ui.storage.anime

import android.content.Context
import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.tachiyomi.data.download.DownloadedFolder
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadProvider
import eu.kanade.tachiyomi.ui.storage.DownloadedItem
import eu.kanade.tachiyomi.ui.storage.DownloadedTitle
import eu.kanade.tachiyomi.ui.storage.DownloadedViewModel
import tachiyomi.data.entries.anime.AnimeMapper.mapAnime
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.anime.interactor.GetVisibleAnimeCategories
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.asAnimeCover
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.storage.service.StorageManager

/** AniTenshi: the anime tab of the "Downloaded" page. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class AnimeDownloadedViewModel(
    context: Context,
    private val downloadCache: AnimeDownloadCache,
    private val downloadProvider: AnimeDownloadProvider,
    private val downloadManager: AnimeDownloadManager,
    private val sourceManager: AnimeSourceManager,
    private val getEpisodesByAnimeId: GetEpisodesByAnimeId,
    private val animeHandler: AnimeDatabaseHandler,
    getLibraryAnime: GetLibraryAnime,
    getCategories: GetAnimeCategories,
    getVisibleCategories: GetVisibleAnimeCategories,
    downloadPreferences: DownloadPreferences,
    libraryPreferences: LibraryPreferences,
    storageManager: StorageManager,
) : DownloadedViewModel<LibraryAnime>(
    context = context,
    downloadPreferences = downloadPreferences,
    libraryPreferences = libraryPreferences,
    storageManager = storageManager,
    categoryPreference = downloadPreferences.anitenshiDownloadedAnimeCategory,
) {

    /** What was found last time, to delete by id. */
    @Volatile
    private var animes: Map<Long, Anime> = emptyMap()

    @Volatile
    private var episodes: Map<Long, Episode> = emptyMap()

    init {
        start(
            cacheChanges = downloadCache.changes,
            library = getLibraryAnime.subscribe(),
            categories = { hideHidden ->
                if (hideHidden) getVisibleCategories.subscribe() else getCategories.subscribe()
            },
        )
    }

    override suspend fun load(library: List<LibraryAnime>): List<Found> {
        val folders = downloadCache.getDownloadedFolders()
        val categoryIds = library.groupBy({ it.id }, { it.category })

        val matched = LinkedHashMap<Long, Pair<Anime, DownloadedFolder>>()
        fun match(anime: Anime) {
            if (anime.id in matched) return
            val folder = folders[anime.source]?.get(downloadProvider.getAnimeDirName(anime.title)) ?: return
            matched[anime.id] = anime to folder
        }
        library.forEach { match(it.anime) }
        // Downloads of anime that aren't in the library anymore: only then look through the whole database
        val allFolders = folders.values.flatMapTo(HashSet()) { it.values }
        if (matched.values.mapTo(HashSet()) { it.second }.size < allFolders.size) {
            animeHandler.awaitList { animesQueries.getAllAnime(::mapAnime) }
                .filter { it.source in folders }
                .forEach(::match)
        }

        val foundEpisodes = HashMap<Long, Episode>()
        val found = matched.values.mapNotNull { (anime, folder) ->
            val fileNames = HashMap<Long, String>()
            val items = getEpisodesByAnimeId.await(anime.id).mapNotNull { episode ->
                val fileName = downloadProvider.getValidEpisodeDirNames(episode.name, episode.scanlator, episode.url)
                    .firstOrNull { it in folder.itemNames }
                    ?: return@mapNotNull null
                fileNames[episode.id] = fileName
                foundEpisodes[episode.id] = episode
                DownloadedItem(
                    id = episode.id,
                    titleId = anime.id,
                    number = if (episode.isRecognizedNumber) episode.episodeNumber else -1.0,
                    name = episode.name,
                    done = episode.seen,
                    position = episode.lastSecondSeen,
                )
            }
            if (items.isEmpty()) return@mapNotNull null
            Found(
                title = DownloadedTitle(
                    id = anime.id,
                    title = anime.title,
                    cover = anime.asAnimeCover(),
                    inLibrary = anime.id in categoryIds,
                    categoryIds = categoryIds[anime.id].orEmpty().toSet(),
                    items = items.sortedWith(compareBy<DownloadedItem> { it.number < 0 }.thenBy { it.number }),
                ),
                folder = folder,
                fileNames = fileNames,
            )
        }
        animes = matched.mapValues { it.value.first }
        episodes = foundEpisodes
        return found
    }

    override suspend fun deleteItems(itemIds: Collection<Long>) {
        itemIds.mapNotNull { episodes[it] }
            .groupBy { it.animeId }
            .forEach { (animeId, episodes) ->
                val anime = animes[animeId] ?: return@forEach
                downloadManager.deleteEpisodes(
                    episodes = episodes,
                    anime = anime,
                    source = sourceManager.getOrStub(anime.source),
                    applyDeleteSettings = false,
                )
            }
    }

    override suspend fun deleteTitle(titleId: Long) {
        val anime = animes[titleId] ?: return
        downloadManager.deleteAnime(anime, sourceManager.getOrStub(anime.source))
    }
}
