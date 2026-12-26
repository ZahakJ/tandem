package io.github.zahakj.tandem.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId

/*
 * Play told as a story, for Stats: a week, a month or a year of sessions as one hill per game, and the few things
 * the page says about it. Nothing here draws or reads a store; every claim the page makes is decided here, so each
 * can be tested at its border: "most of it" only above half, "most of all" only ahead of every other.
 */

enum class StatSpan { Week, Month, Year }

/** Part of a day, by the hour a sitting began: 5 to 11, 12 to 17, 18 to 22, and the night. */
enum class Daypart {
    Morning, Afternoon, Evening, Night;

    companion object {
        fun of(hour: Int): Daypart = when (hour) { in 5..11 -> Morning; in 12..17 -> Afternoon; in 18..22 -> Evening; else -> Night }
    }
}

/** One thing with an amount: a game with its seconds and sittings. */
class StatHill(val key: String, val seconds: Long, val sessions: Int, val last: Long = 0)

/** How one thing stands among the others. */
enum class StatLead {
    /** Nothing at all. */
    None,
    /** One thing only: all of it. */
    All,
    /** More than half of the whole. */
    Most,
    /** Ahead of every other, but half or less. */
    Ahead,
    /** Two or more share the top: nothing to single out. */
    Shared,
}

class StatsStory(val span: StatSpan, val from: LocalDate, val to: LocalDate, sessions: List<PlaySession>, zone: ZoneId) {
    /** The games, the most played first; of two alike, the one played later. */
    val hills: List<StatHill> = StatsStories.hills(sessions)
    val seconds: Long = hills.sumOf { it.seconds }
    val lead: StatLead = StatsStories.lead(hills.map { it.seconds })

    /** The longest sitting; of two as long, the later. */
    val longest: PlaySession? = sessions.filter { it.d > 0 }.maxWithOrNull(compareBy<PlaySession> { it.d }.thenBy { it.s })

    /** The days with play. */
    val days: Int = sessions.map { StatsStories.dayOf(it.s, zone) }.distinct().size

    /**
     * The part of the day with the most play, by where each sitting began: only from three sittings on, and only
     * when one part is ahead of every other.
     */
    val daypart: Daypart? = run {
        if (sessions.size < StatsStories.DAYPART_MIN) return@run null
        val by = sessions.groupBy { Daypart.of(Instant.ofEpochMilli(it.s).atZone(zone).hour) }.mapValues { (_, l) -> l.sumOf { it.d } }
        StatsStories.only(by)
    }

    /** The month with the most play, when it is ahead of every other and there is another to be ahead of. */
    val busiest: Pair<Month, Long>? = run {
        val by = sessions.groupBy { StatsStories.dayOf(it.s, zone).month }.mapValues { (_, l) -> l.sumOf { it.d } }
        if (by.size < 2) null else StatsStories.only(by)?.let { it to by.getValue(it) }
    }
}

object StatsStories {
    /** How many hills carry a name on the picture; the rest stand low and unnamed, and are listed. */
    const val NAMED = 6
    const val DAYPART_MIN = 3

    fun dayOf(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    /** The first day of [span] as of [today]: its week's first day, the first of its month, the first of January. */
    fun start(span: StatSpan, today: LocalDate, first: DayOfWeek): LocalDate = when (span) {
        StatSpan.Week -> today.minusDays(((today.dayOfWeek.value - first.value + 7) % 7).toLong())
        StatSpan.Month -> today.withDayOfMonth(1)
        StatSpan.Year -> today.withDayOfYear(1)
    }

    /** The story of [span] up to [today]. A sitting belongs to the day it began on; days after today are left out. */
    fun of(sessions: List<PlaySession>, span: StatSpan, today: LocalDate, zone: ZoneId, first: DayOfWeek): StatsStory {
        val from = start(span, today, first)
        return StatsStory(span, from, today, sessions.filter { dayOf(it.s, zone).let { d -> d >= from && d <= today } }, zone)
    }

    fun hills(sessions: List<PlaySession>): List<StatHill> = sessions.groupBy { it.k }
        .map { (k, l) -> StatHill(k, l.sumOf { it.d }, l.size, l.maxOf { it.s }) }
        .filter { it.seconds > 0 }
        .sortedWith(compareByDescending<StatHill> { it.seconds }.thenByDescending { it.last })

    /** How the largest of [amounts] stands: see [StatLead]. Amounts of nothing count for nothing. */
    fun lead(amounts: List<Long>): StatLead {
        val a = amounts.filter { it > 0 }.sortedDescending()
        return when {
            a.isEmpty() -> StatLead.None
            a.size == 1 -> StatLead.All
            a[0] == a[1] -> StatLead.Shared
            a[0] * 2 > a.sum() -> StatLead.Most
            else -> StatLead.Ahead
        }
    }

    /** The key with the largest amount, when no other has as much. */
    fun <K> only(by: Map<K, Long>): K? {
        val top = by.entries.filter { it.value > 0 }.maxByOrNull { it.value } ?: return null
        return if (by.entries.count { it.value == top.value } == 1) top.key else null
    }

    /** Seconds played on each of the last [n] days; the last entry is [today]. */
    fun lastDays(sessions: List<PlaySession>, n: Int, today: LocalDate, zone: ZoneId): List<Pair<LocalDate, Long>> {
        val by = sessions.groupBy { dayOf(it.s, zone) }.mapValues { (_, l) -> l.sumOf { it.d } }
        return (n - 1 downTo 0).map { today.minusDays(it.toLong()) }.map { it to (by[it] ?: 0L) }
    }

    /**
     * Where each of [n] hills stands, left to right, when they come tallest first: the tallest in the middle, the
     * next ones by turns to its right and its left, so the range falls away to both sides.
     */
    fun places(n: Int): List<Int> {
        val out = IntArray(n)
        var left = (n - 1) / 2
        var right = left
        for (i in 0 until n) {
            if (i == 0) out[0] = left
            else if (i % 2 == 1) { right++; out[i] = right } else { left--; out[i] = left }
        }
        return out.toList()
    }
}
