package io.github.zahakj.tandem.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/*
 * When it was played: the sittings of a week, a month or a year on the hours of the day. Nothing here draws or reads a
 * store.
 */

/** A sitting on its day: it began [start] minutes after midnight and was [minutes] long. */
class HourSitting(val key: String, val day: LocalDate, val start: Int, val minutes: Int)

/** Part of a sitting on the hours shown, in minutes from the first of them. */
class HourPiece(val from: Int, val minutes: Int)

/** The hours shown: [hours] of them from [from] o'clock, past midnight where the play went on past it. */
data class HourSpan(val from: Int, val hours: Int) {
    val minutes: Int get() = hours * 60

    /** The hour of the day [n] hours in. */
    fun hour(n: Int): Int = (from + n) % 24

    /** Where [s] is drawn. Only with all 24 hours shown may one go over the end: its rest is then at the beginning. */
    fun pieces(s: HourSitting): List<HourPiece> {
        val at = Math.floorMod(s.start - from * 60, DAY)
        val long = minOf(s.minutes, DAY)
        return if (at + long <= minutes) listOf(HourPiece(at, long)) else listOf(HourPiece(at, minutes - at), HourPiece(0, minOf(at + long - minutes, at)))
    }

    /** Every how many hours one is named: at most six names in all. */
    val every: Int get() = listOf(1, 2, 3, 4, 6).first { hours / it <= 5 }

    companion object {
        const val DAY = 24 * 60
        /** The fewest hours shown. */
        const val LEAST = 6
        /** An evening, where nothing was played. */
        val Evening = HourSpan(16, 8)
        /** The hour a night is over. */
        private const val DAWN = 5

        /** The hours all of [played] fit in: whole ones, the fewest that do, and [LEAST] at least. */
        fun of(played: List<HourSitting>): HourSpan {
            if (played.isEmpty()) return Evening
            val used = BooleanArray(24)
            for (s in played) for (h in s.start / 60..(s.start + minOf(s.minutes, DAY).coerceAtLeast(1) - 1) / 60) used[h % 24] = true
            // The longest stretch without play is what is left out; of two as long, the one that ends later in the night.
            var best = 0
            var ends = DAWN
            for (i in 0 until 24) {
                val end = (DAWN + i) % 24
                if (!used[end]) continue
                var n = 0
                while (n < 24 && !used[Math.floorMod(end - 1 - n, 24)]) n++
                if (n > best) { best = n; ends = end }
            }
            val hours = 24 - best
            if (hours >= LEAST) return HourSpan(ends, hours)
            return HourSpan(Math.floorMod(ends - (LEAST - hours) / 2, 24), LEAST)
        }
    }
}

object JournalHours {
    /** The sittings of [days] between [from] and [to], in the order they began. */
    fun sittings(days: Map<LocalDate, JournalDay>, from: LocalDate, to: LocalDate, zone: ZoneId): List<HourSitting> =
        days.values.filter { it.date in from..to }.sortedBy { it.date }.flatMap { d ->
            d.sessions.filter { it.d > 0 }.map { s ->
                val t = Instant.ofEpochMilli(s.s).atZone(zone)
                HourSitting(s.k, d.date, t.hour * 60 + t.minute, ((s.d + 59) / 60).toInt().coerceAtLeast(1))
            }
        }

    /** For each month of [year], the minutes played in each hour of the day. */
    fun months(played: List<HourSitting>, year: Int): Map<YearMonth, IntArray> {
        val out = LinkedHashMap<YearMonth, IntArray>()
        for (s in played) {
            if (s.day.year != year) continue
            val hours = out.getOrPut(YearMonth.from(s.day)) { IntArray(24) }
            var at = s.start
            var left = minOf(s.minutes, HourSpan.DAY)
            while (left > 0) {
                val n = minOf(left, 60 - at % 60)
                hours[at / 60 % 24] += n
                at += n; left -= n
            }
        }
        return out
    }

    /** The day a touch on the lane of [weekday] means: the one of that weekday nearest to [day], in [from]..[to]. */
    fun nearest(day: LocalDate, weekday: java.time.DayOfWeek, from: LocalDate, to: LocalDate): LocalDate? =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.filter { it.dayOfWeek == weekday }.minByOrNull { kotlin.math.abs(it.toEpochDay() - day.toEpochDay()) }
}
