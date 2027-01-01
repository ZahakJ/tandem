package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Card corners on Prism (PrismHome.kt): each step is plain to see on its small icons, and nothing changes unchosen. */
class PrismRoundTest {
    @Test fun eachStepIsPlain() {
        val steps = listOf(2f, 8f, 12f, 18f, 26f, 34f).map { prismRound(it)!! }
        for ((a, b) in steps.zipWithNext()) assertTrue("$steps", b - a > 0.045f)
        assertEquals("Sharp is a square corner", 0f, steps.first(), 0f)
        for ((c, i) in listOf(18f to 3, 26f to 4)) assertEquals("from Rounded on as everywhere", c / 104f, steps[i], 0.001f)
    }

    @Test fun theThemesOwnStaysAsItWas() = assertNull(prismRound(null))

    @Test fun anyNumberHasItsPlace() {
        assertEquals(0f, prismRound(0f)!!, 0f)
        assertEquals(0.3f, prismRound(60f)!!, 0f)
        assertTrue(prismRound(10f)!! in 0.07f..0.125f)
    }
}
