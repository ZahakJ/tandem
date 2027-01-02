package io.github.zahakj.tandem.ui

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.data.GridSpan
import kotlinx.coroutines.flow.first
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * A grid changing how many rows or columns it has (L1 / R1): it is laid out the new way at once, and every tile is drawn
 * on its way there from where it was, in its size on the way. Only the tiles' layers read the clock, so nothing is
 * composed or measured again while it plays.
 *
 * Every change is a way of its own, from the old places to the new ones, that eases out from the moment it began; a tile
 * is drawn off its place by what is left of all of them together. So a second press, a held button or turning round
 * midway only adds a way: place and speed run on from what is on the screen, and nothing starts over.
 *
 * Places are worked out from the slots, not asked of tiles, so one that was off the screen comes in from where it would
 * have been. One that leaves the screen is laid out a little longer, past its edge ([TileZoom.over]), and glides out.
 */

/** What is left of a way [t] seconds after it began: a spring from 1 to 0, at rest when it starts. */
internal object ZoomSpring {
    /** How quick (per second) and how damped (1: never past the end), by the animation style. */
    fun of(style: AnimationStyle): Pair<Float, Float> = when (style) {
        AnimationStyle.Bouncy -> 22f to 0.8f
        AnimationStyle.Minimal -> 44f to 1f
        else -> 22f to 1f
    }

    /** A held button's steps take longer: each eases over into the next, and they make one movement. */
    const val HELD = 0.5f

    /** [pace]: 1 for a press, [HELD] for a step of a held button. */
    fun left(t: Float, style: AnimationStyle, pace: Float = 1f): Float {
        if (t <= 0f) return 1f
        val (press, z) = of(style)
        val w = press * pace
        if (z >= 1f) return (1f + w * t) * exp(-w * t)
        val d = w * sqrt(1f - z * z)
        return exp(-z * w * t) * (cos(d * t) + z * w / d * sin(d * t))
    }

    /** When nothing to see is left. */
    fun over(style: AnimationStyle, pace: Float = 1f): Float = (if (style == AnimationStyle.Minimal) 0.25f else 0.5f) / pace
}

/** How a grid is laid out: [keys] in its slots, [lanes] of them a line, across the way it scrolls. All in px. */
internal class ZoomSpec(
    val keys: List<String>, val lanes: Int, val vertical: Boolean,
    /** A tile's size, and the gaps along the way it scrolls and across it. */
    val size: Float, val gapMain: Int, val gapCross: Int,
    /** A slot's length along the way it scrolls. */
    val slotMain: Int,
    /** From the grid's edge to its first line. */
    val lead: Int,
    /** Lines a page has; 0 when it doesn't turn pages. */
    val page: Int = 0,
    /** The room kept beside the highlighted tile ([GridFollow.keepDistance]). */
    val room: Float = 0f,
    /** The one-row view, which puts the highlighted tile in its place itself. */
    val row: Boolean = false,
    /** Lazy items before the first slot. */
    val off: Int = 0,
    val spans: Map<String, GridSpan> = emptyMap(),
) {
    val index: Map<String, Int> by lazy(LazyThreadSafetyMode.NONE) { HashMap<String, Int>(keys.size * 2).also { m -> keys.forEachIndexed { i, k -> m[k] = i } } }
    val step: Int get() = slotMain + gapMain
    fun line(slot: Int): Int = slot / lanes.coerceAtLeast(1)

    /** Whether the tiles are somewhere else, or of another size, than in [o]. */
    fun differs(o: ZoomSpec): Boolean = lanes != o.lanes || kotlin.math.abs(size - o.size) > 0.5f
}

/** Where every slot of [spec] is in the window, worked out from one that is laid out ([ref], its middle [at]). */
private class ZoomPlace(val spec: ZoomSpec, private val ref: Int, private val at: Offset, private val dx: Float, private val dy: Float, val unit: Float) {
    fun of(key: String): Offset? = spec.index[key]?.let { of(it, spec.spans[key]) }

    fun of(slot: Int, span: GridSpan? = null): Offset {
        val l = spec.lanes.coerceAtLeast(1)
        val line = slot / l - ref / l
        val lane = slot % l - ref % l
        // A tile over several slots, by its middle.
        val w = ((span?.w ?: 1) - 1) / 2f
        val h = ((span?.h ?: 1) - 1) / 2f
        return if (spec.vertical) Offset(at.x + (lane + w) * dx, at.y + (line + h) * dy) else Offset(at.x + (line + w) * dx, at.y + (lane + h) * dy)
    }
}

private class ZoomLeg(
    val before: ZoomPlace, val start: Float, val pace: Float, val loose: Map<String, Offset>,
    /** A tile's size after it. */
    val to: Float,
    /** How far beside its slot a tile was drawn before (the one-row view), by slot. */
    val aside: (Int) -> Float,
    /** And how far it is after it, when one row becomes another: it has that at once, so its way is that much shorter. */
    val asideAfter: (Int) -> Float,
) {
    fun left(clock: Float, style: AnimationStyle) = ZoomSpring.left(clock - start, style, pace)
    var after: ZoomPlace? = null
    /** The highlighted empty spot's key now, and its slot before. */
    var same: Pair<String, Int>? = null
    /** Before the grid is laid out: how far from its leading edge a tile was drawn, and how far its new slot is; null where that isn't known. */
    var guess: ((String) -> Pair<Float, Float>?)? = null
    private val ways = HashMap<String, Offset?>()

    /** From [key]'s place after the change to the one before; [own]: its place now, for one outside the slots. */
    fun way(key: String, own: () -> Offset?): Offset? = ways.getOrPut(key) {
        val a = after ?: return@getOrPut null
        val was = same?.takeIf { it.first == key }?.let { before.of(it.second) } ?: before.of(key)?.let { p -> Offset(p.x + before.spec.index[key]!!.let(aside) * before.unit, p.y) } ?: loose[key] ?: return@getOrPut null
        val to = a.of(key)?.let { p -> Offset(p.x + a.spec.index[key]!!.let(asideAfter) * a.unit, p.y) } ?: own() ?: return@getOrPut null
        was - to
    }
}

internal class TileZoom(private val rtl: Boolean, private val style: () -> AnimationStyle) {
    var spec: ZoomSpec? = null
    private val legs = ArrayList<ZoomLeg>()
    /** Counts the changes, and the last one the grid has been laid out for. */
    private var turn by mutableStateOf(0)
    private var laid = 0
    private var clock by mutableFloatStateOf(0f)

    /** Counts the glides begun from rest. One can begin in the very frame the last one ends, unseen by any composition: each has a clock of its own. */
    var runs = 0
        private set

    /** The tiles are on their way. */
    var gliding by mutableStateOf(false)
        private set
    /**
     * They have just come to rest. The list animates no tile of its own while they glide ([Modifier.animateItem]), so it takes each
     * for a new one after it: for a moment none may fade in.
     */
    var landing by mutableStateOf(false)
        private set
    /** Laid out past the grid's start and end for as long, in px: tiles leaving the screen are still there to be drawn. */
    var over by mutableStateOf(0 to 0)
        private set
    /** The grid's own box, no larger for [over]. */
    internal var view: LayoutCoordinates? = null
    private val boxes = HashMap<String, BoxNode>()

    /** How much of the newest way is left. */
    private val left: Float get() = legs.lastOrNull()?.left(clock, style()) ?: 0f
    val far: Boolean get() = left > 0.3f

    /** What a tile is drawn at, of its own size. */
    val scale: Float get() {
        if (!gliding) return 1f
        turn
        // Always read, so the layer that asks draws again with every step of it.
        val t = clock
        val now = spec?.size?.takeIf { it > 0f } ?: return 1f
        var size = now
        for (l in legs) size += (l.before.spec.size - l.to) * l.left(t, style())
        return (size / now).coerceIn(0.1f, 10f)
    }

    /** How far tile [key] is drawn from its place, in the grid's px; null for one that has none. */
    fun shift(key: String): Offset? {
        if (!gliding) return Offset.Zero
        turn
        return shiftAt(key, clock)
    }

    /**
     * Whether any of tile [key] is on the screen by the next frame, however late that is. Yes when it can't be told. Its place is
     * worked out, so one that isn't made yet can be asked about (TileTurns.kt).
     */
    fun shows(key: String): Boolean = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
        val s = spec
        val v = view?.takeIf { it.isAttached }
        val leg = legs.lastOrNull()
        if (!gliding || s == null || v == null || leg == null) return@withoutReadObservation true
        val next = clock + LATE / 1e9f
        val a = leg.after
        val p = if (a == null) {
            val (was, to) = leg.guess?.invoke(key) ?: return@withoutReadObservation true
            to + (was - to) * leg.left(next, style())
        } else {
            val at = boxes[key]?.middle() ?: a.of(key) ?: return@withoutReadObservation true
            main(v, s.vertical)(at + (shiftAt(key, next) ?: return@withoutReadObservation true) * a.unit)
        }
        val half = maxOf(s.size, leg.before.spec.size, s.slotMain.toFloat()) / 2f
        p > -half && p < (if (s.vertical) v.size.height else v.size.width) + half
    }

    private fun shiftAt(key: String, t: Float): Offset? {
        var sum = Offset.Zero
        var known = false
        for (l in legs) {
            val a = l.after ?: continue
            val w = l.way(key) { boxes[key]?.middle() } ?: continue
            known = true
            sum += w / a.unit * l.left(t, style())
        }
        return sum.takeIf { known }
    }

    /** Tile [key]'s slot, noted for [glides] and drawn off its place while [gliding]. [of]: the tile it belongs to; [sized]: in its size on the way too. */
    fun glides(key: String, of: String = key, sized: Boolean = false): Modifier = if (!gliding) Modifier.then(BoxElement(this, key)) else Modifier.then(BoxElement(this, key)).layout { m, c ->
        val p = m.measure(c)
        layout(p.width, p.height) {
            // Its slot is placed by now and what is in it is not yet, so the very first frame starts from the old place.
            p.placeWithLayer(0, 0) {
                settleOn(key)
                val s = shift(of) ?: Offset.Zero
                translationX = s.x; translationY = s.y
                if (sized) { scaleX = scale; scaleY = scaleX }
            }
        }
    }

    /** The first tile placed after a change tells where all of them are now. */
    private fun settleOn(key: String) {
        val l = legs.lastOrNull() ?: return
        if (l.after != null || laid != turn) return
        l.after = place(spec ?: return, key)
    }

    private fun place(s: ZoomSpec, key: String? = null): ZoomPlace? {
        val b = (if (key != null) boxes[key]?.takeIf { it.key in s.index } else boxes.values.firstOrNull { it.live && it.key in s.index }) ?: return null
        val c = b.at?.takeIf { it.isAttached } ?: return null
        val unit = c.unit()
        val w = c.size.width.toFloat()
        val h = c.size.height.toFloat()
        val dir = if (rtl) -1f else 1f
        val dx = (w + if (s.vertical) s.gapCross else s.gapMain) * dir * unit
        val dy = (h + if (s.vertical) s.gapMain else s.gapCross) * unit
        return ZoomPlace(s, s.index[b.key]!!, c.localToRoot(Offset(w / 2f, h / 2f)), dx, dy, unit)
    }

    private fun LayoutCoordinates.unit(): Float = (localToRoot(Offset(1f, 0f)) - localToRoot(Offset.Zero)).x.takeIf { it > 0.01f } ?: 1f

    /** How far from the grid's ([v]) leading edge a point is, in its own px. Where the grid is, is asked once: a big library asks this for every tile. */
    private fun main(v: LayoutCoordinates, vertical: Boolean): (Offset) -> Float {
        val o = v.localToRoot(Offset.Zero)
        val u = v.unit()
        val wide = v.size.width
        return { p -> if (vertical) (p.y - o.y) / u else ((p.x - o.x) / u).let { x -> if (rtl) wide - x else x } }
    }

    /**
     * The grid is about to be laid out as [to]. [on]: the highlighted slot in it, or -1. Returns where to scroll: a lazy item and
     * how far before it to start; null to leave that alone. [moves]: glide there, or only keep the place.
     */
    fun change(to: ZoomSpec, on: Int, atStart: Boolean, moves: Boolean, gap: Pair<String, Int>?, aside: (Int) -> Float): Pair<Int, Int>? {
        val from = spec
        spec = to
        if (from == null || !to.differs(from)) return null
        val v = view?.takeIf { it.isAttached } ?: return null
        val before = place(from) ?: return null
        val length = (if (to.vertical) v.size.height else v.size.width).toFloat()
        val main = main(v, to.vertical)
        fun lineAt(slot: Int) = to.line(slot)
        // What stays put: the highlighted tile, or without one the first in view.
        val highlighted = on in to.keys.indices
        val anchor = if (highlighted) on else from.keys.indices.firstOrNull { main(before.of(it)) > from.lead }
            ?.let { i -> to.index[from.keys[i]] } ?: 0
        val key = to.keys.getOrNull(anchor) ?: return null
        val was = if (gap != null && gap.first == key) before.of(gap.second) else before.of(key)
        val middle = was?.let(main) ?: (to.lead + to.slotMain / 2f)
        val start = when {
            to.row -> to.lead.toFloat()
            to.page > 0 -> to.lead + (lineAt(anchor) % to.page) * to.step.toFloat()
            else -> {
                val s = middle - to.slotMain / 2f
                val room = GridFollow.room(to.room, to.slotMain.toFloat(), to.gapMain.toFloat())
                s - GridFollow.keepDistance(s, to.slotMain.toFloat(), 0f, length, room)
            }
        }
        val scroll = when {
            to.row -> null
            to.page > 0 -> lineAt(anchor) / to.page * to.page * to.lanes + to.off to 0
            !highlighted && atStart -> 0 to 0
            else -> anchor + to.off to -(start - to.lead).roundToInt()
        }
        if (!moves) { stop(); return scroll }
        val was2 = now()
        val leg = ZoomLeg(before, if (gliding) clock else clock - HEAD, if (Buttons.repeat) ZoomSpring.HELD else 1f, boxes.values.filter { it.live && it.key !in from.index }.mapNotNull { b -> b.middle()?.let { b.key to it } }.toMap(), to.size,
            if (!from.row) { _ -> 0f } else from.keys.indices.associateWith(aside).let { m -> { i -> m[i] ?: 0f } }, if (from.row && to.row) aside else { _ -> 0f })
        leg.same = gap
        if (!to.row && !from.row && (highlighted || !atStart)) leg.guess = { k ->
            val slot = to.index[k]
            val at = before.of(k)
            if (slot == null || at == null) null
            else main(at + (was2(k) ?: Offset.Zero) * before.unit) to start + (lineAt(slot) - lineAt(anchor)) * to.step + to.slotMain / 2f
        }
        // Seen now, and past the edges once the grid is laid out: it reaches that far for as long as they glide.
        var a = 0f
        var b = 0f
        for (k in from.keys) {
            val slot = to.index[k] ?: continue
            if (isGapKey(k) || isCoveredKey(k)) continue
            val at = before.of(k) ?: continue
            val half = from.slotMain * 0.75f
            // Screens away it is not on this one, wherever it is on its way.
            if (main(at).let { it < -length * 3f || it > length * 4f }) continue
            val p = main(at + (was2(k) ?: Offset.Zero) * before.unit)
            if (p < -half || p > length + half) continue
            val s = start + (lineAt(slot) - lineAt(anchor)) * to.step
            val long = (to.spans[k]?.let { if (to.vertical) it.h else it.w } ?: 1) * to.step
            a = maxOf(a, to.gapMain - s)
            b = maxOf(b, s + long - length)
        }
        // A Continue page before them grows as the icons do and moves them on by less than one line.
        if (!highlighted && atStart && to.off > 0) b += to.step
        legs += leg
        turn++
        if (!gliding) runs++
        gliding = true
        over = a.coerceIn(0f, length * 1.5f).roundToInt() to b.coerceIn(0f, length * 1.5f).roundToInt()
        return scroll
    }

    /** What it holds, for a note about a tile drawn at another size than it has ([SizeWatch]). */
    fun words(key: String): String = (shift(key) ?: Offset.Zero).let { "gliding $gliding at %.2f, ${legs.size} ways, off by %.0f %.0f".format(java.util.Locale.ROOT, scale, it.x, it.y) }

    /** Where tiles are drawn now. */
    private fun now(): (String) -> Offset? = if (!gliding) { _ -> null } else { k -> shift(k) }

    /** The highlight moved on: the grid follows it by its own edges again. */
    fun narrow() { if (over != 0 to 0) over = 0 to 0 }

    fun stop() {
        legs.clear(); gliding = false; over = 0 to 0; cardWas = null; clock = 0f
    }

    suspend fun run(each: () -> Unit) {
        var last = System.nanoTime()
        var first = true
        try {
            while (legs.isNotEmpty()) {
                withFrameNanos { n ->
                    // A slow frame holds the tiles up, it never makes them leap; a clock of another kind (a test's) counts as one frame.
                    val dt = (n - last).takeIf { it in 1L..100_000_000L } ?: GridFollow.FRAME_NANOS
                    clock += minOf(dt, if (first) GridFollow.FRAME_NANOS else LATE) / 1e9f
                    first = false
                    last = n
                    val s = style()
                    legs.removeAll { clock - it.start > ZoomSpring.over(s, it.pace) }
                }
                each()
                // The room past the edges goes first, while the tiles still take a new place at once instead of gliding there.
                if (legs.isEmpty()) { narrow(); withFrameNanos { } }
            }
        } finally { if (legs.isEmpty()) { landing = true; stop() } }
    }

    /** Waits until no tile is on its way. */
    suspend fun atRest() { androidx.compose.runtime.snapshotFlow { gliding }.first { !it } }

    suspend fun land() { repeat(3) { withFrameNanos { } }; landing = false }

    fun placed() { laid = turn }

    // ---- The Continue page, another shape in every number of rows ----

    private var card: LayoutCoordinates? = null
    private var cardWas: Rect? = null

    fun holdCard() {
        cardWas = card?.takeIf { it.isAttached }?.let { c -> Rect(c.localToRoot(Offset.Zero), c.localToRoot(Offset(c.size.width.toFloat(), c.size.height.toFloat()))) }
    }

    /** The Continue page grows or shrinks over from its old place, height and shape: its words and picture are laid out in the shape it has on the way. */
    fun glidesCard(): Modifier = Modifier.layout { m, c ->
        val old = cardWas?.takeIf { gliding && it.height > 1f && c.hasFixedWidth && c.hasFixedHeight }
        val wide = old?.let { (c.maxWidth + (it.width / it.height * c.maxHeight - c.maxWidth) * left).roundToInt().coerceAtLeast(1) } ?: c.maxWidth
        val p = m.measure(if (old == null) c else c.copy(minWidth = wide, maxWidth = wide))
        val w = if (old == null) p.width else c.maxWidth
        layout(w, p.height) {
            val here = coordinates.takeIf { gliding }
            if (here == null) p.place(0, 0) else p.placeWithLayer((w - p.width) / 2, 0) {
                val from = cardWas?.takeIf { it.height > 1f }
                val l = left
                if (l == 0f || !here.isAttached) return@placeWithLayer
                if (from == null) { alpha = (1f - l).coerceIn(0f, 1f); return@placeWithLayer }
                val now = here.localToRoot(Offset(0f, size.height)).y - here.localToRoot(Offset.Zero).y
                val at = here.localPositionOf(here.findRootCoordinates(), from.center)
                translationX = (at.x - w / 2f) * l; translationY = (at.y - size.height / 2f) * l
                if (now > 1f) { scaleX = 1f + (from.height / now - 1f) * l; scaleY = scaleX }
            }
        }
    }.onPlaced { card = it }

    // ---- Where the slots are ----

    private data class BoxElement(val zoom: TileZoom, val key: String) : ModifierNodeElement<BoxNode>() {
        override fun create() = BoxNode(zoom, key)
        override fun update(node: BoxNode) { if (node.key != key) { node.drop(); node.key = key; node.keep() } }
    }

    private class BoxNode(val zoom: TileZoom, var key: String) : Modifier.Node(), LayoutAwareModifierNode {
        var at: LayoutCoordinates? = null
        val live: Boolean get() = at?.isAttached == true
        fun middle(): Offset? = at?.takeIf { it.isAttached }?.let { it.localToRoot(Offset(it.size.width / 2f, it.size.height / 2f)) }
        fun keep() { zoom.boxes[key] = this }
        fun drop() { if (zoom.boxes[key] === this) zoom.boxes.remove(key) }
        override fun onAttach() = keep()
        override fun onDetach() { drop(); at = null }
        override fun onPlaced(coordinates: LayoutCoordinates) { at = coordinates }
    }

    private companion object {
        /** The most one frame takes the tiles on, in ns: a frame and a half. */
        const val LATE = 25_000_000L
        /** The first frame has already begun to move. */
        const val HEAD = 1f / 60f
    }
}

/**
 * The glide of a grid laid out as [spec]. [on]: the highlighted slot, or -1; [gap]: an empty spot highlighted, by the key it has
 * now and the slot it had. [want] tells the highlight moving on. [aside]: how far beside its slot, in px, the one-row view draws a tile.
 */
@Composable
internal fun rememberTileZoom(state: LazyGridState, spec: ZoomSpec, on: Int, want: () -> Int, gap: Pair<String, Int>? = null, main: Boolean = false, /** What the player picks that changes the sizes; null: every change glides. */ picked: Any? = null, aside: (Int) -> Float = { 0f }): TileZoom {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val z = remember(rtl) { TileZoom(rtl) { Motion.style } }
    val scroll = remember(z) { arrayOfNulls<Pair<Int, Int>>(1) }
    val was = remember(z) { arrayOfNulls<Any>(1) }
    // Nothing was picked: it was counted from another page's width and is right now. No tile moves for that.
    if (z.spec !== spec && picked != null && was[0] == picked && !z.gliding) z.spec = spec
    was[0] = picked
    if (z.spec !== spec) {
        val before = z.spec
        // Read before anything is laid out again: where each tile is drawn now.
        if (before != null && spec.differs(before)) z.holdCard()
        val at = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { !state.canScrollBackward }
        val moves = !Motion.still
        androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { z.change(spec, on, at, moves, gap, aside) }?.let { scroll[0] = it }
        if (main && z.gliding && before != null && spec.differs(before)) IconGrid.zooming = true
    }
    // After the change is applied and before the grid measures it.
    SideEffect { scroll[0]?.let { (i, o) -> state.requestScrollToItem(i.coerceAtLeast(0), o) }; scroll[0] = null }
    if (z.gliding) LaunchedEffect(z, z.runs) {
        var aim = want()
        var turn = z.spec
        z.run {
            if (z.spec !== turn) { turn = z.spec; aim = want() }
            else if (want() != aim) z.narrow()
            if (main && !z.far) IconGrid.zooming = false
        }
        if (main) IconGrid.zooming = false
    }
    if (z.landing) LaunchedEffect(z, z.runs) { z.land() }
    return z
}

/**
 * Lays the grid out as far past its start and end as [over] says ([TileZoom.over]), in the place it has. Its content is
 * padded in by as much, so both are read once, in the same composition: a frame apart, every tile would jump by it.
 */
internal fun Modifier.zoomRoom(z: TileZoom, over: Pair<Int, Int>, way: Orientation): Modifier = onPlaced { z.view = it }.layout { m, c ->
    val (a, b) = over
    val more = a + b
    val p = m.measure(if (way == Orientation.Horizontal) c.copy(minWidth = c.minWidth + more, maxWidth = c.maxWidth + more) else c.copy(minHeight = c.minHeight + more, maxHeight = c.maxHeight + more))
    z.placed()
    if (way == Orientation.Horizontal) layout(p.width - more, p.height) { p.placeRelative(-a, 0) } else layout(p.width, p.height - more) { p.place(0, -a) }
}
