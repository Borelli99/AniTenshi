/*
 * Copyright 2024 Abdallah Mehiz
 * https://github.com/abdallahmehiz/mpvKt
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.ui.player.controls

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import dev.vivvvek.seeker.Segment
import eu.kanade.tachiyomi.ui.player.Sheets
import eu.kanade.tachiyomi.ui.player.controls.components.ControlsButton
import eu.kanade.tachiyomi.ui.player.controls.components.CurrentChapter
import eu.kanade.tachiyomi.ui.player.controls.components.PlaybackSpeedDropdown
import eu.kanade.tachiyomi.ui.player.controls.components.playerPill
import mihon.app.di.appGraph
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun BottomLeftPlayerControls(
    playbackSpeed: Float,
    currentChapter: Segment?,
    onLockControls: () -> Unit,
    onCycleRotation: () -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onOpenSheet: (Sheets) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val playerPreferences = remember { context.appGraph.playerPreferences }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerLockRotationSpeedPill(
            playbackSpeed = playbackSpeed,
            onLockControls = onLockControls,
            onCycleRotation = onCycleRotation,
            onPlaybackSpeedChange = onPlaybackSpeedChange,
            onOpenSheet = onOpenSheet,
        )
        Spacer(modifier = Modifier.width(MaterialTheme.padding.small))
        AnimatedVisibility(
            currentChapter != null && playerPreferences.showCurrentChapter().get(),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            CurrentChapter(
                chapter = currentChapter!!,
                onClick = { onOpenSheet(Sheets.Chapters) },
                modifier = Modifier.playerTvFocus(LocalPlayerTvFocus.current, "chapter"),
            )
        }
    }
}

/**
 * AniTenshi: the pill with lock, rotation and speed, on its own, so the narrow-screen layout
 * ([CompactBottomPlayerControls]) can place it too. [buttonSpacing] is the room at the sides of each button.
 */
@Composable
fun PlayerLockRotationSpeedPill(
    playbackSpeed: Float,
    onLockControls: () -> Unit,
    onCycleRotation: () -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onOpenSheet: (Sheets) -> Unit,
    modifier: Modifier = Modifier,
    buttonSpacing: Dp = MaterialTheme.padding.medium,
) {
    val context = LocalContext.current
    val playerPreferences = remember(context) { context.appGraph.playerPreferences }

    // AniTenshi: on a TV there is nothing to lock and nothing to rotate: only the speed stays (choice 8 A)
    val tvFocus = LocalPlayerTvFocus.current
    Row(
        modifier = modifier.playerPill(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!tvFocus.enabled) {
            ControlsButton(
                Icons.Default.LockOpen,
                onClick = onLockControls,
                horizontalSpacing = buttonSpacing,
                inPill = true,
            )
            ControlsButton(
                icon = Icons.Default.ScreenRotation,
                onClick = onCycleRotation,
                horizontalSpacing = buttonSpacing,
                inPill = true,
            )
        }
        // Tap: a slider above the button (Animetail #528); long press: the playback speed sheet, as before
        var speedMenuExpanded by remember { mutableStateOf(false) }
        Box {
            ControlsButton(
                text = stringResource(AYMR.strings.player_speed, playbackSpeed),
                onClick = { speedMenuExpanded = true },
                onLongClick = { onOpenSheet(Sheets.PlaybackSpeed) },
                horizontalSpacing = buttonSpacing,
                modifier = Modifier.playerTvFocus(tvFocus, "speed"),
                inPill = true,
            )
            PlaybackSpeedDropdown(
                expanded = speedMenuExpanded,
                speed = playbackSpeed,
                onSpeedChange = {
                    onPlaybackSpeedChange(it)
                    playerPreferences.playerSpeed().set(it)
                },
                onDismissRequest = { speedMenuExpanded = false },
            )
        }
    }
}
