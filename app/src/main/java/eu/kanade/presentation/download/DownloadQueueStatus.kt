package eu.kanade.presentation.download

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.PluralsResource
import eu.kanade.presentation.updates.UpdatesColumnItem
import eu.kanade.tachiyomi.data.download.DownloadNetworkStatus
import eu.kanade.tachiyomi.data.download.formatDownloadSpeed
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.secondaryInk

/**
 * AniTenshi: the top of the download queue. Says whether downloads are going or paused (or waiting for the
 * network, or stopped by it), how many titles and episodes or chapters are left, and has the one button that
 * pauses or resumes them (resuming also retries the ones that failed). The count and the button sit on a row
 * of their own, so the status never has to wrap or cut the count short on a phone.
 *
 * @param itemsPlural the plural for what is left, episodes or chapters.
 * @param networkStatus how the network is holding up the downloads (anime or manga).
 * @param readSpeed how fast the queue downloads, in bytes per second, null while that can't be told; read again
 *   every second while the downloads go.
 */
@Composable
fun DownloadQueueStatusCard(
    isRunning: Boolean,
    titleCount: Int,
    itemCount: Int,
    itemsPlural: PluralsResource,
    onPause: () -> Unit,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
    networkStatus: DownloadNetworkStatus = DownloadNetworkStatus(),
    readSpeed: () -> Long? = { null },
) {
    val colors = MaterialTheme.colorScheme
    val interrupted = networkStatus.interruptedEpisodeIds.isNotEmpty()
    val speed by rememberEverySecond(isRunning && networkStatus.state == DownloadNetworkStatus.State.NONE, readSpeed)
    val (title, detail) = when (networkStatus.state) {
        DownloadNetworkStatus.State.WAITING -> stringResource(TLMR.strings.anitenshi_downloads_waiting_network) to
            stringResource(TLMR.strings.anitenshi_downloads_waiting_network_detail)
        DownloadNetworkStatus.State.OFFLINE -> if (interrupted) {
            stringResource(TLMR.strings.anitenshi_downloads_interrupted) to
                stringResource(TLMR.strings.anitenshi_downloads_interrupted_detail)
        } else {
            stringResource(TLMR.strings.anitenshi_downloads_waiting_network) to
                stringResource(TLMR.strings.anitenshi_downloads_waiting_start_detail)
        }
        DownloadNetworkStatus.State.NO_WIFI -> if (interrupted) {
            stringResource(TLMR.strings.anitenshi_downloads_interrupted) to
                stringResource(TLMR.strings.anitenshi_downloads_interrupted_wifi_detail)
        } else {
            stringResource(TLMR.strings.anitenshi_downloads_waiting_wifi) to
                stringResource(TLMR.strings.anitenshi_downloads_waiting_wifi_detail)
        }
        DownloadNetworkStatus.State.NONE -> if (isRunning) {
            // AniTenshi: with the speed of the whole queue under it, once it can be trusted
            stringResource(TLMR.strings.anitenshi_downloads_running) to
                speed?.let { LocalContext.current.formatDownloadSpeed(it) }
        } else {
            stringResource(TLMR.strings.anitenshi_downloads_paused) to null
        }
    }
    val icon = when {
        networkStatus.state != DownloadNetworkStatus.State.NONE -> Icons.Outlined.WifiOff
        isRunning -> Icons.Outlined.Download
        else -> Icons.Outlined.Pause
    }
    UpdatesColumnItem(modifier = modifier) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = colors.surfaceContainerHigh,
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (icon == Icons.Outlined.Pause) colors.onSurfaceVariant else colors.secondaryInk,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        if (detail != null) {
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 58.dp, top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = pluralStringResource(TLMR.plurals.anitenshi_downloads_titles, titleCount, titleCount) +
                            " · " + pluralStringResource(itemsPlural, itemCount, itemCount),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Button(
                        onClick = if (isRunning) onPause else onResume,
                        modifier = Modifier.heightIn(min = 44.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.secondary,
                            contentColor = colors.onSecondary,
                        ),
                    ) {
                        Icon(
                            imageVector = if (isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(if (isRunning) MR.strings.action_pause else MR.strings.action_resume),
                            modifier = Modifier.padding(start = 8.dp),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
