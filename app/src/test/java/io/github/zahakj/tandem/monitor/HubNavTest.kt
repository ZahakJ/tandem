package io.github.zahakj.tandem.monitor

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HubNavTest {
    // The Panel page: two rows of six tiles, brightness, volume, a bar of five.
    private val panel = Grid(listOf(6, 6, 1, 1, 5))

    @Test fun movesAroundThePanel() {
        assertEquals(Spot(0, 1), panel.move(Spot(0, 0), Pad.Right))
        // The ends stop.
        assertEquals(Spot(0, 5), panel.move(Spot(0, 5), Pad.Right))
        assertEquals(Spot(0, 0), panel.move(Spot(0, 0), Pad.Left))
        assertEquals(Spot(0, 0), panel.move(Spot(0, 0), Pad.Up))
        // Down from a tile to the one slider, then to the bar's middle, and back up.
        assertEquals(Spot(1, 4), panel.move(Spot(0, 4), Pad.Down))
        assertEquals(Spot(2, 0), panel.move(Spot(1, 4), Pad.Down))
        assertEquals(Spot(4, 2), panel.move(Spot(3, 0), Pad.Down))
        assertEquals(Spot(4, 4), panel.move(Spot(4, 4), Pad.Down))
    }

    @Test fun keepsToTheSamePartOfTheWidth() {
        // The fifth of six tiles lands on the fourth of five buttons, the second of six on the second.
        val g = Grid(listOf(6, 5))
        assertEquals(Spot(1, 4), g.move(Spot(0, 5), Pad.Down))
        assertEquals(Spot(1, 1), g.move(Spot(0, 1), Pad.Down))
        assertEquals(Spot(0, 0), g.move(Spot(1, 0), Pad.Up))
    }

    @Test fun rightToLeftSwapsSideways() {
        assertEquals(Spot(0, 1), panel.move(Spot(0, 0), Pad.Left, rtl = true))
        assertEquals(Spot(0, 0), panel.move(Spot(0, 1), Pad.Right, rtl = true))
        // Up and down don't change.
        assertEquals(Spot(1, 0), panel.move(Spot(0, 0), Pad.Down, rtl = true))
    }

    @Test fun skipsEmptyRowsAndClamps() {
        val g = Grid(listOf(3, 0, 2))
        assertEquals(Spot(2, 1), g.move(Spot(0, 2), Pad.Down))
        assertEquals(Spot(0, 2), g.clamp(Spot(0, 9)))
        assertEquals(Spot(2, 1), g.clamp(Spot(7, 3)))
        assertEquals(Spot(0, 0), Grid(emptyList()).clamp(Spot(3, 3)))
    }

    @Test fun readsTheButtons() {
        assertEquals(Pad.A, Pad.of(96))
        assertEquals(Pad.B, Pad.of(97))
        assertEquals(Pad.B, Pad.of(4))
        assertEquals(Pad.Up, Pad.of(19))
        assertEquals(Pad.R1, Pad.of(103))
        assertNull(Pad.of(24))
    }

    @Test fun aHatOrTheStickIsOnePressPerPush() {
        val s = StickPad()
        assertEquals(listOf(Pad.Right), s.feed(1f, 0f, 0f, 0f))
        // Held: nothing more.
        assertEquals(emptyList<Pad>(), s.feed(1f, 0f, 0f, 0f))
        assertEquals(emptyList<Pad>(), s.feed(0f, 0f, 0f, 0f))
        assertEquals(listOf(Pad.Up), s.feed(0f, -1f, 0f, 0f))
        s.feed(0f, 0f, 0f, 0f)
        // The stick: past half way, once; resting near the middle, nothing.
        assertEquals(listOf(Pad.Down), s.feed(0f, 0f, 0.1f, 0.8f))
        assertEquals(emptyList<Pad>(), s.feed(0f, 0f, 0.1f, 0.45f))
        assertEquals(emptyList<Pad>(), s.feed(0f, 0f, 0f, 0.2f))
        assertEquals(listOf(Pad.Down), s.feed(0f, 0f, 0f, 0.9f))
        assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, Pad.keyCode(Pad.Left))
    }
}
