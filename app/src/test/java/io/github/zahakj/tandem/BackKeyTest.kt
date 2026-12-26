package io.github.zahakj.tandem

import io.github.zahakj.tandem.BackKey.Act
import org.junit.Assert.assertEquals
import org.junit.Test

/** The handheld's own Back button does what B does (BackKey.kt). */
class BackKeyTest {
    private fun BackKey.down(at: Long, front: Boolean = true, repeat: Int = 0) = event(true, repeat, false, at, front)
    private fun BackKey.up(at: Long, front: Boolean = true, canceled: Boolean = false) = event(false, 0, canceled, at, front)

    @Test fun inFrontItIsBFromThePressOn() {
        val k = BackKey()
        assertEquals(Act.AsB, k.down(100))
        assertEquals(Act.AsB, k.down(100, repeat = 1))
        assertEquals(Act.AsB, k.up(100))
        // And again: nothing is left over.
        assertEquals(Act.AsB, k.down(900))
        assertEquals(Act.AsB, k.up(900))
    }

    @Test fun behindAnAppItWaitsForTheReleaseSoHoldingCanStillMoveTheApp() {
        val k = BackKey()
        assertEquals(Act.None, k.down(100, front = false))
        assertEquals(Act.None, k.down(100, front = false, repeat = 1))
        assertEquals(Act.Tap, k.up(100, front = false))
        // Held: the accessibility service keeps the release, and the next press starts afresh.
        assertEquals(Act.None, k.down(2_000, front = false))
        assertEquals(Act.Tap, k.run { down(4_000, front = false); up(4_000, front = false) })
    }

    @Test fun theFrontChangingMidPressDoesNotGoBackTwice() {
        val k = BackKey()
        assertEquals(Act.AsB, k.down(100))
        assertEquals(Act.AsB, k.up(100, front = false))
        assertEquals(Act.None, k.down(500, front = false))
        assertEquals(Act.Tap, k.up(500))
    }

    @Test fun aCanceledPressAndALoneReleaseDoNothing() {
        val k = BackKey()
        assertEquals(Act.None, k.up(100))
        k.down(300, front = false)
        assertEquals(Act.None, k.up(300, front = false, canceled = true))
        k.down(700)
        assertEquals(Act.None, k.up(650))
    }
}
