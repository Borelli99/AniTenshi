package eu.kanade.presentation.more.settings.screen.browse.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * AniTenshi: a repo pasted in the wrong list (a manga repo among the anime ones, or the opposite), where it would
 * show no extension. Used here and in the first launch.
 *
 * @param url the address as it was pasted.
 * @param alreadyAdded the other list has it already: there is nothing to add.
 */
@Immutable
data class ExtensionStoreWrongList(
    val url: String,
    val isMangaRepo: Boolean,
    val alreadyAdded: Boolean,
)

/** AniTenshi: "Add to manga" / "Add to anime". */
fun ExtensionStoreWrongList.addToOtherListLabel(): StringResource {
    return if (isMangaRepo) TLMR.strings.anitenshi_repo_add_to_manga else TLMR.strings.anitenshi_repo_add_to_anime
}

/** AniTenshi: the line under the address in the add dialogs. */
private fun ExtensionStoreWrongList.message(): StringResource {
    return when {
        alreadyAdded && isMangaRepo -> TLMR.strings.anitenshi_repo_already_in_manga
        alreadyAdded -> TLMR.strings.anitenshi_repo_already_in_anime
        isMangaRepo -> TLMR.strings.anitenshi_repo_belongs_manga
        else -> TLMR.strings.anitenshi_repo_belongs_anime
    }
}

/**
 * AniTenshi: the confirm button of the add dialogs once the repo turned out to be of the other kind: it adds the
 * repo to the other list, or only closes the dialog when that list has it already.
 */
@Composable
private fun WrongListConfirmButton(
    wrongList: ExtensionStoreWrongList,
    processing: Boolean,
    onAddToOtherList: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    if (wrongList.alreadyAdded) {
        TextButton(onClick = onDismissRequest) {
            Text(text = stringResource(MR.strings.action_ok))
        }
    } else {
        TextButton(onClick = { onAddToOtherList(wrongList.url) }, enabled = !processing) {
            Text(
                text = stringResource(
                    if (processing) TLMR.strings.anitenshi_repo_adding else wrongList.addToOtherListLabel(),
                ),
            )
        }
    }
}

@Composable
fun ExtensionStoreCreateDialog(
    onDismissRequest: () -> Unit,
    onCreate: (String) -> Unit,
    storeIndexUrls: Set<String>,
    processing: Boolean,
    failed: Boolean,
    // AniTenshi: set when the last address tried is a repo of the other kind
    wrongList: ExtensionStoreWrongList? = null,
    onAddToOtherList: (String) -> Unit = {},
) {
    val state = rememberTextFieldState()
    val storeAlreadyExists by remember(storeIndexUrls) {
        derivedStateOf {
            val indexUrl = state.text.toString()
            storeIndexUrls.contains(indexUrl)
        }
    }
    // Only while the field still holds that address: a new one is checked again with "Add"
    val shownWrongList by remember(wrongList) {
        derivedStateOf { wrongList?.takeIf { it.url == state.text.toString() } }
    }

    val focusRequester = remember { FocusRequester() }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        // AniTenshi: "repo" in English too, as in the pages; a plain sentence when adding fails.
        title = {
            Text(text = stringResource(TLMR.strings.anitenshi_repo_add_title))
        },
        text = {
            OutlinedTextField(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                state = state,
                label = {
                    Text(text = stringResource(TLMR.strings.anitenshi_repo_address))
                },
                supportingText = {
                    val wrong = shownWrongList
                    if (wrong != null && !failed && !storeAlreadyExists) {
                        Text(text = stringResource(wrong.message()), color = MaterialTheme.colorScheme.primary)
                    } else {
                        val msgRes = when {
                            failed -> TLMR.strings.anitenshi_repo_add_error
                            storeAlreadyExists -> TLMR.strings.anitenshi_repo_already_added
                            else -> MR.strings.information_required_plain
                        }
                        Text(text = stringResource(msgRes))
                    }
                },
                isError = failed || storeAlreadyExists,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                lineLimits = TextFieldLineLimits.SingleLine,
            )
        },
        confirmButton = {
            val wrong = shownWrongList
            if (wrong != null && !storeAlreadyExists) {
                WrongListConfirmButton(wrong, processing, onAddToOtherList, onDismissRequest)
            } else {
                TextButton(
                    onClick = { onCreate(state.text.toString()) },
                    enabled = !processing && state.text.isNotEmpty() && !storeAlreadyExists,
                ) {
                    Text(
                        text = stringResource(
                            resource = if (processing) {
                                TLMR.strings.anitenshi_repo_adding
                            } else {
                                MR.strings.action_add
                            },
                        ),
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
    )

    LaunchedEffect(focusRequester) {
        focusRequester.requestFocus()
    }
}

@Composable
fun ExtensionStoreDeleteDialog(
    onDismissRequest: () -> Unit,
    onDelete: () -> Unit,
    storeName: String,
    storeIndexUrl: String,
) {
    // AniTenshi: like the categories: the name in the title, the address and what happens below, the action on
    // the button. The trust of an extension comes from the repo's key (TrustAnimeExtension), so it may be lost.
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(text = stringResource(TLMR.strings.anitenshi_remove_title, storeName))
        },
        text = {
            Text(text = storeIndexUrl + "\n" + stringResource(TLMR.strings.anitenshi_repo_remove_body))
        },
        confirmButton = {
            TextButton(onClick = {
                onDelete()
                onDismissRequest()
            }) {
                Text(text = stringResource(MR.strings.action_remove))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
    )
}

@Composable
fun ExtensionStoreConfirmDialog(
    onDismissRequest: () -> Unit,
    onCreate: () -> Unit,
    storeIndexUrl: String,
    storeAlreadyExists: Boolean,
    processing: Boolean,
    failed: Boolean,
    // AniTenshi: set when the repo of the link is of the other kind
    wrongList: ExtensionStoreWrongList? = null,
    onAddToOtherList: (String) -> Unit = {},
) {
    val state = rememberTextFieldState(initialText = storeIndexUrl)
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(text = stringResource(TLMR.strings.anitenshi_repo_add_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = stringResource(TLMR.strings.anitenshi_repo_add_link_body))
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    state = state,
                    readOnly = true,
                    supportingText = when {
                        storeAlreadyExists -> {
                            {
                                Text(text = stringResource(TLMR.strings.anitenshi_repo_already_added))
                            }
                        }

                        failed -> {
                            {
                                Text(text = stringResource(TLMR.strings.anitenshi_repo_add_error))
                            }
                        }

                        wrongList != null -> {
                            {
                                Text(
                                    text = stringResource(wrongList.message()),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        else -> null
                    },
                    isError = failed || storeAlreadyExists,
                )
            }
        },
        confirmButton = {
            if (wrongList != null && !storeAlreadyExists) {
                WrongListConfirmButton(wrongList, processing, onAddToOtherList, onDismissRequest)
            } else {
                TextButton(onClick = onCreate, enabled = !storeAlreadyExists && !processing) {
                    Text(
                        text = stringResource(
                            resource = if (processing) {
                                TLMR.strings.anitenshi_repo_adding
                            } else {
                                MR.strings.action_add
                            },
                        ),
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
    )
}
