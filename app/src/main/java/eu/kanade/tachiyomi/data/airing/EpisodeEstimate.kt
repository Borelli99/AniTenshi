package eu.kanade.tachiyomi.data.airing

import eu.kanade.domain.items.episode.interactor.wholeEpisodeNumber
import eu.kanade.tachiyomi.util.AniListAiring
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.absoluteValue

/*
 * AniTenshi: when the day guessed for the next episode ("circa" in "Upcoming") still makes sense. The guess starts
 * again every time its day goes by, so without this a finished series was expected every week, for as long as its
 * source calls it ongoing.
 */

/**
 * The day guessed for [anime]'s next episode (ms since the epoch), or null when no episode is expected any more:
 * after two missed ones (a week off is normal, two aren't), counted from the last one that came out. A new episode
 * brings the guess back.
 */
internal fun expectedEpisodeAt(anime: Anime, episodes: List<Episode>, zone: ZoneId): Long? {
    val expected = anime.expectedNextUpdate?.toEpochMilliseconds() ?: return null
    val last = lastEpisodeAt(episodes, zone) ?: anime.lastUpdate.takeIf { it > 0 } ?: return expected
    val interval = anime.fetchInterval.absoluteValue.takeIf { it > 0 } ?: DEFAULT_INTERVAL_DAYS
    // At least a week, for what comes out every day but not on weekends; a day more for sources that are late
    val limit = maxOf(interval * 2, DEFAULT_INTERVAL_DAYS) + 1
    val days = ChronoUnit.DAYS.between(last.toDate(zone), expected.toDate(zone))
    return expected.takeIf { days <= limit }
}

/**
 * When the last episode came out: its date on the source, or the day it was found there. The day it was found says
 * nothing when all the episodes were found together (the series was added then), unless there is no other date.
 */
internal fun lastEpisodeAt(episodes: List<Episode>, zone: ZoneId): Long? {
    val now = System.currentTimeMillis()
    val uploaded = episodes.maxOfOrNull { it.releaseDate().coerceAtMost(now) } ?: 0L
    val found = episodes.filter { it.dateFetch > 0 }
    val foundOverTime = found.distinctBy { it.dateFetch.toDate(zone) }.size > 1
    val lastFound = found.maxOfOrNull { it.dateFetch }?.takeIf { foundOverTime || uploaded <= 0 } ?: 0L
    return maxOf(uploaded, lastFound).takeIf { it > 0 }
}

/**
 * Whether AniList says that nothing more is coming: finished and all on the source, cancelled, on a break, or not
 * announced yet. False when the source still has episodes to add, or keeps going after AniList's last one (it has more
 * seasons together): then the guess is all there is.
 */
internal fun AniListAiring.isOver(episodes: List<Episode>, zone: ZoneId): Boolean {
    if (next != null) return false
    val newest = episodes.mapNotNull { it.wholeEpisodeNumber() }.maxOrNull() ?: 0
    return when (status) {
        AniListAiring.CANCELLED, AniListAiring.HIATUS -> true
        AniListAiring.NOT_YET_RELEASED -> newest == 0
        AniListAiring.FINISHED -> when {
            total == null || newest == total -> true
            newest < total -> false
            else -> {
                val last = lastEpisodeAt(episodes, zone)?.toDate(zone)
                last == null || endDate == null || last <= endDate.plusDays(AFTER_END_DAYS)
            }
        }
        else -> false
    }
}

private fun Episode.releaseDate(): Long = dateUploadOverride.takeIf { it > 0 } ?: dateUpload

private fun Long.toDate(zone: ZoneId): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

private const val DEFAULT_INTERVAL_DAYS = 7
private const val AFTER_END_DAYS = 14L
