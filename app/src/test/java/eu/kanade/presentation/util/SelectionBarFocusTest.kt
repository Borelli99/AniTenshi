package eu.kanade.presentation.util

import androidx.compose.ui.geometry.Rect
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.presentation.core.util.closestTo
import tachiyomi.presentation.core.util.isLastOfLine

/**
 * From which elements the arrow right of a remote control goes to the bar for the selected ones, and which one is
 * selected when a command of the bar takes the last one away.
 */
@Execution(ExecutionMode.CONCURRENT)
class SelectionBarFocusTest {

    // Two lines of covers, the second one not full
    private val covers = listOf(
        Rect(0f, 0f, 100f, 150f),
        Rect(110f, 0f, 210f, 150f),
        Rect(220f, 0f, 320f, 150f),
        Rect(0f, 160f, 100f, 310f),
        Rect(110f, 160f, 210f, 310f),
    )

    private fun lastOnes(rects: List<Rect>, isRtl: Boolean = false): List<Int> =
        rects.indices.filter { isLastOfLine(rects[it], rects, isRtl) }

    @Test
    fun `the last cover of each line, also of one that is not full`() {
        lastOnes(covers) shouldBe listOf(2, 4)
    }

    @Test
    fun `every row of a list`() {
        val rows = List(3) { Rect(0f, it * 60f, 400f, it * 60f + 60f) }
        lastOnes(rows) shouldBe listOf(0, 1, 2)
    }

    @Test
    fun `a cover of the next category, not on the screen, does not count`() {
        // Nothing is left of it, cut at the right edge
        val hidden = Rect(330f, 0f, 330f, 150f)
        covers.indices.filter { isLastOfLine(covers[it], covers + hidden, isRtl = false) } shouldBe listOf(2, 4)
    }

    @Test
    fun `a line cut by the top of the list`() {
        val cut = covers.map { Rect(it.left, maxOf(it.top - 120f, 0f), it.right, it.bottom - 120f) }
        lastOnes(cut) shouldBe listOf(2, 4)
    }

    @Test
    fun `towards the left where the text goes that way`() {
        val mirrored = covers.map { Rect(320f - it.right, it.top, 320f - it.left, it.bottom) }
        lastOnes(mirrored, isRtl = true) shouldBe listOf(2, 4)
    }

    @Test
    fun `a row deleted leaves its place to the next one, also before the list closes up`() {
        val rows = List(4) { Rect(0f, it * 60f, 400f, it * 60f + 60f) }
        val spot = rows[1]
        closestTo(spot, rows - spot) shouldBe 1
        closestTo(spot, rows.dropLast(1)) shouldBe 1
    }

    @Test
    fun `the last row deleted leaves it to the one before`() {
        val rows = List(4) { Rect(0f, it * 60f, 400f, it * 60f + 60f) }
        closestTo(rows.last(), rows.dropLast(1)) shouldBe 2
    }

    @Test
    fun `a cover deleted leaves its place to the next one`() {
        closestTo(covers[1], covers - covers[1]) shouldBe 1
        closestTo(covers[1], covers.dropLast(1)) shouldBe 1
        closestTo(covers[4], covers.dropLast(1)) shouldBe 3
    }

    @Test
    fun `nothing left to select`() {
        closestTo(covers[0], emptyList()) shouldBe null
    }
}
