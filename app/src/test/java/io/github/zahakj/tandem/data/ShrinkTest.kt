package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShrinkTest {
    @Test fun aLongStripIsShrunkUntilItIsSmall() {
        for ((w, h) in listOf(1279 to 21_000, 1279 to 400_000, 400_000 to 300, 100_000 to 100_000)) {
            val n = Shrink.held(w, h, 1)
            assertTrue("$w x $h by $n", maxOf(1L, w.toLong() / n) * maxOf(1, h / n) <= 4L * 1024 * 1024)
            assertEquals("a power of two", 1, Integer.bitCount(n))
        }
    }

    @Test fun anOrdinaryPictureStaysAsSharpAsItWas() {
        assertEquals(1, Shrink.held(1920, 1080, 1))
        assertEquals(2, Shrink.held(3840, 1240, 2))
        assertEquals(1, Shrink.held(0, 0, 0))
    }
}
