package io.github.zahakj.tandem.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a page of the Journal asks its pictures at, and where a tile without one says what it is. */
class StatsPicturesTest {
    @Test fun aPageNeverAsksForMoreThanItMay() {
        for (n in listOf(0, 1, 6, 10, 40, 60, 150, 1000)) assertTrue("$n games", n.toLong() * StatsArt.share(n) <= StatsArt.MOST)
        // What is larger than its share may take twice that, and six whole ones for the mountains come on top: even then all stay.
        assertTrue(StatsArt.MOST * 2 + 6 * StatsArt.share(1) <= StatsArt.KEPT)
    }

    @Test fun aPictureIsAskedForAtItsLargestPlace() {
        val s = StatsArt.sizes(listOf("a" to Size(60f, 101f), "a" to Size(150f, 90f), "b" to Size(3f, 101f), "c" to Size(1400f, 600f)))
        assertEquals(IntSize(160, 112), s["a"])
        assertEquals(IntSize(16, 112), s["b"])
        assertEquals(StatsArt.WHOLE, s["c"])
    }

    @Test fun theNameStandsWhereNothingLiesOver() {
        val r = Rect(100f, 0f, 200f, 40f)
        assertEquals(r, clearPart(r, emptyList()))
        assertEquals(r, clearPart(r, listOf(Rect(0f, 0f, 100f, 40f), Rect(200f, 0f, 300f, 40f))))
        assertEquals(Rect(130f, 0f, 200f, 40f), clearPart(r, listOf(Rect(110f, 0f, 130f, 40f))))
        assertEquals(Rect(120f, 0f, 170f, 40f), clearPart(r, listOf(Rect(170f, 0f, 260f, 40f), Rect(50f, 0f, 120f, 40f))))
        assertNull(clearPart(r, listOf(Rect(50f, 0f, 160f, 40f), Rect(150f, 0f, 260f, 40f))))
    }
}
