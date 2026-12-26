package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId

class StatsStoryTest {
    private val zone = ZoneId.of("UTC")
    private fun s(key: String, day: LocalDate, hour: Int, minutes: Int) = PlaySession(key, day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(), minutes * 60L)
    private val thu = LocalDate.of(2026, 12, 24)
    private fun story(span: StatSpan, vararg l: PlaySession, today: LocalDate = thu) = StatsStories.of(l.toList(), span, today, zone, DayOfWeek.MONDAY)

    @Test fun mostIsOnlySaidAboveHalf() {
        assertEquals(StatLead.None, StatsStories.lead(emptyList()))
        assertEquals(StatLead.None, StatsStories.lead(listOf(0, 0)))
        assertEquals(StatLead.All, StatsStories.lead(listOf(10)))
        assertEquals("nothing played of the other counts for nothing", StatLead.All, StatsStories.lead(listOf(10, 0)))
        assertEquals("3 h of 6 h 20 min is ahead, not most", StatLead.Ahead, StatsStories.lead(listOf(180, 85, 70, 45)))
        assertEquals("exactly half is not most", StatLead.Ahead, StatsStories.lead(listOf(100, 60, 40)))
        assertEquals("a second over half is", StatLead.Most, StatsStories.lead(listOf(101, 60, 40)))
        assertEquals("half each: nothing to single out", StatLead.Shared, StatsStories.lead(listOf(50, 50)))
        assertEquals(StatLead.Shared, StatsStories.lead(listOf(40, 40, 20)))
        assertEquals(StatLead.Ahead, StatsStories.lead(listOf(41, 40, 20)))
    }

    @Test fun aSpanBeginsWhereItSaysAndEndsToday() {
        assertEquals(LocalDate.of(2026, 12, 21), StatsStories.start(StatSpan.Week, thu, DayOfWeek.MONDAY))
        assertEquals(LocalDate.of(2026, 12, 20), StatsStories.start(StatSpan.Week, thu, DayOfWeek.SUNDAY))
        assertEquals("on the week's first day the week is that day", thu, StatsStories.start(StatSpan.Week, thu, DayOfWeek.THURSDAY))
        assertEquals(LocalDate.of(2026, 12, 1), StatsStories.start(StatSpan.Month, thu, DayOfWeek.MONDAY))
        assertEquals(LocalDate.of(2026, 1, 1), StatsStories.start(StatSpan.Year, thu, DayOfWeek.MONDAY))
        val sun = LocalDate.of(2026, 12, 20)
        val mon = sun.plusDays(1)
        val week = story(StatSpan.Week, s("a", sun, 10, 30), s("b", mon, 10, 20), s("c", thu.plusDays(1), 10, 50))
        assertEquals("Sunday is last week's, tomorrow is not yet", listOf("b"), week.hills.map { it.key })
        assertEquals(listOf("a", "b"), story(StatSpan.Month, s("a", sun, 10, 30), s("b", mon, 10, 20), s("z", LocalDate.of(2026, 11, 30), 10, 90)).hills.map { it.key })
        assertEquals(listOf("z", "a"), story(StatSpan.Year, s("a", sun, 10, 30), s("z", LocalDate.of(2026, 1, 1), 10, 90), s("y", LocalDate.of(2025, 12, 31), 10, 500)).hills.map { it.key })
    }

    @Test fun theHillsAreTheMostPlayedFirstAndOfTwoAlikeTheLater() {
        val mon = LocalDate.of(2026, 12, 21)
        val st = story(StatSpan.Week, s("a", mon, 10, 30), s("b", mon, 12, 20), s("b", mon.plusDays(1), 12, 20), s("c", mon.plusDays(2), 9, 30), s("d", mon, 8, 0))
        assertEquals("a game with no time in it is not a hill", listOf("b", "c", "a"), st.hills.map { it.key })
        assertEquals(2, st.hills[0].sessions)
        assertEquals(100 * 60L, st.seconds)
        assertEquals(3, st.days)
        assertEquals(StatLead.Ahead, st.lead)
    }

    @Test fun theLongestSittingAndOfTwoAsLongTheLater() {
        val mon = LocalDate.of(2026, 12, 21)
        val st = story(StatSpan.Week, s("a", mon, 10, 70), s("b", mon.plusDays(1), 10, 70), s("c", mon.plusDays(2), 10, 69))
        assertEquals("b", st.longest?.k)
        assertNull(story(StatSpan.Week).longest)
    }

    @Test fun thePartOfTheDayIsSaidOnlyWhenOneIsAhead() {
        val mon = LocalDate.of(2026, 12, 21)
        assertEquals(Daypart.Evening, story(StatSpan.Week, s("a", mon, 19, 60), s("a", mon.plusDays(1), 22, 30), s("a", mon.plusDays(2), 9, 80)).daypart)
        assertNull("two sittings say too little", story(StatSpan.Week, s("a", mon, 19, 60), s("a", mon.plusDays(1), 20, 30)).daypart)
        assertNull("as much in the morning as in the evening", story(StatSpan.Week, s("a", mon, 19, 60), s("a", mon.plusDays(1), 22, 30), s("a", mon.plusDays(2), 9, 90)).daypart)
        assertEquals(Daypart.Morning, Daypart.of(5)); assertEquals(Daypart.Night, Daypart.of(4)); assertEquals(Daypart.Morning, Daypart.of(11)); assertEquals(Daypart.Afternoon, Daypart.of(12))
        assertEquals(Daypart.Afternoon, Daypart.of(17)); assertEquals(Daypart.Evening, Daypart.of(18)); assertEquals(Daypart.Evening, Daypart.of(22)); assertEquals(Daypart.Night, Daypart.of(23)); assertEquals(Daypart.Night, Daypart.of(0))
    }

    @Test fun theBusiestMonthNeedsAnotherToBeAheadOf() {
        val aug = LocalDate.of(2026, 8, 10)
        val mar = LocalDate.of(2026, 3, 14)
        assertEquals(Month.AUGUST to 3 * 3600L, story(StatSpan.Year, s("a", aug, 10, 120), s("b", aug.plusDays(1), 10, 60), s("a", mar, 10, 150)).busiest)
        assertNull("one month played is not the busiest of anything", story(StatSpan.Year, s("a", aug, 10, 120)).busiest)
        assertNull("two as busy", story(StatSpan.Year, s("a", aug, 10, 120), s("a", mar, 10, 120)).busiest)
    }

    @Test fun theLastDaysEndToday() {
        val days = StatsStories.lastDays(listOf(s("a", thu, 10, 30), s("b", thu, 12, 10), s("a", thu.minusDays(29), 10, 5), s("a", thu.minusDays(30), 10, 99)), 30, thu, zone)
        assertEquals(30, days.size)
        assertEquals(thu to 40 * 60L, days.last())
        assertEquals(thu.minusDays(29) to 5 * 60L, days.first())
    }

    @Test fun theTallestStandsInTheMiddle() {
        assertEquals(listOf(0), StatsStories.places(1))
        assertEquals(listOf(0, 1), StatsStories.places(2))
        assertEquals(listOf(1, 2, 0), StatsStories.places(3))
        assertEquals(listOf(2, 3, 1, 4, 0, 5), StatsStories.places(6))
        for (n in 1..8) assertEquals((0 until n).toList(), StatsStories.places(n).sorted())
    }
}
