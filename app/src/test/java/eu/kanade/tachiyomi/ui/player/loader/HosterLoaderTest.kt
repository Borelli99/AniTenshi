package eu.kanade.tachiyomi.ui.player.loader

import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class HosterLoaderTest {

    @Test
    fun `waits while an earlier hoster is still loading`() {
        val states = listOf(
            HosterState.Loading("UPNShare"),
            ready("Voe", video("voe-720")),
        )

        assertNull(HosterLoader.selectNextInOrder(states))
    }

    @Test
    fun `starts with the first ready hoster once the earlier ones settled`() {
        val states = listOf(
            HosterState.Error("HLS"),
            ready("UPNShare"),
            ready("Voe", video("voe-720")),
            HosterState.Loading("Byse"),
        )

        assertEquals(2 to 0, HosterLoader.selectNextInOrder(states))
    }

    @Test
    fun `a preferred video wins even if earlier hosters are still loading`() {
        val states = listOf(
            HosterState.Loading("UPNShare"),
            ready("Voe", video("voe-720"), video("voe-1080", preferred = true)),
        )

        assertEquals(1 to 1, HosterLoader.selectNextInOrder(states))
    }

    @Test
    fun `skips videos that already failed`() {
        val states = listOf(
            ready("Voe", video("voe-1080"), video("voe-720"), states = listOf(Video.State.ERROR, Video.State.QUEUE)),
        )

        assertEquals(0 to 1, HosterLoader.selectNextInOrder(states))
    }

    @Test
    fun `a video that gets its url when resolved is playable`() {
        val download = Video(videoUrl = "", videoTitle = "1080p MKV", initialized = false)
        val states = listOf(
            ready("HD-1", Video(videoUrl = "", videoTitle = "broken", initialized = true)),
            ready("HD-1 Download", download),
        )

        assertEquals(1 to 0, HosterLoader.selectNextInOrder(states))
        assertEquals(1 to 0, HosterLoader.selectBestVideo(states))
    }

    @Test
    fun `a hoster whose media mpv can't read is left for the next one`() {
        val hls = ready(
            "HD-1",
            video("sub-1080"),
            video("sub-720"),
            video("dub-1080"),
            states = listOf(Video.State.ERROR, Video.State.QUEUE, Video.State.QUEUE),
        )
        val states = listOf(HosterLoader.withUntriedFailed(hls, failedIdx = 0), ready("HD-1 Download", video("mkv")))

        assertEquals(true, HosterLoader.failsWholeHoster("unrecognized file format"))
        assertEquals(false, HosterLoader.failsWholeHoster("loading failed: HTTP error 403 Forbidden"))
        assertEquals(true, HosterLoader.failsWholeHoster("loading failed: HTTP error 429 Too Many Requests"))
        assertEquals(false, HosterLoader.isRateLimited("Failed to open http://localhost:42912/_kp/1/video.m3u8"))
        assertEquals(true, HosterLoader.isRateLimited("http: HTTP error 429"))
        assertEquals(1 to 0, HosterLoader.selectNextInOrder(states))
    }

    @Test
    fun `without hosters only the videos of the failed server are left`() {
        val mixed = ready(
            Hoster.NO_HOSTER_LIST,
            video("Voe - 1080p"),
            video("Voe - 720p"),
            video("Okru:1080p"),
            video("voe:480p"),
            states = listOf(Video.State.ERROR, Video.State.QUEUE, Video.State.QUEUE, Video.State.READY),
        )

        val left = HosterLoader.withUntriedFailed(mixed, failedIdx = 0)

        assertEquals(
            listOf(Video.State.ERROR, Video.State.ERROR, Video.State.QUEUE, Video.State.ERROR),
            left.videoState,
        )
        assertEquals(0 to 2, HosterLoader.selectNextInOrder(listOf(left)))
    }

    @Test
    fun `the video that was playing before the pick that failed stays playable`() {
        val hoster = ready(
            "HD-1",
            video("sub-1080"),
            video("sub-720"),
            video("sub-480"),
            states = listOf(Video.State.READY, Video.State.ERROR, Video.State.QUEUE),
        )

        val left = HosterLoader.withUntriedFailed(hoster, failedIdx = 1, playedIdx = 0)

        assertEquals(listOf(Video.State.READY, Video.State.ERROR, Video.State.ERROR), left.videoState)
    }

    @Test
    fun `reports no video once every hoster settled without a playable one`() {
        val states = listOf(
            HosterState.Error("HLS"),
            HosterState.Idle("Mega"),
            ready("Voe", video("voe-720"), states = listOf(Video.State.ERROR)),
        )

        assertEquals(-1 to -1, HosterLoader.selectNextInOrder(states))
    }

    @Test
    fun `a video too big for the device gives way to the next quality that fits`() {
        val hoster = ready("Server", video("360p"), video("2160p"), video("1080p"), video("720p"))

        assertEquals(3, HosterLoader.selectLighter(hoster, playingIdx = 2) { true })
        // 2160p would really be 2880 lines here, and only a quality up to 1088 lines fits
        assertEquals(3, HosterLoader.selectLighter(hoster, playingIdx = 1) { scale -> 2880 * scale <= 1088 })
    }

    @Test
    fun `the lowest quality is tried when none is known to fit`() {
        val hoster = ready("Server", video("1080p"), video("720p"), video("480p"))

        assertEquals(2, HosterLoader.selectLighter(hoster, playingIdx = 0) { false })
    }

    @Test
    fun `the lowest quality stays, however big it is`() {
        val hoster = ready("Server", video("1080p"), video("720p"))

        assertNull(HosterLoader.selectLighter(hoster, playingIdx = 1) { true })
        assertNull(HosterLoader.selectLighter(ready("Server", video("Video"), video("720p")), playingIdx = 0) { true })
    }

    @Test
    fun `a lighter video is one of the same server and in the same language`() {
        val mixed = ready(
            Hoster.NO_HOSTER_LIST,
            video("Voe - 1080p (Sub) - 1.2 GB"),
            video("Voe - 720p (Dub) - 700 MB"),
            video("Okru - 720p (Sub) - 700 MB"),
            video("Voe - 480p (Sub) - 300 MB"),
        )

        assertEquals(3, HosterLoader.selectLighter(mixed, playingIdx = 0) { true })
    }

    @Test
    fun `a quality that failed is not tried again`() {
        val hoster = ready(
            "Server",
            video("Full HD 1080p"),
            video("HD 720p"),
            video("SD 480p"),
            states = listOf(Video.State.READY, Video.State.ERROR, Video.State.QUEUE),
        )

        assertEquals(2, HosterLoader.selectLighter(hoster, playingIdx = 0) { true })
    }

    @Test
    fun `the quality is read from the title unless the source gives it`() {
        assertEquals(1080, HosterLoader.qualityOf(video("Okru:1080p60")))
        assertEquals(1080, HosterLoader.qualityOf(video("1920x1080 AAC")))
        assertEquals(2160, HosterLoader.qualityOf(video("4K HEVC")))
        assertEquals(720, HosterLoader.qualityOf(Video(videoTitle = "Mirror 1080p", resolution = 720)))
        assertNull(HosterLoader.qualityOf(video("Episode 1080")))
    }

    private fun video(url: String, preferred: Boolean = false) =
        Video(videoUrl = "https://cdn.example/$url", videoTitle = url, preferred = preferred)

    private fun ready(
        name: String,
        vararg videos: Video,
        states: List<Video.State> = List(videos.size) { Video.State.QUEUE },
    ) = HosterState.Ready(name, videos.toList(), states)
}
