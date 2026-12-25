package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A choice with one option is no choice: the row says what is used, with nothing to open or step through. */
class OneChoiceTest {
    private fun row(options: List<Pair<String, String>>) =
        choice("Controller in games", Glyph.Gamepad, Palette.Lavender, "Choose one.", options, "", alone = "Connect one.") { }

    @Test fun oneOptionIsSaidPlainly() {
        val r = row(listOf("" to "Built-in"))
        assertTrue(r.fixed)
        assertEquals("Built-in", r.shownValue)
        assertEquals("Connect one.", r.help)
        assertNull(r.options)
        assertFalse(r.picker || r.segmented)
        assertNull(r.onRight)
    }

    @Test fun twoAreAChoice() {
        val r = row(listOf("" to "Built-in", "a" to "Pad"))
        assertFalse(r.fixed)
        assertEquals("Choose one.", r.help)
        assertEquals(2, r.options?.size)
    }
}
