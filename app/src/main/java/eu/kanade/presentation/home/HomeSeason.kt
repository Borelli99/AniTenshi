package eu.kanade.presentation.home

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.airing.airingTime
import eu.kanade.presentation.browse.components.FilterPill
import eu.kanade.presentation.components.AniTenshiSheet
import eu.kanade.presentation.entries.components.ItemCover
import eu.kanade.presentation.theme.AniTenshiPalette
import eu.kanade.tachiyomi.data.season.SeasonLists
import eu.kanade.tachiyomi.data.season.SeasonMedia
import eu.kanade.tachiyomi.data.season.SeasonProblem
import eu.kanade.tachiyomi.data.season.SeasonState
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Search
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import tachiyomi.presentation.core.theme.secondaryInk

/*
 * AniTenshi: "Seasonal anime" in Home, from AniList (Angelo, 4 December 2026: choices 10–15 A). On phones it has five
 * pills ("This season", "Trending", "Next season", "All-time popular", "Trending manga"; "Next season" and "All-time
 * popular" took the place of "Airing today", Angelo, 5 December 2026: choices 38–42 A); on tablets the manga have a
 * section of their own in the manga column. A tap on a title opens a panel with what AniList knows and "Search my
 * extensions".
 */

private enum class SeasonTab { POPULAR, TRENDING, NEXT, ALL_TIME, MANGA }

/** "Seasonal anime": the pills, the covers of the chosen one, and where the data comes from. */
@Composable
internal fun SeasonSection(
    season: SeasonState,
    showMangaPill: Boolean,
    onClickMedia: (SeasonMedia) -> Unit,
    onRetry: () -> Unit,
) {
    SectionTitle(text = stringResource(TLMR.strings.anitenshi_home_season))
    val lists = season.lists
    if (lists == null) {
        SeasonNoLists(season = season, onRetry = onRetry)
        return
    }
    var tab by rememberSaveable { mutableStateOf(SeasonTab.POPULAR) }
    if (!showMangaPill && tab == SeasonTab.MANGA) tab = SeasonTab.POPULAR
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SeasonTab.entries
            .filter { showMangaPill || it != SeasonTab.MANGA }
            .forEach { entry ->
                FilterPill(
                    text = stringResource(
                        when (entry) {
                            SeasonTab.POPULAR -> TLMR.strings.anitenshi_home_season_popular
                            SeasonTab.TRENDING -> TLMR.strings.anitenshi_home_season_trending
                            SeasonTab.NEXT -> TLMR.strings.anitenshi_home_season_next
                            SeasonTab.ALL_TIME -> TLMR.strings.anitenshi_home_season_all_time
                            SeasonTab.MANGA -> TLMR.strings.anitenshi_home_season_manga
                        },
                    ),
                    selected = tab == entry,
                    onClick = { tab = entry },
                )
            }
    }
    when (tab) {
        SeasonTab.POPULAR -> SeasonCovers(lists.season, onClickMedia)

        SeasonTab.TRENDING -> SeasonCovers(lists.trending, onClickMedia)

        SeasonTab.MANGA -> SeasonCovers(lists.manga, onClickMedia)

        // Lists saved by an older version don't have these two: until AniList answers, the line of "no lists"
        SeasonTab.NEXT -> when {
            !lists.hasAllLists -> SeasonNoLists(season = season.copy(lists = null), onRetry = onRetry)
            lists.next.isEmpty() -> SectionHint(stringResource(TLMR.strings.anitenshi_home_season_next_empty))
            else -> SeasonCovers(lists.next, onClickMedia, withStart = true)
        }

        SeasonTab.ALL_TIME -> when {
            !lists.hasAllLists -> SeasonNoLists(season = season.copy(lists = null), onRetry = onRetry)
            else -> SeasonCovers(lists.popular, onClickMedia)
        }
    }
    SeasonSourceLine(lists = lists, problem = season.problem)
}

/** Tablets: "Trending manga" as a section of its own, in the manga column. */
@Composable
internal fun MangaTrendSection(
    season: SeasonState,
    onClickMedia: (SeasonMedia) -> Unit,
    onRetry: () -> Unit,
) {
    SectionTitle(text = stringResource(TLMR.strings.anitenshi_home_season_manga))
    val lists = season.lists
    if (lists == null) {
        SeasonNoLists(season = season, onRetry = onRetry)
        return
    }
    SeasonCovers(lists.manga, onClickMedia)
    SeasonSourceLine(lists = lists, problem = season.problem)
}

/** @param withStart "Next season": the start date in the place of the score (choice 39 A). */
@Composable
private fun SeasonCovers(media: List<SeasonMedia>, onClickMedia: (SeasonMedia) -> Unit, withStart: Boolean = false) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = MaterialTheme.padding.medium, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(media, key = { it.id }) { item ->
            SeasonCard(
                media = item,
                subtitle = item.genres.take(2).map { genreName(it) }.joinToString(", "),
                startLabel = if (withStart) startLabel(item) else null,
                onClick = { onClickMedia(item) },
            )
        }
    }
}

/**
 * A cover with its AniList score, the title (romaji) and the genres. With [startLabel] ("Next season", not aired yet,
 * without a score) the start date takes the place of the score.
 */
@Composable
private fun SeasonCard(
    media: SeasonMedia,
    subtitle: String,
    onClick: () -> Unit,
    startLabel: String? = null,
) {
    Column(
        modifier = Modifier
            .width(HomeCoverWidth)
            .combinedClickableCard(onClick = onClick, onLongClick = onClick),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box {
            ItemCover.Book(
                data = media.cover,
                modifier = Modifier.width(HomeCoverWidth),
                shape = RoundedCornerShape(12.dp),
            )
            val pillModifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
            when {
                startLabel != null -> StartPill(text = startLabel, modifier = pillModifier)
                media.score != null -> ScorePill(score = media.score, modifier = pillModifier)
            }
        }
        Text(
            text = media.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "★ 8.6": AniList's score out of 10, light on dark in both themes so it reads on any cover. */
@Composable
private fun ScorePill(score: Int, modifier: Modifier = Modifier) {
    val text = scoreText(score)
    val description = stringResource(TLMR.strings.anitenshi_anilist_score_desc, text)
    Row(
        modifier = modifier
            .background(AniTenshiPalette.Night.copy(alpha = 0.86f), CircleShape)
            .heightIn(min = 24.dp)
            .padding(horizontal = 8.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Star,
            contentDescription = null,
            tint = AniTenshiPalette.Gold,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = AniTenshiPalette.Ivory,
        )
    }
}

/** 86 → "8.6" (or "8,6"), in the phone's language. */
private fun scoreText(score: Int): String = String.format(Locale.getDefault(), "%.1f", score / 10.0)

/** "📅 9 gen": when a title of "Next season" starts, dark like the score so it reads on any cover. */
@Composable
private fun StartPill(text: String, modifier: Modifier = Modifier) {
    val description = stringResource(TLMR.strings.anitenshi_anilist_starts, text)
    Row(
        modifier = modifier
            .background(AniTenshiPalette.Night.copy(alpha = 0.86f), CircleShape)
            .heightIn(min = 24.dp)
            .padding(horizontal = 8.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.CalendarToday,
            contentDescription = null,
            tint = AniTenshiPalette.Gold,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = AniTenshiPalette.Ivory,
        )
    }
}

/**
 * The start of a title on its card, as far as AniList knows it, never a wrong day (choice 39 A): "9 gen", "Gen 2027"
 * with only the month, "2027" with only the year, null with nothing.
 */
private fun startLabel(media: SeasonMedia): String? {
    val year = media.startYear ?: return null
    val month = media.startMonth?.takeIf { it in 1..12 } ?: return year.toString()
    val locale = Locale.getDefault()
    val yearMonth = YearMonth.of(year, month)
    val day = media.startDay?.takeIf { yearMonth.isValidDay(it) }
        ?: return DateTimeFormatter.ofPattern("MMM yyyy", locale).format(yearMonth)
            .replaceFirstChar { it.titlecase(locale) }
    val pattern = DateFormat.getBestDateTimePattern(locale, "dMMM")
    return DateTimeFormatter.ofPattern(pattern, locale).format(yearMonth.atDay(day))
}

/**
 * The start of a title not aired yet, in its panel (choice 40 A): "sab 9 gen, 17:30" when AniList knows when the
 * first episode airs, else "sab 9 gen 2027", "gennaio 2027" or "2027"; null with nothing.
 */
private fun startText(media: SeasonMedia): String? {
    val locale = Locale.getDefault()
    val firstAiring = media.nextAiringAt
    if (firstAiring != null) {
        val at = Instant.ofEpochSecond(firstAiring).atZone(ZoneId.systemDefault())
        val day = DateTimeFormatter.ofPattern("EEE d MMM", locale).format(at)
        return "$day, ${airingTime(firstAiring * 1000)}"
    }
    val year = media.startYear ?: return null
    val month = media.startMonth?.takeIf { it in 1..12 } ?: return year.toString()
    val yearMonth = YearMonth.of(year, month)
    val day = media.startDay?.takeIf { yearMonth.isValidDay(it) }
        ?: return DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(yearMonth)
    return DateTimeFormatter.ofPattern("EEE d MMM yyyy", locale).format(yearMonth.atDay(day))
}

/**
 * Nothing to show: still loading, or offline / AniList not answering with nothing saved: one line with "Retry".
 * The rest of Home doesn't wait for it.
 */
@Composable
private fun SeasonNoLists(season: SeasonState, onRetry: () -> Unit) {
    val problem = season.problem
    if (problem == null || season.loading) {
        LoadingRow()
        return
    }
    HomeProblemRow(
        icon = if (problem == SeasonProblem.NO_NETWORK) Icons.Outlined.WifiOff else Icons.Outlined.ErrorOutline,
        text = stringResource(
            if (problem == SeasonProblem.NO_NETWORK) {
                TLMR.strings.anitenshi_home_season_no_network
            } else {
                TLMR.strings.anitenshi_home_season_error
            },
        ),
        onRetry = onRetry,
    )
}

/**
 * AniTenshi: one line in place of the covers, with "Retry": "Seasonal anime" without lists, and "Latest anime" /
 * "Latest manga" offline with nothing saved or with the site not working (choices 34–35 A).
 */
@Composable
internal fun HomeProblemRow(icon: ImageVector, text: String, onRetry: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .background(colors.surfaceContainer, RoundedCornerShape(14.dp))
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp),
        )
        TextButton(onClick = onRetry) {
            Text(text = stringResource(MR.strings.action_retry), fontWeight = FontWeight.Bold)
        }
    }
}

/** "Data from AniList", or, offline, "Offline · data from 14:10" (the time the saved lists came). */
@Composable
private fun SeasonSourceLine(lists: SeasonLists, problem: SeasonProblem?) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (problem == SeasonProblem.NO_NETWORK) {
            OfflineLineContent(fetchedAt = lists.fetchedAt)
        } else {
            Text(
                text = stringResource(TLMR.strings.anitenshi_home_season_source),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/**
 * AniTenshi: "Offline · data from 15:20" under covers saved on the phone: "Seasonal anime" and the latest of a source
 * (choice 34 A).
 */
@Composable
internal fun OfflineLine(fetchedAt: Long) {
    Row(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OfflineLineContent(fetchedAt = fetchedAt)
    }
}

/** The wifi icon colored like "More" (gold in the dark theme, night blue in the light one) and the time. */
@Composable
private fun OfflineLineContent(fetchedAt: Long) {
    val colors = MaterialTheme.colorScheme
    Icon(
        imageVector = Icons.Outlined.WifiOff,
        contentDescription = null,
        tint = colors.primary,
        modifier = Modifier.size(16.dp),
    )
    Text(
        text = stringResource(TLMR.strings.anitenshi_home_season_offline, fetchedText(fetchedAt)),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurface,
    )
}

/** The time the lists came ("14:10"), with the day when it wasn't today. */
private fun fetchedText(fetchedAt: Long): String {
    val zone = ZoneId.systemDefault()
    val at = Instant.ofEpochMilli(fetchedAt).atZone(zone)
    val formatter = if (at.toLocalDate() == LocalDate.now(zone)) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    } else {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
    }
    return formatter.withLocale(Locale.getDefault()).format(at)
}

private val GenreNames: Map<String, StringResource> = mapOf(
    "Action" to TLMR.strings.anitenshi_genre_action,
    "Adventure" to TLMR.strings.anitenshi_genre_adventure,
    "Comedy" to TLMR.strings.anitenshi_genre_comedy,
    "Drama" to TLMR.strings.anitenshi_genre_drama,
    "Ecchi" to TLMR.strings.anitenshi_genre_ecchi,
    "Fantasy" to TLMR.strings.anitenshi_genre_fantasy,
    "Horror" to TLMR.strings.anitenshi_genre_horror,
    "Mahou Shoujo" to TLMR.strings.anitenshi_genre_mahou_shoujo,
    "Mecha" to TLMR.strings.anitenshi_genre_mecha,
    "Music" to TLMR.strings.anitenshi_genre_music,
    "Mystery" to TLMR.strings.anitenshi_genre_mystery,
    "Psychological" to TLMR.strings.anitenshi_genre_psychological,
    "Romance" to TLMR.strings.anitenshi_genre_romance,
    "Sci-Fi" to TLMR.strings.anitenshi_genre_sci_fi,
    "Slice of Life" to TLMR.strings.anitenshi_genre_slice_of_life,
    "Sports" to TLMR.strings.anitenshi_genre_sports,
    "Supernatural" to TLMR.strings.anitenshi_genre_supernatural,
    "Thriller" to TLMR.strings.anitenshi_genre_thriller,
)

/** AniList's genre in the app's language; one AniList adds some day shows as it comes, in English. */
@Composable
private fun genreName(genre: String): String = GenreNames[genre]?.let { stringResource(it) } ?: genre

@Composable
private fun statusText(media: SeasonMedia): String? = when (media.status) {
    "RELEASING" -> if (media.isManga) {
        stringResource(MR.strings.ongoing)
    } else {
        stringResource(TLMR.strings.anitenshi_anilist_status_releasing)
    }
    "FINISHED" -> stringResource(TLMR.strings.anitenshi_anilist_status_finished)
    "NOT_YET_RELEASED" -> stringResource(TLMR.strings.anitenshi_anilist_status_not_yet)
    "HIATUS" -> stringResource(TLMR.strings.anitenshi_anilist_status_hiatus)
    "CANCELLED" -> stringResource(TLMR.strings.anitenshi_anilist_status_cancelled)
    else -> null
}

/** Film, Special and Short in the app's language; TV, OVA and ONA stay as they are. Nothing for manga. */
@Composable
private fun formatText(media: SeasonMedia): String? = when {
    media.isManga -> null
    media.format == "MOVIE" -> stringResource(TLMR.strings.anitenshi_anilist_format_movie)
    media.format == "SPECIAL" -> stringResource(TLMR.strings.anitenshi_anilist_format_special)
    media.format == "TV_SHORT" -> stringResource(TLMR.strings.anitenshi_anilist_format_short)
    media.format == "OVA" || media.format == "ONA" -> media.format
    else -> null
}

/**
 * The panel of a seasonal title: cover, romaji and English title, score, episodes (or chapters), state and, while it
 * airs, the next episode with day and time. Then the genres and the English synopsis, closed to three lines (choice
 * 12 A), asked of AniList only now. The gold button opens "Search" with the title (choice 14 A).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SeasonSheet(
    media: SeasonMedia,
    loadDescription: suspend (Long) -> String?,
    onSearchExtensions: (SeasonMedia) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val description by produceState<String?>(initialValue = null, media.id) { value = loadDescription(media.id) }
    var expanded by rememberSaveable(media.id) { mutableStateOf(false) }
    val facts = listOfNotNull(
        formatText(media),
        media.episodes?.takeIf { !media.isManga }?.let {
            pluralStringResource(AYMR.plurals.anime_num_episodes, count = it, it.toString())
        },
        media.chapters?.takeIf { media.isManga }?.let {
            pluralStringResource(MR.plurals.manga_num_chapters, count = it, it.toString())
        },
        statusText(media),
    )
    // AniTenshi: not aired yet ("Next season"): when it starts, in place of the next episode (choice 40 A)
    val starts = if (media.status == "NOT_YET_RELEASED") {
        startText(media)?.let { stringResource(TLMR.strings.anitenshi_anilist_starts, it) }
    } else {
        null
    }
    val next = starts ?: if (!media.isManga && media.nextEpisode != null && media.nextAiringAt != null) {
        val locale = Locale.getDefault()
        val at = Instant.ofEpochSecond(media.nextAiringAt).atZone(ZoneId.systemDefault())
        val day = remember(locale) { DateTimeFormatter.ofPattern("EEE d MMM", locale) }.format(at)
        val time = airingTime(media.nextAiringAt * 1000)
        stringResource(TLMR.strings.anitenshi_anilist_next, media.nextEpisode, "$day, $time")
    } else {
        null
    }

    AniTenshiSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ItemCover.Book(
                    data = media.cover,
                    modifier = Modifier.width(96.dp),
                    shape = RoundedCornerShape(12.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = media.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    media.englishTitle?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        media.score?.let { ScorePill(score = it) }
                        if (facts.isNotEmpty()) {
                            Text(
                                text = facts.joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurface,
                            )
                        }
                    }
                    next?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            if (media.genres.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    media.genres.forEach { genre ->
                        Text(
                            text = genreName(genre),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurface,
                            modifier = Modifier
                                .background(colors.surfaceContainerHighest, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            description?.let { text ->
                Text(
                    text = stringResource(TLMR.strings.anitenshi_anilist_synopsis_en),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = colors.secondaryInk,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp),
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface,
                    maxLines = if (expanded) Int.MAX_VALUE else SYNOPSIS_LINES,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
                )
                if (!expanded) {
                    TextButton(
                        onClick = { expanded = true },
                        modifier = Modifier.padding(start = 8.dp),
                    ) {
                        Text(text = stringResource(TLMR.strings.anitenshi_anilist_read_more))
                    }
                }
            }
            Button(
                onClick = { onSearchExtensions(media) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp)
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.secondary,
                    contentColor = colors.onSecondary,
                ),
            ) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Search,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(TLMR.strings.anitenshi_home_search_in_extensions),
                    modifier = Modifier.padding(start = 10.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = stringResource(TLMR.strings.anitenshi_home_season_source),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
    }
}

private const val SYNOPSIS_LINES = 3
