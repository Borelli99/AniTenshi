package eu.kanade.tachiyomi.data.airing

import eu.kanade.domain.items.episode.interactor.wholeEpisodeNumber
import eu.kanade.domain.items.isUnknownUploadDate
import eu.kanade.tachiyomi.util.AniListAiring
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.episode.model.Episode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/*
 * AniTenshi: the day guessed for the next episode or chapter ("circa" in "Upcoming"): the last one that came out plus
 * the usual pace. Mihon's guess (nextUpdate, still used to check the sources) starts again every time its day goes
 * by, so a finished series was expected every week for as long as its source calls it ongoing.
 */

/** When an episode or chapter came out: its date, 0 if the source gave none, and when it was found on the source. */
internal data class Release(val releasedAt: Long, val foundAt: Long)

/** The day guessed for [anime]'s next episode (ms since the epoch), null when none is expected any more. */
internal fun expectedEpisodeAt(anime: Anime, episodes: List<Episode>, today: LocalDate, zone: ZoneId): Long? {
    if (anime.expectedNextUpdate == null) return null // Completed, says the source
    return expectedReleaseDay(episodes.map { it.toRelease() }, anime.fetchInterval, anime.lastUpdate, today, zone)
        ?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
}

/** Like [expectedEpisodeAt], for [manga]'s next chapter. */
internal fun expectedChapterAt(manga: Manga, chapters: List<Chapter>, today: LocalDate, zone: ZoneId): Long? {
    if (manga.expectedNextUpdate == null) return null
    return expectedReleaseDay(chapters.map { it.toRelease() }, manga.fetchInterval, manga.lastUpdate, today, zone)
        ?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
}

/**
 * The next day, from [today], that follows the pace of [releases]. Null after two missed ones (a week off is normal,
 * two aren't), until something new comes out.
 *
 * @param interval the days between releases worked out for the source checks; negative when chosen by hand.
 * @param lastUpdate when the list last changed (ms), for a series without releases.
 */
internal fun expectedReleaseDay(
    releases: List<Release>,
    interval: Int,
    lastUpdate: Long,
    today: LocalDate,
    zone: ZoneId,
): LocalDate? {
    val last = lastReleaseDay(releases, today, zone)
        ?: lastUpdate.takeIf { it > 0 }?.toDay(zone)
        ?: return null
    val pace = (if (interval < 0) -interval else usualPace(releases, zone) ?: interval)
        .takeIf { it > 0 } ?: DEFAULT_PACE_DAYS
    val since = ChronoUnit.DAYS.between(last, today).coerceAtLeast(1)
    val expected = last.plusDays((since + pace - 1) / pace * pace)
    // At least a week, for what comes out every day but not on weekends
    val limit = last.plusDays(maxOf(pace * 2, DEFAULT_PACE_DAYS).toLong())
    return expected.takeIf { it <= limit }
}

/**
 * The day the last one came out: its date, or the day it was found when that is much later (a dub with the dates of
 * the original) or the only one known. The day says nothing if everything was found together: the series was added
 * then.
 */
internal fun lastReleaseDay(releases: List<Release>, today: LocalDate, zone: ZoneId): LocalDate? {
    val released = releases.maxOfOrNull { it.releasedAt }?.takeIf { it > 0 }?.toDay(zone)?.coerceAtMost(today)
    val foundDays = releases.filter { it.foundAt > 0 }.mapTo(HashSet()) { it.foundAt.toDay(zone) }
    val found = foundDays.maxOrNull()?.takeIf { foundDays.size > 1 || released == null }
    return when {
        released == null -> found
        found != null && found > released.plusDays(DEFAULT_PACE_DAYS.toLong()) -> found
        else -> released
    }
}

/** The usual days between the last releases: the middle one, so a long break between seasons doesn't count. */
private fun usualPace(releases: List<Release>, zone: ZoneId): Int? {
    val released = releases.filter { it.releasedAt > 0 }.mapTo(HashSet()) { it.releasedAt.toDay(zone) }
    val found = releases.filter { it.foundAt > 0 }.mapTo(HashSet()) { it.foundAt.toDay(zone) }
    val days = (if (found.size > released.size) found else released).sortedDescending().take(PACE_RELEASES)
    val gaps = days.zipWithNext { newer, older -> ChronoUnit.DAYS.between(older, newer).toInt() }.sorted()
    return if (gaps.size < 2) null else gaps[gaps.size / 2].coerceAtMost(MAX_PACE_DAYS)
}

/**
 * Whether AniList says that nothing more is coming: finished and all on the source, cancelled, on a break, or not
 * announced yet. False when the source still has episodes to add, or keeps going after AniList's last one (it has more
 * seasons together): then the guess is all there is.
 */
internal fun AniListAiring.isOver(episodes: List<Episode>, today: LocalDate, zone: ZoneId): Boolean {
    if (next != null) return false
    val newest = episodes.mapNotNull { it.wholeEpisodeNumber() }.maxOrNull() ?: 0
    return when (status) {
        AniListAiring.CANCELLED, AniListAiring.HIATUS -> true
        AniListAiring.NOT_YET_RELEASED -> newest == 0
        AniListAiring.FINISHED -> when {
            total == null || newest == total -> true
            newest < total -> false
            else -> {
                val last = lastReleaseDay(episodes.map { it.toRelease() }, today, zone)
                last == null || endDate == null || last <= endDate.plusDays(AFTER_END_DAYS)
            }
        }
        else -> false
    }
}

private fun Episode.toRelease() = Release(releaseDate(dateUpload, dateUploadOverride, dateFetch), dateFetch)

private fun Chapter.toRelease() = Release(releaseDate(dateUpload, dateUploadOverride, dateFetch), dateFetch)

private fun releaseDate(dateUpload: Long, dateUploadOverride: Long, dateFetch: Long): Long = when {
    dateUploadOverride > 0 -> dateUploadOverride
    isUnknownUploadDate(dateUpload, dateFetch) -> 0L
    else -> dateUpload
}

private fun Long.toDay(zone: ZoneId): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

private const val DEFAULT_PACE_DAYS = 7
private const val MAX_PACE_DAYS = 28
private const val PACE_RELEASES = 10
private const val AFTER_END_DAYS = 14L
