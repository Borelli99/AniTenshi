package eu.kanade.presentation.airing

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * AniTenshi: how the "Upcoming" calendar and the "Airing today" row of Home write times and days, in the phone's
 * time zone and language.
 */

/** The time of [airingAt] (ms), like "18:30". */
fun airingTime(airingAt: Long): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        .withLocale(Locale.getDefault())
        .format(Instant.ofEpochMilli(airingAt).atZone(ZoneId.systemDefault()))

/** "in 3 h" or "in 40 min" for an episode airing later today; null otherwise. */
@Composable
fun airingTimeUntil(airingAt: Long, now: Long = System.currentTimeMillis()): String? {
    val left = airingAt - now
    if (left <= 0) return null
    val zone = ZoneId.systemDefault()
    if (Instant.ofEpochMilli(airingAt).atZone(zone).toLocalDate() != java.time.LocalDate.now(zone)) return null
    val minutes = (left + 59_999) / 60_000
    val amount = if (minutes < 60) {
        stringResource(TLMR.strings.anitenshi_upcoming_minutes, minutes.toInt())
    } else {
        stringResource(TLMR.strings.anitenshi_upcoming_hours, (minutes / 60).toInt())
    }
    return stringResource(TLMR.strings.anitenshi_upcoming_in, amount)
}

/** "Today · Monday 30", "Tomorrow · Tuesday 1", "Thursday 3", or "Sunday 4 April" for a day of another month. */
@Composable
fun airingDayTitle(date: LocalDate): String {
    val day = date.toJavaLocalDate()
    val today = java.time.LocalDate.now(ZoneId.systemDefault())
    val name = airingDayName(day, today, Locale.getDefault())
    return when (day) {
        today -> stringResource(TLMR.strings.anitenshi_upcoming_today_day, name)
        today.plusDays(1) -> stringResource(TLMR.strings.anitenshi_upcoming_tomorrow_day, name)
        today.minusDays(1) -> stringResource(TLMR.strings.anitenshi_upcoming_yesterday_day, name)
        else -> name.replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }
}

/**
 * The name of [day] seen from [today]: "thursday 3", with the month when it's another one (an anime on a break can be
 * months away) and the year when that is another one too. Yesterday and tomorrow are near enough without.
 */
internal fun airingDayName(day: java.time.LocalDate, today: java.time.LocalDate, locale: Locale): String {
    val pattern = when {
        day in today.minusDays(1)..today.plusDays(1) || YearMonth.from(day) == YearMonth.from(today) -> "EEEE d"
        day.year == today.year -> "EEEE d MMMM"
        else -> "EEEE d MMMM yyyy"
    }
    return DateTimeFormatter.ofPattern(pattern, locale).format(day)
}
