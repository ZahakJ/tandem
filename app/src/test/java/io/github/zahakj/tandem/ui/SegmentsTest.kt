package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Where Left, Right and A go in a row of choices, some of which can't be had now. */
class SegmentsTest {
    private fun free(vararg i: Int): (Int) -> Boolean = { it in i }

    @Test fun oneStepWhereAllAreFree() {
        for (i in 0..3) { assertEquals(minOf(i + 1, 3), Segments.beside(i, 1, 4) { true }); assertEquals(maxOf(i - 1, 0), Segments.beside(i, -1, 4) { true }); assertEquals((i + 1) % 4, Segments.round(i, 4) { true }) }
    }

    @Test fun onPastWhatHasNoRoom() {
        assertEquals(2, Segments.beside(0, 1, 4, free(0, 2)))
        assertEquals(3, Segments.beside(1, 1, 4, free(0, 1, 3)))
        assertEquals(0, Segments.beside(3, -1, 4, free(0, 3)))
        assertEquals(0, Segments.round(2, 4, free(0, 2)))
    }

    @Test fun withNoneThatWayTheNearestSaysWhy() {
        assertEquals(2, Segments.beside(1, 1, 4, free(0, 1)))
        assertEquals(2, Segments.round(1, 4, free(1)))
        assertEquals(0, Segments.beside(0, -1, 4, free(0))); assertEquals(0, Segments.round(0, 1, free(0)))
    }
}
