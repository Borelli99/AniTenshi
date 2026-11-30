package mihon.feature.upcoming.anime

import eu.kanade.tachiyomi.data.airing.AiringEntry
import kotlinx.datetime.LocalDate

sealed interface UpcomingAnimeUIModel {
    data class Header(val date: LocalDate, val animeCount: Int) : UpcomingAnimeUIModel

    // AniTenshi: an episode with its AniList date (or a guessed day), not just the anime
    data class Item(val entry: AiringEntry) : UpcomingAnimeUIModel
}

/** AniTenshi: the dots under a day of the week strip: episodes with an AniList date and guessed ones. */
data class UpcomingDayDots(val real: Int, val estimated: Int)
