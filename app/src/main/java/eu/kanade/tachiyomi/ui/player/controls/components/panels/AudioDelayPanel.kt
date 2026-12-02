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

package eu.kanade.tachiyomi.ui.player.controls.components.panels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlayerSheetBody
import `is`.xyz.mpv.MPV
import mihon.app.di.appGraph
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The audio delay, over the video.
 *
 * AniTenshi: in the look of the preview "AniTenshi – Pannelli del player" (2 December 2026), with the same pieces
 * as the subtitle delay ([PlayerDelayControls]).
 */
@Composable
fun AudioDelayPanel(
    mpv: MPV,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val preferences = remember { context.appGraph.audioPreferences }

    var delay by remember { mutableIntStateOf(((mpv.getPropertyDouble("audio-delay") ?: 0.0) * 1000).toInt()) }
    LaunchedEffect(delay) {
        mpv.setPropertyDouble("audio-delay", delay / 1000.0)
    }

    PlayerSidePanel(
        title = stringResource(AYMR.strings.player_sheets_audio_delay_title),
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        PlayerSheetBody {
            PlayerDelayControls(
                delay = delay,
                onDelayChange = { delay = it },
                onApply = { preferences.audioDelay().set(delay) },
                onReset = { delay = 0 },
                delayType = DelayType.Audio,
            )
        }
    }
}
