package io.github.zahakj.tandem.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.floor

/** A sitting, or what of it falls on one day: from [start] to [end] in hours of that day. */
class HourTile(val key: String, val day: LocalDate, val start: Float, val end: Float)

/** Each sitting at its hour, for Stats' hours. One that runs past midnight goes on at the top of the next day. */
object StatHours {
    fun tiles(days: Collection<JournalDay>, zone: ZoneId): List<HourTile> = days.sortedBy { it.date }.flatMap { d ->
        d.sessions.filter { it.d > 0 }.flatMap { s ->
            val at = Instant.ofEpochMilli(s.s).atZone(zone).toLocalTime().toSecondOfDay() / 3600f
            val out = ArrayList<HourTile>()
            var from = at
            var left = s.d / 3600f
            var day = d.date
            while (left > 0f) {
                val end = minOf(24f, from + left)
                out += HourTile(s.k, day, from, end)
                left -= end - from
                if (left < 1 / 3600f) break
                from = 0f; day = day.plusDays(1)
            }
            out
        }
    }

    /** The hours to show: every one of [tiles] whole, from and to a third hour, and never fewer than nine. */
    fun axis(tiles: List<HourTile>): IntRange {
        if (tiles.isEmpty()) return 15..24
        var a = floor(tiles.minOf { it.start } / 3f).toInt() * 3
        var b = (ceil(tiles.maxOf { it.end } / 3f).toInt() * 3).coerceAtMost(24)
        while (b - a < 9) if (b < 24) b += 3 else a -= 3
        return a..b
    }
}
