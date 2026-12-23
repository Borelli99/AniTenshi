package eu.kanade.domain.track

import android.content.Context
import eu.kanade.domain.track.anime.interactor.SyncEpisodeProgressWithTrack
import eu.kanade.domain.track.anime.interactor.TrackEpisode
import eu.kanade.domain.track.manga.interactor.SyncChapterProgressWithTrack
import eu.kanade.domain.track.manga.interactor.TrackChapter
import eu.kanade.tachiyomi.data.track.AnimeTracker
import eu.kanade.tachiyomi.data.track.BaseTracker
import eu.kanade.tachiyomi.data.track.EnhancedAnimeTracker
import eu.kanade.tachiyomi.data.track.EnhancedMangaTracker
import eu.kanade.tachiyomi.data.track.MangaTracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.util.system.isOnline
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.domain.track.anime.model.AnimeTrack
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import tachiyomi.domain.track.manga.interactor.InsertMangaTrack
import tachiyomi.domain.track.manga.model.MangaTrack
import eu.kanade.tachiyomi.data.database.models.anime.AnimeTrack as DbAnimeTrack
import eu.kanade.tachiyomi.data.database.models.manga.MangaTrack as DbMangaTrack

/**
 * A tracker decides the status and the dates while it saves the progress (the last episode completes the entry):
 * what it decided has to end up in the database, not only on the site.
 */
class TrackProgressKeepsTrackerChangesTest {

    @Test
    fun `the last episode is saved as completed`() = runTest {
        val service = mockk<BaseTracker>(moreInterfaces = arrayOf(AnimeTracker::class))
        val tracker = service as AnimeTracker
        every { service.isLoggedIn } returns true
        every { service.animeService } returns tracker
        coEvery { tracker.refresh(any()) } answers { firstArg() }
        coEvery { tracker.update(any<DbAnimeTrack>(), true) } answers {
            firstArg<DbAnimeTrack>().also {
                it.status = COMPLETED
                it.finished_watching_date = FINISHED
            }
        }
        val insertTrack = mockk<InsertAnimeTrack>(relaxed = true)
        val context = mockk<Context>()
        mockkStatic("eu.kanade.tachiyomi.util.system.NetworkExtensionsKt")
        try {
            every { context.isOnline() } returns true
            TrackEpisode(
                getTracks = mockk<GetAnimeTracks> { coEvery { await(1L) } returns listOf(animeTrack) },
                trackerManager = mockk<TrackerManager> { every { get(TRACKER) } returns service },
                insertTrack = insertTrack,
                delayedTrackingStore = mockk(relaxed = true),
            ).await(context, 1L, 12.0)
        } finally {
            unmockkStatic("eu.kanade.tachiyomi.util.system.NetworkExtensionsKt")
        }

        coVerify(exactly = 1) {
            insertTrack.await(animeTrack.copy(lastEpisodeSeen = 12.0, status = COMPLETED, finishDate = FINISHED))
        }
    }

    @Test
    fun `the last chapter is saved as completed`() = runTest {
        val service = mockk<BaseTracker>(moreInterfaces = arrayOf(MangaTracker::class))
        val tracker = service as MangaTracker
        every { service.isLoggedIn } returns true
        every { service.mangaService } returns tracker
        coEvery { tracker.refresh(any()) } answers { firstArg() }
        coEvery { tracker.update(any<DbMangaTrack>(), true) } answers {
            firstArg<DbMangaTrack>().also {
                it.status = COMPLETED
                it.finished_reading_date = FINISHED
            }
        }
        val insertTrack = mockk<InsertMangaTrack>(relaxed = true)
        TrackChapter(
            getTracks = mockk<GetMangaTracks> { coEvery { await(1L) } returns listOf(mangaTrack) },
            trackerManager = mockk<TrackerManager> { every { get(TRACKER) } returns service },
            insertTrack = insertTrack,
            delayedTrackingStore = mockk(relaxed = true),
        ).await(mockk(), 1L, 12.0)

        coVerify(exactly = 1) {
            insertTrack.await(mangaTrack.copy(lastChapterRead = 12.0, status = COMPLETED, finishDate = FINISHED))
        }
    }

    @Test
    fun `syncing with a server keeps its changes, even when it returns something else`() = runTest {
        val animeServer = mockk<AnimeTracker>(moreInterfaces = arrayOf(EnhancedAnimeTracker::class))
        coEvery { animeServer.update(any<DbAnimeTrack>(), any()) } answers {
            firstArg<DbAnimeTrack>().status = COMPLETED
            DbAnimeTrack.create(TRACKER)
        }
        val insertAnime = mockk<InsertAnimeTrack>(relaxed = true)
        SyncEpisodeProgressWithTrack(
            updateEpisode = mockk(relaxed = true),
            insertTrack = insertAnime,
            getEpisodesByAnimeId = mockk { coEvery { await(1L) } returns emptyList() },
        ).await(1L, animeTrack, animeServer)
        coVerify(exactly = 1) { insertAnime.await(animeTrack.copy(status = COMPLETED)) }

        val mangaServer = mockk<MangaTracker>(moreInterfaces = arrayOf(EnhancedMangaTracker::class))
        coEvery { mangaServer.update(any<DbMangaTrack>(), any()) } answers {
            firstArg<DbMangaTrack>().status = COMPLETED
            DbMangaTrack.create(TRACKER)
        }
        val insertManga = mockk<InsertMangaTrack>(relaxed = true)
        SyncChapterProgressWithTrack(
            updateChapter = mockk(relaxed = true),
            insertTrack = insertManga,
            getChaptersByMangaId = mockk { coEvery { await(1L) } returns emptyList() },
        ).await(1L, mangaTrack, mangaServer)
        coVerify(exactly = 1) { insertManga.await(mangaTrack.copy(status = COMPLETED)) }
    }

    private companion object {
        const val TRACKER = 2L
        const val WATCHING = 1L
        const val COMPLETED = 2L
        const val FINISHED = 1_700_000_000_000L

        val animeTrack = AnimeTrack(
            id = 5L,
            animeId = 1L,
            trackerId = TRACKER,
            remoteId = 10L,
            libraryId = 20L,
            title = "Title",
            lastEpisodeSeen = 11.0,
            totalEpisodes = 12L,
            status = WATCHING,
            score = 0.0,
            remoteUrl = "https://example.org/10",
            startDate = 0L,
            finishDate = 0L,
            private = false,
        )

        val mangaTrack = MangaTrack(
            id = 5L,
            mangaId = 1L,
            trackerId = TRACKER,
            remoteId = 10L,
            libraryId = 20L,
            title = "Title",
            lastChapterRead = 11.0,
            totalChapters = 12L,
            status = WATCHING,
            score = 0.0,
            remoteUrl = "https://example.org/10",
            startDate = 0L,
            finishDate = 0L,
            private = false,
        )
    }
}
