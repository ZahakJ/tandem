package io.github.zahakj.tandem

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which controllers count as the handheld's own (Gamepads.isBuiltInName). */
class GamepadsTest {
    @Test
    fun theThorsOdinControllerIsBuiltIn() {
        assertTrue(Gamepads.isBuiltInName("Odin Controller"))
    }

    @Test
    fun thePocketDsControllerIsBuiltIn() {
        assertTrue(Gamepads.isBuiltInName("AYANEO Controller"))
    }

    @Test
    fun theMatchIgnoresCase() {
        assertTrue(Gamepads.isBuiltInName("ayaneo controller"))
    }

    @Test
    fun anExternalPadIsNot() {
        assertFalse(Gamepads.isBuiltInName("Xbox Wireless Controller"))
        assertFalse(Gamepads.isBuiltInName(""))
        assertFalse(Gamepads.isBuiltInName(null))
    }
}
