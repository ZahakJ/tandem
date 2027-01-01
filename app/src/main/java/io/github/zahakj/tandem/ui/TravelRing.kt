package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/*
 * The travelling highlight (Settings › Look & feel › Motion › Travelling highlight). Instead of each tile drawing its
 * own ring, which pops off one tile and onto the next, one ring drawn over the whole grid springs from tile to tile,
 * overshooting a little and settling, and keeps its speed through a quick run of presses. The tile it lands on lifts
 * a little (IconTile).
 *
 * Cheap on purpose: the focused tile alone tells the ring where it is (its place on screen, kept while it is
 * focused), the ring is an offset from that place springing back to nothing, and the overlay reads both only while
 * drawing. Moving the highlight or scrolling the grid recomposes nothing; only the overlay redraws. While a tile it
 * is on scrolls, the ring rides along with it exactly. Off with Reduce motion and the Off animation style, where each
 * tile draws its own ring as before. The ring keeps the highlight's colour (the item's or the accent) and thickness.
 *
 * It belongs to its tile: where the grid cuts and fades its tiles (RingEdges) the ring is cut and faded as much, never
 * over the bar or the dock beside the grid, and with no tile left under it there is no ring.
 */

/**
 * The edges of the grid under a ring, the ones its tiles end at: the grid scrolls [horizontal]ly or down, and its content
 * fades out over [length] px at its start and end as strongly as [start] and [end] say (0..1, as in edgeFade). [before] and
 * [after]: how many px past the overlay's own start and end the grid draws. All read while drawing.
 */
internal class RingEdges(
    val horizontal: Boolean, val length: Float, val start: () -> Float, val end: () -> Float,
    val before: () -> Float = { 0f }, val after: () -> Float = { 0f },
)

@Stable
class TravelRing internal constructor(private val scope: CoroutineScope) {
    /**
     * The focused tile's place: its coordinates (read again while drawing, so a grid zooming or arriving under it
     * carries the ring along) and its box when it was last seen, in the overlay's coordinates (px).
     */
    private var place: LayoutCoordinates? = null
    private var target: Rect? = null
    /** Bumped when the focused tile moves (a scroll), so the overlay draws again: the only state the draw reads for it. */
    private var moved by mutableIntStateOf(0)
    private var hop = 0f
    /** How much the tile it is on grows about its middle once the highlight rests on it (1.1 for a tenth), the ring with it. */
    private var grow = 1f
    /** How much smaller the tile it is on is drawn while pressed (1 when it isn't), read as the ring is drawn. */
    private var dip: () -> Float = { 1f }
    private var key: String? = null
    var color by mutableStateOf(Color.White)
        private set
    private var corner by mutableFloatStateOf(0f)
    private var stroke by mutableFloatStateOf(1f)
    /** How far the ring still is from [target] (left, top, right, bottom), springing back to nothing. */
    private val lag = Animatable(Rect.Zero, Rect.VectorConverter)
    /** How far the tile is grown and lifted: 0 while a held direction passes over the tiles, 1 on the one it rests on. */
    private val swell = Animatable(1f)
    /** The tiles beside the one it rests on, making room for it. */
    internal val give = GiveWay(scope)
    /** 0 while no tile here has the highlight, 1 while one has. */
    private val shown = Animatable(0f)
    /** The overlay itself: the tiles' places are asked in its coordinates, where the ring is drawn. */
    internal var overlay: LayoutCoordinates? = null
    /** In the one-row view the ring keeps to the row (RowGlide.ring) and never travels: its box, in the overlay's coordinates. */
    internal var rail: (() -> Rect?)? = null
    /** What moves the tiles in their layers alone (the grid's zoom), read as the ring is drawn so that it goes along. */
    internal var along: () -> Unit = {}

    /**
     * Where [c] is in the overlay, before its own grow and lift. Asked of the overlay, not
     * worked out from two places in the window: those are in the window's px, and with the grid drawn smaller (a
     * scaled layer above both) they are not the overlay's own.
     */
    private fun boxOf(c: LayoutCoordinates): Rect {
        val o = overlay?.takeIf { it.isAttached } ?: return c.boxInRoot()
        val p = o.localPositionOf(c, Offset.Zero)
        // Both corners: while the tiles change size (the grid's zoom) it is drawn larger or smaller than it is laid out.
        val q = o.localPositionOf(c, Offset(c.size.width.toFloat(), c.size.height.toFloat()))
        return Rect(p.x, p.y, q.x, q.y)
    }

    /** [t] as its tile is drawn: grown about its middle and raised, as far as it has [swell]ed. */
    private fun drawn(t: Rect): Rect {
        val s = swell.value
        val more = (1f + (grow - 1f) * s) * dip() - 1f
        val x = t.width * more / 2f
        val y = t.height * more / 2f
        return Rect(t.left - x, t.top - y - hop * s, t.right + x, t.bottom + y - hop * s)
    }

    /**
     * Tile [key] has the highlight and is laid out at [at] (its coordinates before its own grow and lift), with this
     * [corner] radius, ring colour, [stroke] width, [hop] (how far it rises) and [grow]. Called when it takes the highlight
     * and whenever it moves while it has it. [passing]: a held direction only passes over it, it neither grows nor rises.
     * [dip]: how much smaller it is drawn while pressed, for the ring to give way with it.
     */
    fun report(key: String, at: LayoutCoordinates, corner: Float, color: Color, stroke: Float, hop: Float, grow: Float, passing: Boolean, dip: () -> Float) {
        val was = target?.let(::drawn)
        this.corner = corner
        this.color = color
        this.stroke = stroke
        this.hop = hop
        this.grow = grow
        this.dip = dip
        // A tile that is gone took the ring with it: the next one doesn't have it fly in from there.
        val there = place?.isAttached == true
        place = at
        target = boxOf(at)
        val to = drawn(target!!)
        moved++
        if (key == this.key && was != null) return
        this.key = key
        swell(!passing)
        if (!passing) give.rest(key)
        // From where the ring is drawn now, unless it was gone (the highlight came from the dock, say): then it
        // appears on the tile, never flying in from somewhere far.
        val from = was?.takeIf { there && shown.value > 0.05f && rail == null }?.let { w -> val l = offset(); Rect(w.left + l.left, w.top + l.top, w.right + l.right, w.bottom + l.bottom) }
        // Held, a press comes every few frames: on its usual spring the ring was a whole row behind all the way, between
        // two rows in most frames. It is quick then, and without the swing, so that it is round the tile.
        val held = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { io.github.zahakj.tandem.Selection.held }
        val velocity = if (held) Rect.Zero else lag.velocity
        val start = if (from == null) Rect.Zero else startOf(from, to, held)
        // Drawn from where it is at once; the spring takes over when its coroutine runs (a frame drawn in between
        // would show the ring on the new tile for an instant).
        pending = start
        scope.launch {
            lag.snapTo(start)
            if (pending === start) pending = null
            if (from != null) lag.animateTo(Rect.Zero, if (held) spring(1f, 10_000f) else Motion.focus(), initialVelocity = velocity)
        }
        scope.launch { shown.animateTo(1f, Motion.timed(90)) }
    }

    /** The ring's offset set by the last [report] whose spring hasn't started yet. */
    private var pending: Rect? = null

    private fun offset(): Rect = pending ?: lag.value

    /** The highlight has come to rest on tile [key]: the ring grows with it. */
    fun rest(key: String) { if (key == this.key) { swell(true); give.rest(key) } }

    private fun swell(on: Boolean) {
        val to = if (on) 1f else 0f
        if (swell.targetValue != to) scope.launch { swell.animateTo(to, Motion.focus()) }
    }

    /** Tile [key] lost the highlight: the ring fades unless another tile here takes it at once (it travels there). */
    fun leave(key: String) {
        give.leave(key)
        if (this.key != key) return
        this.key = null
        scope.launch { shown.animateTo(0f, Motion.timed(140)) }
    }

    /** Draws the ring round its tile, grown as the tile is, within [edges]; nothing while [hidden] (a swap arriving). */
    internal fun DrawScope.drawRing(gap: Float, hidden: Boolean, edges: RingEdges) {
        moved
        along()
        val a = shown.value
        if (a < 0.01f || hidden) return
        val rail = rail?.invoke()
        val t = rail ?: place?.takeIf { it.isAttached }?.let { boxOf(it).also { b -> target = b } } ?: return
        val l = if (rail != null) Rect.Zero else offset()
        val on = drawn(t)
        val r = Rect(on.left + l.left, on.top + l.top, on.right + l.right, on.bottom + l.bottom)
        val c = r.center + RowEnd.lean(density)
        val inflate = gap + stroke / 2f
        val grown = (1f + (grow - 1f) * swell.value) * dip()
        val halfW = r.width / 2f + inflate * grown
        val halfH = r.height / 2f + inflate * grown
        val side = edges.horizontal
        // A row's start is its right edge in right to left.
        val flip = side && layoutDirection == LayoutDirection.Rtl
        val from = -(if (flip) edges.after() else edges.before())
        val to = (if (side) size.width else size.height) + (if (flip) edges.before() else edges.after())
        // Scrolled away whole, the icon with the highlight is kept by the grid just past its edge, in the first column: its
        // ring, wider than the icon, would reach back in there.
        if (rail == null && (if (side) t.right <= from + 1f || t.left >= to - 1f else t.bottom <= from + 1f || t.top >= to - 1f)) return
        val brush = fadeOf(edges, from, to, flip)
        // Only where the grid ends the way it scrolls: along its other sides tiles and ring have room to rise and grow.
        clipRect(if (side) from else -size.width, if (side) -size.height else from, if (side) to else size.width * 2, if (side) size.height * 2 else to) {
            drawRoundRect(
                brush, Offset(c.x - halfW, c.y - halfH), Size(halfW * 2, halfH * 2), CornerRadius((corner + inflate) * grown),
                alpha = a, style = Stroke(stroke * grown),
            )
        }
    }

    /** The ring's colour, fading at the ends of the grid ([from] to [to]) by the very mask its tiles get (edgeFade), without a layer of its own. */
    private fun fadeOf(edges: RingEdges, from: Float, to: Float, flip: Boolean): Brush {
        val s = if (flip) edges.end() else edges.start()
        val e = if (flip) edges.start() else edges.end()
        val main = to - from
        val len = minOf(edges.length, main / 3f)
        if (len <= 0f || s <= 0.001f && e <= 0.001f) return SolidColor(color)
        val stops = arrayOf(0f to color.copy(alpha = color.alpha * (1f - s)), len / main to color, 1f - len / main to color, 1f to color.copy(alpha = color.alpha * (1f - e)))
        return if (edges.horizontal) Brush.horizontalGradient(*stops, startX = from, endX = to) else Brush.verticalGradient(*stops, startY = from, endY = to)
    }

    companion object {
        /** How much of its way a ring still has before it in a held step's first frame. */
        private const val HELD_START = 0.3f

        /**
         * How far off [to] the ring starts, coming from [from]. A [held] step's first frame is most of the way there already: a
         * whole row off, with the rows moving under it, the ring was round no icon.
         */
        internal fun startOf(from: Rect, to: Rect, held: Boolean): Rect {
            val part = if (held) HELD_START else 1f
            return Rect((from.left - to.left) * part, (from.top - to.top) * part, (from.right - to.right) * part, (from.bottom - to.bottom) * part)
        }

        /** The travelling highlight is wanted: its setting on, motion not reduced, the theme animating. */
        val wanted: Boolean
            get() = Store.settings.look.highlightTravel && !Motion.still
    }
}

/** A travelling ring for one grid, or null when it isn't wanted (each tile then draws its own). */
@Composable
fun rememberTravelRing(enabled: Boolean = true): TravelRing? {
    val scope = rememberCoroutineScope()
    val ring = remember(scope) { TravelRing(scope) }
    return ring.takeIf { enabled && TravelRing.wanted }
}

/**
 * The layer the ring is drawn in: lay it over the grid, the same size. [hidden] is read while drawing (a swap's
 * clock: the tiles fly in on their own then, and the ring waits for them). [edges]: where the grid's tiles end.
 */
internal fun Modifier.travelOverlay(ring: TravelRing, gap: Float, edges: RingEdges, hidden: () -> Boolean): Modifier =
    onGloballyPositioned { ring.overlay = it }.drawBehind { with(ring) { drawRing(gap, hidden(), edges) } }

/** A tile's box in the window, unclipped (a tile half scrolled out keeps its whole ring). */
fun LayoutCoordinates.boxInRoot(): Rect = Rect(positionInRoot(), size.toSize())

/** The setting's showcase: a ring hopping round four tiles, travelling with a little overshoot, or jumping. */
@Composable
internal fun TravelScene(on: Boolean) {
    val clock = loopClock(3600)
    MiniScreen { t, u ->
        miniTopBar(t, u)
        val cols = 4
        val gap = 6 * u
        val left = 14 * u
        val tw = (size.width - left * 2 - gap * (cols - 1)) / cols
        val th = 26 * u
        val top = 30 * u
        for (row in 0 until 2) for (c in 0 until cols) miniTile(t, left + c * (tw + gap), top + row * (th + gap), tw, th, row * cols + c, 4 * u)
        // Four stops round the tiles, a quarter of the loop each: a quick move, then a rest.
        val p = clock.value * 4f
        val stop = p.toInt() % 4
        val into = (p - p.toInt()).coerceIn(0f, 1f)
        val path = listOf(0 to 0, 1 to 0, 2 to 1, 0 to 1)
        fun at(i: Int) = path[i % path.size].let { (c, r) -> Offset(left + c * (tw + gap), top + r * (th + gap)) }
        val from = at(stop)
        val to = at(stop + 1)
        // A spring's look: past the tile a little, then back.
        val k = if (!on) (if (into < 0.3f) 0f else 1f) else (into / 0.35f).coerceAtMost(1f).let { x -> 1f - (1f - x) * (1f - x) + 0.12f * sin(x * PI.toFloat()) }
        val o = Offset(from.x + (to.x - from.x) * k, from.y + (to.y - from.y) * k)
        val lift = if (on) 1.5f * u else 0f
        val ring = 1.6f * u
        drawRoundRect(t.text, Offset(o.x - ring, o.y - ring - lift), Size(tw + ring * 2, th + ring * 2), CornerRadius(5.5f * u), style = Stroke(1.2f * u))
    }
}
