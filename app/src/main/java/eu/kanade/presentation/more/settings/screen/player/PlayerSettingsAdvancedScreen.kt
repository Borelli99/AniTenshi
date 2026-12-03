package eu.kanade.presentation.more.settings.screen.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// AniTenshi: the page follows the "settings texts, round 3" preview: "mpv configuration" in place of "Advanced",
// since it only holds mpv's files, plainer texts and a line saying when mpv.conf and input.conf apply.
@Serializable
data object PlayerSettingsAdvancedScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = TLMR.strings.anitenshi_settings_player_mpv

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val advancedPlayerPreferences = remember { context.appGraph.advancedPlayerPreferences }
        val scope = rememberCoroutineScope()

        val enableUserFiles = advancedPlayerPreferences.mpvUserFiles()
        val mpvConf = advancedPlayerPreferences.mpvConf()
        val mpvInput = advancedPlayerPreferences.mpvInput()
        val mpvConfText by mpvConf.collectAsState()
        val mpvInputText by mpvInput.collectAsState()

        return listOf(
            Preference.PreferenceItem.SwitchPreference(
                preference = enableUserFiles,
                title = stringResource(TLMR.strings.anitenshi_settings_mpv_user_files),
                subtitle = stringResource(TLMR.strings.anitenshi_settings_mpv_user_files_summary),
            ),
            Preference.PreferenceItem.MPVConfPreference(
                preference = mpvConf,
                scope = scope,
                context = context,
                fileName = "mpv.conf",
                title = stringResource(TLMR.strings.anitenshi_settings_mpv_conf),
                subtitle = fileSubtitle(mpvConfText, stringResource(TLMR.strings.anitenshi_settings_mpv_conf_empty)),
            ),
            Preference.PreferenceItem.MPVConfPreference(
                preference = mpvInput,
                scope = scope,
                context = context,
                fileName = "input.conf",
                title = stringResource(TLMR.strings.anitenshi_settings_mpv_input),
                subtitle = fileSubtitle(mpvInputText, stringResource(TLMR.strings.anitenshi_settings_mpv_input_empty)),
            ),
            Preference.PreferenceItem.InfoPreference(
                title = stringResource(TLMR.strings.anitenshi_settings_mpv_info),
            ),
        )
    }

    /**
     * AniTenshi: the first two lines of the file, as before, or what the file is for while it is empty. Worked out
     * here from the value the page follows, in place of the preference's default subtitle.
     */
    private fun fileSubtitle(text: String, empty: String): String {
        if (text.isBlank()) return empty
        val lines = text.lines()
        return lines.take(2).joinToString(separator = "\n", postfix = if (lines.size > 2) "\n..." else "")
    }
}
