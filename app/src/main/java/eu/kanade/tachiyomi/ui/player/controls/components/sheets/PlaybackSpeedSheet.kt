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

package eu.kanade.tachiyomi.ui.player.controls.components.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.player.components.PlayerSheet
import eu.kanade.presentation.reader.settings.ReaderSettingsCard
import `is`.xyz.mpv.MPV
import mihon.app.di.appGraph
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.Slider
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import kotlin.math.pow
import kotlin.math.roundToInt

private const val SPEED_SHEET_MIN = 0.01f
private const val SPEED_SHEET_MAX = 6f

/**
 * The speed sheet (long press on the speed button; a tap opens the quick slider, which stays as it is).
 *
 * AniTenshi: in the look of the preview "AniTenshi – Pannelli del player" (2 December 2026): the speed in gold in
 * the title, the gold bar, the quick speeds as pills that wrap instead of scrolling sideways, the gold button to
 * make it the default. Same settings as before.
 */
@Composable
fun PlaybackSpeedSheet(
    mpv: MPV,
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appGraph = remember(context) { context.appGraph }
    val preferences = remember { appGraph.playerPreferences }
    val audioPreferences = remember { appGraph.audioPreferences }
    val playbackSpeedPresets by preferences.speedPresets().collectAsState()
    val pitchCorrection by audioPreferences.enablePitchCorrection().collectAsState()
    val haptic = LocalHapticFeedback.current

    PlayerSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        Column {
            val speedLabel = stringResource(AYMR.strings.player_sheets_speed_slider_label)
            PlayerSheetHeader(title = speedLabel) {
                Text(
                    text = stringResource(AYMR.strings.player_speed, speed),
                    modifier = Modifier.padding(end = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            PlayerSheetBody {
                ReaderSettingsCard {
                    Column(modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 10.dp)) {
                        val colors = MaterialTheme.colorScheme
                        val sliderColors = SliderDefaults.colors(
                            thumbColor = colors.secondary,
                            activeTrackColor = colors.secondary,
                            inactiveTrackColor = colors.surfaceContainerHighest,
                            activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent,
                        )
                        // In hundredths: the speed is kept with two decimals, from 0.01x to 6.00x as before
                        val hundredths = (speed.coerceIn(SPEED_SHEET_MIN, SPEED_SHEET_MAX) * 100).roundToInt()
                        Slider(
                            value = hundredths,
                            onValueChange = {
                                if (it != hundredths) {
                                    onSpeedChange(it / 100f)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = speedLabel },
                            valueRange = (SPEED_SHEET_MIN * 100).roundToInt()..(SPEED_SHEET_MAX * 100).roundToInt(),
                            steps = 0,
                            colors = sliderColors,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(AYMR.strings.player_speed, SPEED_SHEET_MIN),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(AYMR.strings.player_speed, SPEED_SHEET_MAX),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }

                ReaderSettingsCard {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val removeDescription = stringResource(MR.strings.action_remove)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            playbackSpeedPresets.map { it.toFloat() }.sorted().forEach { preset ->
                                PlayerSheetRemovablePill(
                                    text = stringResource(AYMR.strings.player_speed, preset),
                                    selected = speed == preset,
                                    onClick = { onSpeedChange(preset) },
                                    onRemove = {
                                        preferences.speedPresets().set(
                                            playbackSpeedPresets.minus(preset.toFixed(2).toString()),
                                        )
                                    },
                                    removeDescription = removeDescription,
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Adds the speed in use to the quick speeds
                            PlayerSheetPillButton(
                                icon = Icons.Outlined.Add,
                                text = stringResource(AYMR.strings.player_speed, speed),
                                onClick = {
                                    preferences.speedPresets().set(
                                        playbackSpeedPresets.plus(speed.toFixed(2).toString()),
                                    )
                                },
                            )
                            // Puts back the quick speeds of the start
                            PlayerSheetIconButton(
                                icon = Icons.Outlined.RestartAlt,
                                contentDescription = stringResource(MR.strings.action_reset),
                                onClick = { preferences.speedPresets().delete() },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            )
                        }
                    }
                }

                ReaderSettingsCard {
                    // AniTenshi: same texts as the setting in Settings > Anime player > Audio
                    PlayerSheetSwitchRow(
                        title = stringResource(TLMR.strings.anitenshi_player_pitch_correction),
                        summary = stringResource(TLMR.strings.anitenshi_player_pitch_correction_summary),
                        checked = pitchCorrection,
                        onCheckedChange = {
                            audioPreferences.enablePitchCorrection().set(it)
                            mpv.setPropertyBoolean("audio-pitch-correction", it)
                        },
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { preferences.playerSpeed().set(speed) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = stringResource(AYMR.strings.player_sheets_speed_make_default))
                    }
                    PlayerSheetIconButton(
                        icon = Icons.Outlined.RestartAlt,
                        contentDescription = stringResource(MR.strings.action_reset),
                        onClick = {
                            preferences.playerSpeed().delete()
                            onSpeedChange(1f)
                        },
                    )
                }
            }
        }
    }
}

fun Float.toFixed(precision: Int = 1): Float {
    val factor = 10.0f.pow(precision)
    return (this * factor).roundToInt() / factor
}
