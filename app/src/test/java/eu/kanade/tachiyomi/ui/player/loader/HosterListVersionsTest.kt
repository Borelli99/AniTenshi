package eu.kanade.tachiyomi.ui.player.loader

import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HosterListVersionsTest {

    private val versions = HosterListVersions()
    private val hosterList = MutableStateFlow<List<Hoster>>(emptyList())
    private val hosterState = MutableStateFlow<List<HosterState>>(emptyList())
    private val writer = HosterStateWriter(hosterList, hosterState, versions)
    private val pending = PendingHosters(versions)

    private fun episodeHosters(vararg names: String) = names.map {
        Hoster(hosterUrl = "https://$it.example/e/1", hosterName = it)
    }

    private fun show(hosters: List<Hoster>) {
        hosterList.value = hosters
        hosterState.value = hosters.map { HosterState.Idle(it.hosterName) }
        pending.reset(hosters, hosters.indices.toList())
    }

    private fun readAgain(hosters: List<Hoster>, index: Int): List<Hoster> {
        val updated = hosters.toMutableList().also { it[index] = Hoster(hosterName = it[index].hosterName) }
        versions.add(hosters, updated)
        assertTrue(hosterList.compareAndSet(hosters, updated))
        return updated
    }

    @Test
    fun `reading a hoster again keeps the others pending`() {
        val episode = episodeHosters("Voe", "Byse", "Mega")
        show(episode)
        assertTrue(pending.claim(episode, 0))

        val updated = readAgain(episode, 0)

        assertEquals(1, pending.firstFor(updated))
        assertTrue(pending.claim(updated, 1))
        // The queue that started with the first list goes on with the hosters it still has.
        assertTrue(pending.claim(episode, 2))
    }

    @Test
    fun `an extraction started before a hoster was read again still writes its result`() {
        val episode = episodeHosters("Voe", "Byse")
        show(episode)
        readAgain(readAgain(episode, 0), 0)

        assertTrue(writer.updateAt(episode, 1, HosterState.Loading("Byse")))
        assertEquals(HosterState.Loading("Byse"), hosterState.value[1])
    }

    @Test
    fun `the next episode refuses every version of the previous one`() {
        val episodeA = episodeHosters("Voe", "Byse")
        show(episodeA)
        val updatedA = readAgain(episodeA, 0)
        val episodeB = episodeHosters("Voe", "Byse")
        show(episodeB)
        readAgain(episodeB, 1)

        for (old in listOf(episodeA, updatedA)) {
            assertFalse(pending.claim(old, 0))
            assertFalse(writer.updateAt(old, 0, HosterState.Loading("Voe")))
        }
        assertTrue(pending.claim(episodeB, 0))
    }

    @Test
    fun `a reloaded list with the very same hosters is still current`() {
        val episode = episodeHosters("Voe", "Byse")
        show(episode)
        val reloaded = episode.toList()
        // The state flow keeps the list it has, as the two are equal.
        show(reloaded)

        assertTrue(pending.claim(reloaded, 0))
        assertTrue(writer.updateAt(reloaded, 0, HosterState.Loading("Voe")))
    }
}
