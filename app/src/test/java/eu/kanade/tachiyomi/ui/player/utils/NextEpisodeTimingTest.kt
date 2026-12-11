package eu.kanade.tachiyomi.ui.player.utils

import eu.kanade.tachiyomi.animesource.model.ChapterType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NextEpisodeTimingTest {

    // An episode of 23:50 with the ending from 21:20, as in the preview
    private val duration = 1430f
    private val endingStart = 1280f

    @Test
    fun knownEndingShowsTheButtonFromItsStart() {
        assertEquals(endingStart, NextEpisodeTiming.showFrom(listOf(endingStart), duration))
    }

    @Test
    fun withoutEndingTheButtonShowsInTheLast90Seconds() {
        assertEquals(1340f, NextEpisodeTiming.showFrom(emptyList(), duration))
    }

    @Test
    fun endingInTheFirstHalfDoesNotCount() {
        assertEquals(1340f, NextEpisodeTiming.showFrom(listOf(300f), duration))
        assertEquals(endingStart, NextEpisodeTiming.showFrom(listOf(300f, endingStart), duration))
    }

    @Test
    fun theFirstEndingOfTheSecondHalfWins() {
        assertEquals(endingStart, NextEpisodeTiming.showFrom(listOf(1400f, endingStart), duration))
    }

    @Test
    fun shortVideoShowsTheButtonInItsSecondHalf() {
        assertEquals(60f, NextEpisodeTiming.showFrom(emptyList(), 120f))
    }

    @Test
    fun unknownLengthNeverShowsTheButton() {
        assertNull(NextEpisodeTiming.showFrom(listOf(endingStart), 0f))
        assertFalse(NextEpisodeTiming.isShown(1300f, 0f, null, hasNextEpisode = true))
    }

    @Test
    fun buttonShowsFromItsMomentUntilTheEnd() {
        val from = NextEpisodeTiming.showFrom(listOf(endingStart), duration)
        assertFalse(NextEpisodeTiming.isShown(1279f, duration, from, hasNextEpisode = true))
        assertTrue(NextEpisodeTiming.isShown(1280f, duration, from, hasNextEpisode = true))
        assertTrue(NextEpisodeTiming.isShown(1430f, duration, from, hasNextEpisode = true))
        // Seeking back before the moment hides it again
        assertFalse(NextEpisodeTiming.isShown(1000f, duration, from, hasNextEpisode = true))
    }

    @Test
    fun lastEpisodeNeverShowsTheButton() {
        val from = NextEpisodeTiming.showFrom(listOf(endingStart), duration)
        assertFalse(NextEpisodeTiming.isShown(1400f, duration, from, hasNextEpisode = false))
    }

    @Test
    fun endingChaptersAreRecognized() {
        assertTrue(NextEpisodeTiming.isEnding(ChapterType.Ending, ""))
        assertTrue(NextEpisodeTiming.isEnding(ChapterType.Other, "ED"))
        assertTrue(NextEpisodeTiming.isEnding(ChapterType.Other, "ED2"))
        assertTrue(NextEpisodeTiming.isEnding(ChapterType.Other, " Ending 2"))
        assertTrue(NextEpisodeTiming.isEnding(ChapterType.Other, "Credits"))
        assertTrue(NextEpisodeTiming.isEnding(ChapterType.Other, "End Credits"))
        assertFalse(NextEpisodeTiming.isEnding(ChapterType.Other, "Edit"))
        assertFalse(NextEpisodeTiming.isEnding(ChapterType.Other, "Part B"))
        assertFalse(NextEpisodeTiming.isEnding(ChapterType.Other, "Preview"))
        assertFalse(NextEpisodeTiming.isEnding(ChapterType.Opening, "ED"))
    }

    @Test
    fun autoPlayRingFillsUntilTheEnd() {
        assertEquals(0f, NextEpisodeTiming.autoPlayProgress(endingStart, duration, endingStart))
        assertEquals(0.5f, NextEpisodeTiming.autoPlayProgress(1355f, duration, endingStart))
        assertEquals(1f, NextEpisodeTiming.autoPlayProgress(duration, duration, endingStart))
        assertEquals(0f, NextEpisodeTiming.autoPlayProgress(1000f, duration, endingStart))
        assertEquals(0f, NextEpisodeTiming.autoPlayProgress(1300f, duration, null))
    }
}
