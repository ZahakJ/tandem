package io.github.zahakj.tandem.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/*
 * The words and the clock on the big picture (BigPicture.kt): light or dark, each as its own part of the picture asks.
 * Dark words on light art need no shade at all. Where a shade is needed it is one even fall from side to side, as deep as the
 * words need and no deeper, that comes in over nearly half the screen: never a patch round something.
 */

/** A shade over the whole width: how deep at each of [STEPS] + 1 heights from top to foot, black or ([pale]) white. */
internal class BigShade(val depth: FloatArray, val pale: Boolean) {
    fun at(y: Float): Float {
        val p = (y * STEPS).coerceIn(0f, STEPS.toFloat()); val i = p.toInt().coerceAtMost(STEPS - 1)
        return depth[i] + (depth[i + 1] - depth[i]) * (p - i)
    }

    companion object {
        const val STEPS = 48
        fun of(pale: Boolean, depth: (Float) -> Float) = BigShade(FloatArray(STEPS + 1) { depth(it / STEPS.toFloat()).coerceIn(0f, 1f) }, pale)

        /** [a] on its way to [b], [e] of it done; null for none. One brush, so halfway there is no lighter than either end. */
        fun brush(a: BigShade?, b: BigShade?, e: Float): Brush? {
            var most = 0f
            val stops = Array(STEPS + 1) { i ->
                val x = (a?.depth?.get(i) ?: 0f) * (1f - e); val y = (b?.depth?.get(i) ?: 0f) * e
                val all = x + y; most = maxOf(most, all)
                val grey = if (all <= 0f) 0f else ((if (a?.pale == true) x else 0f) + (if (b?.pale == true) y else 0f)) / all
                i / STEPS.toFloat() to Color(grey, grey, grey, all.coerceIn(0f, 1f))
            }
            return if (most < 0.004f) null else Brush.verticalGradient(*stops)
        }
    }
}

/** What one picture asks for: [words] and [clock] light or dark, the shade under each, and whether its logo can be seen ([logo]). */
internal class BigInk(val words: Boolean, val foot: BigShade, val clock: Boolean, val top: BigShade?, val logo: Boolean) {
    companion object {
        /** The lightest grey light words are left on, and the darkest for dark ones: 4.5:1 with a little to spare. */
        const val LIGHT_ON = 0.42f
        const val DARK_ON = 0.5f
        /** The same for the clock, whose white is whole. */
        private const val CLOCK_ON = 0.45f
        val Dark = Color(0xFF0B0B12)

        /** Art is light enough for dark words from here, and a pale shade may be this deep to help them. */
        private const val PALE_FROM = 0.62f
        private const val PALE_MOST = 0.4f
        /** How much of the height a shade takes to come in. */
        private const val SOFT = 0.5f

        private fun smooth(from: Float, to: Float, v: Float): Float { val t = ((v - from) / (to - from)).coerceIn(0f, 1f); return t * t * t * (t * (t * 6f - 15f) + 10f) }

        /** The foot of every picture light words stand on. It begins with nothing, so no line is seen on a light sky. */
        fun base(y: Float): Float = ((y - 0.28f) / 0.72f).coerceAtLeast(0f).pow(1.6f) * 0.74f

        private fun black(grey: Float, on: Float = LIGHT_ON) = if (grey <= on) 0f else (grey - on) / grey
        private fun white(grey: Float) = if (grey >= DARK_ON) 0f else (DARK_ON - grey) / (1f - grey)

        /** How much of a logo ([px], what it is made of) stands out from [grey] by [by] to 1. A strong colour does where [hues]. */
        fun seen(px: IntArray, grey: Float, by: Float, hues: Boolean = false): Float {
            if (px.isEmpty()) return 1f
            val l = Contrast.luminance(Color(grey, grey, grey))
            return px.count { p ->
                val c = Color(p)
                Contrast.ratio(Contrast.luminance(c), l) >= by || hues && maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue) > 0.4f
            } / px.size.toFloat()
        }

        /**
         * For [words] and [clock], their places on the screen (0 to 1), on [light]. [logo]: the pixels of the logo among the
         * words, null for a name. [dark]: whether dark words may be taken.
         * [busy]: whether a part of the picture has much in it. There a shade calms what is behind the words; on an empty one it would be
         * seen as a thing of its own. Pure.
         */
        fun of(light: ArtLight, words: Rect, clock: Rect, logo: IntArray?, dark: Boolean = true, busy: (Rect) -> Boolean = { false }, bright: Boolean = false): BigInk {
            // From the top of the row of measured cells the words begin in.
            val from = (words.top * ArtLight.ROWS).toInt() / ArtLight.ROWS.toFloat()
            fun deep(y: Float) = smooth(from - SOFT, from, y) * (0.6f + 0.14f * ((y - from) / (1f - from)).coerceIn(0f, 1f))
            var need = 0f; var more = 0f; var pale = 0f; var sum = 0f; var n = 0
            light.under(words) { _, y, grey ->
                val a = black(grey); val b = base(y); val d = maxOf(deep(y), b)
                if (a > b) { more = maxOf(more, a - b); need = maxOf(need, if (d > b) (a - b) / (d - b) else 1f) }
                pale = maxOf(pale, white(grey)); sum += grey; n++
            }
            need = need.coerceAtMost(1f)
            val mean = sum / n.coerceAtLeast(1)
            fun under(y: Float) = base(y).let { it + (maxOf(deep(y), it) - it) * need }
            val shaded = mean * (1f - under((words.top + words.bottom) / 2f))
            val darkOk = dark && mean >= PALE_FROM && pale <= PALE_MOST && pale < more && !busy(words)
            val darkOne = darkOk &&
                (logo == null || seen(logo, mean, 2.5f).let { it >= 0.3f && it >= 0.6f * seen(logo, shaded, 2.5f) })
            // White letters on an empty white picture: the name in dark says it, rather than half a screen of grey.
            val bare = darkOk && !darkOne && !busy(Rect(0f, (from - SOFT).coerceAtLeast(0f), 1f, 1f))
            // A light theme's own foot: the picture goes over into white where the line stands, and the words are dark.
            var least = 0f
            light.under(words) { _, _, grey -> least = maxOf(least, white(grey)) }
            val line = words.bottom - 0.08f
            fun paled(y: Float) = maxOf(0.94f * smooth(line - 0.34f, 1.04f, y), least * smooth((if (logo == null) from else line) - 0.3f, if (logo == null) from else line, y))
            val foot = if (bright) BigShade.of(true, ::paled) else if (darkOne) BigShade.of(true) { pale * smooth(from - SOFT, from, it) } else BigShade.of(false, ::under)

            var lo = 1f; var hi = 0f
            light.under(clock) { _, _, grey -> lo = minOf(lo, grey); hi = maxOf(hi, grey) }
            val b = black(hi, CLOCK_ON); val w = white(lo)
            val clockLight = b <= w
            val a = minOf(b, w)
            val end = kotlin.math.ceil(clock.bottom * ArtLight.ROWS) / ArtLight.ROWS
            val top = if (a <= 0f) null else BigShade.of(!clockLight) { a * (1f - smooth(end, end + SOFT, it)) }
            return BigInk(!bright && !darkOne, foot, clockLight, top, if (bright) logo == null || seen(logo, mean, 1.6f, hues = true) >= 0.1f else logo == null || darkOne || !bare && seen(logo, shaded, 1.6f, hues = true) >= 0.1f)
        }
    }
}
