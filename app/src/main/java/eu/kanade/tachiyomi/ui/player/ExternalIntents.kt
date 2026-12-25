package eu.kanade.tachiyomi.ui.player

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.track.anime.model.toDbTrack
import eu.kanade.domain.track.anime.service.DelayedAnimeTrackingUpdateJob
import eu.kanade.domain.track.anime.store.DelayedAnimeTrackingStore
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.connections.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connections.discord.PlayerData
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.sync.SyncDataJob
import eu.kanade.tachiyomi.data.track.AnimeTracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.source.anime.isNsfw
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack
import eu.kanade.tachiyomi.ui.player.cache.HlsAudio
import eu.kanade.tachiyomi.ui.player.cache.VideoCacheProxy
import eu.kanade.tachiyomi.ui.player.cache.isLoopbackUrl
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import eu.kanade.tachiyomi.ui.player.loader.EpisodeLoader
import eu.kanade.tachiyomi.ui.player.loader.HosterLoader
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.utils.AudioLanguageTarget
import eu.kanade.tachiyomi.ui.player.utils.LanguageTags
import eu.kanade.tachiyomi.ui.player.utils.TrackSelect
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.isOnline
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import logcat.LogPriority
import mihon.app.di.appGraph
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.launchUI
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.history.anime.interactor.UpsertAnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistoryUpdate
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import java.io.File
import java.io.IOException
import java.util.Date

class ExternalIntents(context: Context) {

    private val appContext = context.applicationContext
    private val appGraph by lazy { appContext.appGraph }
    private val scope by lazy { appGraph.coroutineScope }

    /**
     * The common variables
     * Used to dictate what video is sent an external player.
     */
    lateinit var anime: Anime
    lateinit var source: AnimeSource
    lateinit var episode: Episode

    var animeId: Long? = null
    var episodeId: Long? = null

    /**
     * Returns the [Intent] to be sent to an external player.
     *
     * @param context the application context.
     * @param animeId the id of the anime.
     * @param episodeId the id of the episode.
     */
    suspend fun getExternalIntent(
        context: Context,
        animeId: Long,
        episodeId: Long,
        chosenVideo: Video?,
    ): Intent? {
        if (!initAnime(animeId, episodeId)) return null
        val hosters = EpisodeLoader.getHosters(context, episode, anime, source)

        val selectedVideo = chosenVideo
            ?: HosterLoader.getBestVideo(context, source, hosters)
            ?: throw Exception("Video list is empty")
        // Resolved here once, its headers and tracks may only be known after that
        var video = withIOContext {
            refreshedIfExpired(selectedVideo).let { HosterLoader.getResolvedVideo(source, it) ?: it }
        }

        var videoUrl = getVideoUrl(source, context, video) ?: return null

        if (video.usesHttpServer()) {
            val (success, port) = MainActivity.startHttpServerService(context, source.id)
            if (!success) {
                withUIContext {
                    context.toast(AYMR.strings.http_server_start_failure)
                }
                return null
            }

            video = video.copyHttpServer(port)
            videoUrl = getVideoUrl(source, context, video) ?: return null
        }

        val pkgName = playerPreferences.externalPlayerPreference().get()
        val subtitles = if (pkgName.isEmpty()) preferredSubtitles(video) else null
        // Web Video Caster reads the headers from the intent and has to see the real link to
        // play it in its own player or cast it.
        if (pkgName != WEB_VIDEO_CASTER) {
            videoUrl = withAudioTracks(videoUrl, video) ?: proxiedWithHeaders(videoUrl, video) ?: videoUrl
        }

        // AM (DISCORD) -->
        withIOContext {
            DiscordRPCService.setPlayerActivity(
                context = context,
                playerData = PlayerData(
                    incognitoMode = source.isNsfw(
                        appGraph.animeExtensionManager,
                    ) || basePreferences.incognitoMode.get(),
                    animeId = anime.id,
                    // AM (CU)>
                    animeTitle = anime.ogTitle,
                    episodeNumber = episode.episodeNumber.toString(),
                    thumbnailUrl = anime.thumbnailUrl,
                ),
            )
        }
        // <-- AM (DISCORD)

        return if (videoUrl.toString().startsWith("magnet:")) {
            torrentIntentForPackage(context, videoUrl, video)
        } else if (pkgName.isEmpty()) {
            Intent(Intent.ACTION_VIEW).apply {
                val link = if (subtitles != null && isPackageInstalled(SAMSUNG_PLAYER, context.packageManager)) {
                    VideoCacheProxy.headerProxy(appContext).withoutPlaylistName(videoUrl.toString()).toUri()
                } else {
                    videoUrl
                }
                setDataAndTypeAndNormalize(link, openableMimeType(context, videoUrl))
                addExtrasAndFlags(false, this)
                addVideoHeaders(false, video, this)
                subtitles?.let { (name, url) ->
                    putExtra("subs", arrayOf(url))
                    putExtra("subs.name", arrayOf(name))
                    putExtra("subs.enable", arrayOf(url))
                }
            }
        } else {
            getIntentForPackage(pkgName, context, videoUrl, video)
        }
    }

    suspend fun initAnime(animeId: Long, episodeId: Long): Boolean {
        anime = getAnime.await(animeId) ?: return false
        source = sourceManager.get(anime.source) ?: return false
        episode = getEpisodesByAnimeId.await(anime.id).find { it.id == episodeId } ?: return false

        this.animeId = animeId
        this.episodeId = episodeId

        return true
    }

    /**
     * Returns the [Uri] of the given video.
     *
     * @param context the application context.
     * @param video the video being sent to the external player.
     */
    private suspend fun getVideoUrl(source: AnimeSource, context: Context, video: Video): Uri? {
        val resolvedVideo = HosterLoader.getResolvedVideo(source, video)

        if (resolvedVideo == null || resolvedVideo.videoUrl.isEmpty()) {
            makeErrorToast(context, Exception("Video URL is empty. Instead watch Suavemente!"))
            return null
        } else {
            val uri = resolvedVideo.videoUrl.toUri()

            val isOnDevice = if (anime.source == LocalAnimeSource.ID) {
                true
            } else {
                downloadManager.isEpisodeDownloaded(
                    episodeName = episode.name,
                    episodeScanlator = episode.scanlator,
                    episodeUrl = episode.url,
                    animeTitle = anime.title,
                    sourceId = anime.source,
                    skipCache = true,
                )
            }

            return if (isOnDevice && uri.scheme != "content") {
                FileProvider.getUriForFile(
                    context,
                    context.applicationContext.packageName + ".provider",
                    File(uri.path!!),
                )
            } else {
                uri
            }
        }
    }

    /**
     * Returns the second to start the external player at.
     */
    private fun getLastSecondSeen(): Long {
        val preserveWatchPos = playerPreferences.preserveWatchingPosition().get()
        val isEpisodeWatched = episode.lastSecondSeen == episode.totalSeconds

        return if (episode.seen && (!preserveWatchPos || (preserveWatchPos && isEpisodeWatched))) {
            1L
        } else {
            episode.lastSecondSeen
        }
    }

    /**
     * Display an error toast in this [context].
     *
     * @param context the application context.
     * @param e the exception error to be displayed.
     */
    private suspend fun makeErrorToast(context: Context, e: Exception?) {
        withUIContext { context.toast(e?.message ?: "Cannot open episode") }
    }

    /**
     * Returns the [Intent] with added data to send to the given external player.
     *
     * @param pkgName the name of the package to send the [Intent] to.
     * @param context the application context.
     * @param uri the path data of the video.
     * @param video the video being sent to the external player.
     */
    private fun getIntentForPackage(pkgName: String, context: Context, uri: Uri, video: Video): Intent {
        return when (pkgName) {
            WEB_VIDEO_CASTER -> webVideoCasterIntent(pkgName, context, uri, video)
            else -> standardIntentForPackage(pkgName, context, uri, video)
        }
    }

    private fun webVideoCasterIntent(pkgName: String, context: Context, uri: Uri, video: Video): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/*")
            if (isPackageInstalled(pkgName, context.packageManager)) setPackage(WEB_VIDEO_CASTER)
            addExtrasAndFlags(true, this)

            val headers = Bundle()
            videoHeaders(video)?.forEach { (name, value) -> headers.putString(name, value) }

            val localLangName = LocaleHelper.getSimpleLocaleDisplayName()
            video.subtitleTracks.firstOrNull {
                it.lang.contains(localLangName, true)
            }?.let {
                putExtra("subtitle", it.url)
            } ?: video.subtitleTracks.firstOrNull()?.let {
                putExtra("subtitle", it.url)
            }

            putExtra("android.media.intent.extra.HTTP_HEADERS", headers)
        }
    }

    /**
     * Returns the [Intent] with added data to send to the given external player.
     *
     * @param pkgName the name of the package to send the [Intent] to.
     * @param context the application context.
     * @param uri the path data of the video.
     * @param video the video being sent to the external player.
     */
    private fun standardIntentForPackage(pkgName: String, context: Context, uri: Uri, video: Video): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            if (isPackageInstalled(pkgName, context.packageManager)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && pkgName.contains("vlc")) {
                    setPackage(pkgName)
                } else {
                    component = getComponent(pkgName)
                }
            }
            setDataAndType(uri, "video/*")
            addExtrasAndFlags(true, this)
            addVideoHeaders(true, video, this)

            // Add support for Subtitles to external players

            val localLangName = LocaleHelper.getSimpleLocaleDisplayName()
            val langIndex = video.subtitleTracks.indexOfFirst {
                it.lang.contains(localLangName, true)
            }
            val requestedLanguage = if (langIndex == -1) 0 else langIndex
            val requestedUrl = video.subtitleTracks.getOrNull(requestedLanguage)?.url

            // Just, Next, MX Player, mpv
            putExtra("subs", video.subtitleTracks.map { it.url.toUri() }.toTypedArray())
            putExtra("subs.name", video.subtitleTracks.map { it.lang }.toTypedArray())
            putExtra("subs.enable", requestedUrl?.let { arrayOf(it.toUri()) } ?: emptyArray())

            // VLC - seems to only work for local sub files
            requestedUrl?.let { putExtra("subtitles_location", it) }
        }
    }

    /**
     * Returns the [Intent] with added data to send to the given torrent external player.
     *
     * @param context the application context.
     * @param uri the path data of the video.
     * @param video the video being sent to the external player.
     */
    @Suppress("MagicNumber")
    private suspend fun torrentIntentForPackage(context: Context, uri: Uri, video: Video): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            if (isPackageInstalled(AMNIS, context.packageManager)) {
                if (uri.toString().startsWith("magnet:")) {
                    component = getComponent(AMNIS)
                }
            } else {
                withUIContext {
                    context.toast(TLMR.strings.install_amnis, 8)
                }
            }
            data = uri
            addExtrasAndFlags(true, this)
            addVideoHeaders(true, video, this)
        }
    }

    /**
     * Adds extras and flags to the given [Intent].
     *
     * @param isSupportedPlayer is it a supported external player.
     * @param intent the [Intent] that the extras and flags are added to.
     */
    private fun addExtrasAndFlags(isSupportedPlayer: Boolean, intent: Intent): Intent {
        return intent.apply {
            putExtra("title", anime.title + " - " + episode.name)
            putExtra("position", getLastSecondSeen().toInt())
            putExtra("return_result", true)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * Adds the headers of the video to the given [Intent].
     *
     * @param isSupportedPlayer is it a supported external player.
     * @param video the [Video] to get the headers from.
     * @param intent the [Intent] that the headers are added to.
     */
    private fun addVideoHeaders(isSupportedPlayer: Boolean, video: Video, intent: Intent): Intent {
        return intent.apply {
            val headers = videoHeaders(video) ?: return@apply
            putExtra("headers", headers.flatMap { (name, value) -> listOf(name, value) }.toTypedArray())
            if (!isSupportedPlayer) {
                putExtra("http-header-fields", headers.joinToString(",") { (name, value) -> "$name: $value" })
            }
        }
    }

    // A cached link may have expired, the player would only get an error from the host
    // (mp4upload answers 403), so it's checked first and the same video is loaded again.
    private suspend fun refreshedIfExpired(video: Video): Video {
        val url = video.videoUrl.toHttpUrlOrNull() ?: return video
        if (url.toString().isLoopbackUrl() || video.usesHttpServer()) return video
        val request = Request.Builder()
            .url(url)
            .headers(video.headers ?: (source as? AnimeHttpSource)?.headers ?: Headers.headersOf())
            .header("Range", "bytes=0-0")
            .build()
        val expired = try {
            appGraph.networkHelper.client.newCall(request).execute().use { it.code in EXPIRED_LINK_CODES }
        } catch (e: IOException) {
            logcat(LogPriority.WARN, e) { "Couldn't check the video link before opening it" }
            false
        }
        if (!expired) return video
        return reloadedVideo(video.videoTitle) ?: video
    }

    private suspend fun reloadedVideo(videoTitle: String): Video? {
        EpisodeLoader.invalidateCache(appContext, episode, source)
        return EpisodeLoader.getHosters(
            appContext,
            episode,
            anime,
            source,
            useCache = false,
        ).firstNotNullOfOrNull { hoster ->
            val state = EpisodeLoader.loadHosterVideos(appContext, source, hoster, force = true, useCache = false)
            (state as? HosterState.Ready)?.videoList?.find { it.videoTitle == videoTitle }
        }
    }

    // Players that ignore the headers in the intent still get the video, the cache proxy adds them.
    private fun proxiedWithHeaders(videoUrl: Uri, video: Video): Uri? {
        val url = videoUrl.toString()
        if (videoUrl.scheme !in setOf("http", "https") || url.isLoopbackUrl()) return null
        val headers = videoHeaders(video) ?: return null
        val requiredHeaders = Headers.Builder().apply { headers.forEach { (name, value) -> add(name, value) } }.build()
        return VideoCacheProxy.headerProxy(appContext).proxyUrl(url, requiredHeaders = requiredHeaders)?.toUri()
    }

    // AniTenshi: the players of other apps get a single link: when a video keeps its languages in tracks of their own,
    // the link is a playlist that lists them, first the one this app's player would pick.
    private suspend fun withAudioTracks(videoUrl: Uri, video: Video): Uri? {
        if (video.audioTracks.isEmpty() || videoUrl.scheme !in setOf("http", "https")) return null
        val audios = audioByPreference(video).map { track ->
            HlsAudio(video.audioTracks[track.id].url, track.name, LanguageTags.normalize(track.language))
        }
        return VideoCacheProxy.headerProxy(appContext)
            .playlistWithAudio(videoUrl.toString(), audios, requiredHeaders(video))
            ?.toUri()
    }

    // The languages of [video] kept in tracks of their own, first the one this app's player would pick.
    private suspend fun audioByPreference(video: Video): List<VideoTrack> {
        val tracks = video.audioTracks.mapIndexed { index, track -> VideoTrack(index, track.lang, track.lang) }
        val preferred = trackSelect.getPreferredTrackIndex(
            tracks,
            subtitle = false,
            audioLanguages = appGraph.getAnimeAudioLanguage.await(anime).languages,
        )
        return tracks.sortedByDescending { it == preferred }
    }

    // AniTenshi: the name and the link of the subtitles this app's player would show, for the player of the phone:
    // Samsung's takes one file, and only from a plain http link. Null when there are none, or they are off.
    private suspend fun preferredSubtitles(video: Video): Pair<String, Uri>? {
        val tracks = video.subtitleTracks.mapIndexed { index, track -> VideoTrack(index, track.lang, track.lang) }
        val saved = trackSelect.savedSubtitleChoice(anime.id)
        if (tracks.isEmpty() || saved?.off == true) return null
        val audio = audioByPreference(video).firstOrNull()
        val chosen = saved?.match(tracks)
            ?: trackSelect.getPreferredTrackIndex(
                tracks,
                audioLanguage = audio?.let {
                    val target = appGraph.getAnimeAudioLanguage.await(anime)
                    AudioLanguageTarget.audioLanguageOf(it.language, it.name, target)
                },
            )
            ?: tracks.first()
        return VideoCacheProxy.headerProxy(appContext)
            .subtitlesAsSubrip(video.subtitleTracks[chosen.id].url, requiredHeaders(video))
            ?.let { chosen.name to it.toUri() }
    }

    private fun requiredHeaders(video: Video): Headers = Headers.Builder()
        .apply { videoHeaders(video)?.forEach { (name, value) -> add(name, value) } }
        .build()

    private val trackSelect get() = TrackSelect(appGraph.subtitlePreferences, appGraph.audioPreferences)

    // Extensions may name headers in lower case, as OkHttp accepts, but some players only look
    // for the usual spelling (mp4upload answers 403 when its "referer" is dropped).
    private fun videoHeaders(video: Video): List<Pair<String, String>>? {
        val headers = video.headers ?: (source as? AnimeHttpSource)?.headers ?: return null
        return headers.map { (name, value) -> canonicalHeaderName(name) to value }
    }

    private fun canonicalHeaderName(name: String): String =
        name.split('-').joinToString("-") { part -> part.lowercase().replaceFirstChar { it.uppercase() } }

    /**
     * Returns the first of the video's [externalPlayerMimeTypes] that an app of this device opens.
     *
     * @param context the application context.
     * @param uri the path data of the video.
     */
    private fun openableMimeType(context: Context, uri: Uri): String {
        val types = externalPlayerMimeTypes(uri.path)
        return types.firstOrNull { type ->
            Intent(Intent.ACTION_VIEW)
                .setDataAndTypeAndNormalize(uri, type)
                .resolveActivity(context.packageManager) != null
        } ?: types.last()
    }

    /**
     * Returns the specific activity to be called.
     * If the package is a part of the supported external players
     *
     * @param packageName the name of the package.
     */
    private fun getComponent(packageName: String): ComponentName? {
        return when (packageName) {
            MPV_PLAYER -> ComponentName(packageName, "$packageName.MPVActivity")

            MX_PLAYER, MX_PLAYER_FREE, MX_PLAYER_PRO -> ComponentName(
                packageName,
                "$packageName.ActivityScreen",
            )

            VLC_PLAYER -> ComponentName(packageName, "$packageName.gui.video.VideoPlayerActivity")

            MPV_KT, MPV_KT_PREVIEW -> ComponentName(packageName, "live.mehiz.mpvkt.ui.player.PlayerActivity")

            MPV_REMOTE -> ComponentName(packageName, "$packageName.MainActivity")

            JUST_PLAYER -> ComponentName(packageName, "$packageName.PlayerActivity")

            NEXT_PLAYER -> ComponentName(packageName, "$packageName.feature.player.PlayerActivity")

            X_PLAYER -> ComponentName(packageName, "com.inshot.xplayer.activities.PlayerActivity")

            AMNIS -> ComponentName(packageName, "$packageName.gui.player.PlayerActivity")

            else -> null
        }
    }

    /**
     * Returns true if the given package is installed on the device.
     *
     * @param packageName the name of the package to be found.
     * @param packageManager the instance of the package manager provided by the device.
     */
    private fun isPackageInstalled(packageName: String, packageManager: PackageManager): Boolean {
        return try {
            packageManager.getPackageInfo(packageName, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    /**
     * Saves the episode's data based on whats returned by the external player.
     *
     * @param intent the [Intent] that contains the episode's position and duration.
     */
    @OptIn(DelicateCoroutinesApi::class)
    @Suppress("DEPRECATION")
    fun onActivityResult(context: Context, intent: Intent?) {
        val data = intent ?: return
        if (animeId == null || episodeId == null) return

        val anime = anime
        val currentExtEpisode = episode
        val currentPosition: Long
        val duration: Long
        val cause = data.getStringExtra("end_by") ?: ""

        // Check for position and duration as Long values
        if (cause.isNotEmpty()) {
            val positionExtra = data.extras?.get("position")
            currentPosition = if (positionExtra is Int) {
                positionExtra.toLong()
            } else {
                positionExtra as? Long ?: 0L
            }
            val durationExtra = data.extras?.get("duration")
            duration = if (durationExtra is Int) {
                durationExtra.toLong()
            } else {
                durationExtra as? Long ?: 0L
            }
        } else {
            if (data.extras?.get("extra_position") != null) {
                currentPosition = data.getLongExtra("extra_position", 0L)
                duration = data.getLongExtra("extra_duration", 0L)
            } else {
                currentPosition = data.getIntExtra("position", 0).toLong()
                duration = data.getIntExtra("duration", 0).toLong()
            }
        }

        // Update the episode's progress and history
        scope.launchIO {
            // AM (DISCORD) -->
            DiscordRPCService.setAnimeScreen(context, DiscordRPCService.lastUsedScreen)
            // <-- AM (DISCORD)
            if (cause == "playback_completion" || (currentPosition == duration && duration == 0L)) {
                saveEpisodeProgress(
                    currentExtEpisode,
                    anime,
                    currentExtEpisode.totalSeconds,
                    currentExtEpisode.totalSeconds,
                )
            } else {
                saveEpisodeProgress(currentExtEpisode, anime, currentPosition, duration)
            }
            saveEpisodeHistory(currentExtEpisode)
        }
    }

    // List of all the required Injectable classes
    private val upsertHistory by lazy { appGraph.upsertAnimeHistory }
    private val updateEpisode by lazy { appGraph.updateEpisode }
    private val getAnime by lazy { appGraph.getAnime }
    private val sourceManager by lazy { appGraph.animeSourceManager }
    private val getEpisodesByAnimeId by lazy { appGraph.getEpisodesByAnimeId }
    private val getTracks by lazy { appGraph.getAnimeTracks }
    private val insertTrack by lazy { appGraph.insertAnimeTrack }
    private val downloadManager by lazy { appGraph.animeDownloadManager }
    private val delayedTrackingStore by lazy { appGraph.delayedAnimeTrackingStore }
    private val playerPreferences by lazy { appGraph.playerPreferences }
    private val downloadPreferences by lazy { appGraph.downloadPreferences }
    private val trackPreferences by lazy { appGraph.trackPreferences }
    private val basePreferences by lazy { appGraph.basePreferences }

    /**
     * Saves this episode's last seen history if incognito mode isn't on.
     *
     * @param currentEpisode the episode to update.
     */
    private suspend fun saveEpisodeHistory(currentEpisode: Episode) {
        if (basePreferences.incognitoMode.get()) return
        upsertHistory.await(
            AnimeHistoryUpdate(currentEpisode.id, Date()),
        )
    }

    /**
     * Saves this episode's progress (last seen second and whether it's seen).
     * Only if incognito mode isn't on
     *
     * @param currentEpisode the episode to update.
     * @param anime the anime of the episode.
     * @param lastSecondSeen the position of the episode.
     * @param totalSeconds the duration of the episode.
     */
    private suspend fun saveEpisodeProgress(
        currentEpisode: Episode?,
        anime: Anime,
        lastSecondSeen: Long,
        totalSeconds: Long,
    ) {
        if (basePreferences.incognitoMode.get()) return
        val currEp = currentEpisode ?: return

        if (totalSeconds > 0L) {
            val progress = playerPreferences.progressPreference().get()
            val seen = if (!currEp.seen) lastSecondSeen >= totalSeconds * progress else true
            updateEpisode.await(
                EpisodeUpdate(
                    id = currEp.id,
                    seen = seen,
                    bookmark = currEp.bookmark,
                    fillermark = currEp.fillermark,
                    lastSecondSeen = lastSecondSeen,
                    totalSeconds = totalSeconds,
                ),
            )
            if (trackPreferences.autoUpdateTrack.get() && currEp.seen) {
                updateTrackEpisodeSeen(currEp.episodeNumber, anime)
            }
            // AniTenshi: watched to the end in the external player: the other devices get it too (quiet sync,
            // not more often than every 10 minutes)
            if (seen && !currEp.seen) {
                SyncDataJob.startAfterProgress(appContext)
            }
            if (seen) {
                deleteEpisodeIfNeeded(currentEpisode, anime)
            }
        }
    }

    /**
     * Determines if deleting option is enabled and nth to last episode actually exists.
     * If both conditions are satisfied enqueues episode for delete
     *
     * @param episode the episode, which is going to be marked as seen.
     * @param anime the anime of the episode.
     */
    private suspend fun deleteEpisodeIfNeeded(episode: Episode, anime: Anime) {
        // Determine which episode should be deleted and enqueue
        val sortFunction: (Episode, Episode) -> Int = when (anime.sorting) {
            Anime.EPISODE_SORTING_SOURCE -> { c1, c2 -> c2.sourceOrder.compareTo(c1.sourceOrder) }
            Anime.EPISODE_SORTING_NUMBER -> { c1, c2 -> c1.episodeNumber.compareTo(c2.episodeNumber) }
            Anime.EPISODE_SORTING_UPLOAD_DATE -> { c1, c2 -> c1.dateUpload.compareTo(c2.dateUpload) }
            else -> throw NotImplementedError("Unknown sorting method")
        }

        val episodes = getEpisodesByAnimeId.await(anime.id)
            .sortedWith { e1, e2 -> sortFunction(e1, e2) }

        val currentEpisodePosition = episodes.indexOf(episode)
        val removeAfterSeenSlots = downloadPreferences.removeAfterReadSlots.get()
        val episodeToDelete = episodes.getOrNull(currentEpisodePosition - removeAfterSeenSlots)

        // Check if deleting option is enabled and episode exists
        if (removeAfterSeenSlots != -1 && episodeToDelete != null) {
            enqueueDeleteSeenEpisodes(episodeToDelete, anime)
        }
    }

    /**
     * Starts the service that updates the last episode seen in sync services.
     * This operation will run in a background thread and errors are ignored.
     *
     * @param episodeNumber the episode number to be updated.
     * @param anime the anime of the episode.
     */
    private suspend fun updateTrackEpisodeSeen(episodeNumber: Double, anime: Anime) {
        if (!trackPreferences.autoUpdateTrack.get()) return

        val trackerManager = appGraph.trackerManager
        val context = appContext

        withIOContext {
            getTracks.await(anime.id)
                .mapNotNull { track ->
                    val tracker = trackerManager.get(track.trackerId)
                    if (tracker != null &&
                        tracker.isLoggedIn &&
                        tracker is AnimeTracker &&
                        episodeNumber > track.lastEpisodeSeen
                    ) {
                        val updatedTrack = track.copy(lastEpisodeSeen = episodeNumber)

                        // We want these to execute even if the presenter is destroyed and leaks
                        // for a while. The view can still be garbage collected.
                        async {
                            runCatching {
                                if (context.isOnline()) {
                                    tracker.animeService.update(updatedTrack.toDbTrack(), true)
                                    insertTrack.await(updatedTrack)
                                } else {
                                    delayedTrackingStore.addAnime(track.animeId, lastEpisodeSeen = episodeNumber)
                                    DelayedAnimeTrackingUpdateJob.setupTask(context)
                                }
                            }
                        }
                    } else {
                        null
                    }
                }
                .awaitAll()
                .mapNotNull { it.exceptionOrNull() }
                .forEach { logcat(LogPriority.INFO, it) }
        }
    }

    /**
     * Enqueues an [Episode] to be deleted later.
     *
     * @param episode the episode being deleted.
     * @param anime the anime of the episode.
     */
    private suspend fun enqueueDeleteSeenEpisodes(episode: Episode, anime: Anime) {
        if (episode.seen) {
            withIOContext {
                downloadManager.enqueueEpisodesToDelete(
                    listOf(episode),
                    anime,
                )
            }
        }
    }

    companion object {
        @Volatile
        private var instance: ExternalIntents? = null

        fun externalIntents(context: Context): ExternalIntents {
            return instance ?: synchronized(this) {
                instance ?: ExternalIntents(context.applicationContext).also { instance = it }
            }
        }

        // What hosts answer to an expired or revoked link. Others, like 416 or 429, don't mean a new
        // link would help.
        private val EXPIRED_LINK_CODES = setOf(401, 403, 404, 410)

        /**
         * Used to direct the [Intent] of a chosen episode to an external player.
         *
         * @param context the application context.
         * @param animeId the id of the anime.
         * @param episodeId the id of the episode.
         */
        suspend fun newIntent(context: Context, animeId: Long, episodeId: Long, video: Video?): Intent? {
            return externalIntents(context).getExternalIntent(context, animeId, episodeId, video)
        }
    }
}

private const val ANY_VIDEO = "video/*"

/**
 * AniTenshi: the types to offer a video with, the most precise first. The last is always the one every player takes:
 * the players that come with a phone know neither "video/any", which was used for a link without an extension, nor
 * the first type of HLS.
 */
internal fun externalPlayerMimeTypes(path: String?): List<String> =
    when (path?.substringAfterLast('.')?.lowercase()) {
        "mp4" -> listOf("video/mp4", ANY_VIDEO)
        "mkv" -> listOf("video/x-matroska", ANY_VIDEO)
        "m3u8" -> listOf("application/x-mpegURL", "application/vnd.apple.mpegurl", ANY_VIDEO)
        else -> listOf(ANY_VIDEO)
    }

// List of supported external players and their packages
const val MPV_PLAYER = "is.xyz.mpv"
const val MX_PLAYER = "com.mxtech.videoplayer"
const val MX_PLAYER_FREE = "com.mxtech.videoplayer.ad"
const val MX_PLAYER_PRO = "com.mxtech.videoplayer.pro"
const val VLC_PLAYER = "org.videolan.vlc"
const val MPV_KT = "live.mehiz.mpvkt"
const val MPV_KT_PREVIEW = "live.mehiz.mpvkt.preview"
const val MPV_REMOTE = "com.husudosu.mpvremote"
const val JUST_PLAYER = "com.brouken.player"
const val NEXT_PLAYER = "dev.anilbeesetti.nextplayer"
const val X_PLAYER = "video.player.videoplayer"
const val WEB_VIDEO_CASTER = "com.instantbits.cast.webvideo"
const val AMNIS = "com.amnis"
private const val SAMSUNG_PLAYER = "com.samsung.android.video"
