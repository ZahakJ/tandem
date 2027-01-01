package io.github.zahakj.tandem

import io.github.zahakj.tandem.data.ControllerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which controllers count as the handheld's own (Gamepads.isBuiltInName). */
class GamepadsTest {
    @Test
    fun theThorsOdinControllerIsBuiltIn() {
        assertTrue(Gamepads.isBuiltInName("Odin Controller"))
    }

    @Test
    fun thePocketDsControllerIsBuiltIn() {
        assertTrue(Gamepads.isBuiltInName("AYANEO Controller"))
    }

    @Test
    fun theRetroidsControllerIsBuiltInOnARetroidOnly() {
        assertTrue(Gamepads.isBuiltInName("Retroid Pocket Controller", retroid = true))
        assertFalse(Gamepads.isBuiltInName("Retroid Pocket Controller"))
        for (other in listOf("Xbox Wireless Controller", "Retroid Pocket Controller 2", "My Retroid Pocket Controller", "Retroid Pocket Virtual Mouse", "", null))
            assertFalse("$other", Gamepads.isBuiltInName(other, retroid = true))
    }

    /** A Retroid's controller was in the list of outside ones, and its buttons could be swapped there: that swap goes on, and can be undone. */
    @Test
    fun aSwapSavedForTheHandheldsOwnControllerStays() {
        val name = "Retroid Pocket Controller"
        val saved = ControllerSettings(nintendo = setOf("a", "x"), names = mapOf("a" to name, "x" to "Xbox Wireless Controller"))
        assertTrue(saved.swapsOwn("a", name))
        // After a restart Android may call it "b": it shares its numbers with the maker's mouse.
        assertTrue(saved.swapsOwn("b", name) && saved.remembers("b", name))
        assertFalse("another handheld's own", saved.swapsOwn("c", "Odin Controller") || saved.remembers("c", "Odin Controller"))
        assertFalse(ControllerSettings().remembers("a", name))
        // Saved before names were.
        assertTrue(ControllerSettings(nintendo = setOf("a")).swapsOwn("a", name))
        val off = saved.swapOwn("b", name, on = false)
        assertFalse(off.swapsOwn("a", name) || off.swapsOwn("b", name))
        assertTrue("its row stays", off.remembers("b", name))
        assertEquals("the other controller's stays", setOf("x"), off.nintendo)
        assertEquals(setOf("x", "b"), off.swapOwn("b", name, on = true).nintendo)
    }

    @Test
    fun theMatchIgnoresCase() {
        assertTrue(Gamepads.isBuiltInName("ayaneo controller"))
    }

    @Test
    fun anExternalPadIsNot() {
        assertFalse(Gamepads.isBuiltInName("Xbox Wireless Controller"))
        assertFalse(Gamepads.isBuiltInName(""))
        assertFalse(Gamepads.isBuiltInName(null))
    }
}
