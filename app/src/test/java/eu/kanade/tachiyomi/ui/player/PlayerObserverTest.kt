package eu.kanade.tachiyomi.ui.player

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlayerObserverTest {

    @Test
    fun `a short wait of FFmpeg doesn't give up on a server`() {
        listOf(0, 1, 3, 5).forEach { seconds ->
            assertFalse(PlayerObserver.isLongReconnect("http: Will reconnect at 0 in $seconds second(s).\n"))
            assertFalse(PlayerObserver.isLongReconnect("http: Will retry at 0 in $seconds second(s).\n"))
        }
    }

    @Test
    fun `a long wait of FFmpeg gives up on a server`() {
        assertTrue(PlayerObserver.isLongReconnect("http: Will reconnect at 0 in 7 second(s).\n"))
        assertTrue(PlayerObserver.isLongReconnect("http: Will retry at 0 in 7 second(s).\n"))
        assertTrue(
            PlayerObserver.isLongReconnect(
                "http: Will reconnect at 1234 in 15 second(s), error=Connection timed out.\n",
            ),
        )
    }

    @Test
    fun `other messages don't count`() {
        assertFalse(PlayerObserver.isLongReconnect("http: HTTP error 503 Service Unavailable"))
        assertFalse(PlayerObserver.isLongReconnect("Opening failed or was aborted: http://host/15 second"))
    }
}
