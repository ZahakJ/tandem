package io.github.zahakj.tandem

import io.github.zahakj.tandem.data.ShotPicks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Picking several screenshots in the Gallery: one, a run, all, and what the counter counts. */
class ShotPicksTest {
    private val order = listOf("a", "b", "c", "d", "e", "f")

    @Test fun toggleAddsThenRemoves() {
        val one = ShotPicks.toggle(emptySet(), "c")
        assertEquals(setOf("c"), one)
        assertEquals(emptySet<String>(), ShotPicks.toggle(one, "c"))
    }

    @Test fun rangeRunsBothWaysAndKeepsWhatIsPicked() {
        assertEquals(setOf("b", "c", "d", "e"), ShotPicks.range(order, setOf("b"), "b", "e"))
        assertEquals(setOf("a", "b", "c", "d", "f"), ShotPicks.range(order, setOf("a", "f"), "d", "b"))
    }

    @Test fun rangeWithoutAnAnchorPicksJustThisOne() {
        assertEquals(setOf("d"), ShotPicks.range(order, emptySet(), null, "d"))
        assertEquals(setOf("d"), ShotPicks.range(order, emptySet(), "gone", "d"))
        assertEquals(setOf("x"), ShotPicks.range(order, setOf("x"), "a", "not shown"))
    }

    @Test fun allPicksThenClearsOnlyWhatIsShown() {
        val shown = listOf("b", "c")
        val picked = ShotPicks.all(shown, setOf("z"))
        assertEquals(setOf("z", "b", "c"), picked)
        assertTrue(ShotPicks.allPicked(shown, picked))
        assertEquals(setOf("z"), ShotPicks.all(shown, picked))
        assertFalse(ShotPicks.allPicked(emptyList(), picked))
    }

    @Test fun counterCountsOnlyFilesStillThere() {
        val picked = setOf("a", "c", "gone")
        assertEquals(2, ShotPicks.present(picked, order).size)
        assertEquals(setOf("a", "c"), ShotPicks.present(picked, order.toSet()))
    }
}
