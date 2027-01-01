package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A panel that fills the screen is whole once open, however long its change takes. */
class SheetTest {
    @Test fun wholeWhenOpen() {
        for ((out, into) in listOf(90 to 130, 60 to 100, 0 to 0)) {
            assertEquals(1f, Sheet.cover(1f, out, into), 0f)
            assertEquals(1f, Sheet.content(1f, out, into), 0f)
            assertEquals(0f, Sheet.content(0f, out, into), 0f)
        }
    }

    /** A place's tiles never show through the home's: they begin when those have gone. */
    @Test fun aPlaceWaitsForTheHomeToGo() {
        for ((out, into) in listOf(90 to 130, 54 to 78)) for (i in 0..100) {
            val t = i / 100f
            if (Sheet.cover(t, out, into, out) < 0.999f) assertEquals(0f, Sheet.content(t, out, into, out), 0.001f)
        }
        assertEquals(1f, Sheet.content(1f, 90, 130, 90), 0f)
    }

    /** Tiles come out of the button one after another, never back, and all are there at the end. */
    @Test fun tilesSpreadAndArriveTogether() {
        for (far in listOf(0f, 0.5f, 1f, 3f)) {
            assertEquals(0f, spread(0f, far), 0f)
            assertEquals(1f, spread(1f, far), 0f)
            var was = 0f
            for (i in 0..50) { val now = spread(i / 50f, far); assertTrue(now >= was); was = now }
        }
        assertTrue(spread(0.5f, 0f) > spread(0.5f, 1f))
    }

    /** At its end the place rests on a whole row, as everywhere else. */
    @Test fun theEndIsAWholeRowToo() {
        val rows = listOf(1 to false, 4 to true, 1 to true, 2 to true)
        for (view in 200..900 step 7) {
            val top = 22; val name = 46; val row = 120
            val all = top + 8 * row + 3 * name
            val room = restRoom(rows, top, name, row, view)
            if (all <= view) { assertEquals(0, room); continue }
            val far = all + room - view
            val starts = ArrayList<Int>()
            var y = 0
            for ((n, named) in rows) { if (named) y += name; repeat(n) { starts += y; y += row } }
            assertTrue("$view", far in starts || row > view)
        }
    }
}
