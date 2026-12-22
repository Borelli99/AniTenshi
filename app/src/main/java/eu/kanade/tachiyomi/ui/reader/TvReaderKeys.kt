package eu.kanade.tachiyomi.ui.reader

import android.view.KeyEvent
import kotlin.time.Duration.Companion.seconds

/** AniTenshi: who takes a key of the remote control in the reader on a TV. */
enum class TvReaderAction {
    /** The reader, as on a phone with a keyboard: the arrows turn the pages, the menu key opens and closes the menu. */
    Reader,

    /** OK with the menu hidden: the menu opens when the key is released. */
    OpenMenu,

    /** The menu on screen: the arrows move between its buttons and OK presses the one in focus. */
    Menu,

    /** Nobody: the release of a key that was pressed somewhere else (a panel that just closed). */
    Consume,
}

/**
 * AniTenshi: the remote control in the reader on a TV.
 *
 * With the menu hidden the arrows turn the pages and OK opens the menu. With the menu shown the same keys belong to
 * the menu: before, the pages took them all and its buttons could not be reached.
 *
 * Who takes a key is decided when it is pressed and stays so until it is released, even if the menu opens or closes
 * by itself in the meantime: an arrow pressed in the menu must never end up turning a page.
 */
class TvReaderKeys {

    private val held = mutableMapOf<Int, TvReaderAction>()

    fun actionFor(keyCode: Int, isDown: Boolean, repeatCount: Int, menuVisible: Boolean): TvReaderAction {
        if (!isOk(keyCode) && !isArrow(keyCode)) return TvReaderAction.Reader
        if (!isDown) return held.remove(keyCode) ?: TvReaderAction.Consume
        // The first press always decides again: the release of the last one may have gone to a panel
        if (repeatCount == 0) held.remove(keyCode)
        return held.getOrPut(keyCode) {
            when {
                menuVisible -> TvReaderAction.Menu
                isOk(keyCode) -> TvReaderAction.OpenMenu
                else -> TvReaderAction.Reader
            }
        }
    }

    companion object {
        /** How long the menu stays on screen after the last key. */
        val MENU_TIMEOUT = 6.seconds

        /**
         * The index of the page one step after or before the one on screen, for the arrows on the page bar of the menu;
         * null at the ends of the chapter. With two pages on screen ([doublePage]) a step forward skips both.
         */
        fun pageStep(currentPage: Int, totalPages: Int, doublePage: Boolean, forward: Boolean): Int? {
            val index = currentPage - 1
            val target = when {
                !forward -> index - 1
                doublePage -> index + 2
                else -> index + 1
            }
            return target.takeIf { index >= 0 && it in 0..<totalPages }
        }

        private fun isOk(keyCode: Int): Boolean = keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER

        private fun isArrow(keyCode: Int): Boolean = keyCode == KeyEvent.KEYCODE_DPAD_UP ||
            keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
    }
}
