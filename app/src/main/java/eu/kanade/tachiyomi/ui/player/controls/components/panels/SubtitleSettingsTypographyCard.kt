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

import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yubyf.truetypeparser.TTFFile
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.player.components.PlayerSheetTheme
import eu.kanade.presentation.reader.settings.ReaderChoiceGroup
import eu.kanade.presentation.reader.settings.ReaderChoicePill
import eu.kanade.presentation.reader.settings.ReaderSettingsCard
import eu.kanade.presentation.reader.settings.ReaderSettingsDivider
import eu.kanade.presentation.reader.settings.ReaderSliderRow
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.PlayerSheetIconButton
import eu.kanade.tachiyomi.ui.player.settings.SubtitleJustification
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import `is`.xyz.mpv.MPV
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import tachiyomi.core.common.preference.deleteAndGet
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The «Tipografia» page of the subtitle settings.
 *
 * AniTenshi: in cards as in the preview "AniTenshi – Pannelli del player" (2 December 2026): bold, italic and the
 * alignment as square buttons (gold = on) with the page's reset, the font and its size, the border style as pills
 * and its sizes. Fix: tapping the alignment in use again turns it off (the subtitles go back to automatic), where
 * before the button stayed on.
 */
@SuppressLint("MutableCollectionMutableState")
@Composable
fun SubtitleSettingsTypographyCard(
    mpv: MPV,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appGraph = remember(context) { context.appGraph }
    val preferences = remember { appGraph.subtitlePreferences }
    val storageManager = remember { appGraph.storageManager }

    val fontsDir = storageManager.getFontsDirectory()
    val fonts by remember { mutableStateOf(mutableListOf(preferences.subtitleFont().defaultValue())) }
    var fontsLoading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        if (fontsDir == null) {
            fontsLoading = false
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            fontsDir.listFiles()?.filter { file ->
                file.name?.lowercase()?.matches(FONT_EXTENSION_REGEX) == true
            }?.mapNotNull {
                runCatching { TTFFile.open(it.openInputStream()).families.values.first() }.getOrNull()
            }?.let {
                fonts.addAll(
                    it.distinct(),
                )
            }
            fontsLoading = false
        }
    }

    var isBold by remember { mutableStateOf(mpv.getPropertyBoolean("sub-bold") ?: false) }
    var isItalic by remember { mutableStateOf(mpv.getPropertyBoolean("sub-italic") ?: false) }
    var justify by remember {
        mutableStateOf(
            SubtitleJustification.entries.firstOrNull {
                it.value == mpv.getPropertyString("sub-justify")
            } ?: SubtitleJustification.Auto,
        )
    }
    var font by remember { mutableStateOf(mpv.getPropertyString("sub-font") ?: "") }
    var fontSize by remember {
        mutableStateOf(mpv.getPropertyInt("sub-font-size") ?: 55)
    }
    var borderStyle by remember {
        mutableStateOf(
            SubtitlesBorderStyle.entries.firstOrNull { it.value == mpv.getPropertyString("sub-border-style") }
                ?: SubtitlesBorderStyle.OutlineAndShadow,
        )
    }
    var borderSize by remember {
        mutableStateOf(
            mpv.getPropertyInt("sub-outline-size") ?: 3,
        )
    }
    var shadowOffset by remember {
        mutableStateOf(
            mpv.getPropertyInt("sub-shadow-offset") ?: 0,
        )
    }

    ReaderSettingsCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SubtitleToggleSquare(
                checked = isBold,
                onCheckedChange = {
                    isBold = it
                    preferences.boldSubtitles().set(it)
                    mpv.setPropertyBoolean("sub-bold", it)
                },
            ) {
                Icon(Icons.Default.FormatBold, null)
            }
            SubtitleToggleSquare(
                checked = isItalic,
                onCheckedChange = {
                    isItalic = it
                    preferences.italicSubtitles().set(it)
                    mpv.setPropertyBoolean("sub-italic", it)
                },
            ) {
                Icon(Icons.Default.FormatItalic, null)
            }
            Box(
                modifier = Modifier
                    .size(width = 1.dp, height = 24.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            SubtitleJustification.entries.minus(SubtitleJustification.Auto).forEach { justification ->
                SubtitleToggleSquare(
                    checked = justify == justification,
                    onCheckedChange = { checked ->
                        mpv.setPropertyBoolean("sub-ass-justify", checked)
                        if (checked) {
                            justify = justification
                            preferences.subtitleJustification().set(justification)
                            mpv.setPropertyString("sub-justify", justification.value)
                        } else {
                            // AniTenshi: the button goes off too (before it stayed on while the subtitles went
                            // back to automatic)
                            justify = SubtitleJustification.Auto
                            preferences.subtitleJustification().set(SubtitleJustification.Auto)
                            mpv.setPropertyString("sub-justify", SubtitleJustification.Auto.value)
                        }
                    },
                ) {
                    Icon(justification.icon, null)
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            PlayerSheetIconButton(
                icon = Icons.Outlined.RestartAlt,
                contentDescription = stringResource(MR.strings.action_reset),
                onClick = {
                    resetTypography(mpv, preferences)
                    isBold = mpv.getPropertyBoolean("sub-bold") ?: false
                    isItalic = mpv.getPropertyBoolean("sub-italic") ?: false
                    justify =
                        SubtitleJustification.entries.firstOrNull { it.value == mpv.getPropertyString("sub-justify") }
                            ?: SubtitleJustification.Auto
                    font = mpv.getPropertyString("sub-font") ?: ""
                    fontSize = mpv.getPropertyInt("sub-font-size") ?: 55
                    borderStyle =
                        SubtitlesBorderStyle.entries.firstOrNull {
                            it.value == mpv.getPropertyString("sub-border-style")
                        }
                            ?: SubtitlesBorderStyle.OutlineAndShadow
                    borderSize = mpv.getPropertyInt("sub-outline-size") ?: 3
                    shadowOffset = mpv.getPropertyInt("sub-shadow-offset") ?: 0
                },
                iconTint = MaterialTheme.colorScheme.secondary,
                containerColor = Color.Transparent,
            )
        }
    }

    ReaderSettingsCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(AYMR.strings.player_sheets_sub_typography_font),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            SubtitleFontField(
                selected = font,
                fonts = fonts,
                loading = fontsLoading,
                onSelect = {
                    font = it
                    preferences.subtitleFont().set(it)
                    mpv.setPropertyString("sub-font", it)
                },
            )
        }
        ReaderSliderRow(
            label = stringResource(AYMR.strings.player_sheets_sub_typography_font_size),
            value = fontSize,
            valueRange = 1..100,
            onChange = {
                fontSize = it
                preferences.subtitleFontSize().set(it)
                mpv.setPropertyInt("sub-font-size", it)
            },
        )
    }

    ReaderSettingsCard {
        ReaderChoiceGroup(label = stringResource(AYMR.strings.player_sheets_sub_typography_border_style)) {
            SubtitlesBorderStyle.entries.forEach {
                ReaderChoicePill(
                    text = stringResource(it.titleRes),
                    selected = borderStyle == it,
                    onClick = {
                        borderStyle = it
                        preferences.borderStyleSubtitles().set(it)
                        mpv.setPropertyString("sub-border-style", it.value)
                    },
                )
            }
        }
        ReaderSettingsDivider()
        ReaderSliderRow(
            label = stringResource(AYMR.strings.player_sheets_sub_typography_border_size),
            value = borderSize,
            valueRange = 0..100,
            onChange = {
                borderSize = it
                preferences.subtitleBorderSize().set(it)
                mpv.setPropertyInt("sub-outline-size", it)
            },
        )
        ReaderSliderRow(
            label = stringResource(AYMR.strings.player_sheets_subtitles_shadow_offset),
            value = shadowOffset,
            valueRange = 0..100,
            onChange = {
                shadowOffset = it
                preferences.shadowOffsetSubtitles().set(it)
                mpv.setPropertyInt("sub-shadow-offset", it)
            },
        )
    }
}

/** A square button that is on (gold) or off, for bold, italic and the alignment. */
@Composable
private fun SubtitleToggleSquare(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = Modifier.size(40.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (checked) colors.secondary else colors.surfaceContainerHigh,
        contentColor = if (checked) colors.onSecondary else colors.onSurface,
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/** The chosen font in a rounded field; a tap opens the list (with the fonts added in the fonts folder). */
@Composable
private fun SubtitleFontField(
    selected: String,
    fonts: List<String>,
    loading: Boolean,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { expanded = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier.padding(start = 14.dp, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                }
                Text(
                    text = selected,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.Outlined.ArrowDropDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // The list is solid night blue, not see-through like the panel
        PlayerSheetTheme {
            // AniTenshi: the app's menu, in the AniTenshi look like every other
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                fonts.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(text = option) },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                        trailingIcon = {
                            if (option == selected) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

private val FONT_EXTENSION_REGEX = Regex(""".*\.[ot]tf${'$'}""")

fun resetTypography(mpv: MPV, preferences: SubtitlePreferences) {
    mpv.setPropertyBoolean("sub-bold", preferences.boldSubtitles().deleteAndGet())
    mpv.setPropertyBoolean("sub-italic", preferences.italicSubtitles().deleteAndGet())
    mpv.setPropertyString("sub-justify", preferences.subtitleJustification().deleteAndGet().value)
    mpv.setPropertyString("sub-font", preferences.subtitleFont().deleteAndGet())
    mpv.setPropertyInt("sub-font-size", preferences.subtitleFontSize().deleteAndGet())
    mpv.setPropertyInt("sub-outline-size", preferences.subtitleBorderSize().deleteAndGet())
    mpv.setPropertyInt("sub-shadow-offset", preferences.shadowOffsetSubtitles().deleteAndGet())
    mpv.setPropertyString("sub-border-style", preferences.borderStyleSubtitles().deleteAndGet().value)
}

enum class SubtitlesBorderStyle(
    val value: String,
    val titleRes: StringResource,
) {
    OutlineAndShadow("outline-and-shadow", AYMR.strings.player_sheets_subtitles_border_style_outline_and_shadow),
    OpaqueBox("opaque-box", AYMR.strings.player_sheets_subtitles_border_style_opaque_box),
    BackgroundBox("background-box", AYMR.strings.player_sheets_subtitles_border_style_background_box),
}
