package eu.kanade.domain.items

import eu.kanade.domain.items.chapter.interactor.SyncChaptersWithSource
import eu.kanade.domain.items.episode.interactor.SyncEpisodesWithSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadProvider
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadProvider
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.model.SChapter
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.history.anime.model.AnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistoryUpdate
import tachiyomi.domain.history.anime.repository.AnimeHistoryRepository
import tachiyomi.domain.history.manga.model.MangaHistory
import tachiyomi.domain.history.manga.model.MangaHistoryUpdate
import tachiyomi.domain.history.manga.repository.MangaHistoryRepository
import tachiyomi.domain.items.chapter.interactor.ShouldUpdateDbChapter
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.model.ChapterRemoteUpdate
import tachiyomi.domain.items.chapter.model.ChapterUpdate
import tachiyomi.domain.items.chapter.repository.ChapterRepository
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.ShouldUpdateDbEpisode
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.library.service.LibraryPreferences
import java.util.Date

/** A refresh of a series after the source changed the addresses of its episodes. */
class SyncMovedWithSourceTest {

    private val libraryPreferences = mockk<LibraryPreferences> {
        every { markDuplicateSeenEpisodeAsSeen.get() } returns emptySet()
        every { markDuplicateReadChapterAsRead.get() } returns emptySet()
    }

    private class Refresh<T, U>(
        val new: List<T>,
        val removed: List<Long>,
        val added: List<String>,
        /** The last thing written of each one */
        val urls: Map<Long, String>,
        val updates: List<U>,
        val history: List<Pair<Long, Long>>,
        val renamed: List<Pair<String, String>>,
    )

    private fun episode(id: Long, path: String, number: Int) = Episode.create().copy(
        id = id,
        animeId = 1,
        url = "/$path/$number",
        name = "Episode $number",
        episodeNumber = number.toDouble(),
        sourceOrder = 3L - number,
        dateUpload = 1000L + number,
        dateFetch = 100_000_000,
    )

    private fun refreshAnime(
        stored: List<Episode>,
        last: Int = 3,
        seenAt: Map<Long, Long> = emptyMap(),
        downloaded: Set<String> = emptySet(),
    ): Refresh<Episode, EpisodeUpdate> {
        val removed = mutableListOf<Long>()
        val added = mutableListOf<String>()
        val updated = mutableListOf<EpisodeUpdate>()
        val history = mutableListOf<Pair<Long, Long>>()
        val renamed = mutableListOf<Pair<String, String>>()
        val repository = mockk<EpisodeRepository>()
        coEvery { repository.removeEpisodesWithIds(any()) } answers { removed += firstArg<List<Long>>() }
        coEvery { repository.addAllEpisodes(any()) } answers {
            firstArg<List<Episode>>().onEach { added += it.url }
        }
        val updateEpisode = mockk<UpdateEpisode>()
        coEvery { updateEpisode.awaitAll(any()) } answers { updated += firstArg<List<EpisodeUpdate>>() }
        val getEpisodes = mockk<GetEpisodesByAnimeId>()
        coEvery { getEpisodes.await(any()) } returns stored
        val historyRepository = mockk<AnimeHistoryRepository>()
        coEvery { historyRepository.getHistoryByAnimeId(1) } answers {
            // Removed with its episode
            seenAt.filterKeys { it !in removed }.map { (id, time) -> AnimeHistory(id, id, Date(time)) }
        }
        coEvery { historyRepository.upsertAnimeHistory(any()) } answers {
            firstArg<AnimeHistoryUpdate>().let { history += it.episodeId to it.seenAt.time }
        }
        val provider = mockk<AnimeDownloadProvider>()
        every { provider.isEpisodeDirNameChanged(any(), any()) } answers {
            firstArg<Episode>().url != secondArg<Episode>().url
        }
        val downloads = mockk<AnimeDownloadManager>()
        every { downloads.isEpisodeDownloaded(any(), any(), any(), any(), any()) } answers {
            thirdArg<String>() in downloaded
        }
        coEvery { downloads.renameEpisode(any(), any(), any(), any()) } answers {
            renamed += thirdArg<Episode>().url to arg<Episode>(3).url
        }
        val sent = (last downTo 1).map { number ->
            SEpisode.create().apply {
                url = "/new/$number"
                name = "Episode $number"
                episode_number = number.toFloat()
                date_upload = 1000L + number
            }
        }
        val new = runBlocking {
            SyncEpisodesWithSource(
                downloadManager = downloads,
                downloadProvider = provider,
                episodeRepository = repository,
                shouldUpdateDbEpisode = ShouldUpdateDbEpisode(),
                updateAnime = mockk(relaxed = true),
                updateEpisode = updateEpisode,
                getEpisodesByAnimeId = getEpisodes,
                libraryPreferences = libraryPreferences,
                historyRepository = historyRepository,
            ).await(sent, Anime.create().copy(id = 1, ogTitle = "Test"), mockk<AnimeSource> { every { id } returns 5 })
        }
        val urls = updated.filter { it.url != null }.associate { it.id to it.url!! }
        return Refresh(new, removed.sorted(), added, urls, updated, history, renamed)
    }

    @Test
    fun `the episodes follow the source to its new addresses`() {
        val stored = listOf(
            episode(13, "old", 3).copy(lastSecondSeen = 600, totalSeconds = 1500),
            episode(12, "old", 2).copy(seen = true),
            episode(11, "old", 1).copy(seen = true),
        )

        val refresh = refreshAnime(stored, seenAt = mapOf(13L to 5000L), downloaded = setOf("/old/3"))

        // The same rows, and so their history, where they were left...
        refresh.removed shouldBe emptyList()
        refresh.added shouldBe emptyList()
        refresh.new shouldBe emptyList()
        refresh.urls shouldBe mapOf(13L to "/new/3", 12L to "/new/2", 11L to "/new/1")
        // ...of which nothing else is written
        refresh.updates.all { it.seen == null && it.lastSecondSeen == null } shouldBe true
        refresh.renamed shouldBe listOf("/old/3" to "/new/3")
    }

    @Test
    fun `an episode that came out meanwhile is new, one the source no longer has is removed`() {
        val stored = listOf(episode(19, "old", 9), episode(12, "old", 2), episode(11, "old", 1))

        val refresh = refreshAnime(stored)

        refresh.new.map { it.url } shouldBe listOf("/new/3")
        refresh.added shouldBe listOf("/new/3")
        refresh.removed shouldBe listOf(19L)
        refresh.urls.filterKeys { it != 19L } shouldBe mapOf(12L to "/new/2", 11L to "/new/1")
    }

    @Test
    fun `nothing is written when the addresses are the same`() {
        val stored = listOf(episode(3, "new", 3), episode(2, "new", 2), episode(1, "new", 1))

        val refresh = refreshAnime(stored)

        refresh.updates shouldBe emptyList()
        refresh.removed shouldBe emptyList()
    }

    @Test
    fun `the old episodes go away and what was seen of them stays`() {
        val stored = listOf(
            episode(13, "old", 3).copy(lastSecondSeen = 600, totalSeconds = 1500),
            episode(12, "old", 2).copy(seen = true),
            episode(11, "old", 1),
            episode(3, "new", 3),
            episode(2, "new", 2),
            episode(1, "new", 1).copy(seen = true),
        )

        val refresh = refreshAnime(
            stored,
            seenAt = mapOf(13L to 5000L, 12L to 4000L, 11L to 1000L, 2L to 4500L),
            downloaded = setOf("/old/2", "/old/1", "/new/1"),
        )

        refresh.removed shouldBe listOf(11L, 12L, 13L)
        refresh.added shouldBe emptyList()
        val last = refresh.updates.associateBy { it.id }
        last.getValue(3).run { listOf(seen, lastSecondSeen, totalSeconds) } shouldBe listOf(false, 600L, 1500L)
        last.getValue(2).seen shouldBe true
        // Already seen: nothing to change
        refresh.updates.filter { it.id == 1L }.all { it.seen != false } shouldBe true
        // The most recent of the two
        refresh.history shouldBe listOf(3L to 5000L, 1L to 1000L)
        refresh.renamed shouldBe listOf("/old/2" to "/new/2")
    }

    private fun chapter(id: Long, path: String, number: Int) = Chapter.create().copy(
        id = id,
        mangaId = 1,
        url = "/$path/$number",
        name = "Chapter $number",
        chapterNumber = number.toDouble(),
        sourceOrder = 2L - number,
        dateUpload = 1000,
        dateFetch = 100_000_000,
    )

    private fun refreshManga(
        stored: List<Chapter>,
        history: List<MangaHistory> = emptyList(),
    ): Refresh<Chapter, Any> {
        val removed = mutableListOf<Long>()
        val added = mutableListOf<String>()
        val urls = mutableMapOf<Long, String>()
        val updated = mutableListOf<Any>()
        val read = mutableListOf<Pair<Long, Long>>()
        val renamed = mutableListOf<Pair<String, String>>()
        val repository = mockk<ChapterRepository>()
        coEvery { repository.getChapterByMangaId(any()) } returns stored
        coEvery { repository.updateUrls(any()) } answers { urls += firstArg<Map<Long, String>>() }
        coEvery { repository.updateFromRemote(any(), any(), any()) } answers {
            removed += firstArg<List<Long>>()
            updated.addAll(thirdArg<List<ChapterRemoteUpdate>>())
            secondArg<List<Chapter>>().onEach { added += it.url }
        }
        coEvery { repository.updateAllChapters(any()) } answers { updated.addAll(firstArg<List<ChapterUpdate>>()) }
        val historyRepository = mockk<MangaHistoryRepository>()
        coEvery { historyRepository.getHistoryByMangaId(1) } answers { history.filter { it.chapterId !in removed } }
        coEvery { historyRepository.upsertMangaHistory(any()) } answers {
            firstArg<MangaHistoryUpdate>().let {
                read += it.chapterId to it.readAt.time
                updated += it
            }
        }
        val provider = mockk<MangaDownloadProvider>()
        every { provider.isChapterDirNameChanged(any(), any()) } answers {
            firstArg<Chapter>().url != secondArg<Chapter>().url
        }
        val downloads = mockk<MangaDownloadManager>()
        every { downloads.isChapterDownloaded(any(), any(), any(), any(), any()) } answers {
            thirdArg<String>() == "/old/2"
        }
        coEvery { downloads.renameChapter(any(), any(), any(), any()) } answers {
            renamed += thirdArg<Chapter>().url to arg<Chapter>(3).url
        }
        val sent = (2 downTo 1).map { number ->
            SChapter.create().apply {
                url = "/new/$number"
                name = "Chapter $number"
                chapter_number = number.toFloat()
                date_upload = 1000
            }
        }
        val new = runBlocking {
            SyncChaptersWithSource(
                downloadManager = downloads,
                downloadProvider = provider,
                chapterRepository = repository,
                shouldUpdateDbChapter = ShouldUpdateDbChapter(),
                updateManga = mockk(relaxed = true),
                getExcludedScanlators = mockk { coEvery { await(any()) } returns emptySet() },
                libraryPreferences = libraryPreferences,
                historyRepository = historyRepository,
            ).await(sent, Manga.create().copy(id = 1, ogTitle = "Test"), mockk<MangaSource> { every { id } returns 5 })
        }
        return Refresh(new, removed.sorted(), added, urls, updated, read, renamed)
    }

    @Test
    fun `the chapters follow the source to its new addresses`() {
        val refresh = refreshManga(listOf(chapter(12, "old", 2).copy(lastPageRead = 7), chapter(11, "old", 1)))

        refresh.removed shouldBe emptyList()
        refresh.added shouldBe emptyList()
        refresh.new shouldBe emptyList()
        refresh.updates shouldBe emptyList()
        refresh.urls shouldBe mapOf(12L to "/new/2", 11L to "/new/1")
        refresh.renamed shouldBe listOf("/old/2" to "/new/2")
    }

    @Test
    fun `the old chapters go away and what was read of them stays`() {
        val stored = listOf(
            chapter(12, "old", 2).copy(lastPageRead = 7, bookmark = true),
            chapter(11, "old", 1).copy(read = true),
            chapter(2, "new", 2),
            chapter(1, "new", 1),
        )

        val refresh = refreshManga(
            stored,
            history = listOf(
                MangaHistory(1, chapterId = 12, readAt = Date(5000), readDuration = 60),
                MangaHistory(2, chapterId = 11, readAt = Date(1000), readDuration = 30),
                MangaHistory(3, chapterId = 1, readAt = Date(2000), readDuration = 10),
            ),
        )

        refresh.removed shouldBe listOf(11L, 12L)
        refresh.added shouldBe emptyList()
        refresh.updates.filterIsInstance<ChapterUpdate>().map { listOf(it.id, it.read, it.bookmark, it.lastPageRead) }
            .shouldBe(listOf(listOf(2L, false, true, 7L), listOf(1L, true, false, 0L)))
        refresh.history shouldBe listOf(2L to 5000L, 1L to 2000L)
        // Added to what the one that stays already has
        refresh.updates.filterIsInstance<MangaHistoryUpdate>().map { it.sessionReadDuration } shouldBe listOf(60L, 30L)
        refresh.renamed shouldBe listOf("/old/2" to "/new/2")
    }
}
