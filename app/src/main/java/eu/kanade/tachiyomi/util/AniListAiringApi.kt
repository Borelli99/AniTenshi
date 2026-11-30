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
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.lang.withIOContext
import kotlin.time.Duration.Companion.seconds

/**
 * AniTenshi: the next episode (number and air time in seconds) of many anime at once, [PAGE_SIZE] per request, by
 * AniList id or by MyAnimeList id. It keeps the "Upcoming" calendar of the whole library up to date without opening
 * each anime (see AnimeAiringRefreshJob). Read-only public queries: no login needed.
 */
class AniListAiringApi(private val client: OkHttpClient = OkHttpClient()) {

    /**
     * The next episode of each AniList id that AniList knows: [NO_NEXT_EPISODE] when it has none (finished, or not
     * scheduled yet). Null when AniList can't answer (busy, offline): nothing is known then.
     */
    suspend fun byAnilistIds(ids: Collection<Long>): Map<Long, Pair<Int, Long>>? = load(ids, "id_in", "id")

    /** Like [byAnilistIds], by MyAnimeList id. */
    suspend fun byMalIds(ids: Collection<Long>): Map<Long, Pair<Int, Long>>? = load(ids, "idMal_in", "idMal")

    private suspend fun load(
        ids: Collection<Long>,
        filter: String,
        key: String,
    ): Map<Long, Pair<Int, Long>>? = withIOContext {
        val result = mutableMapOf<Long, Pair<Int, Long>>()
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
                val next = media["nextAiringEpisode"] as? JsonObject
                val episode = (next?.get("episode") as? JsonPrimitive)?.intOrNull
                val airingAt = (next?.get("airingAt") as? JsonPrimitive)?.longOrNull
                result[id] = if (episode != null && airingAt != null) episode to airingAt else NO_NEXT_EPISODE
            }
        }
        result
    }

    /** One page of anime, or null when AniList refused (too many requests, server error). */
    private fun loadPage(ids: List<Long>, filter: String): JsonArray? {
        val query = """
            query (${'$'}ids: [Int]) {
              Page(perPage: $PAGE_SIZE) {
                media($filter: ${'$'}ids, type: ANIME) {
                  id
                  idMal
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

        /** What AniList gives for an anime with no next episode, as [AniChartApi] stores it. */
        val NO_NEXT_EPISODE = 1 to 0L
    }
}
