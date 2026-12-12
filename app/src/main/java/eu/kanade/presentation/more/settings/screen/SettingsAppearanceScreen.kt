package eu.kanade.presentation.more.settings.screen

import android.app.Activity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.core.app.ActivityCompat
import com.materialkolor.PaletteStyle
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.StartScreen
import eu.kanade.domain.ui.model.TabletUiMode
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.domain.ui.model.TimeFormat
import eu.kanade.domain.ui.model.setAppCompatDelegateThemeMode
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.widget.AppThemeModePreferenceWidget
import eu.kanade.presentation.more.settings.widget.AppThemePreferenceWidget
import eu.kanade.presentation.util.rememberIs24HourSystem
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.isTelevision
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import mihon.core.navigation.AppCustomThemeColorPickerRoute
import mihon.core.navigation.AppLanguageRoute
import mihon.core.navigation.LocalNavigator
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import kotlin.time.Clock

@Serializable
data object SettingsAppearanceScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_appearance

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val uiPreferences = remember { context.appGraph.uiPreferences }

        // AniTenshi: groups from the most used down (round 7 of the settings texts). The "Fork settings"
        // group is gone: its settings are in "Entry page", with the suggestions switch from Browse.
        return listOf(
            getThemeGroup(uiPreferences = uiPreferences),
            getEntryPageGroup(uiPreferences = uiPreferences),
            getLanguageGroup(uiPreferences = uiPreferences),
            getAdvancedGroup(uiPreferences = uiPreferences),
        )
    }

    @Composable
    @Suppress("SpreadOperator")
    private fun getThemeGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.current

        val themeModePref = uiPreferences.themeMode
        val themeMode by themeModePref.collectAsState()

        val appThemePref = uiPreferences.appTheme
        val appTheme by appThemePref.collectAsState()

        val amoledPref = uiPreferences.themeDarkAmoled
        val amoled by amoledPref.collectAsState()

        val customPreferenceItem = if (appTheme == AppTheme.CUSTOM) {
            listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_custom_color),
                    subtitle = stringResource(TLMR.strings.custom_color_description),
                    onClick = { navigator.push(AppCustomThemeColorPickerRoute) },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.customThemeStyle,
                    entries = paletteStyleEntries(),
                    title = stringResource(TLMR.strings.pref_custom_theme_style),
                    onValueChanged = {
                        (context as? Activity)?.let { ActivityCompat.recreate(it) }
                        true
                    },
                ),
            )
        } else {
            emptyList()
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_theme),
            preferenceItems = listOf(
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_app_theme),
                ) {
                    Column {
                        AppThemeModePreferenceWidget(
                            value = themeMode,
                            onItemClick = {
                                themeModePref.set(it)
                                setAppCompatDelegateThemeMode(it, context.isTelevision())
                            },
                        )

                        AppThemePreferenceWidget(
                            value = appTheme,
                            amoled = amoled,
                            onItemClick = { appThemePref.set(it) },
                        )
                    }
                },
                *customPreferenceItem.toTypedArray(),
                Preference.PreferenceItem.SwitchPreference(
                    preference = amoledPref,
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_pure_black),
                    enabled = themeMode != ThemeMode.LIGHT,
                    onValueChanged = {
                        (context as? Activity)?.let { ActivityCompat.recreate(it) }
                        true
                    },
                ),
            ),
        )
    }

    // KMK -->
    @Composable
    private fun paletteStyleEntries(): Map<PaletteStyle, String> {
        return mapOf(
            PaletteStyle.TonalSpot to stringResource(TLMR.strings.pref_theme_cover_based_style_tonalspot),
            PaletteStyle.Neutral to stringResource(TLMR.strings.pref_theme_cover_based_style_neutral),
            PaletteStyle.Vibrant to stringResource(TLMR.strings.pref_theme_cover_based_style_vibrant),
            PaletteStyle.Expressive to stringResource(TLMR.strings.pref_theme_cover_based_style_expressive),
            PaletteStyle.Rainbow to stringResource(TLMR.strings.pref_theme_cover_based_style_rainbow),
            PaletteStyle.FruitSalad to stringResource(TLMR.strings.pref_theme_cover_based_style_fruitsalad),
            PaletteStyle.Monochrome to stringResource(TLMR.strings.pref_theme_cover_based_style_monochrome),
            PaletteStyle.Fidelity to stringResource(TLMR.strings.pref_theme_cover_based_style_fidelity),
            PaletteStyle.Content to stringResource(TLMR.strings.pref_theme_cover_based_style_content),
        )
    }

    @Composable
    private fun getEntryPageGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val sourcePreferences = remember { context.appGraph.sourcePreferences }
        val relatedAnimes by sourcePreferences.relatedAnimes.collectAsState()
        val expandRelatedAnimes by uiPreferences.expandRelatedAnimes.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_appearance_entry_group),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.usePanoramaCoverMangaInfo,
                    title = stringResource(TLMR.strings.pref_panorama_cover),
                    subtitle = stringResource(TLMR.strings.pref_panorama_cover_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.topAlignCover,
                    title = stringResource(TLMR.strings.pref_top_align_cover),
                    subtitle = stringResource(TLMR.strings.pref_top_align_cover_summary),
                ),
                // Only the manga page shows images in the description (MangaInfoHeader).
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.imagesInDescription,
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_images_description),
                ),
                // The cast shows only on an anime's page, and only with a tracker logged in.
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.showCast,
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_show_cast),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_appearance_show_cast_summary),
                ),
                // The suggestions switch lives in SourcePreferences but sits here, with the settings that
                // depend on it: those are hidden while it is off.
                Preference.PreferenceItem.SwitchPreference(
                    preference = sourcePreferences.relatedAnimes,
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_suggestions),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_appearance_suggestions_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.expandRelatedAnimes,
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_suggestions_expanded),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_appearance_suggestions_expanded_summary),
                    enabled = relatedAnimes,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.relatedAnimesInOverflow,
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_suggestions_menu),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_appearance_suggestions_menu_summary),
                    enabled = relatedAnimes && !expandRelatedAnimes,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.showHomeOnRelatedAnimes,
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_suggestions_home),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_appearance_suggestions_home_summary),
                    enabled = relatedAnimes,
                ),
            ),
        )
    }

    @Composable
    private fun getLanguageGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        val navigator = LocalNavigator.current
        val locale = LocalLocale.current
        val is24HourSystem = rememberIs24HourSystem()

        val now = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).toJavaLocalDateTime() }

        val dateFormat by uiPreferences.dateFormat.collectAsState()
        val formattedDateNow = remember(dateFormat) {
            UiPreferences.dateFormat(dateFormat, locale.platformLocale).format(now)
        }

        // The language in use, as the language list names it; no language chosen = the phone's.
        val appLanguageTag = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag().orEmpty()
        val appLanguage = if (appLanguageTag.isEmpty()) {
            stringResource(TLMR.strings.anitenshi_settings_follow_system)
        } else {
            LocaleHelper.getLocalizedDisplayName(appLanguageTag)
        }

        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_appearance_language_group),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_app_language),
                    subtitle = appLanguage,
                    onClick = { navigator.push(AppLanguageRoute) },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.dateFormat,
                    entries = DateFormats
                        .associateWith {
                            val formattedDate = UiPreferences.dateFormat(it, locale.platformLocale).format(now)
                            "${it.ifEmpty { stringResource(MR.strings.label_default) }} ($formattedDate)"
                        },
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_date_format),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.timeFormat,
                    entries = TimeFormat.entries
                        .associateWith {
                            val formattedTime = UiPreferences.timeFormat(
                                it,
                                locale.platformLocale,
                                is24HourSystem,
                            ).format(now)
                            // The inherited names have no Italian translation.
                            val name = when (it) {
                                TimeFormat.FOLLOW_LANGUAGE ->
                                    stringResource(TLMR.strings.anitenshi_settings_appearance_time_follow_language)
                                TimeFormat.FOLLOW_SYSTEM ->
                                    stringResource(TLMR.strings.anitenshi_settings_follow_system)
                                TimeFormat.HOURS_24 ->
                                    stringResource(TLMR.strings.anitenshi_settings_appearance_time_24)
                                TimeFormat.HOURS_12 ->
                                    stringResource(TLMR.strings.anitenshi_settings_appearance_time_12)
                            }
                            "$name ($formattedTime)"
                        },
                    title = stringResource(MR.strings.pref_time_format),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.relativeTime,
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_relative_dates),
                    subtitle = stringResource(
                        MR.strings.pref_relative_format_summary,
                        stringResource(MR.strings.relative_time_today),
                        formattedDateNow,
                    ),
                ),
            ),
        )
    }

    @Composable
    private fun getAdvancedGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_advanced),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.startScreen,
                    entries = StartScreen.entries
                        .associateWith { stringResource(it.titleRes) }
                        .toMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_start_screen),
                    onValueChanged = {
                        context.toast(TLMR.strings.anitenshi_requires_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.tabletUiMode,
                    entries = TabletUiMode.entries
                        .associateWith {
                            when (it) {
                                TabletUiMode.AUTOMATIC ->
                                    stringResource(TLMR.strings.anitenshi_settings_appearance_tablet_auto)
                                TabletUiMode.ALWAYS -> stringResource(MR.strings.lock_always)
                                TabletUiMode.LANDSCAPE ->
                                    stringResource(TLMR.strings.anitenshi_settings_appearance_tablet_landscape)
                                TabletUiMode.NEVER -> stringResource(MR.strings.lock_never)
                            }
                        },
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_tablet),
                    onValueChanged = {
                        context.toast(TLMR.strings.anitenshi_requires_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.showEpisodeTimestamps,
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_episode_dates),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_appearance_episode_dates_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.showChapterTimestamps,
                    title = stringResource(TLMR.strings.anitenshi_settings_appearance_chapter_dates),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_appearance_chapter_dates_summary),
                ),
            ),
        )
    }
}

private val DateFormats = listOf(
    "", // Default
    "MM/dd/yy",
    "dd/MM/yy",
    "yyyy-MM-dd",
    "dd MMM yyyy",
    "MMM dd, yyyy",
)
