package mihon.feature.upcoming.anime.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.airing.airingTime
import eu.kanade.presentation.airing.airingTimeUntil
import eu.kanade.presentation.entries.components.ItemCover
import eu.kanade.tachiyomi.data.airing.AiringEntry
import eu.kanade.tachiyomi.data.season.WeekAiring
import tachiyomi.domain.entries.anime.model.asAnimeCover
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.secondaryInk

/**
 * AniTenshi: one episode of the "Upcoming" calendar: cover, title, episode and time (from AniList), and how it's
 * going: already on its source (with "Watch"), out but not on the source yet, airing in a few hours today, or a day
 * guessed from how often the source updates ("about").
 *
 * @param releaseCheck whether the sources are checked after an episode airs (then a notification will come).
 */
@Composable
fun UpcomingItem(
    entry: AiringEntry,
    releaseCheck: Boolean,
    onClick: () -> Unit,
    onWatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ItemCover.Book(
            data = entry.anime.asAnimeCover(),
            modifier = Modifier.width(44.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = entry.anime.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = episodeLine(entry),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            when (entry.state) {
                AiringEntry.State.AVAILABLE -> IconLine(
                    icon = Icons.Outlined.Check,
                    text = stringResource(TLMR.strings.anitenshi_upcoming_on_source, entry.sourceName.orEmpty()),
                    color = colors.secondaryInk,
                    bold = true,
                )
                AiringEntry.State.WAITING -> IconLine(
                    icon = Icons.Outlined.NotificationsNone,
                    text = stringResource(
                        if (releaseCheck) {
                            TLMR.strings.anitenshi_upcoming_waiting_source
                        } else {
                            TLMR.strings.anitenshi_upcoming_not_on_source
                        },
                    ),
                    color = colors.onSurfaceVariant,
                )
                AiringEntry.State.UPCOMING -> {}
            }
        }
        when {
            entry.state == AiringEntry.State.AVAILABLE && entry.episodeId != null -> Button(
                onClick = onWatch,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.secondary,
                    contentColor = colors.onSecondary,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.heightIn(min = 40.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(TLMR.strings.anitenshi_updates_watch),
                    modifier = Modifier.padding(start = 4.dp),
                    fontWeight = FontWeight.Bold,
                )
            }
            entry.isEstimate -> Pill(
                text = stringResource(TLMR.strings.anitenshi_upcoming_about),
                color = colors.onSurfaceVariant,
            )
            entry.state == AiringEntry.State.UPCOMING -> airingTimeUntil(entry.airingAt)?.let {
                Pill(text = it, color = colors.secondaryInk)
            }
        }
    }
}

/**
 * AniTenshi: an episode of a seasonal anime (AniList, not in the library) in "Upcoming": cover, title, episode and
 * time, and how long until it airs today, in gray: gold stays for the library's anime (choice 23 A). A tap opens its
 * panel.
 */
@Composable
fun SeasonUpcomingItem(
    airing: WeekAiring,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val airingAt = airing.airingAt * 1000
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ItemCover.Book(
            data = airing.media.cover,
            modifier = Modifier.width(44.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = airing.media.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    if (airingAt > System.currentTimeMillis()) {
                        TLMR.strings.anitenshi_upcoming_episode_at
                    } else {
                        TLMR.strings.anitenshi_upcoming_episode_aired_at
                    },
                    airing.episode,
                    airingTime(airingAt),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        airingTimeUntil(airingAt)?.let { Pill(text = it, color = colors.onSurfaceVariant) }
    }
}

/** "Ep. 9 · at 18:30", "Ep. 21 · aired at 17:30", or without a time for a guessed day. */
@Composable
private fun episodeLine(entry: AiringEntry): String {
    val episode = entry.episode
    return when {
        entry.isEstimate && episode != null -> stringResource(TLMR.strings.anitenshi_upcoming_episode_no_time, episode)
        entry.isEstimate || episode == null -> stringResource(TLMR.strings.anitenshi_upcoming_next_no_time)
        entry.state == AiringEntry.State.UPCOMING -> stringResource(
            TLMR.strings.anitenshi_upcoming_episode_at,
            episode,
            airingTime(entry.airingAt),
        )
        else -> stringResource(TLMR.strings.anitenshi_upcoming_episode_aired_at, episode, airingTime(entry.airingAt))
    }
}

@Composable
private fun IconLine(icon: ImageVector, text: String, color: Color, bold: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = color,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Pill(text: String, color: Color) {
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, color),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = color,
        )
    }
}
