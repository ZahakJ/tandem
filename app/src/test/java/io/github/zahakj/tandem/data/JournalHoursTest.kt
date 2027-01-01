package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/** The hours play is shown on (data/JournalHours.kt). */
class JournalHoursTest {
    private val day = LocalDate.of(2026, 12, 24)
    private fun s(hour: Int, minute: Int, minutes: Int, on: LocalDate = day) = HourSitting("g", on, hour * 60 + minute, minutes)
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
        assertEquals(listOf(315 to 30), late.pieces(s(1, 15, 30)).map { it.from to it.minutes })
        assertEquals("one long sitting is one piece", listOf(210 to 120), late.pieces(s(23, 30, 120)).map { it.from to it.minutes })
        assertEquals(listOf(20, 23, 0, 1), listOf(0, 3, 4, 5).map(late::hour))
    }

    @Test fun aRoundTheClockWeekShowsAllOfIt() {
        val all = span(*(0..23).map { s(it, 0, 60) }.toTypedArray())
        assertEquals(24, all.hours)
        val over = HourSitting("g", day, (all.from * 60 + HourSpan.DAY - 30) % HourSpan.DAY, 90)
        assertEquals("its rest is at the beginning", listOf(1410 to 30, 0 to 60), all.pieces(over).map { it.from to it.minutes })
        assertEquals("a day and more is the whole day once", HourSpan.DAY, all.pieces(s(12, 0, 3000)).sumOf { it.minutes })
    }

    @Test fun atMostSixHoursAreNamed() {
        for (n in HourSpan.LEAST..24) HourSpan(0, n).let { assertTrue("$n", it.hours / it.every + 1 in 2..6) }
    }

    @Test fun aMonthAddsUpItsHours() {
        val played = listOf(s(20, 30, 60), s(20, 0, 15, day.minusDays(3)), s(23, 50, 20), s(10, 0, 30, LocalDate.of(2026, 3, 1)), s(10, 0, 30, LocalDate.of(2025, 3, 1)))
        val m = JournalHours.months(played, 2026)
        assertEquals(setOf(YearMonth.of(2026, 12), YearMonth.of(2026, 3)), m.keys)
        val december = m.getValue(YearMonth.of(2026, 12))
        assertEquals(listOf(45, 30, 10, 10), listOf(20, 21, 23, 0).map { december[it] })
        assertEquals(95, december.sum())
    }

    @Test fun sittingsComeFromTheDays() {
        val at = day.atTime(19, 5).toInstant(ZoneOffset.UTC).toEpochMilli()
        val days = JournalDays.byDay(listOf(PlaySession("a", at, 1830), PlaySession("b", at + 9_000_000, 0)), ZoneOffset.UTC)
        val got = JournalHours.sittings(days, day, day, ZoneOffset.UTC).single()
        assertEquals(listOf("a", 1145, 31), listOf(got.key, got.start, got.minutes))
        assertTrue(JournalHours.sittings(days, day.plusDays(1), day.plusDays(9), ZoneOffset.UTC).isEmpty())
    }

    @Test fun aTouchedLaneIsItsNearestDay() {
        val from = LocalDate.of(2026, 12, 1)
        assertEquals(LocalDate.of(2026, 12, 21), JournalHours.nearest(day, DayOfWeek.MONDAY, from, LocalDate.of(2026, 12, 24)))
        assertEquals("not one still to come", LocalDate.of(2026, 12, 18), JournalHours.nearest(day, DayOfWeek.FRIDAY, from, day))
        assertEquals(null, JournalHours.nearest(from, DayOfWeek.MONDAY, from, from))
    }
}
