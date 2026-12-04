package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.util.fastMap
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.widget.TriStateListDialog
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.OutlinedNumericChooser
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/*
 * AniTenshi: this page in plainer words (round 5 of the settings texts, approved by Angelo on 4 December 2026,
 * "Tutte A"). The new texts are anitenshi_settings_download_* keys. The settings that had no group sit in
 * "General", with the filler episodes, which were among the deletion settings although they are about downloading.
 * The settings used less often sit in "Advanced" at the bottom: the file names (the unique code in the names of
 * chapters and the plain characters came from Settings > Advanced) and the external download app, which had a group
 * of its own.
 */
@Serializable
data object SettingsDownloadScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_downloads

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val getMangaCategories = remember { context.appGraph.getMangaCategories }
        val allMangaCategories by getMangaCategories.subscribe().collectAsState(initial = emptyList())
        val getAnimeCategories = remember { context.appGraph.getAnimeCategories }
        val allAnimeCategories by getAnimeCategories.subscribe().collectAsState(initial = emptyList())
        val downloadPreferences = remember { context.appGraph.downloadPreferences }
        val basePreferences = remember { context.appGraph.basePreferences }
        val libraryPreferences = remember { context.appGraph.libraryPreferences }
        return listOf(
            getGeneralGroup(downloadPreferences = downloadPreferences),
            getAutoDownloadGroup(
                downloadPreferences = downloadPreferences,
                allAnimeCategories = allAnimeCategories.toList(),
                allMangaCategories = allMangaCategories.toList(),
            ),
            getDownloadAheadGroup(downloadPreferences = downloadPreferences),
            getDeleteChaptersGroup(
                downloadPreferences = downloadPreferences,
                animeCategories = allAnimeCategories.toList(),
                mangaCategories = allMangaCategories.toList(),
            ),
            getAdvancedGroup(
                downloadPreferences = downloadPreferences,
                libraryPreferences = libraryPreferences,
                basePreferences = basePreferences,
            ),
        )
    }

    @Composable
    private fun getGeneralGroup(
        downloadPreferences: DownloadPreferences,
    ): Preference.PreferenceGroup {
        val speedLimit by downloadPreferences.downloadSpeedLimit.collectAsState()
        var currentSpeedLimit by remember { mutableIntStateOf(speedLimit) }
        var showDownloadLimitDialog by rememberSaveable { mutableStateOf(false) }
        if (showDownloadLimitDialog) {
            DownloadLimitDialog(
                initialValue = currentSpeedLimit,
                onDismissRequest = { showDownloadLimitDialog = false },
                onValueChanged = {
                    currentSpeedLimit = it
                },
                onConfirm = {
                    downloadPreferences.downloadSpeedLimit.set(currentSpeedLimit)
                    showDownloadLimitDialog = false
                },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_general),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = downloadPreferences.downloadOnlyOverWifi,
                    title = stringResource(TLMR.strings.anitenshi_settings_download_wifi_only),
                ),
                // Only the chapters download with a speed limit (MangaDownloader), as the title says
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(AYMR.strings.download_speed_limit),
                    subtitle = if (speedLimit == 0) {
                        stringResource(MR.strings.off)
                    } else {
                        "$speedLimit KiB/s"
                    },
                    onClick = { showDownloadLimitDialog = true },
                ),
                // Only the episodes download more at once (AnimeDownloader)
                Preference.PreferenceItem.ListPreference(
                    preference = downloadPreferences.numberOfDownloads,
                    entries = (1..5).associateWith { it.toString() }.toMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_download_episodes_at_once),
                ),
                Preference.PreferenceItem.InfoPreference(stringResource(TLMR.strings.download_slots_anime_info)),
                Preference.PreferenceItem.SwitchPreference(
                    preference = downloadPreferences.saveChaptersAsCBZ,
                    title = stringResource(TLMR.strings.anitenshi_settings_download_cbz),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_download_cbz_summary),
                ),
                // AniTenshi: this was among the deletion settings. It counts for every download of an episode
                // (AnimeDownloadManager.downloadEpisodes), not only the automatic ones, and the line says so.
                Preference.PreferenceItem.SwitchPreference(
                    preference = downloadPreferences.downloadFillermarkedItems,
                    title = stringResource(TLMR.strings.anitenshi_settings_download_fillers),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_download_fillers_summary),
                ),
            ),
        )
    }

    /**
     * AniTenshi: the settings of this group count for deleting by hand too (AnimeDownloadManager.deleteEpisodes and
     * MangaDownloadManager.deleteChapters filter by bookmark and by category), so none of them is grayed out when no
     * automatic deletion is on, and the group is just "Deletion".
     */
    @Composable
    private fun getDeleteChaptersGroup(
        downloadPreferences: DownloadPreferences,
        animeCategories: List<Category>,
        mangaCategories: List<Category>,
    ): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_download_delete_group),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = downloadPreferences.removeAfterMarkedAsRead,
                    title = stringResource(TLMR.strings.anitenshi_settings_download_delete_marked),
                ),
                // AniTenshi: the choices said "read chapter" for the episodes too
                Preference.PreferenceItem.ListPreference(
                    preference = downloadPreferences.removeAfterReadSlots,
                    entries = mapOf(
                        -1 to stringResource(MR.strings.disabled),
                        0 to stringResource(TLMR.strings.anitenshi_settings_download_delete_last),
                        1 to stringResource(TLMR.strings.anitenshi_settings_download_delete_second),
                        2 to stringResource(TLMR.strings.anitenshi_settings_download_delete_third),
                        3 to stringResource(TLMR.strings.anitenshi_settings_download_delete_fourth),
                        4 to stringResource(TLMR.strings.anitenshi_settings_download_delete_fifth),
                    ),
                    title = stringResource(TLMR.strings.anitenshi_settings_download_delete_after),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = downloadPreferences.removeBookmarkedChapters,
                    title = stringResource(TLMR.strings.anitenshi_settings_download_delete_bookmarked),
                ),
                getExcludedAnimeCategoriesPreference(
                    downloadPreferences = downloadPreferences,
                    categories = { animeCategories },
                ),
                getExcludedCategoriesPreference(
                    downloadPreferences = downloadPreferences,
                    categories = { mangaCategories },
                ),
            ),
        )
    }

    @Composable
    private fun getExcludedCategoriesPreference(
        downloadPreferences: DownloadPreferences,
        categories: () -> List<Category>,
    ): Preference.PreferenceItem.MultiSelectListPreference<String> {
        return Preference.PreferenceItem.MultiSelectListPreference(
            preference = downloadPreferences.removeExcludeCategories,
            entries = categories()
                .associate { it.id.toString() to it.visualName }
                .toMap(),
            title = stringResource(TLMR.strings.anitenshi_settings_download_keep_manga_categories),
        )
    }

    @Composable
    private fun getExcludedAnimeCategoriesPreference(
        downloadPreferences: DownloadPreferences,
        categories: () -> List<Category>,
    ): Preference.PreferenceItem.MultiSelectListPreference<String> {
        return Preference.PreferenceItem.MultiSelectListPreference(
            preference = downloadPreferences.removeExcludeAnimeCategories,
            entries = categories()
                .associate { it.id.toString() to it.visualName }
                .toMap(),
            title = stringResource(TLMR.strings.anitenshi_settings_download_keep_anime_categories),
        )
    }

    @Composable
    private fun getAutoDownloadGroup(
        downloadPreferences: DownloadPreferences,
        allAnimeCategories: List<Category>,
        allMangaCategories: List<Category>,
    ): Preference.PreferenceGroup {
        val downloadNewEpisodesPref = downloadPreferences.downloadNewEpisodes
        val downloadNewUnseenEpisodesOnlyPref = downloadPreferences.downloadNewUnseenEpisodesOnly
        val downloadNewEpisodeCategoriesPref = downloadPreferences.downloadNewEpisodeCategories
        val downloadNewEpisodeCategoriesExcludePref = downloadPreferences.downloadNewEpisodeCategoriesExclude

        val downloadNewEpisodes by downloadNewEpisodesPref.collectAsState()

        val includedAnime by downloadNewEpisodeCategoriesPref.collectAsState()
        val excludedAnime by downloadNewEpisodeCategoriesExcludePref.collectAsState()
        var showAnimeDialog by rememberSaveable { mutableStateOf(false) }
        if (showAnimeDialog) {
            TriStateListDialog(
                title = stringResource(TLMR.strings.anitenshi_settings_download_anime_categories),
                message = stringResource(TLMR.strings.anitenshi_settings_download_categories_details),
                items = allAnimeCategories,
                initialChecked = includedAnime.mapNotNull { id -> allAnimeCategories.find { it.id.toString() == id } },
                initialInversed = excludedAnime.mapNotNull { id -> allAnimeCategories.find { it.id.toString() == id } },
                itemLabel = { it.visualName },
                onDismissRequest = { showAnimeDialog = false },
                onValueChanged = { newIncluded, newExcluded ->
                    downloadNewEpisodeCategoriesPref.set(
                        newIncluded.fastMap { it.id.toString() }.toSet(),
                    )
                    downloadNewEpisodeCategoriesExcludePref.set(
                        newExcluded.fastMap { it.id.toString() }.toSet(),
                    )
                    showAnimeDialog = false
                },
            )
        }

        val downloadNewChaptersPref = downloadPreferences.downloadNewChapters
        val downloadNewUnreadChaptersOnlyPref = downloadPreferences.downloadNewUnreadChaptersOnly
        val downloadNewChapterCategoriesPref = downloadPreferences.downloadNewChapterCategories
        val downloadNewChapterCategoriesExcludePref = downloadPreferences.downloadNewChapterCategoriesExclude

        val downloadNewChapters by downloadNewChaptersPref.collectAsState()

        val included by downloadNewChapterCategoriesPref.collectAsState()
        val excluded by downloadNewChapterCategoriesExcludePref.collectAsState()
        var showDialog by rememberSaveable { mutableStateOf(false) }
        if (showDialog) {
            TriStateListDialog(
                title = stringResource(TLMR.strings.anitenshi_settings_download_manga_categories),
                message = stringResource(TLMR.strings.anitenshi_settings_download_categories_details),
                items = allMangaCategories,
                initialChecked = included.mapNotNull { id -> allMangaCategories.find { it.id.toString() == id } },
                initialInversed = excluded.mapNotNull { id -> allMangaCategories.find { it.id.toString() == id } },
                itemLabel = { it.visualName },
                onDismissRequest = { showDialog = false },
                onValueChanged = { newIncluded, newExcluded ->
                    downloadNewChapterCategoriesPref.set(
                        newIncluded.fastMap { it.id.toString() }.toSet(),
                    )
                    downloadNewChapterCategoriesExcludePref.set(
                        newExcluded.fastMap { it.id.toString() }.toSet(),
                    )
                    showDialog = false
                },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_auto_download),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = downloadNewEpisodesPref,
                    title = stringResource(AYMR.strings.pref_download_new_episodes),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = downloadNewUnseenEpisodesOnlyPref,
                    title = stringResource(TLMR.strings.anitenshi_settings_download_skip_seen_duplicates),
                    enabled = downloadNewEpisodes,
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_download_anime_categories),
                    subtitle = getCategoriesLabel(
                        allCategories = allAnimeCategories,
                        included = includedAnime,
                        excluded = excludedAnime,
                    ),
                    enabled = downloadNewEpisodes,
                    onClick = { showAnimeDialog = true },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = downloadNewChaptersPref,
                    title = stringResource(TLMR.strings.anitenshi_settings_download_new_chapters),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = downloadNewUnreadChaptersOnlyPref,
                    title = stringResource(TLMR.strings.anitenshi_settings_download_skip_read_duplicates),
                    enabled = downloadNewChapters,
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_download_manga_categories),
                    subtitle = getCategoriesLabel(
                        allCategories = allMangaCategories,
                        included = included,
                        excluded = excluded,
                    ),
                    enabled = downloadNewChapters,
                    onClick = { showDialog = true },
                ),
            ),
        )
    }

    @Composable
    private fun getDownloadAheadGroup(
        downloadPreferences: DownloadPreferences,
    ): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_download_ahead_group),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    preference = downloadPreferences.autoDownloadWhileWatching,
                    entries = listOf(0, 2, 3, 5, 10)
                        .associateWith {
                            if (it == 0) {
                                stringResource(MR.strings.disabled)
                            } else {
                                // AniTenshi: it said "puntata" in Italian
                                pluralStringResource(
                                    TLMR.plurals.anitenshi_settings_download_ahead_episodes,
                                    count = it,
                                    it,
                                )
                            }
                        }
                        .toMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_download_ahead_watching),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = downloadPreferences.autoDownloadWhileReading,
                    entries = listOf(0, 2, 3, 5, 10)
                        .associateWith {
                            if (it == 0) {
                                stringResource(MR.strings.disabled)
                            } else {
                                pluralStringResource(MR.plurals.next_unread_chapters, count = it, it)
                            }
                        }
                        .toMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_download_ahead_reading),
                ),
                Preference.PreferenceItem.InfoPreference(
                    stringResource(TLMR.strings.anitenshi_settings_download_ahead_info),
                ),
            ),
        )
    }

    /**
     * AniTenshi: the download settings used less often (round 5 of the settings texts): the three about file names,
     * together (two came from Settings > Advanced, where their texts were written in round 4), and the external
     * download app, which had a group of its own. The list of apps shows only with its switch on, and "None" is
     * in the app's language (it was written in the code).
     */
    @Composable
    private fun getAdvancedGroup(
        downloadPreferences: DownloadPreferences,
        libraryPreferences: LibraryPreferences,
        basePreferences: BasePreferences,
    ): Preference.PreferenceGroup {
        val useExternalDownloader = downloadPreferences.useExternalDownloader
        val externalDownloaderPreference = downloadPreferences.externalDownloaderSelection
        val externalDownloaderOn by useExternalDownloader.collectAsState()

        val pm = basePreferences.context.packageManager
        val installedPackages = pm.getInstalledPackages(0)
        val supportedDownloaders = installedPackages.filter {
            when (it.packageName) {
                "idm.internet.download.manager" -> true
                "idm.internet.download.manager.plus" -> true
                "idm.internet.download.manager.adm.lite" -> true
                "com.dv.adm" -> true
                else -> false
            }
        }
        val packageNames = supportedDownloaders.map { it.packageName }
        val packageNamesReadable = supportedDownloaders
            .map { pm.getApplicationLabel(it.applicationInfo!!).toString() }

        val packageNamesMap: Map<String, String> =
            mapOf("" to stringResource(MR.strings.none)) + packageNames.zip(packageNamesReadable).toMap()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_advanced),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = downloadPreferences.includeHashInDownloadFilenames,
                    title = stringResource(TLMR.strings.anitenshi_settings_download_episode_hash),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_download_episode_hash_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.enableChapterNameHash,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_chapter_hash),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_chapter_hash_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.disallowNonAsciiFilenames,
                    title = stringResource(TLMR.strings.anitenshi_settings_advanced_ascii),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_advanced_ascii_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = useExternalDownloader,
                    title = stringResource(TLMR.strings.anitenshi_settings_download_external),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_download_external_summary),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = externalDownloaderPreference,
                    entries = packageNamesMap.toMap(),
                    title = stringResource(TLMR.strings.anitenshi_settings_download_external_app),
                    enabled = externalDownloaderOn,
                ),
            ),
        )
    }

    @Composable
    private fun DownloadLimitDialog(
        initialValue: Int,
        onDismissRequest: () -> Unit,
        onValueChanged: (newValue: Int) -> Unit,
        onConfirm: () -> Unit,
    ) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = { Text(stringResource(AYMR.strings.download_speed_limit)) },
            text = {
                Column {
                    Row(
                        modifier = Modifier
                            .padding(bottom = MaterialTheme.padding.medium)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        OutlinedNumericChooser(
                            label = stringResource(AYMR.strings.download_speed_limit),
                            placeholder = "0",
                            suffix = "KiB/s",
                            value = initialValue,
                            step = 100,
                            min = 0,
                            onValueChanged = onValueChanged,
                        )
                    }
                    Text(text = stringResource(AYMR.strings.download_speed_limit_hint))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRequest) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onConfirm()
                    },
                ) {
                    Text(text = stringResource(MR.strings.action_ok))
                }
            },
        )
    }
}
