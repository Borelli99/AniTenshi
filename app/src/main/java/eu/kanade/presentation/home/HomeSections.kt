package eu.kanade.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.entries.components.ItemCover
import eu.kanade.presentation.theme.AniTenshiPalette
import eu.kanade.tachiyomi.ui.home.WeekDay
import kotlinx.datetime.toJavaLocalDate
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/*
 * AniTenshi: the pieces of the new Home (Angelo, 4 December 2026: proposal A, choices 1–6 A): the welcome card of
 * an empty library and "This week". The card on top and "New episodes" are gone (5 December 2026: choices 19–21 A).
 */

/** True in the light AniTenshi theme, where the primary color is night blue (gold in the dark one). */
@Composable
internal fun isLightHome(): Boolean = MaterialTheme.colorScheme.primary == AniTenshiPalette.Navy

/** An empty library: a welcome on top of Home, with "Find an anime" (Anime › Browse). */
@Composable
internal fun WelcomeCard(
    onFindAnime: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(24.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(TLMR.strings.anitenshi_home_empty_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
        )
        Text(
            text = stringResource(TLMR.strings.anitenshi_home_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Button(
            onClick = onFindAnime,
            modifier = Modifier
                .padding(top = 4.dp)
                .heightIn(min = 44.dp),
            shape = RoundedCornerShape(22.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
        ) {
            Text(
                text = stringResource(TLMR.strings.anitenshi_home_empty_action),
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * "This week" (choice 4 A): the library's next 7 days, today in gold, up to two covers a day and "+N" for the
 * rest. A tap on a day opens "Upcoming" on that day. A week with nothing airing keeps its empty days and says so.
 */
@Composable
internal fun WeekSection(
    week: List<WeekDay>,
    onClickUpcoming: () -> Unit,
    onClickDay: (WeekDay) -> Unit,
) {
    SectionTitle(
        text = stringResource(TLMR.strings.anitenshi_home_this_week),
        action = stringResource(MR.strings.label_upcoming),
        onClickAction = onClickUpcoming,
    )
    val colors = MaterialTheme.colorScheme
    val light = isLightHome()
    val locale = Locale.getDefault()
    val longDay = remember(locale) { DateTimeFormatter.ofPattern("EEEE d", locale) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        week.forEachIndexed { index, day ->
            val isToday = index == 0
            val date = day.date.toJavaLocalDate()
            val accent = if (isToday) AniTenshiPalette.Gold else colors.onSurfaceVariant
            val dayDescription = pluralStringResource(
                TLMR.plurals.anitenshi_home_week_day,
                count = day.count,
                longDay.format(date).replaceFirstChar { it.titlecase(locale) },
                day.count,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        when {
                            !isToday -> colors.surfaceContainer
                            light -> AniTenshiPalette.Navy
                            else -> Color(0xFF352C72)
                        },
                    )
                    .then(
                        if (isToday) {
                            Modifier.border(1.5.dp, AniTenshiPalette.Gold, RoundedCornerShape(14.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onClickDay(day) }
                    .clearAndSetSemantics {
                        contentDescription = dayDescription
                        role = Role.Button
                    }
                    .padding(top = 6.dp, bottom = 8.dp, start = 4.dp, end = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).trimEnd('.')
                        .replaceFirstChar { it.titlecase(locale) },
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    maxLines = 1,
                )
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isToday) AniTenshiPalette.Gold else colors.onSurface,
                    maxLines = 1,
                )
                if (day.covers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .padding(top = 14.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.outlineVariant),
                    )
                } else {
                    day.covers.forEach { cover ->
                        ItemCover.Book(
                            data = cover,
                            modifier = Modifier.fillMaxWidth(0.82f),
                            shape = RoundedCornerShape(6.dp),
                        )
                    }
                    val more = day.count - day.covers.size
                    if (more > 0) {
                        Text(
                            text = stringResource(TLMR.strings.anitenshi_home_week_more, more),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
    if (week.all { it.count == 0 }) {
        SectionHint(stringResource(TLMR.strings.anitenshi_home_week_empty))
    }
}
