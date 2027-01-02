package io.github.zahakj.tandem.ui

import androidx.compose.ui.unit.Density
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

    /**
     * Each row and gap is a whole number of pixels on the screen, so a list is not its dp added up: on the Thor ten rows came
     * out a pixel taller than the card, which then showed an arrow with nothing under it.
     */
    @Test fun aListThatFitsHasNothingUnderIt() {
        for (density in listOf(1f, 369f / 320f, 1.5f, 2f, 369f / 160f, 2.625f, 2.75f, 3f, 3.5f)) for (rows in 1..14) for (screen in listOf(360, 411, 468, 540)) for (low in listOf(false, true)) {
            val d = Density(density)
            val fit = LiftFit.of(screen.dp, rows, true, 0.dp, 1f, low, d)
            val room = screen.dp - fit.edge * 2
            val laid = with(d) { LiftListRoom.roundToPx() * 2 + fit.row.roundToPx() * rows + 2.dp.roundToPx() * (rows - 1) }
            val card = with(d) { LiftFit.whole(room, fit.row, d).roundToPx() }
            val fits = laid <= with(d) { room.toPx() }
            if (fits) assertTrue("$rows rows on $screen dp at $density: $laid px in a card of $card", laid <= card)
            // Cut, it is by whole rows, and never for a hair: a row's worth is missing.
            else assertTrue("$rows rows on $screen dp at $density: $laid px in a card of $card", laid - card >= with(d) { fit.row.roundToPx() })
        }
    }

    @Test fun theHintGoesBeforeARowIsCut() {
        assertFalse(LiftFit.of(468.dp, 9, true, perch).footer)
        assertFalse(LiftFit.of(468.dp, 5, false, perch).footer)
    }
}
