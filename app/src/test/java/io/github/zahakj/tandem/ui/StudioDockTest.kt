package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.data.Look
import org.junit.Assert.assertEquals
import org.junit.Test

class StudioDockTest {
    @Test fun theDockComesFirstInItsOrder() {
        assertEquals(listOf("c", "a", "b", "d"), DockPicker.order(listOf("c", "a"), listOf("a", "b", "c", "d")))
        // An app on the dock that the list of apps doesn't hold (one of Tandem's own) keeps its place.
        assertEquals(listOf("tandem:x", "a", "b"), DockPicker.order(listOf("tandem:x", "a"), listOf("a", "b")))
    }

    @Test fun aPutsOnAtTheEndAndTakesOff() {
        assertEquals(listOf("a", "b", "c"), DockPicker.toggled(listOf("a", "b"), "c"))
        assertEquals(listOf("a"), DockPicker.toggled(listOf("a", "b"), "b"))
    }

    @Test fun aBarIconIsPutAwayAndBroughtBack() {
        assertEquals(listOf("stats"), BarPicker.toggled(emptyList(), "stats"))
        // In the bar's order, whichever went first.
        assertEquals(listOf("stats", "gallery"), BarPicker.toggled(listOf("gallery"), "stats"))
        assertEquals(emptyList<String>(), BarPicker.toggled(listOf("stats"), "stats"))
        assertEquals(SystemBar.ids, SystemBar.ids.fold(emptyList<String>(), BarPicker::toggled))
    }

    /** Every pair of style and background a look can hold comes to one choice, and choosing it changes nothing. */
    @Test fun oldDocksKeepTheirLook() {
        for (style in listOf("bar", "shelf", "minimal")) for (ground in listOf(true, false)) {
            val look = Look(dockStyle = style, dockBackground = ground)
            val id = DockLooks.of(look)
            // On the grid, whose dock never names its apps, a dock with nothing behind it is Icons only.
            assertEquals(if (ground) style else "minimal", DockLooks.of(style, ground, named = false))
            assertEquals("$style $ground", look, DockLooks.put(look, id))
            assertEquals(style, DockLooks.style(id))
            if (style != "minimal") assertEquals(ground, DockLooks.ground(id))
        }
    }

    /** No two choices draw the same dock: each differs in its shape, its ground or its names. */
    @Test fun noTwoChoicesAreTheSameDock() {
        val drawn = listOf("bar", "shelf", DockLooks.PLAIN, DockLooks.SHELF_PLAIN, "minimal").map { id ->
            val look = DockLooks.put(Look(), id)
            Triple(look.dockStyle == "shelf", look.dockBackground && look.dockStyle != "minimal", look.dockStyle != "minimal")
        }
        assertEquals(drawn.size, drawn.distinct().size)
    }
}
