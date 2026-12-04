package io.github.zahakj.tandem.ui

import android.view.KeyEvent
import io.github.zahakj.tandem.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** L1 / R1 in a folder: only a grid zooms; the other views jump the way they are laid out, and the hint says so. */
class ShoulderJumpTest {
    @Test fun onlyTheGridZooms() {
        assertTrue(ShoulderJump.zooms("grid"))
        for (v in listOf("list", "carousel", "shelf", "case")) assertFalse(v, ShoulderJump.zooms(v))
        assertNull(ShoulderJump.move("grid", 1, rtl = false))
        // A view from a newer Tandem (or a hand-edited file) keeps the old zoom rather than doing something odd.
        assertTrue(ShoulderJump.zooms("mosaic"))
    }

    @Test fun aListPagesUpAndDown() {
        assertEquals(ShoulderJump.Move(KeyEvent.KEYCODE_DPAD_DOWN, 5), ShoulderJump.move("list", 1, rtl = false))
        assertEquals(ShoulderJump.Move(KeyEvent.KEYCODE_DPAD_UP, 5), ShoulderJump.move("list", -1, rtl = true))
    }

    @Test fun aCarouselSkipsFiveTowardsTheEndInEitherDirection() {
        assertEquals(ShoulderJump.Move(KeyEvent.KEYCODE_DPAD_RIGHT, 5), ShoulderJump.move("carousel", 1, rtl = false))
        assertEquals(ShoulderJump.Move(KeyEvent.KEYCODE_DPAD_LEFT, 5), ShoulderJump.move("carousel", -1, rtl = false))
        // Right to left: the next covers are on the left.
        assertEquals(ShoulderJump.Move(KeyEvent.KEYCODE_DPAD_LEFT, 5), ShoulderJump.move("carousel", 1, rtl = true))
        assertEquals(ShoulderJump.Move(KeyEvent.KEYCODE_DPAD_RIGHT, 5), ShoulderJump.move("carousel", -1, rtl = true))
    }

    @Test fun aShelfStepsAShelfAndACaseAPage() {
        assertEquals(ShoulderJump.Move(KeyEvent.KEYCODE_DPAD_DOWN, 1), ShoulderJump.move("shelf", 1, rtl = false))
        assertEquals(ShoulderJump.Move(KeyEvent.KEYCODE_DPAD_UP, 3), ShoulderJump.move("case", -1, rtl = false))
        assertNull(ShoulderJump.move("case", 0, rtl = false))
    }

    @Test fun theHintNamesWhatTheyDo() {
        assertEquals(R.string.screens_switch_zoom, ShoulderJump.label("grid"))
        assertEquals(R.string.screens_switch_page, ShoulderJump.label("list"))
        assertEquals(R.string.screens_switch_page, ShoulderJump.label("case"))
        assertEquals(R.string.screens_switch_skip, ShoulderJump.label("carousel"))
        assertEquals(R.string.screens_switch_shelf, ShoulderJump.label("shelf"))
    }
}
