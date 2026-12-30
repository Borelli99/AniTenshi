package eu.kanade.domain.items

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SourceDateTest {

    private val now = 1_800_000_000_000L
    private val day = 24 * 60 * 60 * 1000L

    @Test
    fun dateFoundAtFetchTimeIsUnknown() {
        assertTrue(isUnknownUploadDate(dateUpload = 0L, dateFetch = now))
        assertTrue(isUnknownUploadDate(dateUpload = now, dateFetch = now + 27))
        assertFalse(isUnknownUploadDate(dateUpload = now - 3 * day, dateFetch = now))
    }

    @Test
    fun realSourceDateIsKept() {
        assertEquals(now - 3 * day, sanitizedSourceDate(now - 3 * day, storedDate = 0L, storedFetch = now - day, now))
    }

    @Test
    fun currentTimeFromSourceKeepsStoredDate() {
        // 0 = keep what is stored (e.g. an air date from AniList)
        assertEquals(0L, sanitizedSourceDate(now - 5_000, storedDate = now - 400 * day, storedFetch = now - day, now))
        assertEquals(0L, sanitizedSourceDate(0L, storedDate = now - 400 * day, storedFetch = now - day, now))
    }

    @Test
    fun earlierMadeUpDateGoesBackToFetchTime() {
        val fetch = now - 10 * day
        assertEquals(fetch, sanitizedSourceDate(now - 5_000, storedDate = now - day, storedFetch = fetch, now))
    }

    @Test
    fun theLastEpisodesDateSentForAllIsNoticed() {
        val last = now - 26 * day

        assertEquals(last, dateSentForAll(listOf(last, last, last), now))
        assertEquals(0L, dateSentForAll(listOf(last, last - 7 * day, last - 7 * day), now))
        // One episode alone has its own, no date is no date, and the current time isn't one either
        assertEquals(0L, dateSentForAll(listOf(last), now))
        assertEquals(0L, dateSentForAll(listOf(0L, 0L), now))
        assertEquals(0L, dateSentForAll(listOf(now - 5_000, now - 5_000), now))
        assertEquals(0L, dateSentForAll(emptyList(), now))
    }

    @Test
    fun anOlderEpisodeLosesTheLastOnesDate() {
        val last = now - 26 * day
        val found = now - 60 * day

        // The same as the one sent now, or an earlier one later than the day it was found
        assertEquals(0L, ownStoredDate(last, storedFetch = now - day, sentForAll = last, isNewest = false))
        assertEquals(0L, ownStoredDate(last - 7 * day, storedFetch = found, sentForAll = last, isNewest = false))
    }

    @Test
    fun anEpisodeKeepsItsOwnDate() {
        val last = now - 26 * day
        val own = last - 7 * day

        // From when it was the newest, or from AniList
        assertEquals(own, ownStoredDate(own, storedFetch = own + day, sentForAll = last, isNewest = false))
        assertEquals(own, ownStoredDate(own, storedFetch = own + day, sentForAll = last, isNewest = true))
        assertEquals(0L, ownStoredDate(0L, storedFetch = own, sentForAll = last, isNewest = false))
    }

    @Test
    fun theNewestTakesTheDateSentForAll() {
        val last = now - 26 * day

        assertEquals(last, ownStoredDate(last, storedFetch = last + day, sentForAll = last, isNewest = true))
        assertEquals(last, ownStoredDate(last + day, storedFetch = last + day, sentForAll = last, isNewest = true))
    }
}
