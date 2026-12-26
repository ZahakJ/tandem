package io.github.zahakj.tandem.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The room a lifted tile's card gives its rows ([LiftFit]), on the Thor's top screen (468 dp tall). */
class LiftFitTest {
    private val perch = 48.dp
    private fun height(f: LiftFit, rows: Int) = perch.value + 18 + f.row.value * rows + 2 * (rows - 1) + (if (f.footer) 34 else 0) + f.edge.value * 2

    @Test fun aFewRowsStandAsTheyAlwaysDid() {
        for (rows in 1..5) LiftFit.of(468.dp, rows, true, perch).let { assertEquals(44.dp, it.row); assertEquals(PanelMargin + 22.dp, it.edge); assertTrue(it.footer) }
    }

    @Test fun everyRowAGameCanHaveIsWhole() {
        for (rows in 6..9) assertTrue("$rows rows", height(LiftFit.of(468.dp, rows, true, perch), rows) <= 468)
    }

    /** Larger text makes the hint's line taller: it goes sooner, and at the usual largest (1.3) a long menu keeps it. */
    @Test fun largerText() {
        assertTrue(LiftFit.of(468.dp, 8, true, perch, 1.3f).footer)
        assertFalse(LiftFit.of(468.dp, 8, true, perch, 2f).footer)
    }

    /** Beside the screen's edge a big tile leans in as it is lifted, one with room enough stays where it is. */
    @Test fun aTileAtTheEdgeLeansIn() {
        assertEquals(0.dp, LiftLean.of(84.dp, 40.dp, 1.12f))
        val lean = LiftLean.of(200.dp, 20.dp, 1.12f)
        assertTrue("$lean", 20.dp + lean > 200.dp * 0.12f + 10.dp && lean < 30.dp)
    }

    @Test fun theHintGoesBeforeARowIsCut() {
        assertFalse(LiftFit.of(468.dp, 9, true, perch).footer)
        assertFalse(LiftFit.of(468.dp, 5, false, perch).footer)
    }
}
