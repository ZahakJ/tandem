package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioStepTest {
    @Test fun theHomeIsAtRestOnlyWhenNothingOfTheStepIsLeft() {
        assertTrue(StudioStep.rested(0f, 0f))
        assertFalse(StudioStep.rested(0.01f, 0f))
        assertFalse(StudioStep.rested(0f, 0.01f))
    }

    @Test fun theLightStaysOnItsPartWhileTheHomeMoves() {
        // A point of a part at (0.25, 0.5) of a 1920 x 1080 home, where it is drawn at each size.
        fun at(scale: Float, shift: Float) = Pair(960f + (480f - 960f) * scale, 540f * scale + shift)
        val rest = at(0.88f, 18f)
        for ((scale, shift) in listOf(0.88f to 18f, 0.94f to 9f, 1f to 0f)) {
            val want = at(scale, shift)
            assertEquals(want.first, StudioStep.lightX(rest.first, 960f, scale, 0.88f), 0.01f)
            assertEquals(want.second, StudioStep.lightY(rest.second, scale, shift, 0.88f, 18f), 0.01f)
        }
    }
}
