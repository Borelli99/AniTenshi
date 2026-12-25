package eu.kanade.tachiyomi.ui.player.utils

/**
 * AniTenshi: subtitles rewritten as SubRip, for the players of other apps. Of the formats sources use it's the only one
 * they all show: Samsung's leaves out WebVTT, and ASS files with signs or effects.
 */
object SubripText {

    /**
     * Returns [subtitles] (WebVTT, ASS or SubRip, told apart by what they contain) as SubRip, or null when there's
     * nothing to show in them. Italics, bold and underlines are kept, colours and positions aren't.
     */
    fun from(subtitles: String): String? {
        val lines = subtitles.removePrefix("\uFEFF").lines()
        val events = lines.indexOfFirst { it.trim().equals("[Events]", ignoreCase = true) }
        val cues = if (events >= 0) assCues(lines.drop(events + 1)) else timedCues(lines)
        return joined(cues.filter { it.end > it.start && it.text.isNotBlank() })
            .mapIndexed { index, cue -> "${index + 1}\n${time(cue.start)} --> ${time(cue.end)}\n${cue.text}\n" }
            .joinToString("\n")
            .ifEmpty { null }
    }

    private data class Cue(val start: Long, val end: Long, val text: String)

    /** The cues of WebVTT and SubRip: a line with the times, then the text up to an empty line. */
    private fun timedCues(lines: List<String>): List<Cue> {
        val cues = mutableListOf<Cue>()
        var index = 0
        while (index < lines.size) {
            val (start, end) = timesOf(lines[index++]) ?: continue
            val text = mutableListOf<String>()
            while (index < lines.size && lines[index].isNotBlank()) text += lines[index++].trim()
            cues += Cue(start, end, plain(text.joinToString("\n")))
        }
        return cues
    }

    private fun timesOf(line: String): Pair<Long, Long>? {
        if (ARROW !in line) return null
        val start = millis(line.substringBefore(ARROW)) ?: return null
        // WebVTT writes the position of the text after the times
        val end = millis(line.substringAfter(ARROW).trim().substringBefore(' ')) ?: return null
        return start to end
    }

    private fun assCues(lines: List<String>): List<Cue> {
        var fields = ASS_FIELDS
        return lines.takeWhile { !it.startsWith("[") }.mapNotNull { line ->
            val values = line.substringAfter(':')
            when (line.substringBefore(':').trim().lowercase()) {
                "format" -> {
                    fields = values.split(',').map { it.trim().lowercase() }
                    null
                }
                "dialogue" -> {
                    // The text comes last and can have commas of its own
                    val event = fields.zip(values.split(",", limit = fields.size)).toMap()
                    val text = event["text"]?.takeUnless(ASS_DRAWING::containsMatchIn) ?: return@mapNotNull null
                    Cue(
                        start = millis(event["start"].orEmpty()) ?: return@mapNotNull null,
                        end = millis(event["end"].orEmpty()) ?: return@mapNotNull null,
                        text = plain(text.replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ")),
                    )
                }
                else -> null
            }
        }
    }

    /**
     * SubRip shows one text at a time: those shown together, such as a line spoken over a sign, become one with both.
     * A sign that is animated by repeating it for every frame becomes a single one.
     */
    private fun joined(cues: List<Cue>): List<Cue> {
        val waiting = ArrayDeque(cues.sortedBy { it.start })
        val shown = mutableListOf<Cue>()
        val result = mutableListOf<Cue>()
        cues.flatMap { listOf(it.start, it.end) }.distinct().sorted().zipWithNext { from, to ->
            shown.removeAll { it.end <= from }
            while (waiting.isNotEmpty() && waiting.first().start <= from) shown += waiting.removeFirst()
            val text = shown.map { it.text }.distinct().joinToString("\n")
            val last = result.lastOrNull()
            when {
                text.isEmpty() -> Unit
                last != null && last.end == from && last.text == text -> result[result.lastIndex] = last.copy(end = to)
                else -> result += Cue(from, to, text)
            }
        }
        return result
    }

    private fun plain(text: String): String = text
        .replace(ASS_TAGS, "")
        .replace(STYLE_WITH_CLASS, "<$1>")
        .replace(OTHER_TAGS, "")
        .replace("&nbsp;", " ")
        .replace("&lrm;", "")
        .replace("&rlm;", "")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")
        .lines().map(String::trim).filter(String::isNotEmpty).joinToString("\n")

    private fun millis(time: String): Long? {
        val (hours, minutes, seconds, fraction) = TIME.matchEntire(time.trim())?.destructured ?: return null
        return ((hours.ifEmpty { "0" }.toLong() * 60 + minutes.toLong()) * 60 + seconds.toLong()) * 1000 +
            fraction.padEnd(3, '0').toLong()
    }

    private fun time(millis: Long): String {
        fun Long.digits(count: Int) = toString().padStart(count, '0')
        val seconds = millis / 1000
        return "${(seconds / 3600).digits(2)}:${(seconds / 60 % 60).digits(2)}:${(seconds % 60).digits(2)}," +
            (millis % 1000).digits(3)
    }

    private const val ARROW = "-->"
    private val TIME = Regex("""(?:(\d{1,4}):)?(\d{1,2}):(\d{1,2})[.,:](\d{1,3})""")

    private val ASS_FIELDS =
        listOf("layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text")
    private val ASS_TAGS = Regex("""\{[^}]*\}""")
    private val ASS_DRAWING = Regex("""\{[^}]*\\p[1-9]""")

    private val STYLE_WITH_CLASS = Regex("""<([ibu])\.[^>]*>""")
    private val OTHER_TAGS = Regex("""<(?!/?[ibu]>)/?[a-zA-Z0-9][^>]*>""")
}
