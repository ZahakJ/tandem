package io.github.zahakj.tandem.ui

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where a Y menu's card goes ([LiftPlace]), in dp: never on what it is about, never at the screen's edge. */
class LiftPlaceTest {
    private val card = 256f
    private val edge = 14f

    private fun place(src: Rect, w: Float = 832f, h: Float = 468f, wants: Float = 390f, rtl: Boolean = false, whole: Boolean = true) =
        LiftPlace.of(src, w, h, card, wants, 24f, 20f, 46f, 190f, rtl, whole, rim = edge)

    /** The card's band: beside, the screen's height; over or under, what is left there. */
    private fun clear(p: LiftPlace, w: Float = 832f, h: Float = 468f) {
        assertTrue("left edge ${p.cardLeft}", p.cardLeft >= edge - 0.01f)
        assertTrue("right edge ${p.cardLeft + p.cardWidth}", p.cardLeft + p.cardWidth <= w - edge + 0.01f)
        when (p.side) {
            LiftSide.Right -> assertEquals(20f, p.cardLeft - p.item.right, 0.01f)
            LiftSide.Left -> assertEquals(20f, p.item.left - p.cardLeft - p.cardWidth, 0.01f)
            LiftSide.Below -> { assertTrue(p.top >= p.item.bottom); assertTrue(p.bottom <= h - edge + 0.01f) }
            LiftSide.Above -> { assertTrue(p.bottom <= p.item.top); assertTrue(p.top >= edge - 0.01f) }
        }
    }

    @Test fun aRowWithRoomBesideItStaysPut() {
        val row = Rect(24f, 200f, 440f, 258f)
        place(row).let { assertEquals(row, it.item); assertTrue(it.row); assertEquals(LiftSide.Right, it.side); clear(it) }
        val mirrored = Rect(392f, 200f, 808f, 258f)
        place(mirrored, rtl = true).let { assertEquals(mirrored, it.item); assertEquals(LiftSide.Left, it.side); clear(it) }
    }

    @Test fun aRowThatLeavesALittleLessKeepsTheCardBeside() {
        val p = place(Rect(14f, 200f, 338f, 258f), w = 624f)
        assertEquals(LiftSide.Right, p.side); assertEquals(252f, p.cardWidth, 0.01f); clear(p, w = 624f)
        // Much less, and it goes below.
        assertEquals(LiftSide.Below, place(Rect(14f, 100f, 380f, 158f), w = 624f).side)
    }

    @Test fun aRowAcrossTheScreenHasItAboveOrBelow() {
        for (top in listOf(60f, 150f, 200f, 260f, 330f, 396f)) for (rtl in listOf(false, true)) {
            val row = Rect(20f, top, 812f, top + 58f)
            val p = place(row, rtl = rtl)
            assertEquals(row, p.item)
            assertEquals(if (468f - row.bottom >= row.top) LiftSide.Below else LiftSide.Above, p.side)
            clear(p)
        }
    }

    @Test fun aCoverNeverHasTheCardOnIt() {
        for (w in listOf(832f, 624f)) for (x in 0..(w - 150).toInt() step 25) for (rtl in listOf(false, true)) {
            clear(place(Rect(x.toFloat(), 90f, x + 150f, 300f), w = w, rtl = rtl).also { assertTrue("${it.item}", it.item.left >= 23.9f && it.item.right <= w - 23.9f) }, w = w)
        }
    }

    @Test fun aTileWithRoomStaysWhereItIs() {
        val p = place(Rect(200f, 150f, 296f, 246f), whole = false)
        assertEquals(248f, p.item.center.x, 0.01f)
        assertEquals(198f, p.item.center.y, 0.01f)
        assertEquals(96f * 1.18f, p.item.width, 0.01f)
    }

    @Test fun aListIsCutBetweenRows() {
        with(androidx.compose.ui.unit.Density(1f)) {
            for (room in 90..460) for (row in listOf(38, 40, 44)) {
                val h = LiftFit.whole(room.dp(), row.dp()).value
                assertEquals(0f, (h - 18 + 2) % (row + 2), 0.01f)
                assertTrue("$room $row $h", h <= room || h == 18f + row)
            }
        }
    }

    private fun Int.dp() = androidx.compose.ui.unit.Dp(toFloat())
}
