package eu.kanade.tachiyomi.ui.player.utils

import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.Preference

/**
 * Containers and extensions tag the same language in several ways. The preferred audio and
 * subtitle languages must find their track whichever spelling it uses, and must not pick a track
 * in another language.
 */
class TrackSelectTest {

    data class Case(
        val description: String,
        val preferred: String,
        val tracks: List<VideoTrack>,
        val expectedId: Int?,
    ) {
        override fun toString() = description
    }

    @ParameterizedTest
    @MethodSource("cases")
    fun `picks the audio track in the preferred language`(case: Case) {
        val store = storeWith("pref_audio_lang", case.preferred)
        val trackSelect = TrackSelect(SubtitlePreferences(store), AudioPreferences(store))

        val chosen = trackSelect.getPreferredTrackIndex(listOf(OFF) + case.tracks, subtitle = false)

        assertEquals(case.expectedId, chosen?.id, case.description)
    }

    @ParameterizedTest
    @MethodSource("cases")
    fun `picks the subtitle track in the preferred language`(case: Case) {
        val store = storeWith("pref_subtitle_lang", case.preferred)
        val trackSelect = TrackSelect(SubtitlePreferences(store), AudioPreferences(store))

        val chosen = trackSelect.getPreferredTrackIndex(listOf(OFF) + case.tracks)

        assertEquals(case.expectedId, chosen?.id, case.description)
    }

    @Test
    fun `the show's audio languages replace the preferred languages`() {
        val trackSelect = TrackSelect(
            SubtitlePreferences(storeWith("pref_audio_lang", "en")),
            AudioPreferences(storeWith("pref_audio_lang", "en")),
        )
        val tracks = listOf(OFF, VideoTrack(1, "", "eng"), VideoTrack(2, "", "kor"), VideoTrack(3, "", "jpn"))

        assertEquals(
            2,
            trackSelect.getPreferredTrackIndex(tracks, subtitle = false, audioLanguages = listOf("ko", "en"))?.id,
        )
        // Falls through the show's list in order when its first language has no track
        assertEquals(
            3,
            trackSelect.getPreferredTrackIndex(tracks, subtitle = false, audioLanguages = listOf("zh", "ja"))?.id,
        )
        assertEquals(1, trackSelect.getPreferredTrackIndex(tracks, subtitle = false)?.id)
    }

    // AniTenshi: forced subtitle tracks ("Italian [Forced]") only translate signs, so over audio in
    // another language the full track of the same language must be picked; over a dub, the forced one.

    data class ForcedCase(
        val description: String,
        val audioLanguage: String?,
        val tracks: List<VideoTrack>,
        val expectedId: Int?,
        val whitelist: String = "",
        val blacklist: String = "",
    ) {
        override fun toString() = description
    }

    @ParameterizedTest
    @MethodSource("forcedCases")
    fun `forced subtitles only come first over a dub`(case: ForcedCase) {
        val store = InMemoryPreferenceStore(
            sequenceOf(
                InMemoryPreferenceStore.InMemoryPreference("pref_subtitle_lang", "it", ""),
                InMemoryPreferenceStore.InMemoryPreference("pref_subtitle_whitelist", case.whitelist, ""),
                InMemoryPreferenceStore.InMemoryPreference("pref_subtitle_blacklist", case.blacklist, ""),
            ),
        )
        val trackSelect = TrackSelect(SubtitlePreferences(store), AudioPreferences(store))

        val chosen = trackSelect.getPreferredTrackIndex(case.tracks, audioLanguage = case.audioLanguage)

        assertEquals(case.expectedId, chosen?.id, case.description)
    }

    @Test
    fun `never picks Off for the audio`() {
        val store = storeWith("pref_audio_lang", "")
        val trackSelect = TrackSelect(SubtitlePreferences(store), AudioPreferences(store))
        val tracks = listOf(OFF, VideoTrack(1, "English", null), VideoTrack(2, "Italian", null))

        // A tag without a name ("und") used to match every track, so "Off", listed first, won
        assertNull(trackSelect.getPreferredTrackIndex(tracks, subtitle = false, audioLanguages = listOf("und")))
        assertEquals(
            2,
            trackSelect.getPreferredTrackIndex(tracks, subtitle = false, audioLanguages = listOf("und", "it"))?.id,
        )
        // "Off" in the preferred language's words is still not a pick
        val offLikeALanguage = listOf(VideoTrack(-1, "Italian off", null), VideoTrack(1, "Italian", null))
        assertEquals(
            1,
            trackSelect.getPreferredTrackIndex(offLikeALanguage, subtitle = false, audioLanguages = listOf("it"))?.id,
        )
    }

    @Test
    fun `the forced rule doesn't touch audio tracks`() {
        val store = storeWith("pref_audio_lang", "it")
        val trackSelect = TrackSelect(SubtitlePreferences(store), AudioPreferences(store))
        val tracks = listOf(OFF, VideoTrack(1, "Italian [Forced]", null), VideoTrack(2, "Italian", null))

        assertEquals(1, trackSelect.getPreferredTrackIndex(tracks, subtitle = false, audioLanguage = "ja")?.id)
    }

    @Test
    fun `reads the language of the audio that plays`() {
        val target = AudioLanguageTarget(
            languages = listOf("ja", "en"),
            preferOriginal = true,
            originalLanguage = "ja",
            dubLanguage = "it",
        )

        assertEquals("en", AudioLanguageTarget.audioLanguageOf("eng", "", target))
        assertEquals("en", AudioLanguageTarget.audioLanguageOf("", "English", target))
        assertEquals("en", AudioLanguageTarget.audioLanguageOf(null, "English Dub", target))
        // "Dub" alone is the source's language, "Sub" the show's original one
        assertEquals("it", AudioLanguageTarget.audioLanguageOf(null, "Dub", target))
        assertEquals("ja", AudioLanguageTarget.audioLanguageOf(null, "Sub", target))
        assertNull(AudioLanguageTarget.audioLanguageOf(null, "Sub", null))
        assertNull(AudioLanguageTarget.audioLanguageOf("", "Track 1", target))
    }

    @Test
    fun `reads the subtitles picked for a show`() {
        val choice = SubtitleChoice(language = "it", forced = false, title = "Italian")
        val store = InMemoryPreferenceStore(
            sequenceOf(
                InMemoryPreferenceStore.InMemoryPreference(
                    Preference.appStateKey("anitenshi_subtitle_choice_42"),
                    choice.encode(),
                    "",
                ),
            ),
        )
        val trackSelect = TrackSelect(SubtitlePreferences(store), AudioPreferences(store))

        assertEquals(choice, trackSelect.savedSubtitleChoice(42))
        assertNull(trackSelect.savedSubtitleChoice(43))
    }

    private fun storeWith(key: String, value: String) =
        InMemoryPreferenceStore(sequenceOf(InMemoryPreferenceStore.InMemoryPreference(key, value, "")))

    companion object {
        private val OFF = VideoTrack(-1, "Off", null)

        @JvmStatic
        fun cases() = listOf(
            Case("ISO 639-2 tags", "ja", listOf(VideoTrack(1, "", "eng"), VideoTrack(2, "", "jpn")), 2),
            Case("ISO 639-1 with a region", "ja", listOf(VideoTrack(1, "", "en-US"), VideoTrack(2, "", "ja-JP")), 2),
            Case("region with an underscore", "ja", listOf(VideoTrack(1, "", "en_US"), VideoTrack(2, "", "ja_JP")), 2),
            Case(
                "non-standard 'jp' from fansub releases",
                "ja",
                listOf(VideoTrack(1, "", "en"), VideoTrack(2, "", "jp")),
                2,
            ),
            Case(
                "tag spelled as the English name",
                "ja",
                listOf(VideoTrack(1, "", "English"), VideoTrack(2, "", "Japanese")),
                2,
            ),
            Case("ISO 639-2/B tag", "de", listOf(VideoTrack(1, "", "eng"), VideoTrack(2, "", "ger")), 2),
            Case(
                "preference written as ISO 639-2",
                "jpn",
                listOf(VideoTrack(1, "", "eng"), VideoTrack(2, "", "ja")),
                2,
            ),
            Case(
                "language only in the track title",
                "ja",
                listOf(VideoTrack(1, "English", null), VideoTrack(2, "Japanese", null)),
                2,
            ),
            Case(
                "first preferred language that has a track wins",
                "ko,en",
                listOf(VideoTrack(1, "", "jpn"), VideoTrack(2, "", "eng")),
                2,
            ),
            Case(
                "no track in the language: no pick",
                "ja",
                listOf(VideoTrack(1, "", "eng"), VideoTrack(2, "", "fre")),
                null,
            ),
            Case("a tag that only contains the code doesn't match", "ja", listOf(VideoTrack(1, "", "ninja")), null),
            Case("unknown tags don't match", "ja", listOf(VideoTrack(1, "", "und"), VideoTrack(2, "", "")), null),
        )

        private val IT_FORCED = VideoTrack(13, "Italian [Forced]", null)
        private val IT_FULL = VideoTrack(14, "Italian", null)
        private val EN_FULL = VideoTrack(12, "English", null)

        @JvmStatic
        fun forcedCases() = listOf(
            // The case from the screenshot (English audio, Italian subtitles): the forced track
            // comes first in the list
            ForcedCase("English audio: the full track", "en", listOf(EN_FULL, IT_FORCED, IT_FULL), 14),
            ForcedCase("English audio, forced listed first: the full track", "en", listOf(IT_FORCED, IT_FULL), 14),
            ForcedCase("Japanese audio: the full track", "ja", listOf(EN_FULL, IT_FORCED, IT_FULL), 14),
            ForcedCase("unknown audio: the full track", null, listOf(EN_FULL, IT_FORCED, IT_FULL), 14),
            ForcedCase("Italian dub: the forced track", "it", listOf(EN_FULL, IT_FORCED, IT_FULL), 13),
            ForcedCase("Italian dub, forced listed last: still the forced one", "it", listOf(IT_FULL, IT_FORCED), 13),
            ForcedCase("only a forced track in the language: that one", "ja", listOf(EN_FULL, IT_FORCED), 13),
            ForcedCase("dub without a forced track: the full one", "it", listOf(EN_FULL, IT_FULL), 14),
            ForcedCase(
                "mpv's forced flag counts",
                "ja",
                listOf(VideoTrack(3, "Italian", "ita", forced = true), VideoTrack(4, "Italian", "ita")),
                4,
            ),
            ForcedCase(
                "'Signs & Songs' is a forced track",
                "ja",
                listOf(VideoTrack(5, "Italian (Signs & Songs)", null), VideoTrack(6, "Italian (Full)", null)),
                6,
            ),
            ForcedCase(
                "full tracks keep their order",
                "ja",
                listOf(IT_FORCED, VideoTrack(7, "Italian (CR)", null), VideoTrack(8, "Italian (Netflix)", null)),
                7,
            ),
            ForcedCase(
                "a whitelisted forced track still wins",
                "ja",
                listOf(IT_FULL, IT_FORCED),
                13,
                whitelist = "Forced",
            ),
            ForcedCase(
                "a whitelist word in every track: the full one",
                "ja",
                listOf(IT_FORCED, IT_FULL),
                14,
                whitelist = "Italian",
            ),
            ForcedCase(
                "blacklisted tracks stay out",
                "ja",
                listOf(IT_FORCED, VideoTrack(9, "Italian [CC]", null), IT_FULL),
                14,
                blacklist = "CC",
            ),
            ForcedCase(
                "blacklisting 'Forced' works as before",
                "it",
                listOf(IT_FORCED, IT_FULL),
                14,
                blacklist = "Forced",
            ),
        )
    }
}
