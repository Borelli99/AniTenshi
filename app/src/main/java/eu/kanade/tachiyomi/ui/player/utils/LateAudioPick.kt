package eu.kanade.tachiyomi.ui.player.utils

import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack

/**
 * AniTenshi: keeps a file from playing without sound when no audio track was picked once its tracks loaded,
 * e.g. because the audio reached mpv after the tracks were picked: the player then stayed on "Off".
 *
 * At each change of the track list it tells whether to pick an audio track now: only after the tracks of
 * the current file were picked, while no real track plays and one exists, and never once the user picked
 * the audio by hand, "Off" included. At most once per file, so a track that mpv drops again (one it can't
 * play) isn't picked over and over.
 */
class LateAudioPick {

    private var tracksPicked = false
    private var userPicked = false
    private var latePicked = false

    /** A new file is handed to mpv: its tracks still have to be picked. */
    @Synchronized
    fun onNewFile() {
        tracksPicked = false
        userPicked = false
        latePicked = false
    }

    /** The tracks of the current file were picked (see PlayerViewModel.onFinishLoadingTracks). */
    @Synchronized
    fun onTracksPicked() {
        tracksPicked = true
    }

    /** The user picked an audio track, "Off" included: from now on it's never changed. */
    @Synchronized
    fun onUserPick() {
        userPicked = true
    }

    /**
     * Whether to pick an audio track now. [playingAudio] is mpv's `aid`: the id of the track that plays,
     * null when none does. Once it returns true it returns false until the next file.
     */
    @Synchronized
    fun shouldPick(playingAudio: Int?, tracks: List<VideoTrack>): Boolean {
        if (!tracksPicked || userPicked || latePicked) return false
        if (playingAudio != null && playingAudio != -1 && tracks.any { it.id == playingAudio }) return false
        if (tracks.none { it.id != -1 }) return false
        latePicked = true
        return true
    }
}
