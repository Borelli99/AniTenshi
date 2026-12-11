package eu.kanade.tachiyomi.ui.player.utils

import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * AniTenshi: an episode opened with the audio on "Off" and no sound, while its English and Italian
 * tracks were there. When no audio plays once the tracks were picked, one is picked as soon as a real
 * track exists, but never over a pick of the user.
 */
class LateAudioPickTest {

    private val off = VideoTrack(-1, "Off", null)
    private val english = VideoTrack(1, "English", "")
    private val italian = VideoTrack(2, "Italian", "")

    private fun pickedFile() = LateAudioPick().apply {
        onNewFile()
        onTracksPicked()
    }

    @Test
    fun `audio tracks that come after the pick get picked`() {
        val pick = pickedFile()
        // Only "Off" when the tracks were picked: nothing to pick yet
        assertFalse(pick.shouldPick(null, listOf(off)))
        // The audio tracks come in later
        assertTrue(pick.shouldPick(null, listOf(off, english, italian)))
    }

    @Test
    fun `waits for the tracks to be picked`() {
        val pick = LateAudioPick().apply { onNewFile() }
        assertFalse(pick.shouldPick(null, listOf(off, english)))
        pick.onTracksPicked()
        assertTrue(pick.shouldPick(null, listOf(off, english)))
    }

    @Test
    fun `leaves the audio that plays`() {
        val pick = pickedFile()
        assertFalse(pick.shouldPick(1, listOf(off, english, italian)))
        assertFalse(pick.shouldPick(2, listOf(off, english, italian)))
        // A track that isn't in the list doesn't count as playing
        assertTrue(pick.shouldPick(5, listOf(off, english, italian)))
    }

    @Test
    fun `never changes a pick of the user, Off included`() {
        val pick = pickedFile()
        pick.onUserPick()
        assertFalse(pick.shouldPick(null, listOf(off, english, italian)))
        assertFalse(pick.shouldPick(-1, listOf(off, english, italian)))
    }

    @Test
    fun `picks once per file`() {
        val pick = pickedFile()
        assertTrue(pick.shouldPick(null, listOf(off, english)))
        // mpv dropped the track again: no second pick, so it doesn't go on forever
        assertFalse(pick.shouldPick(null, listOf(off, english)))

        // The next file starts over, and the user's pick of the last one doesn't carry over
        pick.onUserPick()
        pick.onNewFile()
        assertFalse(pick.shouldPick(null, listOf(off, english)))
        pick.onTracksPicked()
        assertTrue(pick.shouldPick(null, listOf(off, english)))
    }
}
