package eu.kanade.tachiyomi.data.track.shikimori.dto

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

class SMOAuthTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `an answer without created_at counts from now`() {
        val before = Clock.System.now().epochSeconds
        val oauth = json.decodeFromString<SMOAuth>(answer())
        val after = Clock.System.now().epochSeconds

        assertTrue(oauth.createdAt in before..after)
        assertFalse(oauth.isExpired())
    }

    @Test
    fun `an answer with created_at keeps it`() {
        assertEquals(1_700_000_000L, json.decodeFromString<SMOAuth>(answer(createdAt = 1_700_000_000L)).createdAt)
    }

    @Test
    fun `the date is saved with the token, so that it expires`() {
        val saved = json.encodeToString(json.decodeFromString<SMOAuth>(answer()))
        assertTrue("\"created_at\":" in saved, saved)

        val old = (Clock.System.now() - 2.days).epochSeconds
        val restored = json.decodeFromString<SMOAuth>(
            json.encodeToString(json.decodeFromString<SMOAuth>(answer(createdAt = old))),
        )
        assertTrue(restored.isExpired())
    }

    private fun answer(createdAt: Long? = null) = buildString {
        append("""{"access_token":"a","token_type":"Bearer","expires_in":86400,"refresh_token":"r","scope":"user_rates"""")
        if (createdAt != null) append(""","created_at":$createdAt""")
        append("}")
    }
}
