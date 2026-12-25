package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** A panel that fills the screen is whole once open, however long its change takes. */
class SheetTest {
    @Test fun wholeWhenOpen() {
        for ((out, into) in listOf(90 to 130, 60 to 100, 0 to 0)) {
            assertEquals(1f, Sheet.cover(1f, out, into), 0f)
            assertEquals(1f, Sheet.content(1f, out, into), 0f)
            assertEquals(0f, Sheet.content(0f, out, into), 0f)
        }
    }
}
