package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtLightTest {
    private fun flat(argb: Int, w: Int = 64, h: Int = 36) = ArtLight.of(IntArray(w * h) { argb }, w, h)

    @Test fun darkArtNeedsNothing() {
        // Hollow Knight-like: near black with a few mid-grey cells.
        val w = 64; val h = 36
        val px = IntArray(w * h) { i -> if (i % 17 == 0) 0xff505868.toInt() else 0xff10141c.toInt() }
        assertEquals(0f, ArtLight.of(px, w, h).need(0f, 0f, 1f, 1f), 0f)
    }

    @Test fun whiteArtNeedsAll() {
        assertEquals(1f, flat(0xfff4f6fa.toInt()).need(0f, 0f, 1f, 1f), 0.06f)
    }

    @Test fun onlyTheRegionCounts() {
        // Bright top half (a sky), dark bottom half.
        val w = 64; val h = 36
        val px = IntArray(w * h) { i -> if (i / w < h / 2) 0xffffffff.toInt() else 0xff101010.toInt() }
        val l = ArtLight.of(px, w, h)
        assertEquals(1f, l.need(0f, 0f, 1f, 0.2f), 0.06f)
        assertEquals(0f, l.need(0f, 0.6f, 1f, 1f), 0f)
    }

    @Test fun darkTextNeedsTheOpposite() {
        assertEquals(1f, flat(0xff000000.toInt()).need(0f, 0f, 1f, 1f, lightText = false), 0f)
        assertEquals(0f, flat(0xffffffff.toInt()).need(0f, 0f, 1f, 1f, lightText = false), 0f)
    }

    @Test fun shadeIsDarkAndKeepsHue() {
        val s = flat(0xffa0c8ff.toInt()).shade
        assertTrue(Contrast.luminance(s) < 0.1f)
        assertTrue(s.blue > s.red)
    }

    @Test fun shadowAtZeroIsTheBase() {
        val base = androidx.compose.ui.graphics.Shadow(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.7f), androidx.compose.ui.geometry.Offset(0f, 1.5f), 8f)
        assertEquals(base, artShadow(0f, base, 30f))
        assertEquals(null, artShadow(0f, null, 30f))
        assertEquals(30f, artShadow(1f, base, 30f)!!.blurRadius, 0.001f)
    }

    @Test fun scrimReachesBodyContrastForWhiteWords() {
        for (v in listOf(0x70, 0x90, 0xb0, 0xd0, 0xf0, 0xff)) {
            val l = flat((0xff shl 24) or (v shl 16) or (v shl 8) or v)
            val a = l.need(0f, 0f, 1f, 1f) * ArtLight.COVER_MAX
            val g = v / 255f
            val under = Contrast.over(l.shade.copy(alpha = a), androidx.compose.ui.graphics.Color(g, g, g))
            assertTrue("grey $v", Contrast.ratio(androidx.compose.ui.graphics.Color.White, under) >= 4.5f)
        }
    }
}

/** Words in an [ArtWords] on made-up art of every kind: each cell under them, not only most, leaves 4.5:1. */
class WordsOnArtTest {
    private val w = 64
    private val h = 36
    private fun rgb(r: Int, g: Int, b: Int) = (0xff shl 24) or (r shl 16) or (g shl 8) or b

    private val arts: Map<String, (Int, Int) -> Int> = mapOf(
        "white" to { _, _ -> rgb(255, 255, 255) },
        "pale" to { x, y -> rgb(250, 232 - y / 3, 214 + x / 4) },
        "yellow" to { _, _ -> rgb(255, 236, 40) },
        "green" to { _, _ -> rgb(0, 255, 40) },
        "flames" to { x, y -> if ((x / 6 + y / 5) % 3 == 0) rgb(255, 250, 200) else if ((x / 6 + y / 5) % 3 == 1) rgb(255, 190, 30) else rgb(150, 30, 10) },
        "busy" to { x, y -> if ((x / 4 + y / 4) % 2 == 0) rgb(255, 255, 255) else rgb(10, 10, 20) },
        "one light patch" to { x, y -> if (x in 20..25 && y in 26..29) rgb(255, 255, 255) else rgb(16, 18, 30) },
    )

    private fun fade(ground: androidx.compose.ui.graphics.Color, wide: Boolean, aspect: Float, rtl: Boolean) = CardFade(ground, wide, aspect, rtl).let { f -> ArtFade(ground, f::shows) }

    private fun art(px: (Int, Int) -> Int) = ArtLight.of(IntArray(w * h) { px(it % w, it / w) }, w, h)

    /** The least contrast of white at [alpha] over the cells of the lower part, without the shade and with it. */
    private fun least(px: (Int, Int) -> Int, fade: ArtFade?, alpha: Float): Pair<Float, Float> {
        val light = art(px).let { if (fade != null) it.faded(fade) else it }
        val t = 10f / ArtLight.ROWS
        val a = light.needOfAll(0f, t, 1f, 1f) * ArtLight.COVER_MAX
        val ground = minOf(light.lightest(0f, t, 1f, 1f), ArtLight.GROUND_MOST)
        var before = 99f; var after = 99f
        for (cy in 10 until ArtLight.ROWS) for (cx in 0 until ArtLight.COLS) {
            val c = androidx.compose.ui.graphics.Color(px(cx * 2, cy * 2))
            val s = fade?.shows?.invoke((cx + 0.5f) / ArtLight.COLS, (cy + 0.5f) / ArtLight.ROWS) ?: 1f
            val seen = if (fade != null) Contrast.over(c.copy(alpha = s), fade.ground) else c
            fun on(g: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color) = Contrast.ratio(Contrast.over(ink, g), g)
            before = minOf(before, on(seen, androidx.compose.ui.graphics.Color.White.copy(alpha = alpha)))
            after = minOf(after, on(Contrast.over(light.shade.copy(alpha = a), seen), Contrast.whiteOn(ground, alpha)))
        }
        return before to after
    }

    @Test fun everyWordReadsOnAnyArt() {
        val dark = androidx.compose.ui.graphics.Color(0xFF17141F)
        val paper = androidx.compose.ui.graphics.Color(0xFFF2ECE4)
        val fades = mapOf(
            "bare" to null, "low" to fade(dark, false, 1.15f, false), "wide" to fade(dark, true, 1.78f, false),
            "wide, right to left" to fade(dark, true, 1.78f, true), "low, light theme" to fade(paper, false, 1.15f, false),
        )
        val wrong = ArrayList<String>()
        for ((name, px) in arts) for ((how, fade) in fades) for (alpha in listOf(0.92f, 0.9f, 0.78f)) {
            val (before, after) = least(px, fade, alpha)
            println("words on art: $name, $how, white $alpha: %.2f -> %.2f".format(before, after))
            if (after < 4.5f) wrong += "$name, $how, $alpha: $after"
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun darkArtIsLeftAlone() {
        val l = art { x, y -> if ((x + y) % 7 == 0) rgb(70, 74, 90) else rgb(14, 16, 26) }
        assertEquals(0f, l.needOfAll(0f, 0f, 1f, 1f), 0f)
        assertEquals(0.9f, Contrast.whiteOn(0.3f, 0.9f).alpha, 0.01f)
    }

    @Test fun aFadeIsMeasuredAsSeen() {
        val white = art { _, _ -> rgb(255, 255, 255) }
        val gone = white.faded(ArtFade(androidx.compose.ui.graphics.Color.Black) { _, y -> if (y > 0.5f) 0.1f else 1f })
        assertEquals(0f, gone.needOfAll(0f, 0.6f, 1f, 1f), 0f)
        assertTrue(gone.needOfAll(0f, 0f, 1f, 0.4f) > 0.9f)
    }

    @Test fun wordsThatReadKeepTheirColourAndGetNoShade() {
        // 4.6:1 under white, and a pink line at 7:1 that rounded tenths once made paler.
        val edge = art { _, _ -> rgb(117, 117, 117) }
        assertEquals(0f, edge.needOfAll(0f, 0f, 1f, 1f), 0f)
        assertTrue(art { _, _ -> rgb(122, 122, 122) }.needOfAll(0f, 0f, 1f, 1f) > 0f)
        val pink = androidx.compose.ui.graphics.Color(0xFFF2AFA8)
        val seen = art { _, _ -> rgb(54, 62, 54) }.lightest(0f, 0f, 1f, 1f)
        assertEquals(pink, Contrast.readable(pink, androidx.compose.ui.graphics.Color(seen, seen, seen), androidx.compose.ui.graphics.Color.White))
    }

    @Test fun aSweepIsAsLightAsTheBandsTheWordsReach() {
        val purple = androidx.compose.ui.graphics.Color(0xFF7C5FBE)
        val under = androidx.compose.ui.graphics.Color(0xFF4E3D72)
        val l = sweepLight(purple, under, false)
        assertTrue(l.lightest(0f, 0.3f, 0.4f, 0.7f) < 0.3f)
        assertTrue(l.lightest(0.8f, 0.3f, 1f, 0.7f) > 0.55f)
        assertEquals(0f, l.needOfAll(0.36f, 0.5f, 0.57f, 0.6f), 0f)
        assertEquals(l.lightest(0f, 0f, 0.3f, 1f), sweepLight(purple, under, true).lightest(0.7f, 0f, 1f, 1f), 0.001f)
    }

    /** A light theme's pale banner has dark words and needs no shade; a dark theme's keeps its white ones, whatever its color. */
    @Test fun aPaleBannerTakesDarkWords() {
        val paper = Color(0xFFF2E9DA); val night = Color(0xFF14121C)
        for (c in listOf(0xFF9CF0CF, 0xFFFFE6A0, 0xFFC4B5FD, 0xFF4B9B50, 0xFF7C6CE0).map { Color(it) }) {
            val ink = sweepInk(c, lerp(c, paper, 0.45f))
            assertTrue("$c: $ink", ink != null && Contrast.ratio(ink, lerp(c, paper, 0.45f)) >= Contrast.BODY)
            assertEquals(null, sweepInk(c, lerp(c, night, 0.45f)))
        }
    }
}
