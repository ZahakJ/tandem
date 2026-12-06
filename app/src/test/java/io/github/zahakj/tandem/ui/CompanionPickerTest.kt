package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.monitor.Pad
import org.junit.Assert.assertEquals
import org.junit.Test

class CompanionPickerTest {
    private fun picker(mode: CompanionPicker.Mode) = CompanionPicker().apply {
        all = List(12) { AppEntry("p$it", "App $it") }
        row = listOf("p7", "p2")
        open(mode)
    }

    @Test fun choosingShowsTheRowFirstInItsOrder() {
        assertEquals(listOf("p7", "p2", "p0", "p1"), picker(CompanionPicker.Mode.Edit).shown.take(4).map { it.pkg })
        assertEquals(listOf("p0", "p1", "p2"), picker(CompanionPicker.Mode.Open).shown.take(3).map { it.pkg })
    }

    @Test fun movesFiveAcrossAndStopsAtTheEdges() {
        val p = picker(CompanionPicker.Mode.Open)
        p.move(Pad.Left, rtl = false); assertEquals(0, p.at)
        p.move(Pad.Down, rtl = false); assertEquals(5, p.at)
        p.move(Pad.Down, rtl = false); assertEquals(10, p.at)
        p.move(Pad.Right, rtl = false); p.move(Pad.Right, rtl = false); assertEquals(11, p.at)
        p.put(4); p.move(Pad.Right, rtl = false); assertEquals(4, p.at)
        // A short last line: Down lands on its last app.
        p.put(8); p.move(Pad.Down, rtl = false); assertEquals(11, p.at)
        p.move(Pad.Up, rtl = false); assertEquals(6, p.at)
        p.move(Pad.Left, rtl = true); assertEquals(7, p.at)
    }

    @Test fun anAppTakenOffStaysWhereItIsWhileChoosing() {
        val p = picker(CompanionPicker.Mode.Edit)
        val before = p.shown.map { it.pkg }
        p.row = listOf("p2")
        assertEquals(before, p.shown.map { it.pkg })
        // Opened again: the row's first.
        p.open(CompanionPicker.Mode.Edit)
        assertEquals("p2", p.shown.first().pkg)
    }
}
