package io.github.zahakj.tandem.data

import java.time.Instant
import java.time.ZoneId

/* The hours of a day's play: where its sittings stand on them, and which hours are worth showing. Nothing here draws or reads a store. */

/** A sitting on its day: it began [start] minutes after midnight and was [seconds] long. */
class HourSitting(val key: String, val start: Int, val seconds: Long) {
    val minutes: Int get() = ((seconds + 59) / 60).toInt().coerceAtLeast(1)
}

/** The hours shown: [hours] of them from [from] o'clock, past midnight where the play went on past it. */
data class HourSpan(val from: Int, val hours: Int) {
    /** The hour of the day [n] hours in. */
    fun hour(n: Int): Int = (from + n) % 24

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
            for (s in played) for (h in s.start / 60..(s.start + minOf(s.minutes, DAY) - 1) / 60) used[h % 24] = true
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
    /** The sittings of [day], in the order they began. */
    fun sittings(day: JournalDay?, zone: ZoneId): List<HourSitting> = day?.sessions.orEmpty().filter { it.d > 0 }.map { s ->
        val t = Instant.ofEpochMilli(s.s).atZone(zone)
        HourSitting(s.k, t.hour * 60 + t.minute, s.d)
    }
}
