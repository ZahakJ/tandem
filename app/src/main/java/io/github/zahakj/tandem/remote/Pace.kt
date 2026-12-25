package io.github.zahakj.tandem.remote

import kotlin.math.ceil

/**
 * How fast a download comes and how long it still takes, said only while it is steady: nothing for the first seconds,
 * nothing on a line that comes and goes, and a time that counts down instead of jumping about. Plain arithmetic over
 * the byte counts it is handed ([at]).
 */
class Pace {
    private var id: String? = null
    private val seen = ArrayDeque<Pair<Long, Long>>()
    private var saidAt = 0L
    private var bad = 0
    /** Seconds behind [left], for when it may go up again. */
    private var secs = 0.0

    /** Bytes a second, or null. */
    var speed: Long? = null
        private set
    /** Minutes left, rounded the coarser the longer it takes (0: under one), or null. */
    var left: Int? = null
        private set

    /** [got] of [total] bytes of [job] are here at [now] (ms); null for [job] or [got] while nothing comes. */
    fun at(now: Long, job: String?, got: Long?, total: Long) {
        if (job != id || got == null || (seen.isNotEmpty() && got < seen.last().second)) { id = job; clear() }
        // Until its first bytes the count is 0, also for one that goes on from the middle.
        if (job == null || got == null || got <= 0) return
        seen.addLast(now to got)
        while (now - seen.first().first > WINDOW) seen.removeFirst()
        if (now - seen.first().first < LEAST || now - saidAt < EVERY) return
        saidAt = now
        val (t0, b0) = seen.first()
        val r = rate(t0, b0, now, got)
        // Steady: no fifth of the window is much slower than all of it.
        val marks = (0..5).map { k -> seen.minBy { kotlin.math.abs(it.first - (t0 + (now - t0) * k / 5)) } }
        if (marks.zipWithNext().any { (a, b) -> rate(a.first, a.second, b.first, b.second) < r * EVEN }) { if (++bad >= PATIENCE) { speed = null; left = null }; return }
        bad = 0
        speed = r.toLong()
        val s = (total - got).coerceAtLeast(0) / r
        val m = minutes(s)
        if (left.let { it == null || m < it } || s > secs * 1.25 + 30) { left = m; secs = s }
    }

    private fun clear() { seen.clear(); speed = null; left = null; bad = 0; saidAt = 0; secs = 0.0 }

    private fun rate(t0: Long, b0: Long, t1: Long, b1: Long): Double = if (t1 <= t0) 0.0 else (b1 - b0) * 1000.0 / (t1 - t0)

    private fun minutes(s: Double): Int = when {
        s < 55 -> 0
        s <= 600 -> ceil(s / 60 - 0.2).toInt().coerceAtLeast(1)
        s < HOURS * 60 -> (ceil(s / 300) * 5).toInt()
        else -> (s / 3600).let { Math.round(it).toInt() } * 60
    }

    companion object {
        /** From this many minutes on [left] is whole hours. */
        const val HOURS = 90
        private const val WINDOW = 15_000L
        private const val LEAST = 6_000L
        private const val EVERY = 3_000L
        private const val EVEN = 0.4
        private const val PATIENCE = 2
    }
}
