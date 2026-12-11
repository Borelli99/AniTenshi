package tachiyomi.presentation.widget.entries.continuing

import kotlin.math.ceil
import kotlin.math.floor

/**
 * AniTenshi: how the «Continue watching/reading» widgets fill their space (preview "Widget Continua a guardare",
 * choices 1A and 4A). All sizes are in dp.
 *
 * - [ContinueWidgetMode.ROW] (4×1 and every short widget): the first title in a wide row, with the play button.
 * - [ContinueWidgetMode.GRID] (4×2): a header and a row of covers, as in the Home.
 * - [ContinueWidgetMode.ROW_AND_GRID] (4×3 and taller): the first title in a wide row, the next ones as covers.
 *
 * The covers are as many as fit: about [PREFERRED_COVER_WIDTH] wide, smaller when the widget is short (and then
 * more fit side by side). Glance takes at most 10 children in a row, so at most [MAX_TITLES] titles.
 */
enum class ContinueWidgetMode { ROW, GRID, ROW_AND_GRID }

data class ContinueWidgetLayout(
    val mode: ContinueWidgetMode,
    /** Covers in the grid; 0 in [ContinueWidgetMode.ROW]. */
    val columns: Int,
    val coverWidth: Float,
    val coverHeight: Float,
    /** Cover of the wide row: smaller in a short 4×1, so it stays inside the widget. */
    val rowCoverWidth: Float,
    val rowCoverHeight: Float,
    /** The play button of the wide row; 0 when there is no room for it next to the texts. */
    val playButtonSize: Float,
    /** Width of the texts (and of the progress bar) in the wide row. */
    val rowTextWidth: Float,
    /** Whether the wide row is tall enough for the progress bar under its two lines. */
    val showRowBar: Boolean,
) {

    val showPlayButton: Boolean
        get() = playButtonSize > 0f

    /** How many titles the widget shows. */
    val titleCount: Int
        get() = when (mode) {
            ContinueWidgetMode.ROW -> 1
            ContinueWidgetMode.GRID -> columns
            ContinueWidgetMode.ROW_AND_GRID -> 1 + columns
        }

    companion object {
        const val PADDING_HORIZONTAL = 14f
        const val PADDING_TOP = 12f
        const val PADDING_BOTTOM = 14f
        const val HEADER_HEIGHT = 22f
        const val SECTION_GAP = 10f
        const val COVER_GAP = 8f
        const val COVER_TITLE_GAP = 6f
        const val COVER_TITLE_HEIGHT = 16f
        const val ROW_COVER_HEIGHT = 75f
        const val ROW_GAP = 12f
        const val PLAY_BUTTON_SIZE = 48f
        const val DIVIDER_HEIGHT = 1f
        const val MAX_TITLES = 10

        private const val MIN_ROW_COVER_HEIGHT = 36f
        private const val MIN_ROW_HEIGHT_FOR_BAR = 56f
        private const val PREFERRED_COVER_WIDTH = 72f
        private const val MIN_COVER_WIDTH = 52f
        private const val COVER_RATIO = 1.5f
        private const val MIN_ROW_TEXT_WIDTH = 120f

        /** Everything but the covers in [ContinueWidgetMode.GRID]: paddings, header, gap, title under the cover. */
        private const val GRID_FIXED_HEIGHT =
            PADDING_TOP + HEADER_HEIGHT + SECTION_GAP + COVER_TITLE_GAP + COVER_TITLE_HEIGHT + PADDING_BOTTOM

        /** Everything but the covers in [ContinueWidgetMode.ROW_AND_GRID]: the same plus the wide row and a line. */
        private const val ROW_AND_GRID_FIXED_HEIGHT =
            GRID_FIXED_HEIGHT + ROW_COVER_HEIGHT + SECTION_GAP + DIVIDER_HEIGHT + SECTION_GAP

        fun of(width: Float, height: Float): ContinueWidgetLayout {
            val innerWidth = (width - 2 * PADDING_HORIZONTAL).coerceAtLeast(0f)

            fun layout(mode: ContinueWidgetMode, grid: Covers?, rowCoverHeight: Float): ContinueWidgetLayout {
                val rowCoverWidth = rowCoverHeight / COVER_RATIO
                val playButtonSize = minOf(PLAY_BUTTON_SIZE, rowCoverHeight)
                val textWidthWithPlay = innerWidth - rowCoverWidth - 2 * ROW_GAP - playButtonSize
                val showPlayButton = textWidthWithPlay >= MIN_ROW_TEXT_WIDTH
                return ContinueWidgetLayout(
                    mode = mode,
                    columns = grid?.columns ?: 0,
                    coverWidth = grid?.width ?: rowCoverWidth,
                    coverHeight = grid?.height ?: rowCoverHeight,
                    rowCoverWidth = rowCoverWidth,
                    rowCoverHeight = rowCoverHeight,
                    playButtonSize = if (showPlayButton) playButtonSize else 0f,
                    rowTextWidth = if (showPlayButton) {
                        textWidthWithPlay
                    } else {
                        (innerWidth - rowCoverWidth - ROW_GAP).coerceAtLeast(0f)
                    },
                    showRowBar = rowCoverHeight >= MIN_ROW_HEIGHT_FOR_BAR,
                )
            }

            covers(innerWidth, height - ROW_AND_GRID_FIXED_HEIGHT, MAX_TITLES - 1)
                ?.let { return layout(ContinueWidgetMode.ROW_AND_GRID, it, ROW_COVER_HEIGHT) }
            covers(innerWidth, height - GRID_FIXED_HEIGHT, MAX_TITLES)
                ?.let { return layout(ContinueWidgetMode.GRID, it, ROW_COVER_HEIGHT) }
            val rowCoverHeight = (height - PADDING_TOP - PADDING_BOTTOM)
                .coerceIn(MIN_ROW_COVER_HEIGHT, ROW_COVER_HEIGHT)
            return layout(ContinueWidgetMode.ROW, null, rowCoverHeight)
        }

        /** One row of covers in [innerWidth], at most [maxHeight] tall; null when not even the smallest fit. */
        private fun covers(innerWidth: Float, maxHeight: Float, maxColumns: Int): Covers? {
            if (innerWidth < MIN_COVER_WIDTH) return null
            var columns = columnsFor(innerWidth, PREFERRED_COVER_WIDTH, maxColumns)
            var width = (innerWidth - COVER_GAP * (columns - 1)) / columns
            var height = width * COVER_RATIO
            if (height > maxHeight) {
                height = maxHeight
                width = height / COVER_RATIO
                if (width < MIN_COVER_WIDTH) return null
                columns = columnsFor(innerWidth, width, maxColumns)
            }
            return Covers(columns, width, height)
        }

        private fun columnsFor(innerWidth: Float, coverWidth: Float, maxColumns: Int): Int =
            floor((innerWidth + COVER_GAP) / (coverWidth + COVER_GAP)).toInt().coerceIn(1, maxColumns)

        private data class Covers(val columns: Int, val width: Float, val height: Float)
    }
}

/**
 * AniTenshi: the gold pill on a cover ("Ep. 5", "Cap. 1165"). A widget can't measure or shrink its text, so the
 * width is estimated (a little wide on purpose). When the label doesn't fit, the number shows alone, then without
 * the icon, then smaller: a number cut short would be a wrong number (as in the Home, §13 of the notes).
 */
data class ContinuePill(val text: String, val showIcon: Boolean, val fontSize: Float) {

    companion object {
        const val FONT_SIZE = 10.5f
        const val SMALL_FONT_SIZE = 9f
        const val HEIGHT = 20f
        const val PADDING_HORIZONTAL = 7f
        const val ICON_SIZE = 9f
        const val ICON_GAP = 3f
        const val MARGIN_END = 5f
        const val MARGIN_BOTTOM = 8f

        /** Room left of the pill on the cover, so it never touches the left edge. */
        private const val MARGIN_START = 5f

        fun fit(label: String, number: String, coverWidth: Float, fontScale: Float): ContinuePill {
            val available = coverWidth - MARGIN_START - MARGIN_END
            val choices = listOf(
                ContinuePill(label, showIcon = true, fontSize = FONT_SIZE),
                ContinuePill(number, showIcon = true, fontSize = FONT_SIZE),
                ContinuePill(number, showIcon = false, fontSize = FONT_SIZE),
                ContinuePill(number, showIcon = false, fontSize = SMALL_FONT_SIZE),
            )
            return choices.firstOrNull { it.width(fontScale) <= available } ?: choices.last()
        }

        /** Width of [text] in em of a bold system font, rounded up per character. */
        fun textWidthEm(text: String): Float = text.sumOf { char ->
            when {
                char.isDigit() -> 0.58
                char == '.' || char == ',' -> 0.28
                char == ' ' -> 0.26
                char.isUpperCase() -> 0.68
                char.isLowerCase() -> 0.58
                else -> 0.62
            }
        }.toFloat()
    }

    fun width(fontScale: Float): Float {
        val icon = if (showIcon) ICON_SIZE + ICON_GAP else 0f
        return 2 * PADDING_HORIZONTAL + icon + textWidthEm(text) * fontSize * fontScale
    }
}

/** AniTenshi: how far into an episode the user got, from the player's saved position (both in milliseconds). */
object ContinueProgress {

    private const val MILLIS_PER_MINUTE = 60_000.0

    /** In percent, at least 1 once started; null when the episode wasn't started. */
    fun percent(seenMillis: Long, totalMillis: Long): Int? {
        if (seenMillis <= 0 || totalMillis <= 0) return null
        return (seenMillis * 100 / totalMillis).toInt().coerceIn(1, 100)
    }

    /** Minutes left, rounded up so a started episode never says 0; null when not started or already at the end. */
    fun minutesLeft(seenMillis: Long, totalMillis: Long): Int? {
        if (seenMillis <= 0 || totalMillis <= 0) return null
        val left = totalMillis - seenMillis
        if (left <= 0) return null
        return ceil(left / MILLIS_PER_MINUTE).toInt()
    }
}
