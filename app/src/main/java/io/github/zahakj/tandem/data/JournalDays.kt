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

    /** The time of one game, all its sittings of the day together. */
    fun of(game: String): Long = sessions.sumOf { if (it.k == game) it.d else 0L }

    /** The game the day is pictured by. */
    val main: String? get() = games.firstOrNull()
}

/**
 * A note as journal.json keeps it: under its sitting's game and start ([key], "<game>@<start ms>"). [sitting] is that
 * sitting, or null when it is no longer in the history: the note still stands on the day it was written for.
 */
class JournalNote(val key: String, val game: String, val at: Long, val text: String, val sitting: PlaySession?)

/** A month's play, up to today: its days, added up. */
class JournalMonth(days: List<JournalDay>) {
    val seconds: Long = days.sumOf { it.seconds }
    /** How many days had play. */
    val played: Int = days.count { it.sessions.isNotEmpty() }
    /** The game with the most time and that time; of two alike, the one played later. */
    val most: Pair<String, Long>? = JournalDay(LocalDate.MIN, days.flatMap { it.sessions }).let { all -> all.main?.let { k -> k to all.of(k) } }
}

object JournalDays {
    fun dayOf(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    fun byDay(sessions: List<PlaySession>, zone: ZoneId): Map<LocalDate, JournalDay> =
        sessions.groupBy { dayOf(it.s, zone) }.mapValues { (d, l) -> JournalDay(d, l) }

    /** The month [month] of [days] (from [byDay]), its days after [today] left out. */
    fun sum(month: YearMonth, days: Map<LocalDate, JournalDay>, today: LocalDate): JournalMonth =
        JournalMonth((1..month.lengthOfMonth()).map { month.atDay(it) }.filter { it <= today }.mapNotNull { days[it] })

    /**
     * Every note by its day, in the order the sittings began. A sitting whose game's key changed (discs made one game)
     * still has its note: it began at the same moment and has none under its own key.
     */
    fun notes(kept: Map<String, String>, sessions: List<PlaySession>, zone: ZoneId): Map<LocalDate, List<JournalNote>> {
        if (kept.isEmpty()) return emptyMap()
        val own = sessions.associateBy { "${it.k}@${it.s}" }
        val byStart = sessions.filter { "${it.k}@${it.s}" !in kept }.groupBy { it.s }
        return kept.mapNotNull { (key, text) ->
            val at = key.substringAfterLast('@', "").toLongOrNull()
            if (at == null || text.isBlank()) null
            else JournalNote(key, key.substringBeforeLast('@'), at, text.trim(), own[key] ?: byStart[at]?.singleOrNull())
        }.sortedBy { it.at }.groupBy { dayOf(it.at, zone) }
    }

    /** The day in [month] for somebody coming from [from]: the same number, as near as the month and the calendar's ends allow. */
    fun inMonth(from: LocalDate, month: YearMonth, earliest: LocalDate, today: LocalDate): LocalDate =
        month.atDay(minOf(from.dayOfMonth, month.lengthOfMonth())).coerceIn(earliest, today)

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
