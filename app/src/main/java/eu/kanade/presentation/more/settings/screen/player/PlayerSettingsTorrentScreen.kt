package eu.kanade.presentation.more.settings.screen.player

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.net.toUri
import aniyomi.core.common.torrent.ProxyMode
import aniyomi.core.common.torrent.TorrentPreferences
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.tachiyomi.data.torrent.service.TorrentServerService
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// AniTenshi: the page follows the "settings texts, round 3" preview: plainer texts, the proxy in its own group and
// port and trackers, used less often, in "Advanced" at the end. With TorrServer off only the first setting shows.
@Serializable
data object PlayerSettingsTorrentScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = AYMR.strings.pref_player_torrents

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = androidx.compose.ui.platform.LocalContext.current
        var isDialogShown by rememberSaveable { mutableStateOf(false) }

        val torrentPreferences = remember { context.appGraph.torrentPreferences }

        val torrentEnablePref = torrentPreferences.torrServerEnable()
        val torrentEnable by torrentEnablePref.collectAsState()
        val shownNoticePref = torrentPreferences.torrServerShownNotice()
        val shownNotice by shownNoticePref.collectAsState()

        if (isDialogShown) {
            AlertDialog(
                onDismissRequest = { isDialogShown = false },
                title = { Text(stringResource(AYMR.strings.pref_player_torrents_notice)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)) {
                        Text(stringResource(AYMR.strings.pref_player_torrents_notice_text))
                        Text(stringResource(TLMR.strings.anitenshi_settings_torrent_notice_footer))
                    }
                },
                confirmButton = {
                    TextButton(onClick = { isDialogShown = false }) {
                        Text(text = stringResource(MR.strings.action_ok))
                    }
                },
            )
        }

        return listOf(
            Preference.PreferenceItem.SwitchPreference(
                preference = torrentEnablePref,
                title = stringResource(TLMR.strings.anitenshi_settings_torrent_enable),
                subtitle = stringResource(TLMR.strings.anitenshi_settings_torrent_enable_summary),
                onValueChanged = {
                    if (it && !shownNotice) {
                        isDialogShown = true
                        shownNoticePref.set(true)
                    }
                    if (!it) {
                        TorrentServerService.stop(context)
                    }
                    true
                },
            ),
            getProxyGroup(context = context, torrentPreferences = torrentPreferences, torrentEnable = torrentEnable),
            getAdvancedGroup(context = context, torrentPreferences = torrentPreferences, torrentEnable = torrentEnable),
        )
    }

    @Composable
    private fun getProxyGroup(
        context: Context,
        torrentPreferences: TorrentPreferences,
        torrentEnable: Boolean,
    ): Preference.PreferenceGroup {
        val proxyModePref = torrentPreferences.torrServerProxyMode()
        val proxyMode by proxyModePref.collectAsState()
        val proxyUrlPref = torrentPreferences.torrServerProxyUrl()

        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_torrent_proxy_group),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    preference = proxyModePref,
                    // AniTenshi: "Trackers only", "Other users only (peers)": "Tracker" and "Peers" had no Italian
                    entries = ProxyMode.entries.associateWith {
                        val titleRes = when (it) {
                            ProxyMode.None -> TLMR.strings.anitenshi_settings_torrent_proxy_none
                            ProxyMode.Tracker -> TLMR.strings.anitenshi_settings_torrent_proxy_tracker
                            ProxyMode.Peers -> TLMR.strings.anitenshi_settings_torrent_proxy_peers
                            ProxyMode.Full -> TLMR.strings.anitenshi_settings_torrent_proxy_full
                        }
                        stringResource(titleRes)
                    }.toPersistentMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_torrent_proxy_mode),
                    enabled = torrentEnable,
                    onValueChanged = {
                        if (it != proxyModePref.get()) restartServer(context)
                        true
                    },
                ),
                Preference.PreferenceItem.EditTextInfoPreference(
                    preference = proxyUrlPref,
                    title = stringResource(AYMR.strings.pref_player_torrents_proxy_url),
                    // AniTenshi: the inherited text had no Italian
                    dialogSubtitle = stringResource(TLMR.strings.anitenshi_settings_torrent_proxy_url_info),
                    validate = { pref ->
                        val uri = pref.toUri()

                        if (uri.scheme == null || uri.host == null) {
                            return@EditTextInfoPreference false
                        }

                        if (uri.scheme !in setOf("http", "https", "socks4", "socks4a", "socks5", "socks5h")) {
                            return@EditTextInfoPreference false
                        }

                        true
                    },
                    errorMessage = { pref ->
                        val uri = pref.toUri()

                        if (uri.scheme == null || uri.host == null) {
                            return@EditTextInfoPreference stringResource(
                                AYMR.strings.pref_player_torrents_proxy_url_invalid_uri,
                            )
                        }

                        if (uri.scheme !in setOf("http", "https", "socks4", "socks4a", "socks5", "socks5h")) {
                            return@EditTextInfoPreference stringResource(
                                AYMR.strings.pref_player_torrents_proxy_url_invalid_protocol,
                                uri.scheme!!,
                            )
                        }

                        ""
                    },
                    enabled = torrentEnable && proxyMode != ProxyMode.None,
                    onValueChanged = {
                        if (it != proxyUrlPref.get()) restartServer(context)
                        true
                    },
                ),
            ),
        )
    }

    @Composable
    private fun getAdvancedGroup(
        context: Context,
        torrentPreferences: TorrentPreferences,
        torrentEnable: Boolean,
    ): Preference.PreferenceGroup {
        val portPref = torrentPreferences.torrServerPort()
        val trackersPref = torrentPreferences.torrServerTrackers()
        val trackers by trackersPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_advanced),
            preferenceItems = listOf(
                Preference.PreferenceItem.EditTextInfoPreference(
                    preference = portPref,
                    dialogSubtitle = stringResource(AYMR.strings.pref_player_torrents_port_summary),
                    title = stringResource(AYMR.strings.pref_player_torrents_port),
                    validate = { pref ->
                        val port = pref.toIntOrNull()
                            ?: return@EditTextInfoPreference false

                        if (port !in 0..65535) {
                            return@EditTextInfoPreference false
                        }

                        true
                    },
                    errorMessage = { _ ->
                        stringResource(AYMR.strings.pref_player_torrents_port_error)
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    enabled = torrentEnable,
                    onValueChanged = {
                        if (it != portPref.get()) restartServer(context)
                        true
                    },
                ),
                Preference.PreferenceItem.MultiLineEditTextPreference(
                    preference = trackersPref,
                    title = stringResource(TLMR.strings.anitenshi_settings_torrent_trackers),
                    subtitle = remember(trackers) {
                        trackers.lines().take(2)
                            .joinToString(
                                separator = "\n",
                                postfix = if (trackers.lines().size > 2) "\n..." else "",
                            )
                    },
                    onValueChanged = {
                        restartServer(context)
                        true
                    },
                    enabled = torrentEnable,
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_torrent_trackers_reset),
                    // AniTenshi: follows the trackers as they change (it was remembered once, so it could stay
                    // after a reset or not show up after an edit)
                    enabled = torrentEnable && trackers != trackersPref.defaultValue(),
                    onClick = {
                        trackersPref.delete()
                        restartServer(context)
                    },
                ),
            ),
        )
    }

    /**
     * AniTenshi: TorrServer reads port, proxy and trackers only when it starts, so after a change it is stopped
     * (as the trackers already did): it starts again by itself, with the new settings, for the next torrent episode.
     */
    private fun restartServer(context: Context) {
        TorrentServerService.stop(context)
    }
}
