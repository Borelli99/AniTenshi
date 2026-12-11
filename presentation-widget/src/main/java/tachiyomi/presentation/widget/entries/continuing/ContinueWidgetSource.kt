package tachiyomi.presentation.widget.entries.continuing

import kotlinx.coroutines.flow.Flow
import tachiyomi.domain.entries.EntryCover

/**
 * AniTenshi: what the «Continue watching» and «Continue reading» widgets show (preview "Widget Continua a
 * guardare", all choices A). The app provides it, because it knows the titles hidden from the Home: the widgets
 * show the same titles as the Home's rows, in the same order (choice 4A).
 */
interface ContinueWidgetSource {

    /** The first [limit] titles of "Continue watching". */
    fun continueWatching(limit: Int): Flow<List<ContinueWidgetItem>>

    /** The first [limit] titles of "Continue reading". */
    fun continueReading(limit: Int): Flow<List<ContinueWidgetItem>>
}

/** A title of the widget, with what the Home shows for it. */
data class ContinueWidgetItem(
    val id: Long,
    val title: String,
    val cover: EntryCover,
    /** Episodes left to watch or chapters left to read. */
    val remaining: Long,
    /** Number of the next episode or chapter, already written as the Home writes it ("5", "12.5"). */
    val number: String?,
    /** How far into the next episode, in percent; null when it wasn't started (and for manga). */
    val progressPercent: Int? = null,
    /** Minutes left of the next episode; null when it wasn't started (and for manga). */
    val minutesLeft: Int? = null,
)
