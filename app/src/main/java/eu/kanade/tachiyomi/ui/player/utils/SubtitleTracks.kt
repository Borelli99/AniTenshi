package eu.kanade.tachiyomi.ui.player.utils

import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack
import java.util.Locale

/**
 * AniTenshi: what a subtitle track is, read from mpv's flags and from its name, since external
 * subtitles from extensions only have a name ("Italian [Forced]").
 */
object SubtitleTracks {

    /**
     * Whether [track] is a forced track: one that only translates signs and lines in other
     * languages, so it looks empty over audio in a language the viewer doesn't speak.
     */
    fun isForced(track: VideoTrack): Boolean {
        return track.forced || FORCED.containsMatchIn(track.name) || FORCED.containsMatchIn(track.language.orEmpty())
    }

    /**
     * The language of [track]: its language tag, else the first language named in its title,
     * in English ("Italian") or in the language itself ("Italiano"). Null when neither says it.
     */
    fun languageOf(track: VideoTrack): String? {
        LanguageTags.normalize(track.language)?.let { return it }
        return WORD.findAll(track.name).firstNotNullOfOrNull { match ->
            // Short words are too likely to be something else ("per" is Persian in ISO 639-2)
            val word = match.value.lowercase(Locale.ROOT).takeIf { it.length >= 4 } ?: return@firstNotNullOfOrNull null
            LanguageTags.normalize(word) ?: NATIVE_NAMES[word]
        }
    }

    /** "Forced", "[Forced]", "Signs & Songs", and the Italian "Forzati". */
    private val FORCED = Regex("""\b(?:forced|signs|forzat[aio])\b""", RegexOption.IGNORE_CASE)

    private val WORD = Regex("""\p{L}+""")

    /** Languages by their own name, e.g. `italiano` -> `it`, `español` -> `es`. */
    private val NATIVE_NAMES: Map<String, String> by lazy {
        Locale.getISOLanguages().mapNotNull { code ->
            val locale = Locale.forLanguageTag(code)
            locale.getDisplayLanguage(locale).lowercase(locale)
                .takeIf { it.isNotEmpty() && it != code }
                ?.let { it to code }
        }.toMap()
    }
}
