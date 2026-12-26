package io.github.zahakj.tandem.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/*
 * The play history by day, for the Journal: what a day held, the month as a grid, and the few things the page says
 * about a day. Nothing here draws or reads a store, so each sentence's truth is tested on its own.
 */

/** One day's play: its sessions in the order they began. A session belongs to the day it began on. */
class JournalDay(val date: LocalDate, sessions: List<PlaySession>) {
    val sessions: List<PlaySession> = sessions.sortedBy { it.s }
    val seconds: Long = sessions.sumOf { it.d }

    /** The games played, the one with the most time first; of two alike, the one played later. */
    val games: List<String> = sessions.groupBy { it.k }.entries
        .sortedWith(compareByDescending<Map.Entry<String, List<PlaySession>>> { e -> e.value.sumOf { it.d } }.thenByDescending { e -> e.value.maxOf { it.s } })
        .map { it.key }

    /** The game the day is pictured by. */
    val main: String? get() = games.firstOrNull()
}

/** Everything played of one game. */
class JournalGame(val key: String, val seconds: Long, val sessions: Int, val last: Long)

object JournalDays {
    fun dayOf(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    fun byDay(sessions: List<PlaySession>, zone: ZoneId): Map<LocalDate, JournalDay> =
        sessions.groupBy { dayOf(it.s, zone) }.mapValues { (d, l) -> JournalDay(d, l) }

    /** The games, the most played first; of two alike, the one played later. */
    fun games(sessions: List<PlaySession>): List<JournalGame> = sessions.groupBy { it.k }
        .map { (k, l) -> JournalGame(k, l.sumOf { it.d }, l.size, l.maxOf { it.s }) }
        .sortedWith(compareByDescending<JournalGame> { it.seconds }.thenByDescending { it.last })

    /** A month as the cells of a grid seven wide whose weeks begin on [first]: empty cells, then its days. */
    fun month(month: YearMonth, first: DayOfWeek): List<LocalDate?> {
        val lead = (month.atDay(1).dayOfWeek.value - first.value + 7) % 7
        return List<LocalDate?>(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    }

    /** The first day of [date]'s week. */
    fun weekStart(date: LocalDate, first: DayOfWeek): LocalDate = date.minusDays(((date.dayOfWeek.value - first.value + 7) % 7).toLong())

    /**
     * "Your longest day this week": only of a day in the week [today] is in, with more play than any other day of
     * that week so far, and at least one other day played to be longer than.
     */
    fun longestThisWeek(date: LocalDate, days: Map<LocalDate, JournalDay>, today: LocalDate, first: DayOfWeek): Boolean {
        val start = weekStart(today, first)
        if (date < start || date > today) return false
        val mine = days[date]?.seconds ?: return false
        val others = (0..6).map { start.plusDays(it.toLong()) }.filter { it != date && it <= today }.mapNotNull { days[it]?.seconds }.filter { it > 0 }
        return mine > 0 && others.isNotEmpty() && others.all { mine > it }
    }

    /** The day to open on: the latest one played, or [today] when nothing was. */
    fun opening(days: Map<LocalDate, JournalDay>, today: LocalDate): LocalDate = days.keys.filter { it <= today }.maxOrNull() ?: today

    /** The first day the calendar reaches back to: the first of the month of the first play, or of this month. */
    fun earliest(days: Map<LocalDate, JournalDay>, today: LocalDate): LocalDate = (days.keys.minOrNull() ?: today).let { if (it > today) today else it }.withDayOfMonth(1)

    /** [by] days from [from], never before [earliest] nor after [today]. */
    fun step(from: LocalDate, by: Int, earliest: LocalDate, today: LocalDate): LocalDate {
        val to = from.plusDays(by.toLong())
        return if (to < earliest) earliest else if (to > today) today else to
    }

    /** What stands along the bottom of a day, in the order it happened: at most [room], and how many did not fit. */
    fun <T> trail(marks: List<Pair<Long, T>>, room: Int): Pair<List<T>, Int> {
        val sorted = marks.sortedBy { it.first }.map { it.second }
        return sorted.take(room) to (sorted.size - room).coerceAtLeast(0)
    }
}
