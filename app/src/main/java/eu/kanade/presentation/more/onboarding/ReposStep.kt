package eu.kanade.presentation.more.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.more.settings.screen.browse.components.ExtensionStoreDeleteDialog
import eu.kanade.presentation.more.settings.screen.browse.components.ExtensionStoreWrongList
import eu.kanade.presentation.more.settings.screen.browse.components.addToOtherListLabel
import eu.kanade.tachiyomi.ui.more.OnboardingReposViewModel
import mihon.domain.extension.model.ExtensionStore
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * AniTenshi: add an anime repo and, if wanted, a manga repo, so the extensions are there right away.
 * Both are optional: the step can be skipped. A repo added by mistake can be removed again.
 */
internal class ReposStep : OnboardingStep {

    /** True once at least one repo exists; until then only "Skip for now" moves on. */
    var hasRepos by mutableStateOf(false)
        private set

    // AniTenshi: "Next" with no repo went on as if one had been added; now it waits for one
    override val isComplete: Boolean
        get() = hasRepos

    @Composable
    override fun Content() {
        val viewModel = metroViewModel<OnboardingReposViewModel>()
        val animeStores by viewModel.animeStores.collectAsStateWithLifecycle()
        val mangaStores by viewModel.mangaStores.collectAsStateWithLifecycle()
        val animeState by viewModel.anime.collectAsStateWithLifecycle()
        val mangaState by viewModel.manga.collectAsStateWithLifecycle()
        SideEffect {
            hasRepos = animeStores.isNotEmpty() || mangaStores.isNotEmpty()
        }

        // AniTenshi: the repo whose bin was tapped, and whether it is a manga one, until the dialog is answered
        var toRemove by remember { mutableStateOf<Pair<ExtensionStore, Boolean>?>(null) }

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            OnboardingHeader(
                title = stringResource(TLMR.strings.anitenshi_onboarding_repos_title),
                // AniTenshi: repos from a backup (or already added) are ticked; more can still be added
                subtitle = stringResource(
                    if (animeStores.isNotEmpty() || mangaStores.isNotEmpty()) {
                        TLMR.strings.anitenshi_onboarding_repos_body_existing
                    } else {
                        TLMR.strings.anitenshi_onboarding_repos_body
                    },
                ),
            ) {
                OnboardingIcon(Icons.Outlined.Layers)
            }
            RepoField(
                label = stringResource(TLMR.strings.anitenshi_onboarding_repo_anime),
                stores = animeStores,
                state = animeState,
                onAdd = viewModel::addAnimeRepo,
                onRemove = { toRemove = it to false },
                onAddToOtherList = { viewModel.addToOtherList(fromManga = false) },
                onDismissWrongList = { viewModel.dismissWrongList(isManga = false) },
            )
            RepoField(
                label = stringResource(TLMR.strings.anitenshi_onboarding_repo_manga),
                stores = mangaStores,
                state = mangaState,
                onAdd = viewModel::addMangaRepo,
                onRemove = { toRemove = it to true },
                onAddToOtherList = { viewModel.addToOtherList(fromManga = true) },
                onDismissWrongList = { viewModel.dismissWrongList(isManga = true) },
            )
            Text(
                text = stringResource(TLMR.strings.anitenshi_onboarding_repos_later),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            )
        }

        toRemove?.let { (store, isManga) ->
            // AniTenshi: the same question as in Settings › Browse › extension repos
            ExtensionStoreDeleteDialog(
                onDismissRequest = { toRemove = null },
                onDelete = { viewModel.removeRepo(store, isManga) },
                storeName = store.name.ifBlank { store.indexUrl },
                storeIndexUrl = store.indexUrl,
            )
        }
    }
}

@Composable
private fun RepoField(
    label: String,
    stores: List<ExtensionStore>,
    state: OnboardingReposViewModel.AddState,
    onAdd: (String) -> Unit,
    onRemove: (ExtensionStore) -> Unit,
    onAddToOtherList: () -> Unit,
    onDismissWrongList: () -> Unit,
) {
    var url by rememberSaveable { mutableStateOf("") }
    val canAdd = url.isNotBlank() && !state.processing
    val submit = {
        if (canAdd) {
            onAdd(url)
            url = ""
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        stores.forEach { store -> AddedRepo(store, onRemove = { onRemove(store) }) }
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            placeholder = { Text(text = "https://…/index.min.json", maxLines = 1) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            isError = state.failed,
            // AniTenshi: a plain sentence, as in Settings, instead of the technical message (often in English)
            supportingText = if (state.failed) {
                { Text(text = stringResource(TLMR.strings.anitenshi_repo_add_error)) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            trailingIcon = {
                if (state.processing) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(20.dp),
                    )
                } else {
                    TextButton(
                        onClick = submit,
                        enabled = canAdd,
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Text(text = stringResource(TLMR.strings.anitenshi_onboarding_repo_add))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        state.wrongList?.let {
            WrongListNotice(
                wrongList = it,
                onAddToOtherList = onAddToOtherList,
                onDismiss = onDismissWrongList,
            )
        }
    }
}

@Composable
private fun AddedRepo(store: ExtensionStore, onRemove: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .heightIn(min = 56.dp)
                .padding(start = 14.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .background(MaterialTheme.colorScheme.secondary, CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(TLMR.strings.anitenshi_onboarding_repo_added),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = store.name.ifBlank { store.indexUrl },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // AniTenshi: a repo added by mistake (or from a backup) can be removed, after a question
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(TLMR.strings.anitenshi_onboarding_repo_remove),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * AniTenshi: under the field, when the pasted repo is of the other kind. It was not added: one tap adds it to the
 * right list, or, when that list has it already, the notice only says so.
 */
@Composable
private fun WrongListNotice(
    wrongList: ExtensionStoreWrongList,
    onAddToOtherList: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, top = 14.dp, end = 8.dp, bottom = 6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp),
                ) {
                    if (wrongList.alreadyAdded) {
                        Text(
                            text = stringResource(
                                if (wrongList.isMangaRepo) {
                                    TLMR.strings.anitenshi_repo_already_in_manga
                                } else {
                                    TLMR.strings.anitenshi_repo_already_in_anime
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    } else {
                        Text(
                            text = stringResource(
                                if (wrongList.isMangaRepo) {
                                    TLMR.strings.anitenshi_repo_is_manga
                                } else {
                                    TLMR.strings.anitenshi_repo_is_anime
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(
                                if (wrongList.isMangaRepo) {
                                    TLMR.strings.anitenshi_repo_only_manga
                                } else {
                                    TLMR.strings.anitenshi_repo_only_anime
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            ) {
                if (wrongList.alreadyAdded) {
                    TextButton(onClick = onDismiss) {
                        Text(text = stringResource(MR.strings.action_ok))
                    }
                } else {
                    TextButton(onClick = onDismiss) {
                        Text(text = stringResource(MR.strings.action_cancel))
                    }
                    // Outlined: the only filled gold button of the screen is "Next"
                    OutlinedButton(
                        onClick = onAddToOtherList,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    ) {
                        Text(text = stringResource(wrongList.addToOtherListLabel()))
                    }
                }
            }
        }
    }
}
