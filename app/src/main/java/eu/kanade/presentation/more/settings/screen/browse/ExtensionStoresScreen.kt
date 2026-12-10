package eu.kanade.presentation.more.settings.screen.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.ResultEffect
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.presentation.more.settings.screen.browse.components.ExtensionStoreConfirmDialog
import eu.kanade.presentation.more.settings.screen.browse.components.ExtensionStoreCreateDialog
import eu.kanade.presentation.more.settings.screen.browse.components.ExtensionStoreDeleteDialog
import eu.kanade.presentation.more.settings.screen.browse.components.ExtensionStoresScreen
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.toast
import mihon.core.navigation.LocalNavigator
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen

data class ExtensionStoreDeepLinkEvent(val url: String)

@Composable
fun ExtensionStoresScreen(
    isManga: Boolean,
    // AniTenshi: opened from the "Add a repo" button
    openCreate: Boolean = false,
) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current

    val viewModel = assistedMetroViewModel<ExtensionStoresViewModel, ExtensionStoresViewModel.Factory> {
        create(isManga)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    ResultEffect<ExtensionStoreDeepLinkEvent> {
        viewModel.addFromDeeplink(it.url)
    }

    // AniTenshi: a repo of the other kind was added to the other list, so it does not show up here
    LaunchedEffect(viewModel) {
        viewModel.addedToOtherList.collect { toManga ->
            context.toast(
                if (toManga) TLMR.strings.anitenshi_repo_added_to_manga else TLMR.strings.anitenshi_repo_added_to_anime,
            )
        }
    }

    // Opened from the "Add a repo" button: go straight to the add dialog, only once.
    var createShown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openCreate) {
        if (openCreate && !createShown) {
            createShown = true
            viewModel.showDialog(ExtensionStoreDialog.Create())
        }
    }

    if (state is ExtensionStoreScreenState.Loading) {
        LoadingScreen()
        return
    }

    val successState = state as ExtensionStoreScreenState.Success

    ExtensionStoresScreen(
        state = successState,
        title = stringResource(
            if (isManga) AYMR.strings.label_manga_extension_repos else AYMR.strings.label_anime_extension_repos,
        ),
        onClickCreate = { viewModel.showDialog(ExtensionStoreDialog.Create()) },
        onCopy = { context.copyToClipboard(it.indexUrl, it.indexUrl) },
        onOpenWebsite = { it.contact.website.let(context::openInBrowser) },
        onOpenDiscord = { it.contact.discord?.let(context::openInBrowser) },
        onClickDelete = { viewModel.showDialog(ExtensionStoreDialog.Delete(it)) },
        onClickEnable = {
            viewModel.enableRepo(it)
            context.toast(TLMR.strings.anitenshi_repo_refresh_extensions)
        },
        onClickDisable = {
            viewModel.disableRepo(it)
            context.toast(TLMR.strings.anitenshi_repo_refresh_extensions)
        },
        onClickRefresh = { viewModel.refreshRepos() },
        navigateUp = navigator::pop,
    )

    when (val dialog = successState.dialog) {
        null -> {}

        is ExtensionStoreDialog.Create -> {
            ExtensionStoreCreateDialog(
                onDismissRequest = viewModel::dismissDialog,
                onCreate = { viewModel.createRepo(it) },
                storeIndexUrls = successState.stores.map { it.indexUrl }.toSet(),
                processing = dialog.processing,
                failed = dialog.failed,
                wrongList = dialog.wrongList,
                onAddToOtherList = viewModel::addToOtherList,
            )
        }

        is ExtensionStoreDialog.Delete -> {
            ExtensionStoreDeleteDialog(
                onDismissRequest = viewModel::dismissDialog,
                onDelete = { viewModel.deleteRepo(dialog.store.indexUrl) },
                storeName = dialog.store.name,
                storeIndexUrl = dialog.store.indexUrl,
            )
        }

        is ExtensionStoreDialog.Confirm -> {
            ExtensionStoreConfirmDialog(
                onDismissRequest = viewModel::dismissDialog,
                onCreate = { viewModel.createRepo(dialog.url) },
                storeIndexUrl = dialog.url,
                storeAlreadyExists = dialog.alreadyExists,
                processing = dialog.processing,
                failed = dialog.failed,
                wrongList = dialog.wrongList,
                onAddToOtherList = viewModel::addToOtherList,
            )
        }
    }
}
