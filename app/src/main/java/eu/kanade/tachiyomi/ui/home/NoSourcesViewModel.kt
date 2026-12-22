package eu.kanade.tachiyomi.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlin.time.Duration.Companion.seconds

/** AniTenshi: why a search has no source to go through (choice 4A), for the button under "No sources to search". */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class NoSourcesViewModel(
    private val setup: ExtensionSetup,
) : ViewModel() {

    private val anime = reason(isManga = false)
    private val manga = reason(isManga = true)

    /** Null until it is known. */
    fun reasonFor(isManga: Boolean): StateFlow<NoSourcesReason?> = if (isManga) manga else anime

    private fun reason(isManga: Boolean): StateFlow<NoSourcesReason?> {
        return combine(setup.hasExtension(isManga), setup.hasRepo(isManga)) { hasExtension, hasRepo ->
            noSourcesReason(hasExtension = hasExtension, hasRepo = hasRepo)
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), null)
    }
}
