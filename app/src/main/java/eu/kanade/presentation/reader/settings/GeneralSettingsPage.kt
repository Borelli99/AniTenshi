package eu.kanade.presentation.reader.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderSettingsViewModel
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// AniTenshi: each value comes with the dot of its color (gray is the reader's gray page background)
private val themes: List<Triple<StringResource, Int, Brush>> = listOf(
    Triple(MR.strings.black_background, 1, solidSwatch(Color.Black)),
    Triple(MR.strings.gray_background, 2, solidSwatch(Color(0xFF202125))),
    Triple(MR.strings.white_background, 0, solidSwatch(Color.White)),
    Triple(MR.strings.automatic_background, 3, halfSwatch(Color.Black, Color.White)),
)

private val flashColors: List<Triple<StringResource, ReaderPreferences.FlashColor, Brush>> = listOf(
    Triple(MR.strings.pref_flash_style_black, ReaderPreferences.FlashColor.BLACK, solidSwatch(Color.Black)),
    Triple(MR.strings.pref_flash_style_white, ReaderPreferences.FlashColor.WHITE, solidSwatch(Color.White)),
    Triple(
        TLMR.strings.anitenshi_reader_flash_white_black,
        ReaderPreferences.FlashColor.WHITE_BLACK,
        halfSwatch(Color.White, Color.Black),
    ),
)

// AniTenshi: the "General" page in the AniTenshi look; same settings as before, grouped in cards. Texts shared
// with Settings > Manga reader come from anitenshi_reader_* keys, so both say the same.
@Composable
internal fun ColumnScope.GeneralPage(viewModel: ReaderSettingsViewModel) {
    val readerTheme by viewModel.preferences.readerTheme.collectAsState()
    // AniTenshi: followed as state, so the cutout entry shows and hides as soon as fullscreen changes
    val fullscreen by viewModel.preferences.fullscreen.collectAsState()

    ReaderSettingsCard {
        ReaderChoiceGroup(stringResource(MR.strings.pref_reader_theme)) {
            themes.forEach { (labelRes, value, swatch) ->
                ReaderChoicePill(
                    text = stringResource(labelRes),
                    selected = readerTheme == value,
                    onClick = { viewModel.preferences.readerTheme.set(value) },
                    swatch = swatch,
                )
            }
        }
        ReaderSettingsDivider()
        ReaderSwitchRow(stringResource(TLMR.strings.anitenshi_reader_fullscreen), viewModel.preferences.fullscreen)
        if (viewModel.hasDisplayCutout && fullscreen) {
            ReaderSwitchRow(
                label = stringResource(TLMR.strings.anitenshi_reader_camera_area),
                pref = viewModel.preferences.drawUnderCutout,
                indented = true,
            )
        }
        ReaderSwitchRow(stringResource(MR.strings.pref_keep_screen_on), viewModel.preferences.keepScreenOn)
        ReaderSwitchRow(stringResource(MR.strings.pref_show_page_number), viewModel.preferences.showPageNumber)
    }

    ReaderSettingsCard {
        ReaderSwitchRow(stringResource(TLMR.strings.anitenshi_reader_long_tap), viewModel.preferences.readWithLongTap)
        ReaderSwitchRow(
            stringResource(TLMR.strings.anitenshi_reader_chapter_transition),
            viewModel.preferences.alwaysShowChapterTransition,
        )
    }

    ReaderSettingsCard {
        val verticalNavigatorModes by viewModel.preferences.verticalNavigator.collectAsState()
        ReaderChoiceGroup(stringResource(TLMR.strings.anitenshi_reader_side_bar)) {
            ReadingMode.entries.filter { it != ReadingMode.DEFAULT }.forEach { mode ->
                ReaderChoicePill(
                    text = stringResource(mode.stringRes),
                    selected = verticalNavigatorModes.contains(mode),
                    onClick = {
                        val newModes = if (verticalNavigatorModes.contains(mode)) {
                            verticalNavigatorModes - mode
                        } else {
                            verticalNavigatorModes + mode
                        }
                        viewModel.preferences.verticalNavigator.set(newModes)
                    },
                    multiple = true,
                )
            }
        }

        if (verticalNavigatorModes.isNotEmpty()) {
            val verticalNavigatorHeightPref = viewModel.preferences.verticalNavigatorHeight
            val verticalNavigatorHeight by verticalNavigatorHeightPref.collectAsState()

            ReaderSettingsDivider()
            ReaderSwitchRow(
                stringResource(TLMR.strings.anitenshi_reader_side_bar_left),
                viewModel.preferences.verticalNavigatorOnLeft,
            )
            ReaderSliderRow(
                label = stringResource(TLMR.strings.anitenshi_reader_side_bar_height),
                value = verticalNavigatorHeight,
                valueRange = 65..100,
                steps = 6,
                onChange = { verticalNavigatorHeightPref.set(it) },
            )
        }
    }

    ReaderSettingsCard {
        val flashPageState by viewModel.preferences.flashOnPageChange.collectAsState()
        ReaderSwitchRow(stringResource(MR.strings.pref_flash_page), viewModel.preferences.flashOnPageChange)
        if (flashPageState) {
            val flashMillisPref = viewModel.preferences.flashDurationMillis
            val flashMillis by flashMillisPref.collectAsState()
            val flashIntervalPref = viewModel.preferences.flashPageInterval
            val flashInterval by flashIntervalPref.collectAsState()
            val flashColorPref = viewModel.preferences.flashColor
            val flashColor by flashColorPref.collectAsState()

            ReaderSliderRow(
                label = stringResource(MR.strings.pref_flash_duration),
                value = flashMillis / ReaderPreferences.MILLI_CONVERSION,
                valueRange = 1..15,
                valueText = stringResource(MR.strings.pref_flash_duration_summary, flashMillis),
                onChange = { flashMillisPref.set(it * ReaderPreferences.MILLI_CONVERSION) },
            )
            ReaderSliderRow(
                label = stringResource(MR.strings.pref_flash_page_interval),
                value = flashInterval,
                valueRange = 1..10,
                valueText = pluralStringResource(MR.plurals.pref_pages, flashInterval, flashInterval),
                onChange = { flashIntervalPref.set(it) },
            )
            ReaderChoiceGroup(stringResource(MR.strings.pref_flash_with)) {
                flashColors.forEach { (labelRes, value, swatch) ->
                    ReaderChoicePill(
                        text = stringResource(labelRes),
                        selected = flashColor == value,
                        onClick = { flashColorPref.set(value) },
                        swatch = swatch,
                    )
                }
            }
        }
    }
}
