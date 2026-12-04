package eu.kanade.presentation.more.settings.screen.player.custombutton.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.FloatingActionAddButton
import eu.kanade.presentation.more.settings.screen.player.custombutton.CustomButtonScreenState
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.domain.custombuttons.model.CustomButton
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.components.material.topSmallPaddingValues
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.util.plus

@Composable
fun CustomButtonScreen(
    state: CustomButtonScreenState.Success,
    onClickFAQ: () -> Unit,
    onClickCreate: () -> Unit,
    onClickPrimary: (CustomButton) -> Unit,
    onClickEdit: (CustomButton) -> Unit,
    onClickDelete: (CustomButton) -> Unit,
    onChangeOrder: (CustomButton, Int) -> Unit,
    navigateUp: () -> Unit,
) {
    val lazyListState = rememberLazyListState()
    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                // AniTenshi: the same name as the entry that opens the page.
                title = stringResource(AYMR.strings.pref_player_custom_button),
                navigateUp = navigateUp,
                actions = {
                    IconButton(onClick = onClickFAQ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                            // AniTenshi: says the guide is a page on the Aniyomi website.
                            contentDescription = stringResource(TLMR.strings.anitenshi_custom_buttons_guide),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            FloatingActionAddButton(
                lazyListState = lazyListState,
                onClick = onClickCreate,
            )
        },
    ) { paddingValues ->
        if (state.isEmpty) {
            EmptyScreen(
                // AniTenshi: shorter text.
                stringRes = TLMR.strings.anitenshi_custom_buttons_empty,
                modifier = Modifier.padding(paddingValues),
            )
            return@Scaffold
        }

        CustomButtonContent(
            customButtons = state.customButtons,
            lazyListState = lazyListState,
            paddingValues = paddingValues,
            onClickPrimary = onClickPrimary,
            onClickEdit = onClickEdit,
            onClickDelete = onClickDelete,
            onChangeOrder = onChangeOrder,
        )
    }
}

@Composable
private fun CustomButtonContent(
    customButtons: List<CustomButton>,
    lazyListState: LazyListState,
    paddingValues: PaddingValues,
    onClickPrimary: (CustomButton) -> Unit,
    onClickEdit: (CustomButton) -> Unit,
    onClickDelete: (CustomButton) -> Unit,
    onChangeOrder: (CustomButton, Int) -> Unit,
) {
    val customButtonsState = remember { customButtons.toMutableStateList() }
    val reorderableState = rememberReorderableLazyListState(lazyListState, paddingValues) { from, to ->
        // AniTenshi: by key, as the line at the top is an item of the list too.
        val fromIndex = customButtonsState.indexOfFirst { it.key == from.key }
        val toIndex = customButtonsState.indexOfFirst { it.key == to.key }
        if (fromIndex == -1 || toIndex == -1) return@rememberReorderableLazyListState
        val item = customButtonsState.removeAt(fromIndex)
        customButtonsState.add(toIndex, item)
        onChangeOrder(item, toIndex)
    }

    LaunchedEffect(customButtons) {
        if (!reorderableState.isAnyItemDragging) {
            customButtonsState.clear()
            customButtonsState.addAll(customButtons)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = lazyListState,
        contentPadding = paddingValues +
            topSmallPaddingValues +
            PaddingValues(horizontal = MaterialTheme.padding.medium),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
    ) {
        // AniTenshi: a line on where the buttons show up, since the star alone did not say it.
        item(key = HINT_KEY) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                modifier = Modifier.padding(horizontal = MaterialTheme.padding.small),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(TLMR.strings.anitenshi_custom_buttons_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(
            items = customButtonsState,
            key = { customButton -> customButton.key },
        ) { customButton ->
            ReorderableItem(reorderableState, customButton.key) {
                CustomButtonListItem(
                    modifier = Modifier.animateItem(),
                    customButton = customButton,
                    isFavorite = customButton.isFavorite,
                    onTogglePrimary = { onClickPrimary(customButton) },
                    onEdit = { onClickEdit(customButton) },
                    onDelete = { onClickDelete(customButton) },
                )
            }
        }
    }
}

private const val HINT_KEY = "custombutton-hint"

private val CustomButton.key inline get() = "custombutton-$id"
