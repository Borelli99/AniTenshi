package eu.kanade.tachiyomi.ui.home

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.presentation.util.formatEpisodeNumber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.model.asAnimeCover
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.domain.history.anime.interactor.GetNextEpisodes
import tachiyomi.domain.history.manga.interactor.GetNextChapters
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.presentation.widget.entries.continuing.ContinueProgress
import tachiyomi.presentation.widget.entries.continuing.ContinueWidgetItem
import tachiyomi.presentation.widget.entries.continuing.ContinueWidgetSource
import kotlin.time.Duration.Companion.seconds

/**
 * AniTenshi: the titles of the «Continue watching» and «Continue reading» widgets: the same as the Home's rows
 * (choice 4A of the widget preview), with the number and the progress of the next episode or chapter.
 */
@Inject
@ContributesBinding(AppScope::class)
class ContinueWidgetSourceImpl(
    private val getLibraryAnime: GetLibraryAnime,
    private val getLibraryManga: GetLibraryManga,
    private val getNextEpisodes: GetNextEpisodes,
    private val getNextChapters: GetNextChapters,
    private val uiPreferences: UiPreferences,
) : ContinueWidgetSource {

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    override fun continueWatching(limit: Int): Flow<List<ContinueWidgetItem>> =
        combine(getLibraryAnime.subscribe(), uiPreferences.homeHiddenContinueAnime.changes()) { library, hidden ->
            library.continueWatching(hidden, limit)
        }
            // The player saves its position every second and a library update changes the library many times in a
            // row: wait until it settles, so the widget changes when the player is paused or closed
            .debounce(SETTLE_TIME)
            .mapLatest { list -> list.map { it.toWidgetItem() } }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    override fun continueReading(limit: Int): Flow<List<ContinueWidgetItem>> =
        combine(getLibraryManga.subscribe(), uiPreferences.homeHiddenContinueManga.changes()) { library, hidden ->
            library.continueReading(hidden, limit)
        }
            .debounce(SETTLE_TIME)
            .mapLatest { list -> list.map { it.toWidgetItem() } }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)

    private suspend fun LibraryAnime.toWidgetItem(): ContinueWidgetItem {
        val next = getNextEpisodes.await(id, onlyUnseen = true).firstOrNull()
        return ContinueWidgetItem(
            id = id,
            title = anime.title,
            cover = anime.asAnimeCover(),
            remaining = unseenCount,
            number = next?.episodeNumber?.let(::formatEpisodeNumber),
            // The player saves its position in milliseconds
            progressPercent = next?.let { ContinueProgress.percent(it.lastSecondSeen, it.totalSeconds) },
            minutesLeft = next?.let { ContinueProgress.minutesLeft(it.lastSecondSeen, it.totalSeconds) },
        )
    }

    private suspend fun LibraryManga.toWidgetItem(): ContinueWidgetItem {
        val next = getNextChapters.await(id, onlyUnread = true).firstOrNull()
        return ContinueWidgetItem(
            id = id,
            title = manga.title,
            cover = manga.asMangaCover(),
            remaining = unreadCount,
            number = next?.chapterNumber?.let(::formatChapterNumber),
        )
    }

    private companion object {
        val SETTLE_TIME = 2.seconds
    }
}
