package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** The drawn backdrop's place in its loop: never a jump when it stops or goes on. */
class BackdropDriftTest {
    private var now = 0f
    private fun BackdropDrift.at(live: Boolean) = at(live) { now }

    @Test fun stoppedItHoldsWhereItIs() {
        val d = BackdropDrift()
        now = 0.7f; assertEquals(0.7f, d.at(true), 1e-5f)
        now = 0.8f; assertEquals(0.7f, d.at(false), 1e-5f)
    }

    @Test fun itGoesOnFromThereAndRoundTheEnd() {
        val d = BackdropDrift()
        now = 0.7f; d.at(true); d.at(false)
        now = 0.9f; assertEquals(0.7f, d.at(true), 1e-5f)
        now = 0.1f; assertEquals(0.9f, d.at(true), 1e-5f)
        now = 0.3f; assertEquals(0.1f, d.at(true), 1e-5f)
    }

    @Test fun oneThatNeverMovedGoesOnFromItsOnePicture() {
        val d = BackdropDrift()
        now = 0.5f; assertEquals(0.31f, d.at(false), 1e-5f)
        assertEquals(0.31f, d.at(true), 1e-5f)
        now = 0.6f; assertEquals(0.41f, d.at(true), 1e-5f)
    }
}
