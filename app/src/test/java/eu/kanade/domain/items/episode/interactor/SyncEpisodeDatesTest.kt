package eu.kanade.domain.items.episode.interactor

import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.SEpisode
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.ShouldUpdateDbEpisode
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.library.service.LibraryPreferences

/** The release dates kept when the source gives the last episode's to all of them. */
class SyncEpisodeDatesTest {

    private val last = System.currentTimeMillis() - 26 * DAY
    private val updateAnime = mockk<UpdateAnime>(relaxed = true)

    @Test
    fun `a new series gets the date on the last episode only`() {
        val (added, updated) = sync(stored = emptyList(), sent = sent(last, last, last))

        assertEquals(mapOf(3 to last, 2 to 0L, 1 to 0L), added)
        assertEquals(emptyMap<Int, Long?>(), updated)
    }

    @Test
    fun `the date stored for all of them is taken away from the older ones`() {
        val (_, updated) = sync(stored = stored(last, last, last), sent = sent(last, last, last))

        assertEquals(mapOf(2 to 0L, 1 to 0L), updated)
    }

    @Test
    fun `the dates found on AniList stay`() {
        val stored = stored(last - HOUR, last - 7 * DAY, last - 14 * DAY)

        assertEquals(emptyMap<Int, Long?>(), sync(stored, sent(last, last, last)).second)
        coVerify(exactly = 0) { updateAnime.awaitUpdateLastUpdate(any()) }
    }

    @Test
    fun `a new last episode doesn't move the others`() {
        val stored = stored(last - 7 * DAY, last - 14 * DAY)

        val (added, updated) = sync(stored, sent(last, last, last))

        assertEquals(mapOf(3 to last), added)
        // Changed for their place in the list only
        assertEquals(mapOf(2 to last - 7 * DAY, 1 to last - 14 * DAY), updated)
    }

    @Test
    fun `different dates are all the episodes' own`() {
        val sent = sent(last, last - 7 * DAY, last - 14 * DAY)

        val (added, _) = sync(stored = emptyList(), sent = sent)
        val (_, updated) = sync(stored = stored(last, last, last), sent = sent)

        assertEquals(mapOf(3 to last, 2 to last - 7 * DAY, 1 to last - 14 * DAY), added)
        assertEquals(mapOf(2 to last - 7 * DAY, 1 to last - 14 * DAY), updated)
    }

    @Test
    fun `an episode without a date doesn't make the series look updated`() {
        assertEquals(emptyMap<Int, Long?>(), sync(stored(last, last - 7 * DAY), sent(0L, 0L)).second)
        coVerify(exactly = 0) { updateAnime.awaitUpdateLastUpdate(any()) }
    }

    /** The dates of the episodes added and changed, by episode number. */
    private fun sync(stored: List<Episode>, sent: List<SEpisode>): Pair<Map<Int, Long>, Map<Int, Long?>> {
        val added = mutableListOf<Episode>()
        val updated = mutableListOf<EpisodeUpdate>()
        val repository = mockk<EpisodeRepository>(relaxed = true)
        coEvery { repository.addAllEpisodes(any()) } answers { firstArg<List<Episode>>().also { added += it } }
        val updateEpisode = mockk<UpdateEpisode>(relaxed = true)
        coEvery { updateEpisode.awaitAll(any()) } answers { updated += firstArg<List<EpisodeUpdate>>() }
        val getEpisodes = mockk<GetEpisodesByAnimeId>()
        coEvery { getEpisodes.await(any()) } returns stored
        val libraryPreferences = mockk<LibraryPreferences>()
        every { libraryPreferences.markDuplicateSeenEpisodeAsSeen.get() } returns emptySet()
        val source = mockk<AnimeSource>()
        every { source.id } returns 1234L

        runBlocking {
            SyncEpisodesWithSource(
                downloadManager = mockk(relaxed = true),
                downloadProvider = mockk(relaxed = true),
                episodeRepository = repository,
                shouldUpdateDbEpisode = ShouldUpdateDbEpisode(),
                updateAnime = updateAnime,
                updateEpisode = updateEpisode,
                getEpisodesByAnimeId = getEpisodes,
                libraryPreferences = libraryPreferences,
                historyRepository = mockk(relaxed = true),
            ).await(sent, Anime.create().copy(id = 1, ogTitle = "Test"), source)
        }
        return added.associate { it.episodeNumber.toInt() to it.dateUpload } to
            updated.associate { it.id.toInt() to it.dateUpload }
    }

    /** What the source sends, the last episode first. */
    private fun sent(vararg dates: Long): List<SEpisode> = dates.mapIndexed { index, date ->
        val number = dates.size - index
        SEpisode.create().apply {
            url = "/$number"
            name = "Episode $number"
            episode_number = number.toFloat()
            date_upload = date
        }
    }

    /** What the app has, the last episode first: each found a day after it came out. Its id is its number. */
    private fun stored(vararg dates: Long): List<Episode> = dates.mapIndexed { index, date ->
        val number = dates.size - index
        Episode.create().copy(
            id = number.toLong(),
            animeId = 1,
            url = "/$number",
            name = "Episode $number",
            episodeNumber = number.toDouble(),
            sourceOrder = index.toLong(),
            dateUpload = date,
            dateFetch = last + DAY,
        )
    }

    private companion object {
        const val HOUR = 60 * 60 * 1000L
        const val DAY = 24 * HOUR
    }
}
