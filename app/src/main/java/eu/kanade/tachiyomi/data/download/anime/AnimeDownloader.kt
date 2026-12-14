package eu.kanade.tachiyomi.data.download.anime

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri
import aniyomi.core.common.torrent.TorrentPreferences
import aniyomi.core.common.torrent.TorrentServerApi
import aniyomi.core.common.torrent.TorrentServerUtils
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.Level
import com.arthenica.ffmpegkit.LogCallback
import com.arthenica.ffmpegkit.LogRedirectionStrategy
import com.arthenica.ffmpegkit.StatisticsCallback
import com.hippo.unifile.UniFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.animesource.UnmeteredSource
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.DownloadNetworkStatus
import eu.kanade.tachiyomi.data.download.DownloadQueueControl
import eu.kanade.tachiyomi.data.download.DownloadTransferMeter
import eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload
import eu.kanade.tachiyomi.data.library.anime.AnimeLibraryUpdateNotifier
import eu.kanade.tachiyomi.data.notification.NotificationHandler
import eu.kanade.tachiyomi.data.player.service.SourceServerLeases
import eu.kanade.tachiyomi.data.torrent.service.TorrentServerService
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.player.cache.VideoCacheProxy
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import eu.kanade.tachiyomi.ui.player.loader.EpisodeLoader
import eu.kanade.tachiyomi.ui.player.loader.HosterLoader
import eu.kanade.tachiyomi.util.storage.DiskUtil
import eu.kanade.tachiyomi.util.storage.renameToOrCopy
import eu.kanade.tachiyomi.util.storage.toFFmpegString
import eu.kanade.tachiyomi.util.system.activeNetworkState
import eu.kanade.tachiyomi.util.system.copyToClipboard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.storage.extension
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.minutes

/**
 * This class is the one in charge of downloading episodes.
 *
 * Its queue contains the list of episodes to download. In order to download them, the downloader
 * subscription must be running and the list of episodes must be sent to them by [downloaderJob].
 *
 * The queue manipulation must be done in one thread (currently the main thread) to avoid unexpected
 * behavior, but it's safe to read it from multiple threads.
 */
@Inject
@SingleIn(AppScope::class)
class AnimeDownloader(
    private val context: Context,
    private val provider: AnimeDownloadProvider,
    private val cache: AnimeDownloadCache,
    private val sourceManager: AnimeSourceManager,
    private val torrentServerApi: TorrentServerApi,
    private val torrentServerUtils: TorrentServerUtils,
    private val torrentPreferences: TorrentPreferences,
    private val store: AnimeDownloadStore,
    private val notifier: AnimeDownloadNotifier,
    private val preferences: DownloadPreferences,
) {
    /**
     * Queue where active downloads are kept.
     */
    private val _queueState = MutableStateFlow<List<AnimeDownload>>(emptyList())
    val queueState = _queueState.asStateFlow()

    // AniTenshi: waiting for the network, or stopped by it (see AnimeDownloadJob)
    private val _networkStatus = MutableStateFlow(DownloadNetworkStatus())
    val networkStatus = _networkStatus.asStateFlow()

    // AniTenshi: the speed of all the episodes downloading at once, for the top of the queue
    private val queueMeter = DownloadTransferMeter()

    /** AniTenshi: a failed download went back in the queue. Only its status changes, so [queueState] doesn't tell. */
    private val requeues = MutableStateFlow(0)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Where FFmpeg writes downloads to a document tree (see [FFmpegOutputCache]). Not in a cache
     * directory: the system deletes files there when storage runs low, even while FFmpeg writes them.
     */
    private val ffmpegOutputCache by lazy {
        FFmpegOutputCache(File(context.getExternalFilesDir(null) ?: context.filesDir, "ffmpeg_tmp"))
    }

    /** Held while an episode downloads, see [launchDownloadJob]. */
    private val episodeLocks = ConcurrentHashMap<Long, Mutex>()

    /**
     * Job object for download queue management
     */
    private var downloaderJob: Job? = null

    /**
     * Whether the downloader is running.
     */
    val isRunning: Boolean
        get() = downloaderJob?.isActive ?: false

    /**
     * Restores the queue saved by [store] when the app last ran.
     */
    private val restoreJob = scope.launch {
        val episodes = async { store.restore() }
        addAllToQueue(episodes.await())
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

        val pending = queueState.value.filter { it.status != AnimeDownload.State.DOWNLOADED }
        pending.forEach { if (it.status != AnimeDownload.State.QUEUE) it.status = AnimeDownload.State.QUEUE }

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
            .filter { it.status == AnimeDownload.State.DOWNLOADING }
            .forEach { it.status = AnimeDownload.State.ERROR }

        if (reason != null) {
            // AniTenshi: the progress notification ("Downloading 27%") stayed next to the warning.
            notifier.dismissProgress()
            notifier.onWarning(reason)
            return
        }

        clearNetworkStatus()

        if (queueState.value.isNotEmpty()) {
            notifier.onPaused()
        } else {
            notifier.onComplete()
        }

        AnimeDownloadJob.stop(context)
    }

    /**
     * Pauses the downloader
     */
    fun pause() {
        cancelDownloaderJob()
        queueState.value
            .filter { it.status == AnimeDownload.State.DOWNLOADING }
            .forEach { it.status = AnimeDownload.State.QUEUE }
    }

    /**
     * Removes everything from the queue.
     */
    fun clearQueue() {
        cancelDownloaderJob()
        clearNetworkStatus()

        val episodeIds = queueState.value.map { it.episode.id }
        internalClearQueue()
        episodeIds.forEach(ffmpegOutputCache::delete)
        notifier.dismissProgress()
    }

    /**
     * AniTenshi: the network went away while downloading ([waiting]) or came back. The downloads go on
     * meanwhile: the queue and the notification say they're waiting for the network.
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
    }

    /**
     * AniTenshi: stops because there's no network (or no Wi-Fi with [noWifi]). FFmpeg can't go on with a
     * half-written file, so what was downloading starts over when the queue starts again.
     */
    fun stopForNetwork(noWifi: Boolean) {
        cancelDownloaderJob()
        val interrupted = queueState.value.filter { it.status == AnimeDownload.State.DOWNLOADING }
        interrupted.forEach { it.status = AnimeDownload.State.QUEUE }
        notifier.waitingForNetwork = false
        _networkStatus.value = DownloadNetworkStatus(
            state = if (noWifi) DownloadNetworkStatus.State.NO_WIFI else DownloadNetworkStatus.State.OFFLINE,
            interruptedEpisodeIds = interrupted.map { it.episode.id }.toSet(),
        )
        notifier.onStoppedByNetwork(noWifi = noWifi, interrupted = interrupted.isNotEmpty())
    }

    private fun clearNetworkStatus() {
        notifier.waitingForNetwork = false
        _networkStatus.value = DownloadNetworkStatus()
    }

    /**
     * AniTenshi: the queue can't run now. A job that started by itself with the app in the background (the
     * network came back, or the app had been closed or updated) didn't get the foreground service from
     * Android 12+, and without it the system stops the downloads after a few minutes, leaving an episode half
     * done. The queue stays stopped and its notification asks to tap it to go on.
     *
     * @return false if there's nothing to download.
     */
    fun waitForUser(networkBack: Boolean): Boolean {
        if (isRunning || queueState.value.none { it.status != AnimeDownload.State.DOWNLOADED }) return false
        clearNetworkStatus()
        if (networkBack) notifier.onNetworkBack() else notifier.onPaused()
        return true
    }

    /** AniTenshi: what the download jobs use to run the queue (see DownloadQueueRunner). */
    internal val queueControl: DownloadQueueControl = object : DownloadQueueControl {
        override val isRunning get() = this@AnimeDownloader.isRunning
        override suspend fun awaitQueueRestored() = this@AnimeDownloader.awaitQueueRestored()
        override fun start() = this@AnimeDownloader.start()
        override fun stop() = this@AnimeDownloader.stop()
        override fun setWaitingForNetwork(waiting: Boolean) = this@AnimeDownloader.setWaitingForNetwork(waiting)
        override fun stopForNetwork(noWifi: Boolean) = this@AnimeDownloader.stopForNetwork(noWifi)
        override fun waitForUser(networkBack: Boolean) = this@AnimeDownloader.waitForUser(networkBack)
        override val progressNotification get() = notifier.progressNotification
        override fun jobNotification() = notifier.jobNotification()
    }

    /**
     * Prepares the jobs to start downloading.
     */
    private fun launchDownloaderJob() {
        if (isRunning) return

        downloaderJob = scope.launchIO {
            // Left by downloads that were removed, or by attempts the app didn't live to clean up
            ffmpegOutputCache.clean(keepEpisodeIds = queueState.value.mapTo(mutableSetOf()) { it.episode.id })
            // Where earlier versions wrote them
            File(context.externalCacheDir ?: context.cacheDir, "ffmpeg_tmp").deleteRecursively()

            val activeDownloadsFlow = combine(
                queueState,
                // "Maximum downloads": how many sources download at once
                preferences.numberOfDownloads.changes(),
                requeues,
            ) { queue, slots, _ -> queue to slots }.transformLatest { (queue, slots) ->
                while (true) {
                    val activeDownloads = selectConcurrentDownloads(
                        queue = queue,
                        slots = slots,
                        // Ignore completed downloads, leave them in the queue
                        isRunnable = { it.status.value <= AnimeDownload.State.DOWNLOADING.value },
                        source = { it.source },
                    )
                    emit(activeDownloads)

                    if (activeDownloads.isEmpty()) break

                    // Suspend until a download enters the ERROR state
                    val activeDownloadsErroredFlow =
                        combine(activeDownloads.map(AnimeDownload::statusFlow)) { states ->
                            states.contains(AnimeDownload.State.ERROR)
                        }.filter { it }
                    activeDownloadsErroredFlow.first()
                }

                if (areAllAnimeDownloadsFinished()) stop()
            }.distinctUntilChanged()

            // Use supervisorScope to cancel child jobs when the downloader job is cancelled
            supervisorScope {
                val downloadJobs = mutableMapOf<AnimeDownload, Job>()

                activeDownloadsFlow.collectLatest { activeDownloads ->
                    val downloadJobsToStop = downloadJobs.filter { it.key !in activeDownloads }
                    downloadJobsToStop.forEach { (download, job) ->
                        job.cancel()
                        downloadJobs.remove(download)
                        // Still queued (moved down, or fewer downloads allowed at once), as in pause()
                        if (download.status == AnimeDownload.State.DOWNLOADING) {
                            download.status = AnimeDownload.State.QUEUE
                        }
                    }

                    val downloadsToStart = activeDownloads.filter { it !in downloadJobs }
                    downloadsToStart.forEach { download ->
                        downloadJobs[download] = launchDownloadJob(download)
                    }
                }
            }
        }
    }

    /**
     * Launch the job responsible for download a single video
     */
    private fun CoroutineScope.launchDownloadJob(download: AnimeDownload) = launchIO {
        // This try-catch manages the job cancellation
        try {
            // A cancelled job (paused, moved down the queue) can still be stopping FFmpeg or saving
            // its video when the episode starts again; the new job waits for it instead of sharing
            // the episode's files with it.
            episodeLocks.computeIfAbsent(download.episode.id) { Mutex() }.withLock {
                // AniTenshi: an episode no longer fails because the network is away when it starts or goes
                // away while its video loads: it waits for the network (the queue stops after 2 minutes
                // meanwhile, see DownloadQueueRunner) and tries again. Before, the sources found no video
                // offline, so this episode and then every other one left in the queue, of any anime, failed
                // within seconds with "No videos found".
                var networkRetries = 0
                while (true) {
                    awaitNetwork()
                    try {
                        downloadEpisode(download)
                        break
                    } catch (e: NetworkLostException) {
                        if (++networkRetries > MAX_NETWORK_RETRIES) {
                            download.status = AnimeDownload.State.ERROR
                            notifier.onError(
                                e.message ?: context.stringResource(MR.strings.download_notifier_no_network),
                                download.episode.name,
                                download.anime.title,
                                download.anime.id,
                            )
                            break
                        }
                        logcat(LogPriority.INFO) { "Network lost while downloading ${download.episode.name}, waiting" }
                    }
                }
            }

            // Remove successful download from queue
            if (download.status == AnimeDownload.State.DOWNLOADED) {
                removeFromQueue(download)
            }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            // Only this episode failed: the other downloads go on, as after any failed download.
            logcat(LogPriority.ERROR, e)
            download.status = AnimeDownload.State.ERROR
            notifier.onError(e.message, download.episode.name, download.anime.title, download.anime.id)
        }
    }

    /** AniTenshi: whether the device has a network the app can use now (false also when Android blocks it). */
    private fun isOnline() = context.activeNetworkState().isOnline

    /** AniTenshi: suspends while there's no network (see launchDownloadJob). */
    private suspend fun awaitNetwork() {
        while (!isOnline()) delay(NETWORK_POLL_MILLIS)
    }

    /**
     * Destroys the downloader subscriptions.
     */
    private fun cancelDownloaderJob() {
        downloaderJob?.cancel()
        downloaderJob = null
    }

    /**
     * Creates a download object for every episode and adds them to the downloads queue.
     *
     * @param anime the anime of the episodes to download.
     * @param episodes the list of episodes to download.
     * @param autoStart whether to start the downloader after enqueing the episodes.
     */
    fun queueEpisodes(
        anime: Anime,
        episodes: List<Episode>,
        autoStart: Boolean,
        changeDownloader: Boolean = false,
        video: Video? = null,
    ) {
        if (episodes.isEmpty()) return

        val source = sourceManager.get(anime.source) as? AnimeHttpSource ?: return
        val wasEmpty = queueState.value.isEmpty()

        val episodesToQueue = episodes.asSequence()
            // Filter out those already downloaded.
            .filter { provider.findEpisodeDir(it.name, it.scanlator, it.url, anime.title, source) == null }
            // Add episodes to queue from the start.
            .sortedByDescending { it.sourceOrder }
            // Filter out those already enqueued.
            .filter { episode -> queueState.value.none { it.episode.id == episode.id } }
            // Create a download for each one.
            .map { AnimeDownload(source, anime, it, changeDownloader, video) }
            .toList()

        if (episodesToQueue.isNotEmpty()) {
            addAllToQueue(episodesToQueue)

            // Start downloader if needed
            if (autoStart && wasEmpty) {
                val queuedDownloads =
                    queueState.value.count { it: AnimeDownload -> it.source !is UnmeteredSource }
                val maxDownloadsFromSource = queueState.value
                    .groupBy { it.source }
                    .filterKeys { it !is UnmeteredSource }
                    .maxOfOrNull { it.value.size }
                    ?: 0
                // TODO: show warnings in stable
                if (
                    queuedDownloads > DOWNLOADS_QUEUED_WARNING_THRESHOLD ||
                    maxDownloadsFromSource > EPISODES_PER_SOURCE_QUEUE_WARNING_THRESHOLD
                ) {
                    notifier.onWarning(
                        context.stringResource(AYMR.strings.download_queue_size_warning),
                        WARNING_NOTIF_TIMEOUT_MS,
                        NotificationHandler.openUrl(
                            context,
                            AnimeLibraryUpdateNotifier.HELP_WARNING_URL,
                        ),
                    )
                }
                AnimeDownloadJob.start(context)
            }
        }
    }

    /**
     * Download the video associated with download object
     *
     * @param download the episode to be downloaded.
     */
    private suspend fun downloadEpisode(download: AnimeDownload) {
        val animeDir = provider.getAnimeDir(download.anime.title, download.source)

        val availSpace = DiskUtil.getAvailableStorageSpace(animeDir)
        if (availSpace != -1L && availSpace < MIN_DISK_SPACE) {
            download.status = AnimeDownload.State.ERROR
            notifier.onError(
                context.stringResource(AYMR.strings.download_insufficient_space),
                download.episode.name,
                download.anime.title,
                download.anime.id,
            )
            return
        }

        val episodeDirname = provider.getEpisodeDirName(
            download.episode.name,
            download.episode.scanlator,
            download.episode.url,
        )
        val tmpDir = animeDir.createDirectory(episodeDirname + TMP_DIR_SUFFIX)!!
        tmpDir.keepOneVideo(DiskUtil.buildValidFilename(download.episode.name)) { message ->
            logcat(LogPriority.WARN) { "${download.episode.name}: $message" }
        }

        try {
            // A video chosen by the user is kept; otherwise every failed video is skipped on the
            // next pick, so the download moves on to the next hoster. Failures are keyed by hoster
            // too because titles like "1080p" repeat across hosters.
            // AniTenshi: a video picked here only holds for this attempt (its link expires): trying the
            // episode again picks one anew. Before, the picked video was kept and every retry reused it.
            val canSwitchVideo = download.chosenVideo == null
            val failedVideos = mutableSetOf<Pair<String, String>>()
            // The server of the video being downloaded; null while there's none and for a video chosen by the user
            var currentHoster: Hoster? = null
            // AniTenshi: why the last video couldn't be downloaded, shown instead of "No videos found"
            // once no other video is left.
            var lastDownloadError: Exception? = null
            suspend fun pickNextVideo() {
                val (hoster, video) = try {
                    pickBestVideo(download, failedVideos)
                } catch (e: NoVideoFoundException) {
                    throw lastDownloadError ?: e
                }
                currentHoster = hoster
                download.video = video
            }
            // AniTenshi: the chosen video as it was (an attempt may have pointed it to its local server)
            if (canSwitchVideo) pickNextVideo() else download.video = download.chosenVideo

            lastDownloadError = withIOContext {
                getOrDownloadVideoFile(download, tmpDir)
            }

            // AniTenshi: the servers that already got a new link (see freshVideo)
            val refreshedHosters = mutableSetOf<String>()
            while (canSwitchVideo && !isDownloadSuccessful(download, tmpDir)) {
                // AniTenshi: the network went away: wait for it instead of skipping a video that works
                if (!isOnline()) throw NetworkLostException(lastDownloadError)
                // AniTenshi: the episode is downloaded and only saving it failed (the storage is full, say): another
                // video would fail the same way. It's kept, so the next attempt only has to save it.
                val error = lastDownloadError
                if (error != null && ffmpegOutputCache.finishedFile(download.episode.id) != null) throw error
                val failedHoster = currentHoster!!
                val failedVideo = download.video!!
                // AniTenshi: links expire, and a saved one may already be stale when the episode starts. Each server
                // gets one new link before the download moves on to another video.
                val freshVideo = if (
                    error?.freshLinkMayHelp() == true &&
                    !isTorrent(failedVideo) &&
                    refreshedHosters.add(failedHoster.hosterName)
                ) {
                    freshVideo(download, failedHoster, failedVideo)
                } else {
                    null
                }
                if (freshVideo != null) {
                    logcat(LogPriority.WARN) {
                        "${download.episode.name}: ${failedHoster.hosterName} - ${failedVideo.videoTitle} failed " +
                            "(${error?.message}), trying it again with a new link"
                    }
                    download.video = freshVideo
                } else {
                    failedVideos += failedHoster.hosterName to failedVideo.videoTitle
                    pickNextVideo()
                }
                lastDownloadError = withIOContext {
                    getOrDownloadVideoFile(download, tmpDir)
                }
            }

            if (!isDownloadSuccessful(download, tmpDir)) {
                EpisodeLoader.invalidateCache(context, download.episode, download.source)
                if (!isOnline()) throw NetworkLostException(lastDownloadError)
                download.status = AnimeDownload.State.ERROR
                return
            }

            val filename = DiskUtil.buildValidFilename("${download.anime.title} - ${download.episode.name}")
            tmpDir.findFile("${filename}_tmp.mkv")?.delete()
            val episodeDir = finalizeEpisodeDir(animeDir, tmpDir, episodeDirname)
                ?: throw IOException("Failed to move ${tmpDir.name} to $episodeDirname")

            cache.addEpisode(episodeDirname, animeDir, download.anime)

            DiskUtil.createNoMediaFile(episodeDir, context)

            download.status = AnimeDownload.State.DOWNLOADED
            VideoCacheProxy.clearFinishedEpisodes(context, download.source.id, listOf(download.episode.url))
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            // If the video threw, it will resume here
            logcat(LogPriority.ERROR, error)
            EpisodeLoader.invalidateCache(context, download.episode, download.source)
            // AniTenshi: without a network the episode waits for it and tries again (see launchDownloadJob)
            if (error is NetworkLostException) throw error
            if (!isOnline()) throw NetworkLostException(error)
            download.status = AnimeDownload.State.ERROR
            notifier.onError(
                error.message,
                download.episode.name,
                download.anime.title,
                download.anime.id,
            )
        }
    }

    /**
     * AniTenshi: asks [hoster] for its videos again, skipping the saved links, and returns the one with the title of
     * [failedVideo]. Videos that came with the server list only get new links by reading that list again. Null when it
     * isn't there anymore, when it has the same link as before, or when the source fails: the download then moves on.
     */
    private suspend fun freshVideo(download: AnimeDownload, hoster: Hoster, failedVideo: Video): Video? {
        return try {
            EpisodeLoader.invalidateCache(context, hoster, download.source)
            val freshHoster = if (hoster.videoList != null) {
                EpisodeLoader.getHosters(context, download.episode, download.anime, download.source, useCache = false)
                    .firstOrNull { it.hosterName == hoster.hosterName }
                    ?: return null
            } else {
                hoster
            }
            val state = EpisodeLoader.loadHosterVideos(
                context,
                download.source,
                freshHoster,
                force = true,
                useCache = false,
            )
            (state as? HosterState.Ready)
                ?.videoList
                ?.firstOrNull { it.videoTitle == failedVideo.videoTitle }
                ?.let { HosterLoader.getResolvedVideo(download.source, it) }
                ?.takeIf { it.videoUrl.isNotEmpty() }
                ?.takeIf { it.videoUrl != failedVideo.videoUrl || it.headers != failedVideo.headers }
        } catch (e: Exception) {
            // A source's own timeout is a cancellation too: only the download being cancelled goes on
            currentCoroutineContext().ensureActive()
            logcat(LogPriority.WARN, e) { "${download.episode.name}: no new link from ${hoster.hosterName}" }
            null
        }
    }

    /**
     * AniTenshi: the sources turn the errors of their requests into an empty list, so "no video" may only mean
     * that a request failed (no network, a host that refused for a moment) or that the saved lists are stale.
     * Without a network the episode waits for it ([NetworkLostException]); otherwise the lists are read again
     * from the source once, after a short wait, before the episode fails with "No videos found".
     */
    private suspend fun pickBestVideo(
        download: AnimeDownload,
        failedVideos: Set<Pair<String, String>>,
    ): Pair<Hoster, Video> {
        findBestVideo(download, failedVideos, useCache = true)?.let { return it }
        if (!isOnline()) throw NetworkLostException(null)
        delay(VIDEO_RETRY_DELAY_MILLIS)
        EpisodeLoader.invalidateCache(context, download.episode, download.source)
        findBestVideo(download, failedVideos, useCache = false)?.let { return it }
        if (!isOnline()) throw NetworkLostException(null)
        throw NoVideoFoundException(context.stringResource(AYMR.strings.video_list_empty_error))
    }

    private suspend fun findBestVideo(
        download: AnimeDownload,
        failedVideos: Set<Pair<String, String>>,
        useCache: Boolean,
    ): Pair<Hoster, Video>? {
        val hosters = EpisodeLoader.getHosters(
            context,
            download.episode,
            download.anime,
            download.source,
            useCache = useCache,
        )
        // The video lists too, which are saved for each hoster
        if (!useCache) hosters.forEach { EpisodeLoader.invalidateCache(context, it, download.source) }
        val best = if (hosters.isEmpty()) {
            null
        } else {
            HosterLoader.getBestHosterVideo(context, download.source, hosters) { hoster, video ->
                (hoster.hosterName to video.videoTitle) in failedVideos
            }
        }
        if (best == null) {
            logcat(LogPriority.WARN) {
                "No video for ${download.anime.title} - ${download.episode.name}: ${hosters.size} hosters, " +
                    "${failedVideos.size} failed, cache=$useCache, online=${isOnline()}"
            }
        }
        return best
    }

    /**
     * Gets the video file if already downloaded, otherwise downloads it
     *
     * @param download the download of the video.
     * @param tmpDir the temporary directory of the download.
     */
    private suspend fun getOrDownloadVideoFile(
        download: AnimeDownload,
        tmpDir: UniFile,
    ): Exception? {
        val video = download.video!!

        video.status = Video.State.LOAD_VIDEO

        var progressJob: Job? = null

        // Get filename from download info
        val filename = DiskUtil.buildValidFilename(download.episode.name)

        // Try to find the video file
        val videoFile = tmpDir.listFiles()?.firstOrNull { it.name!!.startsWith("$filename.mkv") }

        // AniTenshi: returns why the video couldn't be downloaded, null when it was
        return try {
            // If the video is already downloaded, do nothing. Otherwise download from network
            val file = when {
                videoFile != null -> videoFile

                else -> {
                    notifier.onProgressChange(download)

                    download.status = AnimeDownload.State.DOWNLOADING
                    download.progress = 0
                    // AniTenshi: the speed and time left of an earlier attempt don't count anymore
                    download.transferMeter.reset()

                    // If videoFile is not existing then download it
                    if (preferences.useExternalDownloader.get() == download.changeDownloader) {
                        progressJob = scope.launch {
                            while (download.status == AnimeDownload.State.DOWNLOADING) {
                                delay(1000)
                                // AniTenshi: check again after the wait. A download cancelled, paused or
                                // stopped meanwhile posted its progress once more, and that "Downloading"
                                // notification stayed there for good.
                                if (download.status != AnimeDownload.State.DOWNLOADING) break
                                notifier.onProgressChange(download)
                            }
                        }

                        // Start and set http server if needed
                        if (video.usesHttpServer()) {
                            val port = download.source.createHttpServer()
                                ?.let { SourceServerLeases.acquire(download, it) }
                            download.video = download.video?.copyHttpServer(port ?: 0)
                        }

                        downloadVideo(download, tmpDir, filename)
                    } else {
                        if (download.video!!.usesHttpServer()) {
                            val (success, port) = MainActivity.startHttpServerService(context, download.source.id)
                            if (!success) throw Exception("Failed to start server")
                            download.video = download.video!!.copyHttpServer(port)
                        }

                        val betterFileName = DiskUtil.buildValidFilename(
                            "${download.anime.title} - ${download.episode.name}",
                        )
                        downloadVideoExternal(
                            video = download.video!!,
                            source = download.source,
                            tmpDir = tmpDir,
                            filename = betterFileName,
                        )
                    }
                }
            }

            video.videoUrl = file.uri.path ?: ""
            download.progress = 100
            video.status = Video.State.READY
            null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            video.status = Video.State.ERROR
            // AniTenshi: without the port of the extension's local server, which stops now (see freshVideo)
            download.video = video
            // AniTenshi: not when the network went away: the episode waits for it and tries again
            if (isOnline()) {
                notifier.onError(e.message, download.episode.name, download.anime.title, download.anime.id)
            }
            e
        } finally {
            // Also when the download is cancelled, or the progress loop would keep notifying for it
            SourceServerLeases.release(download)
            progressJob?.cancel()
        }
    }

    /**
     * Define a retry routine in order to accommodate some errors that can be raised
     *
     * @param download the download reference
     * @param tmpDir the directory where placing the file
     * @param filename the name to give to download file
     */
    private suspend fun downloadVideo(
        download: AnimeDownload,
        tmpDir: UniFile,
        filename: String,
    ): UniFile {
        return flow {
            tmpDir.findFile("$filename.tmp")?.delete()
            val videoFile = tmpDir.createFile("$filename.tmp")!!
            try {
                if (torrentPreferences.torrServerEnable().get() && isTorrent(download.video)) {
                    torrentDownload(download, tmpDir, videoFile, filename)
                } else {
                    ffmpegDownload(download, tmpDir, videoFile, filename)
                }
            } catch (e: HttpException) {
                if (e.code == 416) {
                    videoFile.delete()
                }
                throw e
            }

            emit(videoFile)
        }
            // Retry 3 times, waiting 2, 4 and 8 seconds between attempts.
            .retryWhen { _, attempt ->
                if (attempt < 3) {
                    delay((2L shl attempt.toInt()) * 1000)
                    true
                } else {
                    false
                }
            }
            .flowOn(Dispatchers.IO)
            .first()
    }

    private fun isTorrent(video: Video?): Boolean {
        val url = video?.videoUrl ?: return false
        return url.startsWith("magnet") || url.endsWith(".torrent") || url.startsWith(torrentServerApi.hostUrl)
    }

    private suspend fun torrentDownload(
        download: AnimeDownload,
        tmpDir: UniFile,
        videoFile: UniFile,
        filename: String,
    ) {
        val video = download.video!!
        TorrentServerService.start(context)
        if (video.videoUrl.startsWith(torrentServerApi.hostUrl)) {
            val hash = video.videoUrl.substringAfter("link=").substringBefore("&")
            val index = video.videoUrl.substringAfter("index=").substringBefore("&").toInt()
            val magnet = "magnet:?xt=urn:btih:$hash&index=$index"
            video.videoUrl = magnet
        }
        val currentTorrent = torrentServerApi.addTorrent(video.videoUrl, video.videoTitle, "", "", false)
        var index = 0
        if (video.videoUrl.contains("index=")) {
            index = try {
                video.videoUrl.substringAfter("index=")
                    .substringBefore("&").toInt()
            } catch (_: Exception) {
                0
            }
        }
        val torrentUrl = torrentServerUtils.getTorrentPlayLink(currentTorrent, index)
        video.videoUrl = torrentUrl
        ffmpegDownload(download, tmpDir, videoFile, filename)
    }

    // ffmpeg is always on safe mode
    private suspend fun ffmpegDownload(
        download: AnimeDownload,
        tmpDir: UniFile,
        videoFile: UniFile,
        filename: String,
    ) {
        val video = download.video!!
        val relay = DownloadStreamRelay(
            download.source.client,
            video.headers ?: download.source.headers,
            isOnline = { context.activeNetworkState().isOnline },
            // AniTenshi: the bytes fetched over the network give the speed
            onBytes = { count ->
                download.transferMeter.addBytes(count)
                queueMeter.addBytes(count)
            },
        ).open()
        try {
            ffmpegDownload(download, tmpDir, videoFile, filename, relay)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // FFmpeg's error is a consequence of the request the relay gave up on.
            throw relay.failure ?: e
        } finally {
            relay.stop()
        }
    }

    /** Downloads with FFmpeg, which reads the video's network inputs through [relay]. */
    private suspend fun ffmpegDownload(
        download: AnimeDownload,
        tmpDir: UniFile,
        videoFile: UniFile,
        filename: String,
        relay: DownloadStreamRelay,
    ) {
        val video = download.video!!

        val isSaf = videoFile.uri.scheme == "content"
        val outputCache = if (isSaf) ffmpegOutputCache else null
        outputCache?.finishedFile(download.episode.id)?.let { cachedVideo ->
            logcat(LogPriority.INFO) { "${download.episode.name}: saving the video an earlier attempt downloaded" }
            saveVideo(tmpDir, videoFile, filename, cachedVideo)
            return
        }
        val localTmpFile = outputCache?.partialFile(download.episode.id)

        val ffmpegFilename = { localTmpFile?.absolutePath ?: videoFile.toFFmpegString(context, "rw") }

        FFmpegKitConfig.setLogRedirectionStrategy(LogRedirectionStrategy.ALWAYS_PRINT_LOGS)
        val ffprobeCommand = { file: String, ffprobeHeaders: String? ->
            FFmpegKitConfig.parseArguments(
                "${ffprobeHeaders?.plus(" ") ?: ""}-v quiet -show_entries " +
                    "format=duration -of default=noprint_wrappers=1:nokey=1 \"$file\"",
            )
        }

        var duration = 0L

        val logCallback = LogCallback { log ->
            if (log.level <= Level.AV_LOG_WARNING) {
                log.message?.let {
                    logcat(LogPriority.ERROR) { it }
                }
            }
        }

        val probe = SourceProbe.parse(
            HlsSegmentNames.probe { inputOptions ->
                val probeCommand = "${SourceProbe.FFPROBE_ARGS} $inputOptions \"${relay.relayUrl(video.videoUrl)}\""
                runFFprobe(FFmpegKitConfig.parseArguments(probeCommand))
            },
        )
        val hlsAudioUrls = video.audioTracks.map { it.url }.filter { isHlsInput(relay.relayUrl(it)) }.toSet()
        duration = probe.durationSeconds?.toLong() ?: 0L
        // AniTenshi: what ffprobe fetched isn't part of the download; the length gives the time left
        download.transferMeter.reset(length = probe.durationSeconds)
        relay.clearFailure()
        val frameRate = probe.videoFrameRate
        val ffmpegOptions = getFFmpegOptions(video, relay, ffmpegFilename(), probe, hlsAudioUrls)

        // FFmpeg keeps running while a source stalls (reconnects retry, HLS skips failing segments),
        // so an attempt that writes nothing for STALL_TIMEOUT fails and is retried instead of holding
        // the download queue indefinitely.
        withProgressTimeout(STALL_TIMEOUT) { onProgress ->
            var lastTime = 0.0
            var lastSize = 0L
            val statCallback = StatisticsCallback { s ->
                if (s.time > lastTime || s.size > lastSize) onProgress()
                lastTime = maxOf(lastTime, s.time)
                lastSize = maxOf(lastSize, s.size)

                // FFmpeg's time is that of the output stream that got furthest, and a subtitle track
                // whose first cue is late in the episode gets there right away. The video frames
                // written tell how far the video is.
                val outSeconds = if (frameRate != null && s.videoFrameNumber > 0) {
                    s.videoFrameNumber / frameRate
                } else {
                    s.time / 1000.0
                }
                // AniTenshi: how fast the video gets written gives the time left
                download.transferMeter.updatePosition(outSeconds)
                val outTime = outSeconds.toLong()
                if (duration != 0L && outTime > 0) {
                    download.progress = (100 * outTime / duration).toInt().coerceAtMost(100)
                }
            }

            suspendCancellableCoroutine { continuation ->
                val session = FFmpegKit.executeWithArgumentsAsync(
                    ffmpegOptions,
                    {
                        val relayFailure = relay.failure
                        if (relayFailure != null) {
                            // The file has a gap where the relay gave up; don't copy or keep it.
                            localTmpFile?.delete()
                            continuation.resumeWithException(relayFailure)
                        } else if (it.getReturnCode()?.isValueSuccess() == true) {
                            continuation.resume(it)
                        } else {
                            localTmpFile?.delete()
                            continuation.resumeWithException(Exception("Error in ffmpeg: ${it.failureReason()}"))
                        }
                    },
                    logCallback,
                    statCallback,
                )
                // FFmpeg skips a segment the relay gave up on and keeps going, so stop it instead of
                // downloading the rest of an episode that will be thrown away.
                relay.onFailure = { session.cancel() }
                continuation.invokeOnCancellation {
                    session.cancel()
                    localTmpFile?.delete()
                }
            }
        }

        relay.failure?.let {
            localTmpFile?.delete()
            tmpDir.findFile("$filename.tmp")?.delete()
            throw it
        }

        // ffmpeg skips HLS segments it can't fetch and still exits successfully, so a hoster that
        // rejects them leaves a short or empty file. The size depends on quality and container,
        // so the duration of the result is compared against the source instead.
        val output = tmpDir.findFile("$filename.tmp")
        fun deleteOutput() {
            localTmpFile?.delete()
            output?.delete()
        }
        if ((localTmpFile?.length() ?: output?.length() ?: 0L) < MIN_VIDEO_SIZE) {
            deleteOutput()
            throw Exception("Downloaded video is empty")
        }
        if (duration > 0) {
            val downloadedDuration = try {
                val outputPath = localTmpFile?.absolutePath ?: output!!.uri.toFFmpegString(context)
                getDuration(ffprobeCommand(outputPath, null))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
            if (downloadedDuration != null && downloadedDuration < duration * MIN_DURATION_RATIO) {
                deleteOutput()
                throw Exception("Downloaded video is incomplete")
            }
        }
        saveVideo(tmpDir, videoFile, filename, outputCache?.finish(download.episode.id))
    }

    /**
     * Saves the downloaded video as [filename].mkv in [tmpDir]. When FFmpeg wrote it to [cachedVideo]
     * (see [FFmpegOutputCache]), it is copied into [videoFile] first. If that fails, [cachedVideo] is
     * kept, so the next attempt only copies it again instead of downloading the episode again.
     */
    private fun saveVideo(tmpDir: UniFile, videoFile: UniFile, filename: String, cachedVideo: File?) {
        cachedVideo?.inputStream()?.buffered()?.use { input ->
            videoFile.openOutputStream().buffered().use { output -> input.copyTo(output) }
        }
        val output = tmpDir.findFile("$filename.tmp")
        output?.renameToOrCopy("$filename.mkv")
            ?: throw IOException("Failed to move ${output?.name} to $filename.mkv")
        cachedVideo?.delete()
    }

    /**
     * @param probe what ffprobe found about the source: whether it is HLS and which variant to
     *   download, if any (otherwise all video and audio of the input).
     * @param hlsAudioUrls the audio tracks that ffprobe found to be HLS.
     */
    private fun getFFmpegOptions(
        video: Video,
        relay: DownloadStreamRelay,
        ffmpegFilename: String,
        probe: SourceProbe,
        hlsAudioUrls: Set<String>,
    ): Array<String> {
        // Subtitle tracks aren't probed
        fun formatInputs(tracks: List<Track>) = tracks.joinToString(" ", postfix = " ") {
            val isHls = it.url in hlsAudioUrls || ".m3u8" in it.url
            "${HlsSegmentNames.inputOptions(isHls)} -i \"${relay.relayUrl(it.url)}\"".trimStart()
        }

        fun formatMaps(tracks: List<Track>, type: String, offset: Int = 0) = tracks.indices.joinToString(" ") {
            "-map ${it + 1 + offset}:$type"
        }

        fun formatMetadata(tracks: List<Track>, type: String) = tracks.mapIndexed { i, track ->
            "-metadata:s:$type:$i \"title=${track.lang}\""
        }.joinToString(" ")

        val subtitleInputs = formatInputs(video.subtitleTracks)
        val subtitleMaps = formatMaps(video.subtitleTracks, "s")
        val subtitleMetadata = formatMetadata(video.subtitleTracks, "s")

        val audioInputs = formatInputs(video.audioTracks)
        val audioMaps = formatMaps(video.audioTracks, "a", video.subtitleTracks.size)
        val audioMetadata = formatMetadata(video.audioTracks, "a")

        val sourceStreamOptions = video.ffmpegStreamArgs.joinToString(" ") { (key, value) ->
            "-$key \"$value\""
        }
        val sourceVideoOptions = video.ffmpegVideoArgs.joinToString(" ") { (key, value) ->
            "-$key \"$value\""
        }

        val videoInput = buildList {
            add(sourceStreamOptions)
            add(HlsSegmentNames.inputOptions(probe.isHls))
            add("-i")
            add("\"${relay.relayUrl(video.videoUrl)}\"")
        }.filter(String::isNotBlank).joinToString(" ")

        val videoSource = probe.variantProgramId?.let { "0:p:$it" } ?: "0"
        val command = listOf(
            TIMESTAMP_JUMP_OPTIONS,
            videoInput, subtitleInputs, audioInputs,
            "-map $videoSource:v", audioMaps, "-map $videoSource:a?", subtitleMaps, "-map 0:s? -map 0:t?",
            "-f matroska -c:a copy -c:v copy -c:s copy",
            subtitleMetadata, audioMetadata, sourceVideoOptions,
            "\"$ffmpegFilename\" -y",
        )
            .filter(String::isNotBlank)
            .joinToString(" ")

        return FFmpegKitConfig.parseArguments(command)
    }

    /**
     * Whether ffprobe reads [url] as HLS. Hosts serve playlists named like text files (EarnVids'
     * audio is `index-...-a1.txt`), so the URL alone doesn't tell. A failed probe counts as not HLS.
     */
    private suspend fun isHlsInput(url: String): Boolean {
        return try {
            val formatName = HlsSegmentNames.probe { inputOptions ->
                val command = "-v quiet $inputOptions -show_entries format=format_name " +
                    "-of default=noprint_wrappers=1:nokey=1 \"$url\""
                runFFprobe(FFmpegKitConfig.parseArguments(command))
            }
            formatName.trim() == "hls"
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            false
        }
    }

    private suspend fun getDuration(ffprobeCommand: Array<String>): Float? {
        return runFFprobe(ffprobeCommand).toFloatOrNull()
    }

    private suspend fun runFFprobe(ffprobeCommand: Array<String>): String {
        // ffprobe prints through FFmpeg's log callback, which the player takes over once it has been
        // opened (mpv uses the same FFmpeg libraries). FFmpegKit then gets no output from it at all,
        // until the app restarts. The file that -o writes doesn't depend on that callback.
        val outputFile = File.createTempFile("ffprobe", ".txt", context.cacheDir)
        try {
            // A thread can run ffprobe with -o only once (see withSingleUseExecutor).
            withSingleUseExecutor { executor ->
                suspendCancellableCoroutine { continuation ->
                    val session = FFprobeKit.executeWithArgumentsAsync(
                        arrayOf("-o", outputFile.absolutePath) + ffprobeCommand,
                        {
                            if (it.getReturnCode()?.isValueSuccess() == true) {
                                continuation.resume(it)
                            } else {
                                continuation.resumeWithException(Exception(it.getOutput()))
                            }
                        },
                        executor,
                    )
                    continuation.invokeOnCancellation { session.cancel() }
                }
            }
            return outputFile.readText()
        } finally {
            outputFile.delete()
        }
    }

    /**
     * The first error FFmpeg logged, which is usually the cause (e.g. "Server returned 403 Forbidden"),
     * or the return code if it logged none. It logs none once the player has taken over FFmpeg's log
     * callback (see [runFFprobe]), so the common return codes are explained too.
     */
    private fun FFmpegSession.failureReason(): String {
        val returnCode = getReturnCode()
        return getAllLogs()
            .filter { it.level <= Level.AV_LOG_ERROR }
            .firstNotNullOfOrNull { it.message?.trim()?.takeIf(String::isNotEmpty) }
            ?: returnCode?.let { ffmpegExitCodeText(it.value) }?.let { "exit code $returnCode ($it)" }
            ?: "exit code $returnCode"
    }

    private fun stopHttpServer(download: AnimeDownload) {
        val server = download.source.server ?: return
        if (server.isRunning()) {
            server.stop()
        }
    }

    /**
     * Returns the observable which downloads the video with an external downloader.
     *
     * @param video the video to download.
     * @param source the source of the video.
     * @param tmpDir the temporary directory of the download.
     * @param filename the filename of the video.
     */
    private suspend fun downloadVideoExternal(
        video: Video,
        source: AnimeHttpSource,
        tmpDir: UniFile,
        filename: String,
    ): UniFile {
        try {
            val file = tmpDir.createFile("${filename}_tmp.mkv")!!
            withUIContext {
                context.copyToClipboard("Episode download location", tmpDir.filePath!!.substringBeforeLast("_tmp"))
            }

            // TODO: support other file formats!!
            // start download with intent
            val pm = context.packageManager
            val pkgName = preferences.externalDownloaderSelection.get()
            val intent: Intent
            if (pkgName.isNotEmpty()) {
                intent = pm.getLaunchIntentForPackage(pkgName) ?: throw Exception(
                    "Launch intent not found",
                )
                when {
                    // 1DM
                    pkgName.startsWith("idm.internet.download.manager") -> {
                        val headers = (video.headers ?: source.headers).toMap()
                        val bundle = Bundle()
                        for ((key, value) in headers) {
                            bundle.putString(key, value)
                        }

                        intent.apply {
                            component = ComponentName(
                                pkgName,
                                "idm.internet.download.manager.Downloader",
                            )
                            action = Intent.ACTION_VIEW
                            data = video.videoUrl.toUri()

                            putExtra("extra_filename", "$filename.mkv")
                            putExtra("extra_headers", bundle)
                        }
                    }

                    // ADM
                    pkgName.startsWith("com.dv.adm") -> {
                        val headers = (video.headers ?: source.headers).toList()
                        val bundle = Bundle()
                        headers.forEach { a ->
                            bundle.putString(
                                a.first,
                                a.second.replace("http", "h_ttp"),
                            )
                        }

                        intent.apply {
                            component = ComponentName(pkgName, "$pkgName.AEditor")
                            action = Intent.ACTION_VIEW
                            putExtra(
                                "com.dv.get.ACTION_LIST_ADD",
                                "${video.videoUrl.toUri()}<info>$filename.mkv",
                            )
                            putExtra(
                                "com.dv.get.ACTION_LIST_PATH",
                                tmpDir.filePath!!.substringBeforeLast("_"),
                            )
                            putExtra("android.media.intent.extra.HTTP_HEADERS", bundle)
                        }
                        file.delete()
                        tmpDir.delete()
                        queueState.value.find { anime -> anime.video == video }?.let { download ->
                            download.status = AnimeDownload.State.DOWNLOADED
                            // Delete successful downloads from queue
                            if (download.status == AnimeDownload.State.DOWNLOADED) {
                                // Remove downloaded episode from queue
                                removeFromQueue(download)
                            }
                            if (areAllAnimeDownloadsFinished()) {
                                stop()
                            }
                        }
                    }
                }
            } else {
                intent = Intent(Intent.ACTION_VIEW).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    setDataAndType(video.videoUrl.toUri(), "video/*")
                    putExtra("extra_filename", filename)
                }
            }
            context.startActivity(intent)
            return file
        } catch (e: Exception) {
            tmpDir.findFile("${filename}_tmp.mkv")?.delete()
            throw e
        }
    }

    /**
     * Checks if the download was successful.
     *
     * @param download the download to check.
     * @param tmpDir the directory where the download is currently stored.
     */
    private fun isDownloadSuccessful(
        download: AnimeDownload,
        tmpDir: UniFile,
    ): Boolean {
        return tmpDir.hasSingleFinishedVideo()
    }

    /**
     * Returns true if all the queued downloads are in DOWNLOADED or ERROR state.
     */
    private fun areAllAnimeDownloadsFinished(): Boolean {
        return queueState.value.none { it.status.value <= AnimeDownload.State.DOWNLOADING.value }
    }

    private fun addAllToQueue(downloads: List<AnimeDownload>) {
        _queueState.update {
            downloads.forEach { download ->
                download.status = AnimeDownload.State.QUEUE
            }
            store.addAll(downloads)
            it + downloads
        }
    }

    private fun removeFromQueue(download: AnimeDownload) {
        _queueState.update {
            store.remove(download)
            if (download.status == AnimeDownload.State.DOWNLOADING || download.status == AnimeDownload.State.QUEUE) {
                download.status = AnimeDownload.State.NOT_DOWNLOADED
            }
            it - download
        }
    }

    private inline fun removeFromQueueIf(predicate: (AnimeDownload) -> Boolean) {
        var removed = emptyList<AnimeDownload>()
        _queueState.update { queue ->
            val downloads = queue.filter { predicate(it) }
            removed = downloads
            store.removeAll(downloads)
            downloads.forEach { download ->
                if (download.status == AnimeDownload.State.DOWNLOADING ||
                    download.status == AnimeDownload.State.QUEUE
                ) {
                    download.status = AnimeDownload.State.NOT_DOWNLOADED
                }
            }
            queue - downloads.toSet()
        }
        // A video kept for the next attempt is not wanted any more, and must not be used if the
        // episode is queued again, e.g. with another video
        removed.forEach { ffmpegOutputCache.delete(it.episode.id) }
    }

    fun removeFromQueue(episodes: List<Episode>) {
        val episodeIds = episodes.map { it.id }
        removeFromQueueIf { it.episode.id in episodeIds }
        dismissNotificationIfEmpty()
    }

    fun removeFromQueue(anime: Anime) {
        removeFromQueueIf { it.anime.id == anime.id }
        dismissNotificationIfEmpty()
    }

    /**
     * AniTenshi: with the downloader stopped (paused, or stopped by the network), cancelling the last
     * downloads from the queue left their notification there. A running downloader clears it itself.
     */
    private fun dismissNotificationIfEmpty() {
        if (!isRunning && queueState.value.isEmpty()) notifier.onComplete()
    }

    private fun internalClearQueue() {
        _queueState.update {
            it.forEach { download ->
                if (download.status == AnimeDownload.State.DOWNLOADING ||
                    download.status == AnimeDownload.State.QUEUE
                ) {
                    download.status = AnimeDownload.State.NOT_DOWNLOADED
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
    fun requeueFailed(download: AnimeDownload) {
        if (download.status != AnimeDownload.State.ERROR) return
        download.status = AnimeDownload.State.QUEUE
        requeues.update { it + 1 }
    }

    /**
     * Replaces the queue with [downloads], e.g. reordered or with some removed. The downloader isn't
     * paused: the selection of active downloads follows the queue, so only the downloads that leave
     * it or lose their slot to a download moved ahead of them are stopped, and the others keep going.
     */
    fun updateQueue(downloads: List<AnimeDownload>) {
        if (queueState.value == downloads) return

        if (downloads.isEmpty()) {
            clearQueue()
            stop()
            return
        }

        _queueState.update { queue ->
            val kept = downloads.toSet()
            val queued = queue.toSet()
            queue.filter { it !in kept }.forEach { download ->
                if (download.status == AnimeDownload.State.DOWNLOADING ||
                    download.status == AnimeDownload.State.QUEUE
                ) {
                    download.status = AnimeDownload.State.NOT_DOWNLOADED
                }
            }
            downloads.filter { it !in queued }.forEach { it.status = AnimeDownload.State.QUEUE }
            store.clear()
            store.addAll(downloads)
            downloads
        }
    }

    companion object {
        const val TMP_DIR_SUFFIX = "_tmp"
        const val WARNING_NOTIF_TIMEOUT_MS = 30_000L
        const val EPISODES_PER_SOURCE_QUEUE_WARNING_THRESHOLD = 10
        private const val DOWNLOADS_QUEUED_WARNING_THRESHOLD = 20
    }
}

/**
 * The downloads that run concurrently: the first runnable download of each source, in queue order,
 * for at most [slots] sources (at least one). One download per source keeps the load on each host
 * low; [slots], the "Maximum downloads" preference, bounds the total.
 */
internal fun <T> selectConcurrentDownloads(
    queue: List<T>,
    slots: Int,
    isRunnable: (T) -> Boolean,
    source: (T) -> Any,
): List<T> =
    queue.asSequence()
        .filter(isRunnable)
        .distinctBy(source)
        .take(slots.coerceAtLeast(1))
        .toList()

// Arbitrary minimum required space to start a download: 200 MB
private const val MIN_DISK_SPACE = 200L * 1024 * 1024
private const val MIN_VIDEO_SIZE = 512L * 1024
private const val MIN_DURATION_RATIO = 0.9f

/**
 * Whether this episode directory holds exactly one finished video. A `.tmp` file is a download that
 * has not finished, or one whose last attempt failed, and must not be finalized as the episode.
 */
internal fun UniFile.hasSingleFinishedVideo(): Boolean {
    return listFiles().orEmpty().count { it.extension != "tmp" } == 1
}

/**
 * Leaves this episode directory with one copy of [filename]'s video, named [filename].mkv, so that
 * the episode can be finished without downloading it again. Two jobs downloading the same episode at
 * once left "[filename].mkv" and "[filename] (1).mkv", and every later attempt failed because the
 * directory didn't hold a single video. Each copy was renamed from `.tmp` only once complete, so any
 * of them is the whole episode: [filename].mkv is kept, else the largest, which is then renamed to
 * [filename].mkv, the name the downloader looks for when reusing a finished video.
 *
 * @param log called with what was removed or renamed.
 */
internal fun UniFile.keepOneVideo(filename: String, log: (String) -> Unit = {}) {
    val videoName = "$filename.mkv"
    val copyName = Regex("""${Regex.escape(filename)}( \(\d+\))?\.mkv""")
    val copies = listFiles().orEmpty().filter { it.isFile && copyName.matches(it.name.orEmpty()) }
    val kept = copies.firstOrNull { it.name == videoName } ?: copies.maxByOrNull { it.length() } ?: return
    copies.filter { it != kept }.forEach { copy ->
        val name = copy.name
        if (copy.delete()) log("removed $name, a second copy of the video")
    }
    if (kept.name != videoName) {
        val name = kept.name
        if (kept.renameToOrCopy(videoName) != null) log("renamed $name to $videoName")
    }
}

/**
 * Moves the finished temporary episode directory [tmpDir] to [dirname] in [animeDir], copying it
 * where the document provider rejects renames (see [renameToOrCopy]).
 *
 * A move that failed halfway, for example a copy that failed and could not be cleaned up, leaves a
 * [dirname] behind, and every retry would then fail on it. [tmpDir] holds the finished video, so it
 * replaces that directory.
 *
 * @return the episode directory, or null if it could not be moved; [tmpDir] is then kept.
 */
internal fun finalizeEpisodeDir(animeDir: UniFile, tmpDir: UniFile, dirname: String): UniFile? {
    animeDir.findFile(dirname)?.let { leftover ->
        if (!leftover.delete()) return null
    }
    return tmpDir.renameToOrCopy(dirname)
}

// An FFmpeg attempt that makes no progress for this long fails and is retried.
private val STALL_TIMEOUT = 3.minutes

// AniTenshi: an episode that loses the network waits for it and tries again at most this many times.
private const val MAX_NETWORK_RETRIES = 5
private const val NETWORK_POLL_MILLIS = 1_000L

// AniTenshi: how long to wait before reading the video lists from the source again (see pickBestVideo).
private const val VIDEO_RETRY_DELAY_MILLIS = 5_000L

/** AniTenshi: the episode found no video, even with fresh lists from the source. */
private class NoVideoFoundException(message: String) : Exception(message)

/** AniTenshi: the network went away while the episode was loading: it waits for it and tries again. */
private class NetworkLostException(cause: Throwable?) : Exception(cause?.message, cause)

// FFmpeg treats a timestamp jump over 10 s on an HLS input as a discontinuity and shifts the stream.
// fMP4 segments carry a whole segment of video before its audio, so segments longer than that
// (zilla-networks has 19 s ones) looked like jumps and left the audio seconds out of sync.
private const val TIMESTAMP_JUMP_OPTIONS = "-dts_delta_threshold 60"
