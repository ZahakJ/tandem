package io.github.zahakj.tandem.music

import kotlin.math.max
import kotlin.math.min

/**
 * The light a cover lets into the room: the cover's own colors, blurred far beyond any shape, evened out so that a dark
 * cover shines too, soft at the edges and upside down, as light falls through a window. Pure, on ARGB ints.
 */
object Pane {
    /** The cover is looked at in this many spots a side, and the light drawn from a picture of [SIDE] pixels a side. */
    const val SPOTS = 8
    const val SIDE = 48
    /** The brightest a spot gets, out of 255. */
    private const val BRIGHT = 245f

    /** The average colors of [SPOTS] x [SPOTS] spots of a picture [w] by [h]. */
    fun spots(px: IntArray, w: Int, h: Int): IntArray = IntArray(SPOTS * SPOTS) { i ->
        val x0 = i % SPOTS * w / SPOTS; val x1 = max(x0 + 1, (i % SPOTS + 1) * w / SPOTS)
        val y0 = i / SPOTS * h / SPOTS; val y1 = max(y0 + 1, (i / SPOTS + 1) * h / SPOTS)
        average((y0 until min(h, y1)).flatMap { y -> (x0 until min(w, x1)).map { x -> px[y * w + x] } })
    }

    /** The average of rows [from] until [to] of [spots]. */
    fun rows(spots: IntArray, from: Int, to: Int): Int = average(spots.slice(from * SPOTS until to * SPOTS))

    /** The light of [spots], [SIDE] pixels a side, not premultiplied. */
    fun light(spots: IntArray): IntArray {
        val lift = BRIGHT / max(1, spots.maxOf { max(it shr 16 and 255, max(it shr 8 and 255, it and 255)) })
        return IntArray(SIDE * SIDE) { i ->
            val x = i % SIDE; val y = i / SIDE
            val u = ((x + .5f) / SIDE * SPOTS - .5f).coerceIn(0f, SPOTS - 1f)
            val v = ((1f - (y + .5f) / SIDE) * SPOTS - .5f).coerceIn(0f, SPOTS - 1f)
            val x0 = u.toInt(); val y0 = v.toInt()
            val x1 = min(SPOTS - 1, x0 + 1); val y1 = min(SPOTS - 1, y0 + 1)
            fun at(shift: Int): Float {
                fun s(a: Int, b: Int) = (spots[b * SPOTS + a] shr shift and 255).toFloat()
                fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
                return mix(mix(s(x0, y0), s(x1, y0), u - x0), mix(s(x0, y1), s(x1, y1), u - x0), v - y0) * lift
            }
            val r = at(16); val g = at(8); val b = at(0)
            // The dark spots of a cover let less light through, but never none.
            val shine = .35f + .65f * max(r, max(g, b)) / 255f
            ((255 * shine * soft(x) * soft(y)).toInt().coerceIn(0, 255) shl 24) or (rgb(r, g, b) and 0xFFFFFF)
        }
    }

    /** 0 at the edge, 1 a little way in. */
    private fun soft(i: Int): Float {
        val t = (min(i, SIDE - 1 - i) / (SIDE * .30f)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    private fun average(px: List<Int>): Int {
        val n = max(1, px.size).toFloat()
        return rgb(px.sumOf { it shr 16 and 255 } / n, px.sumOf { it shr 8 and 255 } / n, px.sumOf { it and 255 } / n)
    }

    private fun rgb(r: Float, g: Float, b: Float): Int =
        0xFF000000.toInt() or (r.toInt().coerceIn(0, 255) shl 16) or (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)
}
