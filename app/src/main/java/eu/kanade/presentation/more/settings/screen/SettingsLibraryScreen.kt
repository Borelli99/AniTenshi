package eu.kanade.presentation.more.settings.screen

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.util.fastMap
import androidx.core.content.ContextCompat
import androidx.navigation3.runtime.result.LocalResultEventBus
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.widget.TriStateListDialog
import eu.kanade.tachiyomi.data.library.FailedUpdates
import eu.kanade.tachiyomi.data.library.anime.AnimeLibraryUpdateJob
import eu.kanade.tachiyomi.data.library.manga.MangaLibraryUpdateJob
import eu.kanade.tachiyomi.ui.updates.failed.rememberFailedUpdatesCount
import eu.kanade.tachiyomi.ui.category.CategoriesShowMangaEvent
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import mihon.core.navigation.FailedUpdatesRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.KeyboardArrowRight
import mihon.core.navigation.CategoryRoute
import mihon.core.navigation.LocalNavigator
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.manga.interactor.ResetMangaCategoryFlags
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.anime.model.AnimeGroupLibraryMode
import tachiyomi.domain.library.manga.model.MangaGroupLibraryMode
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_CHARGING
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_NETWORK_NOT_METERED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_ONLY_ON_WIFI
import tachiyomi.domain.library.service.LibraryPreferences.Companion.ENTRY_HAS_UNVIEWED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.ENTRY_NON_COMPLETED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.ENTRY_NON_VIEWED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.ENTRY_OUTSIDE_RELEASE_PERIOD
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MARK_DUPLICATE_CHAPTER_READ_EXISTING
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MARK_DUPLICATE_CHAPTER_READ_NEW
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MARK_DUPLICATE_EPISODE_SEEN_EXISTING
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MARK_DUPLICATE_EPISODE_SEEN_NEW
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/*
 * AniTenshi: this page in plainer words (round 5 of the settings texts, approved by Angelo on 4 December 2026,
 * "Tutte A"). The new texts are anitenshi_settings_library_* keys. The groups are Categories, Library update,
 * Episodes and Chapters; the settings used less often (the marks for missing chapters, hidden categories, the
 * updates of a group of the library, the seasons) sit in "Advanced" at the bottom, and the "Season" group is gone.
 */
@Serializable
data object SettingsLibraryScreen : SearchableSettings {

    @Composable
    @ReadOnlyComposable
    override fun getTitleRes() = MR.strings.pref_category_library

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val getCategories = remember { context.appGraph.getMangaCategories }
        val allCategories by getCategories.subscribe().collectAsState(initial = emptyList())
        val getAnimeCategories = remember { context.appGraph.getAnimeCategories }
        val allAnimeCategories by getAnimeCategories.subscribe().collectAsState(initial = emptyList())
        val libraryPreferences = remember { context.appGraph.libraryPreferences }

        return listOf(
            getCategoriesGroup(
                allCategories,
                allAnimeCategories,
                libraryPreferences,
            ),
            getGlobalUpdateGroup(allCategories, allAnimeCategories, libraryPreferences),
            getAnimeBehaviorGroup(libraryPreferences),
            getBehaviorGroup(libraryPreferences),
            getAdvancedGroup(libraryPreferences),
        )
    }

    @Composable
    private fun getCategoriesGroup(
        allCategories: List<Category>,
        allAnimeCategories: List<Category>,
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.current
        val resultEventBus = LocalResultEventBus.current
        val scope = rememberCoroutineScope()
        val userCategoriesCount = allCategories.filterNot(Category::isSystemCategory).size
        val userAnimeCategoriesCount = allAnimeCategories.filterNot(Category::isSystemCategory).size

        // For default category
        val mangaIds = listOf(libraryPreferences.defaultCategory.defaultValue()) +
            allCategories.fastMap { it.id.toInt() }
        val animeIds = listOf(libraryPreferences.defaultAnimeCategory.defaultValue()) +
            allAnimeCategories.fastMap { it.id.toInt() }

        val mangaLabels = listOf(stringResource(MR.strings.default_category_summary)) +
            allCategories.fastMap { it.visualName }
        val animeLabels = listOf(stringResource(MR.strings.default_category_summary)) +
            allAnimeCategories.fastMap { it.visualName }

        return Preference.PreferenceGroup(
            title = stringResource(AYMR.strings.general_categories),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(AYMR.strings.action_edit_anime_categories),
                    subtitle = pluralStringResource(
                        MR.plurals.num_categories,
                        count = userAnimeCategoriesCount,
                        userAnimeCategoriesCount,
                    ),
                    onClick = { navigator.push(CategoryRoute) },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.defaultAnimeCategory,
                    entries = animeIds.zip(animeLabels).toMap().toMap(),
                    title = stringResource(AYMR.strings.default_anime_category),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(AYMR.strings.action_edit_manga_categories),
                    subtitle = pluralStringResource(
                        MR.plurals.num_categories,
                        count = userCategoriesCount,
                        userCategoriesCount,
                    ),
                    onClick = {
                        navigator.push(CategoryRoute)
                        resultEventBus.sendResult(CategoriesShowMangaEvent)
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.defaultCategory,
                    entries = mangaIds.zip(mangaLabels).toMap().toMap(),
                    title = stringResource(AYMR.strings.default_manga_category),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.categorizedDisplaySettings,
                    title = stringResource(TLMR.strings.anitenshi_settings_library_per_category_sort),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_library_per_category_sort_summary),
                    onValueChanged = {
                        if (!it) {
                            scope.launch {
                                context.appGraph.resetMangaCategoryFlags.await()
                                // AniTenshi: the anime categories too; only the manga ones went back to one sort
                                context.appGraph.resetAnimeCategoryFlags.await()
                            }
                        }
                        true
                    },
                ),
            ),
        )
    }

    @Composable
    private fun getGlobalUpdateGroup(
        allMangaCategories: List<Category>,
        allAnimeCategories: List<Category>,
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.current
        val failedUpdatesCount = rememberFailedUpdatesCount()

        val autoUpdateIntervalPref = libraryPreferences.autoUpdateInterval
        val autoUpdateInterval by autoUpdateIntervalPref.collectAsState()

        val animeAutoUpdateCategoriesPref = libraryPreferences.animeUpdateCategories
        val animeAutoUpdateCategoriesExcludePref =
            libraryPreferences.animeUpdateCategoriesExclude

        val includedAnime by animeAutoUpdateCategoriesPref.collectAsState()
        val excludedAnime by animeAutoUpdateCategoriesExcludePref.collectAsState()
        var showAnimeCategoriesDialog by rememberSaveable { mutableStateOf(false) }
        if (showAnimeCategoriesDialog) {
            TriStateListDialog(
                title = stringResource(TLMR.strings.anitenshi_settings_library_anime_categories),
                message = stringResource(TLMR.strings.anitenshi_settings_library_anime_categories_details),
                items = allAnimeCategories,
                initialChecked = includedAnime.mapNotNull { id -> allAnimeCategories.find { it.id.toString() == id } },
                initialInversed = excludedAnime.mapNotNull { id -> allAnimeCategories.find { it.id.toString() == id } },
                itemLabel = { it.visualName },
                onDismissRequest = { showAnimeCategoriesDialog = false },
                onValueChanged = { newIncluded, newExcluded ->
                    animeAutoUpdateCategoriesPref.set(newIncluded.map { it.id.toString() }.toSet())
                    animeAutoUpdateCategoriesExcludePref.set(
                        newExcluded.map { it.id.toString() }
                            .toSet(),
                    )
                    showAnimeCategoriesDialog = false
                },
            )
        }

        val autoUpdateCategoriesPref = libraryPreferences.updateCategories
        val autoUpdateCategoriesExcludePref =
            libraryPreferences.updateCategoriesExclude

        val includedManga by autoUpdateCategoriesPref.collectAsState()
        val excludedManga by autoUpdateCategoriesExcludePref.collectAsState()
        var showMangaCategoriesDialog by rememberSaveable { mutableStateOf(false) }
        if (showMangaCategoriesDialog) {
            TriStateListDialog(
                title = stringResource(TLMR.strings.anitenshi_settings_library_manga_categories),
                message = stringResource(TLMR.strings.anitenshi_settings_library_manga_categories_details),
                items = allMangaCategories,
                initialChecked = includedManga.mapNotNull { id -> allMangaCategories.find { it.id.toString() == id } },
                initialInversed = excludedManga.mapNotNull { id -> allMangaCategories.find { it.id.toString() == id } },
                itemLabel = { it.visualName },
                onDismissRequest = { showMangaCategoriesDialog = false },
                onValueChanged = { newIncluded, newExcluded ->
                    autoUpdateCategoriesPref.set(newIncluded.map { it.id.toString() }.toSet())
                    autoUpdateCategoriesExcludePref.set(
                        newExcluded.map { it.id.toString() }
                            .toSet(),
                    )
                    showMangaCategoriesDialog = false
                },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_library_update_group),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    preference = autoUpdateIntervalPref,
                    entries = mapOf(
                        0 to stringResource(MR.strings.update_never),
                        12 to stringResource(MR.strings.update_12hour),
                        24 to stringResource(MR.strings.update_24hour),
                        48 to stringResource(MR.strings.update_48hour),
                        72 to stringResource(MR.strings.update_72hour),
                        168 to stringResource(MR.strings.update_weekly),
                    ),
                    title = stringResource(MR.strings.pref_library_update_interval),
                    onValueChanged = {
                        MangaLibraryUpdateJob.setupTask(context, it)
                        AnimeLibraryUpdateJob.setupTask(context, it)
                        true
                    },
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.autoUpdateDeviceRestrictions,
                    entries = mapOf(
                        DEVICE_ONLY_ON_WIFI to stringResource(TLMR.strings.anitenshi_settings_library_update_wifi),
                        DEVICE_NETWORK_NOT_METERED to
                            stringResource(TLMR.strings.anitenshi_settings_library_update_unmetered),
                        DEVICE_CHARGING to stringResource(TLMR.strings.anitenshi_settings_library_update_charging),
                    ),
                    // AniTenshi: under the title, just the conditions chosen (it said "Restrictions: ...")
                    title = stringResource(TLMR.strings.anitenshi_settings_library_update_only_if),
                    enabled = autoUpdateInterval > 0,
                    onValueChanged = {
                        // Post to event looper to allow the preference to be updated.
                        ContextCompat.getMainExecutor(context).execute {
                            MangaLibraryUpdateJob.setupTask(context)
                            AnimeLibraryUpdateJob.setupTask(context)
                        }
                        true
                    },
                ),
                // AniTenshi: the "updates failed" notification, also switched from the notification itself
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.notifyFailedUpdates,
                    title = stringResource(TLMR.strings.anitenshi_failed_updates_notify),
                    onValueChanged = {
                        // After the preference has its new value
                        ContextCompat.getMainExecutor(context).execute {
                            FailedUpdates.refreshNotification(context)
                        }
                        true
                    },
                ),
                // AniTenshi: always here, so the list can be opened even when the notification is off or gone
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_failed_updates_title),
                    subtitle = if (failedUpdatesCount > 0) {
                        pluralStringResource(
                            TLMR.plurals.anitenshi_failed_updates_count,
                            count = failedUpdatesCount,
                            failedUpdatesCount,
                        )
                    } else {
                        stringResource(TLMR.strings.anitenshi_failed_updates_none)
                    },
                    subtitleColor = if (failedUpdatesCount > 0) MaterialTheme.colorScheme.error else null,
                    widget = {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                        )
                    },
                    onClick = { navigator.push(FailedUpdatesRoute) },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_library_anime_categories),
                    subtitle = getCategoriesLabel(
                        allCategories = allAnimeCategories,
                        included = includedAnime,
                        excluded = excludedAnime,
                    ),
                    onClick = { showAnimeCategoriesDialog = true },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_settings_library_manga_categories),
                    subtitle = getCategoriesLabel(
                        allCategories = allMangaCategories,
                        included = includedManga,
                        excluded = excludedManga,
                    ),
                    onClick = { showMangaCategoriesDialog = true },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.autoUpdateMetadata,
                    title = stringResource(TLMR.strings.anitenshi_settings_library_refresh_metadata),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_library_refresh_metadata_summary),
                ),
                // AniTenshi: the choices read as a list under "Skip during updates"
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.autoUpdateMangaRestrictions,
                    entries = mapOf(
                        ENTRY_HAS_UNVIEWED to stringResource(TLMR.strings.anitenshi_settings_library_skip_unviewed),
                        ENTRY_NON_VIEWED to stringResource(TLMR.strings.anitenshi_settings_library_skip_not_started),
                        ENTRY_NON_COMPLETED to stringResource(TLMR.strings.anitenshi_settings_library_skip_completed),
                        ENTRY_OUTSIDE_RELEASE_PERIOD to
                            stringResource(TLMR.strings.anitenshi_settings_library_skip_release_period),
                    ),
                    title = stringResource(TLMR.strings.anitenshi_settings_library_skip),
                ),
                // AniTenshi: the number shows on the Anime and Manga buttons (there is no Updates button here)
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.newShowUpdatesCount,
                    title = stringResource(TLMR.strings.anitenshi_settings_library_updates_badge),
                ),
            ),
        )
    }

    /**
     * AniTenshi: the library settings used less often (round 5 of the settings texts). The marks for missing
     * chapters were among the manga settings, but they are for anime too; the hidden categories were in the
     * Categories group, the updates of a group of the library in the update group, the seasons in a group of their
     * own.
     */
    @Composable
    private fun getAdvancedGroup(
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_advanced),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.hideMissingChapters,
                    title = stringResource(TLMR.strings.anitenshi_settings_library_hide_missing),
                    subtitle = stringResource(TLMR.strings.anitenshi_settings_library_hide_missing_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.hideHiddenCategoriesSettings,
                    title = stringResource(TLMR.strings.anitenshi_settings_library_hide_hidden_categories),
                ),
                // SY -->
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.groupAnimeLibraryUpdateType,
                    title = stringResource(TLMR.strings.anitenshi_settings_library_group_updates_anime),
                    entries = mapOf(
                        AnimeGroupLibraryMode.GLOBAL to stringResource(
                            TLMR.strings.anitenshi_settings_library_group_updates_global,
                        ),
                        AnimeGroupLibraryMode.ALL_BUT_UNGROUPED to stringResource(
                            TLMR.strings.anitenshi_settings_library_group_updates_ungrouped,
                        ),
                        AnimeGroupLibraryMode.ALL to stringResource(
                            TLMR.strings.anitenshi_settings_library_group_updates_all,
                        ),
                    ),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.groupMangaLibraryUpdateType,
                    title = stringResource(TLMR.strings.anitenshi_settings_library_group_updates_manga),
                    entries = mapOf(
                        MangaGroupLibraryMode.GLOBAL to stringResource(
                            TLMR.strings.anitenshi_settings_library_group_updates_global,
                        ),
                        MangaGroupLibraryMode.ALL_BUT_UNGROUPED to stringResource(
                            TLMR.strings.anitenshi_settings_library_group_updates_ungrouped,
                        ),
                        MangaGroupLibraryMode.ALL to stringResource(
                            TLMR.strings.anitenshi_settings_library_group_updates_all,
                        ),
                    ),
                ),
                // SY <--
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.updateSeasonOnRefresh,
                    title = stringResource(TLMR.strings.anitenshi_settings_library_seasons_refresh),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.updateSeasonOnLibraryUpdate,
                    title = stringResource(TLMR.strings.anitenshi_settings_library_seasons_update),
                ),
            ),
        )
    }

    @Composable
    private fun getBehaviorGroup(
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_library_chapters_group),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.swipeChapterStartAction,
                    entries = mapOf(
                        LibraryPreferences.ChapterSwipeAction.Disabled to
                            stringResource(MR.strings.disabled),
                        LibraryPreferences.ChapterSwipeAction.ToggleBookmark to
                            stringResource(TLMR.strings.anitenshi_settings_library_swipe_bookmark),
                        LibraryPreferences.ChapterSwipeAction.ToggleRead to
                            stringResource(MR.strings.action_mark_as_read),
                        LibraryPreferences.ChapterSwipeAction.Download to
                            stringResource(MR.strings.action_download),
                    ),
                    title = stringResource(TLMR.strings.anitenshi_settings_library_chapter_swipe_start),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.swipeChapterEndAction,
                    entries = mapOf(
                        LibraryPreferences.ChapterSwipeAction.Disabled to
                            stringResource(MR.strings.disabled),
                        LibraryPreferences.ChapterSwipeAction.ToggleBookmark to
                            stringResource(TLMR.strings.anitenshi_settings_library_swipe_bookmark),
                        LibraryPreferences.ChapterSwipeAction.ToggleRead to
                            stringResource(MR.strings.action_mark_as_read),
                        LibraryPreferences.ChapterSwipeAction.Download to
                            stringResource(MR.strings.action_download),
                    ),
                    title = stringResource(TLMR.strings.anitenshi_settings_library_chapter_swipe_end),
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.markDuplicateReadChapterAsRead,
                    entries = mapOf(
                        MARK_DUPLICATE_CHAPTER_READ_EXISTING to
                            stringResource(TLMR.strings.anitenshi_settings_library_duplicate_chapters_read),
                        MARK_DUPLICATE_CHAPTER_READ_NEW to
                            stringResource(TLMR.strings.anitenshi_settings_library_duplicate_chapters_new),
                    ),
                    title = stringResource(TLMR.strings.anitenshi_settings_library_duplicate_chapters),
                ),
            ),
        )
    }

    @Composable
    private fun getAnimeBehaviorGroup(
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_settings_library_episodes_group),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.swipeEpisodeStartAction,
                    entries = mapOf(
                        LibraryPreferences.EpisodeSwipeAction.Disabled to
                            stringResource(MR.strings.disabled),
                        LibraryPreferences.EpisodeSwipeAction.ToggleBookmark to
                            stringResource(TLMR.strings.anitenshi_settings_library_swipe_bookmark),
                        LibraryPreferences.EpisodeSwipeAction.ToggleFillermark to
                            stringResource(TLMR.strings.anitenshi_settings_library_swipe_filler),
                        LibraryPreferences.EpisodeSwipeAction.ToggleSeen to
                            stringResource(AYMR.strings.action_mark_as_seen),
                        LibraryPreferences.EpisodeSwipeAction.Download to
                            stringResource(MR.strings.action_download),
                    ),
                    title = stringResource(TLMR.strings.anitenshi_settings_library_episode_swipe_start),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.swipeEpisodeEndAction,
                    entries = mapOf(
                        LibraryPreferences.EpisodeSwipeAction.Disabled to
                            stringResource(MR.strings.disabled),
                        LibraryPreferences.EpisodeSwipeAction.ToggleBookmark to
                            stringResource(TLMR.strings.anitenshi_settings_library_swipe_bookmark),
                        LibraryPreferences.EpisodeSwipeAction.ToggleFillermark to
                            stringResource(TLMR.strings.anitenshi_settings_library_swipe_filler),
                        LibraryPreferences.EpisodeSwipeAction.ToggleSeen to
                            stringResource(AYMR.strings.action_mark_as_seen),
                        LibraryPreferences.EpisodeSwipeAction.Download to
                            stringResource(MR.strings.action_download),
                    ),
                    title = stringResource(TLMR.strings.anitenshi_settings_library_episode_swipe_end),
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.markDuplicateSeenEpisodeAsSeen,
                    entries = mapOf(
                        MARK_DUPLICATE_EPISODE_SEEN_EXISTING to
                            stringResource(AYMR.strings.pref_mark_duplicate_seen_episode_seen_existing),
                        MARK_DUPLICATE_EPISODE_SEEN_NEW to
                            stringResource(TLMR.strings.anitenshi_settings_library_duplicate_episodes_new),
                    ),
                    title = stringResource(TLMR.strings.anitenshi_settings_library_duplicate_episodes),
                ),
            ),
        )
    }
}
