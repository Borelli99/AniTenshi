package eu.kanade.presentation.util

import android.view.KeyEvent
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.presentation.core.util.isRepeatedConfirm

class HeldConfirmTest {

    private val confirmKeys = listOf(
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
    )

    @Test
    fun `a press of OK counts`() {
        confirmKeys.forEach { isRepeatedConfirm(it, repeatCount = 0) shouldBe false }
    }

    @Test
    fun `OK held down does not press again what a long press opened`() {
        confirmKeys.forEach {
            isRepeatedConfirm(it, repeatCount = 1) shouldBe true
            isRepeatedConfirm(it, repeatCount = 20) shouldBe true
        }
    }

    @Test
    fun `an arrow held down keeps moving`() {
        listOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
        ).forEach { isRepeatedConfirm(it, repeatCount = 5) shouldBe false }
    }
}
