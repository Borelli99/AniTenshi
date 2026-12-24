package eu.kanade.presentation.components

/**
 * AniTenshi: the texts written in a search field that the page has not given back yet as its query. The page answers a
 * moment later: without this the answer to the first letter deleted the ones typed in the meantime.
 */
internal class TypedQueries {

    private val waiting = ArrayDeque<String>()

    fun typed(text: String) {
        waiting.addLast(text)
    }

    /**
     * Whether the field, that now has [text], must take the [query] of the page: only when the page changed it by
     * itself, not when it answers to something typed.
     */
    fun mustShow(query: String, text: String): Boolean {
        val answered = waiting.indexOf(query)
        if (query == text || answered < 0) {
            waiting.clear()
            return query != text
        }
        repeat(answered + 1) { waiting.removeFirst() }
        return false
    }
}
