package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAheadTest {
    @Test fun `drawn once for each install or update`() {
        assertTrue(aheadDue(last = 0, now = 100))
        assertFalse(aheadDue(last = 100, now = 100))
        assertTrue(aheadDue(last = 100, now = 200))
    }

    @Test fun `an install that can't be read draws nothing`() = assertFalse(aheadDue(last = 0, now = 0))

    @Test fun `every part has its step, before the blur that nothing covers`() {
        assertEquals((0 until SETTINGS_AHEAD_STEPS).toList(), PrimeStage.entries.map { it.settings }.filter { it >= 0 })
        assertEquals(PrimeStage.Behind, PrimeStage.entries.last())
    }
}
