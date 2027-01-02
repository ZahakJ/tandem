package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.data.ExtrasSettings
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.SharedLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The icon grid's bar in the screen's edge: a choice of its own, and a shape that never pinches. */
class EdgeBarTest {
    /** Nobody gets it without choosing it, and another home keeps its floating bar. */
    @Test fun onlyWhereItIsChosen() {
        assertFalse(EdgeBar.tools(Look(homeLayout = "grid")) || EdgeBar.dock(Look(homeLayout = "grid")))
        val both = Look(homeLayout = "grid", barStyle = EdgeBar.EDGE, dockStyle = EdgeBar.EDGE)
        assertTrue(EdgeBar.tools(both) && EdgeBar.dock(both))
        assertFalse(EdgeBar.tools(both.copy(homeLayout = "carousel")) || EdgeBar.dock(both.copy(homeLayout = "carousel")))
        assertEquals("edge", DockLooks.of(both))
        assertEquals("elsewhere it is the floating bar", "bar", DockLooks.of(both.copy(homeLayout = "carousel")))
    }

    /** There and back: the dock is what it was. */
    @Test fun backToWhatItWas() {
        val was = Look(homeLayout = "grid")
        val edge = DockLooks.put(was, "edge")
        assertTrue(EdgeBar.dock(edge))
        assertEquals(was, DockLooks.put(edge, "bar"))
    }

    @Test fun travelsWithALook() {
        val l = SharedLook.of(Look(barStyle = "edge", barButtons = "line", dockStyle = "edge"), Settings(), ExtrasSettings(), "theme", "theme").sanitized()
        assertEquals(listOf("edge", "line", "edge"), listOf(l.barStyle, l.barButtons, l.dockStyle))
        assertNull(SharedLook(barStyle = "glitter").sanitized().barStyle)
        assertEquals("a look from before it leaves the bar alone", "edge", SharedLook().applyTo(Look(barStyle = "edge")).barStyle)
    }

    /** Close together the tray and a rest are one, far apart the rail lies between them, and there is no jump on the way. */
    @Test fun theDipNeverJumps() {
        fun at(gap: Float) = EdgeBar.dip(gap, 58f, 58f, 7f, 24f)
        assertEquals(58f, at(0f), 0.01f); assertEquals("no room for more than a notch", 58f, at(50f), 0.01f); assertEquals(7f, at(77f), 0.01f)
        for (g in 0..80) assertTrue("at $g", at(g.toFloat()) - at(g + 1f) in 0f..3f)
        assertEquals("nothing beside it", 7f, EdgeBar.dip(5f, 7f, 58f, 7f, 24f), 0.01f)
    }
}
