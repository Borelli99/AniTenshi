package eu.kanade.tachiyomi.data.download.manga

import android.content.Context
import aniyomi.util.DataSaver
import aniyomi.util.DataSaver.Companion.getImage
import com.hippo.unifile.UniFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.entries.manga.model.getComicInfo
import eu.kanade.domain.items.chapter.model.toSChapter
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.download.DownloadNetworkStatus
import eu.kanade.tachiyomi.data.download.DownloadQueueControl
import eu.kanade.tachiyomi.data.download.DownloadTransferMeter
import eu.kanade.tachiyomi.data.download.manga.model.MangaDownload
import eu.kanade.tachiyomi.data.library.manga.MangaLibraryUpdateNotifier
import eu.kanade.tachiyomi.data.notification.NotificationHandler
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.UnmeteredSource
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.storage.DiskUtil
import eu.kanade.tachiyomi.util.storage.DiskUtil.NOMEDIA_FILE
import eu.kanade.tachiyomi.util.storage.renameToOrCopy
import eu.kanade.tachiyomi.util.storage.saveTo
import eu.kanade.tachiyomi.util.system.activeNetworkState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.archive.ZipWriter
import mihon.data.cache.ChapterCache
import nl.adaptivity.xmlutil.serialization.XML
import okhttp3.Response
import okio.Buffer
import okio.ForwardingSource
import okio.Throttler
import okio.buffer
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.core.common.util.system.logcat
import tachiyomi.core.metadata.comicinfo.COMIC_INFO_FILE
import tachiyomi.core.metadata.comicinfo.ComicInfo
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds

/**
 * This class is the one in charge of downloading chapters.
 *
 * Its queue contains the list of chapters to download. In order to download them, the downloader
 * subscription must be running and the list of chapters must be sent to them by [downloadsRelay].
 *
 * The queue manipulation must be done in one thread (currently the main thread) to avoid unexpected
 * behavior, but it's safe to read it from multiple threads.
 */
@Inject
@SingleIn(AppScope::class)
class MangaDownloader(
    private val context: Context,
    private val provider: MangaDownloadProvider,
    private val cache: MangaDownloadCache,
    private val sourceManager: MangaSourceManager,
    private val chapterCache: ChapterCache,
    private val downloadPreferences: DownloadPreferences,
    private val xml: XML,
    private val getCategories: GetMangaCategories,
    private val getMangaTracks: GetMangaTracks,
    private val store: MangaDownloadStore,
    private val notifier: MangaDownloadNotifier,
    // SY -->
    private val sourcePreferences: SourcePreferences,
    private val networkHelper: NetworkHelper,
    // SY <--
) {
    /**
     * Queue where active downloads are kept.
     */
    private val _queueState = MutableStateFlow<List<MangaDownload>>(emptyList())
    val queueState = _queueState.asStateFlow()

    // AniTenshi: waiting for the network, or stopped by it (see MangaDownloadJob)
    private val _networkStatus = MutableStateFlow(DownloadNetworkStatus())
    val networkStatus = _networkStatus.asStateFlow()

    // AniTenshi: the speed of all the chapters downloading at once, for the top of the queue
    private val queueMeter = DownloadTransferMeter()

    /** AniTenshi: a failed download went back in the queue. Only its status changes, so [queueState] doesn't tell. */
    private val requeues = MutableStateFlow(0)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * The throttler used to control the download speed.
     */
    private val throttler = Throttler()
    private var downloaderJob: Job? = null

    /**
     * Whether the downloader is running.
     */
    val isRunning: Boolean
        get() = downloaderJob?.isActive ?: false

    /**
     * Whether the downloader is paused
     */
    @Volatile
    var isPaused: Boolean = false

    /**
     * Restores the queue saved by [store] when the app last ran.
     */
    private val restoreJob = scope.launch {
        val chapters = async { store.restore() }
        addAllToQueue(chapters.await())
    }

    /**
     * Suspends until the saved queue has been restored, which waits for the sources to load.
     */
    suspend fun awaitQueueRestored() {
        restoreJob.join()
    }

    /**
     * Starts the downloader. It doesn't do anything if it's already running or there isn't anything
     * to download.
     *
     * @return true if the downloader is started, false otherwise.
     */
    fun start(): Boolean {
        if (isRunning || queueState.value.isEmpty()) {
            return false
        }

        val pending = queueState.value.filter { it.status != MangaDownload.State.DOWNLOADED }
        pending.forEach { if (it.status != MangaDownload.State.QUEUE) it.status = MangaDownload.State.QUEUE }

        isPaused = false

        clearNetworkStatus()
        queueMeter.reset()
        launchDownloaderJob()

        return pending.isNotEmpty()
    }

    /** AniTenshi: how fast the queue downloads, null while that can't be told (see [DownloadTransferMeter]). */
    fun queueSpeed(): Long? = if (isRunning) queueMeter.snapshot()?.bytesPerSecond else null

    /**
     * Stops the downloader.
     */
    fun stop(reason: String? = null) {
        cancelDownloaderJob()
        queueState.value
            .filter { it.status == MangaDownload.State.DOWNLOADING }
            .forEach { it.status = MangaDownload.State.ERROR }

        if (reason != null) {
            notifier.onWarning(reason)
            return
        }

        clearNetworkStatus()

        if (isPaused && queueState.value.isNotEmpty()) {
            notifier.onPaused()
        } else {
            notifier.onComplete()
        }

        isPaused = false

        // AniTenshi: also drops the job that waits for the network to start the queue again
        MangaDownloadJob.stop(context)
    }

    /**
     * Pauses the downloader
     */
    fun pause() {
        cancelDownloaderJob()
        queueState.value
            .filter { it.status == MangaDownload.State.DOWNLOADING }
            .forEach { it.status = MangaDownload.State.QUEUE }
        isPaused = true
    }

    /**
     * Removes everything from the queue.
     */
    fun clearQueue() {
        cancelDownloaderJob()
        clearNetworkStatus()

        internalClearQueue()
        notifier.dismissProgress()
    }

    /**
     * AniTenshi: the network went away while downloading ([waiting]) or came back. The chapters wait for it
     * meanwhile (see [waitedForNetwork]): the queue and the notification say so.
     */
    fun setWaitingForNetwork(waiting: Boolean) {
        notifier.waitingForNetwork = waiting
        _networkStatus.update { status ->
            when {
                waiting -> status.copy(state = DownloadNetworkStatus.State.WAITING)
                status.state == DownloadNetworkStatus.State.WAITING -> DownloadNetworkStatus()
                else -> status
            }
        }
        // The notification only changes when a page is done, so it's brought up to date here.
        queueState.value
            .firstOrNull { it.status == MangaDownload.State.DOWNLOADING && !it.pages.isNullOrEmpty() }
            ?.let { notifier.onProgressChange(it) }
    }

    /**
     * AniTenshi: stops because there's no network (or no Wi-Fi with [noWifi]). Unlike episodes, chapters
     * aren't marked as failed nor started over: the pages already saved stay, and the chapter goes on from
     * there when the queue starts again.
     */
    fun stopForNetwork(noWifi: Boolean) {
        cancelDownloaderJob()
        queueState.value
            .filter { it.status == MangaDownload.State.DOWNLOADING }
            .forEach { it.status = MangaDownload.State.QUEUE }
        notifier.waitingForNetwork = false
        _networkStatus.value = DownloadNetworkStatus(
            state = if (noWifi) DownloadNetworkStatus.State.NO_WIFI else DownloadNetworkStatus.State.OFFLINE,
        )
        notifier.onStoppedByNetwork(noWifi = noWifi)
    }

    private fun clearNetworkStatus() {
        notifier.waitingForNetwork = false
        _networkStatus.value = DownloadNetworkStatus()
    }

    /**
     * AniTenshi: the queue can't run now. A job that started by itself with the app in the background (the
     * network came back, or the app had been closed or updated) didn't get the foreground service from
     * Android 12+, and without it the system stops the downloads after a few minutes. The queue stays stopped
     * and its notification asks to tap it to go on (the pages already saved stay).
     *
     * @return false if there's nothing to download.
     */
    fun waitForUser(networkBack: Boolean): Boolean {
        if (isRunning || queueState.value.none { it.status != MangaDownload.State.DOWNLOADED }) return false
        clearNetworkStatus()
        if (networkBack) notifier.onNetworkBack() else notifier.onPaused()
        return true
    }

    /** AniTenshi: what the download jobs use to run the queue (see DownloadQueueRunner). */
    internal val queueControl: DownloadQueueControl = object : DownloadQueueControl {
        override val isRunning get() = this@MangaDownloader.isRunning
        override suspend fun awaitQueueRestored() = this@MangaDownloader.awaitQueueRestored()
        override fun start() = this@MangaDownloader.start()
        override fun stop() = this@MangaDownloader.stop()
        override fun setWaitingForNetwork(waiting: Boolean) = this@MangaDownloader.setWaitingForNetwork(waiting)
        override fun stopForNetwork(noWifi: Boolean) = this@MangaDownloader.stopForNetwork(noWifi)
        override fun waitForUser(networkBack: Boolean) = this@MangaDownloader.waitForUser(networkBack)
        override val progressNotification get() = notifier.progressNotification
        override fun jobNotification() = notifier.jobNotification()
    }

    /**
     * AniTenshi: whether [error] came from the network going away. If so, this waits until the network is
     * back and returns true, so the caller tries again without counting a failure; if it's gone for too long,
     * the job stops the downloader meanwhile (see [stopForNetwork]). The short pause first gives Android time
     * to notice that the network is gone, since a request can fail a moment before.
     */
    private suspend fun waitedForNetwork(error: Throwable): Boolean {
        if (error is CancellationException) return false
        delay(NETWORK_CHECK_DELAY)
        if (context.activeNetworkState().isOnline) return false
        while (!context.activeNetworkState().isOnline) delay(1.seconds)
        return true
    }

    /** AniTenshi: runs [block], and again once the network is back if it failed because it went away. */
    private suspend fun <T> retryWhenNetworkBack(block: suspend () -> T): T {
        while (true) {
            try {
                return block()
            } catch (e: Throwable) {
                if (!waitedForNetwork(e)) throw e
            }
        }
    }

    /**
     * Prepares the subscriptions to start downloading.
     */
    private fun launchDownloaderJob() {
        if (isRunning) return

        val previousJob = downloaderJob
        downloaderJob = scope.launchIO {
            withContext(NonCancellable) { previousJob?.join() }

            val activeDownloadsFlow = combine(
                queueState,
                downloadPreferences.parallelSourceLimit.changes(),
                requeues,
            ) { a, b, _ -> a to b }.transformLatest { (queue, parallelCount) ->
                while (true) {
                    val activeDownloads = queue.asSequence()
                        .filter { it.status.value <= MangaDownload.State.DOWNLOADING.value }
                        .groupBy { it.source }
                        .toList()
                        .take(parallelCount)
                        .map { (_, downloads) -> downloads.first() }
                    emit(activeDownloads)

                    if (activeDownloads.isEmpty()) break
                    val activeDownloadsErroredFlow =
                        combine(activeDownloads.map(MangaDownload::statusFlow)) { states ->
                            states.contains(MangaDownload.State.ERROR)
                        }.filter { it }
                    activeDownloadsErroredFlow.first()
                }
            }.distinctUntilChanged()

            // Use supervisorScope to cancel child jobs when the downloader job is cancelled
            supervisorScope {
                val sourceJobs = mutableMapOf<HttpSource, Job>()
                val downloadJobs = ConcurrentHashMap<MangaDownload, Job>()

                launch {
                    queueState.collect { queue ->
                        downloadJobs.keys.filter { it !in queue }.forEach { downloadJobs.remove(it)?.cancel() }
                    }
                }

                activeDownloadsFlow.collectLatest { activeDownloads ->
                    val activeSources = activeDownloads.map { it.source }
                    val sourceJobsToStop = sourceJobs.filter { it.key !in activeSources }
                    sourceJobsToStop.forEach { (source, job) ->
                        job.cancel()
                        sourceJobs.remove(source)
                        // AniTenshi: still queued (another source moved ahead of it), as in pause()
                        queueState.value
                            .filter { it.source == source && it.status == MangaDownload.State.DOWNLOADING }
                            .forEach { it.status = MangaDownload.State.QUEUE }
                    }

                    val sourcesToStart = activeSources.filter { it !in sourceJobs }
                    sourcesToStart.forEach { source ->
                        sourceJobs[source] = launchSourceJob(source, downloadJobs)
                    }
                }
            }
        }
    }

    /**
     * Downloads the queued chapters of [source] in queue order. They share the source's page slots, and the next
     * chapter starts once every page of the current one has a slot, so slots don't sit idle while a chapter's last
     * pages finish and it's archived.
     */
    private fun CoroutineScope.launchSourceJob(
        source: HttpSource,
        downloadJobs: MutableMap<MangaDownload, Job>,
    ) = launchIO {
        val slots = Semaphore(downloadPreferences.parallelPageLimit.get())
        while (true) {
            val download = combine(queueState, requeues) { queue, _ -> queue }
                .map { queue ->
                    queue.firstOrNull {
                        it.source == source &&
                            (it.status == MangaDownload.State.QUEUE || it.status == MangaDownload.State.DOWNLOADING) &&
                            it !in downloadJobs
                    }
                }
                .filterNotNull()
                .first()
            val pagesStarted = CompletableDeferred<Unit>()
            val job = launchDownloadJob(download, slots, pagesStarted)
            downloadJobs[download] = job
            // A job canceled before it starts never runs its body, which would leave this source waiting forever
            job.invokeOnCompletion {
                downloadJobs.remove(download, job)
                pagesStarted.complete(Unit)
            }
            pagesStarted.await()
        }
    }

    private fun CoroutineScope.launchDownloadJob(
        download: MangaDownload,
        slots: Semaphore,
        pagesStarted: CompletableDeferred<Unit>,
    ) = launchIO {
        try {
            downloadChapter(download, slots, pagesStarted)

            // Remove successful download from queue
            if (download.status == MangaDownload.State.DOWNLOADED) {
                removeFromQueue(download)
            }
            if (areAllDownloadsFinished()) {
                stop()
            }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            logcat(LogPriority.ERROR, e)
            notifier.onError(e.message)
            stop()
        }
    }

    /**
     * Destroys the downloader subscriptions.
     */
    private fun cancelDownloaderJob() {
        downloaderJob?.cancel()
    }

    /**
     * Creates a download object for every chapter and adds them to the downloads queue.
     *
     * @param manga the manga of the chapters to download.
     * @param chapters the list of chapters to download.
     * @param autoStart whether to start the downloader after enqueing the chapters.
     * @return true if the downloader should be started.
     */
    suspend fun queueChapters(manga: Manga, chapters: List<Chapter>, autoStart: Boolean): Boolean {
        if (chapters.isEmpty()) return false

        val source = sourceManager.get(manga.source) as? HttpSource ?: return false
        val wasEmpty = queueState.value.isEmpty()
        val chaptersToQueue = withContext(Dispatchers.IO) {
            val downloadedChapterIds = provider.findDownloadedChapterIds(chapters, manga, source)
            val queuedChapterIds = queueState.value.mapTo(HashSet()) { it.chapter.id }
            chapters
                .filter { it.id !in downloadedChapterIds }
                .asSequence()
                .sortedByDescending { it.sourceOrder }
                .filter { it.id !in queuedChapterIds }
                .map { MangaDownload(source, manga, it) }
                .toList()
        }

        if (chaptersToQueue.isNotEmpty()) {
            addAllToQueue(chaptersToQueue)

            // Start downloader if needed
            if (autoStart && wasEmpty) {
                val queuedDownloads = queueState.value.count { it: MangaDownload -> it.source !is UnmeteredSource }
                val maxDownloadsFromSource = queueState.value
                    .groupBy { it.source }
                    .filterKeys { it !is UnmeteredSource }
                    .maxOfOrNull { it.value.size }
                    ?: 0
                if (
                    queuedDownloads > DOWNLOADS_QUEUED_WARNING_THRESHOLD ||
                    maxDownloadsFromSource > CHAPTERS_PER_SOURCE_QUEUE_WARNING_THRESHOLD
                ) {
                    notifier.onWarning(
                        context.stringResource(AYMR.strings.download_queue_size_warning),
                        WARNING_NOTIF_TIMEOUT_MS,
                        NotificationHandler.openUrl(context, MangaLibraryUpdateNotifier.HELP_WARNING_URL),
                    )
                }
                return true
            }
        }
        return false
    }

    /**
     * Downloads a chapter.
     *
     * @param download the chapter to be downloaded.
     * @param slots the page download slots of the chapter's source.
     * @param pagesStarted completed once every page has a slot.
     */
    private suspend fun downloadChapter(
        download: MangaDownload,
        slots: Semaphore,
        pagesStarted: CompletableDeferred<Unit>,
    ) {
        val mangaDir = provider.getMangaDir(download.manga.title, download.source)

        val availSpace = DiskUtil.getAvailableStorageSpace(mangaDir)
        if (availSpace != -1L && availSpace < MIN_DISK_SPACE) {
            download.status = MangaDownload.State.ERROR
            notifier.onError(
                context.stringResource(AYMR.strings.download_insufficient_space),
                download.chapter.name,
                download.manga.title,
                download.manga.id,
            )
            return
        }

        val chapterDirname = provider.getChapterDirName(
            download.chapter.name,
            download.chapter.scanlator,
            download.chapter.url,
        )

        // Being stopped after the download is moved into place but before it's indexed leaves a finished download
        // on disk that is still queued, and downloading it again would save a second copy next to it
        if (mangaDir.findFile("$chapterDirname.cbz") != null || mangaDir.findFile(chapterDirname) != null) {
            mangaDir.findFile(chapterDirname + TMP_DIR_SUFFIX)?.delete()
            cache.addChapter(chapterDirname, mangaDir, download.manga)
            download.status = MangaDownload.State.DOWNLOADED
            return
        }

        val tmpDir = mangaDir.createDirectory(chapterDirname + TMP_DIR_SUFFIX)!!

        try {
            // If the page list already exists, start from the file
            val pageList = download.pages ?: run {
                // Otherwise, pull page list from network and add them to download object
                // AniTenshi: if the network goes away, wait for it instead of failing the chapter
                val pages = retryWhenNetworkBack { download.source.getPageList(download.chapter.toSChapter()) }

                if (pages.isEmpty()) {
                    throw Exception(context.stringResource(MR.strings.page_list_empty_error))
                }
                // Don't trust index from source
                val reIndexedPages = pages.mapIndexed { index, page ->
                    Page(
                        index,
                        page.url,
                        page.imageUrl,
                        page.uri,
                    )
                }
                download.pages = reIndexedPages
                reIndexedPages
            }

            val dataSaver = if (sourcePreferences.dataSaverDownloader.get()) {
                DataSaver(download.source, sourcePreferences, networkHelper)
            } else {
                DataSaver.NoOp
            }

            // Delete all temporary (unfinished) files
            tmpDir.listFiles()
                ?.filter { it.name?.endsWith(".tmp") == true }
                ?.forEach { it.delete() }

            download.status = MangaDownload.State.DOWNLOADING
            // AniTenshi: the speed of an earlier attempt doesn't count anymore
            download.transferMeter.reset()

            // Start downloading images, consider we can have downloaded images already
            coroutineScope {
                pageList.forEach { page ->
                    slots.acquire()
                    // Released on completion, since a page canceled before it starts never runs its body
                    launch(Dispatchers.IO) {
                        if (page.imageUrl.isNullOrEmpty()) {
                            page.status = Page.State.LOAD_PAGE
                            try {
                                page.imageUrl = retryWhenNetworkBack { download.source.getImageUrl(page) }
                            } catch (e: Throwable) {
                                page.status = Page.State.ERROR
                            }
                        }

                        getOrDownloadImage(page, download, tmpDir, dataSaver)
                        notifier.onProgressChange(download)
                    }.invokeOnCompletion { slots.release() }
                }
                pagesStarted.complete(Unit)
            }

            // Do after download completes
            if (!isDownloadSuccessful(download, tmpDir)) {
                download.status = MangaDownload.State.ERROR
                return
            }

            createComicInfoFile(
                tmpDir,
                download.manga,
                download.chapter,
                download.source,
            )

            // Canceled halfway, a chapter would be left on disk without being indexed, or as an unfinished archive
            withContext(NonCancellable) {
                // Only rename the directory if it's downloaded
                val chapterDir = if (downloadPreferences.saveChaptersAsCBZ.get()) {
                    archiveChapter(mangaDir, chapterDirname, tmpDir)
                    tmpDir
                } else {
                    tmpDir.renameToOrCopy(chapterDirname)
                        ?: throw IOException("Failed to move ${tmpDir.name} to $chapterDirname")
                }
                cache.addChapter(chapterDirname, mangaDir, download.manga)

                DiskUtil.createNoMediaFile(chapterDir, context)
            }

            download.status = MangaDownload.State.DOWNLOADED
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            // If the page list threw, it will resume here
            logcat(LogPriority.ERROR, error)
            download.status = MangaDownload.State.ERROR
            notifier.onError(error.message, download.chapter.name, download.manga.title, download.manga.id)
        }
    }

    /**
     * Gets the image from the filesystem if it exists or downloads it otherwise.
     *
     * @param page the page to download.
     * @param download the download of the page.
     * @param tmpDir the temporary directory of the download.
     */
    private suspend fun getOrDownloadImage(
        page: Page,
        download: MangaDownload,
        tmpDir: UniFile,
        dataSaver: DataSaver,
    ) {
        // If the image URL is empty, do nothing
        if (page.imageUrl == null) {
            return
        }

        val digitCount = (download.pages?.size ?: 0).toString().length.coerceAtLeast(3)
        val filename = "%0${digitCount}d".format(Locale.ENGLISH, page.number)

        // Try to find the image file
        val imageFile = tmpDir.listFiles()?.firstOrNull {
            isDownloadedPageImage(it.name ?: return@firstOrNull false, filename)
        }

        try {
            // If the image is already downloaded, do nothing. Otherwise download from network
            val file = when {
                imageFile != null -> imageFile

                else -> copyImageFromCache(page.imageUrl!!, tmpDir, filename)
                    ?: downloadImage(page, download.source, tmpDir, filename, dataSaver) { count ->
                        download.transferMeter.addBytes(count)
                        queueMeter.addBytes(count)
                    }
            }

            // When the page is ready, set page path, progress (just in case) and status
            page.uri = file.uri
            page.progress = 100
            page.status = Page.State.READY
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            // A cancelled image call fails its read with an IOException
            currentCoroutineContext().ensureActive()
            // Mark this page as error and allow to download the remaining
            page.progress = 0
            page.status = Page.State.ERROR
            notifier.onError(e.message, download.chapter.name, download.manga.title, download.manga.id)
        }
    }

    /**
     * Downloads the image from network to a file in tmpDir.
     *
     * @param page the page to download.
     * @param source the source of the page.
     * @param tmpDir the temporary directory of the download.
     * @param filename the filename of the image.
     * @param onBytes AniTenshi: called with each count of bytes read from the network, for the download speed.
     */
    private suspend fun downloadImage(
        page: Page,
        source: HttpSource,
        tmpDir: UniFile,
        filename: String,
        dataSaver: DataSaver,
        onBytes: (Long) -> Unit,
    ): UniFile {
        page.status = Page.State.DOWNLOAD_IMAGE
        page.progress = 0
        var failures = 0
        return flow {
            val file = tmpDir.findFile("$filename.tmp")
                ?: tmpDir.createFile("$filename.tmp")!!

            val image = try {
                source.getImage(page, dataSaver, file.length()).use {
                    throttler.apply {
                        bytesPerSecond(downloadPreferences.downloadSpeedLimit.get().toLong() * 1024)
                    }
                    // AniTenshi: counts the bytes as they arrive
                    val countedSource = object : ForwardingSource(it.body.source()) {
                        override fun read(sink: Buffer, byteCount: Long): Long {
                            val read = super.read(sink, byteCount)
                            if (read > 0) onBytes(read)
                            return read
                        }
                    }
                    val throttledSource = throttler.source(countedSource).buffer()
                    throttledSource.saveTo(
                        // If the server supports partial downloads (HTTP 206),
                        // append to the existing file.
                        // Otherwise, start from scratch and overwrite the file.
                        stream = file.openOutputStream(it.code == 206),
                    )
                    val extension = getImageExtension(it, file)
                    file.renameToOrCopy("$filename.$extension") ?: file
                }
            } catch (e: HttpException) {
                if (e.code == 416) {
                    file.delete()
                }
                throw e
            }
            emit(image)
        }
            // Retry 3 times, waiting 2, 4 and 8 seconds between attempts.
            // AniTenshi: a page that fails because the network went away waits for it to come back instead,
            // without using up its retries, and goes on from what it had saved.
            .retryWhen { cause, _ ->
                when {
                    waitedForNetwork(cause) -> true
                    failures < 3 -> {
                        delay((2L shl failures).seconds)
                        failures++
                        true
                    }
                    else -> false
                }
            }
            .flowOn(Dispatchers.IO)
            .first()
    }

    /**
     * Copies the image from cache to file in tmpDir, or returns null when it isn't cached.
     *
     * @param imageUrl the url of the image.
     * @param tmpDir the temporary directory of the download.
     * @param filename the filename of the image.
     */
    private suspend fun copyImageFromCache(imageUrl: String, tmpDir: UniFile, filename: String): UniFile? {
        val tmpFile = chapterCache.openImage(imageUrl)?.use { input ->
            // Delete temp file if it exists
            tmpDir.findFile("$filename.tmp")?.delete()
            tmpDir.createFile("$filename.tmp")!!.also { tmpFile ->
                tmpFile.openOutputStream().use { output ->
                    input.copyTo(output)
                }
            }
        } ?: return null
        chapterCache.removeImage(imageUrl)
        val extension = tmpFile.openInputStream().use { ImageUtil.findImageType(it) } ?: return tmpFile
        return tmpFile.renameToOrCopy("$filename.${extension.extension}") ?: tmpFile
    }

    /**
     * Returns the extension of the downloaded image from the network response, or if it's null,
     * analyze the file. If everything fails, assume it's a jpg.
     *
     * @param response the network response of the image.
     * @param file the file where the image is already downloaded.
     */
    private fun getImageExtension(response: Response, file: UniFile): String {
        val mime = response.body.contentType()?.run { if (type == "image") "image/$subtype" else null }
        return ImageUtil.getExtensionFromMimeType(mime) { file.openInputStream() }
    }

    /**
     * Checks if the download was successful.
     *
     * @param download the download to check.
     * @param tmpDir the directory where the download is currently stored.
     */
    private fun isDownloadSuccessful(
        download: MangaDownload,
        tmpDir: UniFile,
    ): Boolean {
        // Page list hasn't been initialized
        val downloadPageCount = download.pages?.size ?: return false
        // Ensure that all pages have been downloaded
        if (download.downloadedImages != downloadPageCount) {
            return false
        }
        // Ensure that the chapter folder has all the pages
        val downloadedImagesCount = tmpDir.listFiles().orEmpty().count {
            val fileName = it.name.orEmpty()
            when {
                fileName in listOf(COMIC_INFO_FILE, NOMEDIA_FILE) -> false

                fileName.endsWith(".tmp") -> false

                // Only count the first split page and not the others
                fileName.contains("__") && !fileName.endsWith("__001.jpg") -> false

                else -> true
            }
        }
        return downloadedImagesCount == downloadPageCount
    }

    /**
     * Checks if the file name matches a downloaded page image.
     *
     * @param fileName Name of the file to check
     * @param pagePrefix Expected page prefix (e.g., "001")
     */
    private fun isDownloadedPageImage(fileName: String, pagePrefix: String): Boolean =
        !fileName.endsWith(".tmp") && (
            fileName.startsWith("$pagePrefix.") ||
                fileName.startsWith("${pagePrefix}__001.")
            )

    /**
     * Archive the chapter pages as a CBZ.
     */
    private fun archiveChapter(
        mangaDir: UniFile,
        dirname: String,
        tmpDir: UniFile,
    ) {
        // A leftover archive from an interrupted run would make the file system name the new one "<name> (1)"
        mangaDir.findFile("$dirname.cbz$TMP_DIR_SUFFIX")?.delete()
        val zip = mangaDir.createFile("$dirname.cbz$TMP_DIR_SUFFIX")!!
        ZipWriter(context, zip).use { writer ->
            tmpDir.listFiles()?.forEach { file ->
                writer.write(file)
            }
        }
        zip.renameToOrCopy("$dirname.cbz")
            ?: throw IOException("Failed to move ${zip.name} to $dirname.cbz")
        tmpDir.delete()
    }

    /**
     * Creates a ComicInfo.xml file inside the given directory.
     */
    private suspend fun createComicInfoFile(
        dir: UniFile,
        manga: Manga,
        chapter: Chapter,
        source: HttpSource,
    ) {
        val categories = getCategories.await(manga.id).map { it.name.trim() }.takeUnless { it.isEmpty() }
        val urls = getMangaTracks.await(manga.id)
            .mapNotNull { track ->
                track.remoteUrl.takeUnless { url -> url.isBlank() }?.trim()
            }
            .plus(source.getChapterUrl(chapter.toSChapter()).trim())
            .distinct()

        val comicInfo = getComicInfo(
            manga,
            chapter,
            urls,
            categories,
            source.name,
        )

        // Remove the old file
        dir.findFile(COMIC_INFO_FILE)?.delete()
        dir.createFile(COMIC_INFO_FILE)!!.openOutputStream().use {
            val comicInfoString = xml.encodeToString(ComicInfo.serializer(), comicInfo)
            it.write(comicInfoString.toByteArray())
        }
    }

    /**
     * Returns true if all the queued downloads are in DOWNLOADED or ERROR state.
     */
    private fun areAllDownloadsFinished(): Boolean {
        return queueState.value.none { it.status.value <= MangaDownload.State.DOWNLOADING.value }
    }

    private fun addAllToQueue(downloads: List<MangaDownload>) {
        _queueState.update {
            downloads.forEach { download ->
                download.status = MangaDownload.State.QUEUE
            }
            store.addAll(downloads)
            it + downloads
        }
    }

    private fun removeFromQueue(download: MangaDownload) {
        _queueState.update {
            store.remove(download)
            if (download.status == MangaDownload.State.DOWNLOADING || download.status == MangaDownload.State.QUEUE) {
                download.status = MangaDownload.State.NOT_DOWNLOADED
            }
            it - download
        }
    }

    private inline fun removeFromQueueIf(predicate: (MangaDownload) -> Boolean) {
        _queueState.update { queue ->
            val downloads = queue.filter { predicate(it) }
            store.removeAll(downloads)
            downloads.forEach { download ->
                if (download.status == MangaDownload.State.DOWNLOADING ||
                    download.status == MangaDownload.State.QUEUE
                ) {
                    download.status = MangaDownload.State.NOT_DOWNLOADED
                }
            }
            queue - downloads
        }
    }

    fun removeFromQueue(chapters: List<Chapter>) {
        val chapterIds = chapters.map { it.id }
        removeFromQueueIf { it.chapter.id in chapterIds }
        stopIfFinished()
    }

    fun removeFromQueue(manga: Manga) {
        removeFromQueueIf { it.manga.id == manga.id }
        stopIfFinished()
    }

    /**
     * AniTenshi: a cancelled chapter doesn't stop the downloader as a finished one does. With nothing left, or only
     * failed chapters, it would keep running with nothing to download.
     */
    private fun stopIfFinished() {
        if (isRunning && areAllDownloadsFinished()) stop()
    }

    private fun internalClearQueue() {
        _queueState.update {
            it.forEach { download ->
                if (download.status == MangaDownload.State.DOWNLOADING ||
                    download.status == MangaDownload.State.QUEUE
                ) {
                    download.status = MangaDownload.State.NOT_DOWNLOADED
                }
            }
            store.clear()
            emptyList()
        }
    }

    /**
     * AniTenshi: puts a failed download back in the queue while the others keep running. Changing the queue used to
     * restart it all, failed downloads included; now they stay failed unless one of them is asked for again.
     */
    fun requeueFailed(download: MangaDownload) {
        if (download.status != MangaDownload.State.ERROR) return
        download.status = MangaDownload.State.QUEUE
        requeues.update { it + 1 }
    }

    /**
     * Sets the queue to [downloads]. The downloads still in it keep running, so reordering the queue, as the reader
     * does when it's closed, doesn't cancel and restart every chapter being downloaded.
     */
    fun updateQueue(downloads: List<MangaDownload>) {
        if (downloads.isEmpty()) {
            clearQueue()
            stop()
            return
        }

        _queueState.update { queue ->
            val kept = downloads.toSet()
            val queued = queue.toSet()
            queue.filter { it !in kept }.forEach { download ->
                if (download.status == MangaDownload.State.DOWNLOADING ||
                    download.status == MangaDownload.State.QUEUE
                ) {
                    download.status = MangaDownload.State.NOT_DOWNLOADED
                }
            }
            downloads.filter { it !in queued }.forEach { it.status = MangaDownload.State.QUEUE }
            store.clear()
            store.addAll(downloads)
            downloads
        }
    }

    companion object {
        const val TMP_DIR_SUFFIX = "_tmp"
        const val WARNING_NOTIF_TIMEOUT_MS = 30_000L
        const val CHAPTERS_PER_SOURCE_QUEUE_WARNING_THRESHOLD = 15
        private const val DOWNLOADS_QUEUED_WARNING_THRESHOLD = 30
    }
}

// Arbitrary minimum required space to start a download: 200 MB
private const val MIN_DISK_SPACE = 200L * 1024 * 1024

// AniTenshi: how long a failed request waits before checking whether the network went away
private val NETWORK_CHECK_DELAY = 2.seconds
