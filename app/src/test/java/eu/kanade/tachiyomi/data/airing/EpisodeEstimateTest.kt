package eu.kanade.tachiyomi.data.airing

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.util.AniListAiring
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode
import java.time.LocalDate
import java.time.ZoneOffset

class EpisodeEstimateTest {

    private val zone = ZoneOffset.UTC
    private val lastDay = LocalDate.of(2025, 12, 4)

    // The expected day

    @Test
    fun `a weekly series is expected again after its last episode`() {
        assertExpected(day = 7)
    }

    @Test
    fun `a week off doesn't stop the guess`() {
        assertExpected(day = 14)
    }

    @Test
    fun `after two missed episodes nothing is expected`() {
        assertNotExpected(day = 21)
        assertNotExpected(day = 28)
    }

    @Test
    fun `the list changed later without new episodes and the guess still stops`() {
        // The source changed something 5 days after the last episode, so the guesses count from there
        val anime = anime(expected = lastDay.plusDays(26)).copy(lastUpdate = lastDay.plusDays(5).millis())

        assertNull(expectedEpisodeAt(anime, weekly(), zone))
    }

    @Test
    fun `a new episode brings the guess back`() {
        val back = weekly() + episode(12, lastDay.plusDays(60))
        val expected = lastDay.plusDays(67)

        assertEquals(expected.millis(), expectedEpisodeAt(anime(expected), back, zone))
    }

    @Test
    fun `a monthly series has two months`() {
        assertExpected(day = 56, interval = 28)
        assertNotExpected(day = 84, interval = 28)
    }

    @Test
    fun `an interval chosen by hand counts the same`() {
        assertExpected(day = 14, interval = -7)
        assertNotExpected(day = 21, interval = -7)
    }

    @Test
    fun `a daily series can skip a long weekend`() {
        assertExpected(day = 5, interval = 1)
        assertNotExpected(day = 9, interval = 1)
    }

    @Test
    fun `without episodes the last change of the series counts`() {
        val anime = anime(lastDay.plusDays(7)).copy(lastUpdate = lastDay.millis())

        assertEquals(lastDay.plusDays(7).millis(), expectedEpisodeAt(anime, emptyList(), zone))
        assertNull(expectedEpisodeAt(anime.copy(nextUpdate = lastDay.plusDays(28).millis()), emptyList(), zone))
    }

    @Test
    fun `a series its source calls completed has no expected day`() {
        val anime = anime(lastDay.plusDays(7)).copy(ogStatus = SAnime.COMPLETED.toLong())

        assertNull(expectedEpisodeAt(anime, weekly(), zone))
    }

    // The last episode

    @Test
    fun `an old series added today is as old as its episodes`() {
        val added = lastDay.plusDays(300)
        val episodes = weekly().map { it.copy(dateFetch = added.millis()) }

        assertEquals(lastDay.millis(), lastEpisodeAt(episodes, zone))
    }

    @Test
    fun `without dates on the source the day it was found counts`() {
        val episodes = weekly().map { it.copy(dateUpload = 0, dateFetch = lastDay.millis()) }

        assertEquals(lastDay.millis(), lastEpisodeAt(episodes, zone))
    }

    @Test
    fun `episodes with their first air date but added every week are recent`() {
        // A dub coming out now, with the dates of the original
        val episodes = weekly().map { it.copy(dateUpload = it.dateUpload - 1000 * DAY) }

        assertEquals(lastDay.millis(), lastEpisodeAt(episodes, zone))
    }

    @Test
    fun `no episodes, no last one`() {
        assertNull(lastEpisodeAt(emptyList(), zone))
    }

    // What AniList says

    @Test
    fun `finished on AniList and all on the source is over`() {
        assertTrue(finished(total = 11).isOver(weekly(), zone))
    }

    @Test
    fun `finished on AniList but the source is behind isn't over`() {
        assertFalse(finished(total = 13).isOver(weekly(), zone))
    }

    @Test
    fun `one more episode than AniList counts is over all the same`() {
        assertTrue(finished(total = 10).isOver(weekly(), zone))
    }

    @Test
    fun `a source that goes on with the next season isn't over`() {
        val firstSeason = finished(total = 6).copy(endDate = lastDay.minusDays(200))

        assertFalse(firstSeason.isOver(weekly(), zone))
    }

    @Test
    fun `cancelled and on a break are over, still airing isn't`() {
        assertTrue(AniListAiring(status = AniListAiring.CANCELLED).isOver(weekly(), zone))
        assertTrue(AniListAiring(status = AniListAiring.HIATUS).isOver(weekly(), zone))
        assertFalse(AniListAiring(status = "RELEASING").isOver(weekly(), zone))
        assertFalse(AniListAiring().isOver(weekly(), zone))
    }

    @Test
    fun `not announced yet is over only if the source has nothing`() {
        val announced = AniListAiring(status = AniListAiring.NOT_YET_RELEASED)

        assertTrue(announced.isOver(emptyList(), zone))
        assertFalse(announced.isOver(weekly(), zone))
    }

    @Test
    fun `with a next episode nothing is over`() {
        assertFalse(finished(total = 11).copy(next = 12 to 1L).isOver(weekly(), zone))
    }

    private fun assertExpected(day: Long, interval: Int = 7) {
        val expected = lastDay.plusDays(day)
        assertEquals(expected.millis(), expectedEpisodeAt(anime(expected, interval), weekly(), zone))
    }

    private fun assertNotExpected(day: Long, interval: Int = 7) {
        assertNull(expectedEpisodeAt(anime(lastDay.plusDays(day), interval), weekly(), zone))
    }

    private fun finished(total: Int) = AniListAiring(
        status = AniListAiring.FINISHED,
        total = total,
        endDate = lastDay,
    )

    private fun anime(expected: LocalDate, interval: Int = 7) = Anime.create().copy(
        ogStatus = SAnime.ONGOING.toLong(),
        nextUpdate = expected.millis(),
        fetchInterval = interval,
    )

    /** Episodes 1–11, one a week, found the day they came out: the last on [lastDay]. */
    private fun weekly() = (1..11).map { episode(it, lastDay.minusWeeks(11L - it)) }

    private fun episode(number: Int, day: LocalDate) = Episode.create().copy(
        id = number.toLong(),
        episodeNumber = number.toDouble(),
        dateUpload = day.millis(),
        dateFetch = day.millis(),
    )

    private fun LocalDate.millis() = atStartOfDay(zone).toInstant().toEpochMilli()

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
    }
}
