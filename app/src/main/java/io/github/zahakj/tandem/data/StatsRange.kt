package io.github.zahakj.tandem.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * A week, a month or a year of play: which days it holds and which came before it, its games ranked against the time
 * before, and what may be said of the sittings. All time is added up by JournalDay, so every page says one number.
 * Nothing here draws or reads a store.
 */

/** A week, month or year as whole days: [from] and [to] are both in it, today or not. */
data class StatTime(val span: StatSpan, val from: LocalDate, val to: LocalDate) {
    val before: StatTime get() = StatTimes.around(span, from.minusDays(1), from.dayOfWeek)
    val length: Int get() = (to.toEpochDay() - from.toEpochDay()).toInt() + 1
    operator fun contains(d: LocalDate) = d >= from && d <= to
}

object StatTimes {
    /** The [span] that [day] is in; weeks begin on [first]. */
    fun around(span: StatSpan, day: LocalDate, first: DayOfWeek): StatTime = when (span) {
        StatSpan.Week -> JournalDays.weekStart(day, first).let { StatTime(span, it, it.plusDays(6)) }
        StatSpan.Month -> StatTime(span, day.withDayOfMonth(1), day.withDayOfMonth(day.lengthOfMonth()))
        StatSpan.Year -> StatTime(span, day.withDayOfYear(1), day.withDayOfYear(day.lengthOfYear()))
    }

    /** The [span] [back] steps before the one [today] is in. */
    fun back(span: StatSpan, back: Int, today: LocalDate, first: DayOfWeek): StatTime {
        val day = when (span) { StatSpan.Week -> today.minusWeeks(back.toLong()); StatSpan.Month -> today.withDayOfMonth(1).minusMonths(back.toLong()); StatSpan.Year -> today.withDayOfYear(1).minusYears(back.toLong()) }
        return around(span, day, first)
    }

    /** How many steps back from [today] the [span] with [day] in it is. */
    fun stepsTo(span: StatSpan, day: LocalDate, today: LocalDate, first: DayOfWeek): Int {
        val a = around(span, day, first).from
        val b = around(span, today, first).from
        return when (span) {
            StatSpan.Week -> ((b.toEpochDay() - a.toEpochDay()) / 7).toInt()
            StatSpan.Month -> (b.year - a.year) * 12 + b.monthValue - a.monthValue
            StatSpan.Year -> b.year - a.year
        }.coerceAtLeast(0)
    }
}

/** How a game stands against the time before. */
sealed interface Change {
    /** Never played before this. */
    data object New : Change
    /** Longer or shorter than the time before, by this much; 0 for the same. */
    data class By(val seconds: Long) : Change
}

class Ranked(val key: String, val seconds: Long, val sittings: Int, val change: Change)

/** What a page of Stats says of [time], up to [today]. */
class StatPage(val time: StatTime, days: Map<LocalDate, JournalDay>, today: LocalDate, zone: ZoneId) {
    private val held = JournalDay(time.from, days.values.filter { it.date in time && it.date <= today }.flatMap { it.sessions })
    private val prior = JournalDay(time.before.from, days.values.filter { it.date in time.before && it.date <= today }.flatMap { it.sessions })
    val seconds: Long = held.seconds
    val before: Long = prior.seconds
    /** Days with play. */
    val played: Int = days.values.count { it.date in time && it.date <= today && it.seconds > 0 }
    /** Days of it after today. */
    val toGo: Int = (time.to.toEpochDay() - maxOf(today, time.from.minusDays(1)).toEpochDay()).toInt().coerceAtLeast(0)

    val games: List<Ranked> = run {
        val known = days.values.filter { it.date < time.from && it.seconds > 0 }.flatMapTo(HashSet()) { d -> d.sessions.filter { it.d > 0 }.map { it.k } }
        held.games.map { k -> Ranked(k, held.of(k), held.sessions.count { it.k == k }, if (k in known) Change.By(held.of(k) - prior.of(k)) else Change.New) }.filter { it.seconds > 0 }
    }

    /** The longest sitting; of two as long, the later. */
    val longest: PlaySession? = held.sessions.filter { it.d > 0 }.maxWithOrNull(compareBy<PlaySession> { it.d }.thenBy { it.s })

    /**
     * The part of the day with the most play, by where each sitting began: only from three sittings on, and only
     * when one part is ahead of every other.
     */
    val daypart: Daypart? = run {
        val s = held.sessions.filter { it.d > 0 }
        if (s.size < StatsStories.DAYPART_MIN) return@run null
        val by = s.groupBy { Daypart.of(Instant.ofEpochMilli(it.s).atZone(zone).hour) }.mapValues { (_, l) -> l.sumOf { it.d } }
        val top = by.maxBy { it.value }
        top.key.takeIf { by.values.count { it == top.value } == 1 }
    }
}
