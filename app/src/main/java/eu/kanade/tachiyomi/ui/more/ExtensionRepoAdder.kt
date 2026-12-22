package eu.kanade.tachiyomi.ui.more

import dev.zacsweers.metro.Inject
import eu.kanade.presentation.more.settings.screen.browse.components.ExtensionStoreWrongList
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import logcat.LogPriority
import mihon.data.extension.service.ExtensionStoreKindChecker
import mihon.domain.extension.anime.interactor.AddAnimeExtensionStore
import mihon.domain.extension.anime.interactor.GetAnimeExtensionStores
import mihon.domain.extension.manga.interactor.AddMangaExtensionStore
import mihon.domain.extension.manga.interactor.GetMangaExtensionStores
import tachiyomi.core.common.util.system.logcat

/**
 * AniTenshi: adds a repo from its address, for the first launch and for the "Add a repo" panel of Home and of the
 * searches. A repo of the other kind (a manga repo pasted among the anime ones, or the opposite) is not added where
 * it would show no extension: the answer says so, and the screen offers to add it to the right list.
 */
@Inject
class ExtensionRepoAdder(
    private val addAnimeExtensionStore: AddAnimeExtensionStore,
    private val addMangaExtensionStore: AddMangaExtensionStore,
    private val getAnimeExtensionStores: GetAnimeExtensionStores,
    private val getMangaExtensionStores: GetMangaExtensionStores,
    private val animeExtensionManager: AnimeExtensionManager,
    private val mangaExtensionManager: MangaExtensionManager,
    private val kindChecker: ExtensionStoreKindChecker,
) {

    /** Adds [url] to the anime or the manga repos, unless it turns out to be a repo of the other kind. */
    suspend fun add(url: String, isManga: Boolean): Result {
        val otherList = kindChecker.otherListFor(url, isManga) ?: return addUnchecked(url, isManga)
        val otherStores = if (isManga) getAnimeExtensionStores.await() else getMangaExtensionStores.await()
        return Result.WrongList(
            ExtensionStoreWrongList(
                url = url,
                isMangaRepo = !isManga,
                alreadyAdded = otherStores.any { it.indexUrl == otherList.indexUrl || it.indexUrl == url },
            ),
        )
    }

    /** The same with no check of its kind: for "Add to manga" / "Add to anime", where it was just checked. */
    suspend fun addUnchecked(url: String, isManga: Boolean): Result {
        val result = if (isManga) addMangaExtensionStore(url) else addAnimeExtensionStore(url)
        return result.fold(
            onSuccess = {
                if (isManga) {
                    mangaExtensionManager.findAvailableExtensions()
                } else {
                    animeExtensionManager.findAvailableExtensions()
                }
                Result.Added
            },
            onFailure = { error ->
                // The technical message goes to the log; the field shows a plain sentence, as in Settings.
                logcat(LogPriority.WARN, error) { "Unable to add the extension repo" }
                Result.Failed
            },
        )
    }

    sealed interface Result {
        data object Added : Result
        data object Failed : Result
        data class WrongList(val wrongList: ExtensionStoreWrongList) : Result
    }
}
