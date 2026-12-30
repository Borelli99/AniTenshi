package eu.kanade.tachiyomi.util

import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.jsonMime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.lang.withIOContext
import java.time.DateTimeException
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds

/**
 * AniTenshi: what AniList knows about the episodes of an anime.
 *
 * @param next the next episode (number and air time in seconds), null when none is scheduled.
 * @param status AniList's status: with no next episode, it tells a finished anime from one without a date yet.
 * @param total how many episodes it has, when known.
 * @param endDate when the last one aired, when known.
 */
data class AniListAiring(
    val next: Pair<Int, Long>? = null,
    val status: String? = null,
    val total: Int? = null,
    val endDate: LocalDate? = null,
) {
    companion object {
        const val FINISHED = "FINISHED"
        const val CANCELLED = "CANCELLED"
        const val HIATUS = "HIATUS"
        const val NOT_YET_RELEASED = "NOT_YET_RELEASED"
    }
}

/**
 * AniTenshi: the next episode (number and air time in seconds) of many anime at once, [PAGE_SIZE] per request, by
 * AniList id or by MyAnimeList id. It keeps the "Upcoming" calendar of the whole library up to date without opening
 * each anime (see AnimeAiringRefreshJob). Read-only public queries: no login needed.
 */
class AniListAiringApi(private val client: OkHttpClient = OkHttpClient()) {

    /**
     * The episodes of each AniList id that AniList knows. Null when AniList can't answer (busy, offline): nothing is
     * known then.
     */
    suspend fun byAnilistIds(ids: Collection<Long>): Map<Long, AniListAiring>? = load(ids, "id_in", "id")

    /**
     * Like [byAnilistIds], by MyAnimeList id. AniList can split one of theirs into more anime: the one with the next
     * episode counts, or the last one to end.
     */
    suspend fun byMalIds(ids: Collection<Long>): Map<Long, AniListAiring>? = load(ids, "idMal_in", "idMal")

    private suspend fun load(
        ids: Collection<Long>,
        filter: String,
        key: String,
    ): Map<Long, AniListAiring>? = withIOContext {
        val result = mutableMapOf<Long, AniListAiring>()
        ids.distinct().chunked(PAGE_SIZE).forEachIndexed { index, chunk ->
            if (index > 0) delay(REQUEST_GAP)
            val page = try {
                loadPage(chunk, filter)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } ?: return@withIOContext null
            page.forEach { element ->
                val media = element as? JsonObject ?: return@forEach
                val id = (media[key] as? JsonPrimitive)?.longOrNull ?: return@forEach
                result[id] = listOfNotNull(result[id], media.toAiring()).maxWith(LATEST)
            }
        }
        result
    }

    private fun JsonObject.toAiring(): AniListAiring {
        val next = this["nextAiringEpisode"] as? JsonObject
        val episode = next?.int("episode")
        val airingAt = (next?.get("airingAt") as? JsonPrimitive)?.longOrNull
        return AniListAiring(
            next = if (episode != null && airingAt != null) episode to airingAt else null,
            status = (this["status"] as? JsonPrimitive)?.contentOrNull,
            total = int("episodes"),
            endDate = (this["endDate"] as? JsonObject)?.toDate(),
        )
    }

    /** AniList gives only the year, or the year and the month, when it doesn't know more: not a date then. */
    private fun JsonObject.toDate(): LocalDate? = try {
        LocalDate.of(int("year") ?: return null, int("month") ?: return null, int("day") ?: return null)
    } catch (e: DateTimeException) {
        null
    }

    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

    /** One page of anime, or null when AniList refused (too many requests, server error). */
    private fun loadPage(ids: List<Long>, filter: String): JsonArray? {
        val query = """
            query (${'$'}ids: [Int]) {
              Page(perPage: $PAGE_SIZE) {
                media($filter: ${'$'}ids, type: ANIME) {
                  id
                  idMal
                  status
                  episodes
                  endDate { year month day }
                  nextAiringEpisode { episode airingAt }
                }
              }
            }
        """.trimIndent()
        val body = buildJsonObject {
            put("query", query)
            put("variables", buildJsonObject { put("ids", JsonArray(ids.map { JsonPrimitive(it) })) })
        }.toString().toRequestBody(jsonMime)
        return client.newCall(POST(URL, body = body)).execute().use { response ->
            if (!response.isSuccessful) return null
            Json.parseToJsonElement(response.body.string())
                .jsonObject["data"]?.jsonObject
                ?.get("Page")?.jsonObject
                ?.get("media") as? JsonArray
        }
    }

    companion object {
        private const val URL = "https://graphql.anilist.co"
        private const val PAGE_SIZE = 50
        private val REQUEST_GAP = 1.seconds

        private val LATEST = compareBy<AniListAiring>(
            { it.next != null },
            { it.status != AniListAiring.FINISHED },
            { it.endDate ?: LocalDate.MIN },
        )

        /** What is stored for an anime with no next episode, as [AniChartApi] does. */
        val NO_NEXT_EPISODE = 1 to 0L
    }
}
