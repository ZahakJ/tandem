package io.github.zahakj.tandem.monitor

import kotlin.math.abs

/*
 * The live frame-time graph's feed (pure, tested in FrameFeedTest).
 *
 * The graph used to be redrawn from each sample's frame times, about once a second, from SurfaceFlinger dumps taken
 * every 0.8 to 2 s: it jumped in steps, sat up to two seconds behind, and between dumps it had nothing new to show.
 * Now each frame has a place in time and the graph scrolls on its own clock, a little behind real time:
 *
 *  - Peanuts+ (schema 2 of ctl/frames.json) writes its newest game frame times with a frame counter and the time it
 *    first saw the newest one, five times a second; the sampler reads the file as often ([FrameTrack.addRing]).
 *    Frames are laid end to end from their own durations (a game frame starts where the one before ended), and that
 *    line is nudged gently towards the writer's stamps, so the writer's tick never shows as gaps or overlaps.
 *  - Any other app: SurfaceFlinger's present times, which are already exact ([FrameTrack.addPresents]).
 *  - [Playout] picks how far behind real time to draw: just more than the feed's arrival lag, so every frame is
 *    there by the time its place scrolls in. The lag eases (the scroll speeds up or slows a little, never jumps).
 *  - When frames truly stop (the game paused or closed) the graph holds still and says so; it moves again with them.
 *
 * All times are CLOCK_MONOTONIC nanoseconds (System.nanoTime, the same clock in every app and in SurfaceFlinger).
 */

/** Schema 2's ring: the writer's frame count [seq], when it first saw the newest frame [lastNs], when it wrote [nowNs], and the newest frame times (µs, oldest first). */
class PeanutsRing(val seq: Long, val lastNs: Long, val nowNs: Long, val us: IntArray)

/**
 * What the graph draws: frames ending at [ends] (ns, ascending) that took [ms]; a frame with [gap] set starts a new
 * stretch (nothing is drawn across it). [game]: the game's own frames (Peanuts+), else the display's presents.
 * [lagNs]: how late frames have been arriving lately; [newAt]: when new frames last came (0: never).
 */
class FrameWindow(
    val ends: LongArray,
    val ms: FloatArray,
    val gap: BooleanArray,
    val game: Boolean,
    val lagNs: Long,
    val newAt: Long,
) {
    val size: Int get() = ends.size
    val newest: Long get() = if (ends.isEmpty()) 0L else ends[ends.size - 1]

    /** No frame for [FrameFeed.STALE_NS] before [now]: the game stopped producing them. */
    fun stopped(now: Long): Boolean = newAt == 0L || now - newAt > FrameFeed.STALE_NS

    companion object {
        val EMPTY = FrameWindow(LongArray(0), FloatArray(0), BooleanArray(0), false, 0L, 0L)

        /** A still window from frame times alone (the screenshots, a sample without a feed): the newest ends at [end]. */
        fun of(ms: FloatArray, end: Long = 0L, game: Boolean = false): FrameWindow {
            val ends = LongArray(ms.size)
            var t = end
            for (i in ms.indices.reversed()) { ends[i] = t; t -= (ms[i] * 1e6f).toLong() }
            return FrameWindow(ends, ms.copyOf(), BooleanArray(ms.size), game, 0L, if (ms.isEmpty()) 0L else end)
        }
    }
}

object FrameFeed {
    /** No new frame for this long: stopped (a 1 s hitch still scrolls; a paused game doesn't). */
    const val STALE_NS = 1_500_000_000L
    /** The span the graph shows. */
    const val SPAN_NS = 3_000_000_000L
    /** How often the sampler reads the feed while the graph shows. */
    const val TICK_MS = 200L
    /** How often the graph redraws while it scrolls (30 a second: smooth, and half the panel's own rate). */
    const val FRAME_NS = 30_000_000L
}

/** The newest frames with their places in time, from either source. Not thread-safe: the sampler's thread owns it. */
class FrameTrack(private val capacity: Int = 1024) {
    private val ends = LongArray(capacity)
    private val ms = FloatArray(capacity)
    private val gap = BooleanArray(capacity)
    private var start = 0
    var size = 0
        private set
    /** The frames are the game's (Peanuts+), not the display's. */
    var game = false
        private set
    private var lastSeq = -1L
    private var lastNow = Long.MIN_VALUE
    /** When the game's ring last brought anything (a new write, frames or not). */
    var ringAt = 0L
        private set
    var newAt = 0L
        private set
    private val lags = ArrayDeque<LongArray>()

    private fun at(i: Int) = (start + i) % capacity
    val newest: Long get() = if (size == 0) 0L else ends[at(size - 1)]

    fun clear() { start = 0; size = 0; lastSeq = -1; lastNow = Long.MIN_VALUE; newAt = 0; ringAt = 0; lags.clear() }

    /** The game's ring is being written (a write in the last [FrameFeed.STALE_NS] before [now]). */
    fun ringLive(now: Long): Boolean = game && ringAt != 0L && now - ringAt <= FrameFeed.STALE_NS

    private fun push(end: Long, v: Float, g: Boolean) {
        if (size == capacity) { start = (start + 1) % capacity; size-- }
        val i = at(size)
        ends[i] = end; ms[i] = v; gap[i] = g
        size++
    }

    private fun lag(arrived: Long, end: Long) {
        lags.addLast(longArrayOf(arrived, (arrived - end).coerceAtLeast(0)))
        while (lags.size > 1 && arrived - lags.first()[0] > LAG_KEEP_NS) lags.removeFirst()
    }

    /** The largest arrival lag of the last few seconds. */
    val lagNs: Long get() = lags.maxOfOrNull { it[1] } ?: 0L

    /** Adds the ring read at [arrived]; returns how many frames were new. */
    fun addRing(r: PeanutsRing, arrived: Long): Int {
        if (!game) { clear(); game = true }
        if (r.nowNs == lastNow) return 0
        lastNow = r.nowNs
        ringAt = arrived
        val n = r.us.size
        if (n == 0 || r.seq == lastSeq) { if (r.seq < lastSeq) lastSeq = r.seq; return 0 }
        val fresh = lastSeq < 0 || r.seq < lastSeq || r.seq - lastSeq > n || size == 0
        val k = if (fresh) n else (r.seq - lastSeq).toInt()
        lastSeq = r.seq
        var total = 0L
        for (i in n - k until n) total += r.us[i] * 1_000L
        // Where the batch's newest frame ends: end to end after the last one, nudged a little towards the stamp.
        val stamped = r.lastNs
        var end: Long
        var newStretch = fresh
        if (fresh) end = stamped else {
            val laid = newest + total
            val err = stamped - laid
            if (abs(err) > RESYNC_NS) { end = stamped; newStretch = true } else end = laid + err.coerceIn(-NUDGE_NS, NUDGE_NS)
        }
        var t = end - total
        for (i in n - k until n) {
            val d = r.us[i] * 1_000L
            t += d
            push(t, d / 1e6f, newStretch && i == n - k)
        }
        newAt = arrived
        lag(arrived, end - total + (r.us[n - k] * 1_000L))
        return k
    }

    /**
     * Adds SurfaceFlinger presents [presents] (ns, ascending) read at [arrived]; [gapFirst]: frames went unseen
     * before the first. Ignored while the game's ring is live. Returns how many were new.
     */
    fun addPresents(presents: LongArray, gapFirst: Boolean, arrived: Long): Int {
        if (ringLive(arrived)) return 0
        if (game) { clear(); game = false }
        var added = 0
        var prev = newest
        var oldestNew = 0L
        for ((j, p) in presents.withIndex()) {
            if (p <= prev && size > 0) continue
            val d = if (size == 0) 0L else p - prev
            val g = size == 0 || (j == 0 && gapFirst) || d > PAUSE_NS
            push(p, if (g) 0f else d / 1e6f, g)
            if (added == 0) oldestNew = p
            prev = p
            added++
        }
        if (added > 0) { newAt = arrived; lag(arrived, oldestNew) }
        return added
    }

    /** The frames that end within [spanNs] (and the lag's worth more) before the newest, for the graph. */
    fun window(spanNs: Long = FrameFeed.SPAN_NS): FrameWindow {
        if (size == 0) return FrameWindow(LongArray(0), FloatArray(0), BooleanArray(0), game, lagNs, newAt)
        val from = newest - spanNs - MAX_DELAY_NS
        var first = size - 1
        while (first > 0 && ends[at(first - 1)] >= from) first--
        val n = size - first
        val e = LongArray(n); val m = FloatArray(n); val g = BooleanArray(n)
        for (i in 0 until n) { val s = at(first + i); e[i] = ends[s]; m[i] = ms[s]; g[i] = gap[s] }
        return FrameWindow(e, m, g, game, lagNs, newAt)
    }

    companion object {
        /** The writer's stamp and the laid line further apart than this: start again from the stamp. */
        const val RESYNC_NS = 300_000_000L
        /** At most this much nudge towards the stamp per batch (well under a pixel). */
        const val NUDGE_NS = 3_000_000L
        const val LAG_KEEP_NS = 5_000_000_000L
        const val PAUSE_NS = 1_000_000_000L
        const val MAX_DELAY_NS = 3_000_000_000L
    }
}

/**
 * The graph's clock: real time minus a delay just over the feed's lag, so frames have arrived by the time their place
 * scrolls in. The delay follows the lag at a limited rate (the scroll runs between 0.8 and 1.2 times real speed while
 * it adjusts), so it never jumps. Frames stopped: the clock stops [FrameFeed.STALE_NS] after the last new ones.
 */
class Playout(private val minNs: Long = 80_000_000L, private val maxNs: Long = FrameTrack.MAX_DELAY_NS) {
    var delayNs = -1L
        private set
    private var lastNow = 0L

    fun reset() { delayNs = -1L; lastNow = 0L }

    /** Where the graph's right edge is at [now] for [w]. */
    fun at(now: Long, w: FrameWindow): Long {
        val target = (w.lagNs + MARGIN_NS).coerceIn(minNs, maxNs)
        if (delayNs < 0 || lastNow == 0L) delayNs = target
        else {
            val dt = (now - lastNow).coerceIn(0L, 200_000_000L)
            val step = (dt * RATE).toLong()
            delayNs += (target - delayNs).coerceIn(-step, step)
        }
        lastNow = now
        val clock = if (w.stopped(now) && w.newAt != 0L) minOf(now, w.newAt + FrameFeed.STALE_NS) else now
        return clock - delayNs
    }

    companion object {
        const val MARGIN_NS = 40_000_000L
        const val RATE = 0.2
    }
}
