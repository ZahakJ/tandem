package io.github.zahakj.tandem

import android.view.Display
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Picking the second screen among the displays Android lists (LaunchDisplay in LaunchIntents.kt). */
class LaunchDisplayTest {

    private fun pick(vararg ids: Int): Int? = LaunchDisplay.firstNonDefault(ids.toList()) { it }

    @Test
    fun theDefaultDisplayIsNeverTheSecondScreen() {
        /* The Ayaneo Pocket DS flags both panels as presentation displays: the top one is the default (0). */
        assertEquals(2, pick(Display.DEFAULT_DISPLAY, 2))
    }

    @Test
    fun theDefaultDisplayIsSkippedWhereverItSits() {
        assertEquals(2, pick(2, Display.DEFAULT_DISPLAY))
        assertEquals(4, pick(Display.DEFAULT_DISPLAY, 4, 2))
    }

    @Test
    fun theFirstOtherDisplayWinsWhenThereAreSeveral() {
        assertEquals(4, pick(4, 2))
    }

    @Test
    fun aDeviceWithOnlyTheDefaultDisplayHasNoSecondScreen() {
        assertNull(pick(Display.DEFAULT_DISPLAY))
    }

    @Test
    fun aDeviceWithNoDisplaysHasNoSecondScreen() {
        assertNull(pick())
    }

    @Test
    fun theWholeDisplayIsReturnedNotJustItsId() {
        data class Panel(val id: Int, val name: String)
        val top = Panel(Display.DEFAULT_DISPLAY, "top")
        val bottom = Panel(2, "bottom")
        assertEquals(bottom, LaunchDisplay.firstNonDefault(listOf(top, bottom)) { it.id })
    }
}
