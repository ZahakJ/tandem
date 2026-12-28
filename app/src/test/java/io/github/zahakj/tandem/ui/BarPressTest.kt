package io.github.zahakj.tandem.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarPressTest {
    private val press = BarPress()

    @Test fun goesDownOnThePressAndItsReleaseStops() {
        press.fresh()
        assertTrue(press.leaves(0))
        assertTrue("the page gets no release without its press", press.ends())
        assertFalse("only that once", press.ends())
    }

    /** Held on: the repeats never go down a second time, and the release still stops. */
    @Test fun heldOnItLeavesOnce() {
        press.fresh()
        assertTrue(press.leaves(0))
        for (n in 1..5) assertFalse(press.leaves(n))
        assertTrue(press.ends())
    }

    /** A press that began on the page isn't the bar's. */
    @Test fun aPressOfThePageIsThePages() {
        press.fresh()
        assertFalse(press.leaves(3))
        assertFalse(press.ends())
    }

    /** A release that never came doesn't take the next press's, on the page or in the bar. */
    @Test fun aLostRelease() {
        press.fresh(); assertTrue(press.leaves(0))
        press.fresh(); assertFalse(press.ends())
        press.fresh(); assertTrue(press.leaves(0))
        press.fresh(); assertTrue(press.leaves(0))
        assertTrue(press.ends())
    }
}
