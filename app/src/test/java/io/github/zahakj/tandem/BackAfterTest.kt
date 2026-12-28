package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BackAfterTest {
    private val frames = ArrayDeque<() -> Unit>()
    private var ms = 0L
    private val back = BackAfter({ ms }) { frames.addLast(it) }
    private var did = 0

    private fun frame(n: Int = 1) = repeat(n) { ms += 16; val now = frames.toList(); frames.clear(); now.forEach { it() } }

    @Test fun rightAfterAPressItWaitsForWhatOpens() {
        back.opening()
        back.back { did++ }
        frame(2); assertEquals(0, did)
        frame(); assertEquals(1, did)
        frame(5); assertEquals("only once", 1, did)
        assertEquals("no frame asked for any more", 0, frames.size)
    }

    @Test fun onItsOwnItIsAtOnce() {
        back.back { did++ }
        assertEquals(1, did)
        back.opening(); back.opening(); frame(3)
        assertFalse(back.busy)
        back.back { did++ }
        assertEquals(2, did)
    }

    /** B is down before A is let go: A opens on that release, and B is for what it opened. */
    @Test fun whileTheOtherButtonIsStillDown() {
        back.down(1); back.opening()
        frame(4)
        back.back { did++ }
        frame(4); assertEquals(0, did)
        back.up(1); back.opening()
        frame(2); assertEquals(0, did)
        frame(); assertEquals(1, did)
    }

    /** A button that stays down, or whose release never came, holds nothing up. */
    @Test fun notBehindAHeldButton() {
        back.down(1); back.back { did++ }
        frame(20); assertEquals(1, did)
        back.back { did++ }
        assertEquals(2, did)
        // One that has had its command (a zoom on the way down) isn't waited for.
        back.down(2); back.answered(); frame(3)
        back.back { did++ }
        assertEquals(3, did)
    }

    /** Two of them: the second is for what shows after the first. */
    @Test fun oneAfterTheOther() {
        back.opening(); back.back { did++ }; back.back { did++ }
        frame(3); assertEquals(1, did)
        frame(2); assertEquals(1, did)
        frame(); assertEquals(2, did)
    }
}
