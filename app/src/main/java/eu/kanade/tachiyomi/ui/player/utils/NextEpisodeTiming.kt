package eu.kanade.tachiyomi.ui.player.utils

import eu.kanade.tachiyomi.animesource.model.ChapterType

/**
 * AniTenshi: when the «Next episode» button shows near the end of an episode, approved with the preview "Prossimo
 * episodio nel player" (11 December 2026, all choices A). It shows from the start of the ending when the video's
 * chapters or AniSkip say where it is (1A), otherwise in the last 90 seconds, and stays until the end; never on the
 * last episode of the list. Seeking back before that moment hides it again.
 */
object NextEpisodeTiming {

    /** Without a known ending the button shows this many seconds before the end. */
    const val LAST_SECONDS = 90f

    /** Chapter names that mean the ending in a video's own chapters ("ED", "Ending 2", "Credits"...). */
    private val endingName = Regex("^(ed|ending|outro|credits|end credits)(\\b|\\d)", RegexOption.IGNORE_CASE)

    /**
     * Whether a chapter is the ending: typed so by the source or AniSkip, or, for the video's own chapters (which
     * have no type), named so.
     */
    fun isEnding(type: ChapterType, name: String): Boolean = when (type) {
        ChapterType.Ending -> true
        ChapterType.Other -> endingName.containsMatchIn(name.trim())
        else -> false
    }

    /**
     * The second from which the button shows, or null while the video's length is not known. An ending in the
     * first half of the video doesn't count (a chapter named so by mistake); the first one after that does. In a
     * video shorter than three minutes the last 90 seconds become its second half.
     */
    fun showFrom(endingStarts: List<Float>, duration: Float): Float? {
        if (duration <= 0f) return null
        val half = duration / 2
        endingStarts.filter { it >= half && it < duration }.minOrNull()?.let { return it }
        return (duration - LAST_SECONDS).coerceAtLeast(half)
    }

    /** Whether the button shows at [position] (seconds): only with a next episode in the list. */
    fun isShown(position: Float, duration: Float, showFrom: Float?, hasNextEpisode: Boolean): Boolean =
        hasNextEpisode && showFrom != null && duration > 0f && position >= showFrom

    /**
     * How full the Auto-play ring is (2A): empty when the button shows up, full when the video ends, which is when
     * Auto-play starts the next episode as before.
     */
    fun autoPlayProgress(position: Float, duration: Float, showFrom: Float?): Float {
        if (showFrom == null || duration <= showFrom) return 0f
        return ((position - showFrom) / (duration - showFrom)).coerceIn(0f, 1f)
    }
}
