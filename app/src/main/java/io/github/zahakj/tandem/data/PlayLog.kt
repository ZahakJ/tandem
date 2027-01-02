package io.github.zahakj.tandem.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/*
 * The Journal as a play log: the games of a day, a week, a month, a year or of all time in an order, and the bars of
 * their time. All time is added up by JournalDay, so the log says what the rest of the Journal says. Nothing here draws
 * or reads a store.
 */

/** One bar: the seconds of each game in it, and the day, the month or the hour it stands for. */
class LogBar(val parts: Map<String, Long>, val day: LocalDate? = null, val hour: Int = 0) {
    val seconds: Long = parts.values.sum()
}

/** A game of the log: its time, how many times it was played and the longest of them, 0 where that isn't known. */
data class LogGame(val key: String, val seconds: Long, val times: Int, val longest: Long)

enum class LogOrder {
    Time, Times, Longest;

    val next: LogOrder get() = entries[(ordinal + 1) % entries.size]
}

object PlayLog {
    /** The games of [sessions] with time in them, the most played first. */
    fun games(sessions: List<PlaySession>): List<LogGame> {
        val of = sessions.groupBy { it.k }
        return JournalDay(LocalDate.MIN, sessions).games.map { k -> of.getValue(k).let { l -> LogGame(k, l.sumOf { it.d }, l.size, l.maxOf { it.d }) } }.filter { it.seconds > 0 }
    }

    /** [games], the most played first, by [order]: of two alike the one played more stays ahead. */
    fun ranked(games: List<LogGame>, order: LogOrder): List<LogGame> = when (order) {
        LogOrder.Time -> games
        LogOrder.Times -> games.sortedByDescending { it.times }
        LogOrder.Longest -> games.sortedByDescending { it.longest }
    }

    private fun bar(days: List<JournalDay>, at: LocalDate): LogBar {
        val parts = LinkedHashMap<String, Long>()
        for (d in days) for (s in d.sessions) if (s.d > 0) parts[s.k] = (parts[s.k] ?: 0L) + s.d
        return LogBar(parts, day = at)
    }

    /** A bar for each day of [time], those after [today] empty; for each month where it is a year. */
    fun bars(time: StatTime, days: Map<LocalDate, JournalDay>, today: LocalDate): List<LogBar> =
        if (time.span == StatSpan.Year) {
            val of = days.values.filter { it.date in time && it.date <= today }.groupBy { YearMonth.from(it.date) }
            (1..12).map { YearMonth.of(time.from.year, it) }.map { bar(of[it].orEmpty(), it.atDay(1)) }
        } else (0L until time.length).map { time.from.plusDays(it) }.map { d -> bar(listOfNotNull(days[d]?.takeIf { d <= today }), d) }

    /** A bar for each hour [day] was played in and those between: a sitting past the hour has its rest in the next. */
    fun hours(day: JournalDay?, zone: ZoneId): List<LogBar> {
        val played = JournalHours.sittings(day, zone)
        val span = HourSpan.of(played)
        val parts = List(span.hours) { LinkedHashMap<String, Long>() }
        for (s in played) {
            var at = Math.floorMod(s.start - span.from * 60, HourSpan.DAY) * 60L
            var left = s.seconds
            while (left > 0) {
                val n = minOf(left, 3600 - at % 3600)
                parts[(at / 3600 % span.hours).toInt()].let { it[s.key] = (it[s.key] ?: 0L) + n }
                at += n; left -= n
            }
        }
        return parts.mapIndexed { i, p -> LogBar(p, hour = span.hour(i)) }
    }

    private const val MINUTE = 60L
    private const val HOUR = 3600L
    private val tops = listOf(10 * MINUTE, 20 * MINUTE, 30 * MINUTE) + listOf(1L, 2, 4, 6, 8, 10, 12, 16, 20, 24, 30, 40, 60, 80, 100, 160, 200, 300, 400, 600, 800).map { it * HOUR }

    /** What the top line stands for, the least that [most] fits under: a round time whose half is one too. */
    fun top(most: Long): Long = tops.firstOrNull { it >= most } ?: ((most + 200 * HOUR - 1) / (200 * HOUR) * 200 * HOUR)
}
