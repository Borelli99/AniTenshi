package eu.kanade.presentation.more.settings.screen.player

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.tachiyomi.ui.player.AMNIS
import eu.kanade.tachiyomi.ui.player.JUST_PLAYER
import eu.kanade.tachiyomi.ui.player.MPV_KT
import eu.kanade.tachiyomi.ui.player.MPV_KT_PREVIEW
import eu.kanade.tachiyomi.ui.player.MPV_PLAYER
import eu.kanade.tachiyomi.ui.player.MPV_REMOTE
import eu.kanade.tachiyomi.ui.player.MX_PLAYER
import eu.kanade.tachiyomi.ui.player.MX_PLAYER_FREE
import eu.kanade.tachiyomi.ui.player.MX_PLAYER_PRO
import eu.kanade.tachiyomi.ui.player.NEXT_PLAYER
import eu.kanade.tachiyomi.ui.player.PlayerOrientation
import eu.kanade.tachiyomi.ui.player.VLC_PLAYER
import eu.kanade.tachiyomi.ui.player.WEB_VIDEO_CASTER
import eu.kanade.tachiyomi.ui.player.X_PLAYER
import eu.kanade.tachiyomi.ui.player.cache.VideoCacheProxy
import eu.kanade.tachiyomi.ui.player.loader.HosterCache
import eu.kanade.tachiyomi.ui.player.loader.HosterPriority
import eu.kanade.tachiyomi.ui.player.settings.GesturePreferences
import eu.kanade.tachiyomi.ui.player.settings.HOSTER_CACHE_DURATIONS
import eu.kanade.tachiyomi.ui.player.settings.HOSTER_LIST_CACHE_DURATIONS
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.hosterCacheDurationLabel
import eu.kanade.tachiyomi.util.LocalHttpServerHolder
import eu.kanade.tachiyomi.util.LocalHttpServerService
import eu.kanade.tachiyomi.util.formatBinarySize
import eu.kanade.tachiyomi.util.system.rememberHasGooglePlayServices
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.text.NumberFormat

// AniTenshi: the page follows the "settings texts, round 2" preview: plainer texts, "server" instead of
// "hoster", the settings grouped by what they are about and the ones used less often in "Advanced" at the end.
@Serializable
data object PlayerSettingsPlayerScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = AYMR.strings.pref_player_internal

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val appGraph = remember(context) { context.appGraph }
        val playerPreferences = remember { appGraph.playerPreferences }
        val gesturePreferences = remember { appGraph.gesturePreferences }
        val basePreferences = remember { appGraph.basePreferences }
        val deviceSupportsPip = basePreferences.deviceHasPip
        // AniTenshi: no Cast without Google Play services (Fire OS)
        val hasGooglePlayServices = rememberHasGooglePlayServices()
        val localHttpServerHolder = remember { appGraph.localHttpServerHolder }

        return listOfNotNull(
            Preference.PreferenceItem.ListPreference(
                preference = playerPreferences.progressPreference(),
                entries = persistentMapOf(
                    1.00F to stringResource(AYMR.strings.pref_progress_100),
                    0.95F to stringResource(AYMR.strings.pref_progress_95),
                    0.90F to stringResource(AYMR.strings.pref_progress_90),
                    0.85F to stringResource(AYMR.strings.pref_progress_85),
                    0.80F to stringResource(AYMR.strings.pref_progress_80),
                    0.75F to stringResource(AYMR.strings.pref_progress_75),
                    0.70F to stringResource(AYMR.strings.pref_progress_70),
                ),
                title = stringResource(TLMR.strings.anitenshi_settings_player_mark_seen),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = playerPreferences.preserveWatchingPosition(),
                title = stringResource(TLMR.strings.anitenshi_settings_player_resume_seen),
            ),
            if (hasGooglePlayServices) getCastGroup(playerPreferences = playerPreferences) else null,
            getControlsGroup(playerPreferences = playerPreferences),
            getServerGroup(playerPreferences = playerPreferences),
            getVideoCacheGroup(playerPreferences = playerPreferences),
            getDisplayGroup(playerPreferences = playerPreferences),
            getIntroSkipGroup(playerPreferences = playerPreferences, gesturePreferences = gesturePreferences),
            if (deviceSupportsPip) getPipGroup(playerPreferences = playerPreferences) else null,
            getExternalPlayerGroup(
                playerPreferences = playerPreferences,
                basePreferences = basePreferences,
            ),
            getAdvancedGroup(
                context = context,
                playerPreferences = playerPreferences,
                localHttpServerHolder = localHttpServerHolder,
            ),
        )
    }

    @Composable
    private fun getControlsGroup(playerPreferences: PlayerPreferences): Preference.PreferenceGroup {
        val allowGestures = playerPreferences.allowGestures()
        val showLoading = playerPreferences.showLoadingCircle()
        val showChapter = playerPreferences.showCurrentChapter()
        val rememberPlayerBrightness = playerPreferences.rememberPlayerBrightness()
        val rememberPlayerVolume = playerPreferences.rememberPlayerVolume()

        return Preference.PreferenceGroup(
            title = stringResource(AYMR.strings.pref_category_controls),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = allowGestures,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_gestures_in_panels),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_gestures_in_panels_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = showLoading,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_loading_circle),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = showChapter,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_chapter),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_chapter_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = rememberPlayerBrightness,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_remember_brightness),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_remember_brightness_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = rememberPlayerVolume,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_remember_volume),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_remember_volume_summary),
                ),
            ),
        )
    }

    @Composable
    private fun getServerGroup(playerPreferences: PlayerPreferences): Preference.PreferenceGroup {
        val showFailure = playerPreferences.showFailedHosters()
        val showEmpty = playerPreferences.showEmptyHosters()
        val switchOnFailure = playerPreferences.switchOnFailure()
        val priorityPref = playerPreferences.hosterPriority()
        val priority by priorityPref.collectAsState()
        val disabledPref = playerPreferences.disabledHosters()
        val disabled by disabledPref.collectAsState()
        // Hosters are named by each extension, so only the ones saved from the player are known.
        val savedHosters = remember(priority, disabled) {
            (HosterPriority.parseNames(priority) + HosterPriority.parseNames(disabled)).distinct()
        }
        val disabledHosters = remember(disabled) { HosterPriority.parseNames(disabled).toSet() }
        var showPriorityDialog by remember { mutableStateOf(false) }
        // AniTenshi: with nothing saved yet the two priority settings stay in sight, grayed out, saying where
        // the priority is set (before, they were hidden and the hint under them was never seen)
        val priorityReason = stringResource(TLMR.strings.anitenshi_player_server_priority_empty)

        if (showPriorityDialog) {
            HosterPriorityDialog(
                hosterNames = savedHosters,
                disabledNames = disabledHosters,
                onConfirm = { order, disabledNames ->
                    priorityPref.set(HosterPriority.joinNames(order))
                    disabledPref.set(HosterPriority.joinNames(disabledNames))
                    showPriorityDialog = false
                },
                onDismissRequest = { showPriorityDialog = false },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_player_servers_group),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = showFailure,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_show_failed_servers),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = showEmpty,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_show_empty_servers),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = playerPreferences.rememberLastVideo(),
                    title = stringResource(TLMR.strings.pref_remember_last_video),
                    subtitle = stringResource(TLMR.strings.pref_remember_last_video_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = switchOnFailure,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_switch_server),
                    subtitle = stringResource(AYMR.strings.pref_hosters_switch_on_error_summary),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_player_server_priority),
                    subtitle = hosterPrioritySummary(savedHosters, disabledHosters),
                    enabled = savedHosters.isNotEmpty(),
                    onClick = { showPriorityDialog = true },
                    disabledReason = priorityReason,
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_player_server_priority_reset),
                    enabled = savedHosters.isNotEmpty(),
                    onClick = {
                        priorityPref.set("")
                        disabledPref.set("")
                    },
                    disabledReason = priorityReason,
                ),
            ),
        )
    }

    @Composable
    private fun getVideoCacheGroup(playerPreferences: PlayerPreferences): Preference.PreferenceGroup {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val maxMegabytes = playerPreferences.videoCacheMaxMegabytes()
        var usedBytes by remember { mutableLongStateOf(0L) }
        LaunchedEffect(Unit) {
            usedBytes = withIOContext { VideoCacheProxy.sharedStore(context).sizeBytes() }
        }

        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.pref_video_cache),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = playerPreferences.preloadNextEpisode(),
                    title = stringResource(TLMR.strings.pref_preload_next_episode),
                    subtitle = stringResource(TLMR.strings.pref_preload_next_episode_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = playerPreferences.clearVideoCacheWhenDone(),
                    title = stringResource(TLMR.strings.pref_clear_video_cache_when_done),
                    subtitle = stringResource(TLMR.strings.pref_clear_video_cache_when_done_summary),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = maxMegabytes,
                    entries = VIDEO_CACHE_SIZES_MB
                        .associateWith { megabytes ->
                            if (megabytes == 0) {
                                context.stringResource(TLMR.strings.pref_video_cache_off)
                            } else {
                                formatBinarySize(megabytes * 1024L * 1024L)
                            }
                        }
                        .toImmutableMap(),
                    title = stringResource(TLMR.strings.pref_video_cache_size),
                    subtitle = stringResource(TLMR.strings.pref_video_cache_size_summary),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.pref_video_cache_clear),
                    subtitle = stringResource(
                        TLMR.strings.pref_video_cache_clear_summary,
                        formatBinarySize(usedBytes),
                    ),
                    onClick = {
                        scope.launchIO {
                            VideoCacheProxy.sharedStore(context).clear()
                            usedBytes = 0L
                        }
                        context.toast(TLMR.strings.pref_video_cache_cleared)
                    },
                ),
            ),
        )
    }

    // AniTenshi: null when nothing is saved yet: the setting then says why it can't be used (see getServerGroup)
    @Composable
    private fun hosterPrioritySummary(hosters: List<String>, disabled: Set<String>): String? {
        if (hosters.isEmpty()) return null
        val enabled = hosters.filterNot { it in disabled }.joinToString(", ")
        if (disabled.isEmpty()) return enabled
        return stringResource(AYMR.strings.pref_hosters_priority_summary, enabled, disabled.size)
    }

    @Composable
    private fun getDisplayGroup(playerPreferences: PlayerPreferences): Preference.PreferenceGroup {
        val fullScreen = playerPreferences.playerFullscreen()
        val hideControls = playerPreferences.hideControls()
        val showSystemBar = playerPreferences.showSystemStatusBar()
        val reduceMotion = playerPreferences.reduceMotion()
        val hideTime = playerPreferences.playerTimeToDisappear()

        val panelOpacityPref = playerPreferences.panelOpacity()
        val panelOpacity by panelOpacityPref.collectAsState()
        val numberFormat = remember { NumberFormat.getPercentInstance() }
        // AniTenshi: the time before the controls hide, in seconds ("0.5 s" ... "5 s") instead of milliseconds
        val secondsFormat = remember { NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 } }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_display),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = playerPreferences.defaultPlayerOrientationType(),
                    entries = PlayerOrientation.entries.associateWith {
                        stringResource(it.titleRes)
                    }.toPersistentMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_player_rotation),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = fullScreen,
                    title = stringResource(TLMR.strings.anitenshi_reader_camera_area),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_camera_area_summary),
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = hideControls,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_start_hidden),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = showSystemBar,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_status_bar),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_status_bar_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = reduceMotion,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_reduce_motion),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_reduce_motion_summary),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = hideTime,
                    entries = listOf(500, 1000, 1500, 2000, 2500, 3000, 3500, 4000, 4500, 5000).associateWith {
                        val seconds = secondsFormat.format(it / 1000.0)
                        stringResource(TLMR.strings.anitenshi_settings_player_seconds, seconds)
                    }.toPersistentMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_player_hide_after),
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = panelOpacity,
                    valueRange = 0..100,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_panel_opacity),
                    subtitle = numberFormat.format(panelOpacity / 100f),
                    summary = stringResource(TLMR.strings.anitenshi_settings_player_panel_opacity_summary),
                    onValueChanged = {
                        panelOpacityPref.set(it)
                        true
                    },
                ),
            ),
        )
    }

    @Composable
    private fun getIntroSkipGroup(
        playerPreferences: PlayerPreferences,
        gesturePreferences: GesturePreferences,
    ): Preference.PreferenceGroup {
        val enableSkipIntro = playerPreferences.enableSkipIntro()
        val isIntroSkipEnabled by enableSkipIntro.collectAsState()

        val enableAutoAniSkip = playerPreferences.autoSkipIntro()
        val enableNetflixAniSkip = playerPreferences.enableNetflixStyleIntroSkip()
        val isNetflixAniSkipEnabled by enableNetflixAniSkip.collectAsState()
        val waitingTimeAniSkip = playerPreferences.waitingTimeIntroSkip()

        // AniSkip
        val enableAniSkip = playerPreferences.aniSkipEnabled()
        val disableAniSkipChapters = playerPreferences.disableAniSkipOnChapters()
        val isAniSkipEnabled by enableAniSkip.collectAsState()

        // AniTenshi: the opening length moved here from the Gestures page
        val introLengthPref = gesturePreferences.defaultIntroLength()
        val defaultSkipIntroLength by introLengthPref.collectAsState()
        var showIntroLengthDialog by rememberSaveable { mutableStateOf(false) }
        if (showIntroLengthDialog) {
            PlayerSettingsGesturesScreen.SkipIntroLengthDialog(
                initialSkipIntroLength = defaultSkipIntroLength,
                onDismissRequest = { showIntroLengthDialog = false },
                onValueChanged = { skipIntroLength ->
                    introLengthPref.set(skipIntroLength)
                    showIntroLengthDialog = false
                },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_player_skip_group),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = enableSkipIntro,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_skip_openings),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_skip_openings_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = enableAutoAniSkip,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_auto_skip),
                    enabled = isIntroSkipEnabled,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = enableNetflixAniSkip,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_warn_skip),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_warn_skip_summary),
                    enabled = isIntroSkipEnabled,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = waitingTimeAniSkip,
                    entries = persistentMapOf(
                        5 to stringResource(AYMR.strings.pref_waiting_time_aniskip_5),
                        6 to stringResource(AYMR.strings.pref_waiting_time_aniskip_6),
                        7 to stringResource(AYMR.strings.pref_waiting_time_aniskip_7),
                        8 to stringResource(AYMR.strings.pref_waiting_time_aniskip_8),
                        9 to stringResource(AYMR.strings.pref_waiting_time_aniskip_9),
                        10 to stringResource(AYMR.strings.pref_waiting_time_aniskip_10),
                    ),
                    title = stringResource(TLMR.strings.anitenshi_settings_player_countdown),
                    // AniTenshi: the countdown only exists when the app warns before skipping
                    enabled = isIntroSkipEnabled && isNetflixAniSkipEnabled,
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_player_opening_length),
                    // AniTenshi: "85 s" with a space, as written in the app's language (it was "85s")
                    value = stringResource(MR.strings.seconds_short, defaultSkipIntroLength),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_opening_length_summary),
                    onClick = { showIntroLengthDialog = true },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = enableAniSkip,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_aniskip),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_aniskip_summary),
                    enabled = isIntroSkipEnabled,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = disableAniSkipChapters,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_aniskip_chapters),
                    enabled = isIntroSkipEnabled && isAniSkipEnabled,
                ),
                Preference.PreferenceItem.InfoPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_player_aniskip_info),
                    enabled = isIntroSkipEnabled,
                ),
            ),
        )
    }

    @Composable
    private fun getPipGroup(playerPreferences: PlayerPreferences): Preference.PreferenceGroup {
        val enablePip = playerPreferences.enablePip()
        val pipEpisodeToasts = playerPreferences.pipEpisodeToasts()
        val pipOnExit = playerPreferences.pipOnExit()
        val pipReplaceWithPrevious = playerPreferences.pipReplaceWithPrevious()

        val isPipEnabled by enablePip.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_player_pip_group),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = enablePip,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_pip),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_pip_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = pipEpisodeToasts,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_pip_toasts),
                    enabled = isPipEnabled,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = pipOnExit,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_pip_on_exit),
                    enabled = isPipEnabled,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = pipReplaceWithPrevious,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_pip_previous),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_pip_previous_summary),
                    enabled = isPipEnabled,
                ),
            ),
        )
    }

    // habilita o desabilita el uso de cast que habilitarlo o deshabilitarlo sea con switch
    @Composable
    private fun getCastGroup(playerPreferences: PlayerPreferences): Preference.PreferenceGroup {
        val enableCast = playerPreferences.enableCast()
        val castEnabled by enableCast.collectAsState()
        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_player_cast_group),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = enableCast,
                    title = stringResource(TLMR.strings.anitenshi_settings_player_cast),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_cast_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = playerPreferences.showCastBubble(),
                    title = stringResource(TLMR.strings.anitenshi_settings_player_cast_bubble),
                    subtitle = stringResource(TLMR.strings.pref_show_cast_bubble_summary),
                    enabled = castEnabled,
                ),
            ),
        )
    }

    @Composable
    private fun getExternalPlayerGroup(
        playerPreferences: PlayerPreferences,
        basePreferences: BasePreferences,
    ): Preference.PreferenceGroup {
        val alwaysUseExternalPlayer = playerPreferences.alwaysUseExternalPlayer()
        val externalPlayerPreference = playerPreferences.externalPlayerPreference()

        val pm = basePreferences.context.packageManager
        val installedPackages = pm.getInstalledPackages(0)
        val supportedPlayers = installedPackages.filter { it.packageName in externalPlayers }

        val packageNames = supportedPlayers.map { it.packageName }
        val packageNamesReadable = supportedPlayers
            .map { pm.getApplicationLabel(it.applicationInfo!!).toString() }

        val packageNamesMap: Map<String, String> =
            packageNames.zip(packageNamesReadable)
                .toMap()

        return Preference.PreferenceGroup(
            title = stringResource(AYMR.strings.pref_category_external_player),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = alwaysUseExternalPlayer,
                    title = stringResource(AYMR.strings.pref_always_use_external_player),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = externalPlayerPreference,
                    // AniTenshi: "None" was written in English
                    entries = (
                        mapOf("" to stringResource(TLMR.strings.anitenshi_settings_player_external_none)) +
                            packageNamesMap
                        ).toPersistentMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_player_external),
                ),
            ),
        )
    }

    // AniTenshi: the settings used less often, at the end: how long links are remembered, the player's memory,
    // the fast start and the prefetch of the video, the cast server's port
    @Composable
    private fun getAdvancedGroup(
        context: Context,
        playerPreferences: PlayerPreferences,
        localHttpServerHolder: LocalHttpServerHolder,
    ): Preference.PreferenceGroup {
        val scope = rememberCoroutineScope()
        var linkCacheBytes by remember { mutableLongStateOf(0L) }
        LaunchedEffect(Unit) {
            linkCacheBytes = withIOContext { HosterCache.shared(context).sizeBytes() }
        }
        val videoCacheEnabled = playerPreferences.videoCacheMaxMegabytes().collectAsState().value > 0

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_advanced),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = playerPreferences.hosterListCacheMinutes(),
                    entries = HOSTER_LIST_CACHE_DURATIONS
                        .associateWith { context.hosterCacheDurationLabel(it) }
                        .toImmutableMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_player_server_list_cache),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_server_list_cache_summary),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = playerPreferences.hosterCacheMinutes(),
                    entries = HOSTER_CACHE_DURATIONS
                        .associateWith { context.hosterCacheDurationLabel(it) }
                        .toImmutableMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_player_link_cache),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_link_cache_summary),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(AYMR.strings.pref_hoster_cache_clear),
                    subtitle = stringResource(
                        TLMR.strings.pref_video_cache_clear_summary,
                        formatBinarySize(linkCacheBytes),
                    ),
                    onClick = {
                        scope.launchIO {
                            HosterCache.shared(context).clear()
                            withUIContext {
                                linkCacheBytes = 0L
                                context.toast(AYMR.strings.pref_hoster_cache_cleared)
                            }
                        }
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = playerPreferences.playerBufferMegabytes(),
                    entries = PLAYER_BUFFER_SIZES_MB
                        .associateWith { megabytes ->
                            if (megabytes == 0) {
                                context.stringResource(TLMR.strings.pref_player_buffer_auto)
                            } else {
                                formatBinarySize(megabytes * 1024L * 1024L)
                            }
                        }
                        .toImmutableMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_player_buffer),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_player_buffer_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = playerPreferences.fastVideoStart(),
                    title = stringResource(TLMR.strings.pref_fast_video_start),
                    subtitle = stringResource(TLMR.strings.pref_fast_video_start_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = playerPreferences.retryFailedVideoParts(),
                    title = stringResource(TLMR.strings.pref_retry_failed_video_parts),
                    subtitle = stringResource(TLMR.strings.pref_retry_failed_video_parts_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = playerPreferences.prefetchVideoSegments(),
                    title = stringResource(TLMR.strings.pref_prefetch_video_segments),
                    subtitle = stringResource(TLMR.strings.pref_prefetch_video_segments_summary),
                    enabled = videoCacheEnabled,
                    // AniTenshi: the cache size is set in another group, so say why this can't be used now
                    disabledReason = stringResource(TLMR.strings.anitenshi_settings_player_prefetch_reason),
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = localHttpServerHolder.port(),
                    title = stringResource(TLMR.strings.anitenshi_settings_player_cast_port),
                    onValueChanged = {
                        try {
                            Integer.parseInt(it)
                            LocalHttpServerService.stop(context)
                            true
                        } catch (e: Exception) {
                            false
                        }
                    },
                ),
            ),
        )
    }
}

val externalPlayers = listOf(
    MPV_PLAYER,
    MX_PLAYER,
    MX_PLAYER_FREE,
    MX_PLAYER_PRO,
    VLC_PLAYER,
    MPV_KT,
    MPV_KT_PREVIEW,
    MPV_REMOTE,
    JUST_PLAYER,
    NEXT_PLAYER,
    X_PLAYER,
    WEB_VIDEO_CASTER,
    AMNIS,
)

private val VIDEO_CACHE_SIZES_MB = listOf(0, 256, 512, 1024, 2048, 4096)
private val PLAYER_BUFFER_SIZES_MB = listOf(0, 32, 64, 128, 256)
