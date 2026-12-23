package eu.kanade.tachiyomi.ui.reader.loader

import aniyomi.util.DataSaver
import aniyomi.util.DataSaver.Companion.getImage
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.database.models.manga.toDomainChapter
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.data.cache.ChapterCache
import tachiyomi.core.common.util.system.logcat
import java.io.FileNotFoundException
import java.util.concurrent.ConcurrentHashMap

/**
 * Loader used to load chapters from an online source.
 */
internal class HttpPageLoader(
    private val chapter: ReaderChapter,
    private val source: HttpSource,
    private val appScope: CoroutineScope,
    private val chapterCache: ChapterCache,
    private val readerPreferences: ReaderPreferences,
    private val sourcePreferences: SourcePreferences,
    private val networkHelper: NetworkHelper,
    private val canLoadAhead: () -> Boolean,
) : PageLoader() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val chunkProcessLock = Any()
    private var chunkProcessJob: Job? = null
    private val downloadJobs = ConcurrentHashMap<Int, Job>()

    /** The page being read, which downloads are planned around. */
    @Volatile
    private var selectedIndex = -1

    // SY -->
    private val dataSaver = DataSaver(source, sourcePreferences, networkHelper)
    // SY <--

    override var isLocal: Boolean = false

    /**
     * Returns the page list for a chapter. It tries to return the page list from the local cache,
     * otherwise fallbacks to network.
     */
    override suspend fun getPages(): List<ReaderPage> {
        val pages = chapter.chapter.toDomainChapter()?.let { chapterCache.getPageList(it) }
            ?: source.getPageList(chapter.chapter)
        return pages.mapIndexed { index, page ->
            // Don't trust sources and use our own indexing
            ReaderPage(index, page.url, page.imageUrl).also {
                // Loading starts below, before ChapterLoader gets to set this, and chapter is a lateinit
                it.chapter = chapter
            }
        }
            .also {
                selectedIndex = minOf(chapter.requestedPage, it.lastIndex)
                it.loadByRollingChunked(selectedIndex, 1, 1)
            }
    }

    /**
     * Loads a page through the queue. Handles re-enqueueing pages if they were evicted from the cache.
     */
    override suspend fun loadPage(page: ReaderPage) {
        withContext(Dispatchers.IO) {
            requeueIfNeeded(page)
            // Others wait for the selected page rather than for the chain, which reaches pages before it last, and
            // without load ahead only those near it
            downloadJobs[selectedIndex]?.join()
            launchLoadOnce(page)
        }
    }

    override fun onPageSelected(page: ReaderPage, hasExtraPage: Boolean) {
        selectedIndex = page.index
        scope.launch {
            requeueIfNeeded(page)
            synchronized(chunkProcessLock) {
                // A newer selection plans instead, else this one would cancel its downloads
                if (page.index != selectedIndex) return@launch
                // Planning the chunks walks the whole chapter, so don't make the page being read wait on it
                launchLoadOnce(page)
                // Alone in the first chunk, so it has the connection to itself and shows sooner.
                // AniTenshi: double pages show both at once, so the second one goes along with it
                val shownPages = if (hasExtraPage) 2 else 1
                chapter.pages.orEmpty().loadByRollingChunked(page.index, shownPages, 5) { chunks ->
                    val continueLoading = chunks.take(3).flatten().map { it.index }.toSet()
                    // Not removed: a cancelled download keeps its page's status until it ends, so a new one queues
                    // behind it
                    downloadJobs.filterKeys { it !in continueLoading }.values.forEach { it.cancel() }
                }
            }
        }
    }

    /**
     * Puts [page] back in the queue if it failed or its image was evicted from the cache.
     */
    private suspend fun requeueIfNeeded(page: ReaderPage) {
        val imageUrl = page.imageUrl

        // Check if the image has been deleted
        if (page.status == Page.State.READY && imageUrl != null && !chapterCache.isImageInCache(imageUrl)) {
            page.status = Page.State.QUEUE
        }

        // Automatically retry failed pages when subscribed to this page
        if (page.status == Page.State.ERROR) {
            page.status = Page.State.QUEUE
        }
    }

    /**
     * Retries a page. This method is only called from user interaction on the viewer.
     */
    override fun retryPage(page: ReaderPage) {
        if (page.status == Page.State.ERROR) {
            page.status = Page.State.QUEUE
        }

        val pageIndex = page.index
        val previous = downloadJobs[pageIndex]?.also { it.cancel() }
        scope.launch {
            // Or its end would overwrite this load's status
            previous?.join()
            internalLoadPage(page, force = true)
        }
            .trackAsDownloadJob(pageIndex)
    }

    override fun recycle() {
        super.recycle()
        scope.cancel()
        downloadJobs.clear()

        // Cache current page list progress for online chapters to allow a faster reopen
        chapter.pages?.let { pages ->
            appScope.launch(Dispatchers.IO) {
                try {
                    val pagesToSave = pages.map { Page(it.index, it.url, it.imageUrl) }
                    chapter.chapter.toDomainChapter()?.let {
                        chapterCache.putPageList(it, pagesToSave)
                    }
                } catch (e: Throwable) {
                    if (e is CancellationException) {
                        throw e
                    }
                }
            }
        }
    }

    /**
     * Keeps [this] in [downloadJobs] under [pageIndex] until it completes. The entry is only removed if it still
     * points at this job, so a newer job for the same page isn't evicted by an older one finishing.
     */
    private fun Job.trackAsDownloadJob(pageIndex: Int) = also { job ->
        downloadJobs[pageIndex] = job
        job.invokeOnCompletion { downloadJobs.remove(pageIndex, job) }
    }

    /**
     * Starts loading [page] unless it's already loaded or a load is already in flight for it. Claiming the slot and
     * starting the job has to be atomic, otherwise two chunk chains can both launch the same page.
     */
    private fun launchLoadOnce(page: ReaderPage): Job? {
        val pageIndex = page.index
        // A page another chain is already loading still counts towards this chunk, otherwise the chain moves on
        // and starts the next chunk while it's in flight. Not isActive, which is also false before a claimed job
        // starts.
        val previous = downloadJobs[pageIndex]
        if (previous != null && !previous.isCancelled && !previous.isCompleted) return previous
        if (previous == null && page.status != Page.State.QUEUE && page.status != Page.State.ERROR) return null

        // A cancelled download only puts its page back in the queue once it ends
        val job = scope.launch(start = CoroutineStart.LAZY) {
            previous?.join()
            if (page.status == Page.State.QUEUE || page.status == Page.State.ERROR) internalLoadPage(page)
        }
        val claimed = if (previous == null) {
            downloadJobs.putIfAbsent(pageIndex, job) == null
        } else {
            downloadJobs.replace(pageIndex, previous, job)
        }
        if (!claimed) {
            job.cancel()
            // Another chain claimed it first, so hand back its job and the chunk size keeps bounding how many
            // downloads run at once
            return launchLoadOnce(page)
        }
        job.invokeOnCompletion { downloadJobs.remove(pageIndex, job) }
        job.start()
        return job
    }

    private fun List<ReaderPage>.loadByRollingChunked(
        index: Int,
        chunkStartSize: Int,
        chunkEndSize: Int,
        onNewChunks: (List<List<ReaderPage>>) -> Unit = {},
    ) {
        val items = this
        // When loading ahead isn't allowed, only the pages around the one being read load
        val window = if (canLoadAhead()) items.indices else (index - 1)..(index + LIMITED_PAGES_AHEAD)
        val chunks = buildList {
            items.getOrNull(index)?.let(::add)
            // Next before previous, as reading goes forward
            items.getOrNull(index + 1)?.let(::add)
            items.getOrNull(index - 1)?.let(::add)
            // `items.lastIndex`, not the list being built, whose lastIndex is at most 2 here
            if (index < items.lastIndex - 1) {
                items.subList(index + 2, items.size).let(::addAll)
            }
            if (index > 1) {
                items.subList(0, index - 1).reversed().let(::addAll)
            }
        }
            .filter { it.index in window }
            .rollingChunked(chunkStartSize, chunkEndSize)

        // getPages and selections plan from different threads
        synchronized(chunkProcessLock) {
            // AniTenshi: the old chain stops before its downloads do, else the end of the one it waits for lets it
            // start another page next to the selected one
            chunkProcessJob?.cancel()
            onNewChunks(chunks)
            chunkProcessJob = scope.launch {
                for (chunk in chunks) {
                    val jobs = synchronized(chunkProcessLock) {
                        ensureActive()
                        chunk.mapNotNull { page -> launchLoadOnce(page) }
                    }
                    jobs.joinAll()
                }
            }
        }
    }

    /**
     * Splits the list into chunks with rolling sizes between a starting size and an ending size.
     *
     * The chunking process starts with the given `startSize` and increases by 1 until it reaches
     * the `endSize`, at which point it continues with the `endSize` size for the remaining items.
     */
    private fun <T> List<T>.rollingChunked(startSize: Int, endSize: Int): List<List<T>> {
        // A start size of 0 never advances the index
        require(startSize >= 1) { "startSize must be at least 1, was $startSize" }
        val thisSize = this.size
        val result = ArrayList<List<T>>()
        var chunkSize = startSize
        var index = 0
        while (index < thisSize) {
            val localChunkSize = chunkSize.coerceAtMost(thisSize - index)
            result.add(List(localChunkSize) { this[it + index] })
            index += chunkSize
            if (chunkSize < endSize) chunkSize += 1
        }
        return result
    }

    /**
     * Loads the page, retrieving the image URL and downloading the image if necessary.
     * Downloaded images are stored in the chapter cache.
     *
     * @param page the page whose source image has to be downloaded.
     */
    private suspend fun internalLoadPage(page: ReaderPage, force: Boolean = false) {
        try {
            page.error = null
            if (page.imageUrl.isNullOrEmpty()) {
                page.status = Page.State.LOAD_PAGE
                page.imageUrl = source.getImageUrl(page)
            }
            val imageUrl = page.imageUrl!!

            val file = chapterCache.getImageFile(imageUrl).takeUnless { force } ?: run {
                val live = page.downloadStream
                page.status = Page.State.DOWNLOAD_IMAGE
                try {
                    val imageResponse = source.getImage(page, dataSaver)
                    chapterCache.putImage(imageUrl, imageResponse, live)
                        .also { live?.finish() }
                } catch (e: Throwable) {
                    live?.finish(e)
                    throw e
                }
            }

            page.downloadStream = null
            page.stream = {
                try {
                    file.inputStream()
                } catch (e: FileNotFoundException) {
                    // Gone from the cache since, so it's fetched again and shown once it's back
                    page.status = Page.State.QUEUE
                    launchLoadOnce(page)
                    throw e
                }
            }
            page.status = Page.State.READY
        } catch (e: Throwable) {
            page.downloadStream = null
            // Also when not a CancellationException, as cancelling the call fails its read with an IOException
            if (e is CancellationException || !currentCoroutineContext().isActive) {
                // Chunk chains get cancelled on every page turn, so a cancelled page isn't an error. Put it back in
                // the queue, otherwise it's stuck in a state no later pass will pick up.
                page.status = Page.State.QUEUE
                currentCoroutineContext().ensureActive()
                throw e
            }
            // AniTenshi: the reason used to be dropped here, so the reader could only say "couldn't be loaded"
            logcat(LogPriority.ERROR, e) { "Failed to load page ${page.index + 1} (${page.imageUrl ?: page.url})" }
            page.error = e
            page.status = Page.State.ERROR
        }
    }
}

private const val LIMITED_PAGES_AHEAD = 4
