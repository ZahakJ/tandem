package io.github.zahakj.tandem.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Speed and time left (Pace.kt): said late, coarsely, and not at all while they jump about. */
class PaceTest {
    private val mb = 1_000_000L

    @Test fun aSteadyLineIsSaidAfterSomeSecondsAndCountsDown() {
        val p = Pace()
        val lefts = ArrayList<Int>()
        for (i in 0..300) {
            // 10 MB a second, a little uneven.
            p.at(i * 400L, "a", 1 + i * 4 * mb + (i % 3) * mb / 2, 2400 * mb)
            if (i * 400 < 6000) assertNull("too early at $i", p.speed)
            p.left?.let { lefts += it }
        }
        assertEquals(10.0, p.speed!! / 1e6, 0.5)
        assertEquals(4, lefts.first())
        assertEquals(2, lefts.last())
        assertEquals("never up again", lefts.sortedDescending(), lefts)
    }

    @Test fun aLineThatComesAndGoesSaysNothing() {
        val p = Pace()
        var got = 1L
        for (i in 0..200) { got += if (i / 12 % 2 == 0) 8 * mb else 40_000; p.at(i * 400L, "a", got, 5000 * mb); if (i > 60) assertNull("at $i", p.left) }
    }

    @Test fun anotherGameOrABreakStartsOver() {
        val p = Pace()
        for (i in 0..30) p.at(i * 400L, "a", 1 + i * mb, 900 * mb)
        assertNotNull(p.speed)
        p.at(12_400, "b", 0, 100 * mb)
        assertNull(p.speed)
        // Goes on from the middle: what was here already is no speed.
        for (i in 0..30) p.at(13_000 + i * 400L, "b", 50 * mb + i * mb, 100 * mb)
        assertTrue("${p.speed}", p.speed!! in 2_300_000..2_700_000)
        p.at(26_000, "b", null, 100 * mb)
        assertNull(p.left)
    }

    @Test fun longOnesAreSaidInHours() {
        val p = Pace()
        for (i in 0..30) p.at(i * 400L, "a", 1 + i * mb, 27_000 * mb)
        assertEquals(180, p.left)
    }
}
