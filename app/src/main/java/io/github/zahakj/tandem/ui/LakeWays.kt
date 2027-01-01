package io.github.zahakj.tandem.ui

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/**
 * A lantern on its way up: from the shore, growing as it comes nearer, [near] ones with the cover of [game] (-1: plain
 * paper) until they leave over the top, the others tiny and far off until they are lost in the sky. In dp, heights
 * counted from the shore up. [tall] is how high it is for its width.
 */
internal class Floating(
    val id: Int, val near: Boolean, val game: Int, val size: Float, val tall: Float, val from: Long, val until: Long,
    private val start: Float, private val drift: Float, private val rise: Float, private val beat: Int, private val phase: Float,
) {
    fun part(ms: Long): Float = ((ms - from).toFloat() / (until - from)).coerceIn(0f, 1f)
    fun wide(ms: Long): Float = size * if (near) 0.32f + 0.68f * LakeArt.smooth(part(ms) / 0.55f) else 0.75f + 0.25f * part(ms)
    /** Its middle: carried by a light wind, and swaying in it. */
    fun x(ms: Long): Float = start + drift * part(ms) + (if (near) 4f else 2f) * SaverCare.sway(ms, beat, phase)
    fun y(ms: Long): Float = 3f + rise * part(ms)
    fun tilt(ms: Long): Float = 3f * SaverCare.sway(ms, beat * 2 / 3, phase + 0.2f)
    fun seen(ms: Long): Float = LakeArt.smooth((ms - from) / 7_000f) * if (near) 1f else LakeArt.smooth((until - ms) / 12_000f)
    /** How much of its light lies on the water: gone by the time it leaves over the top, where the light is still near us. */
    fun shine(ms: Long): Float = seen(ms) * if (near) LakeArt.smooth((until - ms) / 14_000f) else 1f
    /** Its flame, never quite still: about 1. */
    fun flicker(ms: Long): Float = 1f + 0.05f * SaverCare.sway(ms, 1_300 + id % 7 * 90, phase) + 0.05f * SaverCare.sway(ms, 3_700, phase * 3f)
}

/**
 * Which lanterns are over the lake when, on a sky of [w] x [h] dp over the shore. One goes up now and then, each on a way
 * where it touches no other, nor the clock at the start of the sky, nor the sun or the moon ([light], from the start of
 * the sky and from the shore up). The same for both screens of a run, from its beginning on, for time only goes on.
 * [talls] and [names] are the games', in the order they come; of one name only one is up at a time.
 */
internal class LakeWays(
    private val w: Float, private val h: Float, private val talls: List<Float>, private val names: List<String>, private val pace: Float = 1f,
    private val light: (Long) -> Pair<Float, Float>?,
) {
    private val random = Random(names.hashCode())
    private val turns = talls.indices.toMutableList()
    private var count = 0
    private val nears = LongArray(NEAR) { ((-BEFORE + it * 20_000L) / pace).toLong() }
    private val fars = LongArray(FAR) { ((-BEFORE + it * 3_000L) / pace).toLong() }
    private var near = emptyList<Floating>()
    private var far = emptyList<Floating>()
    private var last = -1L
    private var there = emptyList<Floating>()

    /** Those up at [ms] or in the seconds after it, so their pictures are read before they are seen; the far ones first.
     * Finds the ways that are still missing, which takes too long for a frame: never asked for on the main thread. */
    @Synchronized fun shown(ms: Long): List<Floating> {
        if (ms == last) return there
        // The near ones long before their time, so that a far one knows on all of its way what will pass it.
        while (nears.min() <= ms + (FAR_LIFE / pace).toLong() + 2 * SOON) {
            val p = nears.indices.minBy { nears[it] }
            val from = nears[p]
            val next = plan(true, from, near.filter { it.until > from })
            if (next != null) near = near + next
            nears[p] = next?.until ?: (from + 2_000)
        }
        while (fars.min() <= ms + SOON) {
            val p = fars.indices.minBy { fars[it] }
            val from = fars[p]
            val next = plan(false, from, (near + far).filter { it.until > from })
            if (next != null) far = far + next
            fars[p] = next?.until ?: (from + 2_000)
        }
        near = near.filter { it.until > ms }
        far = far.filter { it.until > ms }
        there = (far + near.sortedBy { it.size }).filter { it.from <= ms + SOON }
        last = ms
        return there
    }

    private fun plan(near: Boolean, from: Long, others: List<Floating>): Floating? {
        val game = if (near) turns.firstOrNull { g -> others.none { it.game >= 0 && names[it.game] == names[g] } } ?: -1 else -1
        val tall = LakeArt.tall(if (game >= 0) talls[game] else 1.15f)
        repeat(TRIES) {
            val size = if (near) 46f + 46f * random.nextFloat() else 5f + 11f * random.nextFloat() * random.nextFloat()
            val life = ((if (near) 105_000 + random.nextInt(20_000) else 45_000 + random.nextInt((FAR_LIFE - 45_000).toInt())) / pace).toLong()
            val x = size / 2 + 8f + random.nextFloat() * (w - size - 16f)
            val drift = if (near) -10f + 50f * random.nextFloat() else -5f + 25f * random.nextFloat()
            val rise = if (near) h + size * 0.9f else minOf(h * 0.95f, life * pace / 1000f * (1.6f + 2.2f * random.nextFloat()))
            val d = Floating(count, near, game, size, tall, from, from + life, x, drift, rise, 17_000 + random.nextInt(9_000), random.nextFloat())
            if (x + drift > size / 2 + 6f && x + drift < w - size / 2 - 6f && free(d, others)) {
                count++
                if (game >= 0) { turns.remove(game); turns.add(game) }
                return d
            }
        }
        return null
    }

    private fun free(d: Floating, others: List<Floating>): Boolean {
        var ms = d.from
        while (true) {
            val x = d.x(ms); val y = d.y(ms)
            val s = d.wide(ms); val high = s * d.tall
            light(ms)?.let { (lx, ly) -> if (hypot(x - lx, y - ly) < LIGHT + high * 0.6f) return false }
            if (x - s / 2 < CLOCK_W && y + high / 2 > h - CLOCK_H) return false
            for (o in others) if (o.until > ms && o.from <= ms) {
                val os = o.wide(ms)
                // A tiny one under a large one needs more: the rim and the tilt reach past its paper.
                val gap = if (d.near && o.near) 8f else if (d.near || o.near) 12f else 4f
                if (abs(x - o.x(ms)) < (s + os) / 2 + gap && abs(y - o.y(ms)) < (high + os * o.tall) / 2 + gap) return false
            }
            if (ms >= d.until) return true
            ms = minOf(ms + 1_000, d.until)
        }
    }

    companion object {
        /** Where the sun or the moon is at [hour], on a sky of [w] x [h], from its start and from the shore up. */
        fun light(hour: Float, ms: Long, w: Float, h: Float): Pair<Float, Float>? {
            val p = SkyAt.light(hour)
            return if (p < 0) null else w * SaverCare.lightX(p, ms) to h * (1f - SaverCare.lightY(p, ms))
        }

        const val NEAR = 7
        const val FAR = 26
        /** The longest a far one is there. */
        private const val FAR_LIFE = 90_000L
        private const val SOON = 5_000L
        private const val BEFORE = 150_000L
        private const val TRIES = 120
        /** How large the sun and the moon are, with some room, and what the clock needs. */
        private const val LIGHT = 25f
        const val CLOCK_W = 272f
        const val CLOCK_H = 125f
    }
}
