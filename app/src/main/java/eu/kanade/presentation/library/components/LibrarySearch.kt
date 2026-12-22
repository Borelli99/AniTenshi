package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.GlobalSearchFilterPills
import eu.kanade.presentation.browse.GlobalSearchStatus
import eu.kanade.presentation.browse.NoSourcesHelp
import eu.kanade.presentation.components.CardEntryArrow
import eu.kanade.presentation.components.CardGroup
import eu.kanade.presentation.components.goldButtonHalo
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.ExpandLess
import mihon.icons.materialsymbols.rounded.ExpandMore
import mihon.icons.materialsymbols.rounded.Explore
import mihon.icons.materialsymbols.rounded.FilterList
import mihon.icons.materialsymbols.rounded.Search
import mihon.icons.materialsymbols.rounded.TravelExplore
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.secondaryInk
import tachiyomi.presentation.core.util.FocusHaloOnly

/*
 * AniTenshi: the pieces of the library's search, which looks in the library and in the installed extensions on one
 * page: «In your library» on top, «From your extensions» under it with the cards of the global search. Approved by
 * Angelo on 2 December 2026 (canvas "AniTenshi – Ricerca globale", boards «Lente unica nelle librerie»).
 */

/** The narrowest a cover of the library section gets: two on a 320 dp phone, three on most phones. */
private val LibraryCoverMinWidth = 100.dp
private val LibraryCoverSpacing = 8.dp

/** Rows shown before «Show all». */
private const val LIBRARY_ROWS_FOLDED = 2

/**
 * «In your library · 8»: the matches of every category in one card, two rows of covers and then «Show all».
 *
 * @param item draws the cover at that place of the matches.
 */
@Composable
fun LibrarySearchSection(
    count: Int,
    query: String,
    hasActiveFilters: Boolean,
    modifier: Modifier = Modifier,
    item: @Composable (index: Int, modifier: Modifier) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // Folded again for each new text
    var expanded by rememberSaveable(query) { mutableStateOf(false) }
    CardGroup(
        title = stringResource(TLMR.strings.anitenshi_library_search_in_library, count),
        modifier = modifier,
    ) {
        if (hasActiveFilters) {
            // The filters of the library (unwatched, downloaded…) still apply to the search, as before
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.FilterList,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(TLMR.strings.anitenshi_library_search_with_filters),
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (count == 0) {
            LibrarySearchRow(
                icon = MaterialSymbols.Rounded.Search,
                iconTint = colors.outline,
                text = stringResource(TLMR.strings.anitenshi_library_search_nothing_in_library, query),
            )
            return@CardGroup
        }
        BoxWithConstraints(modifier = Modifier.padding(6.dp)) {
            val columns = ((maxWidth + LibraryCoverSpacing) / (LibraryCoverMinWidth + LibraryCoverSpacing))
                .toInt()
                .coerceAtLeast(2)
            val folded = columns * LIBRARY_ROWS_FOLDED
            val shown = if (expanded) count else minOf(count, folded)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (0 until shown).chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(LibraryCoverSpacing)) {
                        row.forEach { index -> item(index, Modifier.weight(1f)) }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (count > folded) {
                    TextButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                    ) {
                        Text(
                            text = if (expanded) {
                                stringResource(TLMR.strings.anitenshi_library_search_show_less)
                            } else {
                                stringResource(TLMR.strings.anitenshi_library_search_show_all, count)
                            },
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = if (expanded) {
                                MaterialSymbols.Rounded.ExpandLess
                            } else {
                                MaterialSymbols.Rounded.ExpandMore
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * The top of «From your extensions»: the filter pills, then the row that searches at once while nothing has been
 * searched for this text, or how far the search is and, at the end, what it found.
 *
 * @param sourceCount how many sources "All" searches; null until they are counted.
 * @param searchedQuery the text the extensions were searched for; null while waiting for the typing to stop.
 */
@Composable
fun LibrarySearchExtensionsHeader(
    query: String,
    searchedQuery: String?,
    sourceCount: Int?,
    pinnedCount: Int,
    pinnedOnly: Boolean,
    onSelectPinnedOnly: (Boolean) -> Unit,
    onlyShowHasResults: Boolean,
    onToggleResults: () -> Unit,
    progress: Int,
    total: Int,
    found: Int,
    onSearchNow: () -> Unit,
    onSearchAll: () -> Unit,
    isManga: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(TLMR.strings.anitenshi_library_search_from_extensions),
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .semantics { heading() },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.secondaryInk,
        )
        if (sourceCount == 0) {
            NoSourcesHelp(isManga = isManga) { help ->
                LibrarySearchMessageCard(
                    icon = MaterialSymbols.Rounded.Explore,
                    title = stringResource(TLMR.strings.anitenshi_global_search_no_sources_title),
                    text = help.text,
                ) {
                    LibrarySearchButton(icon = help.buttonIcon, text = help.buttonText, onClick = help.onClick)
                }
            }
            return@Column
        }
        if (sourceCount != null) {
            GlobalSearchFilterPills(
                pinnedOnly = pinnedOnly,
                pinnedCount = pinnedCount,
                allCount = sourceCount,
                onSelectPinnedOnly = onSelectPinnedOnly,
                onlyShowHasResults = onlyShowHasResults,
                onToggleResults = onToggleResults,
                contentPadding = PaddingValues(horizontal = 4.dp),
            )
        }
        if (searchedQuery == null) {
            // Waiting for the typing to stop, or a text too short to search by itself: a tap searches at once
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(modifier = Modifier.padding(6.dp)) {
                    LibrarySearchRow(
                        icon = MaterialSymbols.Rounded.TravelExplore,
                        iconTint = colors.secondaryInk,
                        text = stringResource(TLMR.strings.anitenshi_library_search_extensions, query),
                        textColor = colors.onSurface,
                        onClick = onSearchNow,
                    )
                }
            }
            return@Column
        }
        GlobalSearchStatus(
            progress = progress,
            total = total,
            found = found,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        if (total > 0 && progress == total && found == 0) {
            LibrarySearchMessageCard(
                icon = MaterialSymbols.Rounded.Search,
                title = stringResource(TLMR.strings.anitenshi_library_search_nothing_in_sources, searchedQuery),
                text = if (pinnedOnly) stringResource(TLMR.strings.anitenshi_global_search_only_pinned) else null,
                tip = stringResource(TLMR.strings.anitenshi_global_search_tip),
            ) {
                if (pinnedOnly) {
                    LibrarySearchButton(
                        icon = MaterialSymbols.Rounded.Search,
                        text = stringResource(TLMR.strings.anitenshi_global_search_search_all),
                        onClick = onSearchAll,
                    )
                }
            }
        }
    }
}

/** The page's only filled gold button: the library's + is hidden while searching. */
@Composable
private fun LibrarySearchButton(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FocusHaloOnly {
        Button(
            onClick = onClick,
            modifier = Modifier
                .padding(top = 4.dp)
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
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** A row of the library's search: an icon in its rounded box and a line; with [onClick], an arrow too. */
@Composable
private fun LibrarySearchRow(
    icon: ImageVector,
    iconTint: Color,
    text: String,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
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
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = text,
            style = if (onClick != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = textColor,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onClick != null) CardEntryArrow()
    }
}

/** A short message in a card, for the extensions' part of the page: title, a line, actions, a tip. */
@Composable
private fun LibrarySearchMessageCard(
    icon: ImageVector,
    title: String,
    text: String?,
    tip: String? = null,
    actions: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.secondaryInk,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontSize = 18.sp,
                lineHeight = 26.sp,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .semantics { heading() },
            )
            if (text != null) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 560.dp),
                )
            }
            actions()
            if (tip != null) {
                Text(
                    text = tip,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 560.dp),
                )
            }
        }
    }
}
