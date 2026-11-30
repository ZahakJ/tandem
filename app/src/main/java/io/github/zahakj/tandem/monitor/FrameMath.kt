package io.github.zahakj.tandem.monitor

import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Frame timing from SurfaceFlinger (pure, tested in FrameMathTest): what really reached the screen.
 *
 * `dumpsys SurfaceFlinger --latency '<layer>'` prints the display's refresh period (ns) on its first line, then one line
 * per frame of the layer's last 127 or so: when the app wanted it shown, when it really was shown (the present fence)
 * and when its GPU work was done, all CLOCK_MONOTONIC nanoseconds (System.nanoTime's clock). A frame still waiting for
 * its fence reads INT64_MAX, an empty slot 0. The gaps between real present times are the frame times the player saw:
 * an emulator's own counter can count frames it handed over (or held ones twice), this can't. Tandem polls the dump
 * every second or two and keeps the newest presents ([FrameLine]); 127 frames cover 2 s even at 60 fps.
 *
 * What it cannot see: whether two presented frames held the same picture. Only the game (Peanuts+, PeanutsFrames)
 * knows that, so the display frame rate is labelled as such.
 */

/** One `--latency` dump: the refresh period and the presented frames' times (ns, ascending, valid ones only). */
class LatencyDump(val refreshNs: Long, val presents: LongArray, val readies: LongArray) {
    val refreshHz: Float get() = if (refreshNs > 0) 1e9f / refreshNs else 0f
}

object SfLatency {
    /** A frame whose present fence hasn't signalled yet. */
    const val PENDING = Long.MAX_VALUE

    private val space = Regex("\\s+")

    /** Reads a dump; null when it has no refresh period (no such layer, no Shizuku, an error message). */
    fun parse(text: String?): LatencyDump? {
        text ?: return null
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return null
        val refresh = lines[0].toLongOrNull()?.takeIf { it in 1_000_000L..200_000_000L } ?: return null
        val p = ArrayList<Long>(lines.size)
        val r = ArrayList<Long>(lines.size)
        var last = Long.MIN_VALUE
        for (i in 1 until lines.size) {
            val parts = lines[i].split(space)
            if (parts.size < 3) continue
            val present = parts[1].toLongOrNull() ?: continue
            if (present <= 0L || present == PENDING) continue
            // Ascending and distinct: a slot written twice, or the ring's seam, never makes a 0 ms frame.
            if (present <= last) continue
            last = present
            p += present
            r += parts[2].toLongOrNull()?.takeIf { it > 0 && it != PENDING } ?: present
        }
        return LatencyDump(refresh, p.toLongArray(), r.toLongArray())
    }

    /** The number of frames a dump holds at most (FrameTracker's ring, one slot spare). */
    const val RING = 127
}

/**
 * The newest presented frames, across dumps: each dump overlaps the last, so only presents after the newest kept one
 * are added. A full dump whose oldest frame is already newer than the newest kept one means frames went unseen
 * between polls: the next frame starts a new stretch ([gapBefore]) and no frame time is made across the gap.
 */
class FrameLine(private val capacity: Int = 2048) {
    private val t = LongArray(capacity)
    private val gap = BooleanArray(capacity)
    private var start = 0
    var size = 0
        private set
    var refreshNs = 0L
        private set

    fun at(i: Int): Long = t[(start + i) % capacity]
    fun gapBefore(i: Int): Boolean = gap[(start + i) % capacity]
    val newest: Long get() = if (size == 0) 0L else at(size - 1)

    fun clear() { start = 0; size = 0 }

    /** Adds [d]'s new frames; returns how many were new. */
    fun add(d: LatencyDump): Int {
        if (d.refreshNs > 0) refreshNs = d.refreshNs
        val ps = d.presents
        if (ps.isEmpty()) return 0
        val last = newest
        var first = 0
        while (first < ps.size && ps[first] <= last) first++
        if (first == ps.size) return 0
        // Nothing overlapped: if the dump was full, frames were missed in between.
        val missed = size > 0 && first == 0 && ps.size >= SfLatency.RING - 2
        for (i in first until ps.size) push(ps[i], gap = (i == first && (missed || size == 0)))
        return ps.size - first
    }

    private fun push(v: Long, gap: Boolean) {
        if (size == capacity) { start = (start + 1) % capacity; size-- }
        val i = (start + size) % capacity
        t[i] = v
        this.gap[i] = gap
        size++
    }

    /**
     * The frame times (ms) of the frames presented in the [windowNs] up to the newest one, oldest first. A time across a
     * gap, or longer than [PAUSE_MS] (the game paused, a static menu that stopped presenting), isn't a frame time.
     */
    fun intervals(windowNs: Long): FloatArray {
        if (size < 2) return FloatArray(0)
        val from = newest - windowNs
        val out = ArrayList<Float>()
        for (i in 1 until size) {
            val b = at(i)
            if (b < from) continue
            if (gapBefore(i)) continue
            val ms = (b - at(i - 1)) / 1e6f
            if (ms <= 0f || ms > PAUSE_MS) continue
            out += ms
        }
        return out.toFloatArray()
    }

    companion object {
        /** Longer than this between two presents is a pause, not a frame. */
        const val PAUSE_MS = 1_000f
    }
}

/** What a stretch of frame times says. Times in ms; rates in frames a second. */
data class FrameStats(
    val frames: Int,
    val fps: Float,
    val p50: Float,
    val p95: Float,
    val p99: Float,
    /** The mean of the slowest 1 % of frames, as a rate. */
    val low1: Float,
    /** Standard deviation of the frame times. */
    val stdev: Float,
    /** The cadence: how many refreshes most frames stay on screen (1 at full rate, 2 at half…). */
    val cadence: Int,
    /** The rate that cadence aims at: refresh / cadence. */
    val target: Float,
    /** Share (0..1) of frames that stayed a different number of refreshes than [cadence]. */
    val offCadence: Float,
    /** Frames held on screen longer than the cadence (each one a visible hitch). */
    val held: Int,
    /** Frames that took more than twice the median and 50 ms or more: stutters anyone sees. */
    val stutters: Int,
) {
    /** Running slower than the cadence it aims at. */
    val behind: Boolean get() = target > 0f && fps < target * 0.93f
}

object FrameMath {
    /** The [q] quantile (0..1) of [sorted], nearest rank. */
    fun quantile(sorted: FloatArray, q: Float): Float {
        if (sorted.isEmpty()) return Float.NaN
        val i = ((sorted.size - 1) * q).roundToInt().coerceIn(0, sorted.size - 1)
        return sorted[i]
    }

    /** Stats of [ms] (oldest first) on a panel refreshing every [refreshMs]; null with fewer than [MIN_FRAMES]. */
    fun stats(ms: FloatArray, refreshMs: Float): FrameStats? {
        val n = ms.size
        if (n < MIN_FRAMES) return null
        var sum = 0.0
        var sq = 0.0
        for (v in ms) { sum += v; sq += v.toDouble() * v }
        val mean = sum / n
        val stdev = sqrt((sq / n - mean * mean).coerceAtLeast(0.0)).toFloat()
        val sorted = ms.copyOf().also { it.sort() }
        val worst = (n / 100).coerceAtLeast(1)
        var worstSum = 0.0
        for (i in n - worst until n) worstSum += sorted[i]
        val low1 = (1000.0 / (worstSum / worst)).toFloat()
        val p50 = quantile(sorted, 0.5f)
        var cadence = 1
        var off = 0f
        var held = 0
        var target = 0f
        if (refreshMs > 0f) {
            val counts = IntArray(MAX_CADENCE + 1)
            val ks = IntArray(n) { (ms[it] / refreshMs).roundToInt().coerceIn(1, MAX_CADENCE) }
            for (k in ks) counts[k]++
            for (k in 1..MAX_CADENCE) if (counts[k] > counts[cadence]) cadence = k
            var offN = 0
            for (k in ks) { if (k != cadence) offN++; if (k > cadence) held++ }
            off = offN.toFloat() / n
            target = 1000f / (refreshMs * cadence)
        }
        val stutterAt = maxOf(p50 * 2f, 50f)
        val stutters = ms.count { it > stutterAt }
        return FrameStats(
            frames = n, fps = (n * 1000.0 / sum).toFloat(), p50 = p50, p95 = quantile(sorted, 0.95f), p99 = quantile(sorted, 0.99f),
            low1 = low1, stdev = stdev, cadence = cadence, target = target, offCadence = off, held = held, stutters = stutters,
        )
    }

    /** Whether one frame time is off the cadence (drawn highlighted in the graph). */
    fun offBeat(ms: Float, refreshMs: Float, cadence: Int): Boolean =
        refreshMs > 0f && (ms / refreshMs).roundToInt().coerceIn(1, MAX_CADENCE) != cadence

    /**
     * How long to wait before the next `--latency` poll so no frame is lost between two at [fps]: three quarters of
     * the ring's span, between [minMs] and [maxMs]. Unknown rate: [maxMs].
     */
    fun pollMs(fps: Float, minMs: Long = 800, maxMs: Long = 2_000): Long {
        if (!(fps > 1f)) return maxMs
        val span = SfLatency.RING / fps * 1000f * 0.75f
        return span.toLong().coerceIn(minMs, maxMs)
    }

    const val MIN_FRAMES = 8
    const val MAX_CADENCE = 8
}
