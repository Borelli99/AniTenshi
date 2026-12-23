package eu.kanade.tachiyomi.ui.player.loader

import eu.kanade.tachiyomi.animesource.model.Hoster

/**
 * AniTenshi: reading a hoster's links again gives the episode a new list, with every other hoster
 * unchanged and in its place. Work started for the list it replaced still belongs to the episode:
 * dropping it would leave the other hosters loading forever, or never tried.
 */
class HosterListVersions {

    @Volatile
    private var versions: List<List<Hoster>> = emptyList()

    /** [new] is [old] with one hoster read again. */
    @Synchronized
    fun add(old: List<Hoster>, new: List<Hoster>) {
        versions = versions.takeIf { known -> old in known }.orEmpty().ifEmpty { listOf(old) } + listOf(new)
    }

    fun sameEpisode(first: List<Hoster>, second: List<Hoster>): Boolean {
        // A list with the very same hosters is the same list: the state flow keeps the one it has.
        if (first == second) return true
        val known = versions
        return first in known && second in known
    }
}
