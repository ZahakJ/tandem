package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A held D-pad on the icon grid (GridFollow.kt, slotKey in IconGrid.kt): every repeat steps one slot from where the
 * highlight is going, and the grid glides after it, so the highlight never stops on a tile sliding in.
 */
class GridFollowTest {
    private val none = IntArray(0)

    @Test
    fun keepsAnItemInViewWithRoom() {
        // Already in, clear of both edges: nothing to do.
        assertEquals(0f, GridFollow.keepDistance(300f, 100f, 0f, 1000f, 50f), 0f)
        // Past the end: forward just far enough to leave the room after it.
        assertEquals(60f, GridFollow.keepDistance(910f, 100f, 0f, 1000f, 50f), 0.001f)
        // Before the start: back the same way.
        assertEquals(-70f, GridFollow.keepDistance(-20f, 100f, 0f, 1000f, 50f), 0.001f)
        // Bigger than the room allows (the wide card): the room shrinks so it still fits.
        assertEquals(0f, GridFollow.keepDistance(50f, 900f, 0f, 1000f, 200f), 0.001f)
        // Taller than the viewport: its start comes in first.
        assertTrue(GridFollow.keepDistance(-300f, 1400f, 0f, 1000f, 50f) < 0f)
    }

    /** What comes first is whole whenever the highlighted tile is in view with it. */
    @Test
    fun standsAtTheStartWhenBothFit() {
        // Scrolled 150: the tile at 400 is at 550 from the start, in view there.
        assertEquals(-150f, GridFollow.toStart(-150f, 400f, 100f, 1000f, 50f)!!, 0f)
        // It would end within the room kept at the end, or past it: the grid stays.
        assertNull(GridFollow.toStart(-150f, 720f, 100f, 1000f, 50f))
        assertNull(GridFollow.toStart(-600f, 700f, 100f, 1000f, 50f))
        // At the start already.
        assertNull(GridFollow.toStart(0f, 400f, 100f, 1000f, 50f))
    }

    @Test
    fun aHeldStepsRingIsRoundItsIconFromTheFirstFrame() {
        val was = androidx.compose.ui.geometry.Rect(0f, 0f, 100f, 100f)
        val now = androidx.compose.ui.geometry.Rect(0f, 120f, 100f, 220f)
        // A press: it travels all the way. Held: less than half an icon off, so it is never between two.
        assertEquals(-120f, TravelRing.startOf(was, now, held = false).top, 0.001f)
        assertTrue(TravelRing.startOf(was, now, held = true).top > -50f)
    }

    @Test
    fun arrivingTheSameWayIsTheSameLayer() {
        // Another layer each time would have everything with one composed again with its page.
        assertEquals(androidx.compose.ui.Modifier.swapArrive(ScreenSlot.Top, 20f, 0f, 5f), androidx.compose.ui.Modifier.swapArrive(ScreenSlot.Top, 20f, 0f, 5f))
    }

    @Test
    fun aHeldDirectionNeverWaitsForGood() {
        assertTrue(GridFollow.waits(there = true, placed = false, ended = false, since = 60))
        assertTrue(!GridFollow.waits(there = true, placed = true, ended = false, since = 60))
        // The glide that was to bring it ended without it, it takes far too long, or the game left the grid.
        assertTrue(!GridFollow.waits(there = true, placed = false, ended = true, since = 60))
        assertTrue(!GridFollow.waits(there = true, placed = false, ended = false, since = GridFollow.WAIT_MS))
        assertTrue(!GridFollow.waits(there = false, placed = false, ended = false, since = 60))
    }

    @Test
    fun roomShowsMostOfTheNextLine() {
        assertEquals(20f + 120f * 0.6f, GridFollow.room(10f, 100f, 20f), 0.001f)
        assertEquals(500f, GridFollow.room(500f, 100f, 20f), 0.001f)
    }

    @Test
    fun linesAreWorkedOutFromATileLaidOut() {
        // The wide card first (lazy 0), three rows: tiles 1..3 are line 0, 4..6 line 1.
        assertEquals(400, GridFollow.lineStart(7, 1, 100, 150, first = 1, lanes = 3))
        assertEquals(100, GridFollow.lineStart(3, 2, 100, 150, first = 1, lanes = 3))
        assertEquals(-50, GridFollow.lineStart(1, 4, 100, 150, first = 1, lanes = 3))
    }

    @Test
    fun aGlideEasesInWithoutOvershootOrCrawl() {
        assertEquals(240f, GridFollow.step(240f, GridFollow.FRAME_NANOS, instant = true), 0f)
        val s = GridFollow.step(240f, GridFollow.FRAME_NANOS, instant = false)
        assertTrue(s > 0f && s < 240f)
        assertTrue(GridFollow.step(-240f, GridFollow.FRAME_NANOS, instant = false) < 0f)
        // The tail never crawls, and never passes the goal.
        assertEquals(GridFollow.MIN_STEP, GridFollow.step(3f, GridFollow.FRAME_NANOS, instant = false), 0.001f)
        assertEquals(1f, GridFollow.step(1f, GridFollow.FRAME_NANOS, instant = false), 0.001f)
        // A long frame doesn't fling it past either.
        assertTrue(GridFollow.step(240f, 5_000_000_000L, instant = false) <= 240f)
        // One column's glide is over in a fraction of a second (no frames after that).
        var left = 240f
        var frames = 0
        while (kotlin.math.abs(left) >= GridFollow.SETTLED && frames < 200) { left -= GridFollow.step(left, GridFollow.FRAME_NANOS, false); frames++ }
        assertTrue("settled in $frames frames", frames in 3..20)
    }

    /**
     * The bug: Right held, the next column past the edge wasn't laid out, so the highlight stopped there. Here a key
     * repeat every 50 ms (three frames) on a sideways grid: the glide follows the highlight, and every time a repeat
     * comes, the column it steps to is already (partly) on screen, so it takes the focus at once.
     */
    @Test
    fun heldRightAlwaysFindsTheNextColumnLaidOut() {
        val tile = 180f
        val gap = 30f
        val stride = tile + gap
        val vpEnd = 1700f
        val room = GridFollow.room(30f + tile * 0.25f, tile, gap)
        var scroll = 0f
        var col = 3
        val startOf = { c: Int -> 400f + c * stride - scroll }
        repeat(60) {
            // The repeat: the next column must be partly in the viewport (laid out).
            assertTrue("column ${col + 1} laid out", startOf(col + 1) < vpEnd)
            col++
            repeat(3) {
                val d = GridFollow.keepDistance(startOf(col), tile, 0f, vpEnd, room)
                if (kotlin.math.abs(d) >= GridFollow.SETTLED) scroll += GridFollow.step(d, GridFollow.FRAME_NANOS, false)
            }
        }
        // And it keeps up: the highlighted column stays on screen the whole time.
        assertTrue(startOf(col) + tile <= vpEnd + 1f)
    }

    @Test
    fun everyRepeatStepsOnFromWhereTheHighlightIsGoing() {
        // A sideways grid of three rows and 30 columns; Right held from the top-left tile, the focus never catching up
        // (waiting): each repeat still names the next column, none is dropped.
        val size = 90
        var cur = 0
        val seen = ArrayList<Int>()
        repeat(29) {
            val m = SlotNav.next(size, none, 3, cur, cur, 1, 0, waiting = true)
            assertTrue(m is SlotMove.To)
            cur = (m as SlotMove.To).item
            seen += cur / 3
        }
        assertEquals((1..29).toList(), seen)
        // Past the last column: nothing further (stay; the grid's end isn't a way out).
        assertEquals(SlotMove.Stay, SlotNav.next(size, none, 3, cur, cur, 1, 0, waiting = false))
        // Down off the bottom row: the edge, towards the dock.
        assertEquals(SlotMove.Edge, SlotNav.next(size, none, 3, 2, 2, 0, 1, waiting = false))
        // Back to the first column and on Left: the edge (the wide card), but only once the focus is there.
        assertEquals(SlotMove.Wait, SlotNav.next(size, none, 3, 0, 0, -1, 0, waiting = true))
        assertEquals(SlotMove.Edge, SlotNav.next(size, none, 3, 0, 0, -1, 0, waiting = false))
        // Down in the last, short column: nothing below, stay.
        assertEquals(SlotMove.Stay, SlotNav.next(7, none, 3, 6, 6, 0, 1, waiting = false))
    }

    @Test
    fun aWidgetIsOneStop() {
        // Slot 0 a widget two columns wide covering 0 and 3 (rows: 3); Right from it skips its own cell.
        val owners = intArrayOf(0, -1, -1, 0, -1, -1, -1, -1, -1)
        assertEquals(SlotMove.To(6, 6), SlotNav.next(9, owners, 3, 0, 0, 1, 0, waiting = false))
        // Left from the slot after it lands on the widget.
        assertEquals(SlotMove.To(0, 3), SlotNav.next(9, owners, 3, 6, 6, -1, 0, waiting = false))
    }

    @Test
    fun theFocusLandingClearsOnlyItsOwnWait() {
        val nav = SlotFocus()
        nav.pending = "c"
        nav.landed("b", 4)
        assertEquals("c", nav.pending)
        assertEquals(4, nav.want)
        nav.landed("c", 5)
        assertNull(nav.pending)
        nav.pending = "d"
        nav.left(SlotFocus.CARD)
        assertNull(nav.pending)
        assertEquals(SlotFocus.CARD, nav.want)
    }

    /** Held, the highlight stops at the last row with something in it; rows with gaps and what follows them it runs through. */
    @Test
    fun aHeldDirectionStopsAtTheLastRowWithSomethingInIt() {
        // Three a row: a full one, an empty one, one with a single tile, then two of empty spots.
        val keys = listOf("a", "b", "c", "", "", "", "", "d", "", "", "", "", "", "", "")
        fun rests(to: Int, way: Int) = SlotNav.restsBefore(to, way, 3, keys.size) { keys[it].isEmpty() }
        assertEquals(false, rests(4, 1))
        assertEquals(false, rests(6, 1))
        assertEquals(true, rests(9, 1))
        assertEquals(true, rests(11, 1))
        // Back up, and along the row, it never rests.
        assertEquals(false, rests(9, -1))
        assertEquals(false, rests(9, 0))
    }
}
