package io.github.zahakj.tandem.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A screen's items can't take the focus from under a popup in their window (Focus.kt, ScreenFocus). The Console bug:
 * B from a page of a game's edit screen dropped the focus to the window, which gave it to the first game in the row
 * behind, and the home's highlight moved there.
 */
class ScreenFocusTest {
    private val top = Any()
    private val bottom = Any()

    @Test fun nothingOpenTheScreenTakesIt() {
        assertFalse(ScreenFocus.covered(top, emptyList()))
        assertTrue(ScreenFocus.mayFocus(dormant = false, covered = false))
    }

    @Test fun aPopupOverTheScreenKeepsItOut() {
        // The edit screen over the Console: no card behind it may take the focus, however it falls.
        assertTrue(ScreenFocus.covered(top, listOf(top)))
        assertFalse(ScreenFocus.mayFocus(dormant = false, covered = ScreenFocus.covered(top, listOf(top))))
        // A menu over the edit screen: still covered.
        assertTrue(ScreenFocus.covered(top, listOf(top, top)))
    }

    @Test fun aPopupOnTheOtherScreenLeavesThisOneFree() {
        assertFalse(ScreenFocus.covered(bottom, listOf(top)))
        assertTrue(ScreenFocus.covered(bottom, listOf(top, bottom)))
    }

    @Test fun aPopupWhoseWindowIsUnknownCoversEveryScreen() {
        assertTrue(ScreenFocus.covered(bottom, listOf(null)))
        assertTrue(ScreenFocus.covered(top, listOf(null)))
    }

    @Test fun aHiddenKeptScreenNeverTakesIt() {
        assertFalse(ScreenFocus.mayFocus(dormant = true, covered = false))
    }
}
