package io.github.zahakj.tandem.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/*
 * What the system bar's buttons say about themselves (ui/SystemBar.kt), worked out from the data alone: plain
 * Kotlin, so the tests can check it on the JVM (BarFactsTest). Every number here is one Tandem really keeps; a button
 * with nothing true to say says nothing.
 */
object BarFacts {
    private fun dateOf(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    /** Seconds played on [today], counted by each session's start day (as Stats' chart counts them). */
    fun daySeconds(sessions: List<PlaySession>, today: LocalDate, zone: ZoneId): Long =
        sessions.sumOf { if (dateOf(it.s, zone) == today) it.d else 0L }

    /** Sessions started on [today]. */
    fun daySessions(sessions: List<PlaySession>, today: LocalDate, zone: ZoneId): List<PlaySession> =
        sessions.filter { dateOf(it.s, zone) == today }

    /** Seconds played on each of the last [days] days; the last entry is [today]. */
    fun lastDays(sessions: List<PlaySession>, today: LocalDate, zone: ZoneId, days: Int = 7): LongArray {
        val out = LongArray(days)
        for (s in sessions) {
            val ago = ChronoUnit.DAYS.between(dateOf(s.s, zone), today)
            if (ago in 0 until days) out[(days - 1 - ago).toInt()] += s.d
        }
        return out
    }

    /** Days in a row with play, ending today (or yesterday: the streak lives on until today is over). As Stats counts it. */
    fun streak(sessions: List<PlaySession>, today: LocalDate, zone: ZoneId): Int {
        val days = sessions.mapTo(HashSet()) { dateOf(it.s, zone) }
        var d = if (today in days) today else today.minusDays(1)
        var n = 0
        while (d in days) { n++; d = d.minusDays(1) }
        return n
    }

    /** How far back "new" reaches for a button never opened from the bar: a week, so nothing old is called new. */
    const val FIRST_LOOK_MS = 7L * 24 * 60 * 60 * 1000

    /**
     * Trophies earned since the trophies were last looked at ([seen], epoch ms; null: never from the bar, so the last
     * [FIRST_LOOK_MS]), newest first. [unlocked] maps a trophy to when it was first earned (TrophyRecord).
     */
    fun newSince(unlocked: Map<String, Long>, seen: Long?, now: Long): List<String> {
        val since = seen ?: (now - FIRST_LOOK_MS)
        return unlocked.entries.filter { it.value > since && it.value <= now + 60_000 }.sortedByDescending { it.value }.map { it.key }
    }

    /** The trophy earned last, if any. */
    fun latest(unlocked: Map<String, Long>): String? = unlocked.maxByOrNull { it.value }?.key
}

/**
 * The icon grid's saved arrangement while the system bar has taken Tandem's own tiles off it. Their slots close up
 * instead of standing empty (GridSlots shows a key that isn't there as a gap); the saved arrangement itself is left
 * alone, so turning the bar off, or a layout without it, finds every tile where it was.
 */
object BarTiles {
    /**
     * An import from another frontend wrote Tandem's own tiles down as put there by hand, so they stayed on the grid
     * while the bar or the dock had them too. Once ([IconGridConfig.own]): the ones in its record ([imported]) that the
     * bar has [taken] go, and their slots close up. A tile in a folder stays there, and so does any other.
     */
    fun withoutTwins(c: IconGridConfig, imported: Collection<String>, taken: Set<String>): IconGridConfig {
        if (c.own >= 1) return c
        val inFolders = c.folders.flatMap { it.items }.toSet()
        val gone = c.added.filter { it in imported && it in taken && it !in inFolders }.toSet()
        return c.copy(own = 1, added = c.added.filter { it !in gone }, order = closeUp(c.order, gone))
    }

    fun closeUp(order: List<String>, gone: Set<String>): List<String> = if (gone.isEmpty()) order else order.filter { it !in gone }
}
