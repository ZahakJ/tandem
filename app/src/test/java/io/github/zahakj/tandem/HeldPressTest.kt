package io.github.zahakj.tandem

import io.github.zahakj.tandem.HeldPress.Key.A
import io.github.zahakj.tandem.HeldPress.Key.B
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A press does nothing on a page it didn't begin on (HeldPress.kt). */
class HeldPressTest {
    private val h = HeldPress()
    private fun down(at: String, repeat: Int = 0) = h.passes(A, true, repeat, at)
    private fun up(at: String, kept: Boolean = false) = h.passes(A, false, 0, at, kept)

    @Test fun fastPressesAllCount() {
        repeat(20) { assertTrue(down("home")); assertTrue(up("home")) }
        // The first opens a page, the next is already on it.
        assertTrue(down("home")); assertTrue(up("home"))
        assertTrue(down("page")); assertTrue(up("page"))
    }

    @Test fun heldThroughAConfirmation() {
        assertTrue(down("ask"))
        for (i in 1..40) assertFalse(down(if (i < 20) "ask" else "page", i))
        assertFalse("the release is not the new page's", up("page"))
        assertTrue("pressed again, it works", down("page"))
        assertTrue(up("page"))
    }

    @Test fun aHoldThatConfirmedIsUsedUpOnTheSamePageToo() {
        assertTrue(down("page"))
        h.spend()
        assertFalse(down("page", 1))
        assertFalse(up("page"))
        assertTrue(down("page")); assertTrue(up("page"))
        // With a finger there is no press to use up, and the next one counts.
        h.spend()
        assertTrue(down("page")); assertTrue(up("page"))
    }

    @Test fun aReleaseFromAnotherAppIsNotAPress() {
        assertFalse(up("home"))
        assertTrue(down("home")); assertTrue(up("home"))
        assertFalse(up("home"))
    }

    @Test fun aReleaseThatNeverCameLosesNothing() {
        assertTrue(down("home"))
        assertTrue(down("page")); assertTrue(up("page"))
    }

    @Test fun aTileBeingMovedKeepsItsRelease() {
        assertTrue(down("home"))
        assertTrue(up("menu", kept = true))
    }

    @Test fun backActsOnceAndIsLetGoEverywhere() {
        assertTrue(h.passes(B, true, 0, "page"))
        for (i in 1..10) assertFalse(h.passes(B, true, i, "home"))
        assertTrue(h.passes(B, false, 0, "home"))
        // A held meanwhile is its own press.
        assertTrue(down("home")); assertTrue(h.passes(B, true, 0, "home")); assertTrue(h.passes(B, false, 0, "home")); assertTrue(up("home"))
    }

    @Test fun aLongPressCountsOnlyWhileItIsStillThisPages() {
        assertTrue(down("home"))
        val first = h.press
        assertTrue(h.stands(first, "home"))
        assertFalse("something opened", h.stands(first, "popup"))
        assertFalse(up("popup"))
        assertFalse("let go", h.stands(first, "home"))
        assertTrue(down("home"))
        assertFalse("another press", h.stands(first, "home"))
        assertTrue(h.stands(h.press, "home"))
        // A window whose keys don't come this way (the companion's) is never in the way.
        val idle = HeldPress()
        assertTrue(idle.stands(idle.press, "anything"))
    }
}
