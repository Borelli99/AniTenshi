package eu.kanade.presentation.more.storage

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.entries.components.ItemCover
import eu.kanade.tachiyomi.ui.storage.DownloadedItem
import eu.kanade.tachiyomi.ui.storage.DownloadedState
import eu.kanade.tachiyomi.ui.storage.DownloadedTitle
import mihon.presentation.core.util.isTabletUi
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.aboveSelectionBar
import tachiyomi.presentation.core.util.rememberIsTelevisionDevice
import tachiyomi.presentation.core.util.selectionBarRow
import java.util.Calendar
import java.util.Locale

/*
 * AniTenshi: the content of a tab of the "Downloaded" page. On a phone the titles are cards that open in place
 * and show their episodes or chapters; on a tablet the titles are on the left and the one chosen on the right.
 */

private val CardShape = RoundedCornerShape(16.dp)
private val CardTopShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
private val CardBottomShape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)

/** A title with more items than this shows the first [SHORT_LIST] and a row that shows the rest. */
private const val LONG_LIST = 8
private const val SHORT_LIST = 6

@Composable
internal fun DownloadedPageContent(
    page: DownloadedPage,
    contentPadding: PaddingValues,
    onClickSort: () -> Unit,
    onDeleteAll: (DownloadedTitle) -> Unit,
) {
    val state = page.state
    when {
        state.isLoading -> LoadingScreen()
        !state.hasDownloads -> DownloadedEmpty(page.isManga, page.onOpenLibrary, contentPadding)
        isTabletUi() -> TabletContent(page, contentPadding, onClickSort, onDeleteAll)
        else -> PhoneContent(page, contentPadding, onClickSort, onDeleteAll)
    }
}

@Composable
private fun PhoneContent(
    page: DownloadedPage,
    contentPadding: PaddingValues,
    onClickSort: () -> Unit,
    onDeleteAll: (DownloadedTitle) -> Unit,
) {
    val state = page.state
    var expanded by rememberSaveable { mutableStateOf(setOf<Long>()) }
    var showingAll by rememberSaveable { mutableStateOf(setOf<Long>()) }
    val cardColor = MaterialTheme.colorScheme.surfaceContainer

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            // On a TV the list ends above the bar for the selected downloads
            .aboveSelectionBar(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ).aboveSelectionBar(),
    ) {
        item(key = "summary") { SummaryCard(page) }
        item(key = "filters") { FilterRow(state, onClickSort) }
        if (state.titles.isEmpty()) {
            item(key = "nothing") { NothingHere() }
        }
        state.titles.forEach { title ->
            val isOpen = title.id in expanded
            item(key = "title-${title.id}") {
                TitleHeader(
                    title = title,
                    isManga = page.isManga,
                    shape = if (isOpen) CardTopShape else CardShape,
                    onClick = { expanded = if (isOpen) expanded - title.id else expanded + title.id },
                    onLongClick = { page.onToggleTitle(title.id) },
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .animateItem(),
                ) {
                    Icon(
                        imageVector = if (isOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
            if (isOpen) {
                item(key = "actions-${title.id}") {
                    TitleActions(
                        isManga = page.isManga,
                        onOpen = { page.onOpenTitle(title.id) },
                        onDeleteAll = { onDeleteAll(title) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(start = 10.dp, end = 10.dp, bottom = 6.dp),
                    )
                }
                val short = title.items.size > LONG_LIST && title.id !in showingAll
                val shown = if (short) title.items.take(SHORT_LIST) else title.items
                itemRows(page, shown, background = cardColor)
                if (short) {
                    item(key = "more-${title.id}") {
                        ShowMoreRow(
                            isManga = page.isManga,
                            count = title.items.size - shown.size,
                            onClick = { showingAll = showingAll + title.id },
                        )
                    }
                }
                item(key = "end-${title.id}") {
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainer, CardBottomShape),
                    )
                }
            }
        }
    }
}

@Composable
private fun TabletContent(
    page: DownloadedPage,
    contentPadding: PaddingValues,
    onClickSort: () -> Unit,
    onDeleteAll: (DownloadedTitle) -> Unit,
) {
    val state = page.state
    var chosenId by rememberSaveable { mutableStateOf<Long?>(null) }
    val chosen = state.titles.find { it.id == chosenId } ?: state.titles.firstOrNull()
    val bottom = contentPadding.calculateBottomPadding() + 16.dp
    val cardColor = MaterialTheme.colorScheme.surfaceContainer

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            // On a TV the lists end above the bar for the selected downloads
            .aboveSelectionBar(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(0.42f)
                .fillMaxHeight(),
            contentPadding = PaddingValues(top = 12.dp, bottom = bottom).aboveSelectionBar(),
        ) {
            item(key = "summary") { SummaryCard(page) }
            item(key = "filters") { FilterRow(state, onClickSort) }
            if (state.titles.isEmpty()) {
                item(key = "nothing") { NothingHere() }
            }
            state.titles.forEach { title ->
                item(key = "title-${title.id}") {
                    val isChosen = title.id == chosen?.id
                    TitleHeader(
                        title = title,
                        isManga = page.isManga,
                        shape = CardShape,
                        color = if (isChosen) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        onClick = { chosenId = title.id },
                        onLongClick = { page.onToggleTitle(title.id) },
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .animateItem(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(0.58f)
                .fillMaxHeight(),
            contentPadding = PaddingValues(top = 12.dp, bottom = bottom).aboveSelectionBar(),
        ) {
            if (chosen != null) {
                item(key = "header-${chosen.id}") {
                    ChosenTitleHeader(
                        title = chosen,
                        isManga = page.isManga,
                        onOpen = { page.onOpenTitle(chosen.id) },
                        onDeleteAll = { onDeleteAll(chosen) },
                    )
                }
                item(key = "gap") { Spacer(Modifier.height(10.dp)) }
                itemRows(page, chosen.items, background = cardColor, rounded = true)
                item(key = "hint") {
                    Text(
                        text = stringResource(
                            if (page.isManga) {
                                TLMR.strings.anitenshi_downloaded_hint_manga
                            } else {
                                TLMR.strings.anitenshi_downloaded_hint_anime
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    )
                }
            }
        }
    }
}

/** The rows of some episodes or chapters, on the card of their title. */
private fun LazyListScope.itemRows(
    page: DownloadedPage,
    items: List<DownloadedItem>,
    background: Color,
    rounded: Boolean = false,
) {
    itemsIndexed(items, key = { _, item -> "item-${item.id}" }) { index, item ->
        val shape = when {
            !rounded -> RectangleShape
            items.size == 1 -> CardShape
            index == 0 -> CardTopShape
            index == items.lastIndex -> CardBottomShape
            else -> RectangleShape
        }
        val selectionMode = page.state.selectionMode
        ItemRow(
            item = item,
            isManga = page.isManga,
            selected = item.id in page.state.selection,
            selectionMode = selectionMode,
            onClick = { if (selectionMode) page.onToggleItem(item.id) else page.onOpenItem(item) },
            onLongClick = { page.onToggleItem(item.id) },
            modifier = Modifier
                .background(background, shape)
                .padding(vertical = if (rounded && (index == 0 || index == items.lastIndex)) 4.dp else 0.dp),
        )
    }
}

/** At the top: how much the downloads of this tab take, and where they stand on the disk. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryCard(page: DownloadedPage) {
    val state = page.state
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(colors.surfaceContainer)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatSize(state.totalSize),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
            )
            if (!state.isMeasured) {
                Spacer(Modifier.width(12.dp))
                val measuring = stringResource(TLMR.strings.anitenshi_downloaded_measuring)
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(16.dp)
                        .semantics { contentDescription = measuring },
                    strokeWidth = 2.dp,
                    color = colors.primary,
                )
            }
        }
        val titleCount = state.totalTitles
        val titles = pluralStringResource(TLMR.plurals.anitenshi_downloaded_titles, titleCount, titleCount)
        Text(
            text = titles + " · " + itemCount(page.isManga, state.totalItems),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )

        val disk = state.disk ?: return@Column
        val used = (disk.total - disk.free).coerceAtLeast(0L)
        val mine = state.totalSize.coerceAtMost(used)
        val rest = used - mine
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(colors.outlineVariant),
        ) {
            // A sliver at least, so that small downloads still show
            val mineWeight = if (mine > 0L) maxOf(mine.toFloat() / disk.total, 0.01f) else 0f
            val restWeight = rest.toFloat() / disk.total
            val freeWeight = 1f - mineWeight - restWeight
            BarPart(mineWeight, colors.primary)
            BarPart(restWeight, colors.outline)
            if (freeWeight > 0f) Spacer(Modifier.weight(freeWeight))
        }
        Spacer(Modifier.height(10.dp))
        val label = state.categories.find { it.id == state.category }?.let { categoryName(it) }
            ?: stringResource(if (page.isManga) AYMR.strings.label_manga else AYMR.strings.label_anime)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LegendEntry(color = colors.primary, text = label)
            LegendEntry(
                color = colors.outline,
                text = stringResource(
                    when {
                        // A TV has the tablet look, but it is no tablet
                        rememberIsTelevisionDevice() -> TLMR.strings.anitenshi_downloaded_rest_device
                        isTabletUi() -> TLMR.strings.anitenshi_downloaded_rest_tablet
                        else -> TLMR.strings.anitenshi_downloaded_rest_phone
                    },
                ) + " " + formatSize(rest),
            )
            LegendEntry(
                color = null,
                text = stringResource(TLMR.strings.anitenshi_downloaded_free) + " " + formatSize(disk.free),
            )
        }
    }
}

@Composable
private fun RowScope.BarPart(weight: Float, color: Color) {
    if (weight <= 0f) return
    Box(
        modifier = Modifier
            .weight(weight)
            .fillMaxHeight()
            .background(color),
    )
}

/** A dot and what it stands for; no color is the free space, an empty dot. */
@Composable
private fun LegendEntry(color: Color?, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .then(
                    if (color != null) {
                        Modifier.background(color)
                    } else {
                        Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    },
                ),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The order and the category: both open the sort and filter panel. */
@Composable
private fun FilterRow(state: DownloadedState, onClickSort: () -> Unit) {
    Row(
        modifier = Modifier.padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Pill(
            text = sortLabel(state.sort),
            onClick = onClickSort,
            leadingIcon = Icons.Outlined.SwapVert,
            gold = true,
        )
        if (state.hasCategories()) {
            Pill(
                text = state.categories.find { it.id == state.category }?.let { categoryName(it) }
                    ?: stringResource(TLMR.strings.anitenshi_downloaded_all_categories),
                onClick = onClickSort,
                trailingIcon = Icons.Outlined.ArrowDropDown,
            )
        }
    }
}

/** An outlined pill with an icon: gold for the main one, neutral for the others. */
@Composable
private fun Pill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    gold: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = if (gold) colors.primary else colors.onSurface,
        border = BorderStroke(1.dp, if (gold) colors.primary else colors.outline),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .heightIn(min = 36.dp)
                .padding(
                    start = if (leadingIcon != null) 12.dp else 14.dp,
                    end = if (trailingIcon != null) 8.dp else 14.dp,
                ),
        ) {
            leadingIcon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) }
            Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            trailingIcon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(20.dp)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TitleHeader(
    title: DownloadedTitle,
    isManga: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(color)
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ItemCover.Book(
            data = title.cover,
            modifier = Modifier.width(44.dp),
            shape = RoundedCornerShape(8.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!title.inLibrary) {
                NotInLibraryTag(Modifier.padding(vertical = 3.dp))
            }
            Text(
                text = titleDetails(title, isManga),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

/** "4 episodes · 4,96 GB", with dots while the size is still being read. */
@Composable
private fun titleDetails(title: DownloadedTitle, isManga: Boolean): String {
    val size = if (title.isMeasured) formatSize(title.size) else "…"
    return itemCount(isManga, title.items.size) + " · " + size
}

@Composable
private fun NotInLibraryTag(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(TLMR.strings.anitenshi_downloaded_not_in_library),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** "Open the anime" and "Delete all", under an open title. */
@Composable
private fun TitleActions(
    isManga: Boolean,
    onOpen: () -> Unit,
    onDeleteAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Pill(
            text = stringResource(
                if (isManga) {
                    TLMR.strings.anitenshi_downloaded_open_manga
                } else {
                    TLMR.strings.anitenshi_downloaded_open_anime
                },
            ),
            onClick = onOpen,
            leadingIcon = Icons.AutoMirrored.Outlined.OpenInNew,
            gold = true,
        )
        Pill(
            text = stringResource(TLMR.strings.anitenshi_downloaded_delete_all),
            onClick = onDeleteAll,
            leadingIcon = Icons.Outlined.Delete,
        )
    }
}

/** On a tablet, at the top of the right side: the chosen title, bigger, with its actions. */
@Composable
private fun ChosenTitleHeader(
    title: DownloadedTitle,
    isManga: Boolean,
    onOpen: () -> Unit,
    onDeleteAll: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ItemCover.Book(
                data = title.cover,
                modifier = Modifier.width(64.dp),
                shape = RoundedCornerShape(10.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!title.inLibrary) {
                    NotInLibraryTag(Modifier.padding(vertical = 4.dp))
                }
                Text(
                    text = titleDetails(title, isManga),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TitleActions(isManga = isManga, onOpen = onOpen, onDeleteAll = onDeleteAll)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemRow(
    item: DownloadedItem,
    isManga: Boolean,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .selectionBarRow()
            .clip(RoundedCornerShape(12.dp))
            .then(if (selected) Modifier.background(colors.secondaryContainer) else Modifier)
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(40.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (selectionMode) {
                SelectionMark(selected)
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isManga) Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = itemLabel(item, isManga),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = itemDetails(item, isManga),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = if (item.size >= 0L) formatSize(item.size) else "…",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurface,
        )
    }
}

/** While selecting, in place of the play or book icon: a gold circle with a tick, or an empty one. */
@Composable
private fun SelectionMark(selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .then(
                if (selected) {
                    Modifier.background(colors.primary)
                } else {
                    Modifier.border(2.dp, colors.outline, CircleShape)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** "Episode 3", or the name the source gives when there's no number. */
@Composable
private fun itemLabel(item: DownloadedItem, isManga: Boolean): String {
    if (item.number < 0) return item.name
    val number = formatNumber(isManga, item.number)
    return if (isManga) {
        stringResource(MR.strings.display_mode_chapter, number)
    } else {
        stringResource(AYMR.strings.display_mode_episode, number)
    }
}

/** "Watched · downloaded on 2 Dec", "Stopped at 12:40", "Stopped at page 12". */
@Composable
private fun itemDetails(item: DownloadedItem, isManga: Boolean): String {
    val progress = when {
        item.done -> stringResource(
            if (isManga) TLMR.strings.anitenshi_downloaded_read else TLMR.strings.anitenshi_downloaded_seen,
        )

        item.position > 0L && isManga -> stringResource(
            TLMR.strings.anitenshi_downloaded_stopped_at_page,
            item.position.toInt(),
        )

        item.position > 0L -> stringResource(TLMR.strings.anitenshi_downloaded_stopped_at, formatTime(item.position))

        else -> stringResource(
            if (isManga) TLMR.strings.anitenshi_downloaded_unread else TLMR.strings.anitenshi_downloaded_unseen,
        )
    }
    if (item.savedAt <= 0L) return progress
    return progress + " · " + stringResource(TLMR.strings.anitenshi_downloaded_saved_on, formatDate(item.savedAt))
}

/** "2 Dec", with the year only when it isn't this year's. */
@Composable
private fun formatDate(millis: Long): String {
    val year = Calendar.getInstance().get(Calendar.YEAR)
    val itemYear = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.YEAR)
    var flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
    if (itemYear == year) flags = flags or DateUtils.FORMAT_NO_YEAR
    return DateUtils.formatDateTime(LocalContext.current, millis, flags)
}

/** "12:40" or "1:02:05". */
private fun formatTime(millis: Long): String {
    val seconds = millis / 1000
    val hours = seconds / 3600
    val minutes = seconds % 3600 / 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds % 60)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds % 60)
    }
}

/** Under the first items of a long list: shows the others. */
@Composable
private fun ShowMoreRow(isManga: Boolean, count: Int, onClick: () -> Unit) {
    Text(
        text = pluralStringResource(
            if (isManga) {
                TLMR.plurals.anitenshi_downloaded_more_chapters
            } else {
                TLMR.plurals.anitenshi_downloaded_more_episodes
            },
            count,
            count,
        ),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

/** When the category or the search leaves nothing. */
@Composable
private fun NothingHere() {
    Text(
        text = stringResource(TLMR.strings.anitenshi_downloaded_nothing_here),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp),
    )
}

/** Nothing downloaded in this tab: what the page is for, how to download, and the way to the library. */
@Composable
private fun DownloadedEmpty(
    isManga: Boolean,
    onOpenLibrary: () -> Unit,
    contentPadding: PaddingValues,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 32.dp, end = 32.dp, top = 32.dp, bottom = contentPadding.calculateBottomPadding() + 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(colors.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.DownloadDone,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(44.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(
                if (isManga) {
                    TLMR.strings.anitenshi_downloaded_empty_manga
                } else {
                    TLMR.strings.anitenshi_downloaded_empty_anime
                },
            ),
            style = MaterialTheme.typography.titleLarge,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(
                if (isManga) {
                    TLMR.strings.anitenshi_downloaded_empty_info_manga
                } else {
                    TLMR.strings.anitenshi_downloaded_empty_info_anime
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(
                if (isManga) {
                    TLMR.strings.anitenshi_downloaded_empty_how_manga
                } else {
                    TLMR.strings.anitenshi_downloaded_empty_how_anime
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onOpenLibrary,
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Icon(
                imageVector = if (isManga) Icons.Outlined.CollectionsBookmark else Icons.Outlined.VideoLibrary,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(
                    if (isManga) {
                        TLMR.strings.anitenshi_downloaded_open_manga_library
                    } else {
                        TLMR.strings.anitenshi_downloaded_open_anime_library
                    },
                ),
            )
        }
    }
}
