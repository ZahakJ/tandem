package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DockFitTest {
    private fun line(icon: Float, tiles: Int) = tiles * (icon + DockFit.SIDE * 2) + (tiles - 1) * 8 + 16

    @Test fun appsThatFitStayAsTheyAre() {
        assertNull(DockFit.icon(460f, 4, named = true))
        assertNull(DockFit.icon(460f, 6, named = false))
    }

    @Test fun moreAppsStandInOneLine() {
        for (tiles in 6..9) {
            val icon = DockFit.icon(460f, tiles, named = true)!!
            assertTrue("$tiles apps: $icon", icon in 22f..44f)
            assertTrue("$tiles apps fit: ${line(icon, tiles)}", line(icon, tiles) <= 460f + 0.01f)
        }
    }

    @Test fun iconsNeverGrowPastTheirSize() {
        assertEquals(44f, DockFit.icon(700f, 9, named = true)!!, 0.01f)
    }

    @Test fun largeTextGivesNamesMoreRoomOrOneLineOfTheirOwn() {
        assertEquals(60f, DockFit.name(0.85f), 0.01f)
        assertEquals(78f, DockFit.name(1.3f), 0.01f)
        assertNull(DockFit.icon(525f, 5, named = true, text = 1.3f))
        assertNull(DockFit.icon(788f, 9, named = true))
        assertEquals(44f, DockFit.icon(788f, 9, named = true, text = 1.3f)!!, 0.01f)
        assertNull(DockFit.icon(788f, 9, named = false, text = 1.3f))
    }
}
