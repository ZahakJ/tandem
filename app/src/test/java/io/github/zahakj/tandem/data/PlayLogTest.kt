package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset

/** The Journal as a play log (data/PlayLog.kt): its bars and its games say what the rest of the Journal says. */
class PlayLogTest {
    private val today = LocalDate.of(2026, 12, 24)
    private fun s(key: String, day: LocalDate, hour: Int, minute: Int, seconds: Long) = PlaySession(key, day.atTime(hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli(), seconds)
    private fun days(l: List<PlaySession>) = JournalDays.byDay(l, ZoneOffset.UTC)

    /** Two hundred games over two years, every sitting of an odd length. */
    private val many = (0 until 900).map { i -> s("g/${i * 7 % 200}", today.minusDays(i * 5L % 700), i % 24, i * 13 % 60, 61L + i * 37 % 9000) }

    @Test fun everySpanAddsUpAsTheJournalDoes() {
        val all = days(many)
        for (span in StatSpan.entries) for (back in 0..3) {
            val t = StatTimes.back(span, back, today, DayOfWeek.MONDAY)
            val page = StatPage(t, all, today, ZoneOffset.UTC)
            val bars = PlayLog.bars(t, all, today)
            assertEquals(if (span == StatSpan.Year) 12 else t.length, bars.size)
            assertEquals("$t", page.seconds, bars.sumOf { it.seconds })
            val games = PlayLog.games(all.values.filter { it.date in t && it.date <= today }.flatMap { it.sessions })
            assertEquals(page.games.map { listOf(it.key, it.seconds, it.sittings) }, games.map { listOf(it.key, it.seconds, it.times) })
        }
    }

    @Test fun theHoursOfADayAddUpToTheDay() {
        for (d in days(many).values) {
            val bars = PlayLog.hours(d, ZoneOffset.UTC)
            assertEquals("${d.date}", d.seconds, bars.sumOf { it.seconds })
            for (k in d.games) assertEquals(d.of(k), bars.sumOf { it.parts[k] ?: 0L })
        }
    }

    @Test fun aSittingPastTheHourGoesOnInTheNext() {
        val bars = PlayLog.hours(days(listOf(s("a", today, 23, 40, 50 * 60))).getValue(today), ZoneOffset.UTC)
        assertEquals(listOf(23 to 1200L, 0 to 1800L), bars.filter { it.seconds > 0 }.map { it.hour to it.seconds })
        assertEquals("nothing played: an evening, empty", 8 to 0L, PlayLog.hours(null, ZoneOffset.UTC).let { l -> l.size to l.sumOf { it.seconds } })
        // A day and more, as an edited sitting can be: nothing of it is lost.
        assertEquals(90_000L, PlayLog.hours(JournalDay(today, listOf(s("a", today, 12, 5, 90_000))), ZoneOffset.UTC).sumOf { it.seconds })
    }

    @Test fun theOrders() {
        val games = PlayLog.games(listOf(s("long", today, 8, 0, 5000), s("often", today, 10, 0, 900), s("often", today, 12, 0, 900), s("often", today, 14, 0, 900), s("most", today, 15, 0, 3000), s("most", today, 17, 0, 3000), s("none", today, 19, 0, 0)))
        fun by(o: LogOrder) = PlayLog.ranked(games, o).map { it.key }
        assertEquals(listOf("most", "long", "often"), by(LogOrder.Time))
        assertEquals(listOf("often", "most", "long"), by(LogOrder.Times))
        assertEquals(listOf("long", "most", "often"), by(LogOrder.Longest))
        assertEquals(LogOrder.Time, LogOrder.Time.next.next.next)
    }

    @Test fun theTopLineIsRound() {
        assertEquals(listOf(600L, 3600L, 7200L, 14400L), listOf(0L, 1801L, 3601L, 7201L).map(PlayLog::top))
        for (h in 1L..3000L) assertTrue("$h", PlayLog.top(h * 3600) >= h * 3600)
    }
}
