package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.data.HourSitting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Hours in a month with more games than the Journal keeps pictures: the one played longest has its own. */
class MostFirstTest {
    private val day = LocalDate.of(2026, 12, 2)

    @Test fun theLongestPlayedComesFirst() {
        val short = (1..60).map { HourSitting("switch/$it", day, it * 10, 1) }
        val long = HourSitting("switch/long", day, 1200, 390)
        // First of all in the month, or last.
        for (l in listOf(listOf(long) + short, short + long)) assertEquals("switch/long", mostFirst(l).first())
        assertEquals(61, mostFirst(short + long).size)
    }

    @Test fun sittingsOfOneGameCountTogether() =
        assertEquals(listOf("b", "a"), mostFirst(listOf(HourSitting("a", day, 0, 50), HourSitting("b", day, 60, 30), HourSitting("b", day, 120, 30))))

    /** Asked for no more than are kept, or the first are gone as the last come. */
    @Test fun aPageAsksForNoMoreThanAreKept() = assertTrue(StatsArt.MOST < StatsArt.KEPT)
}
