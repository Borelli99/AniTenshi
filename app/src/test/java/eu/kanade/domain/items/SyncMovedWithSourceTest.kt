package eu.kanade.domain.items

import eu.kanade.domain.items.chapter.interactor.SyncChaptersWithSource
import eu.kanade.domain.items.episode.interactor.SyncEpisodesWithSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.SEpisode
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
import tachiyomi.domain.items.chapter.interactor.ShouldUpdateDbChapter
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.model.ChapterUpdate
import tachiyomi.domain.items.chapter.repository.ChapterRepository
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.ShouldUpdateDbEpisode
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.library.service.LibraryPreferences

/** A refresh of a series that has its episodes twice, at the source's old addresses and at the new ones. */
class SyncMovedWithSourceTest {

    private val libraryPreferences = mockk<LibraryPreferences> {
        every { markDuplicateSeenEpisodeAsSeen.get() } returns emptySet()
        every { markDuplicateReadChapterAsRead.get() } returns emptySet()
    }

    @Test
    fun `the old episodes go away and what was seen of them stays`() {
        fun episode(id: Long, path: String, number: Int) = Episode.create().copy(
            id = id,
            animeId = 1,
            url = "/$path/$number",
            name = "Episode $number",
            episodeNumber = number.toDouble(),
            sourceOrder = 3L - number,
            dateUpload = 1000,
            dateFetch = 100_000_000,
        )
        val stored = listOf(
            episode(13, "old", 3).copy(lastSecondSeen = 600, totalSeconds = 1500),
            episode(12, "old", 2).copy(seen = true),
            episode(11, "old", 1),
            episode(3, "new", 3),
            episode(2, "new", 2),
            episode(1, "new", 1).copy(seen = true),
        )
        val removed = mutableListOf<Long>()
        val updated = mutableListOf<EpisodeUpdate>()
        val repository = mockk<EpisodeRepository>(relaxed = true)
        coEvery { repository.removeEpisodesWithIds(any()) } answers { removed += firstArg<List<Long>>() }
        val updateEpisode = mockk<UpdateEpisode>(relaxed = true)
        coEvery { updateEpisode.awaitAll(any()) } answers { updated += firstArg<List<EpisodeUpdate>>() }
        val getEpisodes = mockk<GetEpisodesByAnimeId>()
        coEvery { getEpisodes.await(any()) } returns stored
        val sent = (3 downTo 1).map { number ->
            SEpisode.create().apply {
                url = "/new/$number"
                name = "Episode $number"
                episode_number = number.toFloat()
                date_upload = 1000L + number
            }
        }

        runBlocking {
            SyncEpisodesWithSource(
                downloadManager = mockk(relaxed = true),
                downloadProvider = mockk(relaxed = true),
                episodeRepository = repository,
                shouldUpdateDbEpisode = ShouldUpdateDbEpisode(),
                updateAnime = mockk(relaxed = true),
                updateEpisode = updateEpisode,
                getEpisodesByAnimeId = getEpisodes,
                libraryPreferences = libraryPreferences,
            ).await(sent, Anime.create().copy(id = 1, ogTitle = "Test"), mockk<AnimeSource> { every { id } returns 5 })
        }

        removed.sorted() shouldBe listOf(11L, 12L, 13L)
        // The last change of each one: its dates first, then what was seen
        val last = updated.associateBy { it.id }
        last.getValue(3).run { listOf(seen, lastSecondSeen, totalSeconds) } shouldBe listOf(false, 600L, 1500L)
        last.getValue(2).seen shouldBe true
        last.getValue(1).seen shouldBe true
    }

    @Test
    fun `the old chapters go away and what was read of them stays`() {
        fun chapter(id: Long, path: String, number: Int) = Chapter.create().copy(
            id = id,
            mangaId = 1,
            url = "/$path/$number",
            name = "Chapter $number",
            chapterNumber = number.toDouble(),
            sourceOrder = 2L - number,
            dateUpload = 1000,
            dateFetch = 100_000_000,
        )
        val stored = listOf(
            chapter(12, "old", 2).copy(lastPageRead = 7, bookmark = true),
            chapter(11, "old", 1).copy(read = true),
            chapter(2, "new", 2),
            chapter(1, "new", 1),
        )
        val removed = mutableListOf<Long>()
        val updated = mutableListOf<ChapterUpdate>()
        val repository = mockk<ChapterRepository>(relaxed = true)
        coEvery { repository.getChapterByMangaId(any()) } returns stored
        coEvery { repository.updateFromRemote(any(), any(), any()) } answers {
            removed += firstArg<List<Long>>()
            emptyList()
        }
        coEvery { repository.updateAllChapters(any()) } answers { updated += firstArg<List<ChapterUpdate>>() }
        val sent = (2 downTo 1).map { number ->
            SChapter.create().apply {
                url = "/new/$number"
                name = "Chapter $number"
                chapter_number = number.toFloat()
                date_upload = 1000
            }
        }

        runBlocking {
            SyncChaptersWithSource(
                downloadManager = mockk(relaxed = true),
                downloadProvider = mockk(relaxed = true),
                chapterRepository = repository,
                shouldUpdateDbChapter = ShouldUpdateDbChapter(),
                updateManga = mockk(relaxed = true),
                getExcludedScanlators = mockk { coEvery { await(any()) } returns emptySet() },
                libraryPreferences = libraryPreferences,
            ).await(sent, Manga.create().copy(id = 1, ogTitle = "Test"), mockk<MangaSource> { every { id } returns 5 })
        }

        removed.sorted() shouldBe listOf(11L, 12L)
        updated.map { listOf(it.id, it.read, it.bookmark, it.lastPageRead) } shouldBe
            listOf(listOf(2L, false, true, 7L), listOf(1L, true, false, 0L))
    }
}
