package eu.kanade.tachiyomi.ui.home

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ContinueSelectionTest {

    private data class Title(val id: Long, val left: Long, val lastActivity: Long)

    private fun pick(titles: List<Title>, hidden: Set<String> = emptySet(), limit: Int = 30) =
        continueSelection(
            entries = titles,
            hidden = hidden,
            limit = limit,
            id = { it.id },
            remaining = { it.left },
            lastActivity = { it.lastActivity },
        ).map { it.id }

    @Test
    fun mostRecentFirst() {
        val titles = listOf(Title(1, 3, 100), Title(2, 1, 300), Title(3, 5, 200))
        assertEquals(listOf(2L, 3L, 1L), pick(titles))
    }

    @Test
    fun oneRowPerTitleEvenInManyCategories() {
        val titles = listOf(Title(1, 3, 100), Title(1, 3, 100), Title(2, 1, 50))
        assertEquals(listOf(1L, 2L), pick(titles))
    }

    @Test
    fun titlesWithNothingLeftAreLeftOut() {
        val titles = listOf(Title(1, 0, 900), Title(2, 2, 100))
        assertEquals(listOf(2L), pick(titles))
    }

    @Test
    fun titlesHiddenInTheHomeAreLeftOut() {
        val titles = listOf(Title(1, 3, 900), Title(2, 2, 100), Title(3, 1, 50))
        assertEquals(listOf(2L), pick(titles, hidden = setOf("1", "3")))
    }

    @Test
    fun onlyTheFirstOnesWithALimit() {
        val titles = (1L..12L).map { Title(it, 1, it) }
        assertEquals(listOf(12L, 11L, 10L, 9L), pick(titles, limit = 4))
    }
}
