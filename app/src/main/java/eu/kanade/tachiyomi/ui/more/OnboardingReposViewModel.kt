package eu.kanade.tachiyomi.ui.more

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.more.settings.screen.browse.components.ExtensionStoreWrongList
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.data.extension.service.ExtensionStoreKindChecker
import mihon.domain.extension.anime.interactor.AddAnimeExtensionStore
import mihon.domain.extension.anime.interactor.GetAnimeExtensionStores
import mihon.domain.extension.anime.interactor.RemoveAnimeExtensionStore
import mihon.domain.extension.manga.interactor.AddMangaExtensionStore
import mihon.domain.extension.manga.interactor.GetMangaExtensionStores
import mihon.domain.extension.manga.interactor.RemoveMangaExtensionStore
import mihon.domain.extension.model.ExtensionStore
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.system.logcat

/**
 * AniTenshi: adds the first anime and manga repos from the first-launch screens, and removes them again.
 * A repo of the other kind (a manga repo pasted among the anime ones, or the opposite) is not added where it
 * would show no extension: the screen offers to add it to the right list.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class OnboardingReposViewModel(
    private val addAnimeExtensionStore: AddAnimeExtensionStore,
    private val addMangaExtensionStore: AddMangaExtensionStore,
    private val removeAnimeExtensionStore: RemoveAnimeExtensionStore,
    private val removeMangaExtensionStore: RemoveMangaExtensionStore,
    getAnimeExtensionStores: GetAnimeExtensionStores,
    getMangaExtensionStores: GetMangaExtensionStores,
    private val animeExtensionManager: AnimeExtensionManager,
    private val mangaExtensionManager: MangaExtensionManager,
    private val sourcePreferences: SourcePreferences,
    private val kindChecker: ExtensionStoreKindChecker,
) : ViewModel() {

    val animeStores: StateFlow<List<ExtensionStore>> = getAnimeExtensionStores.subscribe()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val mangaStores: StateFlow<List<ExtensionStore>> = getMangaExtensionStores.subscribe()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _anime = MutableStateFlow(AddState())
    val anime: StateFlow<AddState> = _anime.asStateFlow()

    private val _manga = MutableStateFlow(AddState())
    val manga: StateFlow<AddState> = _manga.asStateFlow()

    fun addAnimeRepo(url: String) = add(url.trim(), isManga = false)

    fun addMangaRepo(url: String) = add(url.trim(), isManga = true)

    private fun add(url: String, isManga: Boolean) {
        val state = state(isManga)
        if (url.isBlank() || state.value.processing) return
        viewModelScope.launch {
            state.update { AddState(processing = true) }
            val otherList = kindChecker.otherListFor(url, isManga)
            if (otherList != null) {
                val otherStores = if (isManga) animeStores.value else mangaStores.value
                state.update {
                    AddState(
                        wrongList = ExtensionStoreWrongList(
                            url = url,
                            isMangaRepo = !isManga,
                            alreadyAdded = otherStores.any { it.indexUrl == otherList.indexUrl || it.indexUrl == url },
                        ),
                    )
                }
                return@launch
            }
            insert(url, isManga)
        }
    }

    /** "Add to manga" / "Add to anime" on the notice: the repo goes to the other list, with no new check. */
    fun addToOtherList(fromManga: Boolean) {
        val from = state(fromManga)
        val url = from.value.wrongList?.url ?: return
        val to = state(!fromManga)
        if (to.value.processing) return
        from.update { AddState() }
        viewModelScope.launch {
            to.update { AddState(processing = true) }
            insert(url, isManga = !fromManga)
        }
    }

    fun dismissWrongList(isManga: Boolean) {
        state(isManga).update { AddState() }
    }

    /** Same as removing a repo in Settings › Browse › extension repos. */
    fun removeRepo(store: ExtensionStore, isManga: Boolean) {
        val disabledRepos = sourcePreferences.disabledRepos.get()
        if (store.indexUrl in disabledRepos) {
            sourcePreferences.disabledRepos.set(disabledRepos - store.indexUrl)
        }
        viewModelScope.launchIO {
            if (isManga) {
                removeMangaExtensionStore(store.indexUrl)
                mangaExtensionManager.findAvailableExtensions()
            } else {
                removeAnimeExtensionStore(store.indexUrl)
                animeExtensionManager.findAvailableExtensions()
            }
        }
    }

    private suspend fun insert(url: String, isManga: Boolean) {
        val state = state(isManga)
        val result = if (isManga) addMangaExtensionStore(url) else addAnimeExtensionStore(url)
        result
            .onSuccess {
                if (isManga) {
                    mangaExtensionManager.findAvailableExtensions()
                } else {
                    animeExtensionManager.findAvailableExtensions()
                }
                state.update { AddState() }
            }
            .onFailure { error ->
                // The technical message goes to the log; the field shows a plain sentence, as in Settings.
                logcat(LogPriority.WARN, error) { "Unable to add the extension repo" }
                state.update { AddState(failed = true) }
            }
    }

    private fun state(isManga: Boolean) = if (isManga) _manga else _anime

    @Immutable
    data class AddState(
        val processing: Boolean = false,
        val failed: Boolean = false,
        val wrongList: ExtensionStoreWrongList? = null,
    )
}
