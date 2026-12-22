package eu.kanade.tachiyomi.ui.home

import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.library.manga.LibraryManga
import kotlin.math.max

/**
 * AniTenshi: the titles of "Continue watching" and "Continue reading", shared by the Home and its widgets so both
 * show the same titles in the same order (widget preview, choice 4A): one per title (the library has one row per
 * category), already started, with something left, not hidden by the user, the most recent first (last watched or
 * read, or a new episode or chapter fetched). A title leaves when everything is watched and comes back with a new
 * episode. One only added to the library isn't there until it's started (Angelo, 22 December 2026).
 */
internal fun <T> continueSelection(
    entries: List<T>,
    hidden: Set<String>,
    limit: Int,
    id: (T) -> Long,
    started: (T) -> Boolean,
    remaining: (T) -> Long,
    lastActivity: (T) -> Long,
): List<T> = entries
    .distinctBy(id)
    .filter { started(it) && remaining(it) > 0 && id(it).toString() !in hidden }
    .sortedByDescending(lastActivity)
    .take(limit)

internal fun List<LibraryAnime>.continueWatching(hidden: Set<String>, limit: Int): List<LibraryAnime> =
    continueSelection(
        entries = this,
        hidden = hidden,
        limit = limit,
        id = { it.id },
        // The history counts too: the first episode can be half watched
        started = { it.hasStarted || it.lastSeen > 0 },
        remaining = { it.unseenCount },
        lastActivity = { max(it.lastSeen, it.episodeFetchedAt) },
    )

internal fun List<LibraryManga>.continueReading(hidden: Set<String>, limit: Int): List<LibraryManga> =
    continueSelection(
        entries = this,
        hidden = hidden,
        limit = limit,
        id = { it.id },
        started = { it.hasStarted || it.lastRead > 0 },
        remaining = { it.unreadCount },
        lastActivity = { max(it.lastRead, it.chapterFetchedAt) },
    )
