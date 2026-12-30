package eu.kanade.tachiyomi.util

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate

class AniListAiringApiTest {

    @Test
    fun `a finished anime is told from one with a next episode`() = runBlocking<Unit> {
        val found = api(
            """{"id":1,"idMal":10,"status":"FINISHED","episodes":11,
                "endDate":{"year":2025,"month":12,"day":4},"nextAiringEpisode":null}""",
            """{"id":2,"idMal":20,"status":"RELEASING","episodes":null,
                "endDate":{"year":null,"month":null,"day":null},"nextAiringEpisode":{"episode":5,"airingAt":1000}}""",
        ).byAnilistIds(listOf(1, 2))!!

        assertEquals(AniListAiring(null, AniListAiring.FINISHED, 11, LocalDate.of(2025, 12, 4)), found[1])
        assertEquals(AniListAiring(5 to 1000L, "RELEASING", null, null), found[2])
    }

    @Test
    fun `an anime AniList splits in two counts as the last part`() = runBlocking<Unit> {
        val first = """{"id":1,"idMal":10,"status":"FINISHED","episodes":1,
            "endDate":{"year":2025,"month":3,"day":19},"nextAiringEpisode":null}"""
        val last = """{"id":2,"idMal":10,"status":"FINISHED","episodes":11,
            "endDate":{"year":2025,"month":12,"day":4},"nextAiringEpisode":null}"""
        val airing = """{"id":3,"idMal":10,"status":"RELEASING","episodes":12,
            "endDate":null,"nextAiringEpisode":{"episode":2,"airingAt":1000}}"""

        assertEquals(11, api(first, last).byMalIds(listOf(10))!![10]?.total)
        assertEquals(11, api(last, first).byMalIds(listOf(10))!![10]?.total)
        assertEquals(2 to 1000L, api(airing, last).byMalIds(listOf(10))!![10]?.next)
    }

    @Test
    fun `an end date without its day isn't a date`() = runBlocking<Unit> {
        val found = api(
            """{"id":1,"status":"FINISHED","episodes":3,"endDate":{"year":2025,"month":12,"day":null}}""",
        ).byAnilistIds(listOf(1))!!

        assertNull(found[1]?.endDate)
    }

    @Test
    fun `nothing is known when AniList is busy`() = runBlocking<Unit> {
        assertNull(api(code = 429).byAnilistIds(listOf(1)))
    }

    private fun api(vararg media: String, code: Int = 200): AniListAiringApi {
        val body = """{"data":{"Page":{"media":[${media.joinToString()}]}}}"""
        return AniListAiringApi(
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("")
                        .body(body.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build(),
        )
    }
}
