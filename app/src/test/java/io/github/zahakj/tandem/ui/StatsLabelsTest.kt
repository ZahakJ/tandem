package io.github.zahakj.tandem.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What stands over each hill in Stats (labelSpots, StatsUi.kt). */
class StatsLabelsTest {
    private val full = IntSize(140, 60)
    private val time = IntSize(60, 20)
    private fun spots(cx: List<Int>, top: List<Int>, picked: Int = -1, amounts: List<Long> = cx.indices.map { 100L - it }, reach: Offset = Offset.Zero, full: IntSize = this.full) =
        labelSpots(amounts, cx, top, cx.map { full }, cx.map { time }, picked, 960, reach, gap = 10, edge = 8, lift = 4)

    @Test fun eachStandsOverItsOwnTop() {
        val s = spots(listOf(300, 500, 700), listOf(300, 200, 320))
        assertEquals(listOf(LabelKind.Full, LabelKind.Full, LabelKind.Full), s.map { it.kind })
        for ((i, cx) in listOf(300, 500, 700).withIndex()) assertEquals(cx, s[i].x + s[i].wide / 2)
        assertEquals(listOf(300, 200, 320).map { it - 4 }, s.map { it.y + it.high })
    }

    @Test fun theGapAtItsBorder() {
        // Side by side at the same height: 140 wide and 10 between them is 150 from middle to middle.
        assertEquals(listOf(LabelKind.Full, LabelKind.Full), spots(listOf(300, 450), listOf(300, 300)).map { it.kind })
        // One nearer: the smaller hill keeps its time alone, still over its own top.
        val s = spots(listOf(300, 449), listOf(300, 300))
        assertEquals(listOf(LabelKind.Full, LabelKind.Time), s.map { it.kind })
        assertEquals(449, s[1].x + s[1].wide / 2)
    }

    @Test fun theLargerHillKeepsItsName() {
        val s = spots(listOf(300, 420), listOf(300, 300), amounts = listOf(5, 50))
        assertEquals(listOf(LabelKind.Time, LabelKind.Full), s.map { it.kind })
    }

    @Test fun theChosenHillAlwaysHasItsName() {
        val s = spots(listOf(300, 400, 500), listOf(300, 300, 300), picked = 1, amounts = listOf(50, 5, 40))
        assertEquals(LabelKind.Full, s[1].kind)
        assertEquals(400, s[1].x + s[1].wide / 2)
        // Its neighbours make room: 100 apart, a time alone is 100 wide from middle to middle with the name, which is 110 with the gap.
        assertEquals(listOf(LabelKind.None, LabelKind.Full, LabelKind.None), s.map { it.kind })
    }

    @Test fun theChosenStandsAsideOfTheWords() {
        // Its name would begin at 400, in the words that reach 430: it begins after them and their gap, its top still under it.
        val s = spots(listOf(470), listOf(300), picked = 0, reach = Offset(430f, 250f))
        assertEquals(LabelKind.Full, s[0].kind)
        assertEquals(440, s[0].x)
        assertTrue(s[0].x < 470 && 470 < s[0].x + s[0].wide)
        // Words that reach past its top: it goes no further than keeps its top under it.
        assertEquals(462, spots(listOf(470), listOf(300), picked = 0, reach = Offset(600f, 250f))[0].x)
        // Clear of the words it is in the middle.
        assertEquals(400, spots(listOf(470), listOf(300), picked = 0, reach = Offset(380f, 250f))[0].x)
    }

    @Test fun nothingWhereEvenTheTimeDoesNotFit() {
        val s = spots(listOf(300, 330), listOf(300, 300))
        assertEquals(listOf(LabelKind.Full, LabelKind.None), s.map { it.kind })
    }

    @Test fun neverInTheTitlesWordsOrOffTheScreen() {
        // The words reach 400 along and 250 down: a name that would start inside them gives way to the time, which stands clear.
        val s = spots(listOf(470), listOf(300), reach = Offset(400f, 250f))
        assertEquals(LabelKind.Time, s[0].kind)
        assertTrue(s[0].x >= 410)
        // Under the words it has its name.
        assertEquals(LabelKind.Full, spots(listOf(470), listOf(340), reach = Offset(400f, 250f))[0].kind)
        // At the edge: nothing leaves the screen.
        assertEquals(LabelKind.Time, spots(listOf(900), listOf(300))[0].kind)
        assertEquals(LabelKind.Full, spots(listOf(882), listOf(300))[0].kind)
        // No room above the top.
        assertEquals(LabelKind.Time, spots(listOf(500), listOf(60))[0].kind)
    }
}
