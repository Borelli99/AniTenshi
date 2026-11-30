package eu.kanade.presentation.airing

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import java.time.Instant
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

/** "Today · Monday 30", "Tomorrow · Tuesday 1", or "Thursday 3". */
@Composable
fun airingDayTitle(date: LocalDate): String {
    val day = date.toJavaLocalDate()
    val today = java.time.LocalDate.now(ZoneId.systemDefault())
    val name = DateTimeFormatter.ofPattern("EEEE d", Locale.getDefault()).format(day)
    return when (day) {
        today -> stringResource(TLMR.strings.anitenshi_upcoming_today_day, name)
        today.plusDays(1) -> stringResource(TLMR.strings.anitenshi_upcoming_tomorrow_day, name)
        today.minusDays(1) -> stringResource(TLMR.strings.anitenshi_upcoming_yesterday_day, name)
        else -> name.replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }
}
