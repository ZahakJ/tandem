package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * A scrolling page on a small handheld's one screen shows whole rows only where it stops, by the D-pad or a finger: it
 * moves like any page, and once it rests a row that its edge cuts fades away. [below] is how many cards are under the last one,
 * [above] how many are over the first, and [band] the room its going leaves there. Let go of by a finger, the page goes
 * on to the nearest row's start ([Settles]); a row still cut then is not shown at all.
 */
internal class WholeRows {
    /** The scrolling part itself, as placed. */
    var view: LayoutCoordinates? = null
    val under = mutableStateMapOf<Any, Int>()
    val below: Int get() = under.values.sum()
    private val over = mutableStateMapOf<Any, Int>()
    val above: Int get() = over.values.sum()
    private val firsts = HashMap<Any, Float>()
    /** 1 once the page rests and what is cut has faded. */
    var rest: State<Float> = mutableFloatStateOf(1f)
    var resting by mutableStateOf(true)
    /** Where every row and title starts, how tall it is, and whether it is a title. */
    private class Span(val top: Float, val high: Int, val title: Boolean)
    private val spans = HashMap<Any, List<Span>>()

    /** How far the page has to go on so that it starts with a whole row, [gap] under its edge; 0 when it does. */
    fun toWhole(gap: Int): Float {
        val all = spans.values.flatten().filter { it.high > 0 }.sortedBy { it.top }
        val cut = all.lastOrNull { it.top < -1f && it.top + it.high > 1f } ?: return 0f
        val to = if (cut.title || -cut.top < cut.high / 2f) cut else all.firstOrNull { it.top > cut.top + 1f } ?: cut
        return to.top - gap
    }

    /** Where the first whole row starts, once the page rests. */
    val band: Float get() = firsts.values.minOrNull()?.takeIf { it != Float.MAX_VALUE } ?: 0f

    /** A section's title and where all of it reaches from and to. */
    class Part(val title: String, val color: Color, val top: Float, val end: Float)
    val parts = HashMap<Any, Part>()
    /** The section whose own title has gone while its rows are still here. */
    val part: Part? get() = band.let { b -> parts.values.firstOrNull { it.top < -1f && it.end > b } }

    /** [rows] of heights and cards, [gap] apart, start at [y]. */
    fun at(key: Any, y: Float, rows: List<Pair<Int, Int>>, gap: Int, title: Boolean = false) {
        val room = view?.takeIf { it.isAttached }?.size?.height ?: return
        val here = ArrayList<Span>(rows.size)
        var top = y; var up = 0; var down = 0; var first = Float.MAX_VALUE
        for ((high, cards) in rows) if (high > 0) {
            if (top + high > room + 1f) down += cards else if (top < -1f) up += cards else if (first == Float.MAX_VALUE) first = top
            here += Span(top, high, title)
            top += high + gap
        }
        under[key] = down; over[key] = up; firsts[key] = first; spans[key] = here
    }

    fun gone(key: Any) { under.remove(key); over.remove(key); firsts.remove(key); spans.remove(key); parts.remove(key) }

    /** Where [c] starts, from the view's top. */
    fun top(c: LayoutCoordinates): Float? = view?.takeIf { it.isAttached && c.isAttached }?.localPositionOf(c, Offset.Zero)?.y

    /** How much of a row from [top], [high] tall, is seen: all while it is whole or the page moves, nothing once that rests. */
    fun seen(top: Float, high: Float): Float {
        val room = view?.takeIf { it.isAttached }?.size?.height ?: return 1f
        if (high > room) return 1f
        val off = maxOf(-top, top + high - room, 0f)
        return if (off <= 1f) 1f else 1f - rest.value
    }
}

/** What isn't seen takes no tap: a finger that comes down [at] such a place, from the top of this, can only scroll. */
internal fun Modifier.noTapWhere(key: Any, unseen: (at: Float) -> Boolean): Modifier = pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (unseen(down.position.y)) down.consume()
    }
}

/** The page's stops: after a finger it goes on to a whole row, unless it is at its very end, and then it rests. */
@Composable
internal fun WholeRows.Settles(scroll: ScrollState, gap: Dp) {
    val px = with(LocalDensity.current) { gap.roundToPx() }
    rest = animateFloatAsState(if (resting) 1f else 0f, Motion.timed(120), label = "whole-rows-rest")
    LaunchedEffect(scroll, px) {
        var finger = false
        launch { scroll.interactionSource.interactions.collect { if (it is DragInteraction.Start) finger = true } }
        snapshotFlow { scroll.isScrollInProgress }.collectLatest { going ->
            if (going) { resting = false; return@collectLatest }
            // A flick begins a moment after the finger is off.
            delay(50)
            val on = if (finger && scroll.canScrollForward) toWhole(px) else 0f
            finger = false
            // Apart from this wait, which its own start ends.
            if (abs(on) > 1f) this@LaunchedEffect.launch { scroll.animateScrollBy(on, Motion.timed(200)) } else resting = true
        }
    }
}

internal val LocalWholeRows = compositionLocalOf<WholeRows?> { null }

/** Seen only while it is whole, where [WholeRows] is asked for. [cards]: what it counts for in what is below. [room]: needs so much under it too, as a title does. */
@Composable
internal fun Modifier.shownWhole(cards: Int = 0, room: Dp = 0.dp): Modifier {
    val whole = LocalWholeRows.current ?: return this
    val density = LocalDensity.current
    val at = remember { mutableFloatStateOf(0f) }
    val high = remember { mutableFloatStateOf(0f) }
    val key = remember { Any() }
    DisposableEffect(whole) { onDispose { whole.gone(key) } }
    return onGloballyPositioned { c ->
        val y = whole.top(c) ?: return@onGloballyPositioned
        at.floatValue = y
        whole.at(key, y, listOf(c.size.height to cards), 0, title = cards == 0)
        high.floatValue = c.size.height + with(density) { room.toPx() }
    }.graphicsLayer { alpha = whole.seen(at.floatValue, high.floatValue) }
        .noTapWhere(whole) { whole.seen(at.floatValue, high.floatValue) < 0.5f }
}
