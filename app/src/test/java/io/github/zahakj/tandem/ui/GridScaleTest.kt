package io.github.zahakj.tandem.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.data.Look
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The icon grid's one scale (GridScale.kt), walked end to end on the room it has on screens of several shapes. */
class GridScaleTest {
    /** A screen in dp and whether it is the lower one. */
    private class Room(val name: String, val w: Dp, h: Float, val bottom: Boolean) {
        /** Less the dock and the strip on top, or the lower screen's header. */
        val h = (h - 74 - if (bottom) 86 else 36).dp
    }

    private val rooms = listOf(369f to "small", 320f to "medium", 420f to "large").flatMap { (dpi, d) ->
        fun of(name: String, w: Int, h: Int, bottom: Boolean) = Room("$name $d", (w * 160 / dpi).dp, h * 160 / dpi, bottom)
        listOf(
            of("16:9 top", 1920, 1080, false), of("4:3 top", 1280, 960, false), of("square top", 1080, 1080, false),
            of("16:9 bottom", 1920, 1080, true), of("4:3 bottom", 1280, 960, true), of("near square bottom", 1240, 1080, true),
        )
    }

    @After fun back() { GridScale.shown = 3; GridScale.most = 5; GridScale.mostAcross = GridScale.MAX_ACROSS }

    /** What the grid lays out for [l] in [r], as IconGridHome asks for it. */
    private fun lay(r: Room, l: Look): GridMetrics {
        val rows = if (r.bottom) GridScale.below(l.gridRows, l.gridRowsBelow) else l.gridRows
        val m = gridMetrics(r.w, r.h, l.gridScroll, l.gridAcross, l.gridGap, l.gridLabels, rows = rows)
        if (l.gridScroll != "vertical") GridScale.shown = m.rows
        GridScale.most = GridScale.mostRows(r.w, r.h, l.gridScroll, l.gridGap, l.gridLabels)
        GridScale.mostAcross = GridScale.mostColumns(r.w, r.h, l.gridGap, l.gridLabels)
        return m
    }

    private fun lanes(l: Look, m: GridMetrics) = if (l.gridScroll == "vertical") m.cols else m.rows

    /** Presses until the scale ends; every press must show exactly one more ([by] 1) or one fewer, at another size. */
    private fun walk(r: Room, from: Look, by: Int): Look {
        var l = from
        var m = lay(r, l)
        repeat(20) {
            val next = GridScale.now(l, r.bottom) + by
            if (next !in GridScale.range(l, r.bottom)) return l
            val was = m
            l = GridScale.with(l, next, r.bottom)
            m = lay(r, l)
            val say = "${r.name} ${l.gridScroll} across ${l.gridAcross} rows ${l.gridRows}"
            assertEquals(say, lanes(l, was) + by, lanes(l, m))
            // A fitted grid can only just miss a row: the one that comes in then costs its icons nothing.
            val slack = if (it == 0 && from.gridRows == 0) 0.04f else 0f
            assertTrue("$say: ${was.tile} to ${m.tile}", if (by > 0) m.tile < was.tile * (1f + slack) else m.tile > was.tile * (1f - slack))
        }
        error("no end")
    }

    @Test fun everyPressIsOneRow() {
        for (r in rooms) for (scroll in listOf("horizontal", "paged", "vertical")) for (gap in listOf(0.1f, 0.26f, 0.5f)) for (names in listOf(false, true)) {
            for (across in 4..9) for (rows in 0..5) {
                val l = Look(homeLayout = "grid", gridScroll = scroll, gridAcross = across, gridRows = rows, gridGap = gap, gridLabels = names)
                val far = walk(r, l, 1)
                val near = walk(r, far, -1)
                assertEquals(if (scroll == "vertical") GridScale.MIN_ACROSS else 1, GridScale.now(near, r.bottom))
                walk(r, near, 1)
            }
        }
    }

    /** What was shown before the first press is what the grid still shows: fitted, chosen, or three on the lower screen. */
    @Test fun nothingMovesByItself() {
        assertEquals(3, GridScale.below(0, 3))
        assertEquals(3, GridScale.below(5, 3))
        assertEquals(2, GridScale.below(2, 3))
        assertEquals(4, GridScale.below(4, 5))
        val l = Look(gridRows = 0, gridAcross = 7)
        GridScale.shown = 3
        assertEquals("choosing what is on changes nothing", l, GridScale.with(l, 3, bottom = false))
    }

    /** More than three on the lower screen, each still a fingertip wide. */
    @Test fun lowerScreenGoesFurther() {
        for (r in rooms.filter { it.bottom && it.name.endsWith("small") }) {
            lay(r, Look())
            assertTrue("${r.name}: ${GridScale.most}", GridScale.most in 4..GridScale.MAX_ROWS)
            assertTrue(gridMetrics(r.w, r.h, "horizontal", 7, 0.26f, false, rows = GridScale.most).tile >= GridScale.LEAST)
        }
    }

    @Test fun eachScreenKeepsItsOwnMost() {
        GridScale.most = 5
        val top = GridScale.with(Look(), 5, bottom = false)
        assertEquals("the lower screen stays at three", 3, GridScale.now(top, bottom = true))
        val both = GridScale.with(top, 4, bottom = true)
        assertEquals(4, GridScale.now(both, bottom = true))
        assertEquals(4, GridScale.now(both, bottom = false))
        assertEquals(4, GridScale.now(both.copy(gridRows = 5), bottom = true))
    }

    /** An empty spot far past the last tile stays as many columns past it, so the tiles stay in view beside it. */
    @Test fun anEmptySpotKeepsItsDistance() {
        fun grid(n: Int) = List(60) { if (it < n) "game:$it" else gapKey(it) }
        val g = grid(14)
        assertEquals(9 * 3 + 1, GridScale.spotAfter(8 * 4 + 1, 4, 3, g, g))
        assertEquals("the last lane has gone", 9 * 3 + 2, GridScale.spotAfter(8 * 4 + 3, 4, 3, g, g))
        assertEquals(7 * 5 + 1, GridScale.spotAfter(8 * 4 + 1, 4, 5, g, g))
        assertEquals("beside the last tile", 14, GridScale.spotAfter(14, 4, 3, g, g))
        assertEquals("a grid of nothing", 9, GridScale.spotAfter(9, 4, 3, grid(0), grid(0)))
    }
}
