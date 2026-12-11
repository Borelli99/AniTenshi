package eu.kanade.tachiyomi.ui.player.utils

/**
 * AniTenshi: the flags of mpv's `seek` command for the player's seeks (double tap, buttons, seekbar, swipe).
 *
 * A quick seek takes the video back to its last keyframe, up to a few seconds before the time asked for.
 * When the audio is a separate file (a source's own audio track, added with `audio-add`), mpv moves it to
 * the exact time instead, and only starts it once the video has played up to there: the video played
 * without sound for a second or two after each seek. With separate audio every seek is exact, so both
 * restart together from the time asked for, after a slightly longer wait. Audio inside the video file
 * (downloads included) follows the video's keyframe, so its seeks stay as they were.
 */
object SeekFlags {

    /** Flags for a seek by a number of seconds; [precise] is the precise seeking setting. */
    fun relative(precise: Boolean, separateAudio: Boolean): String {
        return if (precise || separateAudio) "relative+exact" else "relative"
    }

    /** Flags for a seek to a time; [precise] is the precise seeking setting. */
    fun absolute(precise: Boolean, separateAudio: Boolean): String {
        return when {
            // "+exact" even when mpv.conf turns hr-seek off, or the audio would start late again
            separateAudio -> "absolute+exact"
            precise -> "absolute"
            else -> "absolute+keyframes"
        }
    }
}
