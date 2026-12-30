package eu.kanade.tachiyomi.data.airing

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.AniListAiring
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.episode.model.Episode
import java.time.LocalDate
import java.time.ZoneOffset

class ReleaseEstimateTest {

    private val zone = ZoneOffset.UTC
    private val lastDay = LocalDate.of(2025, 12, 4)

    // The expected day

    @Test
    fun `a weekly series is expected a week after its last episode`() {
        assertEquals(lastDay.plusDays(7), expected(after = 0))
        assertEquals(lastDay.plusDays(7), expected(after = 3))
        assertEquals(lastDay.plusDays(7), expected(after = 7))
    }

    @Test
    fun `a week off doesn't stop the guess`() {
        assertEquals(lastDay.plusDays(14), expected(after = 8))
        assertEquals(lastDay.plusDays(14), expected(after = 14))
    }

    @Test
    fun `after two missed episodes nothing is expected`() {
        assertNull(expected(after = 15))
        assertNull(expected(after = 26))
        assertNull(expected(after = 365))
    }

    @Test
    fun `a new episode brings the guess back`() {
        val back = weekly() + release(lastDay.plusDays(60))

        assertEquals(lastDay.plusDays(67), expected(after = 62, releases = back))
    }

    @Test
    fun `a long break between seasons doesn't slow the pace`() {
        // One episode in spring, the others every week from autumn: 28 days on average, says Mihon
        val seasons = listOf(release(lastDay.minusDays(260))) + weekly()

        assertEquals(lastDay.plusDays(7), expected(after = 1, releases = seasons, interval = 28))
        assertNull(expected(after = 26, releases = seasons, interval = 28))
    }

    @Test
    fun `a monthly series has two months`() {
        val monthly = (0L..5L).map { release(lastDay.minusDays(28 * it)) }

        assertEquals(lastDay.plusDays(56), expected(after = 40, releases = monthly))
        assertNull(expected(after = 57, releases = monthly))
    }

    @Test
    fun `an interval chosen by hand wins over the pace`() {
        assertEquals(lastDay.plusDays(14), expected(after = 9, interval = -14))
        assertNull(expected(after = 29, interval = -14))
    }

    @Test
    fun `a daily series can skip a long weekend`() {
        val daily = (0L..9L).map { release(lastDay.minusDays(it)) }

        assertEquals(lastDay.plusDays(5), expected(after = 5, releases = daily))
        assertNull(expected(after = 8, releases = daily))
    }

    @Test
    fun `without releases the last change of the series counts`() {
        assertEquals(lastDay.plusDays(7), expected(after = 2, releases = emptyList(), lastUpdate = lastDay))
        assertNull(expected(after = 20, releases = emptyList(), lastUpdate = lastDay))
        assertNull(expected(after = 2, releases = emptyList()))
    }

    @Test
    fun `a series its source calls completed has no expected day`() {
        val anime = Anime.create().copy(ogStatus = SAnime.ONGOING.toLong(), fetchInterval = 7)
        val manga = Manga.create().copy(ogStatus = SManga.ONGOING.toLong(), fetchInterval = 7)
        val chapters = listOf(Chapter.create().copy(dateUpload = lastDay.millis(), dateFetch = lastDay.millis() + HOUR))
        val today = lastDay.plusDays(1)
        val next = lastDay.plusDays(7).millis()

        assertEquals(next, expectedEpisodeAt(anime, episodes(), today, zone))
        assertEquals(next, expectedChapterAt(manga, chapters, today, zone))
        assertNull(expectedEpisodeAt(anime.copy(ogStatus = SAnime.COMPLETED.toLong()), episodes(), today, zone))
        assertNull(expectedChapterAt(manga.copy(ogStatus = SManga.COMPLETED.toLong()), chapters, today, zone))
    }

    // The last release

    @Test
    fun `an old series added today is as old as its episodes`() {
        val added = lastDay.plusDays(300)
        val releases = weekly().map { it.copy(foundAt = added.millis()) }

        assertEquals(lastDay, lastReleaseDay(releases, added, zone))
    }

    @Test
    fun `without dates on the source the day it was found counts`() {
        val releases = weekly().map { it.copy(releasedAt = 0) }

        assertEquals(lastDay, lastReleaseDay(releases, lastDay.plusDays(5), zone))
    }

    @Test
    fun `episodes with their first air date but added every week are recent`() {
        // A dub coming out now, with the dates of the original
        val releases = weekly().map { it.copy(releasedAt = it.releasedAt - 1000 * 24 * HOUR) }

        assertEquals(lastDay, lastReleaseDay(releases, lastDay.plusDays(5), zone))
    }

    @Test
    fun `an episode found days later keeps its day`() {
        val releases = weekly().map { it.copy(foundAt = it.foundAt + 3 * 24 * HOUR) }

        assertEquals(lastDay, lastReleaseDay(releases, lastDay.plusDays(5), zone))
    }

    @Test
    fun `the last episode's date given to all of them is still the last one's`() {
        val releases = weekly().map { it.copy(releasedAt = lastDay.millis()) }

        assertEquals(lastDay, lastReleaseDay(releases, lastDay.plusDays(5), zone))
        assertEquals(lastDay.plusDays(7), expected(after = 5, releases = releases, interval = 28))
    }

    @Test
    fun `no releases, no last one`() {
        assertNull(lastReleaseDay(emptyList(), lastDay, zone))
    }

    // What AniList says

    @Test
    fun `finished on AniList and all on the source is over`() {
        assertTrue(finished(total = 11).isOver())
    }

    @Test
    fun `finished on AniList but the source is behind isn't over`() {
        assertFalse(finished(total = 13).isOver())
    }

    @Test
    fun `one more episode than AniList counts is over all the same`() {
        assertTrue(finished(total = 10).isOver())
    }

    @Test
    fun `a source that goes on with the next season isn't over`() {
        assertFalse(finished(total = 6).copy(endDate = lastDay.minusDays(200)).isOver())
    }

    @Test
    fun `cancelled and on a break are over, still airing isn't`() {
        assertTrue(AniListAiring(status = AniListAiring.CANCELLED).isOver())
        assertTrue(AniListAiring(status = AniListAiring.HIATUS).isOver())
        assertFalse(AniListAiring(status = "RELEASING").isOver())
        assertFalse(AniListAiring().isOver())
    }

    @Test
    fun `not announced yet is over only if the source has nothing`() {
        val announced = AniListAiring(status = AniListAiring.NOT_YET_RELEASED)

        assertTrue(announced.isOver(emptyList()))
        assertFalse(announced.isOver())
    }

    @Test
    fun `with a next episode nothing is over`() {
        assertFalse(finished(total = 11).copy(next = 12 to 1L).isOver())
    }

    private fun expected(
        after: Long,
        releases: List<Release> = weekly(),
        interval: Int = 7,
        lastUpdate: LocalDate? = null,
    ) = expectedReleaseDay(releases, interval, lastUpdate?.millis() ?: 0, lastDay.plusDays(after), zone)

    private fun AniListAiring.isOver(episodes: List<Episode> = episodes()) = isOver(episodes, lastDay.plusDays(26), zone)

    private fun finished(total: Int) = AniListAiring(
        status = AniListAiring.FINISHED,
        total = total,
        endDate = lastDay,
    )

    /** Eleven releases, one a week, found an hour after they came out: the last on [lastDay]. */
    private fun weekly() = (10L downTo 0L).map { release(lastDay.minusWeeks(it)) }

    private fun release(day: LocalDate) = Release(releasedAt = day.millis(), foundAt = day.millis() + HOUR)

    private fun episodes() = weekly().mapIndexed { index, release ->
        Episode.create().copy(
            id = index + 1L,
            episodeNumber = index + 1.0,
            dateUpload = release.releasedAt,
            dateFetch = release.foundAt,
        )
    }

    private fun LocalDate.millis() = atStartOfDay(zone).toInstant().toEpochMilli()

    private companion object {
        const val HOUR = 60 * 60 * 1000L
    }
}
