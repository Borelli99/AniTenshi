package tachiyomi.presentation.core.util

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalRippleThemeConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.RippleDefaults
import androidx.compose.material3.RippleThemeConfiguration
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidatePlacement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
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

    val StrokeWidth = 4.dp
    val Gap = 3.dp
    const val SCALE = 1.06f

    /** Night blue on both sides of the ring, so it stands out on light and yellow pictures too. */
    internal val Edge = Color(0xFF100B2C)
    internal val EdgeWidth = 1.5.dp
}

/**
 * How much an element of [width] x [height] is enlarged when [scale] is asked: never more than [room] on each side,
 * up to the middle of its ring. A button as wide as the page came out of the ring at both ends.
 */
internal fun haloScale(scale: Float, width: Float, height: Float, room: Float): Float {
    val longest = maxOf(width, height)
    if (scale <= 1f || longest <= 0f) return scale
    return minOf(scale, 1f + room.coerceAtLeast(0f) * 2f / longest)
}

/**
 * AniTenshi: draws the gold focus halo around this element while it has the focus, and enlarges it a little.
 * Put it before the clip and the clickable of the element, so the ring is not cut away.
 *
 * For a card with a cover on top and its title below, give [coverRatio] (width / height of the cover): the ring
 * goes around the cover only, while the whole card is the focused element. [inset] is the room between the edge of
 * the element and the cover (or the ringed area), when the element has a padding around it. [fill] is how much of the
 * halo's color covers the ringed area, from 0 to 1.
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
    fill: Float = 0f,
): Modifier = this then FocusHaloElement(shape, color, scale, strokeWidth, gap, coverRatio, inset, fill)

private data class FocusHaloElement(
    val shape: Shape,
    val color: Color,
    val scale: Float,
    val strokeWidth: Dp,
    val gap: Dp,
    val coverRatio: Float,
    val inset: Dp,
    val fill: Float,
) : ModifierNodeElement<FocusHaloNode>() {
    override fun create() = FocusHaloNode(shape, color, scale, strokeWidth, gap, coverRatio, inset, fill)

    override fun update(node: FocusHaloNode) {
        node.shape = shape
        node.color = color
        node.scale = scale
        node.strokeWidth = strokeWidth
        node.gap = gap
        node.coverRatio = coverRatio
        node.inset = inset
        node.fill = fill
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
    var fill: Float,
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
                // A layer of its own, so the enlargement (see draw) doesn't draw the content again at every frame
                placeable.placeWithLayer(0, 0, zIndex)
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val visible = visibleProgress()
        if (visible <= 0f) {
            drawContent()
            return
        }
        val stroke = strokeWidth.toPx()
        // The area the ring goes around: the whole element, or the cover at its top
        val areaInset = inset.toPx()
        val areaWidth = size.width - areaInset * 2f
        val areaHeight = if (coverRatio > 0f) areaWidth / coverRatio else size.height - areaInset * 2f
        // The ring's centre line, as far out as the gap plus half the stroke
        val grow = gap.toPx() + stroke / 2f
        // Enlarged only as drawn, from the centre of that area. With the size of a layer the element would be larger
        // for the arrows too, and from a cover the arrow down went to the one beside it if its title was longer.
        val enlarged = haloScale(scale, areaWidth, areaHeight, room = grow)
        scale(1f + (enlarged - 1f) * visible, pivot = Offset(size.width / 2f, areaInset + areaHeight / 2f)) {
            this@draw.drawContent()
        }
        val area = Size(areaWidth, areaHeight)
        val outline = ringOutline(area, grow)
        translate(areaInset - grow, areaInset - grow) {
            if (fill > 0f) drawOutline(outline, color = color, alpha = visible * fill)
            drawOutline(
                outline = outline,
                color = FocusHaloDefaults.Edge,
                alpha = visible,
                style = Stroke(width = stroke + FocusHaloDefaults.EdgeWidth.toPx() * 2f),
            )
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
 * the screen, where a ring outside would be cut away or covered by the next row. The row also gets lighter.
 */
fun Modifier.focusHaloInside(
    shape: Shape = RoundedCornerShape(12.dp),
    color: Color = FocusHaloDefaults.Gold,
): Modifier = focusHalo(
    shape = shape,
    color = color,
    scale = 1f,
    inset = FocusHaloDefaults.Gap + FocusHaloDefaults.StrokeWidth,
    fill = 0.14f,
)

/**
 * AniTenshi: the focus halo of a button in a bar as tall as the button (the player's pills): a ring outside it crossed
 * the edge of the bar. This one stays inside, round for an icon and as long as the text for a text.
 */
fun Modifier.focusHaloInBar(color: Color = FocusHaloDefaults.Gold): Modifier = focusHalo(
    shape = BarRingShape,
    color = color,
    scale = 1f,
    gap = -(FocusHaloDefaults.StrokeWidth + FocusHaloDefaults.EdgeWidth + BarRingMargin),
)

/**
 * AniTenshi: the focus halo of a button that is wider than its icon, as those that share the width of a bar: a circle
 * around the icon.
 */
fun Modifier.focusHaloAroundIcon(): Modifier = focusHalo(
    shape = MiddleCircle,
    scale = 1f,
    gap = -FocusHaloDefaults.StrokeWidth / 2,
    fill = 0.14f,
)

/** Between the ring of a button and the edge of its bar. */
private val BarRingMargin = 2.dp

/** For the ring around a line of text: more room at its ends, where the letters start, than towards the other lines. */
internal val TextRingShape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val room = with(density) { 4.dp.toPx() }
        val corner = with(density) { 9.dp.toPx() }
        return Outline.Rounded(RoundRect(Rect(-room, 0f, size.width + room, size.height), CornerRadius(corner)))
    }
}

/** As tall as the element, in the middle of its width. */
private val MiddleCircle = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val left = (size.width - size.height) / 2f
        return Outline.Rounded(
            RoundRect(Rect(left, 0f, left + size.height, size.height), CornerRadius(size.height / 2f)),
        )
    }
}

/** Round ends, and never narrower than tall: the buttons of a bar are, and their ring would be an oval. */
private val BarRingShape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val width = maxOf(size.width, size.height)
        val left = (size.width - width) / 2f
        return Outline.Rounded(
            RoundRect(Rect(left, 0f, left + width, size.height), CornerRadius(size.height / 2f)),
        )
    }
}

/**
 * AniTenshi: the tap ripple alone, for elements with a focus halo: the halo already shows the focus, and the ring of
 * [TelevisionFocusRing] or Material's grey layer would be drawn over it. Taps ripple as before.
 */
val FocusHaloRipple: IndicationNodeFactory = ripple(enableFocusIndication = false)

/** As [FocusHaloRipple], for Material's own components (Surface, buttons) with a focus halo. */
@Composable
fun FocusHaloOnly(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalRippleThemeConfiguration provides RippleDefaults.OpacityFocusThemeConfiguration,
        content = content,
    )
}

/**
 * AniTenshi: on a TV, every element without a focus halo of its own shows the selection of the remote control with two
 * lines inside its edges, one in the text color and one in the background color, so one of them stands out on any
 * color. Material's thin grey layer could hardly be seen from the sofa, least of all on the gold buttons.
 */
@Composable
fun TelevisionFocusRing(content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val outer = colors.onSurface
    val inner = colors.surface
    CompositionLocalProvider(
        LocalRippleThemeConfiguration provides TelevisionRingTheme,
        LocalRippleConfiguration provides remember(outer, inner) {
            RippleConfiguration(
                focus = RippleConfiguration.Focus.InsetRing(outerStrokeColor = outer, innerStrokeColor = inner),
            )
        },
        LocalIndication provides TelevisionIndication,
        content = content,
    )
}

private val TelevisionRingTheme = RippleThemeConfiguration(
    RippleThemeConfiguration.Focus.InsetRing(
        outerStrokeInset = 0.dp,
        outerStrokeWidth = 3.dp,
        innerStrokeInset = 3.dp,
        innerStrokeWidth = 3.dp,
    ),
)

/** Elements that are not Material's don't tell their shape: round ends for the low ones (pills), else round corners. */
private val TelevisionIndication = ripple(
    focusRingShape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
            val low = with(density) { size.height <= 52.dp.toPx() }
            val radius = if (low) size.minDimension / 2f else with(density) { 12.dp.toPx() }
            return RoundedCornerShape(radius).createOutline(size, layoutDirection, density)
        }
    },
)
