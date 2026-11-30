package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** System's bottom screen follows the highlight once per real change (DetailPace in SystemApp.kt). */
class DetailPaceTest {
    @Test fun theSameItemNeverWaitsOrChanges() {
        assertNull(DetailPace.waitMs("dir:ROMs", "dir:ROMs"))
        assertNull(DetailPace.waitMs(null, null))
    }

    @Test fun aNewItemWaitsAMoment() {
        assertEquals(DetailPace.MOVE_MS, DetailPace.waitMs("dir:ROMs", "dir:ROMs/snes"))
        assertEquals(DetailPace.MOVE_MS, DetailPace.waitMs(null, "dir:ROMs"))
    }

    @Test fun nothingHighlightedWaitsLongerThanAMove() {
        // Focus passing between two rows (a folder opening) must never flash the overview in between.
        assertEquals(DetailPace.CLEAR_MS, DetailPace.waitMs("dir:ROMs", null))
        assertTrue(DetailPace.CLEAR_MS > DetailPace.MOVE_MS * 2)
    }
}
