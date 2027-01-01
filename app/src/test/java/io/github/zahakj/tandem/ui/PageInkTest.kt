package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The words on the art of the game's page read on whatever art there is, and the art keeps its colours (InGamePage.kt). */
class PageInkTest {
    private fun ink(ground: Long, words: Long, quiet: Long) = PlayInk(Color(ground), Color(ground), Color(words), Color(quiet), Color.Green, Color.Black)
    private val dark = ink(0xFF17201F, 0xFFF7F5F9, 0xFFABADAF)
    private val pale = ink(0xFFE8F1E4, 0xFF22201C, 0xFF5D5F59)

    private fun art(aspect: Float = 16 / 9f, colour: (Float, Float) -> Color): ArtPieces {
        val down = (64 / aspect).toInt()
        return ArtPieces(64, down, aspect, IntArray(64 * down) { colour((it % 64 + 0.5f) / 64, (it / 64 + 0.5f) / down).toArgb() })
    }
    private fun mix(a: Long, b: Long, t: Float) = Color(b).copy(alpha = t).compositeOver(Color(a))
    private fun round(x: Float, y: Float, cx: Float, cy: Float, r: Float) = (x - cx) * (x - cx) * 3.16f + (y - cy) * (y - cy) < r * r

    private val dusk = art { x, y -> if (round(x, y, 0.3f, 0.42f, 0.16f)) Color(0xFFFFE2A6) else mix(0xFFF29A4A, 0xFF8C3B5E, y) }
    private val sky = art { x, y -> if (round(x, y, 0.74f, 0.24f, 0.13f)) Color(0xFFFFF3A8) else if (y > 0.6f) Color(0xFF8ED081) else mix(0xFFBFE6F5, 0xFFF7F1D0, y) }
    private val snow = art { _, _ -> Color.White }
    private val night = art { _, _ -> Color(0xFF0B0A14) }
    private val fair = art { x, y -> Color(listOf(0xFF2B1E5C, 0xFFFFD34D, 0xFFFF7A59, 0xFF4DD6C1, 0xFFFFFFFF)[((x * 64).toInt() * 7 + (y * 36).toInt() * 3) % 5]) }
    private val every = mapOf(
        "dusk" to dusk, "sky" to sky, "snow" to snow, "night" to night, "black" to art { _, _ -> Color.Black }, "fair" to fair, "grey" to art { _, _ -> Color(0xFF808080) },
        "a cover" to art(0.7f) { x, y -> if (x > 0.5f) Color.White else mix(0xFFF29A4A, 0xFF0B0A14, y) }, "a banner" to art(3.1f) { x, _ -> if (x < 0.5f) Color(0xFFFFE2A6) else Color.Black },
    )
    /** The page's width, its art's height and where the name begins on it: with a game, a name of two lines, large words, a low screen, no game. */
    private val places = listOf(floatArrayOf(538f, 186f, 120f), floatArrayOf(538f, 186f, 92f), floatArrayOf(538f, 150f, 66f), floatArrayOf(480f, 132f, 66f), floatArrayOf(768f, 300f, 235f))
    private fun look(a: ArtPieces, k: PlayInk, p: FloatArray, named: Float = 300f, rtl: Boolean = false) = pageLook(a, k, p[0], p[1], p[2], named, 33f, rtl)

    /** What is drawn at [x], [y]: the art, the curve over it, and the header's own shade over that. */
    private fun drawn(a: ArtPieces, k: PlayInk, p: FloatArray, l: PageLook, x: Float, y: Float): Color {
        val wide = maxOf(p[0], p[1] * a.aspect)
        val art = a[a.at((x + (wide - p[0]) / 2) / wide, y * a.aspect / wide)]
        val faded = k.ground.copy(alpha = fadeAt(y, p[1], l.from, l.to)).compositeOver(art)
        return if (y < 46f) k.ground.copy(alpha = l.shade).compositeOver(faded) else faded
    }

    @Test fun everyWordReadsOnTheArtUnderIt() {
        for ((what, a) in every) for (k in listOf(dark, pale)) for (p in places) for (rtl in listOf(false, true)) {
            val l = look(a, k, p, rtl = rtl)
            fun least(word: Color, xs: IntRange, ys: IntRange) = ys.minOf { y -> (xs step 3).minOf { x -> drawn(a, k, p, l, x.toFloat(), y.toFloat()).let { contrast(word.compositeOver(it), it) } } }
            val w = p[0].toInt(); val h = p[1].toInt(); val at = "$what, ${if (k === dark) "dark" else "light"}, ${p.toList()}, rtl $rtl"
            val name = if (rtl) w - 24 - 300..w - 24 else 24..324
            assertTrue("the name on $at", least(k.ink, name, p[2].toInt() + 4..h - 33) >= 4.5f)
            assertTrue("the line of time on $at", least(k.quiet, 24..w - 24, h - 29..h - 12) >= 4.5f)
            assertTrue("the clock on $at", least(l.head, 24..w - 24, 16..42) >= 4.5f)
            assertTrue("the tab not in sight on $at", least(l.head.copy(alpha = 0.8f), 24..w - 24, 16..42) >= 4.5f)
            assertTrue("no piece of the art beside the time on $at", fadeAt(h - 29f, p[1], l.from, l.to) > 0.98f)
            assertEquals("all ground at its foot on $at", 1f, fadeAt(p[1], p[1], l.from, l.to), 0f)
        }
    }

    @Test fun theArtKeepsItsColours() {
        for ((what, a) in mapOf("dusk" to dusk, "sky" to sky, "snow" to snow, "night" to night)) for (k in listOf(dark, pale)) {
            val l = look(a, k, places[0])
            assertEquals("the head of $what", 0f, fadeAt(60f, 186f, l.from, l.to), 0f)
            assertTrue("$what as far as the name: ${fadeAt(90f, 186f, l.from, l.to)}", fadeAt(90f, 186f, l.from, l.to) < 0.2f)
        }
        for ((what, a) in mapOf("dusk" to dusk, "sky" to sky, "snow" to snow)) {
            val l = look(a, dark, places[0])
            assertEquals("no shade on $what", 0f, l.shade, 0f)
            assertTrue("dark words on $what", l.head != dark.ink)
        }
        assertEquals(dark.ink, look(night, dark, places[0]).head)
        assertEquals("on a fair the page's own words", dark.ink, look(fair, dark, places[0]).head)
    }

    /** No more than the art under the name needs: a sun at the other end of the page doesn't count. */
    @Test fun onlyWhatLiesUnderTheNameCounts() {
        val a = art { x, _ -> if (x > 0.8f) Color.White else Color(0xFF0B0A14) }
        val p = places[3]
        assertTrue(look(a, dark, p, named = 200f).to < look(a, dark, p, named = 420f).to)
        assertTrue(look(a, dark, p, named = 200f, rtl = true).to > look(a, dark, p, named = 200f).to)
    }

    @Test fun theFadeHasNoStep() {
        for (a in every.values) for (k in listOf(dark, pale)) for (p in places) {
            val l = look(a, k, p)
            val shares = (0..p[1].toInt()).map { fadeAt(it.toFloat(), p[1], l.from, l.to) }
            assertTrue(shares.zipWithNext { x, y -> y - x }.all { it >= 0f && it < 0.019f })
        }
        // Where the art and the ground are far apart the curve is longer.
        for ((a, k) in listOf(snow to dark, night to pale)) look(a, k, places[0]).let { assertTrue(it.from - it.to > 99f) }
    }
}
