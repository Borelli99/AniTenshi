package eu.kanade.tachiyomi.ui.player.utils

import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * AniTenshi: the main subtitles the user picked by hand for a show, saved so the next episodes
 * (also after the app is closed) start with the same kind of track. Track ids change from episode
 * to episode, so the choice is kept as language, forced or not, and title.
 *
 * @property off the user turned the subtitles off.
 * @property language the track's language (see [SubtitleTracks.languageOf]), null when unknown.
 * @property forced whether the track is a forced one (see [SubtitleTracks.isForced]).
 * @property title the track's name, which tells apart tracks of the same language and kind.
 */
@Serializable
data class SubtitleChoice(
    val off: Boolean = false,
    val language: String? = null,
    val forced: Boolean = false,
    val title: String = "",
) {

    /**
     * The track in [tracks] that matches this choice: same language and kind, the same title
     * first. With an unknown language only the same title matches. Null when there's no such
     * track (or the choice is [off]); the caller then picks as for a show without a choice.
     */
    fun match(tracks: List<VideoTrack>): VideoTrack? {
        if (off) return null
        val sameKind = tracks.filter { track ->
            track.id != -1 &&
                SubtitleTracks.isForced(track) == forced &&
                SubtitleTracks.languageOf(track) == language
        }
        return sameKind.firstOrNull { it.name.trim().equals(title, ignoreCase = true) }
            ?: sameKind.firstOrNull()?.takeIf { language != null }
    }

    fun encode(): String = JSON.encodeToString(serializer(), this)

    companion object {
        val OFF = SubtitleChoice(off = true)

        private val JSON = Json { ignoreUnknownKeys = true }

        fun of(track: VideoTrack): SubtitleChoice {
            return SubtitleChoice(
                language = SubtitleTracks.languageOf(track),
                forced = SubtitleTracks.isForced(track),
                title = track.name.trim(),
            )
        }

        /** The saved choice, or null when [value] is empty or unreadable. */
        fun decode(value: String): SubtitleChoice? {
            if (value.isBlank()) return null
            return try {
                JSON.decodeFromString(serializer(), value)
            } catch (_: IllegalArgumentException) {
                // SerializationException included
                null
            }
        }
    }
}
