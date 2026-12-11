package tachiyomi.presentation.widget.entries.continuing

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.LifecycleCoroutineScope
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

/**
 * AniTenshi: redraws the «Continue watching/reading» widgets when what they show changes: an episode watched or
 * a chapter read, the player or reader closed at another point, a new episode, a title hidden in the Home, the
 * app lock turned on or off. No timer, so no battery used in between.
 */
@Inject
class ContinueWidgetManager(
    private val source: ContinueWidgetSource,
    private val securityPreferences: SecurityPreferences,
) {

    context(context: Context)
    fun init(scope: LifecycleCoroutineScope) {
        watch(source.continueWatching(ContinueWidgetLayout.MAX_TITLES), ContinueWatchingGlanceWidget(), scope)
        watch(source.continueReading(ContinueWidgetLayout.MAX_TITLES), ContinueReadingGlanceWidget(), scope)
    }

    context(context: Context)
    private fun watch(titles: Flow<List<ContinueWidgetItem>>, widget: GlanceAppWidget, scope: LifecycleCoroutineScope) {
        combine(titles, securityPreferences.useAuthenticator.changes()) { list, locked -> list to locked }
            .distinctUntilChanged()
            .onEach {
                try {
                    widget.updateAll(context)
                } catch (e: Exception) {
                    context.logcat(LogPriority.ERROR, e) { "Failed to update the continue widget" }
                }
            }
            .launchIn(scope)
    }
}
