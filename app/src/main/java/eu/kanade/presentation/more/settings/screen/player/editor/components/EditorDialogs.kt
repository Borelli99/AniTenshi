package eu.kanade.presentation.more.settings.screen.player.editor.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import eu.kanade.presentation.more.settings.screen.player.editor.FileCreationResult
import kotlinx.coroutines.delay
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.seconds

@Composable
fun FileCreateDialog(
    initialName: String?,
    fileExtension: String,
    onDismissRequest: () -> Unit,
    isValid: (String, String?) -> FileCreationResult,
    onConfirm: (String) -> Unit,
) {
    val initialTextValue = initialName ?: "file.$fileExtension"
    var fileName by remember {
        mutableStateOf(
            TextFieldValue(
                text = initialTextValue,
                selection = TextRange(
                    0,
                    initialTextValue.indexOfLast { it == '.' }.takeUnless { it == -1 } ?: initialTextValue.length,
                ),
            ),
        )
    }
    val result = remember(fileName.text) {
        isValid(fileName.text, initialName)
    }

    val focusRequester = remember { FocusRequester() }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                enabled = result is FileCreationResult.Success,
                onClick = {
                    onConfirm(fileName.text)
                    onDismissRequest()
                },
            ) {
                // AniTenshi: the button says the action.
                Text(
                    text = stringResource(
                        if (initialName == null) MR.strings.action_create else TLMR.strings.anitenshi_action_rename,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        title = {
            // AniTenshi: "New file" and "Rename file".
            Text(
                text = stringResource(
                    if (initialName == null) {
                        TLMR.strings.anitenshi_editor_new_file
                    } else {
                        TLMR.strings.anitenshi_editor_rename_file
                    },
                ),
            )
        },
        text = {
            OutlinedTextField(
                modifier = Modifier.focusRequester(focusRequester),
                value = fileName,
                onValueChange = { fileName = it },
                label = { Text(text = stringResource(AYMR.strings.editor_filename)) },
                supportingText = {
                    when (result) {
                        is FileCreationResult.Failure -> {
                            Text(text = stringResource(result.stringRes))
                        }

                        FileCreationResult.Success -> {}
                    }
                },
                isError = result is FileCreationResult.Failure,
                singleLine = true,
            )
        },
    )

    LaunchedEffect(focusRequester) {
        // TODO: https://issuetracker.google.com/issues/204502668
        delay(0.1.seconds)
        focusRequester.requestFocus()
    }
}

@Composable
fun FileDeleteDialog(
    name: String,
    onDismissRequest: () -> Unit,
    onDelete: () -> Unit,
) {
    // AniTenshi: like the categories: the name in the title, a line on what happens, the action on the button.
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(onClick = {
                onDelete()
                onDismissRequest()
            }) {
                Text(text = stringResource(TLMR.strings.anitenshi_action_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        title = {
            Text(text = stringResource(TLMR.strings.anitenshi_delete_title, name))
        },
        text = {
            Text(text = stringResource(TLMR.strings.anitenshi_editor_delete_body))
        },
    )
}

@Composable
fun UnsavedChangesDialog(
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismissRequest()
            }) {
                // AniTenshi: a question in the title, what happens below, the action on the button.
                Text(text = stringResource(TLMR.strings.anitenshi_editor_leave))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        title = {
            Text(text = stringResource(TLMR.strings.anitenshi_editor_unsaved_title))
        },
        text = {
            Text(text = stringResource(TLMR.strings.anitenshi_editor_unsaved_body))
        },
    )
}
