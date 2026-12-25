package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which half star a finger on the big stars means (RatingUi.kt), from the start side in both directions. */
class StarTouchTest {
    @Test fun leftToRight() {
        assertEquals(listOf(1, 1, 2, 5, 10), listOf(0f, 40f, 60f, 250f, 500f).map { halvesAt(it, 500f, rtl = false) })
    }

    @Test fun rightToLeft() {
        assertEquals(listOf(10, 5, 1), listOf(0f, 250f, 499f).map { halvesAt(it, 500f, rtl = true) })
    }

    @Test fun pastTheEndsStaysOnTheStars() {
        assertEquals(listOf(1, 10), listOf(-80f, 900f).map { halvesAt(it, 500f, rtl = false) })
        assertEquals(1, halvesAt(5f, 0f, rtl = false))
    }
}
