package eu.kanade.tachiyomi.ui.player.controls.components.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LabelOff
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.NewLabel
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.displayedUploadDate
import eu.kanade.presentation.components.relativeDateTimeText
import eu.kanade.presentation.player.components.LocalSheetInitialFocus
import eu.kanade.presentation.player.components.PlayerSheet
import eu.kanade.presentation.util.formatEpisodeNumber
import eu.kanade.tachiyomi.data.database.models.anime.Episode
import eu.kanade.tachiyomi.data.database.models.anime.isRecognizedNumber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.VerticalFastScroller
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.FocusHaloRipple
import tachiyomi.presentation.core.util.focusHaloInside
import tachiyomi.presentation.core.util.ignoreHeldConfirm
import java.util.Locale
import java.util.concurrent.TimeUnit

/** AniTenshi: with the screen upright the panel comes from the right too, this much of the screen wide (3A). */
private const val PORTRAIT_WIDTH_FRACTION = 0.85f

/** AniTenshi: about how high the playing episode's row is, to put it in the middle of the list. */
private val ROW_HEIGHT_ESTIMATE = 62.dp

private val RowShape = RoundedCornerShape(14.dp)
private val NumberShape = RoundedCornerShape(12.dp)

/**
 * AniTenshi: the player's episode list, a panel on the right that took the place of the old window in the middle
 * (EpisodeListDialog). Approved with the preview "Episodi nel player" of 10 December 2026, all choices A: from the
 * first episode to the last, compact rows (number, title, date and state, progress bar, downloaded mark), bookmark
 * and filler marks only when set, changed from a long press menu. It opens with the playing episode in the middle
 * of the list (asked by Angelo for anime with many episodes). A tap on an episode starts it while the panel slides
 * away; a tap on the playing one just closes the panel. The video keeps playing behind it.
 */
@Composable
fun EpisodeListSheet(
    displayMode: Long?,
    currentEpisodeId: Long?,
    currentEpisodeProgress: () -> Float,
    episodeList: List<Episode>,
    isEpisodeDownloaded: (Episode) -> Boolean,
    onBookmarkClicked: (Long?, Boolean) -> Unit,
    onFillermarkClicked: (Long?, Boolean) -> Unit,
    onEpisodeClicked: (Long?) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var dismiss by remember { mutableStateOf(false) }
    // Looked up away from the main thread: the marks show up a moment after the panel
    val downloadedIds by produceState(emptySet<Long>(), episodeList) {
        value = withContext(Dispatchers.IO) {
            episodeList.filter(isEpisodeDownloaded).mapNotNullTo(HashSet<Long>()) { it.id }
        }
    }

    PlayerSheet(
        onDismissRequest = onDismissRequest,
        dismissEvent = dismiss,
        portraitSideWidthFraction = PORTRAIT_WIDTH_FRACTION,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            EpisodeListHeader(
                episodes = episodeList.size,
                watched = episodeList.count { it.seen },
                onClose = { dismiss = true },
            )
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val density = LocalDensity.current
                val currentIndex = remember {
                    episodeList.indexOfFirst { it.id == currentEpisodeId }.coerceAtLeast(0)
                }
                // The playing episode starts half a list down from the top, so it opens in the middle, already
                // in place on the first frame (no jump). The list stops at its ends near the first or last one.
                val listState = rememberLazyListState(
                    initialFirstVisibleItemIndex = currentIndex,
                    initialFirstVisibleItemScrollOffset = with(density) {
                        -((maxHeight - ROW_HEIGHT_ESTIMATE) / 2).coerceAtLeast(0.dp).roundToPx()
                    },
                )
                VerticalFastScroller(listState = listState) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(
                            items = episodeList,
                            key = { "episode-${it.id}" },
                            contentType = { "episode" },
                        ) { episode ->
                            val isCurrent = episode.id == currentEpisodeId
                            EpisodeListRow(
                                episode = episode,
                                isCurrent = isCurrent,
                                displayMode = displayMode,
                                downloaded = episode.id in downloadedIds,
                                currentEpisodeProgress = currentEpisodeProgress,
                                onBookmarkClicked = onBookmarkClicked,
                                onFillermarkClicked = onFillermarkClicked,
                                onClick = {
                                    if (!dismiss) {
                                        if (!isCurrent) onEpisodeClicked(episode.id)
                                        dismiss = true
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeListHeader(
    episodes: Int,
    watched: Int,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(AYMR.strings.episodes),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = pluralStringResource(TLMR.plurals.anitenshi_player_episodes_count, episodes, episodes) +
                    " · " +
                    pluralStringResource(TLMR.plurals.anitenshi_player_episodes_watched, watched, watched),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        PlayerSheetIconButton(
            icon = Icons.Outlined.Close,
            contentDescription = stringResource(MR.strings.action_close),
            onClick = onClose,
        )
    }
}

@Composable
private fun EpisodeListRow(
    episode: Episode,
    isCurrent: Boolean,
    displayMode: Long?,
    downloaded: Boolean,
    currentEpisodeProgress: () -> Float,
    onBookmarkClicked: (Long?, Boolean) -> Unit,
    onFillermarkClicked: (Long?, Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var bookmarked by remember(episode.id) { mutableStateOf(episode.bookmark) }
    var fillermarked by remember(episode.id) { mutableStateOf(episode.fillermark) }
    var menuOpen by remember { mutableStateOf(false) }
    // As in the old window: the list's episode is changed in place too, so it stays right until it reloads
    val setBookmark: (Boolean) -> Unit = {
        episode.bookmark = it
        bookmarked = it
        onBookmarkClicked(episode.id, it)
    }
    val setFillermark: (Boolean) -> Unit = {
        episode.fillermark = it
        fillermarked = it
        onFillermarkClicked(episode.id, it)
    }

    val seen = episode.seen && !isCurrent
    val partlyWatched = !episode.seen && episode.last_second_seen > 0L && episode.total_seconds > 0L
    val title = if (displayMode == Anime.EPISODE_DISPLAY_NUMBER) {
        stringResource(AYMR.strings.display_mode_episode, formatEpisodeNumber(episode.episode_number.toDouble()))
    } else {
        episode.name
    }
    val number = if (episode.isRecognizedNumber) formatEpisodeNumber(episode.episode_number.toDouble()) else "–"
    val details = if (isCurrent) {
        stringResource(TLMR.strings.anitenshi_player_episode_playing)
    } else {
        listOfNotNull(
            displayedUploadDate(episode.date_upload, episode.date_upload_override, episode.date_fetch)
                ?.let { relativeDateTimeText(it) },
            stringResource(TLMR.strings.anitenshi_player_episode_watched).takeIf { seen },
            stringResource(
                AYMR.strings.episode_progress,
                formatWatchTime(episode.last_second_seen),
                formatWatchTime(episode.total_seconds),
            ).takeIf { partlyWatched },
        ).joinToString(" · ")
    }
    val progress: (() -> Float)? = when {
        isCurrent -> currentEpisodeProgress

        partlyWatched -> {
            { episode.last_second_seen.toFloat() / episode.total_seconds }
        }

        else -> null
    }
    val bookmarkLabel = stringResource(
        if (bookmarked) MR.strings.action_remove_bookmark else MR.strings.action_bookmark,
    )
    val fillerLabel = stringResource(
        if (fillermarked) AYMR.strings.action_remove_fillermark_episode else AYMR.strings.action_fillermark_episode,
    )

    // AniTenshi: on a TV the episode playing takes the focus when the list opens (SheetInitialFocus)
    val initialFocus = LocalSheetInitialFocus.current
    val takesInitialFocus = remember(initialFocus) { isCurrent && initialFocus?.claim() == true }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                // AniTenshi: the gold focus halo (remote control, keyboard), inside the row
                .focusHaloInside(RowShape)
                .then(
                    if (takesInitialFocus && initialFocus != null) {
                        Modifier.focusRequester(initialFocus.requester)
                    } else {
                        Modifier
                    },
                )
                .clip(RowShape)
                .background(
                    when {
                        isCurrent -> colors.surfaceContainerHigh
                        menuOpen -> colors.surfaceContainerHighest
                        else -> Color.Transparent
                    },
                )
                .then(if (isCurrent) Modifier.border(1.5.dp, colors.primary, RowShape) else Modifier)
                .combinedClickable(
                    interactionSource = null,
                    indication = FocusHaloRipple,
                    onClick = onClick,
                    onLongClick = { menuOpen = true },
                )
                // Bookmark and filler for TalkBack, without the long press
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(bookmarkLabel) {
                            setBookmark(!bookmarked)
                            true
                        },
                        CustomAccessibilityAction(fillerLabel) {
                            setFillermark(!fillermarked)
                            true
                        },
                    )
                }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .alpha(if (seen) 0.5f else 1f)
                    .background(if (isCurrent) colors.primary else colors.surfaceContainerHigh, NumberShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = number,
                    color = if (isCurrent) colors.onPrimary else colors.onSurface,
                    fontSize = if (number.length > 4) 12.sp else 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    modifier = Modifier.alpha(if (seen) 0.5f else 1f),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (details.isNotEmpty() || fillermarked) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (details.isNotEmpty()) {
                            Text(
                                text = details,
                                modifier = Modifier.weight(1f, fill = false),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isCurrent) colors.primary else colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (fillermarked) FillerChip()
                    }
                }
                if (progress != null) {
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .fillMaxWidth()
                            .height(3.dp)
                            .drawBehind {
                                val radius = CornerRadius(size.height / 2)
                                drawRoundRect(colors.secondaryContainer, cornerRadius = radius)
                                drawRoundRect(
                                    colors.primary,
                                    size = Size(size.width * progress().coerceIn(0f, 1f), size.height),
                                    cornerRadius = radius,
                                )
                            },
                    )
                }
            }
            if (bookmarked) {
                Icon(
                    imageVector = Icons.Filled.Bookmark,
                    contentDescription = stringResource(MR.strings.action_filter_bookmarked),
                    modifier = Modifier.size(18.dp),
                    tint = colors.primary,
                )
            }
            if (downloaded) {
                Icon(
                    imageVector = Icons.Outlined.DownloadDone,
                    contentDescription = stringResource(TLMR.strings.anitenshi_player_episode_downloaded),
                    modifier = Modifier.size(20.dp),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            modifier = Modifier.ignoreHeldConfirm(),
            shape = RoundedCornerShape(16.dp),
            containerColor = colors.surfaceContainer,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            DropdownMenuItem(
                text = { Text(bookmarkLabel) },
                onClick = {
                    setBookmark(!bookmarked)
                    menuOpen = false
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (bookmarked) Icons.Outlined.BookmarkRemove else Icons.Outlined.BookmarkAdd,
                        contentDescription = null,
                        tint = colors.primary,
                    )
                },
            )
            DropdownMenuItem(
                text = { Text(fillerLabel) },
                onClick = {
                    setFillermark(!fillermarked)
                    menuOpen = false
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (fillermarked) {
                            Icons.AutoMirrored.Outlined.LabelOff
                        } else {
                            Icons.Outlined.NewLabel
                        },
                        contentDescription = null,
                        tint = colors.primary,
                    )
                },
            )
        }
    }
}

/** The "Filler" mark next to the date, a small outlined pill. */
@Composable
private fun FillerChip() {
    Text(
        text = stringResource(TLMR.strings.anitenshi_player_episode_filler),
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .padding(horizontal = 6.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
}

/** 12:40 or 1:02:40, from milliseconds (the episode's saved progress), as on the anime's page. */
private fun formatWatchTime(milliseconds: Long): String {
    val hours = TimeUnit.MILLISECONDS.toHours(milliseconds)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(milliseconds) % 60
    val seconds = TimeUnit.MILLISECONDS.toSeconds(milliseconds) % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
}
