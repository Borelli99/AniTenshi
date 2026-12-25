package eu.kanade.tachiyomi.ui.player

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource

class ExternalPlayerMimeTypesTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = ["", "/stream", "/stream.php", "/v1.5/stream", "/a.avi", "/a.mp4", "/a.mkv", "/a.m3u8"])
    fun `the last type is the one every player takes`(path: String?) {
        externalPlayerMimeTypes(path).last() shouldBe "video/*"
    }

    @Test
    fun `a link without an extension is any video`() {
        externalPlayerMimeTypes("/token/key/stream") shouldContainExactly listOf("video/*")
    }

    @Test
    fun `the precise type comes first`() {
        externalPlayerMimeTypes("/film.mp4").first() shouldBe "video/mp4"
        externalPlayerMimeTypes("/film.MKV").first() shouldBe "video/x-matroska"
    }

    @Test
    fun `a playlist is offered with both types of HLS`() {
        externalPlayerMimeTypes("/master.m3u8") shouldContainExactly
            listOf("application/x-mpegURL", "application/vnd.apple.mpegurl", "video/*")
    }
}
