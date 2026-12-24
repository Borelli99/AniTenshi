// AM (DISCORD) -->
package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.util.fastMap
import eu.kanade.domain.connections.service.ConnectionsPreferences
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.widget.TriStateListDialog
import eu.kanade.tachiyomi.R
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.SettingsDiscordAccountsRoute
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.presentation.core.util.rememberTelevisionTextField

@Serializable
data object SettingsDiscordScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    // AniTenshi: the page is about Discord (it was titled "Connections"). The "?" button is gone: it opened
    // Tachiyomi's tracking guide, which says nothing about Discord.
    override fun getTitleRes() = TLMR.strings.connections_discord

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val navigator = LocalNavigator.current
        val appGraph = remember(context) { context.appGraph }
        val connectionsPreferences = remember { appGraph.connectionsPreferences }
        val connectionsManager = remember { appGraph.connectionsManager }
        val enableDRPCPref = connectionsPreferences.enableDiscordRPC()
        val useChapterTitlesPref = connectionsPreferences.useChapterTitles()
        val discordRPCStatus = connectionsPreferences.discordRPCStatus()
        val customMessagePref = connectionsPreferences.discordCustomMessage()
        val showProgressPref = connectionsPreferences.discordShowProgress()
        val showTimestampPref = connectionsPreferences.discordShowTimestamp()
        val showButtonsPref = connectionsPreferences.discordShowButtons()
        val showDownloadButtonPref = connectionsPreferences.discordShowDownloadButton()
        val showDiscordButtonPref = connectionsPreferences.discordShowDiscordButton()

        val enableDRPC by enableDRPCPref.collectAsState()
        val showProgress by showProgressPref.collectAsState()
        val showButtons by showButtonsPref.collectAsState()

        // The account in use, by name, under "Discord Accounts"
        val accountsJson by connectionsPreferences.discordAccounts().collectAsState()
        val activeAccountName = remember(accountsJson) {
            connectionsManager.discord.getAccounts().firstOrNull { it.isActive }?.username
        }

        var dialog by remember { mutableStateOf<Any?>(null) }
        dialog?.run {
            when (this) {
                is LogoutConnectionsDialog -> {
                    // AniTenshi: "Cancel" turned Rich Presence off too; now only the real logout does
                    ConnectionsLogoutDialog(
                        service = service,
                        onDismissRequest = { dialog = null },
                        onLogout = { enableDRPCPref.set(false) },
                    )
                }
            }
        }

        var showCustomMessageDialog by rememberSaveable { mutableStateOf(false) }
        var tempCustomMessage by rememberSaveable { mutableStateOf(customMessagePref.get()) }

        if (showCustomMessageDialog) {
            AlertDialog(
                onDismissRequest = {
                    showCustomMessageDialog = false
                    tempCustomMessage = customMessagePref.get()
                },
                title = { Text(stringResource(R.string.anitenshi_settings_discord_custom_message)) },
                text = {
                    Column {
                        // On a TV the arrows move past the field, OK writes in it
                        val television = rememberTelevisionTextField()
                        OutlinedTextField(
                            value = tempCustomMessage,
                            onValueChange = { tempCustomMessage = it },
                            label = {
                                Text(stringResource(R.string.anitenshi_settings_discord_custom_message_summary))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(television.modifier),
                            interactionSource = television.interactionSource,
                            singleLine = true,
                        )
                        TextButton(
                            onClick = {
                                customMessagePref.delete()
                                tempCustomMessage = ""
                            },
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text(stringResource(R.string.action_reset))
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            customMessagePref.set(tempCustomMessage)
                            showCustomMessageDialog = false
                        },
                    ) {
                        Text(stringResource(android.R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showCustomMessageDialog = false
                            tempCustomMessage = customMessagePref.get()
                        },
                    ) {
                        Text(stringResource(android.R.string.cancel))
                    }
                },
            )
        }

        // AniTenshi: clearer texts (round 7 of the settings texts). Groups: the account and the main switch
        // at the top, then what people see, privacy, and the rare settings in "Advanced".
        return listOf(
            Preference.PreferenceItem.TextPreference(
                title = stringResource(R.string.discord_accounts),
                subtitle = activeAccountName,
                onClick = { navigator.push(SettingsDiscordAccountsRoute) },
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = enableDRPCPref,
                title = stringResource(R.string.anitenshi_settings_discord_rpc),
                subtitle = stringResource(R.string.anitenshi_settings_discord_rpc_summary),
            ),
            Preference.PreferenceGroup(
                title = stringResource(R.string.anitenshi_settings_discord_what_group),
                enabled = enableDRPC,
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(R.string.anitenshi_settings_discord_custom_message),
                        subtitle = stringResource(R.string.anitenshi_settings_discord_custom_message_summary),
                        onClick = { showCustomMessageDialog = true },
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = showProgressPref,
                        title = stringResource(R.string.anitenshi_settings_discord_progress),
                        subtitle = stringResource(R.string.anitenshi_settings_discord_progress_summary),
                    ),
                    // The names go in the same line as the progress (DiscordRPCService): without it they can't show.
                    Preference.PreferenceItem.SwitchPreference(
                        preference = useChapterTitlesPref,
                        title = stringResource(R.string.anitenshi_settings_discord_names),
                        subtitle = stringResource(R.string.anitenshi_settings_discord_names_summary),
                        enabled = showProgress,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = showTimestampPref,
                        title = stringResource(R.string.anitenshi_settings_discord_time),
                        subtitle = stringResource(R.string.anitenshi_settings_discord_time_summary),
                    ),
                ),
            ),
            getRPCIncognitoGroup(
                connectionsPreferences = connectionsPreferences,
                enabled = enableDRPC,
            ),
            Preference.PreferenceGroup(
                title = stringResource(R.string.pref_category_advanced),
                enabled = enableDRPC,
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.ListPreference(
                        preference = discordRPCStatus,
                        title = stringResource(R.string.anitenshi_settings_discord_status),
                        entries = persistentMapOf(
                            -1 to stringResource(R.string.anitenshi_settings_discord_dnd),
                            0 to stringResource(R.string.pref_discord_idle),
                            1 to stringResource(R.string.pref_discord_online),
                        ),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = showButtonsPref,
                        title = stringResource(R.string.anitenshi_settings_discord_buttons),
                        subtitle = stringResource(R.string.anitenshi_settings_discord_buttons_summary),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = showDownloadButtonPref,
                        title = stringResource(R.string.anitenshi_settings_discord_download_button),
                        enabled = showButtons,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = showDiscordButtonPref,
                        title = stringResource(R.string.anitenshi_settings_discord_server_button),
                        enabled = showButtons,
                    ),
                ),
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(R.string.anitenshi_settings_discord_log_out),
                onClick = { dialog = LogoutConnectionsDialog(connectionsManager.discord) },
            ),
        )
    }

    @Composable
    private fun getRPCIncognitoGroup(
        connectionsPreferences: ConnectionsPreferences,
        enabled: Boolean,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val getAnimeCategories = remember { context.appGraph.getAnimeCategories }
        val allAnimeCategories by getAnimeCategories.subscribe().collectAsState(
            initial = runBlocking { getAnimeCategories.await() },
        )
        // AniTenshi: the manga categories have their own setting (manga were checked against the anime ones)
        val getMangaCategories = remember { context.appGraph.getMangaCategories }
        val allMangaCategories by getMangaCategories.subscribe().collectAsState(
            initial = runBlocking { getMangaCategories.await() },
        )

        val discordRPCIncognitoPref = connectionsPreferences.discordRPCIncognito()
        val discordRPCIncognitoCategoriesPref = connectionsPreferences.discordRPCIncognitoCategories()
        val discordRPCIncognitoMangaCategoriesPref = connectionsPreferences.discordRPCIncognitoMangaCategories()

        val includedAnime by discordRPCIncognitoCategoriesPref.collectAsState()
        val includedManga by discordRPCIncognitoMangaCategoriesPref.collectAsState()
        var showAnimeDialog by rememberSaveable { mutableStateOf(false) }
        var showMangaDialog by rememberSaveable { mutableStateOf(false) }
        if (showAnimeDialog) {
            TriStateListDialog(
                title = stringResource(R.string.anitenshi_settings_discord_anime_categories),
                message = stringResource(R.string.anitenshi_settings_discord_categories_details),
                items = allAnimeCategories,
                initialChecked = includedAnime.mapNotNull { id -> allAnimeCategories.find { it.id.toString() == id } },
                initialInversed = includedAnime.mapNotNull { allAnimeCategories.find { false } },
                itemLabel = { it.visualName },
                onDismissRequest = { showAnimeDialog = false },
                onValueChanged = { newIncluded, _ ->
                    discordRPCIncognitoCategoriesPref.set(
                        newIncluded.fastMap { it.id.toString() }
                            .toSet(),
                    )
                    showAnimeDialog = false
                },
                onlyChecked = true,
            )
        }
        if (showMangaDialog) {
            TriStateListDialog(
                title = stringResource(R.string.anitenshi_settings_discord_manga_categories),
                message = stringResource(R.string.anitenshi_settings_discord_categories_details),
                items = allMangaCategories,
                initialChecked = includedManga.mapNotNull { id -> allMangaCategories.find { it.id.toString() == id } },
                initialInversed = emptyList(),
                itemLabel = { it.visualName },
                onDismissRequest = { showMangaDialog = false },
                onValueChanged = { newIncluded, _ ->
                    discordRPCIncognitoMangaCategoriesPref.set(
                        newIncluded.fastMap { it.id.toString() }
                            .toSet(),
                    )
                    showMangaDialog = false
                },
                onlyChecked = true,
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(R.string.anitenshi_settings_discord_privacy_group),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = discordRPCIncognitoPref,
                    title = stringResource(R.string.anitenshi_settings_discord_hide_titles),
                    subtitle = stringResource(R.string.anitenshi_settings_discord_hide_titles_summary),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(R.string.anitenshi_settings_discord_anime_categories),
                    subtitle = getCategoriesLabel(
                        allCategories = allAnimeCategories,
                        included = includedAnime,
                    ),
                    onClick = { showAnimeDialog = true },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(R.string.anitenshi_settings_discord_manga_categories),
                    subtitle = getCategoriesLabel(
                        allCategories = allMangaCategories,
                        included = includedManga,
                    ),
                    onClick = { showMangaDialog = true },
                ),
            ),
            enabled = enabled,
        )
    }
}
// <-- AM (DISCORD)
