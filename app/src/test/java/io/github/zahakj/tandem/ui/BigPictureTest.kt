package io.github.zahakj.tandem.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.Backdrop
import io.github.zahakj.tandem.data.ExtrasSettings
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.SharedLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The big picture on the icon grid's other screen: a choice of its own, sharp or not at all, and one thing at a time. */
class BigPictureTest {
    /** Nobody gets it without choosing it; a shared setup keeps it, and the weave with it. */
    @Test fun onlyWhereItIsChosen() {
        assertEquals("spotlight", Look().gridDetails)
        val look = Look(homeLayout = "grid", gridDetails = BigPicture.ID)
        val s = Settings(look = look)
        val got = SharedLook.of(look, s, ExtrasSettings(), wallTop = "theme", wallBottom = "weave").sanitized()
        assertEquals("picture", got.gridDetails)
        assertEquals("weave", got.wallBottom)
    }

    /** Art that would go soft over a whole screen never fills it. */
    @Test fun nothingIsBlownUp() {
        val w = 1920; val h = 1080
        assertTrue(BigPicture.fills(Backdrop.Kind.Key, 1920, 1080, w, h))
        assertTrue("a banner lower than the screen", BigPicture.fills(Backdrop.Kind.Key, 1920, 620, w, h))
        assertFalse("a shop's small banner", BigPicture.fills(Backdrop.Kind.Key, 460, 215, w, h))
        assertFalse("an old handheld's screenshot", BigPicture.fills(Backdrop.Kind.Play, 240, 160, w, h))
        assertFalse("a box, however large", BigPicture.fills(Backdrop.Kind.Box, 2000, 3000, w, h))
        assertEquals("small dots grow whole", 3f, BigPicture.stands(240, 160, 806f, 691f), 0f)
        assertEquals("a small cover stays near its size", ArtFit.SOFT, BigPicture.stands(200, 280, 806f, 691f), 0f)
        assertEquals("a large one fits", 691f / 1400f, BigPicture.stands(1000, 1400, 806f, 691f), 0.001f)
    }

    /** A banner many screens long is read only where it shows; what nearly fits is read whole. */
    @Test fun noMoreThanTheScreenShows() {
        val w = 1920; val h = 1080
        val crop = androidx.compose.ui.layout.ContentScale.Crop
        fun part(sw: Int, sh: Int, at: androidx.compose.ui.Alignment = androidx.compose.ui.Alignment.Center) = BigPicture.part(sw, sh, w, h, crop, at)?.toList()
        assertEquals(null, part(1920, 1080))
        assertEquals(null, part(3840, 2160))
        assertEquals(null, part(1920, 620))
        assertEquals(listOf(4111, 0, 1778, 1000), part(10000, 1000))
        assertEquals(listOf(0, 0, 1778, 1000), part(10000, 1000, androidx.compose.ui.BiasAlignment(-1f, 0f)))
        assertEquals("a tall one", listOf(0, 4460, 1920, 1080), part(1920, 10000))
    }

    private val words = androidx.compose.ui.geometry.Rect(0.04f, 0.6f, 0.5f, 0.95f)
    private val clock = androidx.compose.ui.geometry.Rect(0.78f, 0.03f, 0.97f, 0.09f)
    private fun art(at: (x: Int, y: Int) -> Int) = ArtLight.of(IntArray(ArtLight.COLS * ArtLight.ROWS) { at(it % ArtLight.COLS, it / ArtLight.COLS) }, ArtLight.COLS, ArtLight.ROWS)
    private fun grey(v: Int) = 0xFF000000.toInt() or v * 0x010101
    private val dark = grey(20); private val white = grey(255)

    /** Light art takes dark words and no shade; dark art stays as it is. Each of the two places asks for itself. */
    @Test fun inkAsThePictureAsks() {
        for (c in listOf(white, 0xFFFFE21A.toInt())) BigInk.of(art { _, _ -> c }, words, clock, null).let {
            assertFalse(it.words); assertFalse(it.clock); assertEquals(0f, it.foot.depth.max(), 0f); assertEquals(null, it.top)
        }
        BigInk.of(art { _, _ -> dark }, words, clock, null).let { i ->
            assertTrue(i.words); assertTrue(i.clock); assertEquals(null, i.top)
            for (n in 0..BigShade.STEPS) (n / BigShade.STEPS.toFloat()).let { assertEquals(BigInk.base(it), i.foot.at(it), 0.001f) }
        }
        BigInk.of(art { _, y -> if (y < 8) white else dark }, words, clock, null).let { assertTrue(it.words); assertFalse(it.clock); assertEquals(null, it.top) }
        // One light spot away from the words changes nothing; white letters keep their shade on a light picture, and give way to the name on an empty one; dark ones on dark give way to the name.
        BigInk.of(art { x, y -> if (x == 25 && y == 9) white else dark }, words, clock, null).let { assertEquals(BigInk.base(1f), it.foot.at(1f), 0.001f); assertEquals(0f, it.foot.at(0.25f), 0.001f) }
        assertTrue(BigInk.of(art { _, _ -> white }, words, clock, intArrayOf(white), busy = { it != words }).let { it.words && it.logo })
        assertFalse(BigInk.of(art { _, _ -> white }, words, clock, intArrayOf(white)).logo)
        assertTrue("much behind the words: a shade calms it", BigInk.of(art { _, _ -> white }, words, clock, null, busy = { true }).words)
        assertTrue(BigInk.of(art { _, _ -> white }, words, clock, intArrayOf(dark)).let { !it.words && it.logo })
        assertFalse(BigInk.of(art { _, _ -> dark }, words, clock, intArrayOf(dark)).logo)
        assertTrue(BigInk.of(art { _, _ -> dark }, words, clock, intArrayOf(white)).logo)
    }

    /** Whatever the art, every part under the words and the clock leaves them 4.5:1; and no shade has a step in it. */
    @Test fun wordsReadOnAnything() {
        val r = java.util.Random(7)
        repeat(400) { n ->
            val a = r.nextInt(256); val b = r.nextInt(256); val spots = r.nextInt(3)
            val light = art { x, y -> when (spots) { 0 -> grey(if (y < 9) a else b); 1 -> grey(if (r.nextInt(40) == 0) b else a); else -> grey((a + (b - a) * (x + y) / 48).coerceIn(0, 255)) } }
            val ink = BigInk.of(light, words, clock, null)
            fun check(part: androidx.compose.ui.geometry.Rect, inkLight: Boolean, shade: BigShade?, what: String) = light.under(part) { _, y, g ->
                val d = shade?.at(maxOf(y, if (part == words) words.top else y)) ?: 0f
                val under = g * (1f - d) + if (shade?.pale == true) d else 0f
                val ground = Color(under, under, under)
                val words = if (inkLight) Contrast.over(Color.White.copy(alpha = if (part == words) 0.92f else 1f), ground) else BigInk.Dark
                val ratio = Contrast.ratio(words, ground)
                assertTrue("$n $what on $g under $d: $ratio", ratio >= 4.5f)
            }
            check(words, ink.words, ink.foot, "words"); check(clock, ink.clock, ink.top, "clock")
            for (s in listOfNotNull(ink.foot, ink.top)) for (i in 1..BigShade.STEPS) assertTrue("$n a step at $i", kotlin.math.abs(s.depth[i] - s.depth[i - 1]) < 0.06f)
        }
    }

    /** Halfway up or down, of two things in one place the edge leaves each its own side. */
    @Test fun theEdgePartsThem() {
        assertTrue(BigPicture.line(0f) - BigPicture.PARTS >= 1f)
        assertTrue(BigPicture.line(1f) + BigPicture.PARTS <= 0f)
        assertEquals(0.5f, BigPicture.line(0.5f), 0.001f)
    }

    /** The side it comes from is the side the highlight went to, and the two names are never there together. */
    @Test fun theWayAndTheWords() {
        assertEquals(Offset(1f, 0f), BigPicture.way(120f, 30f))
        assertEquals(Offset(0f, -1f), BigPicture.way(10f, -90f))
        assertEquals(Offset.Zero, BigPicture.way(0f, 0f))
        var t = 0f
        while (t < 1f) {
            assertTrue("at $t", BigPicture.leaving(t) == 0f || BigPicture.coming(t) == 0f)
            val next = BigPicture.step(t, 1f, 16f, BigPicture.TURN_MS)
            assertTrue(next > t); t = next
        }
        assertEquals(1f, BigPicture.coming(1f), 0f)
        assertEquals("turned round it ends where it began", 0f, BigPicture.step(0.02f, 0f, 16f, BigPicture.HURRY_MS), 0f)
        assertEquals("without animations it is there at once", 1f, BigPicture.step(0f, 1f, 16f, 0f), 0f)
    }
}
