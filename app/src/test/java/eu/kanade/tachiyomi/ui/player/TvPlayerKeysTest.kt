package eu.kanade.tachiyomi.ui.player

import android.view.KeyEvent
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class TvPlayerKeysTest {

    private fun action(
        keyCode: Int,
        controlsShown: Boolean = false,
        overlayOpen: Boolean = false,
        paused: Boolean = false,
        repeatCount: Int = 0,
    ) = TvPlayerKeys.actionFor(keyCode, controlsShown, overlayOpen, paused, repeatCount)

    @Test
    fun `OK with the controls hidden pauses and shows them`() {
        action(KeyEvent.KEYCODE_DPAD_CENTER) shouldBe TvPlayerAction.PauseAndShowControls
        action(KeyEvent.KEYCODE_ENTER) shouldBe TvPlayerAction.PauseAndShowControls
        action(KeyEvent.KEYCODE_NUMPAD_ENTER) shouldBe TvPlayerAction.PauseAndShowControls
    }

    @Test
    fun `OK while already paused only shows the controls`() {
        action(KeyEvent.KEYCODE_DPAD_CENTER, paused = true) shouldBe TvPlayerAction.ShowControls
    }

    @Test
    fun `holding OK counts once`() {
        action(KeyEvent.KEYCODE_DPAD_CENTER, repeatCount = 1) shouldBe TvPlayerAction.Consume
        action(KeyEvent.KEYCODE_DPAD_CENTER, controlsShown = true, repeatCount = 3) shouldBe TvPlayerAction.Consume
    }

    @Test
    fun `up and down with the controls hidden show them`() {
        action(KeyEvent.KEYCODE_DPAD_UP) shouldBe TvPlayerAction.ShowControls
        action(KeyEvent.KEYCODE_DPAD_DOWN) shouldBe TvPlayerAction.ShowControls
    }

    @Test
    fun `left and right with the controls hidden seek`() {
        action(KeyEvent.KEYCODE_DPAD_LEFT) shouldBe TvPlayerAction.SeekBackward
        action(KeyEvent.KEYCODE_DPAD_RIGHT) shouldBe TvPlayerAction.SeekForward
        // Holding an arrow keeps seeking
        action(KeyEvent.KEYCODE_DPAD_RIGHT, repeatCount = 4) shouldBe TvPlayerAction.SeekForward
    }

    @Test
    fun `with the controls shown an arrow left over never seeks`() {
        listOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
        ).forEach { action(it, controlsShown = true) shouldBe TvPlayerAction.Consume }
    }

    @Test
    fun `OK with the controls shown and no button in focus plays or pauses`() {
        action(KeyEvent.KEYCODE_DPAD_CENTER, controlsShown = true) shouldBe TvPlayerAction.PlayPause
    }

    @Test
    fun `what an open panel leaves never reaches the video`() {
        listOf(
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
        ).forEach {
            action(it, overlayOpen = true) shouldBe TvPlayerAction.Consume
            action(it, controlsShown = true, overlayOpen = true) shouldBe TvPlayerAction.Consume
        }
        action(KeyEvent.KEYCODE_BACK, overlayOpen = true) shouldBe TvPlayerAction.PassThrough
    }

    @Test
    fun `other keys work as before`() {
        listOf(
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_SPACE,
        ).forEach {
            action(it) shouldBe TvPlayerAction.PassThrough
            action(it, controlsShown = true) shouldBe TvPlayerAction.PassThrough
        }
    }
}
