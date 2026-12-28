package io.github.zahakj.tandem.ui

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A highlight on its way to an item isn't taken by another one ([FocusMemory.promise]). */
class FocusPromiseTest {
    private val r = "promise-test"

    @After fun after() { FocusMemory.pressed(); for (k in listOf("far", "dock")) FocusMemory.hold(r, k, false); FocusMemory.forget(r) }

    @Test fun onlyTheOnePromisedTakesIt() {
        FocusMemory.promise(r, "far", now = 0)
        assertTrue(FocusMemory.mayTake(r, "far", now = 10))
        assertFalse(FocusMemory.mayTake(r, "dock", now = 10))
        assertTrue(FocusMemory.mayTake("another", "dock", now = 10))
    }

    @Test fun overOnceItHasIt() {
        FocusMemory.promise(r, "far", now = 0)
        FocusMemory.hold(r, "far", true)
        assertTrue(FocusMemory.mayTake(r, "dock", now = 10))
    }

    @Test fun aPressEndsIt() {
        FocusMemory.promise(r, "far", now = 0)
        FocusMemory.pressed()
        assertTrue(FocusMemory.mayTake(r, "dock", now = 10))
    }

    @Test fun anotherOneOnPurposeEndsIt() {
        FocusMemory.promise(r, "far", now = 0)
        FocusMemory.remember(r, "far")
        assertFalse(FocusMemory.mayTake(r, "dock", now = 10))
        FocusMemory.remember(r, "dock")
        assertTrue(FocusMemory.mayTake(r, "dock", now = 10))
    }

    @Test fun oneThatNeverComesIsGivenUp() {
        FocusMemory.promise(r, "far", now = 0)
        assertTrue(FocusMemory.mayTake(r, "dock", now = FocusMemory.PROMISE_MS + 1))
    }

    /** The grid promises its tile the highlight, and Console is put on before it has it: the same route, another page. */
    @Test fun aPageThatHasGoneHoldsNothingBack() {
        var here = true
        FocusMemory.promise(r, "far", now = 0) { here }
        assertFalse(FocusMemory.mayTake(r, "dock", now = 10))
        here = false
        assertTrue(FocusMemory.mayTake(r, "dock", now = 10))
    }

    @Test fun oneThatHasItNeedsNoneUnlessItGoes() {
        FocusMemory.hold(r, "far", true)
        FocusMemory.promise(r, "far", now = 0)
        assertTrue(FocusMemory.mayTake(r, "dock", now = 10))
        FocusMemory.promise(r, "far", goes = true, now = 0)
        assertFalse(FocusMemory.mayTake(r, "dock", now = 10))
    }
}
