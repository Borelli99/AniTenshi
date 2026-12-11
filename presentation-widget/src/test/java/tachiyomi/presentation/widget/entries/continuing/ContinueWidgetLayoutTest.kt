package tachiyomi.presentation.widget.entries.continuing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ContinueWidgetLayoutTest {

    // A phone widget four cells wide
    private val phoneWidth = 366f

    @Test
    fun oneCellHighShowsTheWideRowWithThePlayButton() {
        val layout = ContinueWidgetLayout.of(phoneWidth, 101f)
        assertEquals(ContinueWidgetMode.ROW, layout.mode)
        assertEquals(1, layout.titleCount)
        assertEquals(50f, layout.rowCoverWidth, 0.01f)
        assertEquals(75f, layout.rowCoverHeight, 0.01f)
        assertEquals(48f, layout.playButtonSize, 0.01f)
        assertEquals(216f, layout.rowTextWidth, 0.01f)
        assertTrue(layout.showRowBar)
    }

    @Test
    fun aShortRowKeepsCoverAndButtonInside() {
        val layout = ContinueWidgetLayout.of(phoneWidth, 70f)
        assertEquals(ContinueWidgetMode.ROW, layout.mode)
        assertEquals(44f, layout.rowCoverHeight, 0.01f)
        assertEquals(44f, layout.playButtonSize, 0.01f)
        assertFalse(layout.showRowBar)
    }

    @Test
    fun twoCellsHighShowsFourCoversLikeTheHome() {
        val layout = ContinueWidgetLayout.of(phoneWidth, 200f)
        assertEquals(ContinueWidgetMode.GRID, layout.mode)
        assertEquals(4, layout.titleCount)
        assertEquals(78.5f, layout.coverWidth, 0.01f)
        assertEquals(117.75f, layout.coverHeight, 0.01f)
    }

    @Test
    fun threeCellsHighShowsTheWideRowAndFourCovers() {
        val layout = ContinueWidgetLayout.of(phoneWidth, 300f)
        assertEquals(ContinueWidgetMode.ROW_AND_GRID, layout.mode)
        assertEquals(4, layout.columns)
        assertEquals(5, layout.titleCount)
    }

    @Test
    fun aShortWidgetGetsSmallerCoversAndMoreOfThem() {
        val layout = ContinueWidgetLayout.of(phoneWidth, 170f)
        assertEquals(ContinueWidgetMode.GRID, layout.mode)
        assertEquals(90f, layout.coverHeight, 0.01f)
        assertEquals(60f, layout.coverWidth, 0.01f)
        assertEquals(5, layout.columns)
    }

    @Test
    fun aWideTabletWidgetShowsTenTitlesAtMost() {
        val large = ContinueWidgetLayout.of(800f, 300f)
        assertEquals(ContinueWidgetMode.ROW_AND_GRID, large.mode)
        assertEquals(10, large.titleCount)
        assertEquals(10, ContinueWidgetLayout.of(1200f, 200f).titleCount)
    }

    @Test
    fun aNarrowWidgetHidesThePlayButton() {
        val layout = ContinueWidgetLayout.of(180f, 90f)
        assertEquals(ContinueWidgetMode.ROW, layout.mode)
        assertFalse(layout.showPlayButton)
        // A cover 42.7 × 64 dp: the widget is 64 dp tall inside
        assertEquals(152f - 64f / 1.5f - 12f, layout.rowTextWidth, 0.01f)
    }

    @Test
    fun theCoversAlwaysFit() {
        for (width in 180..1000 step 7) {
            for (height in 40..800 step 9) {
                val layout = ContinueWidgetLayout.of(width.toFloat(), height.toFloat())
                if (layout.mode == ContinueWidgetMode.ROW) continue
                val innerWidth = width - 2 * ContinueWidgetLayout.PADDING_HORIZONTAL
                val used = layout.columns * layout.coverWidth +
                    (layout.columns - 1) * ContinueWidgetLayout.COVER_GAP
                assertTrue(used <= innerWidth + 0.01f, "too wide at $width × $height")
                assertTrue(layout.titleCount <= ContinueWidgetLayout.MAX_TITLES)
            }
        }
    }

    @Test
    fun theWholeLabelWhenItFits() {
        assertEquals(
            ContinuePill("Ep. 5", showIcon = true, fontSize = 10.5f),
            ContinuePill.fit("Ep. 5", "5", 78.5f, 1f),
        )
    }

    @Test
    fun aLongNumberShowsAlone() {
        assertEquals(
            ContinuePill("1165", showIcon = true, fontSize = 10.5f),
            ContinuePill.fit("Cap. 1165", "1165", 78.5f, 1f),
        )
    }

    @Test
    fun bigSystemFontsDropTheIconBeforeTheNumber() {
        assertEquals(ContinuePill("12", showIcon = false, fontSize = 10.5f), ContinuePill.fit("Ep. 12", "12", 60f, 2f))
    }

    @Test
    fun theNumberIsNeverCut() {
        val pill = ContinuePill.fit("Cap. 1165.5", "1165.5", 52f, 2f)
        assertEquals("1165.5", pill.text)
        assertEquals(ContinuePill.SMALL_FONT_SIZE, pill.fontSize, 0f)
    }

    @Test
    fun notStartedHasNoProgress() {
        assertNull(ContinueProgress.percent(0, 1_440_000))
        assertNull(ContinueProgress.minutesLeft(0, 1_440_000))
        assertNull(ContinueProgress.minutesLeft(60_000, 0))
    }

    @Test
    fun minutesLeftAreRoundedUp() {
        assertEquals(12, ContinueProgress.minutesLeft(720_000, 1_440_000))
        assertEquals(12, ContinueProgress.minutesLeft(730_000, 1_440_000))
        assertEquals(1, ContinueProgress.minutesLeft(1_439_000, 1_440_000))
        assertNull(ContinueProgress.minutesLeft(1_440_000, 1_440_000))
    }

    @Test
    fun percentOnceStarted() {
        assertEquals(50, ContinueProgress.percent(720_000, 1_440_000))
        assertEquals(1, ContinueProgress.percent(1_000, 1_440_000))
        assertEquals(100, ContinueProgress.percent(1_500_000, 1_440_000))
    }
}
