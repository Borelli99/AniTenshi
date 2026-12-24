package eu.kanade.presentation.components

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TypedQueriesTest {

    private val queries = TypedQueries()

    @Test
    fun `a late answer keeps the letters typed after it`() {
        queries.typed("n")
        queries.typed("na")
        queries.typed("nar")

        assertFalse(queries.mustShow("n", text = "nar"))
        assertFalse(queries.mustShow("na", text = "nar"))
        assertFalse(queries.mustShow("nar", text = "nar"))
    }

    @Test
    fun `an answer that skips some letters keeps them all`() {
        queries.typed("n")
        queries.typed("na")
        queries.typed("nar")

        assertFalse(queries.mustShow("na", text = "naru"))
        // Already answered: this one comes from the page
        assertTrue(queries.mustShow("n", text = "naru"))
    }

    @Test
    fun `a query chosen by the page goes in the field`() {
        assertTrue(queries.mustShow("one piece", text = ""))

        queries.typed("n")
        assertTrue(queries.mustShow("naruto", text = "n"))
    }

    @Test
    fun `the page can empty the field after something typed and deleted`() {
        queries.typed("a")
        queries.typed("")
        queries.typed("a")

        assertFalse(queries.mustShow("a", text = "a"))
        assertTrue(queries.mustShow("", text = "a"))
    }
}
