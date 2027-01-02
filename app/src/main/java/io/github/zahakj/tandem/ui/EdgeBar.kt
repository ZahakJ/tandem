package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.data.LiveLook
import io.github.zahakj.tandem.data.Look

/*
 * The icon grid's bar as part of the screen's edge, beside the floating one: a thin rail along the whole edge that widens
 * into a tray under what the bar holds, and at the foot into a rest in each corner for X and Y. One piece, one curve.
 *
 * At the top only the tray comes out. The name and the clock beside it change their length with every step, so a rest
 * under them would never stand still; they stay on the wallpaper, clear of the rail, and nothing in the strip moves.
 *
 * It lies behind what is there already: focus, keys, menus and the highlight are the bar's and the dock's own.
 */
internal object EdgeBar {
    const val EDGE = "edge"
    const val FLOATING = "floating"

    /** The tools at the top stand in it. Only the icon grid has it; another home keeps its floating bar. */
    fun tools(look: Look): Boolean = look.homeLayout == "grid" && look.barStyle == EDGE

    fun dock(look: Look): Boolean = look.homeLayout == "grid" && look.dockStyle == EDGE

    /** The same of the look in use, read no wider than these two values. */
    fun tools(look: LiveLook): Boolean = look.homeLayout == "grid" && look.barStyle == EDGE
    fun dock(look: LiveLook): Boolean = look.homeLayout == "grid" && look.dockStyle == EDGE

    /** The dock at the top: tools, apps and both corners in one edge there, with nothing above it (EdgeTop.kt). */
    fun top(look: Look): Boolean = dock(look) && look.dockTop
    fun top(look: LiveLook): Boolean = dock(look) && look.dockTop
    val StripDepth = 54.dp
    private val StripRail = 15.dp
    val StripEase = 26.dp

    /** How far the tray comes out: at the top a little under the strip's icons, at the foot over the dock's. */
    val TopDepth = 41.dp
    val FootDepth = 58.dp
    /** The rests are lower: the dock is what the bar is for. */
    val RestDepth = 42.dp
    /** Just clear of Pip, who sits in the strip. */
    val TopRail = 2.dp
    val FootRail = 5.dp
    private val Ease = 24.dp
    private val TopEase = 18.dp
    /** Beside the tools, in the tray; and what the name and the readouts keep from the tools for its curve. */
    val TopPad = 8.dp
    val TopClear = 32.dp

    /**
     * The outline in [w], hanging from y 0: [out] deep for [tray] in the middle, [depth] for [left] and [right] in the
     * corners (0: none), [rail] elsewhere. The closer two of them stand, the shallower the dip between them, until there is
     * one step from the corner up to the tray. It begins and ends [past] the sides, so that its line never runs down them.
     */
    fun outline(path: Path, w: Float, depth: Float, rail: Float, tray: Float, left: Float, right: Float, ease: Float, out: Float = depth, past: Float = 0f) {
        path.reset()
        val a = (w - tray) / 2f
        val b = (w + tray) / 2f
        val tall = tray > 0f && out > rail
        val l = if (left > 0f) depth else rail
        val r = if (right > 0f) depth else rail
        // With little room between them a rest gives the step some of its own.
        fun give(wide: Float, gap: Float) = if (wide <= 0f) 0f else minOf(wide, ease * 0.4f * (1f - open(gap, ease)))
        path.moveTo(-past, 0f)
        path.lineTo(-past, l)
        if (tall) {
            path.between(left - give(left, a - left), l, a, out, rail, ease)
            path.between(b, out, w - right + give(right, w - right - b), r, rail, ease)
        } else path.between(left, l, w - right, r, rail, ease)
        path.lineTo(w + past, r)
        path.lineTo(w + past, 0f)
        path.close()
    }

    /** How much of the dip there is room for, 0 to 1, between two parts [gap] apart: none where it would be a notch. */
    private fun open(gap: Float, ease: Float): Float = ((gap / ease - 2.1f) / 1.1f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    /** How deep it is between two parts, [d1] and [d2] deep, that stand [gap] apart. */
    fun dip(gap: Float, d1: Float, d2: Float, rail: Float, ease: Float): Float {
        if (d1 <= rail || d2 <= rail) return rail
        return minOf(d1, d2).let { it + (rail - it) * open(gap, ease) }
    }

    /** From [from], [d1] deep, along the dip to [to], [d2] deep. The two curves share the room by how far each goes. */
    private fun Path.between(from: Float, d1: Float, to: Float, d2: Float, rail: Float, ease: Float) {
        val gap = (to - from).coerceAtLeast(ease * 0.6f)
        val low = dip(gap, d1, d2, rail, ease)
        val down = d1 - low
        val up = d2 - low
        if (down > 0f) back(from, low, d1, minOf(ease, gap * down / (down + up)))
        if (up > 0f) out(to, low, d2, minOf(ease, gap * up / (down + up)))
    }

    /** From the rail out to full depth at [x], and from there back to it. */
    private fun Path.out(x: Float, rail: Float, depth: Float, ease: Float) { lineTo(x - ease, rail); cubicTo(x - ease * 0.45f, rail, x - ease * 0.55f, depth, x, depth) }
    private fun Path.back(x: Float, rail: Float, depth: Float, ease: Float) { lineTo(x, depth); cubicTo(x + ease * 0.55f, depth, x + ease * 0.45f, rail, x + ease, rail) }

    /** [now]'s outline at the top or the [foot], in px. */
    internal class Shape(density: Density, foot: Boolean, private val now: Now, whole: Boolean = false, private val out: () -> Float) {
        private val full = with(density) { (if (whole) StripDepth else if (foot) FootDepth else TopDepth).toPx() }
        private val rest = with(density) { (if (whole) StripDepth else RestDepth).toPx() }
        private val rail = with(density) { (if (whole) StripRail else if (foot) FootRail else TopRail).toPx() }
        private val ease = with(density) { (if (whole) StripEase else ease(foot)).toPx() }

        /** Into [path], [w] wide. [more]: that much bigger all round, for what stands on it and its shade. */
        fun put(path: Path, w: Float, past: Float, more: Float = 0f) {
            val o = out().coerceIn(0f, 1f)
            val small = 1f - 0.45f * now.tucked().coerceIn(0f, 1f)
            val tray = now.tray * small * (0.6f + 0.4f * o)
            outline(
                path, w, rail + (rest - rail) * now.rests().coerceIn(0f, 1f) + more, rail + more, if (tray > 0f) tray + more * 2 else 0f,
                now.left, now.right, ease, rail + (full * small - rail) * o + more, past,
            )
        }
    }

    /** What the bar is at this moment, in px and read while drawing: a longer dock or a rest that goes draws it again, no more. */
    @Stable
    class Now {
        var tray by mutableFloatStateOf(0f)
        var left by mutableFloatStateOf(0f)
        var right by mutableFloatStateOf(0f)
        /** How far the dock is tucked away (Auto-hide), 0 to 1. */
        var tucked by mutableStateOf<() -> Float>({ 0f })
        /** How far the two rests are out, 0 to 1: back in the rail while the hints on them are away. */
        var rests by mutableStateOf<() -> Float>({ 1f })
    }

    fun ease(foot: Boolean): Dp = if (foot) Ease else TopEase
}

/** Where the edge lies, for a swap that takes the home apart (SwapFx.kt): it leaves whole, over the side it stands on. */
internal class EdgeCut(val foot: Boolean, private val density: Density, private val shape: EdgeBar.Shape) {
    var at: LayoutCoordinates? = null

    /** Its outline on the screen with what stands on it, and its box; null when it isn't there. */
    fun take(): Pair<Path, androidx.compose.ui.geometry.Rect>? {
        val c = at?.takeIf { it.isAttached } ?: return null
        val more = with(density) { 8.dp.toPx() }
        val p = c.positionInRoot()
        val w = c.size.width.toFloat()
        val h = c.size.height.toFloat()
        val path = Path().also { shape.put(it, w, 0f, more) }
        path.transform(Matrix().apply { translate(p.x, if (foot) p.y + h else p.y); scale(1f, if (foot) -1f else 1f) })
        return path to androidx.compose.ui.geometry.Rect(p.x, if (foot) p.y - more else p.y, p.x + w, if (foot) p.y + h else p.y + h + more)
    }
}

/** The edge itself, as wide as its place, at the screen's top or [foot]. [out]: how far its tray has come out of the rail. */
@Composable
internal fun EdgeGround(now: EdgeBar.Now, foot: Boolean, modifier: Modifier = Modifier, whole: Boolean = false, out: () -> Float = { 1f }) {
    val fill = Palette.Card.copy(alpha = 1f)
    val dark = Themes.live.dark
    val line = Palette.Text.copy(alpha = if (dark) 0.16f else 0.1f)
    val step = StudioStep.of[LocalScreenSlot.current.ordinal]
    val density = androidx.compose.ui.platform.LocalDensity.current
    val comes by androidx.compose.runtime.rememberUpdatedState(out)
    val shape = remember(density, foot, now, whole) { EdgeBar.Shape(density, foot, now, whole) { comes() } }
    val cut = remember(shape) { EdgeCut(foot, density, shape) }
    // The other screen's home has its own before this one goes.
    DisposableEffect(cut) { SwapFx.edges[foot] = cut; onDispose { if (SwapFx.edges[foot] === cut) SwapFx.edges.remove(foot) } }
    Spacer(modifier.fillMaxWidth().height(if (whole) EdgeBar.StripDepth else if (foot) EdgeBar.FootDepth else EdgeBar.TopDepth).onPlaced { cut.at = it }.drawWithCache {
        val path = Path()
        val over = 32.dp.toPx()
        val edge = Stroke(1.dp.toPx())
        val drop = 1.2.dp.toPx()
        val shade = Color.Black.copy(alpha = if (dark) 0.07f else 0.028f)
        onDrawBehind {
            // With the home drawn smaller beside the Studio it still runs to both the screen's sides, and past them.
            val v = step.scale()
            val side = (if (v < 0.9995f) size.width * (1f / v - 1f) else 0f) + edge.width * 2
            shape.put(path, size.width, side)
            scale(1f, if (foot) -1f else 1f) {
                for (i in 4 downTo 1) translate(0f, i * drop) { drawPath(path, shade) }
                drawPath(path, fill)
                drawPath(path, line, style = edge)
                // What slides in with the strip, or swings a little, never shows a gap at the edge: more of it past the
                // screen, which the smaller home beside the Studio would show as a band.
                val past = if (v < 0.9995f) 0f else over
                drawRect(fill, Offset(-side, -past), Size(size.width + side * 2, past + edge.width))
            }
        }
    })
}

/** The edge in a small picture of the home, [u] its unit: the rail, the tray and, at the foot, the two rests. */
internal fun DrawScope.miniEdge(t: ThemeSpec, u: Float, foot: Boolean, tray: Float, whole: Boolean = false) {
    val path = Path()
    val rest = if (foot || whole) 13 * u else 0f
    EdgeBar.outline(path, size.width, (if (foot && !whole) 13 else 15) * u, (if (whole) 4f else 2f) * u, tray, rest, rest, 8 * u, (if (foot && !whole) 17 else 15) * u, past = 2 * u)
    clipRect { scale(1f, if (foot) -1f else 1f) { drawPath(path, t.card); drawPath(path, t.text.copy(alpha = 0.4f), style = Stroke(1.2f * u)) } }
}

/** Bar style's picture: the middle of the grid's top edge, near enough to see whether the tools float or stand in it. */
@Composable
internal fun BarStyleScene(edge: Boolean) {
    val t = Themes.live
    val ids = SystemBar.shownIds().ifEmpty { SystemBar.ids }.take(4)
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().background(t.background).clipToBounds().drawBehind {
            val u = size.width / 100f
            if (edge) miniEdge(t, u * 1.1f, foot = false, tray = (ids.size * 13 + 1) * u)
            // The first icons of the grid under it.
            val side = 18 * u
            for (i in 0 until 4) drawRoundRect(t.accents[(i + 1) % t.accents.size].copy(alpha = 0.5f), Offset(6.5f * u + i * 23 * u, 23 * u), Size(side, side), CornerRadius(5 * u))
        },
    ) {
        val u = maxWidth / 100f
        Row(Modifier.align(Alignment.TopCenter).offset(y = if (edge) 2.5f * u else 4 * u).height(11 * u), horizontalArrangement = Arrangement.spacedBy(2.5f * u), verticalAlignment = Alignment.CenterVertically) {
            for (id in ids) BarButton(id, 10.5f * u)
        }
    }
}

private operator fun Int.times(d: Dp): Dp = d * this
private operator fun Float.times(d: Dp): Dp = d * this
