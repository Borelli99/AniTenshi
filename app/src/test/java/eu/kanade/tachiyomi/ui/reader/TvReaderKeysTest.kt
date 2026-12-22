package eu.kanade.tachiyomi.ui.reader

import android.view.KeyEvent
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class TvReaderKeysTest {

    private val keys = TvReaderKeys()
    private val arrows = listOf(
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT,
    )
    private val okKeys = listOf(
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
    )

    private fun press(keyCode: Int, menuVisible: Boolean, repeatCount: Int = 0) =
        keys.actionFor(keyCode, isDown = true, repeatCount = repeatCount, menuVisible = menuVisible)

    private fun release(keyCode: Int, menuVisible: Boolean) =
        keys.actionFor(keyCode, isDown = false, repeatCount = 0, menuVisible = menuVisible)

    @Test
    fun `with the menu hidden the arrows turn the pages`() {
        arrows.forEach {
            press(it, menuVisible = false) shouldBe TvReaderAction.Reader
            release(it, menuVisible = false) shouldBe TvReaderAction.Reader
        }
    }

    @Test
    fun `with the menu hidden OK opens it`() {
        okKeys.forEach {
            press(it, menuVisible = false) shouldBe TvReaderAction.OpenMenu
            release(it, menuVisible = false) shouldBe TvReaderAction.OpenMenu
        }
    }

    @Test
    fun `with the menu shown the arrows and OK belong to it`() {
        (arrows + okKeys).forEach {
            press(it, menuVisible = true) shouldBe TvReaderAction.Menu
            release(it, menuVisible = true) shouldBe TvReaderAction.Menu
        }
    }

    @Test
    fun `an arrow pressed in the menu never turns a page, even if the menu closes before its release`() {
        press(KeyEvent.KEYCODE_DPAD_LEFT, menuVisible = true) shouldBe TvReaderAction.Menu
        press(KeyEvent.KEYCODE_DPAD_LEFT, menuVisible = false, repeatCount = 1) shouldBe TvReaderAction.Menu
        release(KeyEvent.KEYCODE_DPAD_LEFT, menuVisible = false) shouldBe TvReaderAction.Menu
    }

    @Test
    fun `a release without its press does nothing`() {
        release(KeyEvent.KEYCODE_DPAD_CENTER, menuVisible = false) shouldBe TvReaderAction.Consume
        release(KeyEvent.KEYCODE_DPAD_RIGHT, menuVisible = false) shouldBe TvReaderAction.Consume
    }

    @Test
    fun `a press forgets a release that never came`() {
        press(KeyEvent.KEYCODE_DPAD_RIGHT, menuVisible = false) shouldBe TvReaderAction.Reader
        press(KeyEvent.KEYCODE_DPAD_RIGHT, menuVisible = true) shouldBe TvReaderAction.Menu
    }

    @Test
    fun `the other keys stay with the reader`() {
        listOf(KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_VOLUME_UP).forEach {
            press(it, menuVisible = true) shouldBe TvReaderAction.Reader
            release(it, menuVisible = false) shouldBe TvReaderAction.Reader
        }
    }

    @Test
    fun `the page bar goes one page at a time and stops at the ends`() {
        fun step(currentPage: Int, forward: Boolean, doublePage: Boolean = false) =
            TvReaderKeys.pageStep(currentPage, totalPages = 20, doublePage = doublePage, forward = forward)

        step(1, forward = true) shouldBe 1
        step(5, forward = false) shouldBe 3
        step(1, forward = false) shouldBe null
        step(20, forward = true) shouldBe null
        // Pages 1-2 on screen: forward to 3, and from 3-4 back to 2, that shows 1-2
        step(1, forward = true, doublePage = true) shouldBe 2
        step(3, forward = false, doublePage = true) shouldBe 1
        step(19, forward = true, doublePage = true) shouldBe null
    }

    @Test
    fun `the page bar does nothing before the pages are known`() {
        TvReaderKeys.pageStep(currentPage = -1, totalPages = -1, doublePage = false, forward = true) shouldBe null
        TvReaderKeys.pageStep(currentPage = -1, totalPages = 20, doublePage = false, forward = true) shouldBe null
    }
}
