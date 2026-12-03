package eu.kanade.presentation.reader.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import eu.kanade.domain.entries.manga.model.readerOrientation
import eu.kanade.domain.entries.manga.model.readingMode
import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderSettingsViewModel
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.ui.reader.viewer.webgpu.WebGpuViewerSettings
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.text.NumberFormat

// AniTenshi: the "Reading" page of the panel in the AniTenshi look; same settings as before, grouped in cards.
// Texts shared with Settings > Manga reader come from anitenshi_reader_* keys, so both say the same.
@Composable
internal fun ColumnScope.ReadingModePage(viewModel: ReaderSettingsViewModel) {
    val isWebGpu by viewModel.isWebGpu.collectAsState()
    if (isWebGpu) {
        WebGpuViewerSettings(viewModel)
        return
    }

    ReaderSettingsGroupTitle(stringResource(MR.strings.pref_category_for_this_series))
    ReaderSettingsCard {
        ReadingModeChoice(viewModel)
        ReaderSettingsDivider()
        OrientationChoice(viewModel)
    }

    val resolvedReadingMode by viewModel.readingMode.collectAsState()
    if (resolvedReadingMode.type is ReadingMode.ViewerType.Webtoon) {
        WebtoonViewerSettings(viewModel)
    } else {
        PagerViewerSettings(viewModel)
    }
}

/** The reading mode of the series open in the reader. Also used by the high quality reader's page. */
@Composable
internal fun ReadingModeChoice(viewModel: ReaderSettingsViewModel) {
    val manga by viewModel.mangaFlow.collectAsState()
    val readingMode = remember(manga) { ReadingMode.fromPreference(manga?.readingMode?.toInt()) }
    ReaderChoiceGroup(stringResource(MR.strings.pref_category_reading_mode)) {
        ReadingMode.entries.forEach {
            ReaderChoicePill(
                text = stringResource(it.stringRes),
                selected = it == readingMode,
                onClick = { viewModel.setReadingMode(it) },
            )
        }
    }
}

/** The rotation of the series open in the reader. Also used by the high quality reader's page. */
@Composable
internal fun OrientationChoice(viewModel: ReaderSettingsViewModel) {
    val manga by viewModel.mangaFlow.collectAsState()
    val orientation = remember(manga) { ReaderOrientation.fromPreference(manga?.readerOrientation?.toInt()) }
    ReaderChoiceGroup(stringResource(MR.strings.rotation_type)) {
        ReaderOrientation.entries.forEach {
            ReaderChoicePill(
                text = stringResource(it.stringRes),
                selected = it == orientation,
                onClick = { viewModel.setOrientation(it) },
            )
        }
    }
}

@Composable
private fun ColumnScope.PagerViewerSettings(viewModel: ReaderSettingsViewModel) {
    ReaderSettingsGroupTitle(stringResource(MR.strings.pager_viewer))

    ReaderSettingsCard {
        val navigationModePager by viewModel.preferences.navigationModePager.collectAsState()
        val pagerNavInverted by viewModel.preferences.pagerNavInverted.collectAsState()
        TapZonesItems(
            selected = navigationModePager,
            onSelect = viewModel.preferences.navigationModePager::set,
            invertMode = pagerNavInverted,
            onSelectInvertMode = viewModel.preferences.pagerNavInverted::set,
        )
    }

    ReaderSettingsCard {
        val imageScaleType by viewModel.preferences.imageScaleType.collectAsState()
        ReaderChoiceGroup(stringResource(TLMR.strings.anitenshi_reader_page_size)) {
            ReaderPreferences.ImageScaleType.forEachIndexed { index, it ->
                ReaderChoicePill(
                    text = stringResource(it),
                    selected = imageScaleType == index + 1,
                    onClick = { viewModel.preferences.imageScaleType.set(index + 1) },
                )
            }
        }
        ReaderSettingsDivider()
        ReaderSwitchRow(stringResource(TLMR.strings.anitenshi_reader_trim_borders), viewModel.preferences.cropBorders)
        ReaderSwitchRow(stringResource(MR.strings.pref_landscape_zoom), viewModel.preferences.landscapeZoom)
        ReaderSwitchRow(stringResource(MR.strings.pref_navigate_pan), viewModel.preferences.navigateToPan)
    }

    ReaderSettingsCard {
        val dualPageSplitPaged by viewModel.preferences.dualPageSplitPaged.collectAsState()
        ReaderSwitchRow(stringResource(MR.strings.pref_dual_page_split), viewModel.preferences.dualPageSplitPaged)
        if (dualPageSplitPaged) {
            ReaderSwitchRow(
                label = stringResource(TLMR.strings.anitenshi_reader_split_invert),
                pref = viewModel.preferences.dualPageInvertPaged,
                indented = true,
            )
        }
    }

    // AniTenshi: the settings used less often, in a card that opens with a tap (choice 2B of the preview)
    ReaderMoreOptionsCard(count = PAGER_MORE_OPTIONS) {
        val zoomStart by viewModel.preferences.zoomStart.collectAsState()
        ReaderChoiceGroup(stringResource(TLMR.strings.anitenshi_reader_zoom_start)) {
            ReaderPreferences.ZoomStart.forEachIndexed { index, it ->
                ReaderChoicePill(
                    text = stringResource(it),
                    selected = zoomStart == index + 1,
                    onClick = { viewModel.preferences.zoomStart.set(index + 1) },
                )
            }
        }
        ReaderSettingsDivider()

        // SY -->
        val pageLayout by viewModel.preferences.pageLayout.collectAsState()
        ReaderChoiceGroup(stringResource(TLMR.strings.anitenshi_reader_page_layout)) {
            ReaderPreferences.PageLayouts.forEachIndexed { index, text ->
                ReaderChoicePill(
                    text = stringResource(text),
                    selected = pageLayout == index,
                    onClick = { viewModel.preferences.pageLayout.set(index) },
                )
            }
        }
        ReaderSwitchRow(stringResource(TLMR.strings.anitenshi_reader_swap_double_pages), viewModel.preferences.invertDoublePages)
        ReaderSettingsDivider()

        val centerMarginType by viewModel.preferences.centerMarginType.collectAsState()
        ReaderChoiceGroup(stringResource(TLMR.strings.anitenshi_reader_center_margin)) {
            ReaderPreferences.CenterMarginTypes.forEachIndexed { index, text ->
                ReaderChoicePill(
                    text = stringResource(text),
                    selected = centerMarginType == index,
                    onClick = { viewModel.preferences.centerMarginType.set(index) },
                )
            }
        }
        // SY <--
        ReaderSettingsDivider()

        val dualPageRotateToFit by viewModel.preferences.dualPageRotateToFit.collectAsState()
        ReaderSwitchRow(stringResource(MR.strings.pref_page_rotate), viewModel.preferences.dualPageRotateToFit)
        if (dualPageRotateToFit) {
            ReaderSwitchRow(
                label = stringResource(TLMR.strings.anitenshi_reader_rotate_invert),
                pref = viewModel.preferences.dualPageRotateToFitInvert,
                indented = true,
            )
        }
        ReaderSettingsDivider()

        // AniTenshi: this used to change pageTransitionsPager, which no viewer reads; the readers animate the page
        // turn according to pageTransitions, the same setting as in Settings > Reader.
        ReaderSwitchRow(stringResource(MR.strings.pref_page_transitions), viewModel.preferences.pageTransitions)
    }
}

/** How many settings sit in the closed card of the paged reader. */
private const val PAGER_MORE_OPTIONS = 6

@Composable
private fun ColumnScope.WebtoonViewerSettings(viewModel: ReaderSettingsViewModel) {
    val numberFormat = remember { NumberFormat.getPercentInstance() }

    ReaderSettingsGroupTitle(stringResource(MR.strings.webtoon_viewer))

    ReaderSettingsCard {
        val navigationModeWebtoon by viewModel.preferences.navigationModeWebtoon.collectAsState()
        val webtoonNavInverted by viewModel.preferences.webtoonNavInverted.collectAsState()
        TapZonesItems(
            selected = navigationModeWebtoon,
            onSelect = viewModel.preferences.navigationModeWebtoon::set,
            invertMode = webtoonNavInverted,
            onSelectInvertMode = viewModel.preferences.webtoonNavInverted::set,
        )
    }

    ReaderSettingsCard {
        val webtoonSidePadding by viewModel.preferences.webtoonSidePadding.collectAsState()
        ReaderSliderRow(
            label = stringResource(TLMR.strings.anitenshi_reader_side_margins),
            value = webtoonSidePadding,
            valueRange = ReaderPreferences.let { it.WEBTOON_PADDING_MIN..it.WEBTOON_PADDING_MAX },
            valueText = numberFormat.format(webtoonSidePadding / 100f),
            onChange = { viewModel.preferences.webtoonSidePadding.set(it) },
        )
        ReaderSwitchRow(stringResource(TLMR.strings.anitenshi_reader_trim_borders), viewModel.preferences.cropBordersWebtoon)
        ReaderSwitchRow(
            stringResource(MR.strings.pref_double_tap_zoom),
            viewModel.preferences.webtoonDoubleTapZoomEnabled,
        )
        ReaderSwitchRow(
            stringResource(TLMR.strings.anitenshi_reader_no_zoom_out),
            viewModel.preferences.webtoonDisableZoomOut,
        )
    }

    ReaderSettingsCard {
        val dualPageSplitWebtoon by viewModel.preferences.dualPageSplitWebtoon.collectAsState()
        ReaderSwitchRow(stringResource(MR.strings.pref_dual_page_split), viewModel.preferences.dualPageSplitWebtoon)
        if (dualPageSplitWebtoon) {
            ReaderSwitchRow(
                label = stringResource(TLMR.strings.anitenshi_reader_split_invert),
                pref = viewModel.preferences.dualPageInvertWebtoon,
                indented = true,
            )
        }

        val dualPageRotateToFitWebtoon by viewModel.preferences.dualPageRotateToFitWebtoon.collectAsState()
        ReaderSwitchRow(stringResource(MR.strings.pref_page_rotate), viewModel.preferences.dualPageRotateToFitWebtoon)
        if (dualPageRotateToFitWebtoon) {
            ReaderSwitchRow(
                label = stringResource(TLMR.strings.anitenshi_reader_rotate_invert),
                pref = viewModel.preferences.dualPageRotateToFitInvertWebtoon,
                indented = true,
            )
        }
    }
}

/** Tap zones and their inversion, as pills. Meant to sit inside a [ReaderSettingsCard]. */
@Composable
internal fun TapZonesItems(
    selected: Int,
    onSelect: (Int) -> Unit,
    invertMode: ReaderPreferences.TappingInvertMode,
    onSelectInvertMode: (ReaderPreferences.TappingInvertMode) -> Unit,
) {
    ReaderChoiceGroup(stringResource(MR.strings.pref_viewer_nav)) {
        ReaderPreferences.TapZones.forEachIndexed { index, it ->
            ReaderChoicePill(
                text = stringResource(it),
                selected = selected == index,
                onClick = { onSelect(index) },
            )
        }
    }

    if (selected != 5) {
        ReaderSettingsDivider()
        ReaderChoiceGroup(stringResource(MR.strings.pref_read_with_tapping_inverted)) {
            ReaderPreferences.TappingInvertMode.entries.forEach {
                ReaderChoicePill(
                    text = stringResource(it.titleRes),
                    selected = it == invertMode,
                    onClick = { onSelectInvertMode(it) },
                )
            }
        }
    }
}
