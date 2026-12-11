package eu.kanade.tachiyomi.ui.player.utils

import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * AniTenshi: the subtitles picked by hand are saved per show as language, forced or not, and
 * title, and must find the same kind of track in the next episodes, where track ids differ.
 */
class SubtitleChoiceTest {

    @Test
    fun `recognizes forced tracks`() {
        listOf("Italian [Forced]", "Italian (forced)", "English (Signs & Songs)", "Signs/Songs", "Italiano Forzati")
            .forEach { assertTrue(SubtitleTracks.isForced(VideoTrack(1, it, null)), it) }
        assertTrue(SubtitleTracks.isForced(VideoTrack(1, "Italian", "ita", forced = true)))
        assertTrue(SubtitleTracks.isForced(VideoTrack(1, "", "Italian [Forced]")))

        listOf("Italian", "Italian [CC]", "Force of Will", "Designs", "English (Full)")
            .forEach { assertFalse(SubtitleTracks.isForced(VideoTrack(1, it, null)), it) }
    }

    @Test
    fun `reads the language of a track`() {
        assertEquals("it", SubtitleTracks.languageOf(VideoTrack(1, "", "ita")))
        assertEquals("it", SubtitleTracks.languageOf(VideoTrack(1, "Italian [Forced]", null)))
        assertEquals("it", SubtitleTracks.languageOf(VideoTrack(1, "Italiano", "")))
        assertEquals("es", SubtitleTracks.languageOf(VideoTrack(1, "Español (España)", null)))
        assertEquals("pt", SubtitleTracks.languageOf(VideoTrack(1, "[CR] Portuguese (Brazil)", null)))
        // The tag wins over the name
        assertEquals("en", SubtitleTracks.languageOf(VideoTrack(1, "Italian", "eng")))
        // Short words aren't read as language codes
        assertNull(SubtitleTracks.languageOf(VideoTrack(1, "Sub per non udenti", null)))
        assertNull(SubtitleTracks.languageOf(VideoTrack(1, "Track 3", null)))
    }

    @Test
    fun `keeps language, kind and title of the picked track`() {
        assertEquals(
            SubtitleChoice(language = "it", forced = false, title = "Italian"),
            SubtitleChoice.of(VideoTrack(14, " Italian ", null)),
        )
        assertEquals(
            SubtitleChoice(language = "it", forced = true, title = "Italian [Forced]"),
            SubtitleChoice.of(VideoTrack(13, "Italian [Forced]", null)),
        )
    }

    @Test
    fun `survives encoding`() {
        listOf(SubtitleChoice.OFF, SubtitleChoice(language = "it", forced = true, title = "Italian [Forced]"))
            .forEach { assertEquals(it, SubtitleChoice.decode(it.encode())) }
        assertEquals(
            SubtitleChoice(language = "it", title = "Italian"),
            SubtitleChoice.decode("""{"language":"it","title":"Italian","added":"later"}"""),
        )
        assertNull(SubtitleChoice.decode(""))
        assertNull(SubtitleChoice.decode("not json"))
    }

    @Test
    fun `finds the same track with another id`() {
        val choice = SubtitleChoice.of(VideoTrack(14, "Italian", null))
        val nextEpisode = listOf(
            VideoTrack(4, "English", null),
            VideoTrack(5, "Italian [Forced]", null),
            VideoTrack(6, "Italian", null),
        )

        assertEquals(6, choice.match(nextEpisode)?.id)
    }

    @Test
    fun `prefers the same title among tracks of the same kind`() {
        val choice = SubtitleChoice.of(VideoTrack(14, "Italian", null))
        val tracks = listOf(VideoTrack(1, "Italian [CC]", null), VideoTrack(2, "italian", null))

        assertEquals(2, choice.match(tracks)?.id)
    }

    @Test
    fun `takes a track of the same language and kind when the title changed`() {
        val choice = SubtitleChoice.of(VideoTrack(14, "Italian (CR)", null))
        val tracks = listOf(VideoTrack(1, "Italian [Forced]", null), VideoTrack(2, "Italiano", "ita"))

        assertEquals(2, choice.match(tracks)?.id)
    }

    @Test
    fun `keeps a forced pick forced`() {
        val choice = SubtitleChoice.of(VideoTrack(13, "Italian [Forced]", null))
        val tracks = listOf(VideoTrack(1, "Italian", null), VideoTrack(2, "Italian [Forced]", null))

        assertEquals(2, choice.match(tracks)?.id)
    }

    @Test
    fun `no track of the same kind means no match`() {
        val choice = SubtitleChoice.of(VideoTrack(14, "Italian", null))

        assertNull(choice.match(listOf(VideoTrack(1, "Italian [Forced]", null), VideoTrack(2, "English", null))))
        assertNull(choice.match(emptyList()))
    }

    @Test
    fun `without a language only the same title matches`() {
        val choice = SubtitleChoice.of(VideoTrack(3, "Track 3", null))

        assertEquals(7, choice.match(listOf(VideoTrack(6, "Track 2", null), VideoTrack(7, "Track 3", null)))?.id)
        assertNull(choice.match(listOf(VideoTrack(6, "Track 4", null))))
    }

    @Test
    fun `off matches no track`() {
        assertNull(SubtitleChoice.OFF.match(listOf(VideoTrack(1, "Italian", null))))
    }
}
