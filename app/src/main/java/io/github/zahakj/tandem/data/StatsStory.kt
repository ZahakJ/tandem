package io.github.zahakj.tandem.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/* What Stats counts in: weeks, months and years, the parts of a day, and where its hills stand. */

enum class StatSpan { Week, Month, Year }

/** Part of a day, by the hour a sitting began: 5 to 11, 12 to 17, 18 to 22, and the night. */
enum class Daypart {
    Morning, Afternoon, Evening, Night;

    companion object {
        fun of(hour: Int): Daypart = when (hour) { in 5..11 -> Morning; in 12..17 -> Afternoon; in 18..22 -> Evening; else -> Night }
    }
}

object StatsStories {
    /** How many hills stand on the picture; the rest are listed. */
    const val NAMED = 6
    /** Fewer sittings than this say nothing of when you play. */
    const val DAYPART_MIN = 3

    fun dayOf(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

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
