package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** L2 and R2 in a Settings list go from group to group ([groupJump]). */
class SettingsJumpTest {
    // Groups of 3, 2 and 4 rows.
    private val starts = listOf(0, 3, 5)
    private fun jump(at: Int, by: Int) = groupJump(starts, at, 9, by)

    @Test fun downGoesToTheNextGroupThenRound() {
        assertEquals(3, jump(0, 1))
        assertEquals(5, jump(4, 1))
        assertEquals(0, jump(5, 1))
        assertEquals(0, jump(8, 1))
    }

    @Test fun upGoesToTheGroupsTopThenTheOneBeforeThenRound() {
        assertEquals(5, jump(8, -1))
        assertEquals(3, jump(5, -1))
        assertEquals(0, jump(3, -1))
        assertEquals(5, jump(0, -1))
    }

    @Test fun aListOfOneGroupGoesToItsEnds() {
        assertEquals(6, groupJump(listOf(0), 2, 7, 1))
        assertEquals(0, groupJump(listOf(0), 2, 7, -1))
        assertEquals(0, groupJump(listOf(0), 0, 7, -1))
    }

    @Test fun fromAGalleryAboveTheRowsDownGoesToTheFirstRow() = assertEquals(0, jump(-1, 1))

    @Test fun rowsForTheSecondScreenAreRowsOfThePlan() {
        val labels = SettingsPlan.pages.values.flatten().flatMap { it.main }.map { it.label }.toSet()
        assertTrue("Not in the plan: ${SettingsPlan.twoScreens - labels}", labels.containsAll(SettingsPlan.twoScreens))
    }
}
