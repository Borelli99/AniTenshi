package eu.kanade.presentation.more.settings.screen.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.tachiyomi.ui.player.settings.AudioChannels
import eu.kanade.tachiyomi.ui.player.settings.DefaultAudioLanguage
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.util.Locale
import java.util.MissingResourceException

// AniTenshi: the page follows the "settings texts, round 3" preview: plainer texts, the volume boost as the highest
// volume ("Up to 130%"), and the audio channels, used less often, in "Advanced" at the end.
@Serializable
data object PlayerSettingsAudioScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = AYMR.strings.pref_player_audio

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val audioPreferences = remember { context.appGraph.audioPreferences }

        val defaultAudioLanguage = audioPreferences.defaultAudioLanguage()
        val prefLangs = audioPreferences.preferredAudioLanguages()
        val pitchCorrection = audioPreferences.enablePitchCorrection()
        val boostCapPref = audioPreferences.volumeBoostCap()
        val boostCap by boostCapPref.collectAsState()
        val languages by prefLangs.collectAsState()

        return listOf(
            Preference.PreferenceItem.ListPreference(
                preference = defaultAudioLanguage,
                entries = DefaultAudioLanguage.entries.associateWith {
                    when (it) {
                        DefaultAudioLanguage.Original -> stringResource(it.titleRes)
                        // AniTenshi: the name of the setting below, in place of "Preferred languages list"
                        DefaultAudioLanguage.PreferredLanguages -> stringResource(AYMR.strings.pref_player_audio_lang)
                    }
                }.toImmutableMap(),
                title = stringResource(TLMR.strings.anitenshi_settings_audio_lang),
                subtitleProvider = { value, entries ->
                    "${entries[value]}\n${stringResource(TLMR.strings.anitenshi_settings_audio_lang_summary)}"
                },
            ),
            Preference.PreferenceItem.EditTextInfoPreference(
                preference = prefLangs,
                dialogSubtitle = stringResource(TLMR.strings.anitenshi_settings_audio_lang_info),
                title = stringResource(AYMR.strings.pref_player_audio_lang),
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
            // AniTenshi: same texts as the switch in the player's Speed panel
            Preference.PreferenceItem.SwitchPreference(
                preference = pitchCorrection,
                title = stringResource(TLMR.strings.anitenshi_player_pitch_correction),
                subtitle = stringResource(TLMR.strings.anitenshi_player_pitch_correction_summary),
            ),
            Preference.PreferenceItem.SliderPreference(
                value = boostCap,
                valueRange = 0..200,
                title = stringResource(TLMR.strings.anitenshi_settings_audio_boost),
                // AniTenshi: the highest volume the player reaches (volume-max is 100 + the boost), not the boost
                subtitle = stringResource(TLMR.strings.anitenshi_settings_audio_boost_value, boostCap + 100),
                summary = stringResource(TLMR.strings.anitenshi_settings_audio_boost_summary),
                onValueChanged = {
                    boostCapPref.set(it)
                    true
                },
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_category_advanced),
                preferenceItems = listOf(
                    Preference.PreferenceItem.ListPreference(
                        preference = audioPreferences.audioChannels(),
                        // AniTenshi: the same names as in the player's More panel
                        entries = AudioChannels.entries.associateWith {
                            stringResource(it.titleRes)
                        }.toImmutableMap(),
                        title = stringResource(AYMR.strings.pref_player_audio_channels),
                        subtitleProvider = { value, entries ->
                            val summary = stringResource(TLMR.strings.anitenshi_settings_audio_channels_summary)
                            "${entries[value]}\n$summary"
                        },
                    ),
                ),
            ),
        )
    }
}
