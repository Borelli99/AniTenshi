package eu.kanade.tachiyomi.ui.home

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.library.manga.LibraryManga

class ContinueSelectionTest {

    private data class Title(val id: Long, val left: Long, val lastActivity: Long, val started: Boolean = true)

    private fun pick(titles: List<Title>, hidden: Set<String> = emptySet(), limit: Int = 30) =
        continueSelection(
            entries = titles,
            hidden = hidden,
            limit = limit,
            id = { it.id },
            started = { it.started },
            remaining = { it.left },
            lastActivity = { it.lastActivity },
        ).map { it.id }

    @Test
    fun mostRecentFirst() {
        val titles = listOf(Title(1, 3, 100), Title(2, 1, 300), Title(3, 5, 200))
        assertEquals(listOf(2L, 3L, 1L), pick(titles))
    }

    @Test
    fun oneRowPerTitleEvenInManyCategories() {
        val titles = listOf(Title(1, 3, 100), Title(1, 3, 100), Title(2, 1, 50))
        assertEquals(listOf(1L, 2L), pick(titles))
    }

    @Test
    fun titlesWithNothingLeftAreLeftOut() {
        val titles = listOf(Title(1, 0, 900), Title(2, 2, 100))
        assertEquals(listOf(2L), pick(titles))
    }

    @Test
    fun titlesHiddenInTheHomeAreLeftOut() {
        val titles = listOf(Title(1, 3, 900), Title(2, 2, 100), Title(3, 1, 50))
        assertEquals(listOf(2L), pick(titles, hidden = setOf("1", "3")))
    }

    @Test
    fun onlyTheFirstOnesWithALimit() {
        val titles = (1L..12L).map { Title(it, 1, it) }
        assertEquals(listOf(12L, 11L, 10L, 9L), pick(titles, limit = 4))
    }

    @Test
    fun titlesNeverStartedAreLeftOut() {
        val titles = listOf(Title(1, 19, 900, started = false), Title(2, 2, 100))
        assertEquals(listOf(2L), pick(titles))
    }

    @Test
    fun animeOnlyAddedToTheLibraryIsLeftOut() {
        val library = listOf(
            libraryAnime(id = 1, seen = 0, lastSeen = 0),
            libraryAnime(id = 2, seen = 0, lastSeen = 50),
            libraryAnime(id = 3, seen = 4, lastSeen = 0),
        )
        // 2: the first episode is half watched; 3: episodes marked as seen, without history
        assertEquals(setOf(2L, 3L), library.continueWatching(emptySet(), 30).map { it.id }.toSet())
    }

    @Test
    fun mangaOnlyAddedToTheLibraryIsLeftOut() {
        val library = listOf(
            libraryManga(id = 1, read = 0, lastRead = 0),
            libraryManga(id = 2, read = 0, lastRead = 50),
            libraryManga(id = 3, read = 4, lastRead = 0),
        )
        assertEquals(setOf(2L, 3L), library.continueReading(emptySet(), 30).map { it.id }.toSet())
    }

    private fun libraryAnime(id: Long, seen: Long, lastSeen: Long) = LibraryAnime(
        anime = Anime.create().copy(id = id),
        category = 0,
        totalCount = 10,
        seenCount = seen,
        bookmarkCount = 0,
        fillermarkCount = 0,
        latestUpload = 0,
        episodeFetchedAt = 100,
        lastSeen = lastSeen,
    )

    private fun libraryManga(id: Long, read: Long, lastRead: Long) = LibraryManga(
        manga = Manga.create().copy(id = id),
        category = 0,
        totalChapters = 10,
        readCount = read,
        bookmarkCount = 0,
        latestUpload = 0,
        chapterFetchedAt = 100,
        lastRead = lastRead,
    )
}
