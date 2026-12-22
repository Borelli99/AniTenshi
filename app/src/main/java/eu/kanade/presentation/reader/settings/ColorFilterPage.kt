package eu.kanade.presentation.reader.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.BrightnessLow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import androidx.core.graphics.alpha
import androidx.core.graphics.blue
import androidx.core.graphics.green
import androidx.core.graphics.red
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.Companion.ColorFilterMode
import eu.kanade.tachiyomi.ui.reader.setting.ReaderSettingsViewModel
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.secondaryInk
import tachiyomi.presentation.core.util.collectAsState

// AniTenshi: the colors of the red, green and blue bars of the color filter
private val FilterRed = Color(0xFFE5484D)
private val FilterGreen = Color(0xFF3FB950)
private val FilterBlue = Color(0xFF4C8DFF)

// AniTenshi: the "Colors" page in the AniTenshi look: same settings as before, each bar on one line so more of the
// page stays in sight while the colors change.
@Composable
internal fun ColumnScope.ColorFilterPage(viewModel: ReaderSettingsViewModel) {
    val customBrightness by viewModel.preferences.customBrightness.collectAsState()
    ReaderSettingsCard {
        ReaderSwitchRow(stringResource(MR.strings.pref_custom_brightness), viewModel.preferences.customBrightness)

        // Sets the brightness of the screen. Range is [-75, 100].
        // From -75 to -1 a semi-transparent black view is shown at the top with the minimum brightness.
        // From 1 to 100 it sets that value as brightness.
        // 0 sets system brightness and hides the overlay.
        if (customBrightness) {
            val customBrightnessValue by viewModel.preferences.customBrightnessValue.collectAsState()
            ReaderCompactSliderRow(
                value = customBrightnessValue,
                valueRange = -75..100,
                onChange = { viewModel.preferences.customBrightnessValue.set(it) },
                contentDescription = stringResource(MR.strings.pref_custom_brightness),
                leading = {
                    Icon(
                        imageVector = Icons.Outlined.BrightnessLow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailing = {
                    Icon(
                        imageVector = Icons.Outlined.BrightnessHigh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondaryInk,
                    )
                },
                markAt = 0,
            )
        }
    }

    val colorFilter by viewModel.preferences.colorFilter.collectAsState()
    val colorFilterValue by viewModel.preferences.colorFilterValue.collectAsState()
    ReaderSettingsCard {
        ReaderSwitchRow(
            label = stringResource(MR.strings.pref_custom_color_filter),
            checked = colorFilter,
            onCheckedChange = { viewModel.preferences.colorFilter.set(it) },
            leading = if (colorFilter) {
                { FilterPreviewDot(colorFilterValue) }
            } else {
                null
            },
        )
        if (colorFilter) {
            val redLabel = stringResource(MR.strings.color_filter_r_value)
            ReaderCompactSliderRow(
                value = colorFilterValue.red,
                valueRange = 0..255,
                onChange = { newRValue ->
                    viewModel.preferences.colorFilterValue.getAndSet {
                        getColorValue(it, newRValue, RED_MASK, 16)
                    }
                },
                contentDescription = redLabel,
                leading = { ReaderCompactSliderLabel(redLabel) },
                color = FilterRed,
            )
            val greenLabel = stringResource(MR.strings.color_filter_g_value)
            ReaderCompactSliderRow(
                value = colorFilterValue.green,
                valueRange = 0..255,
                onChange = { newGValue ->
                    viewModel.preferences.colorFilterValue.getAndSet {
                        getColorValue(it, newGValue, GREEN_MASK, 8)
                    }
                },
                contentDescription = greenLabel,
                leading = { ReaderCompactSliderLabel(greenLabel) },
                color = FilterGreen,
            )
            val blueLabel = stringResource(MR.strings.color_filter_b_value)
            ReaderCompactSliderRow(
                value = colorFilterValue.blue,
                valueRange = 0..255,
                onChange = { newBValue ->
                    viewModel.preferences.colorFilterValue.getAndSet {
                        getColorValue(it, newBValue, BLUE_MASK, 0)
                    }
                },
                contentDescription = blueLabel,
                leading = { ReaderCompactSliderLabel(blueLabel) },
                color = FilterBlue,
            )
            // AniTenshi: "Strength" instead of "Alpha": how much of the color goes over the page
            val strengthLabel = stringResource(TLMR.strings.anitenshi_reader_settings_filter_strength)
            ReaderCompactSliderRow(
                value = colorFilterValue.alpha,
                valueRange = 0..255,
                onChange = { newAValue ->
                    viewModel.preferences.colorFilterValue.getAndSet {
                        getColorValue(it, newAValue, ALPHA_MASK, 24)
                    }
                },
                contentDescription = strengthLabel,
                leading = { ReaderCompactSliderLabel(strengthLabel) },
            )

            ReaderSettingsDivider()
            val colorFilterMode by viewModel.preferences.colorFilterMode.collectAsState()
            ReaderChoiceGroup(stringResource(MR.strings.pref_color_filter_mode)) {
                ColorFilterMode.forEachIndexed { index, it ->
                    ReaderChoicePill(
                        text = stringResource(it.first),
                        selected = colorFilterMode == index,
                        onClick = { viewModel.preferences.colorFilterMode.set(index) },
                    )
                }
            }
        }
    }

    ReaderSettingsCard {
        ReaderSwitchRow(stringResource(MR.strings.pref_grayscale), viewModel.preferences.grayscale)
        // AniTenshi: "Inverted colors" instead of the bare "Inverted"
        ReaderSwitchRow(
            stringResource(TLMR.strings.anitenshi_reader_settings_inverted_colors),
            viewModel.preferences.invertedColors,
        )
    }
}

/** The color the filter lays over a white page. */
@Composable
private fun FilterPreviewDot(colorFilterValue: Int) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .background(Color(colorFilterValue).compositeOver(Color.White), CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
    )
}

private fun getColorValue(currentColor: Int, color: Int, mask: Long, bitShift: Int): Int {
    return (color shl bitShift) or (currentColor and mask.inv().toInt())
}
private const val ALPHA_MASK: Long = 0xFF000000
private const val RED_MASK: Long = 0x00FF0000
private const val GREEN_MASK: Long = 0x0000FF00
private const val BLUE_MASK: Long = 0x000000FF
