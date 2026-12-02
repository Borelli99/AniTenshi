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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.reader.settings.ReaderChoicePill
import eu.kanade.presentation.reader.settings.ReaderSettingsCard
import eu.kanade.presentation.reader.settings.ReaderSliderRow
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlayerSheetIconButton
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.toFixed
import eu.kanade.tachiyomi.ui.player.settings.SubtitleAssOverride
import `is`.xyz.mpv.MPV
import mihon.app.di.appGraph
import tachiyomi.core.common.preference.deleteAndGet
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.roundToInt

/**
 * The «Varie» page of the subtitle settings.
 *
 * AniTenshi: the ASS/SSA override as pills (it was a menu) with the page's reset, then scale and position
 * (preview "AniTenshi – Pannelli del player", 2 December 2026). The last choice is called «Togli stile»: it was
 * «Striscia», a wrong translation of "Strip" (it removes the styles of the subtitle file).
 */
@Composable
fun SubtitlesMiscellaneousCard(mpv: MPV, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val preferences = remember { context.appGraph.subtitlePreferences }
    var overrideAssSubs by remember {
        mutableStateOf(
            SubtitleAssOverride.byValue(mpv.getPropertyString("sub-ass-override") ?: "no"),
        )
    }
    var subScale by remember {
        mutableStateOf((mpv.getPropertyDouble("sub-scale") ?: 1.0).toFloat())
    }
    var subPos by remember {
        mutableStateOf(mpv.getPropertyInt("sub-pos") ?: 100)
    }

    ReaderSettingsCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(AYMR.strings.player_sheets_sub_override_ass),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                PlayerSheetIconButton(
                    icon = Icons.Outlined.RestartAlt,
                    contentDescription = stringResource(MR.strings.action_reset),
                    onClick = {
                        preferences.subtitlePos().deleteAndGet().let {
                            subPos = it
                            mpv.setPropertyInt("sub-pos", it)
                        }
                        preferences.subtitleFontScale().deleteAndGet().let {
                            subScale = it
                            mpv.setPropertyDouble("sub-scale", it.toDouble())
                        }
                        preferences.overrideSubsASS().deleteAndGet().let {
                            overrideAssSubs = it
                            mpv.setPropertyString("sub-ass-override", it.value)
                            mpv.setPropertyString(
                                "sub-ass-justify",
                                if (it == SubtitleAssOverride.No) "no" else "yes",
                            )
                        }
                    },
                    iconTint = MaterialTheme.colorScheme.secondary,
                    containerColor = Color.Transparent,
                )
            }
            FlowRow(
                modifier = Modifier
                    .padding(end = 6.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SubtitleAssOverride.entries.forEach { option ->
                    ReaderChoicePill(
                        text = stringResource(
                            if (option == SubtitleAssOverride.Strip) {
                                TLMR.strings.anitenshi_player_subtitles_ass_strip
                            } else {
                                option.titleRes
                            },
                        ),
                        selected = overrideAssSubs == option,
                        onClick = {
                            overrideAssSubs = option
                            preferences.overrideSubsASS().set(option)
                            mpv.setPropertyString("sub-ass-override", option.value)
                            mpv.setPropertyString(
                                "sub-ass-justify",
                                if (option == SubtitleAssOverride.No) "no" else "yes",
                            )
                        },
                    )
                }
            }
        }
    }

    ReaderSettingsCard {
        // The scale in hundredths, from 0 to 5 as before
        ReaderSliderRow(
            label = stringResource(AYMR.strings.player_sheets_sub_scale),
            value = (subScale * 100).roundToInt(),
            valueRange = 0..500,
            onChange = {
                subScale = it / 100f
                preferences.subtitleFontScale().set(subScale)
                mpv.setPropertyDouble("sub-scale", subScale.toDouble())
            },
            valueText = subScale.toFixed(2).toString(),
            steps = 0,
        )
        ReaderSliderRow(
            label = stringResource(AYMR.strings.player_sheets_sub_position),
            value = subPos,
            valueRange = 0..150,
            onChange = {
                subPos = it
                preferences.subtitlePos().set(it)
                mpv.setPropertyInt("sub-pos", it)
            },
        )
    }
}
