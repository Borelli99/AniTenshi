package mihon.core.navigation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class FocusSpotTest {

    private fun card(x: Int, vararg labels: String) =
        FocusSpot(labels.toList(), Rect(Offset(x * 100f, 0f), Size(90f, 120f)))

    @Test
    fun `the same card in the same place is found right away`() {
        val left = card(4, "Naruto", "Ep. 3")
        assertEquals(left, left.findIn(listOf(card(0, "Bleach"), card(4, "Naruto", "Ep. 3")), settled = false))
    }

    @Test
    fun `a card with the same words elsewhere waits for the screen to load`() {
        val left = card(4, "Naruto")
        val other = card(0, "Naruto")
        assertNull(left.findIn(listOf(other), settled = false))
        assertEquals(other, left.findIn(listOf(other), settled = true))
    }

    @Test
    fun `of two cards with the same words the closest one is chosen`() {
        val left = card(4, "Naruto")
        assertEquals(card(5, "Naruto"), left.findIn(listOf(card(0, "Naruto"), card(5, "Naruto")), settled = true))
    }

    @Test
    fun `a card that moved and says another episode is found by its title`() {
        val left = card(4, "Naruto", "Ep. 3")
        val others = listOf(card(0, "Naruto", "Ep. 4"), card(4, "Bleach", "Ep. 1"))
        assertEquals(others[0], left.findIn(others, settled = true))
    }

    @Test
    fun `a card that went away leaves its place to the one that took it`() {
        val left = card(1, "Naruto")
        val others = listOf(card(0, "Bleach"), card(1, "One Piece"))
        assertEquals(others[1], left.findIn(others, settled = true))
    }

    @Test
    fun `nothing is chosen when its place is empty`() {
        assertNull(card(4, "Naruto").findIn(listOf(card(0, "Bleach")), settled = true))
        assertNull(card(4, "Naruto").findIn(emptyList(), settled = true))
    }

    @Test
    fun `an icon without words is known by its place`() {
        val left = card(3)
        assertEquals(card(3), left.findIn(listOf(card(0), card(3)), settled = false))
        assertNull(left.findIn(listOf(card(0)), settled = true))
    }
}
