package eu.kanade.tachiyomi.ui.player.controls

import androidx.compose.runtime.MonotonicFrameClock
import eu.kanade.tachiyomi.ui.player.controls.PlayerTvFocus.Companion.NEXT
import eu.kanade.tachiyomi.ui.player.controls.PlayerTvFocus.Companion.PLAY_PAUSE
import eu.kanade.tachiyomi.ui.player.controls.PlayerTvFocus.Companion.PREVIOUS
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Test

/** AniTenshi: when the focus has to go back to the middle of the player, instead of to the arrow that closes it. */
class PlayerTvFocusTest {

    private val tvFocus = PlayerTvFocus(enabled = true)

    @Test
    fun `the loading circle takes the focus of play and pause`() {
        tvFocus.onFocusChanged(PLAY_PAUSE, true)
        tvFocus.isLeavingMiddle(hasPrevious = true, hasNext = true) shouldBe true
    }

    @Test
    fun `next turns off on the last episode and previous on the first`() {
        tvFocus.onFocusChanged(NEXT, true)
        tvFocus.isLeavingMiddle(hasPrevious = true, hasNext = true) shouldBe false
        tvFocus.isLeavingMiddle(hasPrevious = true, hasNext = false) shouldBe true

        val other = PlayerTvFocus(enabled = true)
        other.onFocusChanged(PREVIOUS, true)
        other.isLeavingMiddle(hasPrevious = true, hasNext = false) shouldBe false
        other.isLeavingMiddle(hasPrevious = false, hasNext = true) shouldBe true
    }

    @Test
    fun `a seek from the bar leaves the focus on the bar`() {
        // The bar has no name: play and pause just lose the focus
        tvFocus.onFocusChanged(PLAY_PAUSE, true)
        tvFocus.onFocusChanged(PLAY_PAUSE, false)
        tvFocus.isLeavingMiddle(hasPrevious = true, hasNext = true) shouldBe false
        tvFocus.lastFocused shouldBe PLAY_PAUSE
    }

    @Test
    fun `another button in focus keeps it`() {
        tvFocus.onFocusChanged(PLAY_PAUSE, true)
        // The new one may speak before the old one
        tvFocus.onFocusChanged("quality", true)
        tvFocus.onFocusChanged(PLAY_PAUSE, false)
        tvFocus.isLeavingMiddle(hasPrevious = false, hasNext = false) shouldBe false
        tvFocus.lastFocused shouldBe "quality"
    }

    @Test
    fun `it is still owed when the arrow took the focus before it was given back`() {
        tvFocus.onFocusChanged(PLAY_PAUSE, true)
        tvFocus.isLeavingMiddle(hasPrevious = true, hasNext = true) shouldBe true
        tvFocus.onFocusChanged("title", true)
        tvFocus.isLeavingMiddle(hasPrevious = true, hasNext = false) shouldBe true
    }

    @Test
    fun `given back or not on screen, it is no longer owed`() = runBlocking<Unit> {
        tvFocus.onFocusChanged(PLAY_PAUSE, true)
        tvFocus.isLeavingMiddle(hasPrevious = true, hasNext = true) shouldBe true
        withContext(EveryFrame) { tvFocus.settleMiddle() }
        tvFocus.isLeavingMiddle(hasPrevious = true, hasNext = true) shouldBe false
    }

    @Test
    fun `hidden controls start again from play and pause`() {
        tvFocus.onFocusChanged(NEXT, true)
        tvFocus.isLeavingMiddle(hasPrevious = true, hasNext = false) shouldBe true
        tvFocus.reset()
        tvFocus.isLeavingMiddle(hasPrevious = true, hasNext = false) shouldBe false
        tvFocus.lastFocused shouldBe null
    }

    private object EveryFrame : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R = onFrame(0L)
    }
}
