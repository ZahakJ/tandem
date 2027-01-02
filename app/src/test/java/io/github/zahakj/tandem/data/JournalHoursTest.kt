package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** The hours play is shown on (data/JournalHours.kt). */
class JournalHoursTest {
    private fun s(hour: Int, minute: Int, minutes: Int) = HourSitting("g", hour * 60 + minute, minutes * 60L)
    private fun span(vararg s: HourSitting) = HourSpan.of(s.toList())

    @Test fun theHoursFollowWhatWasPlayed() {
        assertEquals(HourSpan(17, 6), span(s(17, 20, 60), s(21, 0, 95)))
        assertEquals("a sitting that ends on the hour needs no more", HourSpan(14, 6), span(s(14, 0, 60), s(19, 0, 60)))
        assertEquals(HourSpan(9, 13), span(s(9, 30, 10), s(21, 0, 30)))
    }

    @Test fun neverFewerThanSix() {
        assertEquals(HourSpan(18, 6), span(s(20, 10, 40)))
        assertEquals("around midnight", HourSpan(21, 6), span(s(23, 30, 45)))
        assertEquals(HourSpan.Evening, span())
    }

    @Test fun pastMidnightItGoesOn() {
        val late = span(s(20, 0, 60), s(1, 15, 30))
        assertEquals(HourSpan(20, 6), late)
        assertEquals(listOf(20, 23, 0, 1), listOf(0, 3, 4, 5).map(late::hour))
    }

    @Test fun aRoundTheClockDayShowsAllOfIt() = assertEquals(24, span(*(0..23).map { s(it, 0, 60) }.toTypedArray()).hours)

    @Test fun sittingsComeFromTheirDay() {
        val day = LocalDate.of(2026, 12, 24)
        val at = day.atTime(19, 5).toInstant(ZoneOffset.UTC).toEpochMilli()
        val got = JournalHours.sittings(JournalDay(day, listOf(PlaySession("a", at, 1830), PlaySession("b", at + 9_000_000, 0))), ZoneOffset.UTC).single()
        assertEquals(listOf<Any>("a", 1145, 31), listOf(got.key, got.start, got.minutes))
        assertTrue(JournalHours.sittings(null, ZoneOffset.UTC).isEmpty())
    }
}
