package eu.kanade.tachiyomi.data.airing

import eu.kanade.domain.track.service.TrackPreferences
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mihon.domain.upcoming.anime.interactor.GetUpcomingAnime
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.model.Episode
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

/** "Estimated dates" in the filter of "Upcoming" and in the tracking settings: the guessed days, on or off. */
class EstimatedDatesTest {

    private val shown = MutableStateFlow(true)
    private val now = System.currentTimeMillis()

    private val trackPreferences = mockk<TrackPreferences> {
        every { anitenshiEstimatedDates } returns mockk { every { changes() } returns shown }
        every { anitenshiOverAnime } returns mockk {
            every { changes() } returns flowOf("")
            every { get() } returns ""
        }
    }
    private val getUpcomingAnime = mockk<GetUpcomingAnime> {
        coEvery { subscribe(any(), any()) } returns flowOf(
            listOf(Anime.create().copy(id = 1, nextUpdate = now, fetchInterval = 7)),
        )
    }
    private val getEpisodesByAnimeId = mockk<GetEpisodesByAnimeId> {
        coEvery { await(any()) } returns List(4) { index ->
            val releasedAt = now - (2 + 7 * index).days.inWholeMilliseconds
            Episode.create().copy(id = index.toLong(), animeId = 1, dateUpload = releasedAt, dateFetch = releasedAt)
        }
    }
    private val airings = AnimeAirings(mockk(), getUpcomingAnime, getEpisodesByAnimeId, mockk(), trackPreferences)

    private fun estimates() = airings.subscribeEstimates(emptyList(), emptyList())

    @Test
    fun `shown while they are on`() = runBlocking<Unit> {
        val entries = withTimeout(10.seconds) { estimates().first() }

        entries.map { it.anime.id } shouldContainExactly listOf(1L)
        entries.all { it.isEstimate && it.episode == null } shouldBe true
    }

    @Test
    fun `none while they are off`() = runBlocking<Unit> {
        shown.value = false

        withTimeout(10.seconds) { estimates().first() }.shouldBeEmpty()
    }

    @Test
    fun `turning them off and on is seen at once by whoever shows them`() = runBlocking<Unit> {
        val seen = mutableListOf<Int>()

        withTimeout(10.seconds) {
            estimates().first { entries ->
                seen += entries.size
                when (seen.size) {
                    1 -> shown.value = false
                    2 -> shown.value = true
                }
                seen.size == 3
            }
        }

        seen shouldContainExactly listOf(1, 0, 1)
    }
}
