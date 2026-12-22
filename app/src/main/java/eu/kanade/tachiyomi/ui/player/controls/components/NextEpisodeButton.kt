package eu.kanade.tachiyomi.ui.player.controls.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.AniTenshiPalette
import eu.kanade.tachiyomi.ui.player.controls.LocalPlayerButtonsClickEvent
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.FocusHaloDefaults
import tachiyomi.presentation.core.util.FocusHaloRipple
import tachiyomi.presentation.core.util.focusHalo

/**
 * AniTenshi: the gold «Next episode» button near the end of an episode, approved with the preview "Prossimo
 * episodio nel player" (11 December 2026, all choices A). A tap starts the next episode, like ⏭. With Auto-play on
 * ([autoPlayProgress] given) a ring around the icon fills until the end of the video, when Auto-play starts the
 * next one as before (2A); with Auto-play off it just waits for the tap. When it shows (NextEpisodeTiming) and
 * where (in place of the skip or custom button, or alone in the corner with the controls hidden) is up to
 * PlayerControls.
 */
@Composable
fun NextEpisodeButton(
    nextEpisodeName: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    autoPlayProgress: (() -> Float)? = null,
) {
    val clickEvent = LocalPlayerButtonsClickEvent.current
    val label = stringResource(AYMR.strings.action_next_episode)
    val description = nextEpisodeName
        ?.takeIf { it.isNotBlank() }
        ?.let { stringResource(TLMR.strings.anitenshi_player_next_episode_named, it) }
        ?: label
    val click = {
        clickEvent()
        onClick()
    }

    Row(
        modifier = modifier
            // AniTenshi: the focus halo (remote control, keyboard), ivory on the gold button
            .focusHalo(CircleShape, color = FocusHaloDefaults.Ivory)
            .height(44.dp)
            .clip(CircleShape)
            .background(AniTenshiPalette.Gold)
            // TalkBack reads which episode comes next (this replaces the semantics of the click below)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick {
                    click()
                    true
                }
            }
            .clickable(
                interactionSource = null,
                indication = FocusHaloRipple,
                onClick = click,
            )
            .padding(start = 8.dp, end = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (autoPlayProgress != null) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .drawBehind {
                        val stroke = 3.dp.toPx()
                        val diameter = 24.dp.toPx()
                        val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
                        drawCircle(
                            color = AniTenshiPalette.Navy.copy(alpha = 0.25f),
                            radius = diameter / 2,
                            style = Stroke(stroke),
                        )
                        drawArc(
                            color = AniTenshiPalette.Navy,
                            startAngle = -90f,
                            sweepAngle = 360f * autoPlayProgress().coerceIn(0f, 1f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = Stroke(stroke, cap = StrokeCap.Round),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.SkipNext,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = AniTenshiPalette.Navy,
                )
            }
        } else {
            Icon(
                imageVector = Icons.Outlined.SkipNext,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = AniTenshiPalette.Navy,
            )
        }
        Text(
            text = label,
            color = AniTenshiPalette.Navy,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
        )
    }
}
