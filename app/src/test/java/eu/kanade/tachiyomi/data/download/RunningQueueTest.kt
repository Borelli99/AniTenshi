package eu.kanade.tachiyomi.data.download

import android.content.Context
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadJob
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadProvider
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloader
import eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadJob
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadProvider
import eu.kanade.tachiyomi.data.download.manga.MangaDownloader
import eu.kanade.tachiyomi.data.download.manga.model.MangaDownload
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.player.loader.EpisodeLoader
import eu.kanade.tachiyomi.util.storage.DiskUtil
import eu.kanade.tachiyomi.util.system.NetworkState
import eu.kanade.tachiyomi.util.system.activeNetworkState
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.spyk
import io.mockk.unmockkAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.library.service.LibraryPreferences
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Cancelling or moving a download must leave the others running: the queue used to be paused and started again,
 * so every download going on started over.
 */
class RunningQueueTest {

    @TempDir
    lateinit var dir: File

    /** The downloads that started, in order; they go on until they're cancelled. */
    private val started = CopyOnWriteArrayList<String>()
    private val failing = CopyOnWriteArrayList<String>()
    private val errors = CopyOnWriteArrayList<String>()

    private val preferences = mockk<DownloadPreferences>(relaxed = true) {
        every { numberOfDownloads.changes() } returns flowOf(2)
        every { parallelSourceLimit.changes() } returns flowOf(2)
        every { parallelPageLimit.get() } returns 5
        every { includeHashInDownloadFilenames.get() } returns false
    }
    private val libraryPreferences = mockk<LibraryPreferences>(relaxed = true) {
        every { disallowNonAsciiFilenames.get() } returns false
        every { enableChapterNameHash.get() } returns false
    }
    private val context = mockk<Context>(relaxed = true)

    private val tmpDirectory = mockk<UniFile>(relaxed = true) {
        every { listFiles() } returns emptyArray()
        every { findFile(any()) } returns null
    }
    private val directory = mockk<UniFile>(relaxed = true) {
        every { listFiles() } returns emptyArray()
        every { findFile(any()) } returns null
        every { createDirectory(any()) } returns tmpDirectory
    }

    @BeforeEach
    fun beforeEach() {
        every { context.getExternalFilesDir(null) } returns File(dir, "files")
        every { context.externalCacheDir } returns File(dir, "cache")

        mockkStatic("eu.kanade.tachiyomi.util.system.NetworkStateTrackerKt")
        every { any<Context>().activeNetworkState() } returns
            NetworkState(isConnected = true, isValidated = true, isWifi = true)
        mockkObject(DiskUtil)
        every { DiskUtil.getAvailableStorageSpace(any<UniFile>()) } returns -1L

        mockkObject(AnimeDownloadJob.Companion, MangaDownloadJob.Companion)
        every { AnimeDownloadJob.stop(any()) } just runs
        every { MangaDownloadJob.stop(any()) } just runs

        mockkObject(EpisodeLoader.Companion)
        every { EpisodeLoader.invalidateCache(any(), any<Episode>(), any()) } just runs
        coEvery { EpisodeLoader.getHosters(any(), any(), any(), any(), any()) } coAnswers {
            download(secondArg<Episode>().name)
        }
    }

    @AfterEach
    fun afterEach() {
        unmockkAll()
    }

    private suspend fun download(name: String): Nothing {
        started += name
        if (name in failing) throw Exception("failed")
        awaitCancellation()
    }

    // region Anime

    private fun animeDownloader() = AnimeDownloader(
        context = context,
        provider = spyk(
            AnimeDownloadProvider(
                context,
                mockk(relaxed = true),
                libraryPreferences,
                mockk(relaxed = true),
                preferences,
            ),
        ) {
            every { getAnimeDir(any(), any()) } returns directory
        },
        cache = mockk(relaxed = true),
        sourceManager = mockk(relaxed = true),
        torrentServerApi = mockk(relaxed = true),
        torrentServerUtils = mockk(relaxed = true),
        torrentPreferences = mockk(relaxed = true),
        store = mockk(relaxed = true) { coEvery { restore() } returns emptyList() },
        notifier = mockk(relaxed = true) {
            every { onError(any(), any(), any(), any()) } answers { errors += firstArg<String?>().toString() }
        },
        preferences = preferences,
    )

    private val animeSourceA = mockk<AnimeHttpSource>(relaxed = true)
    private val animeSourceB = mockk<AnimeHttpSource>(relaxed = true)

    private fun episode(id: Long, name: String, source: AnimeHttpSource) = AnimeDownload(
        source = source,
        anime = Anime.create().copy(id = id, ogTitle = name),
        episode = Episode.create().copy(id = id, name = name),
    )

    @Test
    fun `cancelling an episode leaves the others downloading`() = runBlocking<Unit> {
        val downloader = animeDownloader()
        val a1 = episode(1, "a1", animeSourceA)
        val a2 = episode(2, "a2", animeSourceA)
        val b1 = episode(3, "b1", animeSourceB)
        downloader.awaitQueueRestored()
        downloader.updateQueue(listOf(a1, a2, b1))
        downloader.start()
        waitUntil { started.toSet() == setOf("a1", "b1") }

        downloader.removeFromQueue(listOf(a1.episode))
        waitUntil { "a2" in started }

        assertEquals(1, started.count { it == "b1" })
        assertEquals(AnimeDownload.State.NOT_DOWNLOADED, a1.status)
        downloader.stop()
    }

    @Test
    fun `moving an episode leaves the others downloading`() = runBlocking<Unit> {
        val downloader = animeDownloader()
        val a1 = episode(1, "a1", animeSourceA)
        val a2 = episode(2, "a2", animeSourceA)
        val a3 = episode(3, "a3", animeSourceA)
        val b1 = episode(4, "b1", animeSourceB)
        downloader.awaitQueueRestored()
        downloader.updateQueue(listOf(a1, a2, a3, b1))
        downloader.start()
        waitUntil { started.toSet() == setOf("a1", "b1") }

        // Behind the episodes that download: nothing stops
        downloader.updateQueue(listOf(a1, a3, a2, b1))
        delay(300)
        assertEquals(setOf("a1", "b1"), started.toSet())
        assertEquals(2, started.size)

        // Ahead of the one downloading from the same source: only that one stops
        downloader.updateQueue(listOf(a3, a1, a2, b1))
        waitUntil { "a3" in started }
        assertEquals(1, started.count { it == "b1" })
        downloader.stop()
    }

    @Test
    fun `a failed episode asked for again starts while the others download`() = runBlocking<Unit> {
        val downloader = animeDownloader()
        val a1 = episode(1, "a1", animeSourceA)
        val b1 = episode(2, "b1", animeSourceB)
        failing += "a1"
        downloader.awaitQueueRestored()
        downloader.updateQueue(listOf(a1, b1))
        downloader.start()
        waitUntil { a1.status == AnimeDownload.State.ERROR && "b1" in started }

        failing.clear()
        downloader.requeueFailed(a1)
        waitUntil { started.count { it == "a1" } == 2 }

        assertEquals(1, started.count { it == "b1" })
        downloader.stop()
    }

    // endregion

    // region Manga

    private fun mangaDownloader() = MangaDownloader(
        context = context,
        provider = spyk(
            MangaDownloadProvider(context, mockk(relaxed = true), libraryPreferences, preferences),
        ) {
            every { getMangaDir(any(), any()) } returns directory
        },
        cache = mockk(relaxed = true),
        sourceManager = mockk(relaxed = true),
        chapterCache = mockk(relaxed = true),
        downloadPreferences = preferences,
        xml = mockk(relaxed = true),
        getCategories = mockk(relaxed = true),
        getMangaTracks = mockk(relaxed = true),
        store = mockk(relaxed = true) { coEvery { restore() } returns emptyList() },
        notifier = mockk(relaxed = true) {
            every { onError(any(), any(), any(), any()) } answers { errors += firstArg<String?>().toString() }
        },
        sourcePreferences = mockk(relaxed = true),
        networkHelper = mockk(relaxed = true),
    )

    private fun mangaSource() = mockk<HttpSource>(relaxed = true) {
        coEvery { getPageList(any()) } coAnswers { download(firstArg<SChapter>().name) }
    }
    private val mangaSourceA = mangaSource()
    private val mangaSourceB = mangaSource()

    private fun chapter(id: Long, name: String, source: HttpSource) = MangaDownload(
        source = source,
        manga = Manga.create().copy(id = id, ogTitle = name),
        chapter = Chapter.create().copy(id = id, name = name, url = name),
    )

    @Test
    fun `cancelling or moving a chapter leaves the others downloading`() = runBlocking<Unit> {
        val downloader = mangaDownloader()
        val a1 = chapter(1, "a1", mangaSourceA)
        val a2 = chapter(2, "a2", mangaSourceA)
        val a3 = chapter(3, "a3", mangaSourceA)
        val b1 = chapter(4, "b1", mangaSourceB)
        downloader.awaitQueueRestored()
        downloader.updateQueue(listOf(a1, a2, a3, b1))
        downloader.start()
        waitUntil { started.toSet() == setOf("a1", "b1") }

        downloader.updateQueue(listOf(a3, a1, a2, b1))
        delay(300)
        assertEquals(2, started.size)

        downloader.removeFromQueue(listOf(a1.chapter))
        waitUntil { "a3" in started }

        assertEquals(1, started.count { it == "b1" })
        downloader.stop()
    }

    @Test
    fun `a failed chapter asked for again starts while the others download`() = runBlocking<Unit> {
        val downloader = mangaDownloader()
        val a1 = chapter(1, "a1", mangaSourceA)
        val b1 = chapter(2, "b1", mangaSourceB)
        failing += "a1"
        downloader.awaitQueueRestored()
        downloader.updateQueue(listOf(a1, b1))
        downloader.start()
        waitUntil { a1.status == MangaDownload.State.ERROR && "b1" in started }

        failing.clear()
        downloader.requeueFailed(a1)
        waitUntil { started.count { it == "a1" } == 2 }

        assertEquals(1, started.count { it == "b1" })
        downloader.stop()
    }

    @Test
    fun `cancelling the last chapter with only failed ones left stops the downloader`() = runBlocking<Unit> {
        val downloader = mangaDownloader()
        val a1 = chapter(1, "a1", mangaSourceA)
        val b1 = chapter(2, "b1", mangaSourceB)
        failing += "a1"
        downloader.awaitQueueRestored()
        downloader.updateQueue(listOf(a1, b1))
        downloader.start()
        waitUntil { a1.status == MangaDownload.State.ERROR && "b1" in started }
        assertTrue(downloader.isRunning)

        downloader.removeFromQueue(listOf(b1.chapter))

        waitUntil { !downloader.isRunning }
        assertEquals(listOf(a1), downloader.queueState.value)
    }

    // endregion

    private suspend fun waitUntil(condition: () -> Boolean) {
        withTimeoutOrNull(5_000) { while (!condition()) delay(10) }
        assertTrue(condition()) { "started: $started, errors: $errors" }
    }
}
