package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StripInkTest {
    private fun flat(v: Float) = floatArrayOf(v, v)
    private fun same(v: Float, own: Boolean = true) = StripInk.decide(flat(v), flat(v), flat(v), 0.07f, own)

    @Test fun darkGroundTakesLightInkAndBrightGroundDark() {
        for (own in listOf(true, false)) {
            same(0.05f, own).let { assertEquals(true, it.start); assertEquals(true, it.end); assertEquals(0f, it.shade) }
            same(0.95f, own).let { assertEquals(false, it.start); assertEquals(false, it.end); assertEquals(0f, it.shade) }
        }
    }

    @Test fun midGreyReadsWithDarkInkAlone() {
        same(0.62f).let { assertEquals(false, it.start); assertEquals(0f, it.shade) }
    }

    @Test fun everyFlatGroundReadsWithOneInkOrAShadeThatMakesItRead() {
        var v = 0f
        while (v <= 1f) {
            val ink = same(v)
            val light = ink.start!!
            // What the shade leaves of the ground: towards its own colour by its strength.
            val ground = if (light) v + (0.07f - v) * ink.shade else v + (1f - v) * ink.shade
            val reads = if (light) StripInk.light(ground) else StripInk.dark(ground)
            assertTrue("ground $v: $reads to 1 with a shade of ${ink.shade}", reads >= StripInk.AIM - 0.05f)
            // No more than it takes.
            if (ink.shade > 0f) assertTrue("ground $v: a shade of ${ink.shade} for $reads to 1", reads < StripInk.AIM + 0.4f)
            v += 0.01f
        }
    }

    @Test fun aShadeOnlyWhereNoInkReads() {
        var v = 0f
        while (v <= 1f) {
            if (maxOf(StripInk.light(v), StripInk.dark(v)) >= StripInk.AIM) assertEquals("ground $v", 0f, same(v).shade)
            v += 0.01f
        }
    }

    @Test fun endsThatDifferTakeTheirOwnInk() {
        val ink = StripInk.decide(floatArrayOf(0.05f, 0.95f), flat(0.05f), flat(0.95f), 0.07f, true)
        assertEquals(true, ink.start); assertEquals(false, ink.end); assertEquals(0f, ink.shade)
    }

    @Test fun aBusyGroundTakesOneInkAndAShade() {
        val busy = floatArrayOf(0.02f, 0.98f)
        val ink = StripInk.decide(busy, busy, busy, 0.07f, true)
        assertEquals(ink.start, ink.end)
        assertTrue(ink.shade > 0.2f)
        assertEquals(ink.start == false, ink.shadeLight)
    }

    @Test fun whereBothReadEasilyTheThemesOwnInkStays() {
        // Nothing reads both ways at seven to one, so this is only ever the better one: the same for either theme.
        assertEquals(same(0.3f, true).start, same(0.3f, false).start)
    }
}
