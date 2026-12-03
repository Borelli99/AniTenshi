package eu.kanade.presentation.more.settings.screen.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.tachiyomi.ui.player.Debanding
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource

// AniTenshi: the page follows the "settings texts, round 3" preview: "Video decoding" in place of "Decoder",
// plainer texts with a line under each setting, and gpu-next and YUV420P, used less often, in "Advanced" at the end.
@Serializable
data object PlayerSettingsDecoderScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = TLMR.strings.anitenshi_settings_player_decoder

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val decoderPreferences = remember { context.appGraph.decoderPreferences }

        val tryHw = decoderPreferences.tryHWDecoding()
        val useGpuNext = decoderPreferences.gpuNext()
        val debanding = decoderPreferences.videoDebanding()
        val yuv420p = decoderPreferences.useYUV420P()

        return listOf(
            // AniTenshi: the same title as in the player's More panel, where it changes only the video playing
            Preference.PreferenceItem.SwitchPreference(
                preference = tryHw,
                title = stringResource(TLMR.strings.anitenshi_player_sheets_hwdec),
                subtitle = stringResource(TLMR.strings.anitenshi_settings_decoder_hwdec_summary),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = debanding,
                // AniTenshi: the names were written in English in the code ("None", "CPU", "GPU")
                entries = Debanding.entries.associateWith {
                    when (it) {
                        Debanding.None -> stringResource(MR.strings.off)
                        Debanding.CPU -> stringResource(TLMR.strings.anitenshi_settings_decoder_debanding_cpu)
                        Debanding.GPU -> stringResource(TLMR.strings.anitenshi_settings_decoder_debanding_gpu)
                    }
                }.toImmutableMap(),
                title = stringResource(TLMR.strings.anitenshi_settings_decoder_debanding),
                subtitleProvider = { value, entries ->
                    "${entries[value]}\n${stringResource(TLMR.strings.anitenshi_settings_decoder_debanding_summary)}"
                },
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_category_advanced),
                preferenceItems = listOf(
                    Preference.PreferenceItem.SwitchPreference(
                        preference = useGpuNext,
                        title = stringResource(TLMR.strings.anitenshi_settings_decoder_gpu_next),
                        subtitle = stringResource(TLMR.strings.anitenshi_settings_decoder_gpu_next_summary),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = yuv420p,
                        title = stringResource(TLMR.strings.anitenshi_settings_decoder_yuv420p),
                        subtitle = stringResource(TLMR.strings.anitenshi_settings_decoder_yuv420p_summary),
                    ),
                ),
            ),
        )
    }
}
