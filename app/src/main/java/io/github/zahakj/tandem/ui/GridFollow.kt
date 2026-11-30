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
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign

/**
 * A held D-pad on the icon grid, like the 3DS HOME menu: the highlight steps on every key repeat, worked out from the
 * slots (SlotNav), and the grid glides after it. The grid's own focus scrolling is off ([NoAutoScrolling]): it only
 * scrolled once focus had landed, and a tile past the edge isn't laid out, so a held direction stalled there. Here
 * the scroll follows where the highlight is going ([SlotFocus.want]), retargeted every frame, so a repeat arriving
 * mid-glide just moves the goal; the tile it names takes the focus as soon as it is laid out ([SlotFocus.pending]).
 * Plain arithmetic below, the composable at the end.
 */
internal object GridFollow {
    /** How quickly the glide closes the distance left, per second (exponential: about 95% in 0.11 s). */
    const val RATE = 28f
    /** The glide never crawls: at least this many px a frame, until it is there. */
    const val MIN_STEP = 2f
    /** Close enough: the glide stops (and with it every frame). */
    const val SETTLED = 0.5f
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
    fun step(delta: Float, dtNanos: Long, instant: Boolean): Float {
        if (instant) return delta
        val dt = (dtNanos.coerceIn(0L, 100_000_000L)) / 1e9f
        val s = delta * (1f - exp(-RATE * dt))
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
}

/**
 * Drives a slot grid's scrolling and pending focus ([GridFollow]). [first]: the lazy index of the first slot (1 with
 * the wide card first), [slots] how many there are, [lanes] slots a line; [pad]: room kept beside the highlighted
 * line. [follow] off (pages slide themselves): only the pending focus. [lazyIndex] turns [SlotFocus.want] into a lazy
 * index (-1: nothing to follow).
 */
@Composable
internal fun FollowSlots(
    state: LazyGridState, nav: SlotFocus, vertical: Boolean, lanes: Int, first: Int, slots: Int, pad: Dp, follow: Boolean,
    lazyIndex: (Int) -> Int,
) {
    val padPx = with(LocalDensity.current) { pad.toPx() }
    val instant = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
    val now by rememberUpdatedState(Follow(vertical, lanes, first, slots, padPx, instant, lazyIndex))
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
        snapshotFlow { nav.want }.drop(1).collect { glide(state, nav) { now } }
    }
}

private class Follow(
    val vertical: Boolean, val lanes: Int, val first: Int, val slots: Int, val pad: Float, val instant: Boolean, val lazyIndex: (Int) -> Int,
)

private suspend fun glide(state: LazyGridState, nav: SlotFocus, params: () -> Follow) {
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
    val (at, len) = when {
        hit != null -> start(hit) to size(hit)
        ref != null && index in slotRange ->
            GridFollow.lineStart(index, ref.index, start(ref), size(ref) + spacing, p.first, p.lanes) to size(ref)
        else -> return null
    }
    val room = if (ref != null) GridFollow.room(p.pad, size(ref).toFloat(), spacing.toFloat()) else p.pad
    return GridFollow.keepDistance(at.toFloat(), len.toFloat(), info.viewportStartOffset.toFloat(), info.viewportEndOffset.toFloat(), room)
}
