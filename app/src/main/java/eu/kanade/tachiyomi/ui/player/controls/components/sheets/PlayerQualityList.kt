package eu.kanade.tachiyomi.ui.player.controls.components.sheets

import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.reader.settings.ReaderSettingsCard
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Video
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.FocusHaloRipple
import tachiyomi.presentation.core.util.focusHaloInside

/*
 * AniTenshi: the list of the qualities sheet in the player, one card per hoster, the video in use gold with a tick
 * (preview "AniTenshi – Pannelli del player", 2 December 2026). Same behavior as QualitySheetHosterContent and
 * QualitySheetVideoContent, which stay as they were for the episode options in the anime screen.
 */

@Composable
fun PlayerQualityList(
    hosterState: List<HosterState>,
    expandedState: List<Boolean>,
    selectedVideoIndex: Pair<Int, Int>,
    onClickHoster: (Int) -> Unit,
    onClickVideo: (Int, Int) -> Unit,
    onDownloadVideo: (Int, Int) -> Unit,
    downloadEnabled: Boolean,
    displayHosters: Pair<Boolean, Boolean>,
    modifier: Modifier = Modifier,
) {
    val contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp)

    // An extension without hosters: its videos in one card
    val single = hosterState.singleOrNull()
    if (single is HosterState.Ready && single.name == Hoster.NO_HOSTER_LIST) {
        LazyColumn(modifier = modifier.fillMaxWidth(), contentPadding = contentPadding) {
            item {
                ReaderSettingsCard {
                    single.videoList.forEachIndexed { videoIdx, video ->
                        PlayerVideoRow(
                            video = video,
                            videoState = single.videoState[videoIdx],
                            selected = selectedVideoIndex.second == videoIdx,
                            onClick = { onClickVideo(0, videoIdx) },
                            onDownload = { onDownloadVideo(0, videoIdx) },
                            downloadEnabled = downloadEnabled,
                        )
                    }
                }
            }
        }
        return
    }

    val indexed = hosterState.withIndex()
    val validHosters = indexed.filter { (_, state) ->
        state is HosterState.Idle ||
            state is HosterState.Loading ||
            (state is HosterState.Ready && state.videoList.isNotEmpty())
    }
    val failedHosters = indexed.filter { (_, state) -> state is HosterState.Error }
    val emptyHosters = indexed.filter { (_, state) -> state is HosterState.Ready && state.videoList.isEmpty() }
    val shownHosters = validHosters +
        (if (displayHosters.first) failedHosters else emptyList()) +
        (if (displayHosters.second) emptyHosters else emptyList())

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(shownHosters, key = { it.index }) { (hosterIdx, hoster) ->
            PlayerHosterCard(
                hosterIdx = hosterIdx,
                hoster = hoster,
                isExpanded = expandedState.getOrNull(hosterIdx) ?: false,
                selectedVideoIndex = selectedVideoIndex,
                onClickHoster = onClickHoster,
                onClickVideo = onClickVideo,
                onDownloadVideo = onDownloadVideo,
                downloadEnabled = downloadEnabled,
            )
        }
    }
}

@Composable
private fun PlayerHosterCard(
    hosterIdx: Int,
    hoster: HosterState,
    isExpanded: Boolean,
    selectedVideoIndex: Pair<Int, Int>,
    onClickHoster: (Int) -> Unit,
    onClickVideo: (Int, Int) -> Unit,
    onDownloadVideo: (Int, Int) -> Unit,
    downloadEnabled: Boolean,
) {
    ReaderSettingsCard {
        // Most hosters hold a single video, so a header plus one child row would only repeat it.
        if (hoster is HosterState.Ready && hoster.videoList.size == 1) {
            PlayerVideoRow(
                video = hoster.videoList.first(),
                videoState = hoster.videoState.first(),
                selected = selectedVideoIndex == Pair(hosterIdx, 0),
                onClick = { onClickVideo(hosterIdx, 0) },
                onDownload = { onDownloadVideo(hosterIdx, 0) },
                downloadEnabled = downloadEnabled,
                hosterName = hoster.name,
            )
        } else {
            PlayerHosterRow(
                hoster = hoster,
                selected = selectedVideoIndex.first == hosterIdx,
                isExpanded = isExpanded,
                onClick = { onClickHoster(hosterIdx) },
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = hoster is HosterState.Ready && isExpanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                (hoster as? HosterState.Ready)?.let { ready ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ready.videoList.forEachIndexed { videoIdx, video ->
                            PlayerVideoRow(
                                video = video,
                                videoState = ready.videoState[videoIdx],
                                selected = selectedVideoIndex == Pair(hosterIdx, videoIdx),
                                onClick = { onClickVideo(hosterIdx, videoIdx) },
                                onDownload = { onDownloadVideo(hosterIdx, videoIdx) },
                                downloadEnabled = downloadEnabled,
                                indented = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A hoster with more videos, or not loaded yet: name and state; the arrow opens it, ↻ loads it again. */
@Composable
private fun PlayerHosterRow(
    hoster: HosterState,
    selected: Boolean,
    isExpanded: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // AniTenshi: the gold focus halo (remote control, keyboard), inside the row
            .focusHaloInside(RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = null,
                indication = FocusHaloRipple,
                onClick = onClick,
            )
            .heightIn(min = 56.dp)
            .padding(start = 10.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when (hoster) {
                is HosterState.Loading -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )

                is HosterState.Error -> Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = colors.error,
                )

                is HosterState.Idle, is HosterState.Ready -> {}
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 4.dp),
        ) {
            Text(
                text = hoster.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) colors.secondary else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val status = when (hoster) {
                is HosterState.Idle -> stringResource(AYMR.strings.player_hoster_tap_to_load)

                is HosterState.Error -> stringResource(AYMR.strings.player_hoster_failed)

                is HosterState.Loading -> null

                is HosterState.Ready -> pluralStringResource(
                    AYMR.plurals.hoster_video_count,
                    hoster.videoList.size,
                    hoster.videoList.size,
                )
            }
            if (status != null) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hoster is HosterState.Error) colors.error else colors.onSurfaceVariant,
                )
            }
        }

        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            val icon = when {
                hoster.canReload -> Icons.Default.Refresh

                hoster is HosterState.Ready -> {
                    if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown
                }

                else -> null
            }
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * A playable video, gold with a tick when it is the one in use. With [hosterName] it stands for a whole
 * single-video hoster and shows the hoster name above the video title.
 */
@Composable
private fun PlayerVideoRow(
    video: Video,
    videoState: Video.State,
    selected: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    downloadEnabled: Boolean,
    hosterName: String? = null,
    indented: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val failed = videoState == Video.State.ERROR
    val titleColor = when {
        selected -> colors.secondary
        failed -> colors.onSurfaceVariant
        else -> colors.onSurface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusHaloInside(RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) colors.surfaceContainerHigh else Color.Transparent)
            .selectable(
                selected = selected,
                interactionSource = null,
                indication = FocusHaloRipple,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .heightIn(min = if (hosterName != null) 56.dp else 48.dp)
            .padding(start = if (indented) 34.dp else 10.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when {
                videoState == Video.State.LOAD_VIDEO -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )

                failed -> Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = colors.error,
                )

                selected -> Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = colors.secondary,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 4.dp),
        ) {
            Text(
                text = hosterName ?: video.videoTitle,
                style = if (hosterName != null) {
                    MaterialTheme.typography.titleSmall
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                fontWeight = if (selected) FontWeight.SemiBold else null,
                color = titleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (hosterName != null) {
                Text(
                    text = video.videoTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        IconButton(onClick = onDownload, enabled = downloadEnabled) {
            Icon(
                imageVector = Icons.Outlined.Download,
                contentDescription = stringResource(MR.strings.action_download),
            )
        }
    }
}
