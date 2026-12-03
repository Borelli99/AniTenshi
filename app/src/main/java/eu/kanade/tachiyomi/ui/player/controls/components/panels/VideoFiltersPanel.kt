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

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.reader.settings.ReaderCompactSliderLabel
import eu.kanade.presentation.reader.settings.ReaderCompactSliderRow
import eu.kanade.presentation.reader.settings.ReaderSettingsCard
import eu.kanade.tachiyomi.ui.player.VideoFilters
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlayerSheetBody
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlayerSheetIconButton
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlayerSheetNote
import `is`.xyz.mpv.MPV
import mihon.app.di.appGraph
import tachiyomi.core.common.preference.deleteAndGet
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/**
 * The video filters, over the video.
 *
 * AniTenshi: in the look of the preview "AniTenshi – Pannelli del player" (2 December 2026): each filter on one
 * line (name, gold bar with a mark on zero, value), like the reader's color filter; the reset is the gold ↻ next
 * to the ✕.
 */
@Composable
fun VideoFiltersPanel(
    mpv: MPV,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val decoderPreferences = remember { context.appGraph.decoderPreferences }

    PlayerSidePanel(
        title = stringResource(AYMR.strings.player_sheets_filters_title),
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        actions = {
            PlayerSheetIconButton(
                icon = Icons.Outlined.RestartAlt,
                contentDescription = stringResource(MR.strings.action_reset),
                onClick = {
                    VideoFilters.entries.forEach {
                        mpv.setPropertyInt(it.mpvProperty, it.preference(decoderPreferences).deleteAndGet())
                    }
                },
                iconTint = MaterialTheme.colorScheme.secondary,
            )
        },
    ) {
        PlayerSheetBody {
            ReaderSettingsCard {
                VideoFilters.entries.forEach { filter ->
                    val value by filter.preference(decoderPreferences).collectAsState()
                    val title = stringResource(filter.titleRes)
                    ReaderCompactSliderRow(
                        value = value,
                        valueRange = -100..100,
                        onChange = {
                            filter.preference(decoderPreferences).set(it)
                            mpv.setPropertyInt(filter.mpvProperty, it)
                        },
                        contentDescription = title,
                        leading = { ReaderCompactSliderLabel(title) },
                        markAt = 0,
                    )
                }
            }
            if (!decoderPreferences.gpuNext().get()) {
                // AniTenshi: says which setting makes the filters work and where it is
                PlayerSheetNote(text = stringResource(TLMR.strings.anitenshi_player_filters_warning))
            }
        }
    }
}
