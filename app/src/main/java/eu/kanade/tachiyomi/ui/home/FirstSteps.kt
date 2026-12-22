package eu.kanade.tachiyomi.ui.home

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import mihon.domain.extension.anime.interactor.GetAnimeExtensionStoreCountAsFlow
import mihon.domain.extension.manga.interactor.GetMangaExtensionStoreCountAsFlow
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import tachiyomi.source.local.entries.manga.LocalMangaSource

/*
 * AniTenshi: the first steps of a new user (Angelo, 22 December 2026: choices 1A 2A 3A 4A). Without a repo there is
 * no extension to install, and without an extension there is nothing to search: Home and the searches say which of
 * the two is missing, instead of sending to pages that are empty too.
 */

/** AniTenshi: the card on top of Home. */
enum class HomeTopCard {
    /** No card: the library has something (or was not read yet). */
    None,

    /** The library is empty, but what is installed is not known yet: nothing shows, so that no card flashes by. */
    Waiting,

    /** The guide on its first step: "Add a repo". */
    AddRepo,

    /** The guide on its second step, with an anime repo (or with both kinds): "Choose an extension" of the anime. */
    PickAnimeExtension,

    /** The second step with manga repos only. */
    PickMangaExtension,

    /** "Your Home is still empty", with "Find an anime". */
    FindAnime,

    /** The same with manga extensions only: "Find a manga", as an anime could not be found. */
    FindManga,

    ;

    /** The two steps are on screen. */
    val isGuide: Boolean
        get() = this == AddRepo || this == PickAnimeExtension || this == PickMangaExtension
}

/** AniTenshi: which card goes on top of Home; every value is null until it has been read. */
fun homeTopCard(
    isLibraryEmpty: Boolean?,
    hasAnimeExtension: Boolean?,
    hasMangaExtension: Boolean?,
    hasAnimeRepo: Boolean?,
    hasMangaRepo: Boolean?,
): HomeTopCard = when {
    isLibraryEmpty != true -> HomeTopCard.None
    hasAnimeExtension == true -> HomeTopCard.FindAnime
    hasAnimeExtension == null || hasMangaExtension == null -> HomeTopCard.Waiting
    hasMangaExtension -> HomeTopCard.FindManga
    hasAnimeRepo == true -> HomeTopCard.PickAnimeExtension
    hasAnimeRepo == null || hasMangaRepo == null -> HomeTopCard.Waiting
    hasMangaRepo -> HomeTopCard.PickMangaExtension
    else -> HomeTopCard.AddRepo
}

/** AniTenshi: what is missing when a search has no source to go through. */
enum class NoSourcesReason {
    /** No extension of this kind, and no repo to take one from. */
    NoRepo,

    /** No extension of this kind, but there is a repo. */
    NoExtension,

    /** The extensions are there: their sources, or their languages, are turned off. */
    TurnedOff,
}

/** AniTenshi: null until it is known. */
fun noSourcesReason(hasExtension: Boolean?, hasRepo: Boolean?): NoSourcesReason? = when {
    hasExtension == true -> NoSourcesReason.TurnedOff
    hasExtension == null || hasRepo == null -> null
    hasRepo -> NoSourcesReason.NoExtension
    else -> NoSourcesReason.NoRepo
}

/** AniTenshi: which extensions and repos there are, by kind. Nothing is emitted before they have been read. */
@Inject
class ExtensionSetup(
    private val animeSourceManager: AnimeSourceManager,
    private val mangaSourceManager: MangaSourceManager,
    private val getAnimeRepoCount: GetAnimeExtensionStoreCountAsFlow,
    private val getMangaRepoCount: GetMangaExtensionStoreCountAsFlow,
) {

    /** Whether an extension of this kind is installed; the local source is not one. */
    fun hasExtension(isManga: Boolean): Flow<Boolean> {
        val known = if (isManga) {
            mangaSourceManager.catalogueSources.map { sources -> sources.any { it.id != LocalMangaSource.ID } }
        } else {
            combine(animeSourceManager.isInitialized, animeSourceManager.sources) { initialized, sources ->
                // The anime sources start empty: until the extensions are loaded none would seem installed
                if (!initialized) return@combine null
                sources.any { it is AnimeCatalogueSource && it.id != LocalAnimeSource.ID }
            }
                .filterNotNull()
        }
        return known.distinctUntilChanged()
    }

    /** Whether there is at least one repo of this kind. */
    fun hasRepo(isManga: Boolean): Flow<Boolean> {
        val count = if (isManga) getMangaRepoCount.subscribe() else getAnimeRepoCount.subscribe()
        return count.map { it > 0 }.distinctUntilChanged()
    }
}
