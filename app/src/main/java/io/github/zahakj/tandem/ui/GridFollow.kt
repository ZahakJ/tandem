package io.github.zahakj.tandem.ui

import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign

/**
 * A held D-pad on the icon grid, like the 3DS HOME menu: the highlight steps on every key repeat, worked out from the
 * slots (SlotNav), and the grid glides after it. The grid's own focus scrolling is off ([NoAutoScrolling]): it only
 * scrolled once focus had landed, and a tile past the edge isn't laid out, so a held direction stalled there. Here
 * the scroll follows where the highlight is going ([SlotFocus.want]), retargeted every frame, so a repeat arriving
 * mid-glide just moves the goal; the tile it names takes the focus as soon as it is laid out ([SlotFocus.pending]).
 * No held repeat goes on past a tile that isn't yet (slotKey): the grid never glides away from the highlight.
 * Plain arithmetic below, the composable at the end.
 */
internal object GridFollow {
    /** How long a held direction waits for a tile before it steps on, in ms: many times what a glide takes to bring one. */
    const val WAIT_MS = 300L

    /**
     * Whether a held direction waits for the tile it is on its way to: one still in the grid ([there]) and not laid out yet
     * ([placed]). Only the glide brings it: once that has [ended] without it (a finger on the grid), or it began [since] so
     * many ms ago, the next step goes on and begins another, or the highlight would stand still for the rest of the hold.
     */
    fun waits(there: Boolean, placed: Boolean, ended: Boolean, since: Long): Boolean = there && !placed && !ended && since < WAIT_MS

    /** How quickly the glide closes the distance left, per second (exponential: about 95% in 0.11 s). */
    const val RATE = 28f
    /** The glide never crawls: at least this many px a frame, until it is there. */
    const val MIN_STEP = 2f
    /** Close enough: the glide stops (and with it every frame). */
    const val SETTLED = 0.5f
    /** The one-row view's glide, by the animation style: Minimal is over in a blink, Smooth takes its time. */
    fun rowRate(style: AnimationStyle): Float = when (style) {
        AnimationStyle.Minimal -> 60f
        AnimationStyle.Smooth -> 22f
        else -> RATE
    }
    /** One frame at 60 Hz, for the first frame of a glide. */
    const val FRAME_NANOS = 16_666_667L

    /**
     * How far to scroll so an item at [start] of [size] sits in the viewport [vpStart]..[vpEnd] with [room] clear of
     * either edge (less when it can't fit): 0 when it already does. Positive scrolls forward. The same rule the
     * grid's focus scrolling used (PaddedBringIntoView), so a single press lands exactly where it did.
     */
    fun keepDistance(start: Float, size: Float, vpStart: Float, vpEnd: Float, room: Float): Float {
        val r = minOf(room, ((vpEnd - vpStart - size) / 2f).coerceAtLeast(0f))
        val lead = start - (vpStart + r)
        val trail = start + size - (vpEnd - r)
        return when {
            lead < 0f -> lead
            trail > 0f -> minOf(trail, lead)
            else -> 0f
        }
    }

    /**
     * How far to scroll (backwards) so the grid stands at its start, when the item at [start] of [size] is then whole
     * with [room] clear too: what comes first is never cut for nothing. [first] is where the grid's first item starts;
     * null when it already stands there, or the item would not fit.
     */
    fun toStart(first: Float, start: Float, size: Float, vpEnd: Float, room: Float): Float? =
        first.takeIf { it < 0f && start - it + size <= vpEnd - room }

    /**
     * The room kept beside the highlighted line: at least [pad], and enough that over half of the next line shows. That
     * next line is then laid out (it can take the focus at once) even while a held D-pad keeps the glide a little
     * behind the highlight.
     */
    fun room(pad: Float, size: Float, spacing: Float): Float = maxOf(pad, spacing + (size + spacing) * 0.6f)

    /**
     * Where lazy item [index] starts, from item [ref] laid out at [refStart], in a grid of [lanes] items a line whose
     * lines are [stride] apart and whose tiles begin at lazy index [first] (after the wide card).
     */
    fun lineStart(index: Int, ref: Int, refStart: Int, stride: Int, first: Int, lanes: Int): Int {
        val l = lanes.coerceAtLeast(1)
        return refStart + ((index - first) / l - (ref - first) / l) * stride
    }

    /** This frame's part of [delta], [dtNanos] after the last: all of it when [instant] (Reduce motion). */
    fun step(delta: Float, dtNanos: Long, instant: Boolean, rate: Float = RATE): Float {
        if (instant) return delta
        val dt = (dtNanos.coerceIn(0L, 100_000_000L)) / 1e9f
        val s = delta * (1f - exp(-rate * dt))
        val least = minOf(MIN_STEP, abs(delta))
        return if (abs(s) < least) sign(delta) * least else s
    }
}

/**
 * What a D-pad press on a grid of slots does (see slotKey in IconGrid.kt): [To] a cell, [Stay] (nothing further that
 * way), [Edge] (focus may leave the grid: the dock, the strip, the wide card), or [Wait]: at the edge while the
 * highlight is still on its way to a tile that isn't laid out yet, so leaving would start from the tile it left.
 */
internal sealed interface SlotMove {
    data class To(val item: Int, val cell: Int) : SlotMove
    data object Stay : SlotMove
    data object Edge : SlotMove
    data object Wait : SlotMove
}

internal object SlotNav {
    /**
     * One step from slot [cur] (entered on cell [from]) on a grid of [size] slots. The step is worked out from where
     * the highlight is going (FocusMemory), not where Compose's focus is yet, so every repeat has a target and none
     * is dropped while the grid glides. [waiting]: a tile is still waiting to take the focus.
     */
    fun next(size: Int, owners: IntArray, lanes: Int, cur: Int, from: Int, dLine: Int, dLane: Int, waiting: Boolean): SlotMove {
        val c = io.github.zahakj.tandem.data.GridSlots.stepFocus(size, owners, lanes, cur, from, dLine, dLane)
            ?: return if (waiting) SlotMove.Wait else SlotMove.Edge
        if (c < 0) return SlotMove.Stay
        val o = owners.getOrElse(c) { -1 }.let { if (it >= 0) it else c }
        return SlotMove.To(o, c)
    }

    /**
     * Whether a held direction rests rather than go on to cell [to], [dLine] lines on: every line from there on has empty
     * spots only ([empty]). A press of its own still goes there, to put something in one.
     */
    fun restsBefore(to: Int, dLine: Int, lanes: Int, size: Int, empty: (Int) -> Boolean): Boolean {
        if (dLine <= 0) return false
        val l = lanes.coerceAtLeast(1)
        return (to / l * l until size).all(empty)
    }
}

/**
 * Drives a slot grid's scrolling and pending focus ([GridFollow]). [first]: the lazy index of the first slot (1 with
 * the wide card first), [slots] how many there are, [lanes] slots a line; [pad]: room kept beside the highlighted
 * line. [follow] off (pages slide themselves): only the pending focus. [lazyIndex] turns [SlotFocus.want] into a lazy
 * index (-1: nothing to follow). [row]: the one-row view, where the item goes to its one place instead of just into view.
 * [still]: no zoom is on its way, which has its own place for the grid. [long]: how many lines the tile on a slot covers
 * (a widget, a big tile): all of them are brought in, not the first alone.
 */
@Composable
internal fun FollowSlots(
    state: LazyGridState, nav: SlotFocus, vertical: Boolean, lanes: Int, first: Int, slots: Int, pad: Dp, follow: Boolean,
    row: RowGlide? = null, still: () -> Boolean = { true }, long: (Int) -> Int = { 1 }, lazyIndex: (Int) -> Int,
) {
    val padPx = with(LocalDensity.current) { pad.toPx() }
    val instant = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
    val now by rememberUpdatedState(Follow(vertical, lanes, first, slots, padPx, instant, row, still, long, lazyIndex))
    // The tile the D-pad moved to takes the focus once it is laid out. Reads the layout only while one waits.
    LaunchedEffect(nav, state) {
        snapshotFlow { nav.pending?.takeIf { k -> state.layoutInfo.visibleItemsInfo.any { it.key == k } } }.collect { k ->
            if (k != null && nav.pending == k) runCatching { nav.requester(k).requestFocus() }
        }
    }
    if (!follow) return
    LaunchedEffect(nav, state) {
        // A glide per change of target; one running reads the newest target every frame, so a repeat arriving
        // mid-glide only moves its goal (the flow hands over the latest once it ends, which finds nothing to do).
        snapshotFlow { nav.want }.drop(1).collect { glide(state, nav) { now }; nav.endedFor = nav.want }
    }
}

private class Follow(
    val vertical: Boolean, val lanes: Int, val first: Int, val slots: Int, val pad: Float, val instant: Boolean, val row: RowGlide?, val still: () -> Boolean, val long: (Int) -> Int,
    val lazyIndex: (Int) -> Int,
)

private suspend fun glide(state: LazyGridState, nav: SlotFocus, params: () -> Follow) {
    if (params().row != null) return glideRow(state, nav, params)
    try {
        state.scroll {
            var last = 0L
            while (true) {
                val p = params()
                val d = followDistance(state, p.lazyIndex(nav.want), p) ?: break
                if (abs(d) < GridFollow.SETTLED) break
                val step = if (p.instant) d else {
                    val t = withFrameNanos { it }
                    val dt = if (last == 0L) GridFollow.FRAME_NANOS else t - last
                    last = t
                    // Read again: the frame may have laid the grid out anew.
                    val fresh = followDistance(state, p.lazyIndex(nav.want), p) ?: break
                    if (abs(fresh) < GridFollow.SETTLED) break
                    GridFollow.step(fresh, dt, false)
                }
                // Against the end of the grid: nothing more to scroll.
                if (abs(scrollBy(step)) < 0.01f) break
                if (p.instant) break
            }
        }
    } catch (e: CancellationException) {
        // A finger took the grid (touch scrolling wins); only a real cancel of this effect goes on up.
        currentCoroutineContext().ensureActive()
    }
}

/** How far the grid has to scroll for lazy item [index] (see [GridFollow.keepDistance]); null when it can't tell. */
private fun followDistance(state: LazyGridState, index: Int, p: Follow): Float? {
    if (index < 0) return null
    val info = state.layoutInfo
    val seen = info.visibleItemsInfo
    fun start(i: LazyGridItemInfo) = if (p.vertical) i.offset.y else i.offset.x
    fun size(i: LazyGridItemInfo) = if (p.vertical) i.size.height else i.size.width
    val slotRange = p.first until p.first + p.slots
    // A tile laid out now, for the line size (every line of slots is the same size).
    val ref = seen.firstOrNull { it.index in slotRange }
    val hit = seen.firstOrNull { it.index == index }
    val spacing = info.mainAxisItemSpacing
    val (at, one) = when {
        hit != null -> start(hit) to size(hit)
        ref != null && index in slotRange ->
            GridFollow.lineStart(index, ref.index, start(ref), size(ref) + spacing, p.first, p.lanes) to size(ref)
        else -> return null
    }
    val len = if (index in slotRange) one + (p.long(index - p.first) - 1) * (one + spacing) else one
    val room = if (ref != null) GridFollow.room(p.pad, size(ref).toFloat(), spacing.toFloat()) else p.pad
    if (p.still()) seen.firstOrNull { it.index == 0 }?.let { GridFollow.toStart(start(it).toFloat(), at.toFloat(), len.toFloat(), info.viewportEndOffset.toFloat(), room) }?.let { return it }
    return GridFollow.keepDistance(at.toFloat(), len.toFloat(), info.viewportStartOffset.toFloat(), info.viewportEndOffset.toFloat(), room)
}

/** What the row has to do for item [index]: slide by [slide] px (forward positive), so that it stands at [at] ([half] wider), in slots. */
private class RowGoal(val slide: Float, val at: Float, val half: Float)

private fun rowGoal(state: LazyGridState, index: Int, p: Follow, s: RowForm): RowGoal? {
    if (index < 0) return null
    val seen = state.layoutInfo.visibleItemsInfo
    val hit = seen.firstOrNull { it.index == index }
    if (index < p.first) {
        val card = hit ?: return seen.firstOrNull { it.index >= p.first }?.let { RowGoal(it.offset.x - (it.index - p.first + 2f) * s.stride, -2f, 0f) }
        val (at, half) = cardAt(s, card.size.width)
        return RowGoal(card.offset.x + (card.size.width - s.slot) / 2f, at, half)
    }
    val zero = RowGlide.zeroOf(state, p.first, s) ?: return null
    val i = index - p.first
    val w = p.row!!.width(i)
    val at = i + (w - 1) / 2f
    return RowGoal(zero + at * s.stride, at, (w - 1) / 2f)
}

/**
 * [glide] for the one-row view: the row slides until the highlighted item is in its place, and the highlight's own
 * place along it ([RowGlide.at]) goes by the same step, taken from where the row really is after it. Each frame aims
 * at the newest target, only ever closes the distance and never passes it, whichever way the presses go.
 */
private suspend fun glideRow(state: LazyGridState, nav: SlotFocus, params: () -> Follow) {
    val row = params().row ?: return
    fun goal(): RowGoal? { val p = params(); return rowGoal(state, p.lazyIndex(nav.want), p, row.shape ?: return null) }
    var last = 0L
    suspend fun part(left: Float, instant: Boolean): Float {
        if (instant) return left
        val t = withFrameNanos { it }
        val dt = if (last == 0L) GridFollow.FRAME_NANOS else t - last
        last = t
        return GridFollow.step(left, dt, false, GridFollow.rowRate(Motion.style))
    }
    try {
        state.scroll {
            while (true) {
                val before = goal() ?: break
                if (abs(before.slide) < GridFollow.SETTLED) break
                val instant = params().instant
                val step = part(before.slide, instant)
                val now = goal() ?: break
                // The target may have changed while the frame was waited for: no further than the new one.
                val by = if (instant) now.slide else if (sign(step) == sign(now.slide) && abs(step) <= abs(now.slide)) step else GridFollow.step(now.slide, GridFollow.FRAME_NANOS, false, GridFollow.rowRate(Motion.style))
                val went = scrollBy(by)
                val after = goal() ?: break
                val stride = row.shape?.stride ?: break
                row.place(RowMath.at(row.at, now.at, now.slide / stride, after.slide / stride), row.half + (now.half - row.half) * (1f - (after.slide / now.slide).coerceIn(0f, 1f)))
                if (abs(went) < 0.01f) break
            }
        }
    } catch (e: CancellationException) {
        // A finger took the row: it goes where the finger says, the highlight stays with its tile.
        currentCoroutineContext().ensureActive()
    }
    // What is left of the highlight's own way (the row held by a finger, or stopped at an end).
    val want = nav.want
    while (nav.want == want) {
        val to = goal() ?: return
        val left = to.at - row.at
        if (abs(left) < 0.004f || params().instant) { row.place(to.at, to.half); return }
        last = 0L
        row.place(row.at + part(left * 1000f, false) / 1000f, row.half + (to.half - row.half) * 0.5f)
    }
}

/** The row with item [index] in its place at once, before the grid is laid out ([RowGlide.at] with it). */
internal fun LazyGridState.openRow(row: RowGlide, s: RowForm, index: Int, first: Int) {
    if (index < 0) return
    if (index < first) { requestScrollToItem(0); return }
    val w = row.width(index - first)
    requestScrollToItem(index, (w - 1) * s.stride / 2)
    row.place(index - first + (w - 1) / 2f, (w - 1) / 2f)
}

/**
 * Puts the one-row view on [index] whenever it can have come away from it: as the grid opens, the focus is handed back
 * (Nav.focusTick), the tiles change places ([order]) or one that was being moved is dropped ([held]). In view it
 * glides there; from further off it is there at once. [index]: the lazy index of the highlighted item now.
 */
@Composable
internal fun KeepRow(state: LazyGridState, nav: SlotFocus, row: RowGlide, index: () -> Int, first: Int, order: Any?, held: Boolean) {
    val s = row.shape ?: return
    val at by rememberUpdatedState(index)
    val instant = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
    val how by rememberUpdatedState(Follow(false, 1, first, 0, 0f, instant, row, still = { true }, long = { 1 }) { if (it >= 0) it + first else if (it == SlotFocus.CARD) 0 else -1 })
    androidx.compose.runtime.remember(state, row) { state.openRow(row, s, index(), first) }
    LaunchedEffect(state, row, Nav.focusTick, order, held, s) {
        if (held) return@LaunchedEffect
        snapshotFlow { state.layoutInfo.totalItemsCount }.first { it > at() }
        val now = at()
        if (now < 0) return@LaunchedEffect
        nav.want = if (now >= first) now - first else SlotFocus.CARD
        val shape = row.shape ?: return@LaunchedEffect
        val goal = rowGoal(state, now, how, shape)
        if (goal == null || abs(goal.slide) > state.layoutInfo.viewportSize.width) state.openRow(row, shape, now, first)
        glideRow(state, nav) { how }
    }
}
