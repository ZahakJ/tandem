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

    /** A sitting over midnight, two of one game in a day, one over the end of a month: the day, the month and Stats add up the same. */
    @Test fun everyPageAddsUpTheSame() {
        val today = mon.plusDays(3)
        val december = YearMonth.of(2026, 12)
        val l = listOf(
            PlaySession("snes/a", at(mon, 23, 30), 2 * 3600L), s("snes/a", mon, 9, 25), s("snes/b", mon, 12, 40), s("snes/a", mon.plusDays(1), 10, 15),
            PlaySession("snes/b", at(LocalDate.of(2026, 11, 30), 23, 50), 45 * 60L), s("snes/b", today, 8, 59), s("snes/b", today.plusDays(2), 8, 500),
        )
        val days = JournalDays.byDay(l, zone)
        assertEquals("two sittings of one game are one time", 2 * 3600L + 25 * 60, days[mon]!!.of("snes/a"))
        assertEquals(days[mon]!!.seconds, days[mon]!!.games.sumOf { days[mon]!!.of(it) })
        val month = JournalDays.sum(december, days, today)
        assertEquals("days still to come are in no sum", 3, month.played)
        assertEquals((1..24).sumOf { days[december.atDay(it)]?.seconds ?: 0L }, month.seconds)
        assertEquals(StatPage(StatTimes.around(StatSpan.Month, today, DayOfWeek.MONDAY), days, today, zone).seconds, month.seconds)
        assertEquals("the night over the month's end is November's", 45 * 60L, JournalDays.sum(YearMonth.of(2026, 11), days, today).seconds)
        assertEquals("the year is its months", StatPage(StatTimes.around(StatSpan.Year, today, DayOfWeek.MONDAY), days, today, zone).seconds, (1..12).sumOf { JournalDays.sum(YearMonth.of(2026, it), days, today).seconds })
        assertEquals("snes/a" to 2 * 3600L + 40 * 60, month.most)
        assertNull(JournalDays.sum(YearMonth.of(2026, 10), days, today).most)
    }

    @Test fun everyNoteIsOnItsDay() {
        val a = s("snes/a", mon, 9, 30); val b = s("snes/b", mon, 12, 30); val moved = s("psx/set", mon.plusDays(1), 10, 30)
        val kept = mapOf(
            "snes/b@${b.s}" to "Second.", "snes/a@${a.s}" to " First. ", "psx/disc 1@${moved.s}" to "Kept over a new key.", "gba/gone@${at(mon.minusDays(40), 20)}" to "Its session is gone.",
            "odd" to "no time", "snes/a@1" to "  ",
        )
        val notes = JournalDays.notes(kept, listOf(a, b, moved), zone)
        assertEquals(setOf(mon, mon.plusDays(1), mon.minusDays(40)), notes.keys)
        assertEquals("in the order played", listOf("First.", "Second."), notes[mon]!!.map { it.text })
        assertEquals(listOf(a, b), notes[mon]!!.map { it.sitting })
        assertEquals("a sitting under a new key keeps its note", moved, notes[mon.plusDays(1)]!!.single().sitting)
        assertNull(notes[mon.minusDays(40)]!!.single().sitting)
    }

    /** journal.json as earlier versions wrote it: read, shown and written back with every note as it was. */
    @Test fun anOldFileKeepsEveryNote() {
        val b = s("snes/Paper Lantern.sfc", mon, 12, 30)
        val old = """{"sessions":{"snes/Paper Lantern.sfc@${b.s}":"Beat the marsh boss @ last.","gba/Gone (USA).gba@${at(mon.minusDays(400), 21)}":"Lent it out."},"games":{"snes/Paper Lantern.sfc":"Best music."}}"""
        val notes = kotlinx.serialization.json.Json.decodeFromString<JournalNotes>(old)
        val shown = JournalDays.notes(notes.sessions, listOf(b), zone)
        assertEquals(notes.sessions.values.toSet(), shown.values.flatten().map { it.text }.toSet())
        assertEquals(notes.sessions.keys, shown.values.flatten().map { it.key }.toSet())
        assertEquals(old, kotlinx.serialization.json.Json.encodeToString(JournalNotes.serializer(), notes))
    }

    @Test fun anotherMonthOpensOnTheSameNumberAsFarAsItGoes() {
        val today = mon.plusDays(3); val first = LocalDate.of(2026, 2, 1)
        assertEquals(LocalDate.of(2026, 11, 24), JournalDays.inMonth(today, YearMonth.of(2026, 11), first, today))
        assertEquals(LocalDate.of(2026, 2, 28), JournalDays.inMonth(LocalDate.of(2026, 3, 31), YearMonth.of(2026, 2), first, today))
        assertEquals("not past today", today, JournalDays.inMonth(LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), first, today))
    }

    @Test fun theTrailIsInTheOrderItHappenedAndSaysWhatDidNotFit() {
        val (shown, more) = JournalDays.trail(listOf(30L to "c", 10L to "a", 20L to "b"), 2)
        assertEquals(listOf("a", "b"), shown)
        assertEquals(1, more)
        assertEquals(0, JournalDays.trail(listOf(1L to "a"), 6).second)
    }
}
