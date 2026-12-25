package io.github.zahakj.tandem.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A on the preset put on last takes it off again (Presets.press). Once that is forgotten (the Studio does so before it
 * puts a setup on, and when a draft is not saved), the same press puts it on.
 */
class PresetsUndoTest {
    @Test fun aForgottenPresetGoesOnAgain() {
        Presets.remember("orbit")
        assertTrue("The preset put on last comes off on the next press", Presets.undoes("orbit"))
        assertFalse(Presets.undoes("cozy"))
        Presets.forgetUndo()
        assertFalse("Forgotten, the next press puts it on", Presets.undoes("orbit"))
    }
}
