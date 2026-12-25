package eu.kanade.presentation.browse

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.browse.components.FilterPill
import eu.kanade.presentation.components.CardEntryArrow
import eu.kanade.presentation.components.CardGroup
import eu.kanade.presentation.components.TypedQueries
import eu.kanade.presentation.components.UpIcon
import eu.kanade.presentation.components.goldButtonHalo
import eu.kanade.presentation.updates.UpdatesProgress
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.coil.InstalledSourceIcon
import kotlinx.coroutines.flow.drop
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.ExpandLess
import mihon.icons.materialsymbols.rounded.ExpandMore
import mihon.icons.materialsymbols.rounded.Explore
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.rounded.Search
import mihon.icons.materialsymbols.rounded.TravelExplore
import mihon.icons.materialsymbols.roundedfilled.PushPin
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.secondaryInk
import tachiyomi.presentation.core.util.FocusHaloOnly
import tachiyomi.presentation.core.util.aboveSelectionBar
import tachiyomi.presentation.core.util.clearFocusOnSoftKeyboardHide
import tachiyomi.presentation.core.util.plus
import tachiyomi.presentation.core.util.rememberTelevisionTextField
import tachiyomi.presentation.core.util.runOnEnterKeyPressed
import tachiyomi.presentation.core.util.showSoftKeyboard

/*
 * AniTenshi: the pieces of the global search, shared by anime and manga and by the search of a migration: the bar
 * with the field and the filter pills, a card for each source with results, the groups at the bottom (still
 * searching, no results, no answer) and the messages of a page without results. Mockups approved by Angelo on
 * 30 November 2026 (canvas "AniTenshi – Ricerca globale").
 */

/** From this width the sources go in two columns and the pills sit beside the field. */
private val WideWidth = 840.dp

/** Below this width "Retry" shows only its icon. */
private val CompactWidth = 360.dp

/**
 * The bar of the global search: back, the search field and the filter pills; under them how far the search is.
 *
 * @param pinnedCount how many of the sources are pinned; null, or 0, leaves the "Pinned" pill out.
 * @param allCount how many sources "All" searches; null when not known yet.
 */
@Composable
fun GlobalSearchTopBar(
    searchQuery: String?,
    onChangeSearchQuery: (String?) -> Unit,
    onSearch: (String) -> Unit,
    navigateUp: () -> Unit,
    pinnedOnly: Boolean,
    pinnedCount: Int?,
    allCount: Int?,
    onSelectPinnedOnly: (Boolean) -> Unit,
    onlyShowHasResults: Boolean,
    onToggleResults: () -> Unit,
    progress: Int,
    total: Int,
    found: Int,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(TopAppBarDefaults.windowInsets),
    ) {
        val wide = maxWidth >= WideWidth
        val pills = @Composable { modifier: Modifier, padding: PaddingValues ->
            GlobalSearchFilterPills(
                pinnedOnly = pinnedOnly,
                pinnedCount = pinnedCount,
                allCount = allCount,
                onSelectPinnedOnly = onSelectPinnedOnly,
                onlyShowHasResults = onlyShowHasResults,
                onToggleResults = onToggleResults,
                modifier = modifier,
                contentPadding = padding,
            )
        }
        Column {
            Row(
                modifier = Modifier
                    .heightIn(min = if (wide) 76.dp else 64.dp)
                    .padding(start = if (wide) 12.dp else 4.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (wide) 12.dp else 4.dp),
            ) {
                IconButton(onClick = navigateUp) {
                    UpIcon()
                }
                if (wide) {
                    GlobalSearchField(
                        searchQuery = searchQuery,
                        onChangeSearchQuery = onChangeSearchQuery,
                        onSearch = onSearch,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .widthIn(max = 520.dp),
                    )
                    pills(Modifier.weight(1f), PaddingValues(start = 8.dp, end = 12.dp))
                } else {
                    GlobalSearchField(
                        searchQuery = searchQuery,
                        onChangeSearchQuery = onChangeSearchQuery,
                        onSearch = onSearch,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (!wide) {
                pills(Modifier, PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp))
            }
            GlobalSearchStatus(
                progress = progress,
                total = total,
                found = found,
                modifier = Modifier.padding(
                    start = if (wide) 36.dp else 24.dp,
                    end = if (wide) 36.dp else 24.dp,
                    top = 6.dp,
                    bottom = 12.dp,
                ),
            )
        }
    }
}

/**
 * The rounded search field of the global search: gold lens, the text, × to clear it. Also the field of the
 * library's search, with its own [placeholder].
 */
@Composable
fun GlobalSearchField(
    searchQuery: String?,
    onChangeSearchQuery: (String?) -> Unit,
    onSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(TLMR.strings.anitenshi_global_search_hint),
) {
    val colors = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    val fieldState = rememberTextFieldState(searchQuery.orEmpty())
    val currentOnChangeSearchQuery by rememberUpdatedState(onChangeSearchQuery)
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    // The keyboard opens by itself only on an empty search, as before; null is the migration still loading
    val openKeyboard = remember { searchQuery?.isEmpty() == true }
    val television = rememberTelevisionTextField(typeAtOnce = openKeyboard)

    // Same two-way link with the query as SearchToolbar
    val typedQueries = remember { TypedQueries() }
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .drop(1)
            .collect {
                typedQueries.typed(it)
                currentOnChangeSearchQuery(it)
            }
    }
    LaunchedEffect(searchQuery) {
        val query = searchQuery.orEmpty()
        if (typedQueries.mustShow(query, text = fieldState.text.toString())) {
            fieldState.setTextAndPlaceCursorAtEnd(query)
        }
    }

    val searchAndClearFocus: () -> Unit = f@{
        val query = fieldState.text.toString()
        if (query.isBlank()) {
            // On a TV the keyboard covers the page: its search key closes it even with nothing to search
            television.stopTyping()
            return@f
        }
        onSearch(query)
        if (!television.stopTyping()) focusManager.clearFocus()
        keyboardController?.hide()
    }

    val shape = RoundedCornerShape(16.dp)
    BasicTextField(
        state = fieldState,
        modifier = modifier
            .then(
                if (television.isTelevision) {
                    television.framed(shape, gap = 1.dp)
                } else {
                    Modifier
                        .showSoftKeyboard(openKeyboard)
                        .clearFocusOnSoftKeyboardHide()
                },
            )
            .focusRequester(focusRequester)
            .runOnEnterKeyPressed(action = searchAndClearFocus),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { searchAndClearFocus() },
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(colors.secondaryInk),
        decorator = { innerTextField ->
            Row(
                modifier = Modifier
                    .clip(shape)
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.outlineVariant, shape)
                    .heightIn(min = 48.dp)
                    .padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Search,
                    contentDescription = null,
                    tint = colors.secondaryInk,
                    modifier = Modifier.size(22.dp),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp),
                ) {
                    if (fieldState.text.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
                if (fieldState.text.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            fieldState.clearText()
                            if (television.isTelevision) television.startTyping() else focusRequester.requestFocus()
                        },
                        modifier = television.buttonModifier,
                    ) {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.Close,
                            contentDescription = stringResource(MR.strings.action_reset),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                } else {
                    Spacer(Modifier.width(4.dp))
                }
            }
        },
    )
}

/** The filter pills: "Pinned · 3", "All · 24", then "Has results". Also in the library's search. */
@Composable
fun GlobalSearchFilterPills(
    pinnedOnly: Boolean,
    pinnedCount: Int?,
    allCount: Int?,
    onSelectPinnedOnly: (Boolean) -> Unit,
    onlyShowHasResults: Boolean,
    onToggleResults: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (pinnedCount != null && pinnedCount > 0) {
            FilterPill(
                text = stringResource(TLMR.strings.anitenshi_global_search_filter_pinned, pinnedCount),
                selected = pinnedOnly,
                onClick = { onSelectPinnedOnly(true) },
            )
        }
        FilterPill(
            text = if (allCount != null) {
                stringResource(TLMR.strings.anitenshi_global_search_filter_all, allCount)
            } else {
                stringResource(MR.strings.all)
            },
            selected = !pinnedOnly,
            onClick = { onSelectPinnedOnly(false) },
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(24.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
        FilterPill(
            text = stringResource(MR.strings.has_results),
            selected = onlyShowHasResults,
            onClick = onToggleResults,
            role = Role.Checkbox,
        )
    }
}

/** "Searching 24 sources… 9 / 24" with the gold bar, then "Found in 4 of 24 sources". Also in the library's search. */
@Composable
fun GlobalSearchStatus(
    progress: Int,
    total: Int,
    found: Int,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    when {
        total == 0 -> Unit
        progress < total -> {
            Column(
                modifier = modifier,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = pluralStringResource(TLMR.plurals.anitenshi_global_search_searching, total, total),
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "$progress / $total",
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                UpdatesProgress(
                    fraction = progress / total.toFloat(),
                    text = null,
                )
            }
        }
        // Nothing found: the page says it in full
        found > 0 -> {
            Text(
                text = pluralStringResource(TLMR.plurals.anitenshi_global_search_found, found, found, total),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.onSurfaceVariant,
                modifier = modifier,
            )
        }
    }
}

/** What the page says when it has no results to show. */
enum class GlobalSearchMessage {
    None,

    /** Nothing searched yet. */
    Start,

    /** No source to search: no extension, or all of them off. */
    NoSources,

    /** Search over, nothing found. */
    NothingFound,

    /** Search over, nothing found in the pinned sources: offers to search all of them. */
    NothingFoundInPinned,
}

/**
 * @param sourceCount how many sources the search could go through; null in the migration, which only says when
 * nothing was found.
 */
fun globalSearchMessage(
    searchedQuery: String?,
    sourceCount: Int?,
    pinnedOnly: Boolean,
    progress: Int,
    total: Int,
    found: Int,
): GlobalSearchMessage {
    if (sourceCount != null) {
        if (sourceCount == 0) return GlobalSearchMessage.NoSources
        if (searchedQuery == null) return GlobalSearchMessage.Start
    }
    if (total > 0 && progress == total && found == 0) {
        return if (pinnedOnly) GlobalSearchMessage.NothingFoundInPinned else GlobalSearchMessage.NothingFound
    }
    return GlobalSearchMessage.None
}

/**
 * The list of the global search: a column on phones, two on tablets. [content] gets whether the page is wide (two
 * columns) and whether it is narrow (under 360 dp).
 */
@Composable
fun GlobalSearchGrid(
    contentPadding: PaddingValues,
    content: LazyGridScope.(wide: Boolean, compact: Boolean) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wide = maxWidth >= WideWidth
        val compact = maxWidth < CompactWidth
        val side = if (wide) 24.dp else 12.dp
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (wide) 2 else 1),
            // On a TV the results end above the bar for the selected titles of the library
            modifier = Modifier.aboveSelectionBar(),
            contentPadding = (contentPadding + PaddingValues(start = side, end = side, top = 4.dp, bottom = 16.dp))
                .aboveSelectionBar(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content(wide, compact)
        }
    }
}

/**
 * The message of a page without results, with the gold "Search all sources" when only the pinned ones were, or the
 * button to what is missing when there is no source ([NoSourcesHelp]).
 */
@Composable
fun GlobalSearchPageMessage(
    message: GlobalSearchMessage,
    isManga: Boolean,
    searchedQuery: String?,
    onSearchAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (message) {
        GlobalSearchMessage.None -> Unit
        GlobalSearchMessage.Start -> GlobalSearchMessageBlock(
            icon = MaterialSymbols.Rounded.TravelExplore,
            title = stringResource(TLMR.strings.anitenshi_global_search_start_title),
            text = stringResource(TLMR.strings.anitenshi_global_search_start_text),
            modifier = modifier,
        )
        GlobalSearchMessage.NoSources -> NoSourcesHelp(isManga = isManga) { help ->
            GlobalSearchMessageBlock(
                icon = MaterialSymbols.Rounded.Explore,
                title = stringResource(TLMR.strings.anitenshi_global_search_no_sources_title),
                text = help.text,
                buttonText = help.buttonText,
                buttonIcon = help.buttonIcon,
                onClickButton = help.onClick,
                modifier = modifier,
            )
        }
        GlobalSearchMessage.NothingFound, GlobalSearchMessage.NothingFoundInPinned -> {
            val inPinned = message == GlobalSearchMessage.NothingFoundInPinned
            GlobalSearchMessageBlock(
                icon = MaterialSymbols.Rounded.Search,
                title = stringResource(TLMR.strings.anitenshi_global_search_nothing_found, searchedQuery.orEmpty()),
                text = if (inPinned) stringResource(TLMR.strings.anitenshi_global_search_only_pinned) else null,
                buttonText = if (inPinned) stringResource(TLMR.strings.anitenshi_global_search_search_all) else null,
                onClickButton = onSearchAll,
                tip = stringResource(TLMR.strings.anitenshi_global_search_tip),
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun GlobalSearchMessageBlock(
    icon: ImageVector,
    title: String,
    text: String?,
    modifier: Modifier = Modifier,
    buttonText: String? = null,
    buttonIcon: ImageVector = MaterialSymbols.Rounded.Search,
    onClickButton: () -> Unit = {},
    tip: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 56.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = 8.dp)
                .size(88.dp)
                .clip(CircleShape)
                .background(colors.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.secondaryInk,
                modifier = Modifier.size(40.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .semantics { heading() },
        )
        if (text != null) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 560.dp),
            )
        }
        if (buttonText != null) {
            FocusHaloOnly {
                Button(
                    onClick = onClickButton,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .heightIn(min = 48.dp)
                        .goldButtonHalo(CircleShape),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.secondary,
                        contentColor = colors.onSecondary,
                    ),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = buttonIcon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = buttonText,
                        style = MaterialTheme.typography.labelLarge,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        if (tip != null) {
            Text(
                text = tip,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .widthIn(max = 560.dp),
            )
        }
    }
}

/** The icon of a source in its small rounded box, as on the rows of the settings. */
@Composable
fun GlobalSearchSourceIcon(
    sourceId: Long,
    isLocal: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (isLocal) {
            Image(
                painter = painterResource(R.mipmap.ic_local_source),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val defaultIcon = painterResource(R.mipmap.ic_default_source)
            AsyncImage(
                model = InstalledSourceIcon(sourceId),
                contentDescription = null,
                placeholder = defaultIcon,
                error = defaultIcon,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * The name of a source with what marks it: the gold pin of a pinned source, "Current" for the one a migration
 * starts from.
 */
@Composable
private fun GlobalSearchSourceName(
    name: String,
    isPinned: Boolean,
    isCurrent: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (isPinned) {
            Icon(
                imageVector = MaterialSymbols.RoundedFilled.PushPin,
                contentDescription = stringResource(TLMR.strings.anitenshi_global_search_pinned_source),
                tint = colors.secondaryInk,
                modifier = Modifier.size(16.dp),
            )
        }
        if (isCurrent) {
            Text(
                text = stringResource(TLMR.strings.anitenshi_global_search_current),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = colors.onSecondaryContainer,
                maxLines = 1,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.secondaryContainer)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * A source with results: icon, name, language and how many results; a tap on this top row opens the source with
 * the same search. [content] holds the covers.
 */
@Composable
fun GlobalSearchSourceCard(
    name: String,
    subtitle: String,
    isPinned: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onClick)
                    .heightIn(min = 60.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                icon()
                Column(modifier = Modifier.weight(1f)) {
                    GlobalSearchSourceName(name = name, isPinned = isPinned, isCurrent = isCurrent)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                CardEntryArrow()
            }
            content()
        }
    }
}

/** "Italian · 20+ results" under the name of a source. */
@Composable
fun globalSearchSourceSubtitle(
    language: String,
    count: Int,
    hasNextPage: Boolean,
): String {
    val results = if (hasNextPage) {
        stringResource(TLMR.strings.anitenshi_global_search_results_more, count)
    } else {
        pluralStringResource(TLMR.plurals.anitenshi_global_search_results, count, count)
    }
    return listOf(language, results).filter { it.isNotBlank() }.joinToString(" · ")
}

/** The sources still searching, as small pills in one card. */
@Composable
fun GlobalSearchPendingGroup(
    names: List<String>,
    modifier: Modifier = Modifier,
) {
    CardGroup(
        title = stringResource(TLMR.strings.anitenshi_global_search_pending, names.size),
        modifier = modifier,
    ) {
        FlowRow(
            modifier = Modifier.padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            names.forEach { name ->
                GlobalSearchChip(name = name, loading = true)
            }
        }
    }
}

/**
 * The sources that found nothing, folded into one row that lists their names; open, each one is a pill that opens
 * the source.
 */
@Composable
fun <T> GlobalSearchNoResultsGroup(
    sources: List<T>,
    name: (T) -> String,
    onClick: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var expanded by rememberSaveable { mutableStateOf(false) }
    CardGroup(
        title = stringResource(TLMR.strings.anitenshi_global_search_no_results_group, sources.size),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (expanded) {
                        stringResource(TLMR.strings.anitenshi_global_search_hide_sources)
                    } else {
                        stringResource(TLMR.strings.anitenshi_global_search_show_sources)
                    },
                    onClick = { expanded = !expanded },
                )
                .heightIn(min = 60.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Search,
                    contentDescription = null,
                    tint = colors.outline,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = if (expanded) {
                    stringResource(TLMR.strings.anitenshi_global_search_tap_source)
                } else {
                    sources.joinToString(" · ") { name(it) }
                },
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) MaterialSymbols.Rounded.ExpandLess else MaterialSymbols.Rounded.ExpandMore,
                contentDescription = null,
                tint = colors.outline,
                modifier = Modifier.size(20.dp),
            )
        }
        androidx.compose.animation.AnimatedVisibility(visible = expanded) {
            FlowRow(
                modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sources.forEach { source ->
                    GlobalSearchChip(name = name(source), onClick = { onClick(source) })
                }
            }
        }
    }
}

@Composable
private fun GlobalSearchChip(
    name: String,
    loading: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .widthIn(max = 220.dp)
            .clip(CircleShape)
            .background(colors.surfaceContainerHigh)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 32.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                color = colors.secondaryInk,
                trackColor = colors.outlineVariant,
                strokeWidth = 2.dp,
            )
        }
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The card of the sources that did not answer; the rows go in [content] (see [GlobalSearchErrorRow]). */
@Composable
fun GlobalSearchErrorGroup(
    count: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    CardGroup(
        title = stringResource(TLMR.strings.anitenshi_global_search_errors, count),
        modifier = modifier,
    ) {
        content()
    }
}

/**
 * A source that did not answer: its name, the reason as the source wrote it, and "Retry" for it alone. A tap on the
 * row opens the source, where its own page may say more.
 *
 * @param compact under 360 dp "Retry" keeps only its icon.
 */
@Composable
fun GlobalSearchErrorRow(
    name: String,
    message: String?,
    isCurrent: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    onRetry: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
    ) {
        icon()
        Column(modifier = Modifier.weight(1f)) {
            GlobalSearchSourceName(name = name, isPinned = false, isCurrent = isCurrent)
            Text(
                text = message?.takeIf { it.isNotBlank() } ?: stringResource(MR.strings.unknown_error),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (compact) {
            IconButton(onClick = onRetry) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Refresh,
                    contentDescription = stringResource(MR.strings.action_retry),
                    tint = colors.primary,
                )
            }
        } else {
            TextButton(
                onClick = onRetry,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(MR.strings.action_retry),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * The groups at the bottom of the list. On phones, one under the other: still searching, no results, no answer. On
 * tablets "still searching" and "no answer" side by side, then "no results" across the page. A null group is left
 * out.
 */
fun LazyGridScope.globalSearchGroups(
    wide: Boolean,
    pending: (@Composable (Modifier) -> Unit)?,
    noResults: (@Composable (Modifier) -> Unit)?,
    errors: (@Composable (Modifier) -> Unit)?,
) {
    if (wide) {
        if (pending != null || errors != null) {
            item(key = "pending-errors", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier.animateItem(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        (pending ?: errors)?.invoke(Modifier)
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        if (pending != null) errors?.invoke(Modifier)
                    }
                }
            }
        }
        if (noResults != null) {
            item(key = "no-results", span = { GridItemSpan(maxLineSpan) }) {
                noResults(Modifier.animateItem())
            }
        }
    } else {
        listOf("pending" to pending, "no-results" to noResults, "errors" to errors).forEach { (key, group) ->
            if (group != null) {
                item(key = key, span = { GridItemSpan(maxLineSpan) }) {
                    group(Modifier.animateItem())
                }
            }
        }
    }
}
