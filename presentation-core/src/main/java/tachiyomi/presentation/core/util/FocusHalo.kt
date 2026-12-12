package tachiyomi.presentation.core.util

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidatePlacement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * AniTenshi: the look of the element chosen with a remote control or a keyboard (Android TV).
 * A gold ring drawn a little outside the element, with a gap, and a small enlargement.
 */
object FocusHaloDefaults {
    /** The halo gold, as AniTenshiPalette.Gold. */
    val Gold = Color(0xFFF2C14E)

    /** Ivory, for elements that are gold themselves (Resume, Play, Skip intro, Next episode). */
    val Ivory = Color(0xFFF6F2EA)

    val StrokeWidth = 3.dp
    val Gap = 3.dp
    const val SCALE = 1.05f
}

/**
 * AniTenshi: draws the gold focus halo around this element while it has the focus, and enlarges it a little.
 * Put it before the clip and the clickable of the element, so the ring is not cut away.
 *
 * For a card with a cover on top and its title below, give [coverRatio] (width / height of the cover): the ring
 * goes around the cover only, while the whole card is the focused element. [inset] is the room between the edge of
 * the element and the cover (or the ringed area), when the element has a padding around it.
 *
 * It shows only in keyboard input mode (a remote control or a keyboard), so touch use on phones and tablets
 * looks exactly as before: there, clickable elements never take the focus.
 */
fun Modifier.focusHalo(
    shape: Shape,
    color: Color = FocusHaloDefaults.Gold,
    scale: Float = FocusHaloDefaults.SCALE,
    strokeWidth: Dp = FocusHaloDefaults.StrokeWidth,
    gap: Dp = FocusHaloDefaults.Gap,
    coverRatio: Float = 0f,
    inset: Dp = 0.dp,
): Modifier = this then FocusHaloElement(shape, color, scale, strokeWidth, gap, coverRatio, inset)

private data class FocusHaloElement(
    val shape: Shape,
    val color: Color,
    val scale: Float,
    val strokeWidth: Dp,
    val gap: Dp,
    val coverRatio: Float,
    val inset: Dp,
) : ModifierNodeElement<FocusHaloNode>() {
    override fun create() = FocusHaloNode(shape, color, scale, strokeWidth, gap, coverRatio, inset)

    override fun update(node: FocusHaloNode) {
        node.shape = shape
        node.color = color
        node.scale = scale
        node.strokeWidth = strokeWidth
        node.gap = gap
        node.coverRatio = coverRatio
        node.inset = inset
        node.invalidateDraw()
        node.invalidatePlacement()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "focusHalo"
        properties["shape"] = shape
        properties["color"] = color
        properties["scale"] = scale
    }
}

private class FocusHaloNode(
    var shape: Shape,
    var color: Color,
    var scale: Float,
    var strokeWidth: Dp,
    var gap: Dp,
    var coverRatio: Float,
    var inset: Dp,
) : Modifier.Node(),
    FocusEventModifierNode,
    DrawModifierNode,
    LayoutModifierNode,
    CompositionLocalConsumerModifierNode {

    private val progress = Animatable(0f)
    private var focused = false

    override fun onFocusEvent(focusState: FocusState) {
        if (focused == focusState.isFocused) return
        focused = focusState.isFocused
        // The focused element is drawn above its neighbours, so its halo is not covered
        invalidatePlacement()
        coroutineScope.launch {
            progress.animateTo(if (focused) 1f else 0f, tween(durationMillis = 150))
        }
    }

    override fun onDetach() {
        focused = false
    }

    /** How much of the halo shows, from 0 to 1; always 0 in touch mode. */
    private fun visibleProgress(): Float {
        if (currentValueOf(LocalInputModeManager).inputMode != InputMode.Keyboard) return 0f
        return progress.value
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            val zIndex = if (focused) 1f else 0f
            if (scale == 1f) {
                placeable.place(0, 0, zIndex)
            } else {
                placeable.placeWithLayer(0, 0, zIndex) {
                    val current = 1f + (scale - 1f) * visibleProgress()
                    scaleX = current
                    scaleY = current
                    if (coverRatio > 0f && size.height > 0f) {
                        // Grow from the centre of the cover, which stays where it is
                        val areaInset = inset.toPx()
                        val coverCenter = areaInset + (size.width - areaInset * 2f) / coverRatio / 2f
                        transformOrigin = TransformOrigin(0.5f, (coverCenter / size.height).coerceIn(0f, 1f))
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val visible = visibleProgress()
        if (visible <= 0f) return
        val stroke = strokeWidth.toPx()
        // The area the ring goes around: the whole element, or the cover at its top
        val areaInset = inset.toPx()
        val areaWidth = size.width - areaInset * 2f
        val areaHeight = if (coverRatio > 0f) areaWidth / coverRatio else size.height - areaInset * 2f
        val area = Size(areaWidth, areaHeight)
        // The ring's centre line, as far out as the gap plus half the stroke
        val grow = gap.toPx() + stroke / 2f
        val outline = ringOutline(area, grow)
        translate(areaInset - grow, areaInset - grow) {
            drawOutline(outline, color = color, alpha = visible, style = Stroke(width = stroke))
        }
    }

    /** The shape of [area] grown by [grow] on every side; rounded corners grow too, so the ring stays concentric. */
    private fun DrawScope.ringOutline(area: Size, grow: Float): Outline {
        val current = shape
        val ringSize = Size(area.width + grow * 2f, area.height + grow * 2f)
        val grown = if (current is RoundedCornerShape) {
            RoundedCornerShape(
                topStart = current.topStart.toPx(area, this) + grow,
                topEnd = current.topEnd.toPx(area, this) + grow,
                bottomEnd = current.bottomEnd.toPx(area, this) + grow,
                bottomStart = current.bottomStart.toPx(area, this) + grow,
            )
        } else {
            current
        }
        return grown.createOutline(ringSize, layoutDirection, this)
    }
}

/**
 * AniTenshi: the focus halo drawn just inside the edges of the element, without enlarging it: for rows as wide as
 * the screen, where a ring outside would be cut away or covered by the next row.
 */
fun Modifier.focusHaloInside(
    shape: Shape = RoundedCornerShape(12.dp),
    color: Color = FocusHaloDefaults.Gold,
): Modifier = focusHalo(
    shape = shape,
    color = color,
    scale = 1f,
    inset = FocusHaloDefaults.Gap + FocusHaloDefaults.StrokeWidth,
)

/**
 * AniTenshi: the tap ripple without the grey layer on the element in focus, for elements with a focus halo: the halo
 * already shows the focus, and the grey layer would also cover the title under the cover. Taps ripple as before.
 */
val FocusHaloRipple: IndicationNodeFactory = NoFocusRippleFactory

private object NoFocusRippleFactory : IndicationNodeFactory {
    private val ripple = ripple()

    override fun create(interactionSource: InteractionSource): DelegatableNode =
        NoFocusRippleNode(interactionSource, ripple)

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = System.identityHashCode(this)
}

private class NoFocusRippleNode(
    private val source: InteractionSource,
    ripple: IndicationNodeFactory,
) : DelegatingNode() {
    private val withoutFocus = MutableInteractionSource()

    init {
        delegate(ripple.create(withoutFocus))
    }

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { if (it !is FocusInteraction) withoutFocus.emit(it) }
        }
    }
}
