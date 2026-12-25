package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rows are offered only where they change something: not while motion is held, not on a home that never reads them. */
class StudioPlanStillTest {
    @Test fun rowsAboutMotionGoWhileReduceMotionIsOn() {
        for (layout in StudioPlan.layouts) {
            val still = StudioPlan.State(layout, still = true)
            for (en in StudioPlan.moving) assertFalse("$en on $layout", StudioPlan.offers(en, still))
            assertTrue(StudioPlan.offers("Reduce motion", still))
            assertEquals(R.string.studio_feel_still, StudioPlan.pointer("feel", still))
            assertTrue(StudioPlan.offers("Animation style", StudioPlan.State(layout)))
        }
    }

    @Test fun theConsolesOwnRowsAreOnlyOnTheConsole() {
        for (layout in StudioPlan.layouts) for (en in listOf("Continue row", "Systems open on")) {
            assertEquals("$en on $layout", layout == "console", StudioPlan.offers(en, StudioPlan.State(layout)))
        }
    }

    @Test fun aSizeByNameFitsWhatThePageTakes() {
        // The Thor's top screen is 832 dp wide: 22 dp at each side, 14 dp between cards.
        assertEquals(listOf(8, 6, 5, 4), listOf("small", "medium", "large", "huge").map { Grid.columns(it, 832f, 1f) })
        assertEquals(7, Grid.columns("cols:7", 832f, 1f))
        // Wider cards under a theme that scales its icons up: fewer of them.
        assertTrue(Grid.columns("medium", 832f, 1.2f) < 6)
    }
}
