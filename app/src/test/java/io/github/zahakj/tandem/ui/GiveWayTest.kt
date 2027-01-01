package io.github.zahakj.tandem.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which way the icons beside the highlighted one move aside (GiveWay.kt). */
class GiveWayTest {
    private val lit = CellBox(3, 3)

    @Test fun theOnesBesideItMoveStraightAway() {
        assertEquals(Offset(1f, 0f), GiveWay.way(CellBox(4, 3), lit))
        assertEquals(Offset(-1f, 0f), GiveWay.way(CellBox(2, 3), lit))
        assertEquals(Offset(0f, 1f), GiveWay.way(CellBox(3, 4), lit))
        assertEquals(Offset(0f, -1f), GiveWay.way(CellBox(3, 2), lit))
    }

    @Test fun cornersMoveLessAndTheRestStaysPut() {
        val c = GiveWay.way(CellBox(4, 2), lit)
        assertTrue("$c", c.x in 0.1f..0.9f && c.y == -c.x)
        for (far in listOf(CellBox(5, 3), CellBox(3, 1), CellBox(3, 3), CellBox(6, 6))) assertEquals(Offset.Zero, GiveWay.way(far, lit))
    }

    /** Beside a tile of two by two everything along its sides moves, whichever half it stands at. */
    @Test fun besideABigOne() {
        val big = CellBox(3, 3, 2, 2)
        for (row in 3..4) assertEquals(Offset(1f, 0f), GiveWay.way(CellBox(5, row), big))
        for (col in 3..4) assertEquals(Offset(0f, -1f), GiveWay.way(CellBox(col, 2), big))
        assertEquals(Offset.Zero, GiveWay.way(CellBox(4, 4), big))
    }
}
