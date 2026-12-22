package eu.kanade.tachiyomi.ui.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.presentation.more.settings.screen.browse.components.ExtensionStoreWrongList
import eu.kanade.tachiyomi.ui.more.ExtensionRepoAdder
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * AniTenshi: the "Add a repo" panel of the guide in Home and of a search without sources (Angelo, 22 December 2026:
 * choices 2A and 4A). The repo is added as in the first launch ([ExtensionRepoAdder]).
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class AddRepoViewModel(
    private val repoAdder: ExtensionRepoAdder,
) : ViewModel() {

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var opening: String? = null
    private var job: Job? = null

    /**
     * The panel opens on the anime or the manga repos. This outlives the panel, so [opening] tells a new panel, which
     * starts clean, from the same one drawn again after the screen was turned.
     */
    fun start(opening: String, isManga: Boolean) {
        if (this.opening == opening) return
        this.opening = opening
        job?.cancel()
        _state.value = State(isManga = isManga)
    }

    fun selectKind(isManga: Boolean) {
        if (_state.value.processing || _state.value.isManga == isManga) return
        _state.value = State(isManga = isManga)
    }

    fun add(address: String) {
        val url = address.trim()
        val isManga = _state.value.isManga
        if (url.isEmpty()) return
        launchAdding(url, isManga) { repoAdder.add(url, isManga) }
    }

    /** "Add to manga" / "Add to anime" on the notice: the panel moves to that kind, with no new check. */
    fun addToOtherList() {
        val wrongList = _state.value.wrongList ?: return
        launchAdding(wrongList.url, wrongList.isMangaRepo) {
            repoAdder.addUnchecked(wrongList.url, wrongList.isMangaRepo)
        }
    }

    fun dismissWrongList() {
        _state.update { it.copy(wrongList = null) }
    }

    private fun launchAdding(url: String, isManga: Boolean, add: suspend () -> ExtensionRepoAdder.Result) {
        if (_state.value.processing) return
        _state.value = State(isManga = isManga, address = url, processing = true)
        job = viewModelScope.launch {
            val result = add()
            // Another panel was opened meanwhile: this answer is not about it
            ensureActive()
            _state.update {
                when (result) {
                    ExtensionRepoAdder.Result.Added -> it.copy(processing = false, added = true)
                    ExtensionRepoAdder.Result.Failed -> it.copy(processing = false, failed = true)
                    is ExtensionRepoAdder.Result.WrongList -> it.copy(processing = false, wrongList = result.wrongList)
                }
            }
        }
    }

    /**
     * @param address the last address tried: [failed] and [wrongList] are about it, and go away once another one is
     * typed.
     * @param added the repo is in: the panel closes.
     */
    @Immutable
    data class State(
        val isManga: Boolean = false,
        val address: String = "",
        val processing: Boolean = false,
        val failed: Boolean = false,
        val wrongList: ExtensionStoreWrongList? = null,
        val added: Boolean = false,
    )
}
