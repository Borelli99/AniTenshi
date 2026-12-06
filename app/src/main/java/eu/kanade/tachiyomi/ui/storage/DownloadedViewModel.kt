package eu.kanade.tachiyomi.ui.storage

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.kanade.tachiyomi.data.download.DownloadedFileInfo
import eu.kanade.tachiyomi.data.download.DownloadedFiles
import eu.kanade.tachiyomi.data.download.DownloadedFolder
import eu.kanade.tachiyomi.util.storage.DiskUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.storage.service.StorageManager
import java.text.Collator

/**
 * AniTenshi: the "Downloaded" page, every downloaded episode or chapter one by one, grouped by title, with the
 * space it takes. Shared by the anime and manga tabs: [load] finds what's downloaded, the rest is the same.
 *
 * The list comes at once from the download cache, which knows the names of the downloads; their sizes and dates
 * are read from the disk afterwards, a title at a time (see [DownloadedFiles]).
 */
abstract class DownloadedViewModel<L>(
    private val context: Context,
    private val downloadPreferences: DownloadPreferences,
    private val libraryPreferences: LibraryPreferences,
    private val storageManager: StorageManager,
    private val categoryPreference: Preference<Long>,
) : ViewModel() {

    /**
     * A title found in the downloads: what's shown of it before its sizes are known, the folder it's saved in and
     * the name each of its items has in that folder, by item id.
     */
    protected class Found(
        val title: DownloadedTitle,
        val folder: DownloadedFolder,
        val fileNames: Map<Long, String>,
    ) {
        fun withInfos(infos: Map<String, DownloadedFileInfo>?): DownloadedTitle {
            if (infos == null) return title
            return title.copy(
                items = title.items.map { item ->
                    val info = fileNames[item.id]?.let(infos::get)
                    item.copy(size = info?.size ?: 0L, savedAt = info?.lastModified ?: 0L)
                },
            )
        }
    }

    /** The titles with downloads, with their items, as they're known: null until the first load. */
    private val titles = MutableStateFlow<List<DownloadedTitle>?>(null)
    private val categories = MutableStateFlow<List<Category>>(emptyList())
    private val searchQuery = MutableStateFlow<String?>(null)
    private val selection = MutableStateFlow<Set<Long>>(emptySet())
    private val disk = MutableStateFlow<DiskSpace?>(null)

    private data class Options(
        val sort: DownloadedSort,
        val reversed: Boolean,
        val category: Long,
        val searchQuery: String?,
    )

    private val options = combine(
        downloadPreferences.anitenshiDownloadedSort.changes(),
        downloadPreferences.anitenshiDownloadedSortReversed.changes(),
        categoryPreference.changes(),
        searchQuery,
    ) { sort, reversed, category, query -> Options(DownloadedSort.from(sort), reversed, category, query) }

    val state: StateFlow<DownloadedState> = combine(
        titles,
        categories,
        options,
        selection,
        disk,
    ) { titles, categories, options, selection, disk ->
        buildState(titles, categories, options, selection, disk)
    }
        // Filtering and sorting a few hundred titles: not on the main thread
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, DownloadedState())

    /**
     * Starts following the downloads: call it once, at the end of the subclass's init, when what [load] needs is
     * there.
     */
    protected fun start(
        cacheChanges: Flow<Unit>,
        library: Flow<List<L>>,
        categories: (hideHidden: Boolean) -> Flow<List<Category>>,
    ) {
        viewModelScope.launchIO {
            categories(libraryPreferences.hideHiddenCategoriesSettings.get()).collectLatest { list ->
                this@DownloadedViewModel.categories.value = list
            }
        }
        viewModelScope.launchIO {
            combine(cacheChanges.onStart { emit(Unit) }, library) { _, library -> library }
                .collectLatest { refresh(it) }
        }
    }

    /** The titles that have downloads, without sizes, each with the folder its downloads are in. */
    protected abstract suspend fun load(library: List<L>): List<Found>

    /** Deletes the downloads of these episodes or chapters, and only them. */
    protected abstract suspend fun deleteItems(itemIds: Collection<Long>)

    /** Deletes every download of a title. */
    protected abstract suspend fun deleteTitle(titleId: Long)

    private suspend fun refresh(library: List<L>) {
        val found = load(library)
        var known = found.map { it.withInfos(DownloadedFiles.peek(it.folder)) }
        titles.value = known
        val ids = known.flatMapTo(HashSet()) { title -> title.items.map { it.id } }
        selection.update { selected -> selected.filterTo(HashSet()) { it in ids } }
        disk.value = readDisk()

        found.forEachIndexed { index, title ->
            if (known[index].isMeasured) return@forEachIndexed
            val infos = DownloadedFiles.read(context, title.folder)
            currentCoroutineContext().ensureActive()
            known = known.toMutableList().also { it[index] = title.withInfos(infos) }
            titles.value = known
        }
        disk.value = readDisk()
    }

    private fun readDisk(): DiskSpace? {
        val dir = storageManager.getDownloadsDirectory() ?: return null
        val total = DiskUtil.getTotalStorageSpace(dir)
        val free = DiskUtil.getAvailableStorageSpace(dir)
        return if (total > 0L && free >= 0L) DiskSpace(total, free) else null
    }

    private fun buildState(
        titles: List<DownloadedTitle>?,
        categories: List<Category>,
        options: Options,
        selection: Set<Long>,
        disk: DiskSpace?,
    ): DownloadedState {
        if (titles == null) return DownloadedState(isLoading = true)
        val category = options.category.takeIf { id -> categories.any { it.id == id } }
            ?: DownloadedState.ALL_CATEGORIES
        val ofCategory = if (category == DownloadedState.ALL_CATEGORIES) {
            titles
        } else {
            titles.filter { category in it.categoryIds }
        }
        val query = options.searchQuery?.trim().orEmpty()
        val shown = if (query.isEmpty()) ofCategory else ofCategory.filter { it.title.contains(query, true) }
        return DownloadedState(
            isLoading = false,
            titles = shown.sortedWith(comparator(options.sort, options.reversed)),
            allTitles = titles,
            totalSize = ofCategory.sumOf { it.size },
            totalTitles = ofCategory.size,
            totalItems = ofCategory.sumOf { it.items.size },
            isMeasured = titles.all { it.isMeasured },
            disk = disk,
            sort = options.sort,
            reversed = options.reversed,
            categories = categories,
            category = category,
            searchQuery = options.searchQuery,
            selection = selection,
        )
    }

    private fun comparator(sort: DownloadedSort, reversed: Boolean): Comparator<DownloadedTitle> {
        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
        val byName = compareBy<DownloadedTitle, String>(collator) { it.title }
        // The usual way round: the biggest first, A to Z, the latest download first
        val main = when (sort) {
            DownloadedSort.Size -> compareByDescending<DownloadedTitle> { it.size }
            DownloadedSort.Name -> byName
            DownloadedSort.Date -> compareByDescending<DownloadedTitle> { it.savedAt }
        }
        val ordered = if (reversed) main.reversed() else main
        return ordered.then(byName)
    }

    fun setSort(sort: DownloadedSort) {
        downloadPreferences.anitenshiDownloadedSort.set(sort.value)
    }

    fun setReversed(reversed: Boolean) {
        downloadPreferences.anitenshiDownloadedSortReversed.set(reversed)
    }

    fun setCategory(id: Long) {
        categoryPreference.set(id)
    }

    /** Null closes the search. */
    fun setSearchQuery(query: String?) {
        searchQuery.value = query
    }

    fun toggleSelection(itemId: Long) {
        selection.update { if (itemId in it) it - itemId else it + itemId }
    }

    /** Selects every item of a title, or none of them if they're all selected already. */
    fun toggleTitleSelection(titleId: Long) {
        val ids = state.value.allTitles.find { it.id == titleId }?.items?.map { it.id } ?: return
        selection.update { if (it.containsAll(ids)) it - ids.toSet() else it + ids }
    }

    /** Selects every item of the titles shown. */
    fun selectAll() {
        val ids = state.value.titles.flatMap { title -> title.items.map { it.id } }
        selection.update { it + ids }
    }

    /** Swaps selected and not selected among the items of the titles shown. */
    fun invertSelection() {
        val ids = state.value.titles.flatMap { title -> title.items.map { it.id } }
        selection.update { selected -> ids.filterTo(HashSet()) { it !in selected } }
    }

    fun clearSelection() {
        selection.value = emptySet()
    }

    /** Deletes the selected episodes or chapters, all of them: no setting keeps any. */
    fun deleteSelected() {
        val ids = selection.value
        selection.value = emptySet()
        if (ids.isEmpty()) return
        viewModelScope.launchNonCancellable { deleteItems(ids) }
    }

    fun deleteAll(titleId: Long) {
        selection.update { selected ->
            val ids = state.value.allTitles.find { it.id == titleId }?.items?.map { it.id }.orEmpty()
            selected - ids.toSet()
        }
        viewModelScope.launchNonCancellable { deleteTitle(titleId) }
    }
}
