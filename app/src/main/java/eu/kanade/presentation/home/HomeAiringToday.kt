package eu.kanade.presentation.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.airing.airingTime
import eu.kanade.presentation.entries.components.ItemCover
import eu.kanade.tachiyomi.data.airing.AiringEntry
import tachiyomi.domain.entries.anime.model.asAnimeCover
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

/**
 * AniTenshi: "Airing today" in Home, under "Continue watching": the episodes of the library airing today (AniList
 * time), each with a pill on its cover: "Ready" once it's on its source, "Aired 17:30" while it isn't yet, or the time
 * it airs. Shown only when something airs today; "Calendar" opens "Upcoming".
 */
@Composable
internal fun AiringTodaySection(
    entries: List<AiringEntry>,
    onClick: (AiringEntry) -> Unit,
    onClickCalendar: () -> Unit,
) {
    if (entries.isEmpty()) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(
                start = MaterialTheme.padding.medium,
                end = MaterialTheme.padding.small,
                top = MaterialTheme.padding.small,
            ),
    ) {
        Text(
            text = stringResource(TLMR.strings.anitenshi_home_airing_today),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
        )
        Text(
            text = " · ${entries.size}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onClickCalendar) {
            Text(
                text = stringResource(TLMR.strings.anitenshi_home_calendar),
                color = MaterialTheme.colorScheme.secondary,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
            )
        }
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = MaterialTheme.padding.medium, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(entries, key = { "${it.anime.id}-${it.airingAt}" }) { entry ->
            AiringTodayCard(entry = entry, onClick = { onClick(entry) })
        }
    }
}

@Composable
private fun AiringTodayCard(entry: AiringEntry, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .width(CardWidth)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box {
            ItemCover.Book(
                data = entry.anime.asAnimeCover(),
                modifier = Modifier.width(CardWidth),
                shape = RoundedCornerShape(12.dp),
            )
            val pillModifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
            when (entry.state) {
                AiringEntry.State.AVAILABLE -> Surface(
                    modifier = pillModifier,
                    shape = CircleShape,
                    color = colors.secondary,
                    contentColor = colors.onSecondary,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(TLMR.strings.anitenshi_home_airing_ready),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                AiringEntry.State.WAITING -> CoverPill(
                    text = stringResource(TLMR.strings.anitenshi_home_airing_aired, airingTime(entry.airingAt)),
                    modifier = pillModifier,
                    accent = false,
                )
                AiringEntry.State.UPCOMING -> CoverPill(
                    text = airingTime(entry.airingAt),
                    modifier = pillModifier,
                    accent = true,
                )
            }
        }
        Text(
            text = entry.anime.title,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        entry.episode?.let { episode ->
            Text(
                text = stringResource(
                    if (entry.state == AiringEntry.State.WAITING) {
                        TLMR.strings.anitenshi_home_airing_waiting
                    } else {
                        TLMR.strings.anitenshi_home_airing_episode
                    },
                    episode,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A pill on the cover: the time in gold before it airs, "Aired 17:30" in the text color after. */
@Composable
private fun CoverPill(text: String, modifier: Modifier, accent: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = colors.surface,
        contentColor = if (accent) colors.secondary else colors.onSurface,
        border = BorderStroke(1.dp, if (accent) colors.secondary else colors.outline),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

private val CardWidth = 112.dp
