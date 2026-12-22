package eu.kanade.presentation.library.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.GlobalSearchField
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.CardSearchBar
import eu.kanade.presentation.components.UpIcon
import eu.kanade.presentation.components.settingsOverflowAction
import kotlinx.coroutines.launch
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.FilterList
import mihon.icons.materialsymbols.rounded.FlipToBack
import mihon.icons.materialsymbols.rounded.SelectAll
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.components.Pill
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.active
import kotlin.math.roundToInt

@Composable
fun LibraryToolbar(
    hasActiveFilters: Boolean,
    selectedCount: Int,
    title: LibraryToolbarTitle,
    onClickUnselectAll: () -> Unit,
    onClickSelectAll: () -> Unit,
    onClickInvertSelection: () -> Unit,
    onClickFilter: () -> Unit,
    onClickRefresh: () -> Unit,
    onClickGlobalUpdate: () -> Unit,
    onClickOpenRandomEntry: () -> Unit,
    onClickSyncNow: () -> Unit,
    searchQuery: String?,
    onSearchQueryChange: (String?) -> Unit,
    scrollBehavior: TopAppBarScrollBehavior?,
    navigateUp: (() -> Unit)? = null,
    onClickUpdates: (() -> Unit)? = null,
    onClickSettings: (() -> Unit)? = null,
    // AniTenshi: the new chapters / episodes counted on the round library button, shown on the bell too
    updatesBadge: Int = 0,
    // AniTenshi: the search key of the keyboard, which searches the extensions at once
    onSearch: (String) -> Unit = {},
    // AniTenshi: slides the search field under the title away while the library scrolls down
    searchFieldScrollBehavior: TopAppBarScrollBehavior? = null,
) = when {
    selectedCount > 0 -> LibrarySelectionToolbar(
        selectedCount = selectedCount,
        onClickUnselectAll = onClickUnselectAll,
        onClickSelectAll = onClickSelectAll,
        onClickInvertSelection = onClickInvertSelection,
    )

    else -> LibraryRegularToolbar(
        title = title,
        hasFilters = hasActiveFilters,
        searchQuery = searchQuery,
        onSearchQueryChange = onSearchQueryChange,
        onClickFilter = onClickFilter,
        onClickRefresh = onClickRefresh,
        onClickGlobalUpdate = onClickGlobalUpdate,
        onClickOpenRandomEntry = onClickOpenRandomEntry,
        onClickSyncNow = onClickSyncNow,
        scrollBehavior = scrollBehavior,
        navigateUp = navigateUp,
        onClickUpdates = onClickUpdates,
        onClickSettings = onClickSettings,
        updatesBadge = updatesBadge,
        onSearch = onSearch,
        searchFieldScrollBehavior = searchFieldScrollBehavior,
    )
}

/** AniTenshi: from this width the search field sits in the bar, beside the title (tablets). */
private val LibraryWideWidth = 840.dp

/**
 * AniTenshi: the bar of the library, with the search always in sight (Angelo, 2 December 2026: «A, campo
 * visibile»). Under the big title there is a rounded field, «Search your library and sources», which slides away
 * while the library scrolls down and comes back when it scrolls up; on tablets it sits beside the title. A tap
 * opens the lens' search with the keyboard: the bar becomes back, the same rounded field and the filter.
 */
@Composable
private fun LibraryRegularToolbar(
    title: LibraryToolbarTitle,
    hasFilters: Boolean,
    searchQuery: String?,
    onSearchQueryChange: (String?) -> Unit,
    onClickFilter: () -> Unit,
    onClickRefresh: () -> Unit,
    onClickGlobalUpdate: () -> Unit,
    onClickOpenRandomEntry: () -> Unit,
    onClickSyncNow: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior?,
    navigateUp: (() -> Unit)?,
    onClickUpdates: (() -> Unit)?,
    onClickSettings: (() -> Unit)?,
    updatesBadge: Int,
    onSearch: (String) -> Unit,
    searchFieldScrollBehavior: TopAppBarScrollBehavior?,
) {
    val placeholder = stringResource(TLMR.strings.anitenshi_library_search_hint)
    val filterTint = if (hasFilters) MaterialTheme.colorScheme.active else LocalContentColor.current

    if (searchQuery != null) {
        LibrarySearchingBar(
            searchQuery = searchQuery,
            onSearchQueryChange = onSearchQueryChange,
            onSearch = onSearch,
            placeholder = placeholder,
            filterTint = filterTint,
            onClickFilter = onClickFilter,
        )
        return
    }

    val openSearch = { onSearchQueryChange("") }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val wide = maxWidth >= LibraryWideWidth
        Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
            AppBar(
                titleContent = {
                    if (wide) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            LibraryTitle(title = title, modifier = Modifier.weight(1f, fill = false))
                            CardSearchBar(
                                text = placeholder,
                                onClick = openSearch,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .widthIn(max = 520.dp),
                            )
                        }
                    } else {
                        LibraryTitle(title = title)
                    }
                },
                actions = {
                    AppBarActions(
                        listOfNotNull(
                            AppBar.Action(
                                title = stringResource(MR.strings.action_filter),
                                icon = MaterialSymbols.Rounded.FilterList,
                                iconTint = filterTint,
                                onClick = onClickFilter,
                            ),
                            // AniTenshi: new episodes / chapters of this library
                            onClickUpdates?.let {
                                AppBar.Action(
                                    title = stringResource(MR.strings.label_recent_updates),
                                    icon = Icons.Outlined.Notifications,
                                    onClick = it,
                                    badge = updatesBadge,
                                )
                            },
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_update_library),
                                onClick = onClickGlobalUpdate,
                            ),
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_update_category),
                                onClick = onClickRefresh,
                            ),
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_open_random_manga),
                                onClick = onClickOpenRandomEntry,
                            ),
                            AppBar.OverflowAction(
                                title = stringResource(TLMR.strings.sync_library),
                                onClick = onClickSyncNow,
                            ),
                            onClickSettings?.let {
                                settingsOverflowAction(
                                    title = stringResource(TLMR.strings.anitenshi_settings_library),
                                    onClick = it,
                                )
                            },
                        ),
                    )
                },
                // On phones the bar keeps one color with the field under it while the library scrolls
                scrollBehavior = scrollBehavior.takeIf { wide },
                navigateUp = navigateUp,
            )
            if (!wide) {
                SlidingSearchField(scrollBehavior = searchFieldScrollBehavior) {
                    CardSearchBar(
                        text = placeholder,
                        onClick = openSearch,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp),
                    )
                }
            }
        }
    }
}

/** AniTenshi: the big title, with a line saying how many titles and what is left to watch / read. */
@Composable
private fun LibraryTitle(
    title: LibraryToolbarTitle,
    modifier: Modifier = Modifier,
) {
    val pillAlpha = if (isSystemInDarkTheme()) 0.12f else 0.08f
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title.text,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                modifier = Modifier.weight(1f, false),
                overflow = TextOverflow.Ellipsis,
            )
            if (title.numberOfEntries != null && title.subtitle == null) {
                Pill(
                    text = "${title.numberOfEntries}",
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = pillAlpha),
                    fontSize = 14.sp,
                )
            }
        }
        if (title.subtitle != null) {
            Text(
                text = title.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * AniTenshi: the field under the title, which slides up out of sight as the library scrolls down and comes back as
 * it scrolls up ([scrollBehavior] is an enter-always behavior on the library's page). When the field leaves the bar
 * (search open, selection, tablet) it stops taking the scroll and comes back whole the next time.
 */
@Composable
internal fun SlidingSearchField(
    scrollBehavior: TopAppBarScrollBehavior?,
    content: @Composable () -> Unit,
) {
    val state = scrollBehavior?.state
    var fieldHeight by remember { mutableIntStateOf(0) }
    if (state != null) {
        LaunchedEffect(state, fieldHeight) {
            if (fieldHeight > 0) state.heightOffsetLimit = -fieldHeight.toFloat()
        }
        DisposableEffect(state) {
            onDispose {
                state.heightOffsetLimit = 0f
                state.heightOffset = 0f
            }
        }
    }
    val scope = rememberCoroutineScope()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // AniTenshi: selected with a remote control or a keyboard while it is away, the field comes back
            .onFocusChanged {
                if (state != null && it.hasFocus && state.heightOffset < 0f) {
                    scope.launch {
                        animate(initialValue = state.heightOffset, targetValue = 0f) { value, _ ->
                            state.heightOffset = value
                        }
                    }
                }
            }
            .clipToBounds()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val offset = state?.heightOffset?.roundToInt() ?: 0
                val height = (placeable.height + offset).coerceAtLeast(0)
                layout(placeable.width, height) { placeable.place(0, offset) }
            },
    ) {
        Box(modifier = Modifier.onSizeChanged { fieldHeight = it.height }) {
            content()
        }
    }
}

/** AniTenshi: while the lens searches: back, the rounded field with the text, and the filter. */
@Composable
private fun LibrarySearchingBar(
    searchQuery: String,
    onSearchQueryChange: (String?) -> Unit,
    onSearch: (String) -> Unit,
    placeholder: String,
    filterTint: Color,
    onClickFilter: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(TopAppBarDefaults.windowInsets)
            .heightIn(min = 64.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(onClick = { onSearchQueryChange(null) }) {
            UpIcon()
        }
        Box(modifier = Modifier.weight(1f)) {
            GlobalSearchField(
                searchQuery = searchQuery,
                onChangeSearchQuery = onSearchQueryChange,
                onSearch = onSearch,
                placeholder = placeholder,
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
            )
        }
        IconButton(onClick = onClickFilter) {
            Icon(
                imageVector = MaterialSymbols.Rounded.FilterList,
                contentDescription = stringResource(MR.strings.action_filter),
                tint = filterTint,
            )
        }
    }
}

@Composable
private fun LibrarySelectionToolbar(
    selectedCount: Int,
    onClickUnselectAll: () -> Unit,
    onClickSelectAll: () -> Unit,
    onClickInvertSelection: () -> Unit,
) {
    AppBar(
        titleContent = { Text(text = "$selectedCount") },
        actions = {
            AppBarActions(
                listOf(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_select_all),
                        icon = MaterialSymbols.Rounded.SelectAll,
                        onClick = onClickSelectAll,
                    ),
                    AppBar.Action(
                        title = stringResource(MR.strings.action_select_inverse),
                        icon = MaterialSymbols.Rounded.FlipToBack,
                        onClick = onClickInvertSelection,
                    ),
                ),
            )
        },
        isActionMode = true,
        onCancelActionMode = onClickUnselectAll,
    )
}

@Immutable
data class LibraryToolbarTitle(
    val text: String,
    val numberOfEntries: Int? = null,
    /** AniTenshi: e.g. "42 titles · 22 episodes to watch", shown under the title. */
    val subtitle: String? = null,
)
