package eu.kanade.domain.items.chapter.interactor

import dev.zacsweers.metro.Inject
import eu.kanade.domain.entries.manga.interactor.GetExcludedScanlators
import eu.kanade.domain.entries.manga.interactor.UpdateManga
import eu.kanade.domain.entries.manga.model.toSManga
import eu.kanade.domain.items.chapter.model.copyFromSChapter
import eu.kanade.domain.items.chapter.model.toSChapter
import eu.kanade.domain.items.sanitizedSourceDate
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadProvider
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import tachiyomi.data.items.chapter.ChapterSanitizer
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.history.manga.model.MangaHistory
import tachiyomi.domain.history.manga.model.MangaHistoryUpdate
import tachiyomi.domain.history.manga.repository.MangaHistoryRepository
import tachiyomi.domain.items.chapter.interactor.ShouldUpdateDbChapter
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.model.ChapterRemoteUpdate
import tachiyomi.domain.items.chapter.model.ChapterUpdate
import tachiyomi.domain.items.chapter.model.NoChaptersException
import tachiyomi.domain.items.chapter.repository.ChapterRepository
import tachiyomi.domain.items.chapter.service.ChapterRecognition
import tachiyomi.domain.items.movedAddresses
import tachiyomi.domain.items.toAddress
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.source.local.entries.manga.isLocal
import java.lang.Long.max
import java.util.Date
import java.util.TreeSet
import kotlin.time.Clock

@Inject
class SyncChaptersWithSource(
    private val downloadManager: MangaDownloadManager,
    private val downloadProvider: MangaDownloadProvider,
    private val chapterRepository: ChapterRepository,
    private val shouldUpdateDbChapter: ShouldUpdateDbChapter,
    private val updateManga: UpdateManga,
    private val getExcludedScanlators: GetExcludedScanlators,
    private val libraryPreferences: LibraryPreferences,
    private val historyRepository: MangaHistoryRepository,
) {

    /**
     * Method to synchronize db chapters with source ones
     *
     * @param rawSourceChapters the chapters from the source.
     * @param manga the manga the chapters belong to.
     * @param source the source the manga belongs to.
     * @return Newly added chapters
     */
    suspend fun await(
        rawSourceChapters: List<SChapter>,
        manga: Manga,
        source: MangaSource,
        manualFetch: Boolean = false,
        fetchWindow: Pair<Long, Long> = Pair(0, 0),
    ): List<Chapter> {
        if (rawSourceChapters.isEmpty() && !source.isLocal()) {
            throw NoChaptersException()
        }

        val timeZone = TimeZone.currentSystemDefault()
        val now = Clock.System.now().toLocalDateTime(timeZone)
        val nowMillis = now.toInstant(timeZone).toEpochMilliseconds()

        val sourceChapters = rawSourceChapters
            .distinctBy { it.url }
            .mapIndexed { i, sChapter ->
                Chapter.create()
                    .copyFromSChapter(sChapter)
                    .copy(name = with(ChapterSanitizer) { sChapter.name.sanitize(manga.title) })
                    .copy(mangaId = manga.id, sourceOrder = i.toLong())
            }

        val preparedChapters = sourceChapters.map { sourceChapter ->
            var chapter = sourceChapter

            // Update metadata from source if necessary.
            if (source is HttpSource) {
                val sChapter = chapter.toSChapter()
                source.prepareNewChapter(sChapter, manga.toSManga())
                chapter = chapter.copyFromSChapter(sChapter)
            }

            // Recognize chapter number for the chapter.
            val chapterNumber = ChapterRecognition.parseChapterNumber(
                manga.title,
                chapter.name,
                chapter.chapterNumber,
            )
            chapter.copy(chapterNumber = chapterNumber)
        }

        val dbChapters = followMoved(chapterRepository.getChapterByMangaId(manga.id), preparedChapters, manga, source)
        val dbChaptersByUrl = dbChapters.associateBy { it.url }

        val newChapters = mutableListOf<Chapter>()
        val updatedChapters = mutableListOf<ChapterRemoteUpdate>()
        val sourceUrls = mutableSetOf<String>()

        // Used to not set upload date of older chapters
        // to a higher value than newer chapters
        var maxSeenUploadDate = 0L

        for ((index, sourceChapter) in sourceChapters.withIndex()) {
            var chapter = preparedChapters[index]

            if (!sourceUrls.add(chapter.url)) continue

            val dbChapter = dbChaptersByUrl[chapter.url]

            if (dbChapter == null) {
                val toAddChapter = if (chapter.dateUpload == 0L) {
                    val altDateUpload = if (maxSeenUploadDate == 0L) nowMillis else maxSeenUploadDate
                    chapter.copy(dateUpload = altDateUpload)
                } else {
                    maxSeenUploadDate = max(maxSeenUploadDate, sourceChapter.dateUpload)
                    chapter
                }
                newChapters.add(toAddChapter)
            } else {
                // AniTenshi: a source that sends the current time instead of the release date
                // must not move a chapter the app already had to "Now"
                // (nor, without a date, make the manga look updated at every refresh)
                chapter = chapter.copy(
                    dateUpload = sanitizedSourceDate(
                        sourceDate = chapter.dateUpload,
                        storedDate = dbChapter.dateUpload,
                        storedFetch = dbChapter.dateFetch,
                        nowMillis = nowMillis,
                    ).takeIf { it != 0L } ?: dbChapter.dateUpload,
                )
                if (shouldUpdateDbChapter.await(dbChapter, chapter)) {
                    val shouldRenameChapter = downloadProvider.isChapterDirNameChanged(
                        dbChapter,
                        chapter,
                    ) &&
                        downloadManager.isChapterDownloaded(
                            dbChapter.name,
                            dbChapter.scanlator,
                            dbChapter.url,
                            manga.title,
                            manga.source,
                        )

                    if (shouldRenameChapter) {
                        downloadManager.renameChapter(source, manga, dbChapter, chapter)
                    }
                    updatedChapters.add(
                        ChapterRemoteUpdate(
                            id = dbChapter.id,
                            name = chapter.name,
                            chapterNumber = chapter.chapterNumber,
                            scanlator = chapter.scanlator,
                            sourceOrder = chapter.sourceOrder,
                            dateUpload = chapter.dateUpload.takeIf { it != 0L },
                            memo = chapter.memo,
                        ),
                    )
                }
            }
        }

        val removedChapters = dbChapters.filterNot { it.url in sourceUrls }

        // Return if there's nothing to add, delete, or update to avoid unnecessary db transactions.
        if (newChapters.isEmpty() && removedChapters.isEmpty() && updatedChapters.isEmpty()) {
            if (manualFetch || manga.fetchInterval == 0 || manga.nextUpdate < fetchWindow.first) {
                updateManga.awaitUpdateFetchInterval(
                    manga,
                    timeZone,
                    now,
                    fetchWindow,
                )
            }
            return emptyList()
        }

        val changedOrDuplicateReadUrls = mutableSetOf<String>()

        val deletedChapterNumbers = TreeSet<Double>()
        val deletedReadChapterNumbers = TreeSet<Double>()
        val deletedBookmarkedChapterNumbers = TreeSet<Double>()

        val readChapterNumbers = dbChapters
            .asSequence()
            .filter { it.read && it.isRecognizedNumber }
            .map { it.chapterNumber }
            .toSet()

        removedChapters.forEach { chapter ->
            if (chapter.read) deletedReadChapterNumbers.add(chapter.chapterNumber)
            if (chapter.bookmark) deletedBookmarkedChapterNumbers.add(chapter.chapterNumber)
            deletedChapterNumbers.add(chapter.chapterNumber)
        }

        val deletedChapterNumberDateFetchMap = removedChapters.sortedByDescending { it.dateFetch }
            .associate { it.chapterNumber to it.dateFetch }

        val markDuplicateAsRead = libraryPreferences.markDuplicateReadChapterAsRead.get()
            .contains(LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_NEW)

        // Date fetch is set in such a way that the upper ones will have bigger value than the lower ones
        // Sources MUST return the chapters from most to less recent, which is common.
        var itemCount = newChapters.size
        val toAdd = newChapters.map { toAddItem ->
            var chapter = toAddItem.copy(dateFetch = nowMillis + itemCount--)

            if (chapter.chapterNumber in readChapterNumbers && markDuplicateAsRead) {
                changedOrDuplicateReadUrls.add(chapter.url)
                chapter = chapter.copy(read = true)
            }

            if (!chapter.isRecognizedNumber || chapter.chapterNumber !in deletedChapterNumbers) return@map chapter

            chapter = chapter.copy(
                read = chapter.chapterNumber in deletedReadChapterNumbers,
                bookmark = chapter.chapterNumber in deletedBookmarkedChapterNumbers,
            )

            // Try to to use the fetch date of the original entry to not pollute 'Updates' tab
            deletedChapterNumberDateFetchMap[chapter.chapterNumber]?.let {
                chapter = chapter.copy(dateFetch = it)
            }

            changedOrDuplicateReadUrls.add(chapter.url)

            chapter
        }

        val doubles = doublesOf(removedChapters, dbChapters - removedChapters.toSet())
        // (removed with its chapter)
        val history = if (doubles.isEmpty()) {
            emptyMap()
        } else {
            historyRepository.getHistoryByMangaId(manga.id).associateBy { it.chapterId }
        }

        val added = chapterRepository.updateFromRemote(
            removedIds = removedChapters.map { it.id },
            added = toAdd,
            updated = updatedChapters,
        )
        keepProgress(doubles, history, manga, source)
        updateManga.awaitUpdateFetchInterval(manga, timeZone, now, fetchWindow)

        // Set this manga as updated since chapters were changed
        // Note that last_update actually represents last time the chapter list changed at all
        updateManga.awaitUpdateLastUpdate(manga.id)

        val excludedScanlators = getExcludedScanlators.await(manga.id).toHashSet()

        return added.filterNot { it.url in changedOrDuplicateReadUrls || it.scanlator in excludedScanlators }
    }

    /**
     * AniTenshi: when the source changed the address of the chapters, the ones of the library follow it. Removed and
     * added again, as if they were others, they lost their history ("Continue reading" too), where they were left and
     * their download.
     *
     * @return the library's chapters, with their addresses of now
     */
    private suspend fun followMoved(
        stored: List<Chapter>,
        current: List<Chapter>,
        manga: Manga,
        source: MangaSource,
    ): List<Chapter> {
        val storedUrls = stored.mapTo(HashSet()) { it.url }
        val newUrls = movedAddresses(stored.map { it.toAddress() }, current.map { it.toAddress() })
            .filterValues { it !in storedUrls }
        if (newUrls.isEmpty()) return stored
        // Of more than one that became the same, the one read the furthest
        val moved = stored.filter { it.url in newUrls }
            .groupBy { newUrls.getValue(it.url) }
            .entries
            .associate { (url, copies) -> copies.maxWith(compareBy({ it.read }, { it.lastPageRead })).id to url }
        chapterRepository.updateUrls(moved)
        return stored.map { chapter ->
            val url = moved[chapter.id] ?: return@map chapter
            chapter.copy(url = url).also { moveDownload(chapter, it, manga, source) }
        }
    }

    /** AniTenshi: the chapters there twice, at the old address and at the new one: which are [removed] for each [kept]. */
    private fun doublesOf(removed: List<Chapter>, kept: List<Chapter>): Map<Chapter, List<Chapter>> {
        val moved = movedAddresses(removed.map { it.toAddress() }, kept.map { it.toAddress() })
        if (moved.isEmpty()) return emptyMap()
        val keptByUrl = kept.associateBy { it.url }
        return removed.filter { it.url in moved }.groupBy { keptByUrl.getValue(moved.getValue(it.url)) }
    }

    /** AniTenshi: what was read of the copies that went away stays with the one that is kept. */
    private suspend fun keepProgress(
        doubles: Map<Chapter, List<Chapter>>,
        history: Map<Long, MangaHistory>,
        manga: Manga,
        source: MangaSource,
    ) {
        val updates = doubles.mapNotNull { (chapter, copies) ->
            val all = copies + chapter
            val isRead = all.any { it.read }
            val isBookmarked = all.any { it.bookmark }
            val furthest = all.filter { it.read == isRead }.maxOf { it.lastPageRead }
            ChapterUpdate(chapter.id) {
                read = isRead
                bookmark = isBookmarked
                lastPageRead = furthest
            }.takeIf {
                isRead != chapter.read || isBookmarked != chapter.bookmark || furthest != chapter.lastPageRead
            }
        }
        if (updates.isNotEmpty()) chapterRepository.updateAllChapters(updates)

        for ((chapter, copies) in doubles) {
            val removed = copies.mapNotNull { history[it.id] }
            val readAt = (removed + listOfNotNull(history[chapter.id])).maxOfOrNull { it.readAt?.time ?: 0L } ?: 0L
            if (removed.isNotEmpty() && readAt > 0L) {
                historyRepository.upsertMangaHistory(
                    MangaHistoryUpdate(chapter.id, Date(readAt), removed.sumOf { it.readDuration }),
                )
            }
            copies.forEach { moveDownload(it, chapter, manga, source) }
        }
    }

    /** AniTenshi: a download is looked for by the chapter's address too, when that is in the name of its folder. */
    private suspend fun moveDownload(old: Chapter, new: Chapter, manga: Manga, source: MangaSource) {
        fun isDownloaded(chapter: Chapter) = downloadManager.isChapterDownloaded(
            chapter.name,
            chapter.scanlator,
            chapter.url,
            manga.title,
            manga.source,
        )
        if (downloadProvider.isChapterDirNameChanged(old, new) && isDownloaded(old) && !isDownloaded(new)) {
            downloadManager.renameChapter(source, manga, old, new)
        }
    }
}
