package eu.kanade.presentation.more.settings.screen.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.util.Locale
import java.util.MissingResourceException

// AniTenshi: the page follows the "settings texts, round 3" preview: plainer texts, a line saying where the subtitle
// style is changed, and the two word lists, used less often, in "Advanced" at the end.
@Serializable
data object PlayerSettingsSubtitleScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = AYMR.strings.pref_player_subtitle

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val subtitlePreferences = remember { context.appGraph.subtitlePreferences }

        val langPref = subtitlePreferences.preferredSubLanguages()
        val blackBars = subtitlePreferences.subtitleBlackBars()
        val languages by langPref.collectAsState()

        return listOf(
            Preference.PreferenceItem.EditTextInfoPreference(
                preference = langPref,
                dialogSubtitle = stringResource(TLMR.strings.anitenshi_settings_subtitle_lang_info),
                title = stringResource(AYMR.strings.pref_player_subtitle_lang),
                // AniTenshi: with no language the player goes by the phone's language: say so
                subtitle = if (languages.isBlank()) {
                    stringResource(TLMR.strings.anitenshi_player_no_language_phone)
                } else {
                    "%s"
                },
                validate = { pref ->
                    val langs = pref.split(",").filter(String::isNotEmpty).map(String::trim)
                    langs.forEach {
                        try {
                            val locale = Locale.forLanguageTag(it)
                            if (locale.isO3Language == locale.language &&
                                locale.language == locale.getDisplayName(Locale.ENGLISH)
                            ) {
                                throw MissingResourceException("", "", "")
                            }
                        } catch (_: MissingResourceException) {
                            return@EditTextInfoPreference false
                        }
                    }

                    true
                },
                errorMessage = { pref ->
                    val langs = pref.split(",").filter(String::isNotEmpty).map(String::trim)
                    langs.forEach {
                        try {
                            val locale = Locale.forLanguageTag(it)
                            if (locale.isO3Language == locale.language &&
                                locale.language == locale.getDisplayName(Locale.ENGLISH)
                            ) {
                                throw MissingResourceException("", "", "")
                            }
                        } catch (_: MissingResourceException) {
                            return@EditTextInfoPreference stringResource(
                                AYMR.strings.pref_player_subtitle_invalid_lang,
                                it,
                            )
                        }
                    }
                    ""
                },
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = blackBars,
                title = stringResource(TLMR.strings.anitenshi_settings_subtitle_black_bars),
                subtitle = stringResource(TLMR.strings.anitenshi_settings_subtitle_black_bars_summary),
            ),
            Preference.PreferenceItem.InfoPreference(
                title = stringResource(TLMR.strings.anitenshi_settings_subtitle_style_info),
            ),
            getAdvancedGroup(subtitlePreferences = subtitlePreferences),
        )
    }

    // AniTenshi: "Words to prefer" and "Words to avoid" in place of "Whitelist" and "Blacklist". The words to
    // avoid only keep the player from picking those subtitles by itself: they stay in the list (see TrackSelect).
    @Composable
    private fun getAdvancedGroup(subtitlePreferences: SubtitlePreferences): Preference.PreferenceGroup {
        val whitelist = subtitlePreferences.subtitleWhitelist()
        val blacklist = subtitlePreferences.subtitleBlacklist()
        val whitelistWords by whitelist.collectAsState()
        val blacklistWords by blacklist.collectAsState()
        val none = stringResource(MR.strings.none)

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_advanced),
            preferenceItems = listOf(
                Preference.PreferenceItem.EditTextInfoPreference(
                    preference = whitelist,
                    dialogSubtitle = stringResource(TLMR.strings.anitenshi_settings_subtitle_prefer_info),
                    title = stringResource(TLMR.strings.anitenshi_settings_subtitle_prefer),
                    subtitle = if (whitelistWords.isBlank()) none else "%s",
                ),
                Preference.PreferenceItem.EditTextInfoPreference(
                    preference = blacklist,
                    dialogSubtitle = stringResource(TLMR.strings.anitenshi_settings_subtitle_avoid_info),
                    title = stringResource(TLMR.strings.anitenshi_settings_subtitle_avoid),
                    subtitle = if (blacklistWords.isBlank()) none else "%s",
                ),
            ),
        )
    }
}
