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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.alpha
import androidx.core.graphics.blue
import androidx.core.graphics.green
import androidx.core.graphics.red
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.reader.settings.ReaderChoicePill
import eu.kanade.presentation.reader.settings.ReaderCompactSliderLabel
import eu.kanade.presentation.reader.settings.ReaderCompactSliderRow
import eu.kanade.presentation.reader.settings.ReaderSettingsCard
import eu.kanade.presentation.reader.settings.solidSwatch
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlayerSheetIconButton
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import `is`.xyz.mpv.MPV
import mihon.app.di.appGraph
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.deleteAndGet
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource

private val ChannelRed = Color(0xFFE5484D)
private val ChannelGreen = Color(0xFF3FB950)
private val ChannelBlue = Color(0xFF4C8DFF)

/**
 * The «Colori» page of the subtitle settings.
 *
 * AniTenshi: Text, Border and Background as pills with a dot of their color, the page's reset, then the four bars
 * on one line each with the color of their channel, like the reader's color filter (preview "AniTenshi – Pannelli
 * del player", 2 December 2026). The fourth bar is called «Opacità» (it was «Trasparenza», but 255 is solid).
 */
@Composable
fun SubtitleSettingsColorsCard(
    mpv: MPV,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val preferences = remember { context.appGraph.subtitlePreferences }
    var currentColorType by remember { mutableStateOf(SubColorType.Text) }
    var currentColor by remember { mutableIntStateOf(getCurrentMPVColor(mpv, currentColorType)) }
    val swatches = remember {
        mutableStateMapOf<SubColorType, Int>().apply {
            SubColorType.entries.forEach { put(it, getCurrentMPVColor(mpv, it)) }
        }
    }
    LaunchedEffect(currentColorType) {
        currentColor = getCurrentMPVColor(mpv, currentColorType)
    }
    val onColorChange: (Int) -> Unit = {
        currentColor = it
        swatches[currentColorType] = it
        currentColorType.preference(preferences).set(it)
        mpv.setPropertyString(currentColorType.property, it.toColorHexString())
    }

    ReaderSettingsCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SubColorType.entries.forEach { type ->
                    ReaderChoicePill(
                        text = stringResource(type.titleRes),
                        selected = currentColorType == type,
                        onClick = { currentColorType = type },
                        swatch = solidSwatch(Color(swatches[type] ?: 0)),
                    )
                }
            }
            PlayerSheetIconButton(
                icon = Icons.Outlined.RestartAlt,
                contentDescription = stringResource(MR.strings.action_reset),
                onClick = {
                    resetColors(mpv, preferences, currentColorType)
                    currentColor = getCurrentMPVColor(mpv, currentColorType)
                    swatches[currentColorType] = currentColor
                },
                iconTint = MaterialTheme.colorScheme.secondary,
                containerColor = Color.Transparent,
            )
        }
    }

    ReaderSettingsCard {
        val red = stringResource(AYMR.strings.player_sheets_sub_color_red)
        val green = stringResource(AYMR.strings.player_sheets_sub_color_green)
        val blue = stringResource(AYMR.strings.player_sheets_sub_color_blue)
        val opacity = stringResource(TLMR.strings.anitenshi_player_subtitles_color_opacity)
        ReaderCompactSliderRow(
            value = currentColor.red,
            valueRange = 0..255,
            onChange = { onColorChange(currentColor.copyAsArgb(red = it)) },
            contentDescription = red,
            leading = { ReaderCompactSliderLabel(red) },
            color = ChannelRed,
        )
        ReaderCompactSliderRow(
            value = currentColor.green,
            valueRange = 0..255,
            onChange = { onColorChange(currentColor.copyAsArgb(green = it)) },
            contentDescription = green,
            leading = { ReaderCompactSliderLabel(green) },
            color = ChannelGreen,
        )
        ReaderCompactSliderRow(
            value = currentColor.blue,
            valueRange = 0..255,
            onChange = { onColorChange(currentColor.copyAsArgb(blue = it)) },
            contentDescription = blue,
            leading = { ReaderCompactSliderLabel(blue) },
            color = ChannelBlue,
        )
        ReaderCompactSliderRow(
            value = currentColor.alpha,
            valueRange = 0..255,
            onChange = { onColorChange(currentColor.copyAsArgb(alpha = it)) },
            contentDescription = opacity,
            leading = { ReaderCompactSliderLabel(opacity) },
        )
    }
}

fun Int.copyAsArgb(
    alpha: Int = this.alpha,
    red: Int = this.red,
    green: Int = this.green,
    blue: Int = this.blue,
) = (alpha shl 24) or (red shl 16) or (green shl 8) or blue

@OptIn(ExperimentalStdlibApi::class)
fun Int.toColorHexString() = "#" + this.toHexString().uppercase()

enum class SubColorType(
    val titleRes: StringResource,
    val property: String,
    val preference: (SubtitlePreferences) -> Preference<Int>,
) {
    Text(
        AYMR.strings.player_sheets_subtitles_color_text,
        "sub-color",
        preference = SubtitlePreferences::textColorSubtitles,
    ),
    Border(
        AYMR.strings.player_sheets_subtitles_color_border,
        "sub-outline-color",
        preference = SubtitlePreferences::borderColorSubtitles,
    ),
    Background(
        AYMR.strings.player_sheets_subtitles_color_background,
        "sub-back-color",
        preference = SubtitlePreferences::backgroundColorSubtitles,
    ),
}

fun resetColors(mpv: MPV, preferences: SubtitlePreferences, type: SubColorType) {
    when (type) {
        SubColorType.Text -> {
            mpv.setPropertyString("sub-color", preferences.textColorSubtitles().deleteAndGet().toColorHexString())
        }

        SubColorType.Border -> {
            mpv.setPropertyString(
                "sub-outline-color",
                preferences.borderColorSubtitles().deleteAndGet().toColorHexString(),
            )
        }

        SubColorType.Background -> {
            mpv.setPropertyString(
                "sub-back-color",
                preferences.backgroundColorSubtitles().deleteAndGet().toColorHexString(),
            )
        }
    }
}

fun getCurrentMPVColor(mpv: MPV, colorType: SubColorType): Int {
    return mpv.getPropertyString(colorType.property)?.let {
        android.graphics.Color.parseColor(it.uppercase())
    }!!
}
