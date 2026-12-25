package io.github.zahakj.tandem.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A tile's drawing is sized from its box and keeps its clear space, however small the box. */
class PictureFitTest {
    @Test fun aGlyphIsSixTenthsOfTheShorterSideUpToItsMost() {
        assertEquals(36f, PictureFit.glyph(174.dp, 60.dp).value, 0.01f)
        assertEquals(44f, PictureFit.glyph(174.dp, 120.dp).value, 0.01f)
        assertEquals(30f, PictureFit.glyph(50.dp, 200.dp).value, 0.01f)
    }

    @Test fun aGlyphKeepsTheClearSpaceInEveryBox() {
        for (h in 0..160) for (w in listOf(40, 120, 174)) {
            val g = PictureFit.glyph(w.dp, h.dp)
            val short = minOf(w, h).dp
            assertTrue("$w x $h", g >= 0.dp && (g == 0.dp || g.value <= (short - PictureFit.Clear * 2).value + 0.01f))
        }
    }

    @Test fun aDrawingGrowsOnlyAsFarAsTheBoxLeavesRoom() {
        // 40 x 20 in 348 x 124 with 16 clear: the height allows 4.6 times, the most asked is 2.4.
        assertEquals(2.4f, PictureFit.scale(348, 124, 40, 20, 16f, 2.4f), 0.001f)
        // In a low box the same drawing shrinks instead of touching the edge.
        assertEquals(1.4f, PictureFit.scale(348, 60, 40, 20, 16f, 2.4f), 0.001f)
        // A drawing wider than its box is made smaller.
        assertEquals(0.5f, PictureFit.scale(132, 200, 200, 20, 16f, 1f), 0.001f)
    }

    @Test fun nothingIsDrawnWhereThereIsNoRoom() {
        assertEquals(0f, PictureFit.scale(20, 20, 40, 40, 16f, 1f), 0.001f)
        assertEquals(0.dp, PictureFit.glyph(10.dp, 10.dp))
    }

    @Test fun aThingWithItsRoomIsNotTight() {
        val box = Rect(0f, 0f, 200f, 100f)
        assertEquals(emptyList<String>(), PictureFit.tight(box, Rect(16f, 16f, 184f, 84f), 8.dp, 2f))
        // Half a pixel out is the measure, not the drawing.
        assertEquals(emptyList<String>(), PictureFit.tight(box, Rect(15.5f, 16f, 184f, 84f), 8.dp, 2f))
    }

    @Test fun eachTightSideIsNamedWithItsRoom() {
        val box = Rect(0f, 0f, 200f, 100f)
        assertEquals(listOf("left 2.0", "bottom -1.0"), PictureFit.tight(box, Rect(4f, 16f, 184f, 102f), 8.dp, 2f))
        assertEquals(listOf("right 1.0"), PictureFit.tight(box, Rect(20f, 20f, 198f, 80f), PictureFit.Words, 2f))
    }

    @Test fun aThingThatSpansItsBoxIsMeasuredTheOtherWayOnly() {
        val box = Rect(0f, 0f, 200f, 100f)
        val bar = Rect(0f, 40f, 200f, 60f)
        assertTrue(PictureFit.across(box, bar, 2f) && !PictureFit.down(box, bar, 2f))
        assertEquals(emptyList<String>(), PictureFit.tight(box, bar, PictureFit.Words, 2f, spans = true))
        assertEquals(listOf("left 0.0", "right 0.0"), PictureFit.tight(box, bar, PictureFit.Words, 2f))
        assertEquals(listOf("top 0.5"), PictureFit.tight(box, Rect(0f, 1f, 200f, 60f), PictureFit.Words, 2f, spans = true))
    }

    @Test fun theMiddleIsMeasuredInDp() {
        val o = PictureFit.offMiddle(Rect(0f, 0f, 200f, 100f), Rect(104f, 40f, 124f, 60f), 2f)
        assertEquals(7f, o.x, 0.001f)
        assertEquals(0f, o.y, 0.001f)
    }
}
