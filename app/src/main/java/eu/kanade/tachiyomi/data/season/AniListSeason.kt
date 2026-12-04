package eu.kanade.tachiyomi.data.season

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.core.text.HtmlCompat
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.jsonMime
import eu.kanade.tachiyomi.util.system.isOnline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import logcat.LogPriority
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.hours

/**
 * AniTenshi: a title of "Seasonal anime" in Home, as AniList gives it (Angelo, 4 December 2026: choices 8–15 A).
 *
 * @param title the romaji title, the one sources use most (choice 13 A); [englishTitle] is shown small in the panel.
 * @param score AniList's average score, 0–100 (86 is shown as "8.6"); null when it has none yet.
 * @param nextAiringAt when [nextEpisode] airs, in seconds since the epoch.
 */
@Immutable
@Serializable
data class SeasonMedia(
    val id: Long,
    val title: String,
    val englishTitle: String? = null,
    val cover: String? = null,
    val genres: List<String> = emptyList(),
    val score: Int? = null,
    val episodes: Int? = null,
    val chapters: Int? = null,
    val status: String? = null,
    val format: String? = null,
    val nextEpisode: Int? = null,
    val nextAiringAt: Long? = null,
    val isManga: Boolean = false,
)

/** AniTenshi: an episode of "Airing today": [airingAt] in seconds since the epoch. */
@Immutable
@Serializable
data class SeasonAiring(
    val media: SeasonMedia,
    val episode: Int,
    val airingAt: Long,
)

/** AniTenshi: the four lists of "Seasonal anime", as they came in one answer of AniList. */
@Immutable
@Serializable
data class SeasonLists(
    /** When they came (ms since the epoch). */
    val fetchedAt: Long,
    /** The day they came (epoch day, phone's time zone): "Airing today" only holds for that day. */
    val day: Long,
    val season: List<SeasonMedia>,
    val trending: List<SeasonMedia>,
    val today: List<SeasonAiring>,
    val manga: List<SeasonMedia>,
)

enum class SeasonProblem {
    /** The phone is offline. */
    NO_NETWORK,

    /** AniList is down, slow or refused (too many requests). */
    ANILIST,
}

/**
 * AniTenshi: what "Seasonal anime" shows: the last lists (from AniList or saved on the phone), whether new ones are
 * being asked for, and why the last try failed.
 */
@Immutable
data class SeasonState(
    val lists: SeasonLists? = null,
    val loading: Boolean = false,
    val problem: SeasonProblem? = null,
)

/**
 * AniTenshi: "Seasonal anime" of Home, from AniList's public data, without an account (choice 15 A): one request
 * asks for the four lists together (this season's most popular, trending, airing today, trending manga). The answer
 * is saved on the phone: a new one is asked at most every [MAX_AGE] and when the day changes; the refresh button
 * asks at once. Offline, the saved lists are shown with the time they came.
 *
 * The request only sends the season, the year and today's start and end: nothing about the library. The synopsis is
 * asked for one title at a time, only when its panel opens ([description]).
 */
@Inject
@SingleIn(AppScope::class)
class AniListSeason(
    private val context: Context,
    private val network: NetworkHelper,
    private val json: Json,
) {

    private val _state = MutableStateFlow(SeasonState())
    val state: StateFlow<SeasonState> = _state.asStateFlow()

    private val mutex = Mutex()
    private var readFromDisk = false
    private val descriptions = ConcurrentHashMap<Long, String>()

    private val savedFile: File
        get() = File(context.filesDir, SAVED_FILE)

    /** Asks AniList for new lists when [force] or when the saved ones are too old. */
    suspend fun refresh(force: Boolean) = withIOContext {
        mutex.withLock {
            if (!readFromDisk) {
                readFromDisk = true
                readSaved()?.let { saved -> _state.update { it.copy(lists = saved) } }
            }
            val current = _state.value.lists
            if (!force && current != null && current.isFresh()) return@withLock

            _state.update { it.copy(loading = true) }
            try {
                val lists = fetch()
                save(lists)
                _state.value = SeasonState(lists = lists)
            } catch (e: CancellationException) {
                _state.update { it.copy(loading = false) }
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Home: AniList seasonal lists not loaded" }
                val problem = if (context.isOnline()) SeasonProblem.ANILIST else SeasonProblem.NO_NETWORK
                _state.update { it.copy(loading = false, problem = problem) }
            }
        }
    }

    /** The synopsis of [id], in English as AniList has it; null when AniList can't answer or has none. */
    suspend fun description(id: Long): String? = withIOContext {
        descriptions[id]?.let { return@withIOContext it }
        val text = try {
            val body = buildJsonObject {
                put("query", DESCRIPTION_QUERY)
                put("variables", buildJsonObject { put("id", id) })
            }
            val media = post(body)?.get("Media") as? JsonObject
            (media?.get("description") as? JsonPrimitive)?.contentOrNull
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Home: AniList synopsis not loaded" }
            null
        }
            ?.let { HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim() }
            ?.takeIf { it.isNotBlank() }
            ?: return@withIOContext null
        descriptions[id] = text
        text
    }

    private fun SeasonLists.isFresh(): Boolean {
        val age = System.currentTimeMillis() - fetchedAt
        return age in 0..MAX_AGE.inWholeMilliseconds && day == LocalDate.now(ZoneId.systemDefault()).toEpochDay()
    }

    private fun fetch(): SeasonLists {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = today.atStartOfDay(zone).toEpochSecond()
        val end = today.plusDays(1).atStartOfDay(zone).toEpochSecond()
        val season = when (today.monthValue) {
            in 1..3 -> "WINTER"
            in 4..6 -> "SPRING"
            in 7..9 -> "SUMMER"
            else -> "FALL"
        }
        val body = buildJsonObject {
            put("query", LISTS_QUERY)
            put(
                "variables",
                buildJsonObject {
                    put("season", season)
                    put("year", today.year)
                    // AniList's greater/lesser are strict: the first second of today is included
                    put("start", start - 1)
                    put("end", end)
                },
            )
        }
        val data = post(body) ?: throw IOException("AniList gave no data")
        return SeasonLists(
            fetchedAt = System.currentTimeMillis(),
            day = today.toEpochDay(),
            season = data.mediaOf("seasonal", isManga = false),
            trending = data.mediaOf("trending", isManga = false),
            today = (data.pageOf("today")?.get("airingSchedules") as? JsonArray).orEmpty()
                .mapNotNull { element ->
                    val schedule = element as? JsonObject ?: return@mapNotNull null
                    val mediaJson = schedule["media"] as? JsonObject ?: return@mapNotNull null
                    // airingSchedules has no adult filter: those are left out here
                    if ((mediaJson["isAdult"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
                    SeasonAiring(
                        media = mediaJson.toMedia(isManga = false) ?: return@mapNotNull null,
                        episode = (schedule["episode"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null,
                        airingAt = (schedule["airingAt"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null,
                    )
                }
                .sortedBy { it.airingAt },
            manga = data.mediaOf("manga", isManga = true),
        )
    }

    /** The "data" of AniList's answer, or null; throws when AniList refuses (busy, too many requests, offline). */
    private fun post(body: JsonObject): JsonObject? {
        val request = POST(URL, body = body.toString().toRequestBody(jsonMime))
        return network.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("AniList answered ${response.code}")
            json.parseToJsonElement(response.body.string()).jsonObject["data"] as? JsonObject
        }
    }

    private fun JsonObject.pageOf(alias: String): JsonObject? = get(alias) as? JsonObject

    private fun JsonObject.mediaOf(alias: String, isManga: Boolean): List<SeasonMedia> =
        (pageOf(alias)?.get("media") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.toMedia(isManga) }
            .distinctBy { it.id }

    private fun JsonObject.toMedia(isManga: Boolean): SeasonMedia? {
        val id = int("id")?.toLong() ?: return null
        val titles = get("title") as? JsonObject
        val romaji = titles?.string("romaji")
        val english = titles?.string("english")
        val title = romaji ?: english ?: return null
        val next = get("nextAiringEpisode") as? JsonObject
        return SeasonMedia(
            id = id,
            title = title,
            englishTitle = english?.takeIf { !it.equals(title, ignoreCase = true) },
            cover = (get("coverImage") as? JsonObject)?.string("large"),
            genres = (get("genres") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            score = int("averageScore")?.takeIf { it > 0 },
            episodes = int("episodes"),
            chapters = int("chapters"),
            status = string("status"),
            format = string("format"),
            nextEpisode = next?.int("episode"),
            nextAiringAt = (next?.get("airingAt") as? JsonPrimitive)?.longOrNull,
            isManga = isManga,
        )
    }

    private fun JsonObject.int(key: String): Int? = (get(key) as? JsonPrimitive)?.intOrNull

    private fun JsonObject.string(key: String): String? =
        (get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun readSaved(): SeasonLists? = try {
        savedFile.takeIf { it.exists() }?.readText()?.let { json.decodeFromString<SeasonLists>(it) }
    } catch (e: Exception) {
        logcat(LogPriority.WARN, e) { "Home: saved AniList lists unreadable" }
        null
    }

    private fun save(lists: SeasonLists) {
        try {
            savedFile.writeText(json.encodeToString(SeasonLists.serializer(), lists))
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Home: AniList lists not saved" }
        }
    }

    private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

    companion object {
        private const val URL = "https://graphql.anilist.co"
        private const val SAVED_FILE = "anitenshi_anilist_season.json"
        private val MAX_AGE = 6.hours

        private val LISTS_QUERY = """
            query (${'$'}season: MediaSeason, ${'$'}year: Int, ${'$'}start: Int, ${'$'}end: Int) {
              seasonal: Page(perPage: 20) {
                media(
                  type: ANIME, season: ${'$'}season, seasonYear: ${'$'}year, sort: POPULARITY_DESC, isAdult: false
                ) { ...m }
              }
              trending: Page(perPage: 20) {
                media(type: ANIME, sort: TRENDING_DESC, isAdult: false) { ...m }
              }
              today: Page(perPage: 50) {
                airingSchedules(airingAt_greater: ${'$'}start, airingAt_lesser: ${'$'}end, sort: TIME) {
                  episode
                  airingAt
                  media { ...m isAdult }
                }
              }
              manga: Page(perPage: 20) {
                media(type: MANGA, sort: TRENDING_DESC, isAdult: false) { ...m }
              }
            }
            fragment m on Media {
              id
              title { romaji english }
              coverImage { large }
              genres
              averageScore
              episodes
              chapters
              status
              format
              nextAiringEpisode { episode airingAt }
            }
        """.trimIndent()

        private val DESCRIPTION_QUERY = """
            query (${'$'}id: Int) {
              Media(id: ${'$'}id) { description(asHtml: false) }
            }
        """.trimIndent()
    }
}
