package mihon.feature.migration.config

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.browse.manga.components.MangaSourceIcon
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.browse.manga.migration.search.MigrateMangaSearchScreen
import eu.kanade.tachiyomi.util.system.LocaleHelper
import kotlinx.coroutines.flow.update
import androidx.compose.ui.platform.LocalContext
import mihon.app.di.appGraph
import mihon.feature.migration.list.MangaMigrationListScreen
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.source.manga.model.Source
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.components.Pill
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.shouldExpandFAB

class MangaMigrationConfigScreen(private val mangaIds: Collection<Long>) : Screen() {

    constructor(mangaId: Long) : this(listOf(mangaId))

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow

        val screenModel = rememberScreenModel {
            val appGraph = context.appGraph
            ScreenModel(
                sourceManager = appGraph.mangaSourceManager,
                sourcePreferences = appGraph.sourcePreferences,
            )
        }
        val state by screenModel.state.collectAsState()

        var migrationSheetOpen by rememberSaveable { mutableStateOf(false) }

        fun continueMigration(openSheet: Boolean, extraSearchQuery: String?) {
            val mangaId = mangaIds.singleOrNull()
            if (mangaId == null && openSheet) {
                migrationSheetOpen = true
                return
            }
            val screen = if (mangaId == null) {
                MangaMigrationListScreen(mangaIds, extraSearchQuery)
            } else {
                MigrateMangaSearchScreen(mangaId)
            }
            navigator.replace(screen)
        }

        if (state.isLoading) {
            LoadingScreen()
            return
        }

        val chosenCount = state.sources.count { it.id in state.includedSourceIds }
        val selection = migrationSourcesSelection(
            sourceIds = state.sources.map { it.id },
            pinnedSourceIds = state.pinnedSourceIds,
            includedSourceIds = state.includedSourceIds,
        )

        Scaffold(
            // AniTenshi: a plain title with how many sources are ticked, and labelled chips in place of the
            // three look-alike icons (select enabled / select pinned / select none)
            topBar = {
                MigrationSourcesTopBar(
                    chosenCount = chosenCount,
                    totalCount = state.sources.size,
                    selection = selection,
                    hasPinnedSources = state.sources.any { it.id in state.pinnedSourceIds },
                    navigateUp = navigator::pop,
                    onSelectAll = screenModel::selectAll,
                    onSelectPinned = screenModel::selectOnlyPinned,
                    onSelectNone = screenModel::unselectAll,
                )
            },
            floatingActionButton = {
                val lazyListState = rememberLazyListState()
                SmallExtendedFloatingActionButton(
                    text = { Text(text = stringResource(MR.strings.migrationConfigScreen_continueButtonText)) },
                    icon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                        )
                    },
                    onClick = { continueMigration(true, null) },
                    expanded = lazyListState.shouldExpandFAB(),
                )
            },
        ) { contentPadding ->
            val lazyListState = rememberLazyListState()
            val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
                screenModel.reorderSources(from.index, to.index)
            }

            FastScrollLazyColumn(
                state = lazyListState,
                contentPadding = contentPadding,
            ) {
                itemsIndexed(
                    items = state.sources,
                    key = { _, source -> source.id },
                ) { index, source ->
                    ReorderableItem(reorderableState, key = source.id) { isDragging ->
                        val elevation by animateDpAsState(if (isDragging) 4.dp else 0.dp)
                        ElevatedCard(
                            shape = RoundedCornerShape(0.dp),
                            elevation = CardDefaults.elevatedCardElevation(defaultElevation = elevation),
                        ) {
                            MigrationSourceItem(
                                source = source,
                                isSelected = source.id in state.includedSourceIds,
                                isPinned = source.id in state.pinnedSourceIds,
                                onSelect = { screenModel.toggleSource(source.id) },
                            )
                        }
                    }
                }
            }
        }

        if (migrationSheetOpen) {
            MangaMigrationConfigScreenSheet(
                onDismissRequest = { migrationSheetOpen = false },
                onStartMigration = { extraSearchQuery ->
                    migrationSheetOpen = false
                    continueMigration(false, extraSearchQuery)
                },
            )
        }
    }

    private class ScreenModel(
        private val sourceManager: MangaSourceManager,
        private val sourcePreferences: SourcePreferences,
    ) : StateScreenModel<ScreenModel.State>(State()) {

        init {
            screenModelScope.launchIO {
                initSources()
            }
        }

        private suspend fun initSources() {
            val languages = sourcePreferences.enabledLanguages.get()
            val pinnedSources = sourcePreferences.pinnedMangaSources.get().mapNotNull { it.toLongOrNull() }
            val includedSources = sourcePreferences.migrationMangaSources.get()
            val sources = sourceManager.getCatalogueSources()
                .filterIsInstance<HttpSource>()
                .filter { it.lang in languages }
                .sortedWith(
                    compareByDescending<HttpSource> { it.id in includedSources }
                        .thenByDescending { it.id in pinnedSources }
                        .thenBy { it.name }
                        .thenBy { it.lang },
                )
                .map { it.toDomainSource() }

            mutableState.update {
                it.copy(
                    sources = sources,
                    includedSourceIds = includedSources,
                    pinnedSourceIds = pinnedSources.toSet(),
                )
            }
        }

        fun toggleSource(sourceId: Long) {
            mutableState.update { state ->
                val includedSourceIds = if (sourceId in state.includedSourceIds) {
                    state.includedSourceIds - sourceId
                } else {
                    state.includedSourceIds + sourceId
                }
                sourcePreferences.migrationMangaSources.set(includedSourceIds)
                state.copy(includedSourceIds = includedSourceIds)
            }
        }

        // AniTenshi: "All" ticks every source on the list, "Only pinned" ticks the pinned ones and nothing
        // else, so that what is ticked always matches the chip. Both keep the order of the list, which is
        // the order the sources are searched in.
        fun selectAll() {
            mutableState.update { state ->
                val includedSourceIds = state.sources.map { it.id }
                sourcePreferences.migrationMangaSources.set(includedSourceIds)
                state.copy(includedSourceIds = includedSourceIds)
            }
        }

        fun selectOnlyPinned() {
            mutableState.update { state ->
                val includedSourceIds = state.sources.map { it.id }.filter { it in state.pinnedSourceIds }
                sourcePreferences.migrationMangaSources.set(includedSourceIds)
                state.copy(includedSourceIds = includedSourceIds)
            }
        }

        fun unselectAll() {
            mutableState.update { state ->
                sourcePreferences.migrationMangaSources.set(emptyList())
                state.copy(includedSourceIds = emptyList())
            }
        }

        fun reorderSources(fromIndex: Int, toIndex: Int) {
            mutableState.update { state ->
                val sources = state.sources.toMutableList()
                val source = sources.removeAt(fromIndex)
                sources.add(toIndex, source)

                val includedSourceIds = sources.map { it.id }.filter { it in state.includedSourceIds }
                sourcePreferences.migrationMangaSources.set(includedSourceIds)

                state.copy(
                    sources = sources,
                    includedSourceIds = includedSourceIds,
                )
            }
        }

        data class State(
            val isLoading: Boolean = false,
            val sources: List<Source> = emptyList(),
            val includedSourceIds: List<Long> = emptyList(),
            val pinnedSourceIds: Set<Long> = emptySet(),
        )
    }
}

@Composable
private fun ReorderableCollectionItemScope.MigrationSourceItem(
    source: Source,
    isSelected: Boolean,
    isPinned: Boolean,
    onSelect: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onSelect),
        supportingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
            ) {
                Text(
                    text = LocaleHelper.getDisplayName(source.lang),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (source.isStub) {
                    Pill(
                        text = stringResource(MR.strings.not_installed),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        },
        leadingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
            ) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = null,
                )
                MangaSourceIcon(source = source)
            }
        },
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DragHandle,
                    contentDescription = null,
                    modifier = Modifier.draggableHandle(),
                )
            }
        },
        colors = ListItemDefaults.colors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
        ),
        content = {
            MigrationSourceName(name = source.name, isPinned = isPinned)
        },
    )
}

private fun HttpSource.toDomainSource(): Source {
    return Source(
        id = id,
        lang = lang,
        name = name,
        supportsLatest = supportsLatest,
        isStub = false,
    )
}
