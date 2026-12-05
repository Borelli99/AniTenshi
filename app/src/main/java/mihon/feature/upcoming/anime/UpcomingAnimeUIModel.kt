package mihon.feature.upcoming.anime

import eu.kanade.tachiyomi.data.airing.AiringEntry
import eu.kanade.tachiyomi.data.season.SeasonProblem
import eu.kanade.tachiyomi.data.season.WeekAiring
import kotlinx.datetime.LocalDate

sealed interface UpcomingAnimeUIModel {
    // AniTenshi: animeCount is 0 for a day with only seasonal anime
    data class Header(val date: LocalDate, val animeCount: Int) : UpcomingAnimeUIModel

    // AniTenshi: an episode with its AniList date (or a guessed day), not just the anime
    data class Item(val entry: AiringEntry) : UpcomingAnimeUIModel

    // AniTenshi: the seasonal anime of a day, in a card of their own under the library's (choices 22–24 A): the title
    // with how many, the episodes, then "Show N more" or "Show less" when there are more than a few
    data class SeasonHeader(val date: LocalDate, val count: Int) : UpcomingAnimeUIModel

    data class SeasonItem(val airing: WeekAiring) : UpcomingAnimeUIModel

    data class SeasonMore(val date: LocalDate, val hidden: Int, val expanded: Boolean) : UpcomingAnimeUIModel
}

/** AniTenshi: the dots under a day of the week strip: episodes with an AniList date and guessed ones. */
data class UpcomingDayDots(val real: Int, val estimated: Int)

/**
 * AniTenshi: why the seasonal anime can't be updated now (choice 28 A).
 *
 * @param fetchedAt when the saved ones came (ms since the epoch); null when none are saved.
 */
data class SeasonNotice(val problem: SeasonProblem, val fetchedAt: Long?)
