package io.github.zahakj.tandem.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A cover on its way over the sky: which [game], from when until when, from where to where (dp from the middle of the
 * screen) and how [near] it is, from 0, far, to 1.
 */
class Drifting(
    val id: Int, val game: Int, val near: Float, val from: Long, val until: Long, val side: Float, tall: Float,
    private val x0: Float, private val y0: Float, private val x1: Float, private val y1: Float, private val beat: Int, private val phase: Float,
) {
    val wide = side / sqrt(tall)
    val high = side * sqrt(tall)
    private val long = hypot(x1 - x0, y1 - y0).coerceAtLeast(0.01f)

    /** Half the room it takes to each side, however it is tilted. */
    val roomX = wide / 2 + high / 2 * CoverDrift.LEAN + 1f
    val roomY = high / 2 + wide / 2 * CoverDrift.LEAN + 1f

    private fun part(ms: Long) = (ms - from).toFloat() / (until - from)
    /** Aside from its line and back, so it never goes straight. */
    private fun aside(ms: Long) = CoverDrift.ASIDE * SaverCare.sway(ms, beat, phase)
    fun x(ms: Long): Float = x0 + (x1 - x0) * part(ms) - (y1 - y0) / long * aside(ms)
    fun y(ms: Long): Float = y0 + (y1 - y0) * part(ms) + (x1 - x0) / long * aside(ms)
    fun tilt(ms: Long): Float = CoverDrift.TILT * SaverCare.sway(ms, beat + 4_000, phase + 0.3f)

    /** 0 before it comes and once it is gone, 1 in between. */
    fun seen(ms: Long): Float {
        val p = (minOf(ms - from, until - ms).toFloat() / CoverDrift.FADE).coerceIn(0f, 1f)
        return p * p * (3f - 2f * p)
    }
}

/**
 * The sky of the drifting covers, on a screen of [w] x [h] dp: where the clock and Pip are, and which covers drift where.
 * Each has a way, a size and a speed of its own and stays about a minute; when one has faded away another game comes in
 * where there is room for all of its way: none ever passes the clock or Pip, a near one may hide a corner of a far one, two
 * that are as near as each other keep apart, and it never starts over.
 * [tall] and [names] are the games', in the order they come; of one name only one is there at a time. Everything is
 * counted from the middle of the screen. The sky is full from [start] on; time only goes on.
 */
class CoverDrift(
    private val w: Float, private val h: Float, private val tall: List<Float> = emptyList(), private val names: List<String> = emptyList(),
    start: Long = 0L, private val pace: Float = 1f,
) {
    /** The scale of the scene: 1 on the top screen it was drawn for. */
    val u = minOf(w / 832f, h / 468f)
    val clockW = 282f * u
    val clockH = 103f * u
    val pip = 64f * u

    /** Where the clock's middle is [ms] into the run. */
    fun clockX(ms: Long): Float = 32f * u * SaverCare.sway(ms, 470_000)
    fun clockY(ms: Long): Float = 16f * u * SaverCare.sway(ms, 290_000, 0.25f)

    /** Where Pip's is: about its corner. The corner alone is too small for an hour, so every three minutes it dozes in the
     * other one below. */
    fun pipX(ms: Long): Float = (w / 2 - (90f - 46f * SaverCare.part(ms, 520_000)) * u) * (if (ms / PIP_STAY % 2 == 0L) 1 else -1)
    fun pipY(ms: Long): Float = h / 2 - (42f + (2f + 36f * SaverCare.part(ms, 520_000)) * SaverCare.part(ms, 330_000, 0.2f)) * u

    /** How much of Pip is seen, 0..1: it fades away and comes back in the other corner. */
    fun pipSeen(ms: Long): Float {
        val near = minOf(ms % PIP_STAY, PIP_STAY - ms % PIP_STAY)
        return if (ms < PIP_STAY / 2) 1f else (near / 2_500f).coerceAtMost(1f)
    }

    private val random = Random(names.hashCode())
    /** The games, the one that has waited longest first. */
    private val turns = tall.indices.toMutableList()
    /** When each of the places in the sky is free again. */
    private val free = LongArray(minOf(names.distinct().size, PLACES)) { start - BEFORE + it * 6_000L }
    private var planned = start - BEFORE - APART
    private var count = 0
    private var ways = emptyList<Drifting>()

    /** The covers there at [ms] or in the seconds after it, so their pictures are read before they are seen; the far ones first.
     * Finds the ways that are still missing, which takes too long for a frame: asked for on one thread at a time, never the main one. */
    fun shown(ms: Long): List<Drifting> {
        while (free.isNotEmpty() && planned < ms + AHEAD) {
            val place = free.indices.minBy { free[it] }
            planned = maxOf(free[place], planned + APART)
            val next = way(place, planned)
            if (next != null) ways = ways + next
            free[place] = next?.until ?: (planned + 1_000L)
        }
        ways = ways.filter { it.until > ms }
        return ways.filter { it.from <= ms + AHEAD }.sortedBy { it.near }
    }

    /** A way for the next game from [from] on, the one with the most room of a few; null while there is none. */
    private fun way(place: Int, from: Long): Drifting? {
        val there = ways.filter { it.until > from }
        val game = turns.firstOrNull { g -> there.none { names[it.game] == names[g] } } ?: return null
        val near = (when (place % 3) { 0 -> 0.85f; 1 -> 0.42f; else -> 0f }) + 0.15f * random.nextFloat()
        val until = from + 38_000 + random.nextInt(20_000)
        val side = (56f + 66f * near) * u
        val long = (2.6f + 4.5f * near) * u * pace * (until - from) / 1000f
        fun way(x0: Float, y0: Float, x1: Float, y1: Float) = Drifting(count, game, near, from, until, side, tall[game], x0, y0, x1, y1, 21_000 + random.nextInt(14_000), random.nextFloat())
        val any = way(0f, 0f, 0f, 0f)
        // The near ones reach a little over the edge, or they would have no way past the clock.
        val rx = w / 2 - any.roomX * (1f - OVER * near) - ASIDE
        val ry = h / 2 - any.roomY * (1f - OVER * near) - ASIDE
        if (rx <= 0 || ry <= 0) return null
        var best: Drifting? = null
        var most = 0f
        repeat(TRIES) {
            val to = random.nextFloat() * 2 * PI.toFloat()
            val go = long * (0.55f + 0.45f * random.nextFloat())
            val x = (random.nextFloat() * 2 - 1) * rx
            val y = (random.nextFloat() * 2 - 1) * ry
            val x1 = x + go * cos(to)
            val y1 = y + go * sin(to)
            if (abs(x1) <= rx && abs(y1) <= ry) {
                val d = way(x, y, x1, y1)
                val room = room(d, there)
                if (room <= GAP * u) return@repeat
                // Rather where the sky is empty than one on top of another.
                val score = room / 2 + apart(d, there)
                if (score > most) { best = d; most = score }
            }
        }
        if (best != null) { count++; turns.remove(game); turns.add(game) }
        return best
    }

    /** How far [d] stays from the middle of the nearest of [there], whatever their depth. */
    private fun apart(d: Drifting, there: List<Drifting>): Float {
        var least = 220f * u
        for (i in 0..8) {
            val ms = d.from + (d.until - d.from) * i / 8
            for (o in there) if (o.until > ms) least = minOf(least, hypot(d.x(ms) - o.x(ms), d.y(ms) - o.y(ms)))
        }
        return least
    }

    /** The least room [d] has on its way to the clock, to Pip and to those of the covers [there] that are as near, none at all where it would hide more than [HIDDEN] of one or be hidden so; below [GAP] it doesn't look further. */
    private fun room(d: Drifting, there: List<Drifting>): Float {
        var least = 60f * u
        var ms = d.from
        while (true) {
            val x = d.x(ms)
            val y = d.y(ms)
            fun off(ox: Float, oy: Float, rx: Float, ry: Float) = maxOf(abs(x - ox) - rx - d.roomX, abs(y - oy) - ry - d.roomY)
            least = minOf(least, off(clockX(ms), clockY(ms), clockW / 2, clockH / 2))
            // With the room its z's rise in.
            if (pipSeen(ms) > 0f) least = minOf(least, off(pipX(ms), pipY(ms) - pip * 0.2f, pip * 0.8f, pip * 0.75f))
            for (o in there) if (o.until > ms && abs(o.near - d.near) < DEPTH) least = minOf(least, off(o.x(ms), o.y(ms), o.roomX, o.roomY))
            if (least <= GAP * u) return least
            if (there.any { it.until > ms && hidden(d, it, ms) > HIDDEN }) return 0f
            if (ms >= d.until) return least
            ms = minOf(ms + 1_000, d.until)
        }
    }

    /** How much of the smaller of two is where the other one is too, 0..1. */
    internal fun hidden(a: Drifting, b: Drifting, ms: Long): Float {
        val x = minOf(a.x(ms) + a.roomX, b.x(ms) + b.roomX) - maxOf(a.x(ms) - a.roomX, b.x(ms) - b.roomX)
        val y = minOf(a.y(ms) + a.roomY, b.y(ms) + b.roomY) - maxOf(a.y(ms) - a.roomY, b.y(ms) - b.roomY)
        return if (x <= 0f || y <= 0f) 0f else x * y / (4 * minOf(a.roomX * a.roomY, b.roomX * b.roomY))
    }

    companion object {
        /** How many covers there are at most, a third of them near and a third far. */
        const val PLACES = 9
        /** How long one takes to come, and to go. */
        const val FADE = 5_000L
        /** One never comes sooner than this after another. */
        const val APART = 2_500L
        /** How far aside of its line it sways, in dp, and how far it tilts, in degrees. */
        const val ASIDE = 6f
        const val TILT = 7f
        val LEAN = sin(TILT * PI.toFloat() / 180f)
        /** How much of its half a near one may be over the edge of the screen. */
        const val OVER = 0.12f
        /** Two whose nearness is this far apart may pass each other. */
        const val DEPTH = 0.2f
        /** And then hide this much of one at most. */
        const val HIDDEN = 0.25f
        /** How long Pip dozes in one corner. */
        const val PIP_STAY = 180_000L
        private const val GAP = 6f
        private const val TRIES = 240
        private const val AHEAD = 5_000L
        private const val BEFORE = 100_000L
    }
}
