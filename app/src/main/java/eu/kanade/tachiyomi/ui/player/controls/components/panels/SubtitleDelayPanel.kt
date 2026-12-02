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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.reader.settings.ReaderChoicePill
import eu.kanade.presentation.reader.settings.ReaderSettingsCard
import eu.kanade.presentation.reader.settings.ReaderSettingsDivider
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlayerSheetBody
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlayerSheetIconButton
import `is`.xyz.mpv.MPV
import kotlinx.coroutines.delay
import mihon.app.di.appGraph
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.round
import kotlin.math.roundToInt

private const val SUBTITLE_SPEED_MIN = 0.1f
private const val SUBTITLE_SPEED_MAX = 10f

/**
 * The subtitle delay, over the video.
 *
 * AniTenshi: in the look of the preview "AniTenshi – Pannelli del player" (2 December 2026): Primary, Secondary and
 * Both as pills (it was a menu), the delay and the speed with − and +, a line that says how the two buttons
 * measure the delay. Fix: a speed above 1.00 now applies at once (before only 0.1 to 1.0 did, while "Set as
 * default" saved up to 10).
 */
@Composable
fun SubtitleDelayPanel(
    mpv: MPV,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val preferences = remember { context.appGraph.subtitlePreferences }

    var affectedSubtitle by remember { mutableStateOf(SubtitleDelayType.Primary) }
    var delay by remember { mutableIntStateOf(((mpv.getPropertyDouble("sub-delay") ?: 0.0) * 1000).roundToInt()) }
    var secondaryDelay by remember {
        mutableIntStateOf(((mpv.getPropertyDouble("secondary-sub-delay") ?: 0.0) * 1000).roundToInt())
    }
    var speed by remember { mutableFloatStateOf((mpv.getPropertyDouble("sub-speed") ?: 1.0).toFloat()) }
    LaunchedEffect(speed) {
        // AniTenshi: the whole range the chooser and "Set as default" accept (it was 0.1..1)
        if (speed in SUBTITLE_SPEED_MIN..SUBTITLE_SPEED_MAX) mpv.setPropertyDouble("sub-speed", speed.toDouble())
    }
    LaunchedEffect(delay, secondaryDelay) {
        val finalDelay = (if (affectedSubtitle == SubtitleDelayType.Secondary) secondaryDelay else delay) / 1000.0
        when (affectedSubtitle) {
            SubtitleDelayType.Primary -> mpv.setPropertyDouble("sub-delay", finalDelay)

            SubtitleDelayType.Secondary -> mpv.setPropertyDouble("secondary-sub-delay", finalDelay)

            else -> {
                mpv.setPropertyDouble("sub-delay", finalDelay)
                mpv.setPropertyDouble("secondary-sub-delay", finalDelay)
            }
        }
    }
    LaunchedEffect(affectedSubtitle) {
        delay = ((mpv.getPropertyDouble("sub-delay") ?: 0.0) * 1000).toInt()
    }

    PlayerSidePanel(
        title = stringResource(AYMR.strings.player_sheets_sub_delay_title),
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        PlayerSheetBody {
            FlowRow(
                modifier = Modifier.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SubtitleDelayType.entries.forEach {
                    ReaderChoicePill(
                        text = stringResource(it.title),
                        selected = affectedSubtitle == it,
                        onClick = { affectedSubtitle = it },
                    )
                }
            }
            PlayerDelayControls(
                delay = if (affectedSubtitle == SubtitleDelayType.Secondary) secondaryDelay else delay,
                onDelayChange = {
                    if (affectedSubtitle == SubtitleDelayType.Secondary) {
                        secondaryDelay = it
                    } else {
                        delay = it
                    }
                },
                onApply = {
                    preferences.subtitlesDelay().set(delay)
                    if (speed in SUBTITLE_SPEED_MIN..SUBTITLE_SPEED_MAX) preferences.subtitlesSpeed().set(speed)
                },
                onReset = {
                    delay = 0
                    secondaryDelay = 0
                    speed = 1f
                },
                delayType = DelayType.Subtitle,
                extraSettings = {
                    if (affectedSubtitle == SubtitleDelayType.Primary) {
                        ReaderSettingsDivider()
                        PlayerFloatStepper(
                            label = stringResource(AYMR.strings.player_sheets_sub_delay_speed),
                            value = speed,
                            onChange = { speed = round(it * 1000) / 1000f },
                            step = .01f,
                            min = SUBTITLE_SPEED_MIN,
                            max = SUBTITLE_SPEED_MAX,
                        )
                    }
                },
            )
        }
    }
}

enum class SubtitleDelayType(
    val title: StringResource,
) {
    Primary(AYMR.strings.player_sheets_sub_delay_subtitle_type_primary),
    Secondary(AYMR.strings.player_sheets_sub_delay_subtitle_type_secondary),
    Both(AYMR.strings.player_sheets_sub_delay_subtitle_type_primary_and_secondary),
}

/**
 * The delay of a side panel: the number with − and + (and [extraSettings] under it, in the same card), the line
 * that explains the two buttons, the two buttons that measure the delay, "Set as default" and the reset.
 *
 * Measuring: tap the button of what you notice first (the voice or the text); the delay counts up until you tap
 * the other one. While it counts, the button that ends it has a gold border.
 */
@Suppress("LambdaParameterInRestartableEffect") // Intentional
@Composable
fun PlayerDelayControls(
    delay: Int,
    onDelayChange: (Int) -> Unit,
    onApply: () -> Unit,
    onReset: () -> Unit,
    delayType: DelayType,
    extraSettings: @Composable ColumnScope.() -> Unit = {},
) {
    ReaderSettingsCard {
        PlayerIntStepper(
            label = stringResource(AYMR.strings.player_sheets_sub_delay_delay),
            value = delay,
            onChange = onDelayChange,
            step = 50,
            suffix = stringResource(AYMR.strings.player_generic_unit_ms),
        )
        extraSettings()
    }

    Text(
        text = stringResource(TLMR.strings.anitenshi_player_delay_measure_hint),
        modifier = Modifier.padding(horizontal = 6.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    // true (heard -> spotted), false (spotted -> heard)
    var isDirectionPositive by remember { mutableStateOf<Boolean?>(null) }
    var timerStart by remember { mutableStateOf<Long?>(null) }
    var finalDelay by remember { mutableIntStateOf(delay) }
    LaunchedEffect(isDirectionPositive) {
        if (isDirectionPositive == null) {
            onDelayChange(finalDelay)
            return@LaunchedEffect
        }
        finalDelay = delay
        timerStart = System.currentTimeMillis()
        val startingDelay: Int = finalDelay
        while (isDirectionPositive != null && timerStart != null) {
            val elapsed = System.currentTimeMillis() - timerStart!!
            finalDelay = startingDelay + (if (isDirectionPositive!!) elapsed else -elapsed).toInt()
            // Arbitrary delay of 20ms
            delay(20)
        }
    }
    val measuring = isDirectionPositive != null
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val firstEnabled = isDirectionPositive != (delayType == DelayType.Audio)
        PlayerMeasureButton(
            text = stringResource(
                if (delayType == DelayType.Audio) {
                    AYMR.strings.player_sheets_sub_delay_audio_sound_heard
                } else {
                    AYMR.strings.player_sheets_sub_delay_subtitle_voice_heard
                },
            ),
            onClick = {
                isDirectionPositive = if (isDirectionPositive == null) delayType == DelayType.Audio else null
            },
            enabled = firstEnabled,
            waiting = measuring && firstEnabled,
            modifier = Modifier.weight(1f),
        )
        val secondEnabled = isDirectionPositive != (delayType == DelayType.Subtitle)
        PlayerMeasureButton(
            text = stringResource(
                if (delayType == DelayType.Audio) {
                    AYMR.strings.player_sheets_sub_delay_sound_sound_spotted
                } else {
                    AYMR.strings.player_sheets_sub_delay_subtitle_text_seen
                },
            ),
            onClick = {
                isDirectionPositive = if (isDirectionPositive == null) delayType != DelayType.Audio else null
            },
            enabled = secondEnabled,
            waiting = measuring && secondEnabled,
            modifier = Modifier.weight(1f),
        )
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = onApply,
            modifier = Modifier.weight(1f),
            enabled = !measuring,
        ) {
            Text(stringResource(AYMR.strings.player_sheets_delay_set_as_default))
        }
        PlayerSheetIconButton(
            icon = Icons.Outlined.RestartAlt,
            contentDescription = stringResource(MR.strings.action_reset),
            onClick = onReset,
            enabled = !measuring,
        )
    }
}

/** One of the two buttons that measure the delay; [waiting] = it is the one that ends the measure. */
@Composable
private fun PlayerMeasureButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    waiting: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        enabled = enabled,
        border = if (waiting) {
            BorderStroke(2.dp, colors.secondary)
        } else {
            BorderStroke(1.dp, if (enabled) colors.outline else colors.outlineVariant)
        },
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (waiting) colors.secondary else colors.onSurface,
        ),
    ) {
        Text(text = text, textAlign = TextAlign.Center)
    }
}

enum class DelayType {
    Audio,
    Subtitle,
}
