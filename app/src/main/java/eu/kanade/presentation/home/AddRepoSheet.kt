package eu.kanade.presentation.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AniTenshiSheet
import eu.kanade.presentation.components.goldButtonHalo
import eu.kanade.presentation.more.settings.screen.browse.components.ExtensionStoreWrongListNotice
import eu.kanade.tachiyomi.ui.home.AddRepoViewModel
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.FocusHaloOnly
import tachiyomi.presentation.core.util.focusHalo
import java.util.UUID

private const val INITIAL_FOCUS_TRIES = 20
private const val INITIAL_FOCUS_RETRY_MS = 50L

/**
 * AniTenshi: "Add a repo" without leaving the page (Angelo, 22 December 2026: choice 2A), from the guide in Home and
 * from a search without sources: the address, for anime or for manga. It closes by itself once the repo is in; a
 * wrong address or a repo of the other kind is told here, as in the first launch.
 *
 * @param isManga the kind it opens on.
 */
@Composable
fun AddRepoSheet(
    isManga: Boolean,
    onDismissRequest: () -> Unit,
) {
    val viewModel = metroViewModel<AddRepoViewModel>()
    val opening = rememberSaveable { UUID.randomUUID().toString() }
    // Before the first drawing, so that nothing of the panel opened before shows
    remember(viewModel, opening) {
        viewModel.start(opening, isManga)
        true
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(state.added) {
        if (!state.added) return@LaunchedEffect
        // Under the panel nothing tells of a repo of the other kind than the one that was missing
        if (state.isManga != isManga) {
            context.toast(
                if (state.isManga) {
                    TLMR.strings.anitenshi_repo_added_to_manga
                } else {
                    TLMR.strings.anitenshi_repo_added_to_anime
                },
            )
        }
        onDismissRequest()
    }

    AniTenshiSheet(onDismissRequest = onDismissRequest) {
        AddRepoContent(
            state = state,
            onSelectKind = viewModel::selectKind,
            onAdd = viewModel::add,
            onAddToOtherList = viewModel::addToOtherList,
            onDismissWrongList = viewModel::dismissWrongList,
        )
    }
}

@Composable
private fun AddRepoContent(
    state: AddRepoViewModel.State,
    onSelectKind: (isManga: Boolean) -> Unit,
    onAdd: (String) -> Unit,
    onAddToOtherList: () -> Unit,
    onDismissWrongList: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    // With a remote control or a keyboard the gold border has to tell the field in focus from the others
    val usesKeys = LocalInputModeManager.current.inputMode == InputMode.Keyboard

    val field = rememberTextFieldState()
    val address by remember { derivedStateOf { field.text.trim().toString() } }
    // What went wrong is about the address that was tried: it goes away as soon as another one is typed
    val sameAddress = address == state.address
    val failed = state.failed && sameAddress
    val wrongList = state.wrongList?.takeIf { sameAddress }

    val submit = {
        if (address.isNotEmpty() && !state.processing) {
            keyboard?.hide()
            onAdd(address)
        }
    }
    var fieldFocused by remember { mutableStateOf(false) }
    var keyboardAsked by remember { mutableStateOf(false) }
    val kindFocus = remember { FocusRequester() }
    val fieldFocus = remember { FocusRequester() }
    val pasteFocus = remember { FocusRequester() }
    val addFocus = remember { FocusRequester() }
    // With a remote control the panel opens on the kind, not on its handle or on the field
    LaunchedEffect(Unit) {
        if (!usesKeys) return@LaunchedEffect
        repeat(INITIAL_FOCUS_TRIES) {
            if (kindFocus.requestFocus()) return@LaunchedEffect
            delay(INITIAL_FOCUS_RETRY_MS)
        }
    }
    // The buttons of the notice go away when they are chosen: the selection of a remote control moves to "Add"
    val leaveNotice = { action: () -> Unit ->
        if (usesKeys) addFocus.requestFocus()
        action()
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            // Under the last button there is room for the ring around it, or it would be cut
            .padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
    ) {
        Text(
            text = stringResource(TLMR.strings.anitenshi_add_repo),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
        )
        Text(
            text = stringResource(TLMR.strings.anitenshi_add_repo_text),
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
        ) {
            listOf(false, true).forEachIndexed { index, manga ->
                val shape = SegmentedButtonDefaults.itemShape(index = index, count = 2)
                val selected = state.isManga == manga
                FocusHaloOnly {
                    SegmentedButton(
                        selected = selected,
                        onClick = { onSelectKind(manga) },
                        shape = shape,
                        modifier = Modifier
                            .then(if (selected) Modifier.focusRequester(kindFocus) else Modifier)
                            .focusHalo(shape = shape, scale = 1f, strokeWidth = 3.dp, gap = 0.dp),
                        icon = {},
                    ) {
                        Text(
                            text = stringResource(if (manga) MR.strings.label_manga else MR.strings.label_anime),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        val addressLabel = stringResource(TLMR.strings.anitenshi_repo_address)
        OutlinedTextField(
            state = field,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .semantics { contentDescription = addressLabel }
                // "Paste" is inside the field, where the arrows would not find it: it is on the right of the text
                .focusRequester(fieldFocus)
                .focusProperties { right = pasteFocus }
                .onFocusChanged {
                    fieldFocused = it.isFocused
                    if (!it.isFocused) keyboardAsked = false
                }
                .onPreviewKeyEvent { event ->
                    if (!fieldFocused || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val atEnd = field.selection.collapsed && field.selection.end == field.text.length
                    when {
                        event.key == Key.DirectionRight && atEnd -> {
                            pasteFocus.requestFocus()
                            true
                        }

                        // OK on the remote control opens the keyboard, which does not come up with the focus alone
                        event.key == Key.DirectionCenter -> {
                            keyboardAsked = true
                            keyboard?.show()
                            true
                        }

                        else -> false
                    }
                },
            textStyle = MaterialTheme.typography.bodyLarge,
            placeholder = { Text(text = "https://…", maxLines = 1) },
            trailingIcon = {
                FocusHaloOnly {
                    TextButton(
                        onClick = {
                            scope.launch {
                                val pasted = clipboard.plainText()
                                if (pasted.isEmpty()) {
                                    context.toast(TLMR.strings.anitenshi_paste_empty)
                                } else {
                                    field.setTextAndPlaceCursorAtEnd(pasted)
                                }
                            }
                        },
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .focusRequester(pasteFocus)
                            // The arrows would move the cursor of the field around it, and never leave this button
                            .onKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                                when (event.key) {
                                    Key.DirectionLeft -> fieldFocus.requestFocus()
                                    Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                                    Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                                    else -> return@onKeyEvent false
                                }
                                true
                            }
                            .focusHalo(shape = ButtonDefaults.textShape, scale = 1f, strokeWidth = 3.dp, gap = 0.dp),
                    ) {
                        Text(
                            text = stringResource(TLMR.strings.anitenshi_action_paste),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            },
            supportingText = if (failed) {
                { Text(text = stringResource(TLMR.strings.anitenshi_repo_add_error)) }
            } else {
                null
            },
            isError = failed,
            // AniTenshi: no keyboard until the field is chosen: on a TV it would cover the panel at every passage
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
                showKeyboardOnFocus = keyboardAsked,
            ),
            onKeyboardAction = { submit() },
            lineLimits = TextFieldLineLimits.SingleLine,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = if (usesKeys) colors.outline else colors.primary,
            ),
        )
        if (wrongList != null) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                ExtensionStoreWrongListNotice(
                    wrongList = wrongList,
                    onAddToOtherList = { leaveNotice(onAddToOtherList) },
                    onDismiss = { leaveNotice(onDismissWrongList) },
                    // Its usual color is the one of the panel
                    containerColor = colors.surfaceContainer,
                )
            }
        }
        val addShape = RoundedCornerShape(26.dp)
        FocusHaloOnly {
            Button(
                onClick = submit,
                modifier = Modifier
                    .padding(top = 14.dp)
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .focusRequester(addFocus)
                    .goldButtonHalo(addShape, scale = 1f),
                // Not turned off while it adds: it would lose the selection of a remote control
                enabled = address.isNotEmpty(),
                shape = addShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.secondary,
                    contentColor = colors.onSecondary,
                ),
            ) {
                if (state.processing) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(18.dp),
                        color = colors.onSecondary,
                        strokeWidth = 2.dp,
                    )
                }
                Text(
                    text = stringResource(
                        if (state.processing) {
                            TLMR.strings.anitenshi_repo_adding
                        } else {
                            TLMR.strings.anitenshi_onboarding_repo_add
                        },
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** The text in the clipboard, or an empty one when there is something else, or nothing. */
private suspend fun Clipboard.plainText(): String {
    val clip = getClipEntry()?.clipData ?: return ""
    return if (clip.itemCount > 0) clip.getItemAt(0).text?.trim()?.toString().orEmpty() else ""
}
