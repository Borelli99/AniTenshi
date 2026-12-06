package eu.kanade.tachiyomi.ui.storage.manga

import android.content.Context
import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.tachiyomi.data.download.DownloadedFolder
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadCache
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadProvider
import eu.kanade.tachiyomi.ui.storage.DownloadedItem
import eu.kanade.tachiyomi.ui.storage.DownloadedTitle
import eu.kanade.tachiyomi.ui.storage.DownloadedViewModel
import tachiyomi.data.entries.manga.MangaMapper.mapManga
import tachiyomi.data.handlers.manga.MangaDatabaseHandler
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.manga.interactor.GetVisibleMangaCategories
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.domain.storage.service.StorageManager

/** AniTenshi: the manga tab of the "Downloaded" page. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class MangaDownloadedViewModel(
    context: Context,
    private val downloadCache: MangaDownloadCache,
    private val downloadProvider: MangaDownloadProvider,
    private val downloadManager: MangaDownloadManager,
    private val sourceManager: MangaSourceManager,
    private val getChaptersByMangaId: GetChaptersByMangaId,
    private val mangaHandler: MangaDatabaseHandler,
    getLibraryManga: GetLibraryManga,
    getCategories: GetMangaCategories,
    getVisibleCategories: GetVisibleMangaCategories,
    downloadPreferences: DownloadPreferences,
    libraryPreferences: LibraryPreferences,
    storageManager: StorageManager,
) : DownloadedViewModel<LibraryManga>(
    context = context,
    downloadPreferences = downloadPreferences,
    libraryPreferences = libraryPreferences,
    storageManager = storageManager,
    categoryPreference = downloadPreferences.anitenshiDownloadedMangaCategory,
) {

    /** What was found last time, to delete by id. */
    @Volatile
    private var mangas: Map<Long, Manga> = emptyMap()

    @Volatile
    private var chapters: Map<Long, Chapter> = emptyMap()

    init {
        start(
            cacheChanges = downloadCache.changes,
            library = getLibraryManga.subscribe(),
            categories = { hideHidden ->
                if (hideHidden) getVisibleCategories.subscribe() else getCategories.subscribe()
            },
        )
    }

    override suspend fun load(library: List<LibraryManga>): List<Found> {
        val folders = downloadCache.getDownloadedFolders()
        val categoryIds = library.groupBy({ it.id }, { it.category })

        val matched = LinkedHashMap<Long, Pair<Manga, DownloadedFolder>>()
        fun match(manga: Manga) {
            if (manga.id in matched) return
            val folder = folders[manga.source]?.get(downloadProvider.getMangaDirName(manga.title)) ?: return
            matched[manga.id] = manga to folder
        }
        library.forEach { match(it.manga) }
        // Downloads of manga that aren't in the library anymore: only then look through the whole database
        val allFolders = folders.values.flatMapTo(HashSet()) { it.values }
        if (matched.values.mapTo(HashSet()) { it.second }.size < allFolders.size) {
            mangaHandler.awaitList { mangaQueries.getAllManga(::mapManga) }
                .filter { it.source in folders }
                .forEach(::match)
        }

        val foundChapters = HashMap<Long, Chapter>()
        val found = matched.values.mapNotNull { (manga, folder) ->
            val fileNames = HashMap<Long, String>()
            val items = getChaptersByMangaId.await(manga.id).mapNotNull { chapter ->
                val fileName = downloadProvider.getValidChapterDirNames(chapter.name, chapter.scanlator, chapter.url)
                    .firstOrNull { it in folder.itemNames }
                    ?: return@mapNotNull null
                fileNames[chapter.id] = fileName
                foundChapters[chapter.id] = chapter
                DownloadedItem(
                    id = chapter.id,
                    titleId = manga.id,
                    number = if (chapter.isRecognizedNumber) chapter.chapterNumber else -1.0,
                    name = chapter.name,
                    done = chapter.read,
                    // The page the reader stopped at, counted from 1
                    position = if (chapter.lastPageRead > 0L) chapter.lastPageRead + 1 else 0L,
                )
            }
            if (items.isEmpty()) return@mapNotNull null
            Found(
                title = DownloadedTitle(
                    id = manga.id,
                    title = manga.title,
                    cover = manga.asMangaCover(),
                    inLibrary = manga.id in categoryIds,
                    categoryIds = categoryIds[manga.id].orEmpty().toSet(),
                    items = items.sortedWith(compareBy<DownloadedItem> { it.number < 0 }.thenBy { it.number }),
                ),
                folder = folder,
                fileNames = fileNames,
            )
        }
        mangas = matched.mapValues { it.value.first }
        chapters = foundChapters
        return found
    }

    override suspend fun deleteItems(itemIds: Collection<Long>) {
        itemIds.mapNotNull { chapters[it] }
            .groupBy { it.mangaId }
            .forEach { (mangaId, chapters) ->
                val manga = mangas[mangaId] ?: return@forEach
                downloadManager.deleteChapters(
                    chapters = chapters,
                    manga = manga,
                    source = sourceManager.getOrStub(manga.source),
                    applyDeleteSettings = false,
                )
            }
    }

    override suspend fun deleteTitle(titleId: Long) {
        val manga = mangas[titleId] ?: return
        downloadManager.deleteManga(manga, sourceManager.getOrStub(manga.source))
    }
}
