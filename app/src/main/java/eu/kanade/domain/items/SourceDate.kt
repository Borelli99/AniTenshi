package eu.kanade.domain.items

import kotlin.math.abs

/** A release date this close (ms) to the moment of a refresh is taken as made up by the source. */
private const val MADE_UP_DATE_WINDOW_MS = 10 * 60_000L

/** A release date this much later (ms) than when the episode was found can't be its own. */
private const val AFTER_FOUND_MARGIN_MS = 24 * 60 * 60_000L

/** How close (ms) a stored release date must be to the moment the item was found to count as made up. */
private const val UNKNOWN_DATE_TOLERANCE_MS = 60_000L

/**
 * AniTenshi: true when the stored release date of an episode or chapter was not given by its source.
 * In that case the app stores the moment it found the item instead (needed for sorting).
 */
fun isUnknownUploadDate(dateUpload: Long, dateFetch: Long): Boolean =
    dateUpload <= 0L || abs(dateFetch - dateUpload) < UNKNOWN_DATE_TOLERANCE_MS

/**
 * AniTenshi: the one release date a source sends for all its episodes ([dates], the newest first), or 0 when it sends
 * their own. Some sources only look up when the last episode came out and give that day to every episode: it's right
 * for the newest alone, and it moves with it. Not the current time, which is no date at all ([sanitizedSourceDate]).
 */
fun dateSentForAll(dates: List<Long>, nowMillis: Long): Long {
    val date = dates.firstOrNull()?.takeIf { it > 0L } ?: return 0L
    val isShared = dates.size > 1 && dates.all { it == date }
    return if (isShared && abs(nowMillis - date) >= MADE_UP_DATE_WINDOW_MS) date else 0L
}

/**
 * AniTenshi: the release date to keep for an episode the app already had, when its source sends [sentForAll]
 * ([dateSentForAll]): the stored one, from when it was the newest or from AniList. 0 (no date) when the stored one is
 * another episode's, given to it by an earlier refresh.
 */
fun ownStoredDate(storedDate: Long, storedFetch: Long, sentForAll: Long, isNewest: Boolean): Long = when {
    isNewest -> if (isUnknownUploadDate(storedDate, storedFetch)) sentForAll else storedDate
    storedDate == sentForAll -> 0L
    storedFetch > 0L && storedDate > storedFetch + AFTER_FOUND_MARGIN_MS -> 0L
    else -> storedDate
}

/**
 * AniTenshi: the release date to save for an episode or chapter the app already had, from the date its source
 * sends now. 0 means "keep the stored date".
 *
 * Some sources send the current time instead of the real release date, which would move every item to "Now"
 * at each refresh. An item the app already knew cannot have come out just now, so such a date is ignored.
 * If an earlier refresh already stored a made-up date (later than when the item was found), it goes back to
 * the moment the item was found, which the episode and chapter lists hide.
 */
fun sanitizedSourceDate(
    sourceDate: Long,
    storedDate: Long,
    storedFetch: Long,
    nowMillis: Long,
): Long = when {
    sourceDate <= 0L -> 0L
    abs(nowMillis - sourceDate) >= MADE_UP_DATE_WINDOW_MS -> sourceDate
    storedFetch > 0L && storedDate > storedFetch + MADE_UP_DATE_WINDOW_MS -> storedFetch
    else -> 0L
}
