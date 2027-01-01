package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.zahakj.tandem.data.OneRow
import io.github.zahakj.tandem.data.Store
import kotlin.math.abs

/*
 * One row on the icon grid (Look.oneRow): the same tiles in the same slots on the same lazy grid (TileGrid in
 * IconGrid.kt), laid out so the chosen one stands in one place, larger, while the row slides under it.
 *
 * The grid lays every tile out in a slot of the smallest size; the tile itself is measured at the size of the chosen
 * one and drawn smaller where it isn't chosen, so its art and words are never blown up. How big, how far aside and how
 * bright each is comes from one number, where the highlight is along the row ([RowGlide.at]), read only in the tiles'
 * layers: a step recomposes the two tiles that change places, measures nothing again and decodes nothing. The scroll
 * and that number move in one place (glide in GridFollow.kt), so the row, the sizes and the ring can't come apart.
 */

/** The arithmetic of the row, in slots: plain, for OneRowTest. */
internal object RowMath {
    /** The size of a tile [far] slots from the highlight, in slot sizes: [s0] under it, [s1] beside it, 1 from the second on. */
    fun size(far: Float, s0: Float, s1: Float): Float = when {
        far <= 0f -> s0
        far < 1f -> s0 + (s1 - s0) * far
        far < 2f -> s1 + (1f - s1) * (far - 1f)
        else -> 1f
    }

    /**
     * How far a tile [far] slots from the highlight stands aside for the ones between to be larger, in slots: what they
     * grew by, added up (the area under [size]), and [room] for the chosen one's ring. At rest every gap is the same.
     */
    fun aside(far: Float, s0: Float, s1: Float, room: Float = 0f): Float {
        val a = far.coerceIn(0f, 1f)
        val b = (far - 1f).coerceIn(0f, 1f)
        return room * a + (s0 - 1f) * a + (s1 - s0) * a * a / 2f + (s1 - 1f) * b + (1f - s1) * b * b / 2f
    }

    /** How bright a tile [far] slots away is, dimming with distance. */
    fun light(far: Float): Float = when {
        far <= 0f -> 1f
        far < 1f -> 1f - 0.26f * far
        far < 3f -> 0.74f - 0.17f * (far - 1f)
        else -> 0.4f
    }

    /** Slots between a tile at [c] ([half] a slot-width more to each side than one slot) and the highlight at [at], [atHalf]. */
    fun far(c: Float, half: Float, at: Float, atHalf: Float): Float = (abs(c - at) - half - atHalf).coerceAtLeast(0f)

    /**
     * Where the highlight is after the row has slid and [left] slots remain until the tile at [goal] is in place, having
     * been at [at] with [before] left. In step already (within a hair), it is exactly where the row says; otherwise (a finger
     * had moved the row away) it closes its own distance by the same share. Never past the goal.
     */
    fun at(at: Float, goal: Float, before: Float, left: Float): Float {
        // On the goal's other side by that hair, it comes back by itself instead of being carried past.
        if (abs((goal - at) - before) < 0.03f && (goal - at) * left > 0f) return goal - left
        if (abs(before) < 1e-4f) return goal
        return goal - (goal - at) * (left / before).coerceIn(0f, 1f)
    }
}

/** What the row looks like, in px: made again only when the room or a choice changes. */
@Stable
internal class RowForm(
    val chosen: Int, val slot: Int, val gap: Int,
    /** The chosen tile's and its neighbours' size, in slots' sizes. */
    val s0: Float, val s1: Float,
    val dims: Boolean,
    /** Kept free round the chosen one for its ring and lift, in slots. */
    val room: Float,
    /** From the row's start edge to the first slot, with the first tile in place. */
    val lead: Int,
    val padTop: Int,
    val rtl: Boolean,
) {
    val stride: Int get() = slot + gap
    override fun equals(other: Any?) = other is RowForm && chosen == other.chosen && slot == other.slot && gap == other.gap && s0 == other.s0 &&
        s1 == other.s1 && dims == other.dims && room == other.room && lead == other.lead && padTop == other.padTop && rtl == other.rtl
    override fun hashCode() = ((chosen * 31 + slot) * 31 + gap) * 31 + lead
}

/** Where the highlight is along the row, in slots from the first slot's middle. */
@Stable
internal class RowGlide {
    var at by mutableFloatStateOf(0f)
    /** Half of what the highlighted item is wider than one slot, in slots (a widget, a wide tile, the card). */
    var half by mutableFloatStateOf(0f)
    /** 1 as the row, 0 with every tile one size (one is being moved, or the rows are changing). */
    var whole by mutableFloatStateOf(1f)
    var shape by mutableStateOf<RowForm?>(null)
    /** The ring's box now, in the grid's coordinates ([ring]). */
    var box: () -> Rect? = { null }
    /** Px the grid is laid out past its two ends just now (TileZoom.over). */
    var over = 0
    /** How many slots wide the item in a slot is. */
    var width: (Int) -> Int = { 1 }
    /** The sizes tiles had as the row was left for more rows, by key, easing away with [gone]. */
    private var was: Map<String, Pair<Float, Float>> = emptyMap()
    private var gone by mutableFloatStateOf(0f)
    /** Counts [leave]: what lets go of those sizes starts with each one ([RowDriver]), not only when the row goes away. */
    var left by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    fun place(at: Float, half: Float) { this.at = at; this.half = half }

    /** The size, in slot sizes, of a tile [w] slots wide whose middle is at [c]. */
    fun sizeOf(c: Float, w: Float, s: RowForm): Float {
        val k = whole
        if (k <= 0f) return 1f
        val e = RowMath.far(c, (w - 1f) / 2f, at, half)
        // A wide one grows by as much as a tile does, not as many times.
        return 1f + (RowMath.size(e, s.s0, s.s1) - 1f) * k / grownBy(w, s)
    }

    /** [w] slots with the gaps between them, in slot sizes. */
    private fun grownBy(w: Float, s: RowForm): Float = w + (w - 1f) * s.gap / s.slot

    /** How far aside, in px, towards the end. */
    fun asideOf(c: Float, w: Float, s: RowForm): Float {
        val k = whole
        if (k <= 0f) return 0f
        val d = c - at
        val e = RowMath.far(c, (w - 1f) / 2f, at, half)
        return (if (d < 0f) -1f else 1f) * RowMath.aside(e, s.s0, s.s1, s.room) * s.slot * k
    }

    fun lightOf(c: Float, w: Float, s: RowForm): Float =
        if (!s.dims) 1f else 1f - (1f - RowMath.light(RowMath.far(c, (w - 1f) / 2f, at, half))) * whole

    /** The ring's box in the grid's own coordinates (px), on the highlight wherever the row is; null before a layout. */
    fun ring(state: LazyGridState, first: Int): Rect? {
        val s = shape ?: return null
        val zero = zeroOf(state, first, s) ?: return null
        val w = 1f + 2f * half * s.stride / s.slot
        val size = 1f + (s.s0 - 1f) * whole / w
        val width = s.slot * w * size
        val height = s.slot * size
        val x = s.lead + zero + at * s.stride + s.slot / 2f
        val y = s.padTop + s.chosen / 2f
        val view = state.layoutInfo.viewportSize.width - over
        val middle = if (s.rtl) view - x else x
        return Rect(middle - width / 2f, y - height / 2f, middle + width / 2f, y + height / 2f)
    }

    /** How far aside, in px along the screen, the item in slot [i] is drawn now. */
    fun asideNow(i: Int): Float {
        val s = shape ?: return 0f
        val w = width(i).toFloat()
        return asideOf(i + (w - 1f) / 2f, w, s) * if (s.rtl) -1f else 1f
    }

    /** As the row is left for more rows: each tile's size and light now, to ease from. */
    fun leave(keys: List<String>, widths: (Int) -> Float) {
        val s = shape ?: return
        val near = at.toInt()
        was = ((near - 8)..(near + 9)).mapNotNull { i -> keys.getOrNull(i)?.let { k -> k to (i + (widths(i) - 1f) / 2f).let { c -> sizeOf(c, widths(i), s) to lightOf(c, widths(i), s) } } }.toMap()
        shape = null
        gone = if (Motion.still) 0f else 1f
        left++
    }

    /** What tile [key] is still larger by, after [leave]. */
    fun lingering(key: String): Float {
        val from = was[key]?.first ?: return 1f
        return 1f + (from - 1f) * gone
    }

    /** And how bright it still is. */
    fun lingeringLight(key: String): Float {
        val from = was[key]?.second ?: return 1f
        return 1f + (from - 1f) * gone
    }

    /** What it holds, for a note about a tile drawn at another size than it has ([SizeWatch]). */
    fun words(key: String): String = "at %.2f, whole %.2f, left behind %.2f (held %.2f, %.2f of it still there, ${if (easing) "easing" else "nothing easing it"})".format(java.util.Locale.ROOT, at, whole, lingering(key), was[key]?.first ?: 1f, gone)

    /** [settleLeft] is at it. */
    private var easing = false

    /** Something held from the one-row view should be gone by now: it is eased away again ([RowDriver]). */
    fun letGo() { if (was.isNotEmpty()) left++ }

    /**
     * Eases the sizes kept by [leave] away and lets go of them. Cut short (the row is back, the page went away), it lets
     * go at once all the same: a size left standing here would be drawn for good, on a tile nothing else resizes.
     */
    suspend fun settleLeft() {
        val mine = was
        if (mine.isEmpty()) return
        easing = true
        try {
            if (gone > 0f) animate(gone, 0f, animationSpec = Motion.timed(200)) { v, _ -> gone = v }
        } finally {
            // Left again meanwhile: those sizes are the next one's to ease away.
            if (was === mine) { was = emptyMap(); gone = 0f; easing = false }
        }
    }

    /** Whether a size from the one-row view is still held ([leave]). */
    val holds: Boolean get() = was.isNotEmpty()

    companion object {
        /** Where the first slot is now, in px from its place with the first tile chosen: from any slot laid out. */
        fun zeroOf(state: LazyGridState, first: Int, s: RowForm): Int? =
            state.layoutInfo.visibleItemsInfo.firstOrNull { it.index >= first && it.key != "widgets" }?.let { it.offset.x - (it.index - first) * s.stride }
    }
}

/**
 * A tile's place in the row: slot [i] for the grid, its content measured at the chosen tile's size and drawn as large,
 * as far aside and as bright as the highlight's distance says. [owner] and [w]: the item it belongs to (a wide one's
 * other cells too) and how many slots that covers.
 */
internal fun Modifier.rowSlot(glide: RowGlide, s: RowForm, i: Int, owner: Int, w: Int): Modifier = layout { m, c ->
    val p = m.measure(c.copy(minWidth = s.chosen, maxWidth = s.chosen))
    layout(s.slot, p.height) {
        val middle = owner + (w - 1) / 2f
        // From this cell's middle to the item's.
        val off = (middle - i) * s.stride
        val dir = if (s.rtl) -1f else 1f
        p.placeWithLayer((s.slot - p.width) / 2, 0) {
            val size = glide.sizeOf(middle, w.toFloat(), s)
            val k = size * s.slot / s.chosen
            scaleX = k; scaleY = k
            translationX = dir * (glide.asideOf(middle, w.toFloat(), s) + off * (1f - size))
            alpha = glide.lightOf(middle, w.toFloat(), s)
            // Dimmed tile by tile, not through a picture of the tile: nothing extra is drawn off screen.
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
    }
}

/** Tile [key]'s size while the rows change ([zoom]), and what it still has of the one-row view it comes from. */
internal fun Modifier.onTheWay(zoom: TileZoom, glide: RowGlide, key: String, aside: (() -> androidx.compose.ui.geometry.Offset)? = null): Modifier = graphicsLayer {
    if (aside != null) aside().let { translationX = it.x; translationY = it.y }
    val s = zoom.scale * glide.lingering(key)
    scaleX = s; scaleY = s
    alpha = glide.lingeringLight(key)
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/** The Continue card's place in the row, [px] wide and before the first slot: it grows by as much as a tile, and is measured at the largest too. */
internal fun Modifier.rowCard(glide: RowGlide, s: RowForm, px: Int): Modifier = layout { m, c ->
    val big = px * s.chosen / s.slot
    val p = m.measure(c.copy(minWidth = big, maxWidth = big))
    layout(px, p.height) {
        val at = cardAt(s, px)
        val dir = if (s.rtl) -1f else 1f
        p.placeWithLayer((px - big) / 2, 0) {
            val e = RowMath.far(at.first, at.second, glide.at, glide.half)
            val k = glide.whole
            val size = 1f + (RowMath.size(e, s.s0, s.s1) - 1f) * k * s.slot / px
            scaleX = size * s.slot / s.chosen; scaleY = scaleX
            translationX = -dir * RowMath.aside(e, s.s0, s.s1, s.room) * s.slot * k
            alpha = if (s.dims) 1f - (1f - RowMath.light(e)) * k else 1f
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
    }
}

/** The card's middle and half its extra width, in slots: before the first slot, a gap between. */
internal fun cardAt(s: RowForm, px: Int): Pair<Float, Float> =
    -(s.slot / 2f + s.gap + px / 2f) / s.stride to (px - s.slot) / 2f / s.stride

/** [m]'s plan in px; null without one. */
@Composable
internal fun rememberRowForm(m: GridMetrics): RowForm? {
    val d = androidx.compose.ui.platform.LocalDensity.current
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
    return remember(m, d, rtl) {
        m.row?.let { p ->
            with(d) {
                val slot = p.slot.roundToPx()
                RowForm(p.chosen.roundToPx(), slot, p.gap.roundToPx(), m.tile.toPx() / slot, p.near, p.near > 1f && p.dims, p.room.toPx() / slot, p.lead.roundToPx(), m.pad.roundToPx(), rtl)
            }
        }
    }
}

/** Keeps [glide] to [shape]: the row coming and going with the rows, and flat ([flat]) while a tile is moved. */
@Composable
internal fun RowDriver(glide: RowGlide, shape: RowForm?, flat: Boolean, keys: List<String>, widths: (Int) -> Float) {
    val before = remember { arrayOfNulls<RowForm>(1) }
    val fresh = remember { booleanArrayOf(true) }
    val arrives = shape != null && before[0] == null && !fresh[0]
    if (shape == null && before[0] != null) { glide.leave(keys, widths) }
    else if (glide.shape != shape) glide.shape = shape
    fresh[0] = false
    before[0] = shape
    val on = shape != null
    // From more rows it starts with every tile one size, as they were, in the very frame the rows change.
    if (arrives) remember(shape) { if (!Motion.still) glide.whole = 0f }
    LaunchedEffect(on, glide.left) { if (!on) glide.settleLeft() }
    LaunchedEffect(on, flat) {
        if (!on) return@LaunchedEffect
        val to = if (flat) 0f else 1f
        if (Motion.still) glide.whole = to else animate(glide.whole, to, animationSpec = Motion.timed(200)) { v, _ -> glide.whole = v }
    }
}

// --- How the room is shared out --------------------------------------------------------------------------------------

/** One row's sizes and places on one screen: what stands above the icons, the row, and what stands below it. */
internal class RowPlan(
    val chosen: Dp, val slot: Dp, val gap: Dp, val near: Float, val top: Dp, val pad: Dp, val lead: Dp,
    w: Dp, private val h: Dp,
    /** Heights of the lines and the parts; 0 where there is no room for one, or it is off. */
    val name: Dp, val facts: Dp, val above: Dp, val under: Dp,
    /** The name and its facts stand above the icons. */
    val nameAbove: Boolean,
    /** The icons dim with distance. */
    val dims: Boolean,
) {
    val rowH: Dp get() = chosen + pad * 2
    /** What the ring and the lift of the chosen icon take on each side. */
    val room: Dp get() = chosen * 0.025f + 7.dp
    /** Where the name of an app in the dock stands: at the foot of the room, right over the dock. */
    val dockTop: Dp get() = h - name - facts
    /** After the last slot, so that it can stand in its place too. */
    val tail: Dp = (w - lead - slot).coerceAtLeast(0.dp)
    /** Where what stands below the icons begins. */
    val textTop: Dp get() = top + rowH
    /** Everything above the icons: from [aboveTop] to the row. */
    val aboveH: Dp get() = (if (nameAbove) wordsOver(name + facts) else 0.dp) + taken(above)
    val aboveTop: Dp get() = top - aboveH
    /** The middle of the row, from the top of the room. */
    val middle: Dp get() = top + rowH / 2

    /** The part above the icons ([above]) or below them. */
    fun part(above: Boolean): Dp = if (above) this.above else under

    companion object {
        const val FAR = 0.62f
        const val BESIDE = 0.76f
        val SPACE = 8.dp
        /** Between the strip on top and what stands above the icons. */
        val CLEAR = 6.dp

        /** What the name and its facts take above the icons: a little clear of the ring under them. */
        private fun wordsOver(words: Dp): Dp = if (words > 0.dp) words + 5.dp else 0.dp
        private fun taken(part: Dp): Dp = if (part > 0.dp) part + SPACE else 0.dp

        /** [w] by [h]: the room between the strip on top and the dock. */
        fun of(w: Dp, h: Dp, r: OneRow): RowPlan {
            val share = when (r.size) { "s" -> 0.36f; "l" -> 0.56f; else -> 0.445f }
            var name = when (r.name) { "large" -> 42.dp; "logo" -> 56.dp; "small" -> 28.dp; else -> 0.dp }
            // In large in one of the places, they need no line of their own.
            var facts = if (r.facts && !r.shows("facts")) 22.dp else 0.dp
            fun size(part: String): Dp = when (part) {
                "inside" -> h * (when (r.covers) { "s" -> 0.17f; "l" -> 0.28f; else -> 0.22f })
                "facts" -> 58.dp
                // Never so tall that it is no longer wide.
                "banner" -> min(h * 0.32f, (w - 60.dp) / 2.6f)
                else -> 0.dp
            }
            var under = size(r.under)
            var above = size(r.above)
            // Room round the chosen tile: its ring, its lift and the little it grows.
            fun pad(tile: Dp) = tile * 0.05f + 12.dp
            val nameAbove = r.nameAt == "above"
            fun clear(): Dp = if (above > 0.dp || nameAbove && name + facts > 0.dp) CLEAR else 0.dp
            fun words(): Dp = if (nameAbove) wordsOver(name + facts) else name + facts
            fun left(): Dp = h - taken(under) - taken(above) - clear() - words() - 4.dp
            fun fit(): Dp = min(h * share, (left() - 24.dp) / 1.1f)
            fun smaller(by: Dp, least: Float) {
                val k = (1f - by.coerceAtLeast(0.dp) / (under + above)).coerceAtLeast(least)
                under *= k; above *= k
            }
            // A large icon comes first: what stands round it gives way, up to a third.
            if (r.size == "l" && under + above > 0.dp) smaller(h * share * 1.1f + 24.dp - left(), 0.65f)
            val least = 84.dp
            // With both places taken, the two are smaller first: as much as is needed, up to a third.
            if (fit() < least && under > 0.dp && above > 0.dp) smaller((least - fit()) * 1.1f + 0.5.dp, 0.68f)
            // Then what does not fit goes, whole: what is below the icons, what is above, the name's size, its facts.
            if (fit() < least) under = 0.dp
            if (fit() < least) above = 0.dp
            if (fit() < least && name > 28.dp) name = 28.dp
            if (fit() < least) facts = 0.dp
            val chosen = min(fit(), w * 0.42f).coerceAtLeast(48.dp)
            val same = r.neighbours == "same"
            val slot = if (same) chosen else chosen * FAR
            val gap = chosen * when (r.gap) { "close" -> 0.07f; "wide" -> 0.24f; else -> 0.13f }
            val pad = pad(chosen)
            val over = taken(above) + if (nameAbove) words() else 0.dp
            val free = h - (chosen + pad * 2 + words() + taken(above) + taken(under))
            // More of what is left goes above, clear of the strip; with something there, as much on both sides.
            val top = if (over > 0.dp) over + (free / 2).coerceAtLeast(CLEAR) else (free * 0.7f).coerceAtLeast(0.dp)
            val lead = if (r.place == "start") 30.dp + (chosen - slot) / 2 else (w - slot) / 2
            return RowPlan(chosen, slot, gap, if (same) 1f else BESIDE / FAR, top, pad, lead, w, h, name, facts, above, under, nameAbove, r.neighbours == "dimmed")
        }
    }
}

/**
 * The row at its new height after a choice was changed: it comes from where it was, as long as it takes to become a row
 * (RowDriver); the icons' size comes along by itself (TileZoom). When only the room changes it is there at once.
 */
@Composable
internal fun Modifier.rowGlides(r: OneRow?, plan: RowPlan?): Modifier = glidesTo(r, plan?.middle?.value ?: 0f)

/** What stands at [y] above or below the icons, coming from the height it had in the same way. */
@Composable
internal fun Modifier.wordsGlide(r: OneRow, y: Dp): Modifier = glidesTo(r, y.value)

@Composable
private fun Modifier.glidesTo(r: OneRow?, y: Float): Modifier {
    val way = remember { RowWay() }
    way.to(r, y)
    LaunchedEffect(way.turn) {
        if (way.left > 0f) animate(way.left, 0f, animationSpec = Motion.timed(200)) { v, _ -> way.left = v }
    }
    return graphicsLayer {
        translationY = (way.fromY - way.y) * way.left * density
    }
}

/** From where to where [glidesTo] goes, in dp; [left]: how much of the way is left, 1 to 0. */
private class RowWay {
    var fromY = 0f; var y = 0f
    var left by mutableFloatStateOf(0f)
    /** One more with each way begun. */
    var turn = 0
    private var row: OneRow? = null

    fun to(r: OneRow?, newY: Float) {
        if (r == row && newY == y) return
        val k = Snapshot.withoutReadObservation { left }
        if (r != null && row != null && r != row && !Motion.still && newY != y) {
            // From where it is drawn now, on the way somewhere else or not.
            fromY = y + (fromY - y) * k
            left = 1f; turn++
        } else if (r != row && newY == y) Unit // Still on its way to the same place.
        else if (k != 0f) left = 0f
        row = r; y = newY
    }
}

/** The icon grid says no buttons itself: they are with the details on the other screen, or nowhere ([HomeHints]). */
internal fun rowHintsBelow(): Boolean = !HomeHints.withHome && Store.settings.look.homeLayout == "grid"

/** The one-row view has this screen alone: all its hints are at its foot, the zoom's too. */
internal fun rowHintsAtFoot(): Boolean = oneRowOf() != null && ScreenRoles.alone && Store.settings.look.cornerButtons && !HomeHints.off

/** The one-row view in use, or null: more rows, up-and-down scrolling, another layout, or Classic. */
internal fun oneRowOf(look: io.github.zahakj.tandem.data.LiveLook = Store.settings.look): OneRow? =
    look.oneRow?.takeIf { !it.classic && look.homeLayout == "grid" && look.gridRows == 1 && look.gridScroll != "vertical" }?.known()
