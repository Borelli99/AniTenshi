package eu.kanade.tachiyomi.data.download

import android.content.Context
import tachiyomi.core.common.i18n.pluralStringResource
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.tail.TLMR
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.ceil

/*
 * AniTenshi: the speed, size and time left of a download as the queue and the notification show them:
 * "4,2 MB/s", "85 MB", "3 min left". Sizes use decimal units, as Android's own file sizes do.
 */

/** "4,2 MB/s", "850 KB/s". */
fun Context.formatDownloadSpeed(bytesPerSecond: Long): String {
    val unit = SizeUnit.of(bytesPerSecond)
    return "${formatSizeNumber(bytesPerSecond, unit)} ${unit.symbol}/s"
}

/** "85 MB", "1,2 GB". */
fun Context.formatDownloadedSize(bytes: Long): String {
    val unit = SizeUnit.of(bytes)
    return "${formatSizeNumber(bytes, unit)} ${unit.symbol}"
}

/** "3 min left", "1 h 20 min left", "under 1 min". Whole minutes, rounded up. */
fun Context.formatTimeLeft(seconds: Long): String {
    if (seconds < 60) return stringResource(TLMR.strings.anitenshi_downloads_time_under_minute)
    val minutes = ceil(seconds / 60.0).toInt()
    return if (minutes < 60) {
        pluralStringResource(TLMR.plurals.anitenshi_downloads_minutes_left, minutes, minutes)
    } else {
        stringResource(TLMR.strings.anitenshi_downloads_hours_left, minutes / 60, minutes % 60)
    }
}

private enum class SizeUnit(val bytes: Long, val symbol: String) {
    KB(1_000L, "KB"),
    MB(1_000_000L, "MB"),
    GB(1_000_000_000L, "GB"),
    ;

    companion object {
        fun of(bytes: Long) = entries.lastOrNull { bytes >= it.bytes } ?: KB
    }
}

/** One decimal under 10 ("4,2"), none from there ("190"), with the separator of the app's language. */
private fun Context.formatSizeNumber(bytes: Long, unit: SizeUnit): String {
    val value = bytes.toDouble() / unit.bytes
    val locale = resources.configuration.locales.get(0) ?: Locale.getDefault()
    return NumberFormat.getNumberInstance(locale).apply {
        val decimals = if (value < 10) 1 else 0
        minimumFractionDigits = decimals
        maximumFractionDigits = decimals
    }.format(value)
}
