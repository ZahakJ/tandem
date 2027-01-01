package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/*
 * Edges and room, in one place (see docs/UI-RULES.md).
 *
 * A highlighted FocusCard reaches past its own bounds: it grows by up to MaxFocusGrowth in total (7 dp a side on
 * a square tile, more vertically on a tall one), lifts 4 dp (7 dp in the Lift style) and casts a glow 10-14 dp
 * deep. The ring is drawn inside the card, so it never adds to that. Containers leave [FocusRoom] for it on the
 * edges where a card can sit, and every scrolling container fades its content out at an edge that has more
 * behind it ([fadingEdges]) instead of cutting cards in half.
 */

/** Room to leave above and below focusable items: growth (7) + lift (4-7) + the top of the glow. */
val FocusRoom = 20.dp

/** Room to leave beside focusable items in a horizontal row. */
val FocusRoomSide = 16.dp

/** How far a row of the home fades out at its ends while the Studio is open (the home stands smaller in the screen). */
val StudioRowFade = 56.dp

/** The same at a row's very start, short of its first card. */
val StudioRowLead = 12.dp

/** How far a scrolling container fades out at an edge with more content behind it. */
val FadeEdge = 22.dp

/** The gap every popup keeps from the screen's edges. */
val PanelMargin = 16.dp

/** The least inner padding between a container's edge and any text in it. */
val TextInset = 12.dp

/**
 * Fades a scrolling container's content out at the edges where more content is waiting (an alpha mask, so the
 * backdrop shows through), instead of a hard cut. The fade comes and goes as the list reaches its ends, so a list
 * at rest shows its first item whole. Put it on the scrolling container itself.
 */
@Composable
fun Modifier.fadingEdges(state: ScrollableState, horizontal: Boolean = false, length: Dp = FadeEdge, dpad: Boolean = true, snaps: Boolean = false): Modifier =
    fadingEdges(rememberEdgeFade(state, horizontal, length)).let { if (dpad) it.lazyDpad(state, snaps) else it }

/** What [fadingEdges] fades by now, for something drawn over the container that has to end where its content does (TravelRing.kt). */
@androidx.compose.runtime.Stable
class EdgeFade internal constructor(val horizontal: Boolean, val length: Dp, val lead: Dp, val start: () -> Float, val end: () -> Float)

internal fun Modifier.fadingEdges(fade: EdgeFade): Modifier = edgeFade(fade.horizontal, fade.length, fade.start, fade.end, fade.lead)

@Composable
internal fun rememberEdgeFade(state: ScrollableState, horizontal: Boolean = false, length: Dp = FadeEdge): EdgeFade {
    val start = animateFloatAsState(if (state.canScrollBackward) 1f else 0f, Motion.timed(180), label = "fade-start")
    // Not over a last item that shows whole: only padding is under it.
    val more by remember(state) { derivedStateOf { state.canScrollForward && !(state is LazyListState && state.showsLastWhole()) } }
    val end = animateFloatAsState(if (more) 1f else 0f, Motion.timed(180), label = "fade-end")
    // Every lazy list and grid that scrolls with faded edges also steps Up and Down onto lines not laid out yet
    // (LazyDpad.kt); [dpad] false for one that moves its focus itself (the icon grid's slots).
    // Beside the Studio the home is drawn smaller, and a row ends inside the screen: it fades out over a longer
    // stretch there, as it would run on past the screen's edge.
    val long = if (horizontal && StudioStep.of[LocalScreenSlot.current.ordinal].moving) maxOf(length, StudioRowFade) else length
    // At its very start nothing is behind it, but a highlighted card's glow still ends where the row does: a short fade.
    val stepping = long != length && state is LazyListState
    return EdgeFade(horizontal, long, if (stepping && !state.canScrollBackward) StudioRowLead else long, { if (stepping && !state.canScrollBackward) 1f else start.value }, { end.value })
}

/** A card of [grid] of which only a thin strip would show at the lower edge stays away until there is enough of it to be a card. */
internal fun Modifier.noSliver(grid: LazyGridState, key: Any): Modifier = graphicsLayer { alpha = shownOf(grid, key, density) }
    // What isn't drawn takes no tap either; a drag that begins on it still scrolls.
    .pointerInput(grid, key) {
        awaitPointerEventScope {
            while (true) for (c in awaitPointerEvent(PointerEventPass.Initial).changes) if (c.changedToDown() && shownOf(grid, key, density) == 0f) c.consume()
        }
    }

/** How much of [noSliver]'s card is there: none while less than 36 dp of it would be in view, all from 46 dp on. */
private fun shownOf(grid: LazyGridState, key: Any, density: Float): Float {
    val info = grid.layoutInfo
    val at = info.visibleItemsInfo.firstOrNull { it.key == key } ?: return 1f
    return (((info.viewportEndOffset - at.offset.y) / density - 36f) / 10f).coerceIn(0f, 1f)
}

/**
 * The mask behind [fadingEdges]: [start] and [end] (0..1) say how strongly each edge fades (a row's start is its
 * right edge in right to left). Read in the draw phase, so a changing fade never recomposes; the offscreen layer is
 * only used while something is fading.
 */
fun Modifier.edgeFade(horizontal: Boolean, length: Dp, start: () -> Float, end: () -> Float, lead: Dp = length): Modifier =
    graphicsLayer {
        compositingStrategy = if (start() > 0.001f || end() > 0.001f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }.drawWithContent {
        drawContent()
        // A row's start is its right edge in right to left.
        val flip = horizontal && rtl
        val s = if (flip) end() else start()
        val e = if (flip) start() else end()
        val px = length.toPx()
        val main = if (horizontal) size.width else size.height
        val len = minOf(px, main / 3f)
        if (len <= 0f) return@drawWithContent
        if (s > 0.001f) {
            // The first edge in reading order may have a length of its own ([lead]).
            val own = if (flip) len else minOf(lead.toPx(), main / 3f)
            val brush = if (horizontal) Brush.horizontalGradient(0f to Color.Black.copy(alpha = 1f - s), 1f to Color.Black, startX = 0f, endX = own)
            else Brush.verticalGradient(0f to Color.Black.copy(alpha = 1f - s), 1f to Color.Black, startY = 0f, endY = own)
            drawRect(brush, Offset.Zero, if (horizontal) Size(own, size.height) else Size(size.width, own), blendMode = BlendMode.DstIn)
        }
        if (e > 0.001f) {
            val at = main - len
            val brush = if (horizontal) Brush.horizontalGradient(0f to Color.Black, 1f to Color.Black.copy(alpha = 1f - e), startX = at, endX = main)
            else Brush.verticalGradient(0f to Color.Black, 1f to Color.Black.copy(alpha = 1f - e), startY = at, endY = main)
            drawRect(
                brush, if (horizontal) Offset(at, 0f) else Offset(0f, at),
                if (horizontal) Size(len, size.height) else Size(size.width, len), blendMode = BlendMode.DstIn,
            )
        }
    }

/**
 * Lets a scrolling row reach [horizontal] past its slot on both sides (its content padded back in by the same), so
 * a highlighted card at the row's start or end has room to grow and glow inside the row's clip, while the cards
 * still line up with everything else at rest.
 */
fun Modifier.bleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    val extra = horizontal.roundToPx()
    val wide = if (constraints.hasBoundedWidth) constraints.maxWidth + 2 * extra else constraints.maxWidth
    val placeable = measurable.measure(constraints.copy(minWidth = (constraints.minWidth + 2 * extra).coerceAtMost(wide), maxWidth = wide))
    val width = (placeable.width - 2 * extra).coerceIn(constraints.minWidth, constraints.maxWidth)
    layout(width, placeable.height) { placeable.place(-extra, 0) }
}

/** A soft shadow under text that sits on artwork, so it reads without a dark band behind it. */
fun TextStyle.onArt(): TextStyle = copy(shadow = ArtBaseShadow)

/**
 * [onArt] for words in the theme's own colours: the dark shadow under a dark theme's light words; around a light theme's
 * dark words a soft halo of the ground, as a dark shadow under dark words only smudges them.
 */
fun TextStyle.onArtInk(): TextStyle = if (Themes.live.dark) onArt() else halo(0f, 10f)

/** [onArt]'s shadow growing with the art's brightness behind ([artShadow], [artText]): [onArt] itself at 0. */
fun TextStyle.onArt(need: Float, maxBlurPx: Float): TextStyle = if (need <= 0f) onArt() else copy(shadow = artShadow(need, ArtBaseShadow, maxBlurPx))

private val ArtBaseShadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1.5f), 8f)

/**
 * The area a popup may use: the whole screen less [PanelMargin] on every side, centred. [content] gets the room as
 * constraints (maxHeight), so a panel can size its scrolling part to fit instead of running off the screen.
 */
@Composable
fun PopupRoom(content: @Composable BoxWithConstraintsScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(PanelMargin), contentAlignment = Alignment.Center, content = content)
}

/**
 * Lays [content] out at its natural size and, when that is bigger than the space it gets, scales it down (keeping
 * its shape) until it fits whole, placed by [alignment]. It never scales up. For small places that change size, like
 * widgets on the icon grid, so a line that would not fit shrinks a little instead of being cut. With [wrap], text
 * may wrap at the width it gets and only the height is scaled to fit; without it every line keeps its whole width.
 * Weighted children don't work inside it without [wrap] (the width is unbounded).
 */
@Composable
fun ShrinkToFit(modifier: Modifier = Modifier, alignment: Alignment = Alignment.Center, wrap: Boolean = false, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val loose = if (wrap && constraints.hasBoundedWidth) Constraints(maxWidth = constraints.maxWidth) else Constraints()
        val placeables = measurables.map { it.measure(loose) }
        val w = placeables.maxOfOrNull { it.width } ?: 0
        val h = placeables.maxOfOrNull { it.height } ?: 0
        // As big as the content, within the constraints: a fixed size (fillMaxSize, size) shows it scaled inside.
        val boxW = if (constraints.hasBoundedWidth) w.coerceIn(constraints.minWidth, constraints.maxWidth) else w.coerceAtLeast(constraints.minWidth)
        val boxH = if (constraints.hasBoundedHeight) h.coerceIn(constraints.minHeight, constraints.maxHeight) else h.coerceAtLeast(constraints.minHeight)
        layout(boxW, boxH) {
            for (p in placeables) {
                val scale = minOf(1f, if (p.width > 0) boxW.toFloat() / p.width else 1f, if (p.height > 0) boxH.toFloat() / p.height else 1f)
                val shown = IntSize((p.width * scale).roundToInt(), (p.height * scale).roundToInt())
                val at = alignment.align(shown, IntSize(boxW, boxH), layoutDirection)
                p.placeWithLayer(at.x, at.y) { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) }
            }
        }
    }
}

/**
 * A name on a tile: it may run over [maxLines] lines, but never breaks inside a word. When its longest word is wider
 * than the tile, or the name needs more lines, the whole name shrinks (down to [minScale] of [style]'s size) until
 * it fits; only then is it cut.
 */
@Composable
fun NameText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxLines: Int = 2,
    minScale: Float = 0.7f,
    onTextLayout: (androidx.compose.ui.text.TextLayoutResult) -> Unit = {},
) {
    val measurer = rememberTextMeasurer()
    // Measured as Text draws it: with what the place it stands in adds to the style (its font).
    val whole = androidx.compose.material3.LocalTextStyle.current.merge(style)
    BoxWithConstraints(modifier) {
        val room = constraints.maxWidth
        val bounded = constraints.hasBoundedWidth
        val fitted = remember(text, whole, room, bounded, maxLines) {
            fun at(scale: Float) = if (scale >= 1f) whole else whole.copy(
                fontSize = whole.fontSize * scale,
                lineHeight = if (whole.lineHeight.type == androidx.compose.ui.unit.TextUnitType.Sp) whole.lineHeight * scale else whole.lineHeight,
                letterSpacing = if (whole.letterSpacing.type == androidx.compose.ui.unit.TextUnitType.Sp) whole.letterSpacing * scale else whole.letterSpacing,
            )
            val words = text.split(' ')
            fun widest(scale: Float) = words.maxOf { measurer.measure(it, at(scale), maxLines = 1, softWrap = false).size.width }
            var scale = 1f
            // Measured again at each size: type does not shrink in exact step with its size.
            if (bounded) repeat(4) {
                val w = widest(scale)
                if (w > room && w > 0 && scale > minScale) scale = maxOf(minScale, scale * room / w * 0.98f)
            }
            // Then a little smaller still while the name runs past its lines.
            if (bounded) while (scale > minScale && measurer.measure(text, at(scale), maxLines = maxLines, constraints = androidx.compose.ui.unit.Constraints(maxWidth = room)).hasVisualOverflow) scale = maxOf(minScale, scale - 0.05f)
            at(scale)
        }
        Text(text, style = fitted, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, onTextLayout = onTextLayout)
    }
}

/** One centred line: [text], or [shorter] where that doesn't fit whole. */
@Composable
fun EitherText(text: String, shorter: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) = Layout(
    { for (t in listOf(text, shorter)) Text(t, style = style, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }, modifier,
) { measurables, constraints ->
    val whole = measurables[0].measure(Constraints())
    val p = if (whole.width <= constraints.maxWidth) whole else measurables[1].measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(p.width.coerceIn(constraints.minWidth, constraints.maxWidth), p.height) { p.place((constraints.minWidth - p.width).coerceAtLeast(0) / 2, 0) }
}

/**
 * One line of text that shrinks (down to [minScale] of [style]'s size) to fit the width it gets, and only then ends
 * in "…": for labels in tight places (chips, value pills, button hints, quick tiles) where a longer translation must
 * not be cut while a slightly smaller size would show it whole. A plain layout (no subcomposition), so it works
 * where a parent asks for intrinsic sizes (a settings row's label and control, a segmented track).
 */
@Composable
fun FitText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    minScale: Float = 0.75f,
) {
    Layout(
        {
            // Measured, never placed: the text's natural one-line width.
            Text(text, style = style, maxLines = 1, softWrap = false)
            Text(text, style = style, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        },
        modifier,
    ) { measurables, constraints ->
        val natural = measurables[0].measure(Constraints())
        val scale = if (constraints.hasBoundedWidth && natural.width > constraints.maxWidth && natural.width > 0)
            maxOf(minScale, constraints.maxWidth.toFloat() / natural.width) else 1f
        val inner = if (constraints.hasBoundedWidth) kotlin.math.ceil(constraints.maxWidth / scale).toInt() else Constraints.Infinity // up: a pixel less than it needs cuts the last letter
        val shown = measurables[1].measure(Constraints(maxWidth = inner))
        val sw = (shown.width * scale).roundToInt()
        val sh = (shown.height * scale).roundToInt()
        val w = sw.coerceIn(constraints.minWidth, constraints.maxWidth)
        val h = sh.coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(w, h) {
            // Scaled from its top-left corner, so placed by hand at the start side.
            val x = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) w - sw else 0
            shown.placeWithLayer(x, (h - sh) / 2) { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) }
        }
    }
}

/**
 * A one-line summary made of parts joined by " · " ("191 games · 9 systems · 12 GB"): shows as many whole parts
 * from the start as fit the width, instead of cutting the last one mid-word. Only a first part that doesn't fit on
 * its own shrinks a little (to 85 %), and only one still too long after that is ellipsized.
 */
@Composable
fun PartsText(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val measurer = rememberTextMeasurer()
    IntrinsicText(text, style, 1, modifier) { BoxWithConstraints {
        val maxW = constraints.maxWidth
        val shown = remember(text, style, maxW) {
            if (maxW == Constraints.Infinity) return@remember text to style
            fun width(s: String) = measurer.measure(s, style, maxLines = 1, softWrap = false).size.width
            val parts = text.split(" · ")
            var best = parts.first()
            for (k in 2..parts.size) {
                val candidate = parts.take(k).joinToString(" · ")
                if (width(candidate) <= maxW) best = candidate else break
            }
            val w = width(best)
            val fitted = if (w > maxW && w * 0.85f <= maxW) style.copy(fontSize = style.fontSize * (maxW.toFloat() / w * 0.98f)) else style
            best to fitted
        }
        Text(shown.first, style = shown.second, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    } }
}


/**
 * Text measured by [content] (which may subcompose, like BoxWithConstraints) that still answers intrinsic sizes, from
 * [text] itself. A parent that asks for them (a settings row sizing its label and control, a FlowRow) crashes on a
 * plain BoxWithConstraints ("intrinsic measurements of SubcomposeLayout"), which took Tandem down on 2026-11-26.
 */
@Composable
internal fun IntrinsicText(text: String, style: TextStyle, maxLines: Int, modifier: Modifier, content: @Composable () -> Unit) {
    val measurer = rememberTextMeasurer()
    val policy = remember(text, style, maxLines, measurer) {
        object : androidx.compose.ui.layout.MeasurePolicy {
            override fun androidx.compose.ui.layout.MeasureScope.measure(
                measurables: List<androidx.compose.ui.layout.Measurable>, constraints: Constraints,
            ): androidx.compose.ui.layout.MeasureResult {
                val p = measurables.firstOrNull()?.measure(constraints)
                return layout(p?.width ?: constraints.minWidth, p?.height ?: constraints.minHeight) { p?.place(0, 0) }
            }
            private fun oneLine(s: String) = measurer.measure(s, style, maxLines = 1, softWrap = false).size.width
            private fun tall(w: Int) = measurer.measure(
                text, style, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
                constraints = if (w == Constraints.Infinity || w <= 0) Constraints() else Constraints(maxWidth = w),
            ).size.height
            override fun androidx.compose.ui.layout.IntrinsicMeasureScope.maxIntrinsicWidth(
                measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>, height: Int,
            ) = oneLine(text)
            override fun androidx.compose.ui.layout.IntrinsicMeasureScope.minIntrinsicWidth(
                measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>, height: Int,
            ) = text.split(' ').filter { it.isNotBlank() }.maxOfOrNull { oneLine(it) } ?: 0
            override fun androidx.compose.ui.layout.IntrinsicMeasureScope.minIntrinsicHeight(
                measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>, width: Int,
            ) = tall(width)
            override fun androidx.compose.ui.layout.IntrinsicMeasureScope.maxIntrinsicHeight(
                measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>, width: Int,
            ) = tall(width)
        }
    }
    Layout(content, modifier, policy)
}
