package eu.kanade.presentation.more.settings.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import eu.kanade.core.preference.asState
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import mihon.core.navigation.ExtensionStoresRoute
import mihon.core.navigation.LocalNavigator
import mihon.domain.extension.model.ContentWarning
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

@Serializable
data object SettingsBrowseScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.browse

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val navigator = LocalNavigator.current

        val sourcePreferences = remember { context.appGraph.sourcePreferences }
        val getMangaExtensionStoreCountAsFlow = remember { context.appGraph.getMangaExtensionStoreCountAsFlow }
        val getAnimeExtensionStoreCountAsFlow = remember { context.appGraph.getAnimeExtensionStoreCountAsFlow }

        val mangaReposCount by getMangaExtensionStoreCountAsFlow.subscribe().collectAsState(0)
        val animeReposCount by getAnimeExtensionStoreCountAsFlow.subscribe().collectAsState(0)

        val uiPreferences = remember { context.appGraph.uiPreferences }

        // AniTenshi: clearer texts (round 7 of the settings texts). One "Sources" group (there were two with
        // the same title), the repos with the extensions, the rare setting in "Advanced" at the bottom.
        // "Suggestions" moved to Appearance > Entry page, next to the settings that depend on it.
        return listOf(
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.label_sources),
                preferenceItems = listOf(
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.hideInAnimeLibraryItems,
                        title = stringResource(AYMR.strings.pref_hide_in_anime_library_items),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.hideInLibraryItems,
                        title = stringResource(AYMR.strings.pref_hide_in_manga_library_items),
                    ),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_category_extensions),
                preferenceItems = listOf(
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(AYMR.strings.label_anime_extension_repos),
                        subtitle = pluralStringResource(
                            TLMR.plurals.anitenshi_settings_browse_repo_count,
                            animeReposCount.toInt(),
                            animeReposCount,
                        ),
                        onClick = {
                            navigator.push(ExtensionStoresRoute(isManga = false))
                        },
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(AYMR.strings.label_manga_extension_repos),
                        subtitle = pluralStringResource(
                            TLMR.plurals.anitenshi_settings_browse_repo_count,
                            mangaReposCount.toInt(),
                            mangaReposCount,
                        ),
                        onClick = {
                            navigator.push(ExtensionStoresRoute(isManga = true))
                        },
                    ),
                    Preference.PreferenceItem.MultiSelectListPreference(
                        preference = sourcePreferences.enabledContentWarnings,
                        entries = mapOf(
                            ContentWarning.SAFE to
                                stringResource(TLMR.strings.anitenshi_settings_browse_warning_safe),
                            ContentWarning.MIXED to
                                stringResource(TLMR.strings.anitenshi_settings_browse_warning_mixed),
                            ContentWarning.NSFW to
                                stringResource(TLMR.strings.anitenshi_settings_browse_warning_nsfw),
                        ),
                        title = stringResource(TLMR.strings.anitenshi_settings_browse_content_warnings),
                        subtitleProvider = { value, entries ->
                            remember(value, entries) {
                                entries.filterKeys { it in value }.values.joinToString()
                            }
                                .takeUnless { it.isBlank() }
                                ?: stringResource(MR.strings.none)
                        },
                        onValueChanged = { newValue ->
                            val added = newValue - sourcePreferences.enabledContentWarnings.get()
                            if (added.any { it != ContentWarning.SAFE }) {
                                (context as FragmentActivity).authenticate(
                                    title = context.stringResource(
                                        TLMR.strings.anitenshi_settings_browse_content_warnings,
                                    ),
                                )
                            } else {
                                true
                            }
                        },
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.applyContentWarningsToInstalled,
                        title = stringResource(TLMR.strings.anitenshi_settings_browse_apply_installed),
                        subtitle = stringResource(TLMR.strings.anitenshi_settings_browse_apply_installed_summary),
                        onValueChanged = { newValue ->
                            if (newValue) {
                                true
                            } else {
                                (context as FragmentActivity).authenticate(
                                    title = context.stringResource(
                                        TLMR.strings.anitenshi_settings_browse_apply_installed,
                                    ),
                                )
                            }
                        },
                    ),
                    Preference.PreferenceItem.InfoPreference(
                        stringResource(TLMR.strings.anitenshi_settings_browse_content_warnings_info),
                    ),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_category_advanced),
                preferenceItems = listOf(
                    // Anime sources only: tapping a source opens SourceFeedRoute instead of its popular list.
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.useNewSourceNavigation,
                        title = stringResource(TLMR.strings.anitenshi_settings_browse_source_feed),
                        subtitle = stringResource(TLMR.strings.anitenshi_settings_browse_source_feed_summary),
                    ),
                ),
            ),
        )
    }
}
