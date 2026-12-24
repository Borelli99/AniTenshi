package eu.kanade.tachiyomi.ui.player.loader

import android.content.Context
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import kotlin.coroutines.cancellation.CancellationException

class HosterLoader {
    companion object {
        /**
         * Check for the best video from the current hosterState.
         *
         * The first video with the `preferred` attribute is selected, however
         * if no such video is selected the first video with a url, or one still to be resolved, is selected.
         * If there are no viable videos at all, an error is thrown.
         *
         * @return the indices of the hoster & video
         */
        fun selectBestVideo(hosterState: List<HosterState>): Pair<Int, Int> {
            val availableHosters = hosterState.withIndex()
                .filter { (_, state) -> state is HosterState.Ready }

            // Check for first preferred
            val isPreferred: (Pair<Video, Video.State>) -> Boolean = { (v, s) ->
                v.preferred && (s == Video.State.READY || s == Video.State.QUEUE)
            }
            val prefHosterIdx = availableHosters.indexOfFirst {
                (it.value as HosterState.Ready).let { hoster ->
                    hoster.videoList zip hoster.videoState
                }.any(isPreferred)
            }
            if (prefHosterIdx != -1) {
                val videoList = (availableHosters[prefHosterIdx].value as HosterState.Ready).let { hoster ->
                    hoster.videoList zip hoster.videoState
                }
                val prefVideoIdx = videoList.indexOfFirst(isPreferred)
                return availableHosters[prefHosterIdx].index to prefVideoIdx
            }

            // Check for first video that has a url or gets one when resolved
            val firstValid: (Pair<Video, Video.State>) -> Boolean = { (v, s) ->
                v.canPlay() && (s == Video.State.READY || s == Video.State.QUEUE)
            }
            val firstAvailableHosterIdx = availableHosters.indexOfFirst {
                (it.value as HosterState.Ready).let { hoster ->
                    hoster.videoList zip hoster.videoState
                }.any(firstValid)
            }
            if (firstAvailableHosterIdx != -1) {
                val videoList = (availableHosters[firstAvailableHosterIdx].value as HosterState.Ready).let { hoster ->
                    hoster.videoList zip hoster.videoState
                }
                val firstVideoIdx = videoList.indexOfFirst(firstValid)
                return availableHosters[firstAvailableHosterIdx].index to firstVideoIdx
            }

            // No success
            return Pair(-1, -1)
        }

        /**
         * Picks the video to play next while hosters are still loading, honouring the hoster order.
         *
         * A `preferred` video is returned as soon as its hoster is ready. Otherwise the first
         * playable video is taken from the first hoster that is ready, but only once every hoster
         * before it has settled, so a fast hoster never jumps ahead of a higher priority one.
         *
         * @return the indices of the hoster & video, `null` when an earlier hoster is still
         * loading, or `(-1, -1)` when every hoster settled without a playable video.
         */
        fun selectNextInOrder(hosterState: List<HosterState>): Pair<Int, Int>? {
            hosterState.forEachIndexed { hosterIdx, state ->
                if (state !is HosterState.Ready) return@forEachIndexed
                val videoIdx = state.indexOfFirstPlayable { it.preferred }
                if (videoIdx != -1) return hosterIdx to videoIdx
            }

            hosterState.forEachIndexed { hosterIdx, state ->
                when (state) {
                    is HosterState.Loading -> return null

                    is HosterState.Ready -> {
                        val videoIdx = state.indexOfFirstPlayable { it.canPlay() }
                        if (videoIdx != -1) return hosterIdx to videoIdx
                    }

                    is HosterState.Idle, is HosterState.Error -> {}
                }
            }
            return -1 to -1
        }

        // Links such as file downloads only get their url from resolveVideo, right before playing
        private fun Video.canPlay(): Boolean = videoUrl.isNotEmpty() || !initialized

        /**
         * Whether mpv's [errorMessage] means the hoster sends something that isn't media, such as a
         * playlist only an updated extension could decrypt, or that it is rate limiting. The hoster's
         * other videos would fail the same way, so trying each one only sends the host a burst of
         * requests that keeps it rate limiting.
         */
        fun failsWholeHoster(errorMessage: String): Boolean =
            errorMessage.contains("unrecognized file format", ignoreCase = true) ||
                isRateLimited(errorMessage)

        /** Whether the host answered 429: asking it again for fresh links only extends the limit. */
        fun isRateLimited(errorMessage: String): Boolean =
            RATE_LIMITED.containsMatchIn(errorMessage) || errorMessage.contains("Too Many Requests", ignoreCase = true)

        // A bare "429" also shows up in the ports and URLs of the failing link
        private val RATE_LIMITED = Regex("""\bHTTP error 429\b""", RegexOption.IGNORE_CASE)

        /**
         * [state] with every video not tried yet marked as failed, so the next hoster is picked.
         *
         * AniTenshi: an extension without hosters lists the videos of all its servers together, so there only the ones
         * of the server of the video at [failedIdx] fail with it. The video at [playedIdx], which was playing until the
         * user picked the failed one, is kept to go back to.
         */
        fun withUntriedFailed(state: HosterState.Ready, failedIdx: Int, playedIdx: Int? = null): HosterState.Ready {
            fun serverOf(idx: Int) = HosterPriority.serverName(state.videoList[idx].videoTitle).lowercase()
            val failedServer = if (state.name == Hoster.NO_HOSTER_LIST) serverOf(failedIdx) else null
            return state.copy(
                videoState = state.videoState.mapIndexed { idx, videoState ->
                    val untried = videoState == Video.State.QUEUE || videoState == Video.State.READY
                    val failsToo = failedServer == null || serverOf(idx) == failedServer
                    if (untried && failsToo && idx != playedIdx) Video.State.ERROR else videoState
                },
            )
        }

        /**
         * AniTenshi: the video to play instead of the one at [playingIdx] when that is too big for the device: the same
         * server's next quality that [fits], or its lowest one. Titles only say how the qualities compare, not their
         * real size, so [fits] gets how tall a quality is next to the playing one (0.67 for 720p next to 1080p).
         * Videos that differ by more than the quality, such as a dub, are left out.
         *
         * @return null if there is no lower quality left to try.
         */
        fun selectLighter(state: HosterState.Ready, playingIdx: Int, fits: (Double) -> Boolean): Int? {
            val playing = state.videoList.getOrNull(playingIdx) ?: return null
            val playingQuality = qualityOf(playing) ?: return null
            val playingTitle = titleWithoutNumbers(playing)
            val lighter = state.videoList.indices.mapNotNull { idx ->
                val video = state.videoList[idx]
                val videoState = state.videoState[idx]
                val playable = (videoState == Video.State.QUEUE || videoState == Video.State.READY) && video.canPlay()
                qualityOf(video)
                    ?.takeIf { playable && it < playingQuality && titleWithoutNumbers(video) == playingTitle }
                    ?.let { idx to it }
            }
            val best = lighter.filter { (_, quality) -> fits(quality.toDouble() / playingQuality) }
                .maxByOrNull { it.second }
                ?: lighter.minByOrNull { it.second }
            return best?.first
        }

        /** AniTenshi: the lines of a video as its source tells them, like 1080 for "Okru:1080p" or "1920x1080". */
        fun qualityOf(video: Video): Int? {
            video.resolution?.takeIf { it > 0 }?.let { return it }
            val match = QUALITY.find(video.videoTitle) ?: return null
            return match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.toInt() ?: 2160
        }

        private fun titleWithoutNumbers(video: Video): String =
            video.videoTitle.lowercase()
                .replace(QUALITY, " ")
                .replace(QUALITY_NAMES, " ")
                .replace(AMOUNT, " ")
                .filter { it.isLetter() }

        private val QUALITY =
            Regex("""\b\d{3,4}x(\d{3,4})\b|(?<!\d)(\d{3,4})p(?![a-z])|\b4k\b""", RegexOption.IGNORE_CASE)
        private val AMOUNT = Regex("""\d+(?:[.,]\d+)?\s*(?:[kmg]i?bp?s?|fps)\b""", RegexOption.IGNORE_CASE)
        private val QUALITY_NAMES = Regex("""\b(?:full ?hd|fhd|uhd|qhd|hd|sd)\b""", RegexOption.IGNORE_CASE)

        private fun HosterState.Ready.indexOfFirstPlayable(predicate: (Video) -> Boolean): Int {
            return videoList.indices.firstOrNull { idx ->
                val state = videoState[idx]
                (state == Video.State.QUEUE || state == Video.State.READY) && predicate(videoList[idx])
            } ?: -1
        }

        /**
         * Return the first video that resolves, trying hosters one at a time in priority order so
         * hosters after the working one are never extracted. Within a hoster, `preferred` videos
         * are tried first.
         *
         * @param source The source for the episode
         * @param hosterList the list of hosters
         * @return the video, or null if no valid video was found
         */
        suspend fun getBestVideo(context: Context, source: AnimeSource, hosterList: List<Hoster>): Video? =
            getBestHosterVideo(context, source, hosterList)?.second

        /**
         * Like [getBestVideo], but also returns the hoster of the video.
         *
         * @param isExcluded skips videos that already failed, e.g. in a previous download attempt.
         * It receives the video before it's resolved.
         */
        suspend fun getBestHosterVideo(
            context: Context,
            source: AnimeSource,
            hosterList: List<Hoster>,
            isExcluded: (Hoster, Video) -> Boolean = { _, _ -> false },
        ): Pair<Hoster, Video>? {
            hosterList.forEach { hoster ->
                val hosterState = EpisodeLoader.loadHosterVideos(context, source, hoster)
                    .markExcluded { isExcluded(hoster, it) }
                if (hosterState !is HosterState.Ready) return@forEach

                val candidates = hosterState.videoList.indices
                    .filter { hosterState.videoState[it] == Video.State.QUEUE }
                    .sortedByDescending { hosterState.videoList[it].preferred }
                candidates.forEach { videoIdx ->
                    val resolvedVideo = getResolvedVideo(source, hosterState.videoList[videoIdx])
                    if (resolvedVideo?.videoUrl?.isNotEmpty() == true) return hoster to resolvedVideo
                }
            }
            return null
        }

        private fun HosterState.markExcluded(isExcluded: (Video) -> Boolean): HosterState {
            if (this !is HosterState.Ready) return this
            return copy(
                videoState = videoState.mapIndexed { idx, state ->
                    if (isExcluded(videoList[idx])) Video.State.ERROR else state
                },
            )
        }

        suspend fun getResolvedVideo(source: AnimeSource?, video: Video): Video? {
            val resolvedVideo = if (source is AnimeHttpSource && !video.initialized) {
                try {
                    source.resolveVideo(video)
                } catch (e: Exception) {
                    if (e is CancellationException) {
                        throw e
                    }

                    null
                }
            } else {
                video
            }

            return resolvedVideo?.copy(initialized = true)
        }
    }
}
