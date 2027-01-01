package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the badges of a game stand on its wall (ui/AchievementWall.kt), and rows with a line over some of them. */
class WallPlanTest {
    private fun of(count: Int) = WallPlan.of(count, 1000f, 800f, least = 56f, most = 160f)

    @Test fun allOfThemFitAsLargeAsTheyCan() {
        for (n in listOf(1, 2, 7, 15, 30, 64, 100)) {
            val p = of(n)
            assertTrue("$n: ${p.high}", p.high <= 800f && p.across * p.step - p.gap <= 1000.5f && p.size <= 160f && p.size >= 56f)
        }
        assertEquals("a few are not blown up", 160f, of(3).size, 0f)
        assertTrue(of(30).size > of(100).size)
    }

    @Test fun neverSmallerThanCanBeMadeOut() {
        val p = of(700)
        assertTrue("${p.size}", p.size >= 56f && p.high > 800f)
        assertEquals("the row is filled", 1000f, p.across * p.step - p.gap, 0.5f)
    }

    @Test fun aNarrowPlaceStillHasOne() { assertEquals(1, WallPlan.of(5, 40f, 40f, 56f, 160f).across) }

    @Test fun aLineOverARowGoesWithIt() {
        val p = RowPlaces(50f, -1, 0f, 4, overs = floatArrayOf(20f, 0f, 20f, 0f))
        assertEquals(listOf(20f, 70f, 140f, 190f), (0..3).map(p::top))
        assertEquals(listOf(0f, 70f, 120f, 190f), (0..3).map(p::begins))
        assertEquals(240f, p.whole, 0f)
        assertEquals("the highlight is a row high, line or not", listOf(50f, 50f), listOf(p.highAt(20f), p.highAt(120f)))
    }
}
