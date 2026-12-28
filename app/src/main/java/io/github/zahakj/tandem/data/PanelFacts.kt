package io.github.zahakj.tandem.data

import java.time.LocalDate
import java.time.ZoneId

/*
 * What the bottom screen's tool panels (ui/ToolPanels.kt) draw, worked out from the data alone: plain Kotlin, so
 * PanelFactsTest checks it on the JVM. Like BarFacts, every number is one Tandem really keeps; with nothing true to
 * say a function says null or nothing.
 */
object PanelFacts {
    /**
     * When on [day] there was play, as spans of the day from 0 (midnight) to 1 (the next midnight), in order, with
     * spans that touch or overlap merged. A session running past midnight is cut at the day's edge; one too short to
     * see is widened to [minSpan] so it still shows as a mark.
     */
    fun daySpans(sessions: List<PlaySession>, day: LocalDate, zone: ZoneId, minSpan: Float = 0.006f): List<ClosedFloatingPointRange<Float>> {
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val len = (end - start).toFloat()
        val raw = sessions.mapNotNull { s ->
            val a = maxOf(s.s, start)
            val b = minOf(s.end, end)
            if (b < a || s.s >= end || s.end <= start) return@mapNotNull null
            var from = (a - start) / len
            var to = (b - start) / len
            if (to - from < minSpan) {
                val mid = (from + to) / 2f
                from = (mid - minSpan / 2f).coerceAtLeast(0f)
                to = (from + minSpan).coerceAtMost(1f)
            }
            from to to
        }.sortedBy { it.first }
        val out = ArrayList<ClosedFloatingPointRange<Float>>()
        for ((a, b) in raw) {
            val last = out.lastOrNull()
            if (last != null && a <= last.endInclusive) out[out.size - 1] = last.start..maxOf(last.endInclusive, b)
            else out += a..b
        }
        return out
    }

    /** Earned of all as 0..1 for a ring, never past full (an old record can hold a trophy since retired). */
    fun share(done: Int, total: Int): Float = if (total <= 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)

    /** How many of a list are done, from each entry's state: (done, all). */
    fun progress(done: List<Boolean>): Pair<Int, Int> = done.count { it } to done.size
}
