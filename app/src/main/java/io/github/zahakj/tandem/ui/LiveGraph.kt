package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.monitor.FrameFeed
import io.github.zahakj.tandem.monitor.FrameMath
import io.github.zahakj.tandem.monitor.FrameWindow
import io.github.zahakj.tandem.monitor.Playout
import io.github.zahakj.tandem.monitor.Snapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/*
 * The frame-time graph both monitor faces draw (the middle button's panel, MonitorHub, and the full panel,
 * MonitorPanel): one bar a frame, as wide as the frame was long, on a true time axis that scrolls on its own clock
 * (FrameFeed.kt) instead of jumping once a second. It redraws 30 times a second while frames come, only the Canvas
 * (no recomposition), and not at all once they stop: then the bars hold still, faded, until frames come again.
 */

/** Bars off the beat: for the game's own frames, slower than the target by more than 15 % (Peanuts+' own "on pace"). */
internal fun offPace(ms: Float, targetMs: Float, game: Boolean, refreshMs: Float, cadence: Int): Boolean =
    if (game) targetMs > 0f && ms > targetMs * 1.15f else FrameMath.offBeat(ms, refreshMs, cadence)

/** The scale's top (ms) for frames [ms] around [targetMs]: room for twice the target and the slowest few. */
internal fun graphTop(ms: FloatArray, from: Int, targetMs: Float): Float {
    val n = ms.size - from
    var p = targetMs
    if (n > 0) {
        val s = ms.copyOfRange(from, ms.size).also { it.sort() }
        p = FrameMath.quantile(s, 0.97f)
    }
    return maxOf(targetMs * 2.2f, p * 1.15f).coerceIn(20f, 250f)
}

/**
 * The graph for [snap]. [bar] on-pace bars, [off] the others, [line] the target's dashed line; [lowFps] the 1 % low,
 * drawn as a thin [lowColor] line.
 */
@Composable
fun LiveFrameGraph(snap: Snapshot, modifier: Modifier, bar: Color, off: Color, line: Color, lowFps: Float? = null, lowColor: Color = line) {
    val live = snap.live
    val f = snap.frames
    val refreshMs = if (snap.refreshHz > 0f) 1000f / snap.refreshHz else 0f
    val cadence = f?.cadence ?: 1
    // The game's own frames aim at the real frames' target (with frame generation on, the display's cadence counts made-up
    // frames too); the display's presents keep the display's beat.
    val gameTarget = snap.target?.takeIf { it > 0f }?.let { 1000f / it }
    val displayTarget = f?.let { if (it.target > 0f) 1000f / it.target else it.p50 }
    val clock = remember { mutableLongStateOf(0L) }
    val playout = remember(live) { Playout() }
    // The eased scale: its value and when it was last stepped.
    val eased = remember { floatArrayOf(Float.NaN) }
    val easedAt = remember { longArrayOf(0L) }
    val still = remember(snap.graph) { FrameWindow.of(snap.graph) }
    if (live != null) {
        LaunchedEffect(live) {
            while (true) {
                withFrameNanos { }
                val now = System.nanoTime()
                val w = live.window
                if (w.size == 0 || w.stopped(now)) {
                    // Nothing comes: one last frame to show it held, then no drawing until the feed changes.
                    clock.longValue = now
                    snapshotFlow { live.window }.first { it !== w && it.size > 0 && !it.stopped(System.nanoTime()) }
                    continue
                }
                clock.longValue = now
                // Asleep until the next step, not woken on every vsync: at 120 Hz that kept Tandem's frame clock (and the
                // composition under it) running four times as often as the graph moves.
                delay(FrameFeed.FRAME_NS / 1_000_000 - 4)
            }
        }
    }
    Canvas(modifier.mirroredInRtl()) {
        val now = clock.longValue
        val w = live?.window?.takeIf { it.size > 0 } ?: still
        if (w.size == 0) return@Canvas
        val right = if (w === still) w.newest else playout.at(now, w)
        // A still picture (the screenshots) fills the width with what it has; the live graph always shows the same span.
        val span = (if (w === still) minOf(FrameFeed.SPAN_NS, (w.newest - w.ends[0] + (w.ms[0] * 1e6f).toLong()).coerceAtLeast(1L)) else FrameFeed.SPAN_NS).toFloat()
        val from = w.ends.indexOfFirst { it >= right - FrameFeed.SPAN_NS }.coerceAtLeast(0)
        val target = (if (w.game) gameTarget ?: displayTarget else displayTarget) ?: w.ms.filter { it > 0f }.average().toFloat().takeIf { it > 0f } ?: 16.7f
        val wantTop = graphTop(w.ms, from, target)
        val top = if (eased[0].isNaN() || w === still) wantTop else {
            val dt = ((now - easedAt[0]).coerceAtLeast(0L) / 250e6f).coerceIn(0f, 1f)
            eased[0] + (wantTop - eased[0]) * dt
        }
        eased[0] = top; easedAt[0] = now
        val stopped = live != null && w !== still && w.stopped(now)
        val dim = if (stopped) 0.45f else 1f
        val gap = 1.dp.toPx()
        val fade = size.width * 0.3f
        for (i in w.size - 1 downTo 0) {
            val e = w.ends[i]
            if (e > right) continue
            val xr = size.width - (right - e) / span * size.width
            if (xr <= 0f) break
            if (w.gap[i] || w.ms[i] <= 0f) continue
            val ms = w.ms[i]
            val xl = xr - ms * 1e6f / span * size.width
            val h = size.height * (ms / top).coerceAtMost(1f)
            val a = (if (xr < fade) 0.35f + 0.5f * (xr / fade) else 0.85f) * dim
            val color = if (offPace(ms, target, w.game, refreshMs, cadence)) off.copy(alpha = minOf(1f, a + 0.15f)) else bar.copy(alpha = a)
            val l = maxOf(0f, xl + gap / 2)
            drawRect(color, Offset(l, size.height - h), Size((xr - gap / 2 - l).coerceAtLeast(gap), h))
        }
        val y = size.height * (1f - (target / top).coerceAtMost(1f))
        drawLine(line, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        // The 1 % low is of real frames: not drawn over shown frames that frame generation fills with made-up ones.
        if (lowFps != null && lowFps > 0f && (w.game || !snap.fg)) {
            val ly = size.height * (1f - ((1000f / lowFps) / top).coerceAtMost(1f))
            drawLine(lowColor, Offset(0f, ly), Offset(size.width, ly), strokeWidth = 1.2.dp.toPx())
        }
    }
}
