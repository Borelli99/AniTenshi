package eu.kanade.presentation.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.airing.airingTime
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.entries.components.ItemCover
import eu.kanade.presentation.theme.AniTenshiPalette
import eu.kanade.presentation.util.formatEpisodeNumber
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.home.ContinueEntry
import eu.kanade.tachiyomi.ui.home.Featured
import eu.kanade.tachiyomi.ui.home.NewEpisode
import eu.kanade.tachiyomi.ui.home.WeekDay
import kotlinx.datetime.toJavaLocalDate
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/*
 * AniTenshi: the pieces of the new Home (Angelo, 4 December 2026: proposal A, choices 1–6 A): the card on top, the
 * welcome card of an empty library, "New episodes" and "This week".
 */

/** True in the light AniTenshi theme, where the primary color is night blue (gold in the dark one). */
@Composable
internal fun isLightHome(): Boolean = MaterialTheme.colorScheme.primary == AniTenshiPalette.Navy

/** The small label of the card on top ("NEW EPISODE"), gold on night blue in both themes. */
@Composable
private fun FeaturedLabel(text: String) {
    val background = if (isLightHome()) AniTenshiPalette.Navy else Color(0xFF352C72)
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        color = AniTenshiPalette.Gold,
        maxLines = 1,
        modifier = Modifier
            .background(background, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/**
 * The card on top of Home (choice 2 A): the newest library episode out and already on its source, or, without one,
 * where to pick up the first title of "Continue watching". Behind it, the blurred cover. The gold button plays; a tap
 * elsewhere opens the anime. On tablets the button has a gold border, so "More" stays the only full gold button.
 */
@Composable
internal fun FeaturedCard(
    featured: Featured,
    outlinedButton: Boolean,
    onWatchNew: (Featured.NewEpisode) -> Unit,
    onResume: (ContinueEntry) -> Unit,
    onOpenAnime: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    val cover: Any
    val title: String
    val label: String
    val lines: List<String>
    val buttonText: String
    val animeId: Long
    val onButton: () -> Unit
    when (featured) {
        is Featured.NewEpisode -> {
            cover = featured.cover
            title = featured.title
            animeId = featured.animeId
            label = stringResource(TLMR.strings.anitenshi_home_featured_new)
            val number = featured.episodeNumber
            lines = listOfNotNull(
                number?.let {
                    stringResource(TLMR.strings.anitenshi_upcoming_episode_aired_at, it, airingTime(featured.airedAt))
                },
                featured.sourceName?.let { stringResource(TLMR.strings.anitenshi_upcoming_on_source, it) },
            )
            buttonText = if (number != null) {
                stringResource(
                    TLMR.strings.anitenshi_continue_watch_anime,
                    stringResource(TLMR.strings.anitenshi_episode_short, number.toString()),
                )
            } else {
                stringResource(TLMR.strings.anitenshi_continue_go_on_anime)
            }
            onButton = { onWatchNew(featured) }
        }
        is Featured.Resume -> {
            val entry = featured.entry
            cover = entry.cover
            title = entry.title
            animeId = entry.id
            label = stringResource(TLMR.strings.anitenshi_home_featured_resume)
            val numberLabel = entry.nextNumber?.let {
                stringResource(TLMR.strings.anitenshi_episode_short, formatEpisodeNumber(it))
            }
            val remaining = entry.remaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            lines = listOf(
                listOfNotNull(
                    numberLabel,
                    pluralStringResource(TLMR.plurals.anitenshi_episodes_left, count = remaining, remaining),
                ).joinToString(" · "),
            )
            buttonText = when {
                numberLabel == null -> stringResource(TLMR.strings.anitenshi_continue_go_on_anime)
                entry.progress != null -> stringResource(TLMR.strings.anitenshi_continue_resume_anime, numberLabel)
                else -> stringResource(TLMR.strings.anitenshi_continue_watch_anime, numberLabel)
            }
            onButton = { onResume(entry) }
        }
    }

    val light = isLightHome()
    val veil = if (light) AniTenshiPalette.Ivory else AniTenshiPalette.Night
    Box(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(shape)
            .border(1.dp, colors.outlineVariant, shape)
            .clickable { onOpenAnime(animeId) },
    ) {
        AsyncImage(
            model = cover,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
                .blur(24.dp),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(veil.copy(alpha = 0.94f), veil.copy(alpha = if (light) 0.72f else 0.62f)),
                    ),
                ),
        )
        BoxWithConstraints {
            // Narrow phones and big fonts: the button goes under the card, as wide as it
            val stacked = maxWidth < 330.dp || LocalDensity.current.fontScale >= 1.3f
            val button: @Composable (Modifier) -> Unit = { buttonModifier ->
                FeaturedButton(
                    text = buttonText,
                    outlined = outlinedButton,
                    onClick = onButton,
                    modifier = buttonModifier,
                )
            }
            Column {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ItemCover.Book(
                        data = cover,
                        modifier = Modifier.width(if (stacked) 72.dp else 96.dp),
                        shape = RoundedCornerShape(12.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FeaturedLabel(label)
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, lineHeight = 24.sp),
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        lines.forEachIndexed { index, line ->
                            Text(
                                text = line,
                                style = if (index == 0) {
                                    MaterialTheme.typography.bodyMedium
                                } else {
                                    MaterialTheme.typography.bodySmall
                                },
                                color = if (index == 0) colors.onSurface else colors.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!stacked) button(Modifier.padding(top = 4.dp))
                    }
                }
                if (stacked) {
                    button(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FeaturedButton(
    text: String,
    outlined: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val content: @Composable () -> Unit = {
        Icon(
            painter = painterResource(R.drawable.ic_nav_anime),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = text,
            modifier = Modifier.padding(start = 8.dp),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (outlined) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.heightIn(min = 44.dp),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.5.dp, colors.secondary),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
            contentPadding = PaddingValues(horizontal = 18.dp),
        ) { content() }
    } else {
        Button(
            onClick = onClick,
            modifier = modifier.heightIn(min = 44.dp),
            shape = RoundedCornerShape(22.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
            contentPadding = PaddingValues(horizontal = 18.dp),
        ) { content() }
    }
}

/** An empty library: a welcome in place of the card on top, with "Find an anime" (Anime › Browse). */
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
 * "New episodes" (choice 3 A): library episodes that came in the last 7 days and aren't watched, the newest of each
 * anime. A tap plays it, a long press opens the anime; "See all" opens the anime updates. Nothing new: no section.
 */
@Composable
internal fun NewEpisodesSection(
    episodes: List<NewEpisode>,
    onClickSeeAll: () -> Unit,
    onClickEpisode: (NewEpisode) -> Unit,
    onLongClickEpisode: (NewEpisode) -> Unit,
) {
    if (episodes.isEmpty()) return
    SectionTitle(
        text = stringResource(TLMR.strings.anitenshi_home_new_episodes),
        action = stringResource(TLMR.strings.anitenshi_home_see_all),
        onClickAction = onClickSeeAll,
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = MaterialTheme.padding.medium, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(episodes, key = { it.episodeId }) { episode ->
            NewEpisodeCard(
                episode = episode,
                onClick = { onClickEpisode(episode) },
                onLongClick = { onLongClickEpisode(episode) },
            )
        }
    }
}

@Composable
private fun NewEpisodeCard(
    episode: NewEpisode,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val locale = Locale.getDefault()
    val day = relativeDateText(episode.arrivedAt).replaceFirstChar { it.lowercase(locale) }
    val line = listOfNotNull(
        episode.episodeNumber?.let { stringResource(TLMR.strings.anitenshi_episode_short, formatEpisodeNumber(it)) },
        day,
    ).joinToString(" · ")
    Column(
        modifier = Modifier
            .width(HomeCoverWidth)
            .combinedClickableCard(onClick = onClick, onLongClick = onLongClick),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box {
            ItemCover.Book(
                data = episode.cover,
                modifier = Modifier.width(HomeCoverWidth),
                shape = RoundedCornerShape(12.dp),
            )
            Text(
                text = stringResource(TLMR.strings.anitenshi_home_new_badge),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = AniTenshiPalette.Gold,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(AniTenshiPalette.Navy, RoundedCornerShape(9.dp))
                    .border(1.dp, AniTenshiPalette.Gold, RoundedCornerShape(9.dp))
                    .padding(horizontal = 7.dp, vertical = 1.dp),
            )
        }
        Text(
            text = episode.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            text = line,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
