package eu.kanade.tachiyomi.data.airing

import dev.zacsweers.metro.Inject
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.track.TrackerManager
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks

/**
 * AniTenshi: the AniList anime of the library, so the seasonal anime of "Upcoming" leave out the ones already in it
 * (Angelo, 5 December 2026: choices 22–28 A). They come from Tracking (AniList or MyAnimeList) and, for the anime
 * not linked there, from the search by title of [AnimeAiringRefreshJob], saved in
 * [TrackPreferences.anitenshiTitleLinks].
 *
 * @param aniList AniList ids.
 * @param mal MyAnimeList ids, matched with the "idMal" AniList gives.
 */
data class AniListLinks(
    val aniList: Set<Long> = emptySet(),
    val mal: Set<Long> = emptySet(),
) {

    @Inject
    class Finder(
        private val getAnimeTracks: GetAnimeTracks,
        private val trackerManager: TrackerManager,
        private val trackPreferences: TrackPreferences,
    ) {

        /** The links of the library anime [animeIds]. */
        suspend fun of(animeIds: Collection<Long>): AniListLinks {
            if (animeIds.isEmpty()) return AniListLinks()
            val tracks = getAnimeTracks.await(animeIds.toList()).values.flatten().filter { it.remoteId > 0 }
            val byTitle = readTitleLinks(trackPreferences).filterKeys { it in animeIds }.values
            return AniListLinks(
                aniList = tracks.filter { it.trackerId == trackerManager.aniList.id }.mapTo(HashSet()) { it.remoteId } +
                    byTitle,
                mal = tracks.filter { it.trackerId == trackerManager.myAnimeList.id }.mapTo(HashSet()) { it.remoteId },
            )
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Library anime id → AniList id, as the search by title found them. */
        fun readTitleLinks(preferences: TrackPreferences): Map<Long, Long> {
            val raw = preferences.anitenshiTitleLinks.get()
            if (raw.isBlank()) return emptyMap()
            return try {
                json.decodeFromString<Map<Long, Long>>(raw)
            } catch (e: Exception) {
                emptyMap()
            }
        }

        fun saveTitleLinks(preferences: TrackPreferences, links: Map<Long, Long>) {
            preferences.anitenshiTitleLinks.set(if (links.isEmpty()) "" else json.encodeToString(links))
        }
    }
}
