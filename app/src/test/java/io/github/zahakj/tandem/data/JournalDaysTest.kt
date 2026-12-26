package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class JournalDaysTest {
    private val zone = ZoneId.of("UTC")
    private fun at(day: LocalDate, hour: Int, minute: Int = 0) = day.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
    private fun s(key: String, day: LocalDate, hour: Int, minutes: Int) = PlaySession(key, at(day, hour), minutes * 60L)
    private val mon = LocalDate.of(2026, 12, 21)

    @Test fun aSessionBelongsToTheDayItBeganOn() {
        val late = PlaySession("snes/a", at(mon, 23, 30), 2 * 3600L)
        val days = JournalDays.byDay(listOf(late), zone)
        assertEquals(setOf(mon), days.keys)
        assertEquals(7200L, days[mon]!!.seconds)
    }

    @Test fun aDayIsPicturedByTheGameWithTheMostTimeAndOfTwoAlikeTheLater() {
        val day = JournalDay(mon, listOf(s("snes/a", mon, 9, 30), s("snes/b", mon, 12, 20), s("snes/b", mon, 20, 20)))
        assertEquals("forty minutes in two sittings beat thirty in one", listOf("snes/b", "snes/a"), day.games)
        val even = JournalDay(mon, listOf(s("snes/a", mon, 9, 30), s("snes/b", mon, 12, 30)))
        assertEquals("snes/b", even.main)
        assertEquals("in the order they began", listOf(9, 12), JournalDay(mon, listOf(s("snes/b", mon, 12, 30), s("snes/a", mon, 9, 30))).sessions.map { ((it.s / 3600000) % 24).toInt() })
        assertNull(JournalDay(mon, emptyList()).main)
    }

    @Test fun theMonthBeginsUnderItsWeekday() {
        val december = YearMonth.of(2026, 12) // begins on a Tuesday
        val monday = JournalDays.month(december, DayOfWeek.MONDAY)
        assertEquals(1, monday.takeWhile { it == null }.size)
        assertEquals(32, monday.size)
        assertEquals(2, JournalDays.month(december, DayOfWeek.SUNDAY).takeWhile { it == null }.size)
        assertEquals(3, JournalDays.month(december, DayOfWeek.SATURDAY).takeWhile { it == null }.size)
        assertEquals("a month beginning on the week's first day has no empty cell", 0, JournalDays.month(YearMonth.of(2026, 6), DayOfWeek.MONDAY).takeWhile { it == null }.size)
    }

    @Test fun theLongestDayThisWeekIsSaidOnlyWhenItIs() {
        val wed = mon.plusDays(2)
        fun days(vararg l: PlaySession) = JournalDays.byDay(l.toList(), zone)
        fun longest(date: LocalDate, d: Map<LocalDate, JournalDay>, today: LocalDate = wed) = JournalDays.longestThisWeek(date, d, today, DayOfWeek.MONDAY)
        val two = days(s("a", mon, 10, 60), s("a", wed, 10, 61))
        assertTrue(longest(wed, two))
        assertFalse(longest(mon, two))
        assertFalse("as long is not longer", longest(wed, days(s("a", mon, 10, 60), s("a", wed, 10, 60))))
        assertFalse("the only day played is not the longest of anything", longest(wed, days(s("a", wed, 10, 60))))
        assertFalse("a day of another week is not this week's", longest(mon.minusDays(1), days(s("a", mon.minusDays(1), 10, 90), s("a", mon.minusDays(2), 10, 10), s("a", mon, 10, 5))))
        assertFalse("a day not played", longest(mon.plusDays(1), two))
        assertTrue("last week's longer day does not count against it", longest(wed, days(s("a", mon.minusDays(3), 10, 600), s("a", mon, 10, 60), s("a", wed, 10, 61))))
        assertTrue("the week begins where the calendar says", JournalDays.longestThisWeek(mon, days(s("a", mon.minusDays(1), 10, 30), s("a", mon, 10, 60)), mon, DayOfWeek.SUNDAY))
        assertFalse(JournalDays.longestThisWeek(mon, days(s("a", mon.minusDays(1), 10, 30), s("a", mon, 10, 60)), mon, DayOfWeek.MONDAY))
    }

    @Test fun itOpensOnTheLatestDayPlayedAndStaysBetweenTheFirstMonthAndToday() {
        val today = mon.plusDays(3)
        val days = JournalDays.byDay(listOf(s("a", LocalDate.of(2026, 10, 17), 10, 30), s("a", mon, 10, 30)), zone)
        assertEquals(mon, JournalDays.opening(days, today))
        assertEquals(today, JournalDays.opening(emptyMap(), today))
        val first = JournalDays.earliest(days, today)
        assertEquals(LocalDate.of(2026, 10, 1), first)
        assertEquals(today.withDayOfMonth(1), JournalDays.earliest(emptyMap(), today))
        assertEquals(today, JournalDays.step(today, 1, first, today))
        assertEquals(today, JournalDays.step(mon, 7, first, today))
        assertEquals(first, JournalDays.step(first, -1, first, today))
        assertEquals(mon.minusDays(7), JournalDays.step(mon, -7, first, today))
    }

    @Test fun theGamesAreTheMostPlayedFirst() {
        val g = JournalDays.games(listOf(s("a", mon, 10, 30), s("b", mon, 12, 20), s("b", mon.plusDays(1), 12, 20), s("c", mon.plusDays(2), 9, 30)))
        assertEquals(listOf("b", "c", "a"), g.map { it.key })
        assertEquals(2, g[0].sessions)
        assertEquals(2400L, g[0].seconds)
    }

    @Test fun theTrailIsInTheOrderItHappenedAndSaysWhatDidNotFit() {
        val (shown, more) = JournalDays.trail(listOf(30L to "c", 10L to "a", 20L to "b"), 2)
        assertEquals(listOf("a", "b"), shown)
        assertEquals(1, more)
        assertEquals(0, JournalDays.trail(listOf(1L to "a"), 6).second)
    }
}
