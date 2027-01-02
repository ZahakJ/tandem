package io.github.zahakj.tandem.ui

import androidx.compose.ui.geometry.Rect
import io.github.zahakj.tandem.data.StatsStories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How many pictures the Journal keeps, and where a tile without one says what it is. */
class StatsPicturesTest {
    /** The pictures of this page's hills, and of the pages before and after it. */
    @Test fun thePagesBesideStayToo() = assertTrue(3 * StatsStories.NAMED * StatsArt.SHARE <= StatsArt.KEPT)

    @Test fun theNameStandsWhereNothingLiesOver() {
        val r = Rect(100f, 0f, 200f, 40f)
        assertEquals(r, clearPart(r, emptyList()))
        assertEquals(r, clearPart(r, listOf(Rect(0f, 0f, 100f, 40f), Rect(200f, 0f, 300f, 40f))))
        assertEquals(Rect(130f, 0f, 200f, 40f), clearPart(r, listOf(Rect(110f, 0f, 130f, 40f))))
        assertEquals(Rect(120f, 0f, 170f, 40f), clearPart(r, listOf(Rect(170f, 0f, 260f, 40f), Rect(50f, 0f, 120f, 40f))))
        assertNull(clearPart(r, listOf(Rect(50f, 0f, 160f, 40f), Rect(150f, 0f, 260f, 40f))))
    }
}
