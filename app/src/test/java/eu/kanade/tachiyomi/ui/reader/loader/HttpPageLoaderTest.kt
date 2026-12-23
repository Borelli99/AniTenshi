package eu.kanade.tachiyomi.ui.reader.loader

import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.database.models.manga.ChapterImpl
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mihon.data.cache.ChapterCache
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class HttpPageLoaderTest {

    /** The pages whose image was asked for, in order. */
    private val asked = Channel<Int>(Channel.UNLIMITED)

    /** An image arrives once its gate opens. */
    private val gates = List(PAGES) { CompletableDeferred<Unit>() }

    private val source = mockk<HttpSource> {
        coEvery { getPageList(any()) } returns List(PAGES) { Page(it, "", "image-$it") }
        coEvery { getImage(any(), any()) } coAnswers {
            val index = firstArg<Page>().index
            asked.send(index)
            try {
                gates[index].await()
            } catch (_: CancellationException) {
                // What a cancelled call does to whoever is reading it
                throw IOException("Canceled")
            }
            mockk()
        }
    }

    private val chapterCache = mockk<ChapterCache> {
        coEvery { isImageInCache(any()) } returns true
        coEvery { getImageFile(any()) } returns null
        coEvery { putImage(any(), any(), any()) } returns File("image")
    }

    private val chapter = ReaderChapter(ChapterImpl().apply { url = "chapter" })

    private val loader = HttpPageLoader(
        chapter = chapter,
        source = source,
        appScope = CoroutineScope(Dispatchers.IO),
        chapterCache = chapterCache,
        readerPreferences = mockk(),
        sourcePreferences = mockk { every { dataSaver.get() } returns SourcePreferences.DataSaver.NONE },
        networkHelper = mockk(),
        canLoadAhead = { true },
    )

    @AfterEach
    fun tearDown() {
        loader.recycle()
    }

    @Test
    fun `a chapter starts loading from the page it opens on`() = test {
        chapter.requestedPage = 6
        open()

        assertEquals(6, asked.receive())
        assertNothingElseAsked()
    }

    @Test
    fun `a page past the end of the chapter opens the last one`() = test {
        chapter.requestedPage = PAGES + 5
        open()

        assertEquals(PAGES - 1, asked.receive())
    }

    @Test
    fun `the selected page has the connection to itself, then come the ones beside it`() = test {
        val pages = open()
        assertEquals(0, asked.receive())

        loader.onPageSelected(pages[5])

        assertEquals(5, asked.receive())
        assertNothingElseAsked()
        gates[5].complete(Unit)
        assertEquals(setOf(6, 4), setOf(asked.receive(), asked.receive()))
    }

    @Test
    fun `double pages load both of the pages they show`() = test {
        val pages = open()
        assertEquals(0, asked.receive())

        loader.onPageSelected(pages[5], hasExtraPage = true)

        assertEquals(setOf(5, 6), setOf(asked.receive(), asked.receive()))
        assertNothingElseAsked()
    }

    @Test
    fun `a page left behind goes back in the queue instead of failing, and loads on return`() = test {
        val pages = open()
        assertEquals(0, asked.receive())

        loader.onPageSelected(pages[5])
        pages[0].awaitState(Page.State.QUEUE)
        assertNull(pages[0].error)
        assertEquals(5, asked.receive())

        gates[0].complete(Unit)
        loader.onPageSelected(pages[0])
        assertEquals(0, asked.receive())
        pages[0].awaitState(Page.State.READY)
    }

    @Test
    fun `retrying a page that is still loading starts it over`() = test {
        val pages = open()
        assertEquals(0, asked.receive())

        loader.retryPage(pages[0])

        // The chain no longer waits for the page it was loading, so it goes on with the next one too
        assertEquals(setOf(0, 1), setOf(asked.receive(), asked.receive()))
        gates[0].complete(Unit)
        pages[0].awaitState(Page.State.READY)
        assertNull(pages[0].error)
    }

    private suspend fun open(): List<ReaderPage> = loader.getPages().also {
        chapter.state = ReaderChapter.State.Loaded(it)
    }

    private suspend fun ReaderPage.awaitState(state: Page.State) {
        statusFlow.first { it == state }
    }

    private suspend fun assertNothingElseAsked() {
        delay(150.milliseconds)
        assertNull(asked.tryReceive().getOrNull())
    }

    private fun test(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(10.seconds, block) }

    private companion object {
        const val PAGES = 10
    }
}
