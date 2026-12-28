package io.github.zahakj.tandem.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/*
 * Play as a range of mountains, for Stats: which days a week, a month or a year holds and which came before it, a
 * mountain for each day or month with a band for each game, the games ranked against the time before, and what may be
 * said of the sittings. All time is added up by JournalDay, the Journal's own, so the two pages say one number.
 * Nothing here draws or reads a store.
 */

/** One game's part of a mountain. */
class Band(val key: String, val seconds: Long)

/** What one mountain stands for. */
enum class MountOf { Day, Week, Month }

/** A day, a week inside its month, or a month, with play: its games, the most played first. */
class Mount(val of: MountOf, val from: LocalDate, val to: LocalDate, day: JournalDay) {
    val seconds: Long = day.seconds
    val bands: List<Band> = day.games.map { Band(it, day.of(it)) }.filter { it.seconds > 0 }
}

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

/** Every day, week and month with play, for the range to be drawn from whatever part of it is in view. */
class Mounts(days: Map<LocalDate, JournalDay>, today: LocalDate) {
    private val played = days.values.filter { it.date <= today && it.seconds > 0 }.sortedBy { it.date }
    val days: List<Mount> = played.map { Mount(MountOf.Day, it.date, it.date, it) }
    val months: List<Mount> = played.groupBy { YearMonth.from(it.date) }
        .map { (m, l) -> Mount(MountOf.Month, m.atDay(1), m.atEndOfMonth(), JournalDay(m.atDay(1), l.flatMap { it.sessions })) }

    /** The weeks of the month [t], each beginning on [first] and none reaching out of the month. */
    private fun weeks(t: StatTime, first: DayOfWeek): List<Mount> = played.filter { it.date in t }.groupBy { JournalDays.weekStart(it.date, first) }
        .map { (w, l) -> maxOf(w, t.from).let { a -> Mount(MountOf.Week, a, minOf(w.plusDays(6), t.to), JournalDay(a, l.flatMap { it.sessions })) } }

    /** The mountains [t] shows: a week's are days, a month's its weeks, a year's its months. */
    fun of(t: StatTime, first: DayOfWeek): List<Mount> = when (t.span) {
        StatSpan.Week -> days.filter { it.from in t }
        StatSpan.Month -> weeks(t, first)
        StatSpan.Year -> months.filter { it.from in t }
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
