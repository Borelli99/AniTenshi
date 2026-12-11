package eu.kanade.tachiyomi.ui.player.utils

import androidx.core.os.LocaleListCompat
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import java.util.Locale

@Inject
class TrackSelect(
    private val subtitlePreferences: SubtitlePreferences,
    private val audioPreferences: AudioPreferences,
) {

    /**
     * @param audioLanguages the show's audio languages in order of preference (see
     *   [AudioLanguageTarget.languages]); when null, audio uses the preferred languages setting.
     * @param audioLanguage for subtitles, the language of the audio that will play, null when
     *   unknown. Over audio in the subtitles' own language (a dub) forced tracks come first, as in
     *   mpv; otherwise full tracks come first.
     */
    fun getPreferredTrackIndex(
        tracks: List<VideoTrack>,
        subtitle: Boolean = true,
        audioLanguages: List<String>? = null,
        audioLanguage: String? = null,
    ): VideoTrack? {
        val prefLangs = if (subtitle) {
            subtitlePreferences.preferredSubLanguages().get().split(",")
        } else {
            audioLanguages ?: audioPreferences.preferredAudioLanguages().get().split(",")
        }.filter(String::isNotEmpty).map(String::trim)

        val whitelist = if (subtitle) {
            subtitlePreferences.subtitleWhitelist().get()
        } else {
            ""
        }.split(",").filter(String::isNotEmpty).map(String::trim)

        val blacklist = if (subtitle) {
            subtitlePreferences.subtitleBlacklist().get()
        } else {
            ""
        }.split(",").filter(String::isNotEmpty).map(String::trim)

        val locales = prefLangs.map(Locale::forLanguageTag).ifEmpty {
            listOf(LocaleListCompat.getDefault()[0]!!)
        }

        // AniTenshi: "Off" (id -1, first in the audio list) is only ever picked by the user
        val candidates = tracks.filter { it.id != -1 }

        val chosenLocale = locales.firstOrNull { locale ->
            candidates.any { t -> containsLang(t, locale) }
        } ?: return null

        val filtered = candidates.withIndex()
            .filterNot { (_, track) ->
                blacklist.any { track.name.contains(it, true) }
            }
            .filter { (_, track) ->
                containsLang(track, chosenLocale)
            }

        // AniTenshi: a forced track ("Italian [Forced]") only translates signs and lines in other
        // languages, so over Japanese audio it looks like it doesn't work. Unless the audio is in
        // the subtitles' language, full tracks go first; the order is otherwise kept, and the
        // whitelist still wins over this.
        val ordered = if (subtitle) {
            val dubbed = audioLanguage != null && audioLanguage == LanguageTags.normalize(chosenLocale.language)
            filtered.sortedBy { (_, track) -> SubtitleTracks.isForced(track) != dubbed }
        } else {
            filtered
        }

        return ordered.firstOrNull { (_, track) ->
            whitelist.any { track.name.contains(it, true) }
        }?.value ?: ordered.getOrNull(0)?.value
    }

    /** AniTenshi: the main subtitles picked by hand for anime [animeId], or null when there's none. */
    fun savedSubtitleChoice(animeId: Long): SubtitleChoice? {
        return SubtitleChoice.decode(subtitlePreferences.anitenshiSubtitleChoice(animeId).get())
    }

    /** AniTenshi: remembers [choice] for anime [animeId]; only for picks made by the user. */
    fun saveSubtitleChoice(animeId: Long, choice: SubtitleChoice) {
        subtitlePreferences.anitenshiSubtitleChoice(animeId).set(choice.encode())
    }

    private fun containsLang(track: VideoTrack, locale: Locale): Boolean {
        val localName = locale.getDisplayName(locale)
        val englishName = locale.getDisplayName(Locale.ENGLISH).substringBefore(" (")
        val language = LanguageTags.normalize(locale.language)

        // AniTenshi: a tag without a name ("und", "") has empty names, which every track contains
        return (localName.isNotEmpty() && track.name.contains(localName, true)) ||
            (englishName.isNotEmpty() && track.name.contains(englishName, true)) ||
            (language != null && LanguageTags.normalize(track.language) == language)
    }
}
