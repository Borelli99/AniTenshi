package mihon.core.navigation

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.toSize

/** AniTenshi: marks a screen with its entry's key, to find the elements that belong to it. */
internal val NavScreenKey = SemanticsPropertyKey<Any>("AniTenshiNavScreen")

/** AniTenshi: an element the remote control can select, as the user knows it: what it says and where it is. */
internal data class FocusSpot(val labels: List<String>, val bounds: Rect) {

    /**
     * The element of [others] that is this one, seen again after coming back to its screen. While the screen may still
     * be loading ([settled] is false) only the same words in the same place count. Then the closest one with the same
     * words, or the same title (a card can move, or say another episode), or whatever took its place.
     */
    fun findIn(others: List<FocusSpot>, settled: Boolean): FocusSpot? {
        val same = others.filter { it.labels == labels }.closest()
        if (same != null && isInPlace(same)) return same
        if (!settled) return null
        return same.takeIf { labels.isNotEmpty() }
            ?: others.filter { labels.isNotEmpty() && it.labels.firstOrNull() == labels.first() }.closest()
            ?: others.closest()?.takeIf(::isInPlace)
    }

    private fun List<FocusSpot>.closest(): FocusSpot? =
        minByOrNull { (it.bounds.center - bounds.center).getDistanceSquared() }

    private fun isInPlace(other: FocusSpot): Boolean = bounds.contains(other.bounds.center)
}

/** The selected element of the screen with this [key], null when none is. */
internal fun SemanticsOwner.selectedSpot(key: Any): FocusSpot? =
    selectableNodes(key).firstOrNull { it.config.getOrNull(SemanticsProperties.Focused) == true }?.toSpot()

/** Selects [spot] again in the screen with this [key]; false when it isn't there. */
internal fun SemanticsOwner.selectAgain(key: Any, spot: FocusSpot, settled: Boolean): Boolean {
    val nodes = selectableNodes(key).associateBy { it.toSpot() }
    val node = nodes[spot.findIn(nodes.keys.toList(), settled)] ?: return false
    return node.config.getOrNull(SemanticsActions.RequestFocus)?.action?.invoke() == true
}

private fun SemanticsOwner.selectableNodes(key: Any): List<SemanticsNode> {
    val screen = unmergedRootSemanticsNode.descendants().firstOrNull { it.config.getOrNull(NavScreenKey) == key }
        ?: return emptyList()
    return screen.descendants()
        // A list keeps elements ready outside the screen, which aren't placed
        .filter { SemanticsActions.RequestFocus in it.config && it.layoutInfo.isPlaced }
        .toList()
}

private fun SemanticsNode.toSpot() = FocusSpot(
    labels = descendants().flatMap { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    }
        .toList(),
    bounds = Rect(positionInRoot, size.toSize()),
)

/** This node and everything inside it, top to bottom. */
private fun SemanticsNode.descendants(): Sequence<SemanticsNode> = sequence {
    yield(this@descendants)
    children.forEach { yieldAll(it.descendants()) }
}
