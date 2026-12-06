package eu.kanade.domain.entries

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RelatedEntryMatcherTest {

    @Test
    fun linksAreComparedWithoutDomainCaseAndSlashes() {
        assertEquals("/anime/overlord-4-uluvg", normalizeRelatedUrl("/anime/overlord-4-uLUvg"))
        assertEquals("/anime/overlord-4-uluvg", normalizeRelatedUrl("https://www.site.net/anime/overlord-4-uLUvg"))
        assertEquals("/anime/overlord-4-uluvg", normalizeRelatedUrl("http://animesaturn.cx/anime/overlord-4-uLUvg/"))
        assertEquals("/anime/overlord-4-uluvg", normalizeRelatedUrl("//animesaturn.net//anime/overlord-4-uLUvg#top"))
        assertEquals("/anime/overlord-4-uluvg", normalizeRelatedUrl(" anime/overlord-4-uLUvg "))
    }

    @Test
    fun queryStaysPartOfTheLink() {
        assertEquals("/title.php?id=12", normalizeRelatedUrl("https://site.org/title.php/?id=12"))
        assertFalse(normalizeRelatedUrl("/title.php?id=12") == normalizeRelatedUrl("/title.php?id=13"))
    }

    @Test
    fun blankLinkIsEmpty() {
        assertEquals("", normalizeRelatedUrl(""))
        assertEquals("", normalizeRelatedUrl("https://site.org/"))
    }

    @Test
    fun openEntryWithTheSameLinkIsRecognized() {
        val matcher = RelatedEntryMatcher("/anime/overlord-4-uLUvg", listOf("Overlord 4"))
        assertTrue(matcher.matches("https://www.animesaturn.net/anime/overlord-4-uLUvg/", "Another title"))
    }

    @Test
    fun openEntryWithANewerLinkIsRecognizedByTitle() {
        // Saved before AnimeSaturn's redesign, given back by the search with the new link.
        val matcher = RelatedEntryMatcher("/anime/Overlord-4", listOf("Overlord 4", "Overlord 4"))
        assertTrue(matcher.matches("/anime/overlord-4-uLUvg", "Overlord 4"))
        assertTrue(matcher.matches("/anime/overlord-4-uLUvg", "  overlord   4 "))
    }

    @Test
    fun customTitleAndSourceTitleBothCount() {
        val matcher = RelatedEntryMatcher("/anime/Overlord-4", listOf("My Overlord", "Overlord 4"))
        assertTrue(matcher.matches("/anime/overlord-4-uLUvg", "Overlord 4"))
        assertTrue(matcher.matches("/anime/overlord-4-uLUvg", "My Overlord"))
    }

    @Test
    fun otherEntriesAreKept() {
        val matcher = RelatedEntryMatcher("/anime/overlord-4-uLUvg", listOf("Overlord 4"))
        assertFalse(matcher.matches("/anime/overlord-4-ita-dVQu2", "Overlord 4 Dub ITA"))
        assertFalse(matcher.matches("/anime/overlord-3-Cniej", "Overlord 3"))
        assertFalse(matcher.matches("/anime/overlord-kKXAQ", "Overlord"))
    }

    @Test
    fun blankTitleNeverMatches() {
        val matcher = RelatedEntryMatcher("/anime/a", listOf("", " "))
        assertFalse(matcher.matches("/anime/b", ""))
        assertFalse(matcher.matches("", " "))
    }
}
