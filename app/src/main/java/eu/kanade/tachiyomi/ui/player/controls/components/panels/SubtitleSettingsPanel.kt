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

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FormatColorText
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlayerSheetBody
import `is`.xyz.mpv.MPV
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The subtitle settings, over the video.
 *
 * AniTenshi (choice 2A of the preview "AniTenshi – Pannelli del player", 2 December 2026): three pills «Tipografia ·
 * Colori · Varie» with one page at a time, like the reader's panel, in place of the three cards one under the
 * other (sideways) or side by side (upright). The panel is see-through, so the subtitles change in sight.
 */
@Composable
fun SubtitleSettingsPanel(
    mpv: MPV,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    PlayerSidePanel(
        title = stringResource(AYMR.strings.player_sheets_subtitles_settings_title),
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        PlayerPanelTabs(
            tabs = listOf(
                stringResource(AYMR.strings.player_sheets_sub_typography_title) to Icons.Outlined.FormatColorText,
                stringResource(AYMR.strings.player_sheets_sub_colors_title) to Icons.Outlined.Palette,
                stringResource(AYMR.strings.player_sheets_sub_misc_title) to Icons.Outlined.Tune,
            ),
            selected = page,
            onSelect = { page = it },
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
        )
        PlayerSheetBody {
            when (page) {
                0 -> SubtitleSettingsTypographyCard(mpv)
                1 -> SubtitleSettingsColorsCard(mpv)
                else -> SubtitlesMiscellaneousCard(mpv)
            }
        }
    }
}
