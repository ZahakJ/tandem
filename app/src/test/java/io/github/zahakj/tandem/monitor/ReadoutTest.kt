package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadoutTest {
    private val game = "dev.nxnative.android.peanuts.plus"

    @Test fun aGapHoldsTheLastReadingInsteadOfFlickering() {
        val h = ReadoutHold()
        assertNull(h.next(live = false, null, null, null, game, 0))
        val a = h.next(live = true, null, 30f, 30f, game, 1_000)!!
        assertEquals(30f, a.fps); assertFalse(a.stale)
        // No frames for a while, same game in front: the last figure stays, marked stale.
        val b = h.next(live = false, null, null, null, game, 2_000)!!
        assertEquals(30f, b.fps); assertTrue(b.stale)
        val c = h.next(live = false, null, null, null, game, 600_000)!!
        assertTrue(c.stale)
        // Frames again.
        assertFalse(h.next(live = true, null, 29f, 30f, game, 601_000)!!.stale)
    }

    @Test fun anotherAppInFrontEndsIt() {
        val h = ReadoutHold()
        h.next(live = true, null, 60f, 60f, game, 0)
        assertNull(h.next(live = false, null, null, null, "io.github.zahakj.tandem", 1_000))
    }

    @Test fun theGamesOwnCountIsKeptAWhileBeforeTheDisplaysTakesOver() {
        val h = ReadoutHold(gameGraceMs = 8_000)
        val a = h.next(live = true, 17f, 34f, 20f, game, 0)!!
        assertTrue(a.game); assertEquals(17f, a.fps)
        // Peanuts+' file goes quiet: the game's 17 stays (stale), not the display's 34.
        val b = h.next(live = true, null, 34f, 20f, game, 3_000)!!
        assertTrue(b.game); assertEquals(17f, b.fps); assertTrue(b.stale)
        // Quiet for longer than the grace: the display's count, plainly.
        val c = h.next(live = true, null, 34f, 20f, game, 9_000)!!
        assertFalse(c.game); assertEquals(34f, c.fps); assertFalse(c.stale)
    }
}
