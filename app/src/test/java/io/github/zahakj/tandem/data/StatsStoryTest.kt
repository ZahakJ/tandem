package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/** What Stats may say of a week, a month and a year (StatsRange.kt, StatsHours.kt, StatsStory.kt). */
class StatsStoryTest {
    private val zone = ZoneId.of("UTC")
    private val thu = LocalDate.of(2026, 12, 24)
    private val mon = LocalDate.of(2026, 12, 21)
    private fun s(key: String, day: LocalDate, hour: Int, minutes: Int) = PlaySession(key, day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(), minutes * 60L)
    private fun page(span: StatSpan, vararg l: PlaySession, back: Int = 0, first: DayOfWeek = DayOfWeek.MONDAY) =
        StatPage(StatTimes.back(span, back, thu, first), JournalDays.byDay(l.toList(), zone), thu, zone)

    @Test fun aWeekAMonthAndAYearAreWhole() {
        assertEquals(StatTime(StatSpan.Week, mon, mon.plusDays(6)), StatTimes.around(StatSpan.Week, thu, DayOfWeek.MONDAY))
        assertEquals(LocalDate.of(2026, 12, 20), StatTimes.around(StatSpan.Week, thu, DayOfWeek.SUNDAY).from)
        assertEquals("on the week's first day the week begins there", thu, StatTimes.around(StatSpan.Week, thu, DayOfWeek.THURSDAY).from)
        assertEquals(LocalDate.of(2026, 11, 1), StatTimes.around(StatSpan.Month, thu, DayOfWeek.MONDAY).before.from)
        assertEquals(30, StatTimes.around(StatSpan.Month, thu, DayOfWeek.MONDAY).before.length)
        assertEquals(LocalDate.of(2025, 1, 1), StatTimes.around(StatSpan.Year, thu, DayOfWeek.MONDAY).before.from)
        assertEquals(mon.minusDays(7), StatTimes.around(StatSpan.Week, thu, DayOfWeek.MONDAY).before.from)
        // Any day of an earlier one leads back to it, over the turn of the year too.
        for (span in StatSpan.entries) for (back in 0..30) for (first in listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY, DayOfWeek.SATURDAY)) {
            val t = StatTimes.back(span, back, thu, first)
            assertEquals(back, StatTimes.stepsTo(span, t.from, thu, first)); assertEquals(back, StatTimes.stepsTo(span, t.to, thu, first))
        }
        assertEquals("the 31st steps back through a short month", LocalDate.of(2026, 2, 1), StatTimes.back(StatSpan.Month, 1, LocalDate.of(2026, 3, 31), DayOfWeek.MONDAY).from)
    }

    @Test fun onlyWhatFallsInItCounts() {
        val p = page(StatSpan.Week, s("a", mon.minusDays(1), 10, 30), s("b", mon, 10, 20), s("c", thu.plusDays(1), 10, 50))
        assertEquals("Sunday is last week's, tomorrow is not yet", listOf("b"), p.games.map { it.key })
        assertEquals(20 * 60L to 30 * 60L, p.seconds to p.before)
        assertEquals(1 to 3, p.played to p.toGo)
        assertEquals("a week gone by has none to go", 0, page(StatSpan.Week, back = 1).toGo)
    }

    @Test fun moreLessAndNew() {
        val p = page(StatSpan.Week, s("a", mon, 10, 90), s("b", mon, 12, 30), s("c", mon, 14, 10), s("d", mon, 16, 20), s("e", mon, 18, 0),
            s("a", mon.minusDays(7), 10, 60), s("b", mon.minusDays(7), 12, 45), s("d", mon.minusDays(60), 12, 45))
        assertEquals(listOf("a", "b", "d", "c"), p.games.map { it.key })
        assertEquals(Change.By(30 * 60L), p.games[0].change)
        assertEquals(Change.By(-15 * 60L), p.games[1].change)
        assertEquals("played long ago is not new", Change.By(20 * 60L), p.games[2].change)
        assertEquals(Change.New, p.games[3].change)
    }

    @Test fun oneSumForEverySpan() {
        val l = (0 until 300).map { s("g${it % 7}", thu.minusDays((it * 5L) % 340), it % 24, 1 + it * 13 % 170) }.toTypedArray()
        val days = JournalDays.byDay(l.toList(), zone)
        val m = Mounts(days, thu)
        val y = page(StatSpan.Year, *l)
        assertEquals(y.seconds, m.of(y.time, DayOfWeek.MONDAY).sumOf { it.seconds })
        assertEquals("the days of its months", y.seconds, m.days.filter { it.from in y.time }.sumOf { it.seconds })
        assertEquals("the games' own", y.seconds, y.games.sumOf { it.seconds })
        assertEquals("the twelve months'", y.seconds, (0..11).sumOf { page(StatSpan.Month, *l, back = it).seconds })
        for (x in m.days + m.months) assertEquals(x.seconds, x.bands.sumOf { it.seconds })
        // A month's weeks add up to it whatever day they begin on, and none reaches out of it.
        for (first in listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY, DayOfWeek.SATURDAY)) for (back in 0..11) {
            val p = page(StatSpan.Month, *l, back = back)
            val w = m.of(p.time, first)
            assertEquals("$first $back", p.seconds, w.sumOf { it.seconds })
            assertTrue(w.size <= 6 && w.all { it.from in p.time && it.to in p.time && it.to.toEpochDay() - it.from.toEpochDay() < 7 })
            for ((a, b) in w.zipWithNext()) assertTrue(a.to < b.from && b.from.dayOfWeek == first)
        }
    }

    @Test fun theLongestSittingAndOfTwoAsLongTheLater() {
        assertEquals("b", page(StatSpan.Week, s("a", mon, 10, 70), s("b", mon.plusDays(1), 10, 70), s("c", mon.plusDays(2), 10, 69)).longest?.k)
        assertNull(page(StatSpan.Week).longest)
    }

    @Test fun whenYouPlayMostIsSaidOnlyWhenOnePartIsAhead() {
        assertEquals("by the time, not the times", Daypart.Morning, page(StatSpan.Week, s("a", mon, 18, 30), s("a", mon.plusDays(1), 19, 30), s("a", mon.plusDays(2), 9, 80)).daypart)
        assertNull("two sittings say too little", page(StatSpan.Week, s("a", mon, 19, 60), s("a", mon.plusDays(1), 20, 30)).daypart)
        assertNull("as much", page(StatSpan.Week, s("a", mon, 19, 60), s("a", mon, 22, 30), s("a", mon, 9, 45), s("a", mon, 10, 45)).daypart)
        assertEquals(Daypart.Morning, Daypart.of(5)); assertEquals(Daypart.Night, Daypart.of(4)); assertEquals(Daypart.Afternoon, Daypart.of(12))
        assertEquals(Daypart.Evening, Daypart.of(18)); assertEquals(Daypart.Evening, Daypart.of(22)); assertEquals(Daypart.Night, Daypart.of(23))
    }

    @Test fun aSittingPastMidnightGoesOnTheNextDay() {
        val t = StatHours.tiles(JournalDays.byDay(listOf(s("a", mon, 23, 120)), zone).values, zone)
        assertEquals(listOf(mon to 23f, mon.plusDays(1) to 0f), t.map { it.day to it.start })
        assertEquals(2f, t.map { it.end - it.start }.sum(), 0.01f)
        assertEquals(0..24, StatHours.axis(t))
        assertEquals("never fewer than nine hours", 12..21, StatHours.axis(StatHours.tiles(JournalDays.byDay(listOf(s("a", mon, 13, 30)), zone).values, zone)))
        for (h in 0..23) StatHours.axis(listOf(HourTile("a", mon, h.toFloat(), h + 0.5f))).let { assertTrue("$h: $it", it.first <= h && it.last >= h + 0.5f && it.first >= 0 && it.last <= 24 && it.last - it.first >= 9) }
    }

    @Test fun theTallestStandsInTheMiddle() {
        assertEquals(listOf(0), StatsStories.places(1))
        assertEquals(listOf(0, 1), StatsStories.places(2))
        assertEquals(listOf(1, 2, 0), StatsStories.places(3))
        assertEquals(listOf(2, 3, 1, 4, 0, 5), StatsStories.places(6))
        for (n in 1..8) assertEquals((0 until n).toList(), StatsStories.places(n).sorted())
    }
}
