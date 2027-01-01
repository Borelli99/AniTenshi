package eu.kanade.presentation.more.settings.screen

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.track.model.AutoTrackState
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.tachiyomi.data.airing.AnimeReleaseCheckJob
import eu.kanade.tachiyomi.data.track.EnhancedAnimeTracker
import eu.kanade.tachiyomi.data.track.EnhancedMangaTracker
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.anilist.AnilistApi
import eu.kanade.tachiyomi.data.track.bangumi.BangumiApi
import eu.kanade.tachiyomi.data.track.comick.ComickApi
import eu.kanade.tachiyomi.data.track.hikka.HikkaApi
import eu.kanade.tachiyomi.data.track.mangabaka.MangaBakaApi
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeListApi
import eu.kanade.tachiyomi.data.track.shikimori.ShikimoriApi
import eu.kanade.tachiyomi.data.track.simkl.SimklApi
import eu.kanade.tachiyomi.data.track.trakt.TraktApi
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.Help
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Visibility
import mihon.icons.materialsymbols.rounded.VisibilityOff
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.presentation.core.util.rememberTelevisionTextField

@Serializable
data object SettingsTrackingScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_tracking

    @Composable
    override fun RowScope.AppBarAction() {
        val uriHandler = LocalUriHandler.current
        IconButton(onClick = { uriHandler.openUri("https://aniyomi.org/help/guides/tracking/") }) {
            Icon(
                imageVector = MaterialSymbols.AutoMirroredRounded.Help,
                // AniTenshi: «Guida al tracciamento» in Italian too
                contentDescription = stringResource(TLMR.strings.anitenshi_tracking_guide),
            )
        }
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val trackPreferences = remember { context.appGraph.trackPreferences }
        // AniTenshi: "For how long" only matters while the sources are checked after an episode airs
        val releaseCheck by trackPreferences.anitenshiReleaseCheck.collectAsState()
        // AniTenshi: "Seasons: stop at the one in progress" only matters while enhanced sync is on
        val syncEnhancedTrackers by remember { trackPreferences.syncEnhancedTrackers() }.collectAsState()
        val trackerManager = remember { context.appGraph.trackerManager }
        val anitenshiTrackers = remember {
            listOf(trackerManager.myAnimeList, trackerManager.aniList, trackerManager.kitsu, trackerManager.mangaUpdates)
        }
        val mangaSourceManager = remember { context.appGraph.mangaSourceManager }
        val animeSourceManager = remember { context.appGraph.animeSourceManager }

        var dialog by remember { mutableStateOf<Any?>(null) }
        dialog?.run {
            when (this) {
                is LoginDialog -> {
                    TrackingLoginDialog(
                        tracker = tracker,
                        uNameStringRes = uNameStringRes,
                        onDismissRequest = { dialog = null },
                    )
                }

                is ApiKeyDialog -> {
                    TrackingApiKeyDialog(
                        tracker = tracker,
                        onDismissRequest = { dialog = null },
                    )
                }

                is LogoutDialog -> {
                    TrackingLogoutDialog(
                        tracker = tracker,
                        onDismissRequest = { dialog = null },
                    )
                }
            }
        }

        val installedMangaSources by produceState(initialValue = emptyList()) {
            value =
                mangaSourceManager.getCatalogueSources()
        }
        val enhancedMangaTrackers = trackerManager.trackers
            .filter { it is EnhancedMangaTracker }
            .partition { service ->
                val acceptedMangaSources = (service as EnhancedMangaTracker).getAcceptedSources()
                installedMangaSources.any { it::class.qualifiedName in acceptedMangaSources }
            }
        val enhancedAnimeTrackers = trackerManager.trackers
            .filter { it is EnhancedAnimeTracker }
            .partition { service ->
                val acceptedAnimeSources = (service as EnhancedAnimeTracker).getAcceptedSources()
                animeSourceManager.getAll().any { it::class.qualifiedName in acceptedAnimeSources }
            }

        // AniTenshi: plainer words for the enhanced trackers' note
        var enhancedTrackerInfo = stringResource(TLMR.strings.anitenshi_tracking_enhanced_info)
        if (enhancedMangaTrackers.second.isNotEmpty() || enhancedAnimeTrackers.second.isNotEmpty()) {
            val missingSourcesInfo = stringResource(
                TLMR.strings.anitenshi_tracking_enhanced_missing,
                (enhancedMangaTrackers.second + enhancedAnimeTrackers.second).joinToString { it.name },
            )
            enhancedTrackerInfo += "\n\n$missingSourcesInfo"
        }

        return listOf(
            // AniTenshi: the three automatic tracking settings say what they do (settings texts, round 6)
            Preference.PreferenceItem.SwitchPreference(
                preference = trackPreferences.autoUpdateTrack,
                title = stringResource(TLMR.strings.anitenshi_tracking_auto_update),
                subtitle = stringResource(TLMR.strings.anitenshi_tracking_auto_update_summary),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = trackPreferences.trackOnAddingToLibrary,
                // AniTenshi: adding an anime links AniList / MyAnimeList by itself, the menu is the fallback
                title = stringResource(TLMR.strings.anitenshi_pref_track_on_add),
                subtitle = stringResource(TLMR.strings.anitenshi_pref_track_on_add_summary),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = trackPreferences.autoUpdateTrackOnMarkRead,
                entries = AutoTrackState.entries
                    .associateWith { stringResource(it.titleRes) }
                    .toMap(),
                title = stringResource(TLMR.strings.anitenshi_tracking_update_on_mark),
            ),
            // AniTenshi: everything about episode dates and the next episode, in one place
            Preference.PreferenceGroup(
                title = stringResource(TLMR.strings.anitenshi_pref_group_dates),
                preferenceItems = listOf(
                    Preference.PreferenceItem.SwitchPreference(
                        preference = trackPreferences.anitenshiEpisodeAirDates,
                        title = stringResource(TLMR.strings.anitenshi_pref_air_dates),
                        subtitle = stringResource(TLMR.strings.anitenshi_pref_air_dates_summary),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = trackPreferences.anitenshiTitleSearch,
                        title = stringResource(TLMR.strings.anitenshi_pref_title_search),
                        subtitle = stringResource(TLMR.strings.anitenshi_pref_title_search_summary),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = trackPreferences.showNextEpisodeAiringTime,
                        title = stringResource(TLMR.strings.anitenshi_tracking_next_episode),
                        subtitle = stringResource(TLMR.strings.anitenshi_pref_next_episode_summary),
                    ),
                    // AniTenshi: the days guessed without an AniList date, also in the "Filter" menu of "Upcoming"
                    Preference.PreferenceItem.SwitchPreference(
                        preference = trackPreferences.anitenshiEstimatedDates,
                        title = stringResource(TLMR.strings.anitenshi_pref_estimated_dates),
                        subtitle = stringResource(TLMR.strings.anitenshi_pref_estimated_dates_summary),
                    ),
                    // AniTenshi: the check of the sources after an episode airs
                    Preference.PreferenceItem.SwitchPreference(
                        preference = trackPreferences.anitenshiReleaseCheck,
                        title = stringResource(TLMR.strings.anitenshi_pref_release_check),
                        subtitle = stringResource(TLMR.strings.anitenshi_pref_release_check_summary),
                        onValueChanged = {
                            trackPreferences.anitenshiReleaseCheck.set(it)
                            AnimeReleaseCheckJob.schedule(context)
                            true
                        },
                    ),
                    Preference.PreferenceItem.ListPreference(
                        preference = trackPreferences.anitenshiReleaseCheckHours,
                        entries = listOf(6, 12, 24).associateWith {
                            pluralStringResource(TLMR.plurals.anitenshi_pref_release_check_hours_value, it, it)
                        },
                        title = stringResource(TLMR.strings.anitenshi_pref_release_check_hours),
                        enabled = releaseCheck,
                    ),
                ),
            ),
            Preference.PreferenceGroup(
                // AniTenshi: «Tracker», not «Servizi di tracking»
                title = stringResource(TLMR.strings.anitenshi_tracking_group_trackers),
                preferenceItems = listOf(
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.mangaBaka,
                        login = { context.openInBrowser(MangaBakaApi.authUrl(), forceDefaultBrowser = true) },
                        logout = { dialog = LogoutDialog(trackerManager.mangaBaka) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.myAnimeList,
                        login = {
                            context.openInBrowser(
                                MyAnimeListApi.authUrl(),
                                forceDefaultBrowser = true,
                            )
                        },
                        logout = { dialog = LogoutDialog(trackerManager.myAnimeList) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.aniList,
                        login = {
                            context.openInBrowser(
                                AnilistApi.authUrl(),
                                forceDefaultBrowser = true,
                            )
                        },
                        logout = { dialog = LogoutDialog(trackerManager.aniList) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.kitsu,
                        login = { dialog = LoginDialog(trackerManager.kitsu, MR.strings.email) },
                        logout = { dialog = LogoutDialog(trackerManager.kitsu) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.mangaUpdates,
                        login = { dialog = LoginDialog(trackerManager.mangaUpdates, MR.strings.username) },
                        logout = { dialog = LogoutDialog(trackerManager.mangaUpdates) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.shikimori,
                        login = {
                            context.openInBrowser(
                                ShikimoriApi.authUrl(),
                                forceDefaultBrowser = true,
                            )
                        },
                        logout = { dialog = LogoutDialog(trackerManager.shikimori) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.simkl,
                        login = {
                            context.openInBrowser(
                                SimklApi.authUrl(),
                                forceDefaultBrowser = true,
                            )
                        },
                        logout = { dialog = LogoutDialog(trackerManager.simkl) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.tmdb,
                        login = {
                            val currentApiKey = trackPreferences.trackApiKey(trackerManager.tmdb).get()
                            if (currentApiKey.isBlank()) {
                                dialog = ApiKeyDialog(trackerManager.tmdb)
                            } else {
                                scope.launchIO {
                                    try {
                                        val url = trackerManager.tmdb.getAuthUrl()
                                        context.openInBrowser(url, forceDefaultBrowser = true)
                                    } catch (e: Exception) {
                                        withUIContext {
                                            // AniTenshi: the fallback was "TMDB auth error", in English only
                                            context.toast(
                                                e.message
                                                    ?: context.stringResource(
                                                        TLMR.strings.anitenshi_tracking_login_failed,
                                                    ),
                                            )
                                            dialog = ApiKeyDialog(trackerManager.tmdb)
                                        }
                                    }
                                }
                            }
                        },
                        logout = { dialog = LogoutDialog(trackerManager.tmdb) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.trakt,
                        login = {
                            context.openInBrowser(
                                TraktApi.authUrl(),
                                forceDefaultBrowser = true,
                            )
                        },
                        logout = { dialog = LogoutDialog(trackerManager.trakt) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.hikka,
                        login = { context.openInBrowser(HikkaApi.authUrl(), forceDefaultBrowser = true) },
                        logout = { dialog = LogoutDialog(trackerManager.hikka) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.comick,
                        login = { context.openInBrowser(ComickApi.authUrl(), forceDefaultBrowser = true) },
                        logout = { dialog = LogoutDialog(trackerManager.comick) },
                    ),
                    Preference.PreferenceItem.InfoPreference(stringResource(TLMR.strings.anitenshi_tracking_info)),
                )
                    // AniTenshi: only the services set up for AniTenshi, plus any you're already signed in to
                    .filter { item ->
                        item !is Preference.PreferenceItem.TrackerPreference ||
                            item.tracker.isLoggedIn ||
                            item.tracker in anitenshiTrackers
                    },
            ),
            Preference.PreferenceGroup(
                title = stringResource(TLMR.strings.anitenshi_tracking_group_enhanced),
                preferenceItems = (
                    enhancedMangaTrackers.first
                        .map { service ->
                            Preference.PreferenceItem.TrackerPreference(
                                tracker = service,
                                login = { (service as EnhancedMangaTracker).loginNoop() },
                                logout = service::logout,
                            )
                        } +
                        enhancedAnimeTrackers.first
                            .map { service ->
                                Preference.PreferenceItem.TrackerPreference(
                                    tracker = service,
                                    login = { (service as EnhancedAnimeTracker).loginNoop() },
                                    logout = service::logout,
                                )
                            } +
                        // AM -->
                        // AniTenshi: these two only work with enhanced trackers (AnimeViewModel.syncTrackers,
                        // enhancedOnly), so they sit here instead of at the top of the page
                        listOf(
                            Preference.PreferenceItem.SwitchPreference(
                                preference = trackPreferences.syncEnhancedTrackers(),
                                title = stringResource(TLMR.strings.anitenshi_tracking_enhanced_sync),
                                subtitle = stringResource(TLMR.strings.anitenshi_tracking_enhanced_sync_summary),
                            ),
                            // AniTenshi: it's only read when the switch above is on, so it's hidden when it's off
                            Preference.PreferenceItem.SwitchPreference(
                                preference = trackPreferences.smartTrackerSync(),
                                title = stringResource(TLMR.strings.anitenshi_tracking_smart_seasons),
                                subtitle = stringResource(TLMR.strings.anitenshi_tracking_smart_seasons_summary),
                                enabled = syncEnhancedTrackers,
                            ),
                        ) +
                        // <-- AM
                        listOf(Preference.PreferenceItem.InfoPreference(enhancedTrackerInfo))
                    ).toImmutableList(),
            ),
        )
    }

    @Composable
    private fun TrackingLoginDialog(
        tracker: Tracker,
        uNameStringRes: StringResource,
        onDismissRequest: () -> Unit,
    ) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()

        val username = rememberTextFieldState(tracker.getUsername())
        val password = rememberTextFieldState(tracker.getPassword())
        var processing by remember { mutableStateOf(false) }
        var inputError by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(MR.strings.login_title, tracker.name),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismissRequest) {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.Close,
                            contentDescription = stringResource(MR.strings.action_close),
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // On a TV the arrows move past the fields, OK writes in them
                    val usernameTelevision = rememberTelevisionTextField()
                    OutlinedTextField(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentType = ContentType.Username + ContentType.EmailAddress }
                            .then(usernameTelevision.modifier),
                        interactionSource = usernameTelevision.interactionSource,
                        state = username,
                        label = { Text(text = stringResource(uNameStringRes)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        isError = inputError && !processing,
                    )

                    var hidePassword by remember { mutableStateOf(true) }
                    val passwordTelevision = rememberTelevisionTextField()
                    OutlinedSecureTextField(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentType = ContentType.Password }
                            .then(passwordTelevision.modifier),
                        interactionSource = passwordTelevision.interactionSource,
                        state = password,
                        label = { Text(text = stringResource(MR.strings.password)) },
                        trailingIcon = {
                            IconButton(
                                onClick = { hidePassword = !hidePassword },
                                modifier = passwordTelevision.buttonModifier,
                            ) {
                                Icon(
                                    imageVector = if (hidePassword) {
                                        MaterialSymbols.Rounded.Visibility
                                    } else {
                                        MaterialSymbols.Rounded.VisibilityOff
                                    },
                                    contentDescription = stringResource(MR.strings.password),
                                )
                            }
                        },
                        textObfuscationMode = if (hidePassword) {
                            TextObfuscationMode.Hidden
                        } else {
                            TextObfuscationMode.Visible
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        isError = inputError && !processing,
                    )
                }
            },
            confirmButton = {
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !processing && username.text.isNotBlank() && password.text.isNotBlank(),
                    onClick = {
                        scope.launchIO {
                            processing = true
                            val result = checkLogin(
                                context = context,
                                tracker = tracker,
                                username = username.text.toString(),
                                password = password.text.toString(),
                            )
                            inputError = !result
                            if (result) onDismissRequest()
                            processing = false
                        }
                    },
                ) {
                    val id = if (processing) MR.strings.loading else MR.strings.login
                    Text(text = stringResource(id))
                }
            },
        )
    }

    private suspend fun checkLogin(
        context: Context,
        tracker: Tracker,
        username: String,
        password: String,
    ): Boolean {
        return try {
            tracker.login(username, password)
            withUIContext { context.toast(MR.strings.login_success) }
            true
        } catch (e: Throwable) {
            tracker.logout()
            // AniTenshi: an error without a message showed "null"
            withUIContext {
                context.toast(e.message ?: context.stringResource(TLMR.strings.anitenshi_tracking_login_failed))
            }
            false
        }
    }

    @Composable
    private fun TrackingLogoutDialog(
        tracker: Tracker,
        onDismissRequest: () -> Unit,
    ) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = {
                Text(
                    text = stringResource(MR.strings.logout_title, tracker.name),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall)) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = onDismissRequest,
                    ) {
                        Text(text = stringResource(MR.strings.action_cancel))
                    }
                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            tracker.logout()
                            onDismissRequest()
                            context.toast(MR.strings.logout_success)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(text = stringResource(MR.strings.logout))
                    }
                }
            },
        )
    }
}

@Composable
private fun TrackingApiKeyDialog(
    tracker: Tracker,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val trackPreferences = remember { context.appGraph.trackPreferences }
    val networkHelper = remember { context.appGraph.networkHelper }
    val scope = rememberCoroutineScope()

    val apiKey = rememberTextFieldState(trackPreferences.trackApiKey(tracker).get())
    var processing by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(TLMR.strings.pref_sync_api_key),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismissRequest) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Close,
                        contentDescription = stringResource(MR.strings.action_close),
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    state = apiKey,
                    label = { Text(text = stringResource(TLMR.strings.pref_sync_api_key)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
            }
        },
        confirmButton = {
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = !processing && apiKey.text.isNotBlank(),
                onClick = {
                    val keyText = apiKey.text.toString()
                    scope.launchIO {
                        processing = true
                        try {
                            // Validate API key by requesting /3/configuration
                            val url = "https://api.themoviedb.org/3/configuration?api_key=$keyText"
                            val req = okhttp3.Request.Builder().url(url).get().build()
                            val resp = networkHelper.client.newCall(req).execute()
                            val ok = try {
                                resp.use { r -> r.isSuccessful && r.body.string().contains("images") }
                            } catch (_: Exception) {
                                false
                            }

                            if (ok) {
                                trackPreferences.setApiKey(tracker, keyText)
                                withUIContext {
                                    onDismissRequest()
                                    context.toast(MR.strings.login_success)
                                }
                            } else {
                                withUIContext { context.toast(TLMR.strings.login_error) }
                            }
                        } catch (_: Exception) {
                            withUIContext { context.toast(TLMR.strings.login_error) }
                        } finally {
                            processing = false
                        }
                    }
                },
            ) {
                Text(text = if (processing) stringResource(MR.strings.loading) else stringResource(TLMR.strings.save))
            }
        },
        dismissButton = {
            if (trackPreferences.trackApiKey(tracker).get().isNotBlank()) {
                TextButton(
                    onClick = {
                        trackPreferences.trackApiKey(tracker).set("")
                        tracker.logout()
                        onDismissRequest()
                        context.toast(MR.strings.logout_success)
                    },
                ) {
                    Text(
                        text = stringResource(MR.strings.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}

private data class LoginDialog(
    val tracker: Tracker,
    val uNameStringRes: StringResource,
)

private data class LogoutDialog(
    val tracker: Tracker,
)

private data class ApiKeyDialog(
    val tracker: Tracker,
)
