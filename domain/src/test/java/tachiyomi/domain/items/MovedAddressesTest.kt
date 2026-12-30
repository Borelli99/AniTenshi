package tachiyomi.domain.items

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MovedAddressesTest {

    private fun old(number: Int, name: String = "Episode $number", scanlator: String? = null) =
        ReleaseAddress("/anime/x/stream/$number", name, number.toFloat(), scanlator)

    private fun new(number: Int, name: String = "Episode $number", scanlator: String? = null) =
        ReleaseAddress("/episode/x/watch/$number", name, number.toFloat(), scanlator)

    @Test
    fun `the same episodes under new addresses are found`() {
        assertEquals(
            mapOf(old(1).url to new(1).url, old(2).url to new(2).url),
            movedAddresses(saved = listOf(old(2), old(1)), current = listOf(new(3), new(2), new(1))),
        )
    }

    @Test
    fun `nothing moves when the addresses are the same`() {
        assertEquals(emptyMap<String, String>(), movedAddresses(listOf(new(1), new(2)), listOf(new(2), new(1))))
        assertEquals(emptyMap<String, String>(), movedAddresses(listOf(old(1)), emptyList()))
        assertEquals(emptyMap<String, String>(), movedAddresses(emptyList(), listOf(new(1))))
    }

    @Test
    fun `a list that already has both gives the old ones only`() {
        assertEquals(
            mapOf(old(1).url to new(1).url, old(2).url to new(2).url),
            movedAddresses(saved = listOf(old(2), new(2), old(1), new(1)), current = listOf(new(2), new(1))),
        )
    }

    @Test
    fun `an episode only the other side has is another one`() {
        assertEquals(emptyMap<String, String>(), movedAddresses(listOf(old(13)), listOf(new(12), new(11))))
    }

    @Test
    fun `the name may change with the address`() {
        assertEquals(
            mapOf(old(1).url to new(1).url),
            movedAddresses(listOf(old(1, "Ep. 1")), listOf(new(1, "Episode 1"), new(2))),
        )
    }

    @Test
    fun `two versions of an episode are never taken for one`() {
        val sub = ReleaseAddress("/1-sub", "Episode 1 (Sub)", 1f, null)
        val dub = ReleaseAddress("/1-dub", "Episode 1 (Dub)", 1f, null)

        // This device doesn't have the dub yet
        assertEquals(emptyMap<String, String>(), movedAddresses(saved = listOf(sub, dub), current = listOf(sub)))
        // Both moved: each to its own
        assertEquals(
            mapOf("/1-sub" to "/new-sub", "/1-dub" to "/new-dub"),
            movedAddresses(listOf(sub, dub), listOf(dub.copy(url = "/new-dub"), sub.copy(url = "/new-sub"))),
        )
        assertEquals(
            emptyMap<String, String>(),
            movedAddresses(listOf(old(1, scanlator = "A")), listOf(new(1, scanlator = "B"))),
        )
    }

    @Test
    fun `without a number only the name counts`() {
        val special = ReleaseAddress("/old", "Special", -1f, "")

        assertEquals(
            mapOf("/old" to "/new"),
            movedAddresses(listOf(special), listOf(special.copy(url = "/new", scanlator = null))),
        )
        assertEquals(
            emptyMap<String, String>(),
            movedAddresses(listOf(special), listOf(special.copy(url = "/new", name = "Trailer"))),
        )
    }
}
