package eu.kanade.tachiyomi.ui.storage

import androidx.compose.runtime.Immutable
import tachiyomi.domain.category.model.Category

/**
 * AniTenshi: a downloaded episode or chapter on the "Downloaded" page.
 *
 * @param number the episode or chapter number, or -1 when the source doesn't give one (then [name] is shown).
 * @param position how far it was watched (milliseconds) or read (last page read), 0 when not started.
 * @param size how much it takes on disk, -1 until it's been read.
 * @param savedAt when its files were last written, 0 until it's been read.
 */
@Immutable
data class DownloadedItem(
    val id: Long,
    val titleId: Long,
    val number: Double,
    val name: String,
    val done: Boolean,
    val position: Long,
    val size: Long = -1L,
    val savedAt: Long = 0L,
)

/**
 * AniTenshi: an anime or manga with downloads on the "Downloaded" page, its items in number order.
 *
 * @param cover what the cover loader takes (AnimeCover or MangaCover).
 * @param inLibrary false for a title downloaded and then taken out of the library: it's shown with a tag.
 */
@Immutable
data class DownloadedTitle(
    val id: Long,
    val title: String,
    val cover: Any,
    val inLibrary: Boolean,
    val categoryIds: Set<Long>,
    val items: List<DownloadedItem>,
) {
    val size: Long = items.sumOf { it.size.coerceAtLeast(0L) }
    val savedAt: Long = items.maxOfOrNull { it.savedAt } ?: 0L

    /** True once the size of every item is known. */
    val isMeasured: Boolean = items.all { it.size >= 0L }
}

/** AniTenshi: how the "Downloaded" page orders its titles; the values are saved in the preferences. */
enum class DownloadedSort(val value: Int) {
    Size(0),
    Name(1),
    Date(2),
    ;

    companion object {
        fun from(value: Int): DownloadedSort = entries.find { it.value == value } ?: Size
    }
}

/** AniTenshi: the disk the downloads are on, in bytes. */
@Immutable
data class DiskSpace(
    val total: Long,
    val free: Long,
)

@Immutable
data class DownloadedState(
    val isLoading: Boolean = true,
    /** The titles shown: those of [category] that match [searchQuery], in the chosen order. */
    val titles: List<DownloadedTitle> = emptyList(),
    /** Every title with downloads, whatever the filters: the selection can hold items the search hides. */
    val allTitles: List<DownloadedTitle> = emptyList(),
    /** Size, titles and items of [category], whatever the search: the summary card. */
    val totalSize: Long = 0L,
    val totalTitles: Int = 0,
    val totalItems: Int = 0,
    /** False while the sizes are still being read. */
    val isMeasured: Boolean = true,
    val disk: DiskSpace? = null,
    val sort: DownloadedSort = DownloadedSort.Size,
    val reversed: Boolean = false,
    val categories: List<Category> = emptyList(),
    /** The category shown, -1 for all. */
    val category: Long = ALL_CATEGORIES,
    val searchQuery: String? = null,
    /** The ids of the selected episodes or chapters. */
    val selection: Set<Long> = emptySet(),
) {
    val selectionMode: Boolean
        get() = selection.isNotEmpty()

    /** False when there's nothing downloaded at all, whatever the filters. */
    val hasDownloads: Boolean
        get() = allTitles.isNotEmpty()

    /** The selected episodes or chapters, by title. */
    val selectedByTitle: List<Pair<DownloadedTitle, List<DownloadedItem>>>
        get() = allTitles.mapNotNull { title ->
            val items = title.items.filter { it.id in selection }
            if (items.isEmpty()) null else title to items
        }

    companion object {
        const val ALL_CATEGORIES = -1L
    }
}
