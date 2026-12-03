package eu.kanade.presentation.more.settings.screen

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.net.toUri
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences.DataSaver
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.tachiyomi.data.library.anime.AnimeMetadataUpdateJob
import eu.kanade.tachiyomi.data.library.manga.MangaMetadataUpdateJob
import eu.kanade.tachiyomi.network.NetworkPreferences
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.PREF_DOH_360
import eu.kanade.tachiyomi.network.PREF_DOH_ADGUARD
import eu.kanade.tachiyomi.network.PREF_DOH_ALIDNS
import eu.kanade.tachiyomi.network.PREF_DOH_CLOUDFLARE
import eu.kanade.tachiyomi.network.PREF_DOH_CONTROLD
import eu.kanade.tachiyomi.network.PREF_DOH_CUSTOM
import eu.kanade.tachiyomi.network.PREF_DOH_DNSPOD
import eu.kanade.tachiyomi.network.PREF_DOH_GOOGLE
import eu.kanade.tachiyomi.network.PREF_DOH_LIBREDNS
import eu.kanade.tachiyomi.network.PREF_DOH_MULLVAD
import eu.kanade.tachiyomi.network.PREF_DOH_NJALLA
import eu.kanade.tachiyomi.network.PREF_DOH_QUAD101
import eu.kanade.tachiyomi.network.PREF_DOH_QUAD9
import eu.kanade.tachiyomi.network.PREF_DOH_SHECAN
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.interceptor.FlareSolverrInterceptor
import eu.kanade.tachiyomi.network.parseAs
import eu.kanade.tachiyomi.util.system.isReleaseBuildType
import eu.kanade.tachiyomi.util.system.powerManager
import eu.kanade.tachiyomi.util.system.setDefaultSettings
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import logcat.LogPriority
import mihon.app.di.appGraph
import mihon.core.navigation.ClearAnimeDatabaseRoute
import mihon.core.navigation.ClearDatabaseRoute
import mihon.core.navigation.DebugInfoRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.OnboardingRoute
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.io.File
import java.net.InetAddress
import tachiyomi.core.common.preference.Preference as BasePreference

/*
 * AniTenshi: this page in plainer words (round 4 of the settings texts, preview approved by Angelo on
 * 3 December 2026, "Tutte A"). The groups go from the most useful down: general, background activity, network,
 * data saver, extensions, library, data, and at the bottom what is needed to report a problem (logs, debug info).
 * New texts are anitenshi_settings_advanced_* keys. The two reader settings that were here (high quality reader,
 * reset per-series settings) are now in Settings > Manga reader > Advanced; the debug info page stays in English.
 */
@Serializable
data object SettingsAdvancedScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_advanced

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val navigator = LocalNavigator.current

        val graph = remember { context.appGraph }
        val basePreferences = remember { graph.basePreferences }
        val networkPreferences = remember { graph.networkPreferences }
        val libraryPreferences = remember { graph.libraryPreferences }

        return listOf(
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.pref_manage_notifications),
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                    context.startActivity(intent)
                },
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.pref_onboarding_guide),
                subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_onboarding_summary),
                onClick = { navigator.push(OnboardingRoute) },
            ),
            getBackgroundActivityGroup(),
            getNetworkGroup(networkPreferences = networkPreferences),
            // SY -->
            getDataSaverGroup(),
            // SY <--
            getExtensionsGroup(basePreferences = basePreferences),
            getLibraryGroup(libraryPreferences = libraryPreferences),
            getDataGroup(),
            getReportGroup(networkPreferences = networkPreferences),
        )
    }

    @Composable
    private fun getBackgroundActivityGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val uriHandler = LocalUriHandler.current

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_background_activity),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_battery_optimization),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_battery_optimization_summary),
                    onClick = {
                        val packageName: String = context.packageName
                        if (!context.powerManager.isIgnoringBatteryOptimizations(packageName)) {
                            try {
                                @SuppressLint("BatteryLife")
                                val intent = Intent().apply {
                                    action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                                    data = "package:$packageName".toUri()
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (e: ActivityNotFoundException) {
                                context.toast(MR.strings.battery_optimization_setting_activity_not_found)
                            }
                        } else {
                            context.toast(MR.strings.battery_optimization_disabled)
                        }
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    // The name of the website
                    title = "Don't kill my app!",
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_dont_kill_summary),
                    onClick = { uriHandler.openUri("https://dontkillmyapp.com/") },
                ),
            ),
        )
    }

    @Composable
    private fun getNetworkGroup(
        networkPreferences: NetworkPreferences,
    ): Preference.PreferenceGroup {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val networkHelper = remember { context.appGraph.networkHelper }

        val userAgentPref = networkPreferences.defaultUserAgent()
        val userAgent by userAgentPref.collectAsState()
        val dohProviderPref = networkPreferences.dohProvider()
        val dohProvider by dohProviderPref.collectAsState()
        val dohCustomUrlPref = networkPreferences.dohCustomUrl()
        val dohCustomBootstrapPref = networkPreferences.dohCustomBootstrap()
        val errorDohCustomBootstrapInvalid =
            stringResource(TLMR.strings.anitenshi_settings_advanced_doh_bootstrap_invalid)
        val dohSummary = stringResource(TLMR.strings.anitenshi_settings_advanced_doh_summary)

        // TLMR -->
        val flareSolverrUrlPref = networkPreferences.flareSolverrUrl()
        val flareSolverrTimeoutPref = networkPreferences.flareSolverrTimeout()
        val enableFlareSolverrPref = networkPreferences.enableFlareSolverr()
        val enableFlareSolverr by enableFlareSolverrPref.collectAsState()
        // <-- TLMR

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_network),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_clear_cookies),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_clear_cookies_summary),
                    onClick = {
                        networkHelper.cookieJar.removeAll()
                        context.toast(MR.strings.cookies_cleared)
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_clear_webview),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_clear_webview_summary),
                    onClick = {
                        try {
                            WebView(context).run {
                                setDefaultSettings()
                                clearCache(true)
                                clearFormData()
                                clearHistory()
                                clearSslPreferences()
                            }
                            WebStorage.getInstance().deleteAllData()
                            context.applicationInfo?.dataDir?.let { File("$it/app_webview/").deleteRecursively() }
                            context.toast(MR.strings.webview_data_deleted)
                        } catch (e: Throwable) {
                            logcat(LogPriority.ERROR, e)
                            context.toast(MR.strings.cache_delete_error)
                        }
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = networkPreferences.dohProvider(),
                    entries = mapOf(
                        -1 to stringResource(MR.strings.disabled),
                        PREF_DOH_CLOUDFLARE to "Cloudflare",
                        PREF_DOH_GOOGLE to "Google",
                        PREF_DOH_ADGUARD to "AdGuard",
                        PREF_DOH_QUAD9 to "Quad9",
                        PREF_DOH_ALIDNS to "AliDNS",
                        PREF_DOH_DNSPOD to "DNSPod",
                        PREF_DOH_360 to "360",
                        PREF_DOH_QUAD101 to "Quad 101",
                        PREF_DOH_MULLVAD to "Mullvad",
                        PREF_DOH_CONTROLD to "Control D",
                        PREF_DOH_NJALLA to "Njalla",
                        PREF_DOH_SHECAN to "Shecan",
                        PREF_DOH_LIBREDNS to "LibreDNS",
                        // AniTenshi: was "Custom", written in the code
                        PREF_DOH_CUSTOM to stringResource(TLMR.strings.anitenshi_settings_advanced_doh_custom),
                    ),
                    title = stringResource(MR.strings.pref_dns_over_https),
                    // AniTenshi: the choice made, then what it is for
                    subtitle = "%s\n$dohSummary",
                    onValueChanged = {
                        context.toast(TLMR.strings.anitenshi_requires_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = dohCustomUrlPref,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_doh_custom_url),
                    subtitle = stringResource(TLMR.strings.pref_doh_custom_url_summary),
                    enabled = dohProvider == PREF_DOH_CUSTOM,
                    onValueChanged = {
                        val value = it.trim()
                        try {
                            val parsed = value.toHttpUrl()
                            if (!parsed.scheme.equals("https", ignoreCase = true)) {
                                context.toast(TLMR.strings.anitenshi_settings_advanced_doh_https_only)
                                return@EditTextPreference false
                            }
                        } catch (e: Exception) {
                            context.toast(TLMR.strings.anitenshi_settings_advanced_doh_invalid)
                            return@EditTextPreference false
                        }
                        context.toast(TLMR.strings.anitenshi_requires_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = dohCustomBootstrapPref,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_doh_bootstrap),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_doh_bootstrap_summary),
                    enabled = dohProvider == PREF_DOH_CUSTOM,
                    onValueChanged = {
                        // Validate comma separated hosts by attempting to resolve them
                        val raw = it.trim()
                        if (raw.isEmpty()) {
                            context.toast(TLMR.strings.anitenshi_requires_restart)
                            return@EditTextPreference true
                        }
                        val parts = raw.split(',').map { p -> p.trim() }.filter { p -> p.isNotEmpty() }
                        for (p in parts) {
                            try {
                                InetAddress.getByName(p)
                            } catch (e: Exception) {
                                context.toast(errorDohCustomBootstrapInvalid.format(p))
                                return@EditTextPreference false
                            }
                        }
                        context.toast(TLMR.strings.anitenshi_requires_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = userAgentPref,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_user_agent),
                    // AniTenshi: what it is, instead of the whole string
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_user_agent_summary),
                    onValueChanged = {
                        try {
                            // OkHttp checks for valid values internally
                            Headers.Builder().add("User-Agent", it)
                            context.toast(TLMR.strings.anitenshi_requires_restart)
                        } catch (_: IllegalArgumentException) {
                            context.toast(TLMR.strings.anitenshi_settings_advanced_user_agent_invalid)
                            return@EditTextPreference false
                        }
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_user_agent_reset),
                    enabled = remember(userAgent) { userAgent != userAgentPref.defaultValue() },
                    onClick = {
                        userAgentPref.delete()
                        context.toast(TLMR.strings.anitenshi_requires_restart)
                    },
                ),
                // TLMR -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = enableFlareSolverrPref,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_flaresolverr),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_flaresolverr_summary),
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = flareSolverrUrlPref,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_flaresolverr_url),
                    enabled = enableFlareSolverr,
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_flaresolverr_url_summary),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = flareSolverrTimeoutPref,
                    // AniTenshi: the times were written in the code ("10s", "1.5m")
                    entries = mapOf(
                        10000 to pluralStringResource(TLMR.plurals.anitenshi_settings_advanced_seconds, 10, 10),
                        30000 to pluralStringResource(TLMR.plurals.anitenshi_settings_advanced_seconds, 30, 30),
                        60000 to pluralStringResource(TLMR.plurals.anitenshi_settings_advanced_minutes, 1, 1),
                        90000 to pluralStringResource(TLMR.plurals.anitenshi_settings_advanced_seconds, 90, 90),
                        120000 to pluralStringResource(TLMR.plurals.anitenshi_settings_advanced_minutes, 2, 2),
                    ),
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_flaresolverr_timeout),
                    enabled = enableFlareSolverr,
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_flaresolverr_timeout_summary),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_flaresolverr_test),
                    enabled = enableFlareSolverr,
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_flaresolverr_test_summary),
                    onClick = {
                        scope.launch {
                            testFlareSolverrAndUpdateUserAgent(
                                flareSolverrUrlPref,
                                flareSolverrTimeoutPref,
                                userAgentPref,
                                context,
                            )
                        }
                    },
                ),
                // <-- TLMR
            ),
        )
    }

    // SY -->
    @Composable
    private fun getDataSaverGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val sourcePreferences = remember { context.appGraph.sourcePreferences }
        val dataSaver by sourcePreferences.dataSaver.collectAsState()
        return Preference.PreferenceGroup(
            title = stringResource(AYMR.strings.data_saver),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    preference = sourcePreferences.dataSaver,
                    entries = mapOf(
                        DataSaver.NONE to stringResource(MR.strings.disabled),
                        DataSaver.BANDWIDTH_HERO to
                            stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_bandwidth_hero),
                        DataSaver.WSRV_NL to stringResource(AYMR.strings.wsrv),
                        DataSaver.RESMUSH_IT to stringResource(AYMR.strings.resmush),
                    ),
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_service),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_service_summary),
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = sourcePreferences.dataSaverServer,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_server),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_server_summary),
                    enabled = dataSaver == DataSaver.BANDWIDTH_HERO,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = sourcePreferences.dataSaverDownloader,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_downloads),
                    enabled = dataSaver != DataSaver.NONE,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = sourcePreferences.dataSaverIgnoreJpeg,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_ignore_jpeg),
                    enabled = dataSaver != DataSaver.NONE,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = sourcePreferences.dataSaverIgnoreGif,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_ignore_gif),
                    enabled = dataSaver != DataSaver.NONE,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = sourcePreferences.dataSaverImageQuality,
                    entries = listOf(
                        "10%",
                        "20%",
                        "40%",
                        "50%",
                        "70%",
                        "80%",
                        "90%",
                        "95%",
                    ).associateBy { it.trimEnd('%').toInt() }.toMap(),
                    title = stringResource(AYMR.strings.data_saver_image_quality),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_quality_summary),
                    enabled = dataSaver != DataSaver.NONE,
                ),
                kotlin.run {
                    val dataSaverImageFormatJpeg by sourcePreferences.dataSaverImageFormatJpeg.collectAsState()
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.dataSaverImageFormatJpeg,
                        title = stringResource(AYMR.strings.data_saver_image_format),
                        subtitle = if (dataSaverImageFormatJpeg) {
                            stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_jpeg_on)
                        } else {
                            stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_jpeg_off)
                        },
                        enabled = dataSaver != DataSaver.NONE && dataSaver != DataSaver.RESMUSH_IT,
                        // AniTenshi: depends on the service chosen at the top of the group, so it says why
                        disabledReason = if (dataSaver == DataSaver.RESMUSH_IT) {
                            stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_not_resmush)
                        } else {
                            null
                        },
                    )
                },
                Preference.PreferenceItem.SwitchPreference(
                    preference = sourcePreferences.dataSaverColorBW,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_bw),
                    enabled = dataSaver == DataSaver.BANDWIDTH_HERO,
                    // AniTenshi: depends on the service chosen at the top of the group, so it says why
                    disabledReason = if (dataSaver != DataSaver.NONE) {
                        stringResource(TLMR.strings.anitenshi_settings_advanced_data_saver_bw_reason)
                    } else {
                        null
                    },
                ),
            ),
        )
    }
    // SY <--

    @Composable
    private fun getExtensionsGroup(
        basePreferences: BasePreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val extensionInstallerPref = basePreferences.extensionInstaller
        val trustAnimeExtension = remember { context.appGraph.trustAnimeExtension }
        val trustMangaExtension = remember { context.appGraph.trustMangaExtension }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_extensions),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    preference = extensionInstallerPref,
                    entries = extensionInstallerPref.entries
                        .filter {
                            // TODO: allow private option in stable versions once URL handling is more fleshed out
                            if (isReleaseBuildType) {
                                it != BasePreferences.ExtensionInstaller.PRIVATE
                            } else {
                                true
                            }
                        }
                        .associateWith { stringResource(it.titleRes) }
                        .toMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_installer),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_revoke_trust),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_revoke_trust_summary),
                    onClick = {
                        trustMangaExtension.revokeAll()
                        trustAnimeExtension.revokeAll()
                        // AniTenshi: nothing used to say it had been done
                        context.toast(TLMR.strings.anitenshi_settings_advanced_revoke_trust_done)
                    },
                ),
            ),
        )
    }

    @Composable
    private fun getLibraryGroup(
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_library),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_refresh_library_covers),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_covers_summary),
                    onClick = {
                        // AniTenshi: only covers and details. This also started AnimeLibraryUpdateJob and
                        // MangaLibraryUpdateJob, a whole update of both libraries, and said nothing.
                        AnimeMetadataUpdateJob.startNow(context)
                        MangaMetadataUpdateJob.startNow(context)
                        context.toast(TLMR.strings.anitenshi_settings_advanced_covers_started)
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.updateMangaTitles,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_source_titles),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_source_titles_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.disallowNonAsciiFilenames,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_ascii),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_ascii_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.enableChapterNameHash,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_chapter_hash),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_chapter_hash_summary),
                ),
            ),
        )
    }

    @Composable
    private fun getDataGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.current

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_data),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_recheck_downloads),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_recheck_downloads_summary),
                    onClick = {
                        context.appGraph.mangaDownloadCache.invalidateCache()
                        context.appGraph.animeDownloadCache.invalidateCache()
                        context.toast(TLMR.strings.anitenshi_settings_advanced_recheck_downloads_done)
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_clear_db_manga),
                    subtitle = stringResource(TLMR.strings.anitenshi_clear_db_manga_summary),
                    onClick = { navigator.push(ClearDatabaseRoute) },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_clear_db_anime),
                    subtitle = stringResource(TLMR.strings.anitenshi_clear_db_anime_summary),
                    onClick = { navigator.push(ClearAnimeDatabaseRoute) },
                ),
            ),
        )
    }

    /** AniTenshi: what helps to report a problem, at the bottom of the page (it used to be at the top). */
    @Composable
    private fun getReportGroup(
        networkPreferences: NetworkPreferences,
    ): Preference.PreferenceGroup {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val navigator = LocalNavigator.current
        val crashLogUtil = remember { context.appGraph.crashLogUtil }
        val verboseLoggingPref = networkPreferences.verboseLogging()
        val verboseLogging by verboseLoggingPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_advanced_report_group),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_dump_crash_logs),
                    subtitle = stringResource(MR.strings.pref_dump_crash_logs_summary),
                    onClick = {
                        scope.launch {
                            crashLogUtil.dumpLogs()
                        }
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = verboseLoggingPref,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_verbose),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_verbose_summary),
                    onValueChanged = {
                        context.toast(TLMR.strings.anitenshi_requires_restart)
                        true
                    },
                ),
                // AniTenshi: it only hides the sign-in headers from the detailed log (NetworkHelper), so it shows
                // while that is on
                Preference.PreferenceItem.SwitchPreference(
                    preference = networkPreferences.redactSensitiveHeaders,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_redact),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_redact_summary),
                    enabled = verboseLogging,
                    onValueChanged = {
                        context.toast(TLMR.strings.anitenshi_requires_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_debug_info),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_debug_summary),
                    onClick = { navigator.push(DebugInfoRoute) },
                ),
            ),
        )
    }

    // TLMR -->
    private suspend fun testFlareSolverrAndUpdateUserAgent(
        flareSolverrUrlPref: BasePreference<String>,
        flareSolverrTimeoutPref: BasePreference<Int>,
        userAgentPref: BasePreference<String>,
        context: android.content.Context,
    ) {
        val json: Json = context.appGraph.json
        val jsonMediaType = "application/json".toMediaType()
        val timeout = flareSolverrTimeoutPref.get() + 10000
        val client = OkHttpClient.Builder()
            .readTimeout(timeout.toLong(), java.util.concurrent.TimeUnit.MILLISECONDS)
            .writeTimeout(timeout.toLong(), java.util.concurrent.TimeUnit.MILLISECONDS)
            .connectTimeout(timeout.toLong(), java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()

        try {
            withContext(Dispatchers.IO) {
                val flareSolverUrl = flareSolverrUrlPref.get().trim()
                val flareSolverResponse = with(json) {
                    client.newCall(
                        POST(
                            url = flareSolverUrl,
                            body =
                            Json.encodeToString(
                                FlareSolverrInterceptor.CFClearance.FlareSolverRequest(
                                    "request.get",
                                    "https://www.google.com/",
                                    returnOnlyCookies = true,
                                    maxTimeout = flareSolverrTimeoutPref.get(),
                                ),
                            ).toRequestBody(jsonMediaType),
                        ),
                    ).awaitSuccess().parseAs<FlareSolverrInterceptor.CFClearance.FlareSolverResponse>()
                }

                if (flareSolverResponse.solution.status in 200..299) {
                    // Set the user agent to the one provided by FlareSolverr
                    userAgentPref.set(flareSolverResponse.solution.userAgent)

                    withContext(Dispatchers.Main) {
                        context.toast(TLMR.strings.anitenshi_settings_advanced_flaresolverr_ok)
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        context.toast(TLMR.strings.anitenshi_settings_advanced_flaresolverr_failed)
                    }
                }
            }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, tag = "FlareSolverr") { "Failed to resolve with FlareSolverr: ${e.message}" }
            withContext(Dispatchers.Main) {
                context.toast(TLMR.strings.anitenshi_settings_advanced_flaresolverr_error)
            }
        }
    }
    // <-- TLMR
}
