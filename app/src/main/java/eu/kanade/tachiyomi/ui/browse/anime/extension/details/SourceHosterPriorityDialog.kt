package eu.kanade.tachiyomi.ui.browse.anime.extension.details

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.more.settings.screen.player.HosterPriorityDialog
import eu.kanade.tachiyomi.ui.player.loader.HosterCache
import eu.kanade.tachiyomi.ui.player.loader.HosterPriority
import eu.kanade.tachiyomi.util.system.toast
import mihon.app.di.appGraph
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.i18n.tail.TLMR

/**
 * Edits the app-wide hoster priority showing only the hosters cached for [sourceId], so the order
 * saved for other extensions is kept.
 */
@Composable
fun SourceHosterPriorityDialog(sourceId: Long, onDismissRequest: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember { context.appGraph.playerPreferences }
    val sourceHosters by produceState<List<String>?>(null, sourceId) {
        value = withIOContext { HosterCache.shared(context).hosterNames(sourceId) }
    }
    val hosterNames = sourceHosters ?: return

    if (hosterNames.isEmpty()) {
        LaunchedEffect(Unit) {
            // AniTenshi: the same words as in Settings > Anime player > Player
            context.toast(TLMR.strings.anitenshi_player_server_priority_empty)
            onDismissRequest()
        }
        return
    }

    val priority = remember(hosterNames) {
        HosterPriority(preferences.hosterPriority().get(), preferences.disabledHosters().get())
    }
    val orderedNames = remember(priority) { priority.sort(hosterNames) { it } }

    HosterPriorityDialog(
        hosterNames = orderedNames,
        disabledNames = orderedNames.filter(priority::isDisabled).toSet(),
        onConfirm = { order, disabledNames ->
            val savedOrder = HosterPriority.parseNames(preferences.hosterPriority().get())
            val savedDisabled = HosterPriority.parseNames(preferences.disabledHosters().get())
            preferences.hosterPriority().set(HosterPriority.joinNames(HosterPriority.mergeOrder(savedOrder, order)))
            preferences.disabledHosters().set(
                HosterPriority.joinNames(HosterPriority.mergeDisabled(savedDisabled, order, disabledNames)),
            )
            onDismissRequest()
        },
        onDismissRequest = onDismissRequest,
    )
}
