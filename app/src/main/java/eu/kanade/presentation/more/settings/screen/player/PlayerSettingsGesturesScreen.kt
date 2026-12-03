package eu.kanade.presentation.more.settings.screen.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.tachiyomi.ui.player.SingleActionGesture
import eu.kanade.tachiyomi.ui.player.settings.GesturePreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.WheelTextPicker
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// AniTenshi: the page follows the "settings texts, round 2" preview: plainer texts, "Skip by" with the double tap
// it belongs to, the opening length moved to the Player page and the settings used less often in "Advanced".
@Serializable
data object PlayerSettingsGesturesScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = AYMR.strings.pref_player_gestures

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = androidx.compose.ui.platform.LocalContext.current
        val gesturePreferences = remember { context.appGraph.gesturePreferences }
        val playerPreferences = remember { context.appGraph.playerPreferences }

        return listOf(
            getSlidersGroup(gesturePreferences = gesturePreferences),
            getSeekingGroup(gesturePreferences = gesturePreferences),
            getDoubleTapGroup(gesturePreferences = gesturePreferences, playerPreferences = playerPreferences),
            getAdvancedGroup(gesturePreferences = gesturePreferences),
        )
    }

    @Composable
    private fun getSlidersGroup(gesturePreferences: GesturePreferences): Preference.PreferenceGroup {
        val enableVolumeBrightnessGestures = gesturePreferences.gestureVolumeBrightness()
        val isVolumeBrightnessEnabled by enableVolumeBrightnessGestures.collectAsState()
        val swapVol = gesturePreferences.swapVolumeBrightness()

        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_gestures_volume_group),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = enableVolumeBrightnessGestures,
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_volume),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_gestures_volume_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = swapVol,
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_swap),
                    // AniTenshi: there is nothing to swap without the gesture
                    enabled = isVolumeBrightnessEnabled,
                ),
            ),
        )
    }

    @Composable
    private fun getSeekingGroup(gesturePreferences: GesturePreferences): Preference.PreferenceGroup {
        val enableHorizontalSeekGesture = gesturePreferences.gestureHorizontalSeek()
        val showSeekbar = gesturePreferences.showSeekBar()

        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_gestures_seek_group),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = enableHorizontalSeekGesture,
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_seek),
                    subtitle = stringResource(AYMR.strings.enable_horizontal_seek_gesture_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = showSeekbar,
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_seekbar),
                ),
            ),
        )
    }

    @Composable
    private fun getDoubleTapGroup(
        gesturePreferences: GesturePreferences,
        playerPreferences: PlayerPreferences,
    ): Preference.PreferenceGroup {
        val leftDoubleTap = gesturePreferences.leftDoubleTapGesture()
        val centerDoubleTap = gesturePreferences.centerDoubleTapGesture()
        val rightDoubleTap = gesturePreferences.rightDoubleTapGesture()
        val skipLengthPreference = gesturePreferences.skipLengthPreference()
        val showDoubleTapOvals = playerPreferences.showDoubleTapOvals()
        val showSeekIcon = playerPreferences.showSeekIcon()
        val showSeekTimeWhileSeeking = playerPreferences.showSeekTimeWhileSeeking()

        return Preference.PreferenceGroup(
            title = stringResource(AYMR.strings.pref_category_double_tap),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = leftDoubleTap,
                    entries = listOf(
                        SingleActionGesture.None,
                        SingleActionGesture.Seek,
                        SingleActionGesture.PlayPause,
                        SingleActionGesture.Switch,
                        SingleActionGesture.Custom,
                    ).associateWith { stringResource(it.stringRes) }.toPersistentMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_left),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = centerDoubleTap,
                    entries = listOf(
                        SingleActionGesture.None,
                        SingleActionGesture.PlayPause,
                        SingleActionGesture.Custom,
                    ).associateWith { stringResource(it.stringRes) }.toPersistentMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_center),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = rightDoubleTap,
                    entries = listOf(
                        SingleActionGesture.None,
                        SingleActionGesture.Seek,
                        SingleActionGesture.PlayPause,
                        SingleActionGesture.Switch,
                        SingleActionGesture.Custom,
                    ).associateWith { stringResource(it.stringRes) }.toPersistentMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_right),
                ),
                // AniTenshi: moved here from "Seeking", with the double tap that uses it
                Preference.PreferenceItem.ListPreference(
                    preference = skipLengthPreference,
                    entries = persistentMapOf(
                        30 to stringResource(MR.strings.seconds_short, 30),
                        20 to stringResource(MR.strings.seconds_short, 20),
                        10 to stringResource(MR.strings.seconds_short, 10),
                        5 to stringResource(MR.strings.seconds_short, 5),
                        3 to stringResource(MR.strings.seconds_short, 3),
                        0 to stringResource(MR.strings.off),
                    ),
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_skip_by),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = showDoubleTapOvals,
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_ripple),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = showSeekIcon,
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_arrows),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = showSeekTimeWhileSeeking,
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_seconds),
                ),
                Preference.PreferenceItem.InfoPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_double_tap_info),
                ),
            ),
        )
    }

    // AniTenshi: the precise seeking and the buttons of headphones and remotes, used less often
    @Composable
    private fun getAdvancedGroup(gesturePreferences: GesturePreferences): Preference.PreferenceGroup {
        val playerSmoothSeek = gesturePreferences.playerSmoothSeek()
        val mediaPrevious = gesturePreferences.mediaPreviousGesture()
        val mediaPlayPause = gesturePreferences.mediaPlayPauseGesture()
        val mediaNext = gesturePreferences.mediaNextGesture()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_advanced),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = playerSmoothSeek,
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_precise),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_gestures_precise_summary),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = mediaPrevious,
                    entries = listOf(
                        SingleActionGesture.None,
                        SingleActionGesture.Seek,
                        SingleActionGesture.PlayPause,
                        SingleActionGesture.Switch,
                        SingleActionGesture.Custom,
                    ).associateWith { stringResource(it.stringRes) }.toPersistentMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_media_previous),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = mediaPlayPause,
                    entries = listOf(
                        SingleActionGesture.None,
                        SingleActionGesture.PlayPause,
                        SingleActionGesture.Custom,
                    ).associateWith { stringResource(it.stringRes) }.toPersistentMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_media_playpause),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = mediaNext,
                    entries = listOf(
                        SingleActionGesture.None,
                        SingleActionGesture.Seek,
                        SingleActionGesture.PlayPause,
                        SingleActionGesture.Switch,
                        SingleActionGesture.Custom,
                    ).associateWith { stringResource(it.stringRes) }.toPersistentMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_media_next),
                ),
                Preference.PreferenceItem.InfoPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_gestures_media_info),
                ),
            ),
        )
    }

    // AniTenshi: also opened from the Player page (Skipping openings) and from an anime's page
    @Composable
    fun SkipIntroLengthDialog(
        initialSkipIntroLength: Int,
        onDismissRequest: () -> Unit,
        onValueChanged: (skipIntroLength: Int) -> Unit,
    ) {
        val skipIntroLengthValue by rememberSaveable { mutableStateOf(initialSkipIntroLength) }
        var newLength = 0
        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = { Text(text = stringResource(TLMR.strings.anitenshi_player_opening_length)) },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    content = {
                        WheelTextPicker(
                            modifier = Modifier.align(Alignment.Center),
                            items = remember { 0..255 }.map {
                                stringResource(
                                    MR.strings.seconds_short,
                                    it,
                                )
                            }.toImmutableList(),
                            onSelectionChanged = {
                                newLength = it
                            },
                            startIndex = skipIntroLengthValue,
                        )
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = onDismissRequest) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            },
            confirmButton = {
                TextButton(onClick = { onValueChanged(newLength) }) {
                    Text(text = stringResource(MR.strings.action_ok))
                }
            },
        )
    }
}
