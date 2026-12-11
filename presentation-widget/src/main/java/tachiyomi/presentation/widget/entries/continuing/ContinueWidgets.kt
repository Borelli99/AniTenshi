package tachiyomi.presentation.widget.entries.continuing

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/** AniTenshi: the «Continue watching» widget (anime). */
class ContinueWatchingGlanceWidget : BaseContinueGlanceWidget() {
    override val isAnime = true
}

/** AniTenshi: the «Continue reading» widget (manga, choice 3A: a widget of its own). */
class ContinueReadingGlanceWidget : BaseContinueGlanceWidget() {
    override val isAnime = false
}

class ContinueWatchingGlanceReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget
        get() = ContinueWatchingGlanceWidget()
}

class ContinueReadingGlanceReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget
        get() = ContinueReadingGlanceWidget()
}
