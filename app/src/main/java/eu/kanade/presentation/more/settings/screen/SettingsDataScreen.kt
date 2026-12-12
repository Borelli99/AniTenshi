package eu.kanade.presentation.more.settings.screen

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.net.toUri
import com.hippo.unifile.UniFile
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.data.StorageInfo
import eu.kanade.presentation.more.settings.screen.data.SyncSettingsSelector
import eu.kanade.presentation.more.settings.screen.data.rememberGoogleDriveOffered
import eu.kanade.presentation.more.settings.screen.data.rememberGoogleDriveSignIn
import eu.kanade.presentation.more.settings.widget.BasePreferenceWidget
import eu.kanade.presentation.more.settings.widget.PrefsHorizontalPadding
import eu.kanade.presentation.util.relativeTimeSpanString
import eu.kanade.tachiyomi.data.backup.create.BackupCreateJob
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreJob
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadCache
import eu.kanade.tachiyomi.data.export.ExportEntry
import eu.kanade.tachiyomi.data.export.ExportEntry.Companion.toExportEntry
import eu.kanade.tachiyomi.data.export.LibraryExporter
import eu.kanade.tachiyomi.data.export.LibraryExporter.ExportOptions
import eu.kanade.tachiyomi.data.sync.SyncDataJob
import eu.kanade.tachiyomi.data.sync.SyncManager
import eu.kanade.tachiyomi.data.sync.service.GoogleDriveService
import eu.kanade.tachiyomi.data.sync.service.GoogleDriveSyncService
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import logcat.LogPriority
import mihon.app.di.appGraph
import mihon.core.navigation.CreateBackupRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.RestoreBackupRoute
import mihon.core.navigation.StorageRoute
import mihon.core.navigation.SyncSettingsSelectorRoute
import mihon.core.navigation.SyncTriggerOptionsRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.Help
import mihon.icons.materialsymbols.rounded.Storage
import tachiyomi.core.common.i18n.pluralStringResource
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.storage.displayablePath
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.backup.service.BackupPreferences
import tachiyomi.domain.entries.anime.interactor.GetAnimeFavorites
import tachiyomi.domain.entries.manga.interactor.GetMangaFavorites
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.storage.service.StoragePreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Suppress("TooManyFunctions")
@Serializable
data object SettingsDataScreen : SearchableSettings {

    val restorePreferenceKeyString = MR.strings.label_backup
    const val HELP_URL = "https://aniyomi.org/docs/faq/storage"

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.label_data_storage

    @Composable
    override fun RowScope.AppBarAction() {
        val uriHandler = LocalUriHandler.current
        IconButton(onClick = { uriHandler.openUri(HELP_URL) }) {
            Icon(
                imageVector = MaterialSymbols.AutoMirroredRounded.Help,
                // AniTenshi: it opens the storage guide, not the tracking one
                contentDescription = stringResource(TLMR.strings.anitenshi_data_guide),
            )
        }
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val backupPreferences = remember { context.appGraph.backupPreferences }
        val storagePreferences = remember { context.appGraph.storagePreferences }

        val syncPreferences = remember { context.appGraph.syncPreferences }
        val syncService by syncPreferences.syncService().collectAsState()

        // AniTenshi: the sync comes right after backups, the settings used less often go in "Advanced"
        // at the bottom (settings texts, round 6)
        return listOf(
            getStorageLocationPref(storagePreferences = storagePreferences),
            Preference.PreferenceItem.InfoPreference(stringResource(TLMR.strings.anitenshi_data_folder_info)),
            getBackupAndRestoreGroup(backupPreferences = backupPreferences),
        ) + getSyncPreferences(syncPreferences = syncPreferences, syncService = syncService) + listOf(
            // AM (FILE_SIZE) -->
            getDataGroup(),
            getExportGroup(),
            getAdvancedGroup(storagePreferences = storagePreferences),
            // <-- AM (FILE_SIZE)
        )
    }

    @Composable
    fun storageLocationPicker(
        storageDirPref: tachiyomi.core.common.preference.Preference<String>,
    ): ManagedActivityResultLauncher<Uri?, Uri?> {
        val context = LocalContext.current

        return rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { uri ->
            if (uri != null) {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION

                // For some reason InkBook devices do not implement the SAF properly. Persistable URI grants do not
                // work. However, simply retrieving the URI and using it works fine for these devices. Access is not
                // revoked after the app is closed or the device is restarted.
                // This also holds for some Samsung devices. Thus, we simply execute inside of a try-catch block and
                // ignore the exception if it is thrown.
                try {
                    context.contentResolver.takePersistableUriPermission(uri, flags)
                } catch (e: SecurityException) {
                    logcat(LogPriority.ERROR, e)
                    // AniTenshi: the Italian text had typos
                    context.toast(TLMR.strings.anitenshi_data_folder_permission)
                }

                UniFile.fromUri(context, uri)?.let {
                    storageDirPref.set(it.uri.toString())
                }
            }
        }
    }

    /**
     * AniTenshi: the folder the system picker opens at, so it starts from the folder in use.
     * After a pick, UniFile saves the tree URI with its document ID (buildDocumentUriUsingTree), the form
     * EXTRA_INITIAL_URI asks for; a bare tree URI is completed the same way. Anything else (nothing saved,
     * the default folder in Android/data written as a file:// URI) gives null: the picker opens as before.
     */
    fun storageLocationInitialUri(storageDir: String): Uri? {
        val uri = storageDir.takeIf { it.isNotBlank() }?.toUri() ?: return null
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || !DocumentsContract.isTreeUri(uri)) return null
        return runCatching {
            val documentId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
                ?: DocumentsContract.getTreeDocumentId(uri)
            DocumentsContract.buildDocumentUriUsingTree(uri, documentId)
        }.getOrNull()
    }

    @Composable
    fun storageLocationText(
        storageDirPref: tachiyomi.core.common.preference.Preference<String>,
    ): String {
        val context = LocalContext.current
        val storageDir by storageDirPref.collectAsState()

        // AniTenshi: it's "the app folder" (also in the welcome guide, which uses this too)
        if (!storageDirPref.isSet()) {
            return stringResource(TLMR.strings.anitenshi_data_folder_none)
        }

        return remember(storageDir) {
            val file = UniFile.fromUri(context, storageDir.toUri())
            file?.displayablePath
        } ?: stringResource(TLMR.strings.anitenshi_data_folder_invalid, storageDir)
    }

    @Composable
    private fun getStorageLocationPref(
        storagePreferences: StoragePreferences,
    ): Preference.PreferenceItem.TextPreference {
        val context = LocalContext.current
        val pickStorageLocation = storageLocationPicker(storagePreferences.baseStorageDirectory)

        return Preference.PreferenceItem.TextPreference(
            title = stringResource(TLMR.strings.anitenshi_data_folder),
            subtitle = storageLocationText(storagePreferences.baseStorageDirectory),
            onClick = {
                try {
                    pickStorageLocation.launch(
                        storageLocationInitialUri(storagePreferences.baseStorageDirectory.get()),
                    )
                } catch (e: ActivityNotFoundException) {
                    context.toast(MR.strings.file_picker_error)
                }
            },
        )
    }

    @Composable
    private fun getBackupAndRestoreGroup(backupPreferences: BackupPreferences): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.current
        val lastAutoBackup by backupPreferences.lastAutoBackupTimestamp.collectAsState()

        val chooseBackup = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) {
            if (it == null) {
                // AniTenshi: the Italian text said the opposite ("the picker returned a file")
                context.toast(TLMR.strings.anitenshi_data_no_file_selected)
                return@rememberLauncherForActivityResult
            }

            try {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (e: SecurityException) {
                logcat(LogPriority.ERROR, e)
            }

            navigator.push(RestoreBackupRoute(it.toString()))
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_backup),
            preferenceItems = listOf(
                // Manual actions
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(restorePreferenceKeyString),
                ) {
                    BasePreferenceWidget(
                        subcomponent = {
                            MultiChoiceSegmentedButtonRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(intrinsicSize = IntrinsicSize.Min)
                                    .padding(horizontal = PrefsHorizontalPadding),
                            ) {
                                SegmentedButton(
                                    modifier = Modifier.fillMaxHeight(),
                                    checked = false,
                                    onCheckedChange = { navigator.push(CreateBackupRoute) },
                                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                                ) {
                                    Text(stringResource(MR.strings.pref_create_backup))
                                }
                                SegmentedButton(
                                    modifier = Modifier.fillMaxHeight(),
                                    checked = false,
                                    onCheckedChange = {
                                        if (!BackupRestoreJob.isRunning(context.workManager)) {
                                            if (DeviceUtil.isMiui && DeviceUtil.isMiuiOptimizationDisabled()) {
                                                // AniTenshi: the same text as in the backup pages
                                                context.toast(TLMR.strings.anitenshi_backup_miui_warning)
                                            }
                                            chooseBackup.launch(arrayOf("*/*"))
                                        } else {
                                            context.toast(MR.strings.restore_in_progress)
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                                ) {
                                    Text(stringResource(MR.strings.pref_restore_backup))
                                }
                            }
                        },
                    )
                },

                // Automatic backups
                Preference.PreferenceItem.ListPreference(
                    preference = backupPreferences.backupInterval,
                    entries = mapOf(
                        0 to stringResource(MR.strings.off),
                        6 to stringResource(MR.strings.update_6hour),
                        12 to stringResource(MR.strings.update_12hour),
                        24 to stringResource(MR.strings.update_24hour),
                        48 to stringResource(MR.strings.update_48hour),
                        168 to stringResource(MR.strings.update_weekly),
                    ),
                    title = stringResource(TLMR.strings.anitenshi_data_backup_interval),
                    onValueChanged = {
                        BackupCreateJob.setupTask(context, it)
                        true
                    },
                ),
                Preference.PreferenceItem.InfoPreference(
                    stringResource(TLMR.strings.anitenshi_data_backup_info) +
                        "\n\n" +
                        stringResource(MR.strings.last_auto_backup_info, relativeTimeSpanString(lastAutoBackup)),
                ),
            ),
        )
    }

    @Composable
    private fun getDataGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.current
        val scope = rememberCoroutineScope()

        val chapterCache = remember { context.appGraph.chapterCache }
        var cacheReadableSizeSema by remember { mutableIntStateOf(0) }
        val cacheReadableSize by produceState("", cacheReadableSizeSema) {
            value = chapterCache.readableSize()
        }

        return Preference.PreferenceGroup(
            // AniTenshi: «Spazio», not «Archiviazione utilizzata»
            title = stringResource(TLMR.strings.anitenshi_data_group_space),
            preferenceItems = listOf(
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(MR.strings.pref_storage_usage),
                ) {
                    BasePreferenceWidget(
                        subcomponent = {
                            StorageInfo(
                                modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
                            )
                        },
                    )
                },

                Preference.PreferenceItem.TextPreference(
                    // AniTenshi: the "Downloaded" page took the place of Storage; the subtitle says what it shows
                    title = stringResource(TLMR.strings.anitenshi_downloaded_title),
                    subtitle = stringResource(TLMR.strings.anitenshi_data_storage_summary),
                    icon = MaterialSymbols.Rounded.Storage,
                    onClick = {
                        navigator.push(StorageRoute)
                    },
                ),

                // AniTenshi: ChapterCache only holds manga pages (page lists and images), never episodes,
                // so the texts say so; what it clears stays the same
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_data_clear_cache),
                    subtitle = stringResource(TLMR.strings.anitenshi_data_cache_used, cacheReadableSize),
                    onClick = {
                        scope.launchNonCancellable {
                            try {
                                val deletedFiles = chapterCache.clear()
                                withUIContext {
                                    context.toast(
                                        context.pluralStringResource(
                                            TLMR.plurals.anitenshi_data_cache_cleared,
                                            deletedFiles,
                                            deletedFiles,
                                        ),
                                    )
                                    cacheReadableSizeSema++
                                }
                            } catch (e: Throwable) {
                                logcat(LogPriority.ERROR, e)
                                withUIContext { context.toast(TLMR.strings.anitenshi_data_cache_clear_error) }
                            }
                        }
                    },
                ),
            ),
        )
    }

    // AniTenshi: the two settings used less often, at the bottom of the page (settings texts, round 6)
    @Composable
    private fun getAdvancedGroup(storagePreferences: StoragePreferences): Preference.PreferenceGroup {
        val context = LocalContext.current
        val libraryPreferences = remember { context.appGraph.libraryPreferences }

        // AM (FILE_SIZE) -->
        LaunchedEffect(Unit) {
            storagePreferences.showEpisodeFileSize.changes()
                .drop(1)
                .collectLatest { value ->
                    if (value) {
                        context.appGraph.animeDownloadCache.invalidateCache()
                    }
                }
        }
        // <-- AM (FILE_SIZE)

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_advanced),
            preferenceItems = listOf(
                // AM (FILE_SIZE) -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = storagePreferences.showEpisodeFileSize,
                    title = stringResource(TLMR.strings.anitenshi_data_episode_file_size),
                    subtitle = stringResource(TLMR.strings.anitenshi_data_episode_file_size_summary),
                ),
                // <-- AM (FILE_SIZE)
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.autoClearItemCache,
                    title = stringResource(TLMR.strings.anitenshi_data_clear_cache_on_launch),
                ),
            ),
        )
    }

    @Composable
    private fun getExportGroup(): Preference.PreferenceGroup {
        var showDialog by remember { mutableStateOf(false) }
        var exportOptions by remember {
            mutableStateOf(
                ExportOptions(
                    includeTitle = true,
                    includeType = true,
                    includeAuthor = true,
                    includeArtist = true,
                ),
            )
        }

        val context = LocalContext.current
        val scope = rememberCoroutineScope()

        val getAnimeFavorites = remember { context.appGraph.getAnimeFavorites }
        val getMangaFavorites = remember { context.appGraph.getMangaFavorites }

        var favorites by remember { mutableStateOf<List<ExportEntry>>(emptyList()) }
        LaunchedEffect(Unit) {
            favorites = getAnimeFavorites.await().map { it.toExportEntry() } +
                getMangaFavorites.await().map { it.toExportEntry() }
        }

        val saveFileLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri ->
            uri?.let {
                scope.launch {
                    LibraryExporter.exportToCsv(
                        context = context,
                        uri = it,
                        favorites = favorites,
                        options = exportOptions,
                        onExportComplete = {
                            scope.launch(Dispatchers.Main) {
                                context.toast(TLMR.strings.anitenshi_data_library_exported)
                            }
                        },
                    )
                }
            }
        }

        if (showDialog) {
            ColumnSelectionDialog(
                options = exportOptions,
                onConfirm = { options ->
                    exportOptions = options
                    // AniTenshi: the suggested name still said "animetail"
                    saveFileLauncher.launch("anitenshi_library.csv")
                },
                onDismissRequest = { showDialog = false },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.export),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(TLMR.strings.anitenshi_data_export_library),
                    subtitle = stringResource(TLMR.strings.anitenshi_data_export_library_summary),
                    onClick = { showDialog = true },
                ),
            ),
        )
    }

    @Composable
    private fun ColumnSelectionDialog(
        options: ExportOptions,
        onConfirm: (ExportOptions) -> Unit,
        onDismissRequest: () -> Unit,
    ) {
        var titleSelected by remember { mutableStateOf(options.includeTitle) }
        var typeSelected by remember { mutableStateOf(options.includeType) }
        var authorSelected by remember { mutableStateOf(options.includeAuthor) }
        var artistSelected by remember { mutableStateOf(options.includeArtist) }

        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = {
                Text(text = stringResource(MR.strings.migration_dialog_what_to_include))
            },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = titleSelected,
                            onCheckedChange = { checked ->
                                titleSelected = checked
                                if (!checked) {
                                    authorSelected = false
                                    artistSelected = false
                                    typeSelected = false
                                }
                            },
                        )
                        Text(text = stringResource(MR.strings.title))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = typeSelected,
                            onCheckedChange = { typeSelected = it },
                            enabled = titleSelected,
                        )
                        Text(text = stringResource(AYMR.strings.type))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = authorSelected,
                            onCheckedChange = { authorSelected = it },
                            enabled = titleSelected,
                        )
                        Text(text = stringResource(MR.strings.author))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = artistSelected,
                            onCheckedChange = { artistSelected = it },
                            enabled = titleSelected,
                        )
                        Text(text = stringResource(MR.strings.artist))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onConfirm(
                            ExportOptions(
                                includeTitle = titleSelected,
                                includeType = typeSelected,
                                includeAuthor = authorSelected,
                                includeArtist = artistSelected,
                            ),
                        )
                        onDismissRequest()
                    },
                ) {
                    Text(text = stringResource(MR.strings.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRequest) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            },
        )
    }

    // AniTenshi: two groups (settings texts, round 6). "Sync" holds the service, its account rows (they sat in a
    // card without a title) and "Sync now"; "Automatic sync" holds when and how often. Only the layout changes:
    // what gets synced, and when, stays the same.
    @Composable
    private fun getSyncPreferences(syncPreferences: SyncPreferences, syncService: Int): List<Preference> {
        val syncServiceType = SyncManager.SyncService.fromInt(syncService)
        val serviceOn = syncServiceType != SyncManager.SyncService.NONE
        // AniTenshi: Google Drive is offered where it can be connected (Google Play services, or a code with the TV
        // client), or when it is already the chosen service, so it can still be changed
        val offerGoogleDrive =
            rememberGoogleDriveOffered() || syncServiceType == SyncManager.SyncService.GOOGLE_DRIVE

        val syncGroup = Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_data_group_sync),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    preference = syncPreferences.syncService(),
                    title = stringResource(TLMR.strings.pref_sync_service),
                    entries = buildMap {
                        put(SyncManager.SyncService.NONE.value, stringResource(MR.strings.off))
                        put(SyncManager.SyncService.SYNCYOMI.value, stringResource(TLMR.strings.syncyomi))
                        if (offerGoogleDrive) {
                            put(SyncManager.SyncService.GOOGLE_DRIVE.value, stringResource(TLMR.strings.google_drive))
                        }
                    },
                    onValueChanged = { true },
                ),
            ) + getBasePreferences(syncServiceType, syncPreferences) +
                listOfNotNull(getSyncNowPref().takeIf { serviceOn }),
        )

        return if (serviceOn) {
            listOf(syncGroup, getAutomaticSyncGroup(syncPreferences))
        } else {
            listOf(syncGroup)
        }
    }

    @Composable
    private fun getBasePreferences(
        syncServiceType: SyncManager.SyncService,
        syncPreferences: SyncPreferences,
    ): List<Preference.PreferenceItem<out Any>> {
        return when (syncServiceType) {
            SyncManager.SyncService.NONE -> emptyList()
            SyncManager.SyncService.SYNCYOMI -> getSelfHostPreferences(syncPreferences)
            SyncManager.SyncService.GOOGLE_DRIVE -> getGoogleDrivePreferences(syncPreferences)
        }
    }

    @Composable
    private fun getGoogleDrivePreferences(
        syncPreferences: SyncPreferences,
    ): List<Preference.PreferenceItem<out Any>> {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        // AniTenshi: the row follows the account: "Accedi" until signed in, then "Connesso" with "Disconnetti"
        val connected by syncPreferences.googleDriveConnected().collectAsState()
        val account by syncPreferences.googleDriveAccount().collectAsState()
        // AniTenshi: sign-in built into Android (Google Play services), no key inside the app
        val signInToGoogleDrive = rememberGoogleDriveSignIn()
        var showSignOutDialog by remember { mutableStateOf(false) }

        if (showSignOutDialog) {
            AlertDialog(
                onDismissRequest = { showSignOutDialog = false },
                title = { Text(text = stringResource(TLMR.strings.anitenshi_google_drive_sign_out_title)) },
                text = { Text(text = stringResource(TLMR.strings.anitenshi_google_drive_sign_out_message)) },
                dismissButton = {
                    TextButton(onClick = { showSignOutDialog = false }) {
                        Text(text = stringResource(MR.strings.action_cancel))
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showSignOutDialog = false
                            scope.launch {
                                GoogleDriveService(context).signOut()
                                withUIContext { context.toast(TLMR.strings.anitenshi_google_drive_signed_out) }
                            }
                        },
                    ) {
                        Text(text = stringResource(TLMR.strings.anitenshi_google_drive_sign_out))
                    }
                },
            )
        }

        val accountPreference = if (connected) {
            Preference.PreferenceItem.TextPreference(
                title = stringResource(TLMR.strings.anitenshi_google_drive_connected),
                // The account it is connected with, when known
                subtitle = account.ifBlank { stringResource(TLMR.strings.anitenshi_google_drive_connected_summary) },
                widget = {
                    TextButton(onClick = { showSignOutDialog = true }) {
                        Text(text = stringResource(TLMR.strings.anitenshi_google_drive_sign_out))
                    }
                },
            )
        } else {
            Preference.PreferenceItem.TextPreference(
                title = stringResource(TLMR.strings.anitenshi_data_drive_sign_in),
                onClick = signInToGoogleDrive,
            )
        }

        // AniTenshi: deleting the data on Drive only works while connected, so the row shows only then
        val purgePreference = getGoogleDrivePurge()
        return listOfNotNull(
            accountPreference,
            purgePreference.takeIf { connected },
        )
    }

    @Composable
    private fun getGoogleDrivePurge(): Preference.PreferenceItem.TextPreference {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val googleDriveSync = remember {
            val appGraph = context.appGraph
            GoogleDriveSyncService(context, appGraph.json, appGraph.syncPreferences, appGraph.protoBuf)
        }
        var showPurgeDialog by remember { mutableStateOf(false) }

        if (showPurgeDialog) {
            PurgeConfirmationDialog(
                onConfirm = {
                    showPurgeDialog = false
                    scope.launch {
                        val result = googleDriveSync.deleteSyncDataFromGoogleDrive()
                        when (result) {
                            GoogleDriveSyncService.DeleteSyncDataStatus.NOT_INITIALIZED -> context.toast(
                                TLMR.strings.google_drive_not_signed_in,
                                duration = 5000,
                            )

                            // AniTenshi: plainer messages; the Italian "purged" one said "sync the deleted data"
                            GoogleDriveSyncService.DeleteSyncDataStatus.NO_FILES -> context.toast(
                                TLMR.strings.anitenshi_data_drive_purge_nothing,
                                duration = 5000,
                            )

                            GoogleDriveSyncService.DeleteSyncDataStatus.SUCCESS -> context.toast(
                                TLMR.strings.anitenshi_data_drive_purge_done,
                                duration = 5000,
                            )

                            GoogleDriveSyncService.DeleteSyncDataStatus.ERROR -> context.toast(
                                TLMR.strings.anitenshi_data_drive_purge_error,
                                duration = 10000,
                            )
                        }
                    }
                },
                onDismissRequest = { showPurgeDialog = false },
            )
        }

        return Preference.PreferenceItem.TextPreference(
            title = stringResource(TLMR.strings.anitenshi_data_drive_purge),
            subtitle = stringResource(TLMR.strings.anitenshi_data_drive_purge_summary),
            onClick = { showPurgeDialog = true },
        )
    }

    @Composable
    private fun PurgeConfirmationDialog(
        onConfirm: () -> Unit,
        onDismissRequest: () -> Unit,
    ) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            // AniTenshi: says what gets deleted and what stays; the button says what it does
            title = { Text(text = stringResource(TLMR.strings.anitenshi_data_drive_purge_title)) },
            text = { Text(text = stringResource(TLMR.strings.anitenshi_data_drive_purge_message)) },
            dismissButton = {
                TextButton(onClick = onDismissRequest) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            },
            confirmButton = {
                TextButton(onClick = onConfirm) {
                    Text(text = stringResource(MR.strings.action_delete))
                }
            },
        )
    }

    @Composable
    private fun getSelfHostPreferences(syncPreferences: SyncPreferences): List<Preference.PreferenceItem<out Any>> {
        val scope = rememberCoroutineScope()
        return listOf(
            // AniTenshi: «Indirizzo del server» instead of «Host»
            Preference.PreferenceItem.EditTextPreference(
                title = stringResource(TLMR.strings.anitenshi_data_syncyomi_host),
                subtitle = stringResource(TLMR.strings.anitenshi_data_syncyomi_host_summary),
                preference = syncPreferences.clientHost(),
                onValueChanged = { newValue ->
                    scope.launch {
                        // Trim spaces at the beginning and end, then remove trailing slash if present
                        val trimmedValue = newValue.trim()
                        val modifiedValue = trimmedValue.trimEnd { it == '/' }
                        syncPreferences.clientHost().set(modifiedValue)
                    }
                    true
                },
            ),
            Preference.PreferenceItem.EditTextPreference(
                title = stringResource(TLMR.strings.pref_sync_api_key),
                subtitle = stringResource(TLMR.strings.anitenshi_data_syncyomi_key_summary),
                preference = syncPreferences.clientAPIKey(),
            ),
        )
    }

    // AniTenshi: a row of the "Sync" group; the "Sync Actions" group is gone and "When to sync" went to
    // "Automatic sync"
    @Composable
    private fun getSyncNowPref(): Preference.PreferenceItem.TextPreference {
        val navigator = LocalNavigator.current
        return Preference.PreferenceItem.TextPreference(
            title = stringResource(TLMR.strings.pref_sync_now),
            subtitle = stringResource(TLMR.strings.anitenshi_data_sync_now_summary),
            onClick = {
                navigator.push(SyncSettingsSelectorRoute)
            },
        )
    }

    @Composable
    private fun getSyncOptionsPref(): Preference.PreferenceItem.TextPreference {
        val navigator = LocalNavigator.current
        return Preference.PreferenceItem.TextPreference(
            // AniTenshi: clearer name than "Crea trigger di sincronizzazione"
            title = stringResource(TLMR.strings.anitenshi_sync_triggers),
            subtitle = stringResource(TLMR.strings.anitenshi_sync_triggers_summary),
            onClick = { navigator.push(SyncTriggerOptionsRoute) },
        )
    }

    @Composable
    @Suppress("MagicNumber")
    private fun getAutomaticSyncGroup(syncPreferences: SyncPreferences): Preference.PreferenceGroup {
        val context = LocalContext.current
        val syncIntervalPref = syncPreferences.syncInterval()
        val lastSync by syncPreferences.lastSyncTimestamp().collectAsState()
        val lastSyncError by syncPreferences.lastSyncError().collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(TLMR.strings.anitenshi_data_group_auto_sync),
            preferenceItems = listOfNotNull(
                // AniTenshi: when the app syncs by itself, then how often
                getSyncOptionsPref(),
                Preference.PreferenceItem.ListPreference(
                    preference = syncIntervalPref,
                    title = stringResource(TLMR.strings.anitenshi_data_sync_interval),
                    entries = mapOf(
                        0 to stringResource(MR.strings.off),
                        30 to stringResource(TLMR.strings.update_30min),
                        60 to stringResource(TLMR.strings.update_1hour),
                        180 to stringResource(TLMR.strings.update_3hour),
                        360 to stringResource(MR.strings.update_6hour),
                        720 to stringResource(MR.strings.update_12hour),
                        1440 to stringResource(MR.strings.update_24hour),
                        2880 to stringResource(MR.strings.update_48hour),
                        10080 to stringResource(MR.strings.update_weekly),
                    ),
                    onValueChanged = {
                        SyncDataJob.setupTask(context, it)
                        true
                    },
                ),
                Preference.PreferenceItem.InfoPreference(
                    stringResource(TLMR.strings.anitenshi_data_last_sync, relativeTimeSpanString(lastSync)),
                ),
                // AniTenshi: why the latest sync failed; automatic syncs fail quietly, so it's said here
                lastSyncError.takeIf { it.isNotBlank() }?.let { reason ->
                    Preference.PreferenceItem.InfoPreference(
                        stringResource(TLMR.strings.anitenshi_sync_last_error, reason),
                    )
                },
            ),
        )
    }
}
