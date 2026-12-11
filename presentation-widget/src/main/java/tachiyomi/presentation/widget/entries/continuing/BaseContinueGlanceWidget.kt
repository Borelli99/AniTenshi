package tachiyomi.presentation.widget.entries.continuing

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import coil3.annotation.ExperimentalCoilApi
import coil3.asDrawable
import coil3.executeBlocking
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.size.Precision
import coil3.size.Scale
import coil3.transform.RoundedCornersTransformation
import dev.zacsweers.metro.HasMemberInjections
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.util.system.dpToPx
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import mihon.core.metro.metroGraph
import mihon.presentation.widget.di.PresentationWidgetGraph
import tachiyomi.core.common.util.lang.withIOContext
import kotlin.math.ceil

/**
 * AniTenshi: the «Continue watching» and «Continue reading» home screen widgets (preview "Widget Continua a
 * guardare", all choices A): the titles of the Home's rows, as covers with the gold pill like the Home (1A); a
 * tap plays the next episode or opens the next chapter (2A); as many titles as fit (4A); a message and «Open
 * AniTenshi» when there is nothing (5A); nothing but a padlock while the app lock is on (6A); light or dark as
 * the phone (7A). [ContinueWidgetManager] asks for an update when something changes: there is no timer.
 */
@HasMemberInjections
abstract class BaseContinueGlanceWidget : GlanceAppWidget() {

    @Inject internal lateinit var source: ContinueWidgetSource

    @Inject internal lateinit var securityPreferences: SecurityPreferences

    override val sizeMode = SizeMode.Exact

    /** Anime («Continue watching») or manga («Continue reading»). */
    abstract val isAnime: Boolean

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        context.metroGraph<PresentationWidgetGraph>().inject(this)
        val locked = securityPreferences.useAuthenticator.get()
        val fontScale = context.resources.configuration.fontScale

        // Only the covers this widget can show, at the biggest size they get (portrait or landscape)
        val layouts = GlanceAppWidgetManager(context).getAppWidgetSizes(id)
            .map { ContinueWidgetLayout.of(it.width.value, it.height.value) }
        val count = layouts.maxOfOrNull { it.titleCount } ?: ContinueWidgetLayout.MAX_TITLES
        val coverWidth = layouts.maxOfOrNull { it.coverWidth } ?: DEFAULT_COVER_WIDTH

        provideContent {
            if (locked) {
                ContinueWidgetLocked()
                return@provideContent
            }
            val flow = remember { items(context, count, coverWidth) }
            val data by flow.collectAsState(initial = null)
            ContinueWidgetContent(isAnime = isAnime, items = data, fontScale = fontScale)
        }
    }

    private fun items(context: Context, count: Int, coverWidth: Float): Flow<List<ContinueWidgetEntry>> {
        val titles = if (isAnime) source.continueWatching(count) else source.continueReading(count)
        return titles.map { list -> list.map { ContinueWidgetEntry(it, it.loadCover(context, coverWidth)) } }
    }

    @OptIn(ExperimentalCoilApi::class)
    private suspend fun ContinueWidgetItem.loadCover(context: Context, coverWidth: Float): Bitmap? {
        val widthPx = ceil(coverWidth).toInt().dpToPx
        val heightPx = ceil(coverWidth * COVER_RATIO).toInt().dpToPx
        val roundPx = CoverRadius.value.toInt().dpToPx.toFloat()
        return withIOContext {
            val request = ImageRequest.Builder(context)
                .data(cover)
                .memoryCachePolicy(CachePolicy.DISABLED)
                // A widget's pictures travel to the launcher: they can't live in graphics memory
                .allowHardware(false)
                .precision(Precision.EXACT)
                .size(widthPx, heightPx)
                .scale(Scale.FILL)
                .let {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        it.transformations(RoundedCornersTransformation(roundPx))
                    } else {
                        it // Rounded by cornerRadius
                    }
                }
                .build()
            context.imageLoader.executeBlocking(request)
                .image
                ?.asDrawable(context.resources)
                ?.toBitmap()
        }
    }

    private companion object {
        const val DEFAULT_COVER_WIDTH = 80f
        const val COVER_RATIO = 1.5f
    }
}

/** A title with its cover, ready to draw. */
data class ContinueWidgetEntry(val item: ContinueWidgetItem, val cover: Bitmap?)
