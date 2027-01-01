package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Up and Down in All apps: the same column, over a shelf's name too. */
class AppsLineStepTest {
    // Six to a line: 0-3 | 4-9, 10-15 | 16-21, 22-23
    private val sizes = listOf(4, 12, 8)
    private fun up(at: Int) = lineStep(sizes, 6, at, down = false)
    private fun down(at: Int) = lineStep(sizes, 6, at, down = true)

    @Test fun insideAShelf() { assertEquals(11, down(5)); assertEquals(5, up(11)) }
    @Test fun overAName() { assertEquals(11, up(17)); assertEquals(17, down(11)); assertEquals(1, up(5)); assertEquals(5, down(1)) }
    @Test fun aShorterLine() { assertEquals(3, up(9)); assertEquals(23, down(21)); assertEquals(16, up(22)) }
    @Test fun theEnds() { assertNull(up(2)); assertNull(down(23)); assertNull(up(-1)); assertNull(lineStep(emptyList(), 6, 0, true)) }
    @Test fun anEmptyShelf() { assertEquals(3, lineStep(listOf(2, 0, 3), 6, 1, true)) }
}
