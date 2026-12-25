package tachiyomi.presentation.core.util

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * AniTenshi: on a TV, the way between the elements of a page and the bar with the commands for the selected ones (mark
 * as seen, download, delete). The bar opens over the end of the list: the arrows reached it only past the last element
 * of all, and those under it were selected without being seen. Now
 * - the list ends above the bar: [aboveSelectionBar];
 * - the arrow right goes to the bar from an element with none beside it on that side: [selectionBarRow];
 * - the arrow up, or left from the first command, goes back to that element, selected again when the bar closes too:
 *   [selectionBar];
 * - when a command takes that element away, as a download just deleted, the closest one is selected.
 *
 * Every Scaffold of ours has its own, in [LocalSelectionBarFocus].
 */
@Stable
class SelectionBarFocus internal constructor(private val scope: CoroutineScope) {
    internal val bar = FocusRequester()
    internal val rows = mutableSetOf<SelectionBarRow>()

    /** The element that was selected last, the one to go back to. */
    internal var lastRow: SelectionBarRow? = null

    /** The element the focus is leaving right now. */
    private var leavingRow: SelectionBarRow? = null

    internal var hasFocus = false
    internal var isShown by mutableStateOf(false)
    internal var height by mutableStateOf(0.dp)

    /** How much of the page is under the bar. */
    internal val room: Dp
        get() = if (isShown) height else 0.dp

    internal fun enter() {
        runCatching { bar.requestFocus(FocusDirection.Enter) }
    }

    internal fun leave(focusManager: FocusManager) {
        if (!selectRow()) focusManager.moveFocus(FocusDirection.Up)
    }

    /** Selects [lastRow] again, or the closest one to where it was when it is gone. */
    private fun selectRow(): Boolean {
        val last = lastRow ?: return false
        if (last in rows) return last.select()
        val shown = rows.filterNot { it.bounds.isEmpty }
        return closestTo(last.spot, shown.map { it.bounds })?.let { shown[it].select() } ?: false
    }

    internal fun onFocusChanged(row: SelectionBarRow, isFocused: Boolean) {
        if (isFocused) lastRow = row
        if (row.isFocused && !isFocused) {
            leavingRow = row
            scope.launch { if (leavingRow === row) leavingRow = null }
        }
        row.isFocused = isFocused
        row.bounds.takeUnless { it.isEmpty }?.let { row.spot = it }
    }

    internal fun onRowGone(row: SelectionBarRow) {
        rows -= row
        // It loses the focus and goes in one step only when it goes with the focus
        if (leavingRow === row) scope.launch { selectRow() }
    }

    /**
     * Once the bar is closed the page has its usual layout again, and in the library fewer covers in a line: the one in
     * focus may be left outside the screen.
     */
    internal suspend fun keepRowInView() {
        snapshotFlow { isShown }.drop(1).collectLatest { shown ->
            if (shown) return@collectLatest
            delay(LAYOUT_BACK_MS)
            lastRow?.takeIf { it.isFocused }?.view?.bringIntoView()
        }
    }
}

/** How long the bars of the app take to come back once the one for the selected elements is closed. */
private const val LAYOUT_BACK_MS = 600L

internal class SelectionBarRow {
    val requester = FocusRequester()
    val view = BringIntoViewRequester()
    var isFocused = false
    var coordinates: LayoutCoordinates? = null

    /** Where it was when the focus last came or went. */
    var spot = Rect.Zero

    /** The part of it that is on the screen, empty when there is none. */
    val bounds: Rect
        get() = coordinates?.takeIf { it.isAttached }?.boundsInRoot() ?: Rect.Zero

    fun select(): Boolean = runCatching { requester.requestFocus(FocusDirection.Enter) }.getOrDefault(false)
}

/** Whether none of [others] is beside [row], towards the end of its line. */
fun isLastOfLine(row: Rect, others: Iterable<Rect>, isRtl: Boolean): Boolean = others.none { other ->
    !other.isEmpty &&
        row.center.y in other.top..other.bottom &&
        if (isRtl) other.center.x < row.left else other.center.x > row.right
}

/** Which of [others] is the closest to [spot]: the one that follows, when it is as far as the one before. */
fun closestTo(spot: Rect, others: List<Rect>): Int? = others.indices.minWithOrNull(
    compareBy(
        { (others[it].center - spot.center).getDistance().roundToInt() },
        { -others[it].top },
        { -others[it].left },
    ),
)

/** The one of the page; null where there is no TV, and then everything here changes nothing. */
val LocalSelectionBarFocus = staticCompositionLocalOf<SelectionBarFocus?> { null }

@Composable
internal fun rememberSelectionBarFocus(): SelectionBarFocus? {
    if (!rememberIsTelevisionDevice()) return null
    val scope = rememberCoroutineScope()
    val selectionBar = remember { SelectionBarFocus(scope) }
    LaunchedEffect(selectionBar) { selectionBar.keepRowInView() }
    return selectionBar
}

/** For the bar itself, that is open while [visible]. */
@Composable
fun Modifier.selectionBar(visible: Boolean): Modifier {
    val selectionBar = LocalSelectionBarFocus.current ?: return this
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    DisposableEffect(selectionBar, visible) {
        selectionBar.isShown = visible
        onDispose { selectionBar.isShown = false }
    }
    // Asked before the commands go, as they do together with the selection, and the focus with them: the page would
    // then select its first element, far from there
    val closesWithFocus = remember(selectionBar, visible) { !visible && selectionBar.hasFocus }
    LaunchedEffect(closesWithFocus) {
        if (closesWithFocus) selectionBar.leave(focusManager)
    }

    return this
        .onSizeChanged { selectionBar.height = with(density) { it.height.toDp() } }
        .onFocusChanged { selectionBar.hasFocus = it.hasFocus }
        .onKeyEvent { event ->
            val direction = when (event.key) {
                Key.DirectionUp -> FocusDirection.Up
                Key.DirectionDown -> FocusDirection.Down
                Key.DirectionLeft -> FocusDirection.Left
                Key.DirectionRight -> FocusDirection.Right
                else -> return@onKeyEvent false
            }
            if (event.type != KeyEventType.KeyDown) return@onKeyEvent true
            val towardsList = if (isRtl) FocusDirection.Right else FocusDirection.Left
            when (direction) {
                FocusDirection.Up -> selectionBar.leave(focusManager)
                FocusDirection.Down -> Unit
                else -> if (!focusManager.moveFocus(direction) && direction == towardsList) {
                    selectionBar.leave(focusManager)
                }
            }
            true
        }
        .focusRequester(selectionBar.bar)
        .focusProperties {
            // The arrows along the bar stay in it
            onExit = {
                val direction = requestedFocusDirection
                if (direction == FocusDirection.Left || direction == FocusDirection.Right) cancelFocusChange()
            }
        }
        .focusGroup()
}

/** For an element of the page that can be selected (a row, a cover), before its clickable. */
@Composable
fun Modifier.selectionBarRow(): Modifier {
    val selectionBar = LocalSelectionBarFocus.current ?: return this
    val row = remember(selectionBar) { SelectionBarRow() }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    DisposableEffect(selectionBar, row) {
        selectionBar.rows += row
        onDispose { selectionBar.onRowGone(row) }
    }

    return this
        .onPlaced { row.coordinates = it }
        .onKeyEvent { event ->
            val towardsBar = if (isRtl) Key.DirectionLeft else Key.DirectionRight
            if (event.key != towardsBar || !selectionBar.isShown) return@onKeyEvent false
            if (!isLastOfLine(row.bounds, selectionBar.rows.map { it.bounds }, isRtl)) return@onKeyEvent false
            if (event.type == KeyEventType.KeyDown) selectionBar.enter()
            true
        }
        .onFocusChanged { selectionBar.onFocusChanged(row, it.isFocused) }
        .bringIntoViewRequester(row.view)
        .focusRequester(row.requester)
}

/** For the list of the page, with [aboveSelectionBar] for its padding: it ends where the bar starts. */
@Composable
fun Modifier.aboveSelectionBar(): Modifier {
    val selectionBar = LocalSelectionBarFocus.current ?: return this
    return padding(bottom = selectionBar.room)
}

/** What is left of the padding of a list that already ends above the bar. */
@Composable
fun PaddingValues.aboveSelectionBar(): PaddingValues {
    val room = LocalSelectionBarFocus.current?.room ?: return this
    if (room == 0.dp) return this
    val layoutDirection = LocalLayoutDirection.current
    return PaddingValues(
        start = calculateStartPadding(layoutDirection),
        top = calculateTopPadding(),
        end = calculateEndPadding(layoutDirection),
        bottom = (calculateBottomPadding() - room).coerceAtLeast(0.dp),
    )
}
