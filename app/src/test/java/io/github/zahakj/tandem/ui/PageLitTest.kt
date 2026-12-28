package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lit part of the line under a grid with many pages: at the start on the first, at the end on the last, never past it. */
class PageLitTest {
    @Test
    fun itGoesFromEndToEnd() {
        for (pages in listOf(13, 74, 240)) {
            var before = -1f
            for (at in 0 until pages) {
                val (from, long) = pageLit(pages, at)
                assertTrue("$at of $pages", from > before && from + long <= 1.0001f && long >= 0.05f)
                before = from
            }
            assertEquals(0f, pageLit(pages, 0).first, 0.0001f)
            assertEquals(1f, pageLit(pages, pages - 1).let { it.first + it.second }, 0.0001f)
        }
    }
}
