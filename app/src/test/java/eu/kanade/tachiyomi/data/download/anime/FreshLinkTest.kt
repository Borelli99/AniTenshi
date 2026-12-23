package eu.kanade.tachiyomi.data.download.anime

import eu.kanade.tachiyomi.network.HttpException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.io.IOException
import kotlin.time.Duration.Companion.minutes

class FreshLinkTest {

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    fun `asks for a new link only when the link itself may be at fault`(
        description: String,
        error: Throwable,
        mayHelp: Boolean,
    ) {
        assertEquals(mayHelp, error.freshLinkMayHelp(), description)
    }

    companion object {
        @JvmStatic
        fun cases() = listOf(
            Arguments.of("expired link", relayFailure("HTTP 403"), true),
            Arguments.of("link that is gone", HttpException(410), true),
            Arguments.of("expired link, told by FFmpeg", ffmpegError("Server returned 403 Forbidden"), true),
            Arguments.of("page instead of a video", Exception("Downloaded video is empty"), true),
            Arguments.of("error without a message", IOException(), true),
            Arguments.of("rate limited", HttpException(429), false),
            Arguments.of("MEGA transfer quota", relayFailure("HTTP 509"), false),
            Arguments.of("server that stopped sending", DownloadStalledException(3.minutes), false),
            Arguments.of("full storage", ffmpegError("No space left on device"), false),
            Arguments.of("folder that can't be written", ffmpegError("Error opening output files"), false),
        )

        private fun relayFailure(reason: String) =
            StreamRelayException("Couldn't fetch https://host/video.mp4: $reason", IOException(reason))

        private fun ffmpegError(reason: String) = Exception("Error in ffmpeg: $reason")
    }
}
