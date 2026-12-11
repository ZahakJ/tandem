package io.github.zahakj.tandem

import io.github.zahakj.tandem.data.BarFacts
import io.github.zahakj.tandem.data.BarTiles
import io.github.zahakj.tandem.data.GridSlots
import io.github.zahakj.tandem.data.PlaySession
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** The system bar's live lines (BarFacts) and the icon grid while the bar has taken Tandem's tiles off it (BarTiles). */
class BarFactsTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private val today: LocalDate = LocalDate.of(2026, 12, 10)
    private fun at(date: LocalDate, hour: Int) = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
    private fun s(date: LocalDate, hour: Int, minutes: Long, key: String = "snes/a.sfc") = PlaySession(key, at(date, hour), minutes * 60)

    @Test
    fun todayCountsOnlySessionsStartedToday() {
        val list = listOf(s(today, 9, 30), s(today, 20, 45), s(today.minusDays(1), 23, 90))
        assertEquals(75 * 60L, BarFacts.daySeconds(list, today, zone))
        assertEquals(2, BarFacts.daySessions(list, today, zone).size)
        assertEquals(0L, BarFacts.daySeconds(emptyList(), today, zone))
    }

    @Test
    fun lastDaysEndsOnToday() {
        val list = listOf(s(today, 9, 10), s(today.minusDays(6), 9, 20), s(today.minusDays(7), 9, 99), s(today.minusDays(2), 9, 5), s(today.minusDays(2), 18, 5))
        assertArrayEquals(longArrayOf(1200, 0, 0, 0, 600, 0, 600), BarFacts.lastDays(list, today, zone))
    }

    @Test
    fun streakRunsToTodayOrYesterday() {
        val days = listOf(0L, 1, 2, 4).map { s(today.minusDays(it), 12, 10) }
        assertEquals(3, BarFacts.streak(days, today, zone))
        // Nothing yet today: yesterday's run still counts until today is over.
        assertEquals(2, BarFacts.streak(listOf(s(today.minusDays(1), 12, 10), s(today.minusDays(2), 12, 10)), today, zone))
        assertEquals(0, BarFacts.streak(listOf(s(today.minusDays(3), 12, 10)), today, zone))
        // Two sessions on one day are one day.
        assertEquals(1, BarFacts.streak(listOf(s(today, 9, 1), s(today, 10, 1)), today, zone))
    }

    @Test
    fun newTrophiesAreSinceLastLook() {
        val now = at(today, 12)
        val unlocked = mapOf("hour" to now - 3_600_000, "week" to now - 60_000, "first-play" to now - 30L * 86_400_000)
        assertEquals(listOf("week", "hour"), BarFacts.newSince(unlocked, null, now))
        assertEquals(listOf("week"), BarFacts.newSince(unlocked, now - 1_800_000, now))
        assertEquals(emptyList<String>(), BarFacts.newSince(unlocked, now, now))
        assertEquals("week", BarFacts.latest(unlocked))
        assertNull(BarFacts.latest(emptyMap()))
    }

    @Test
    fun barTilesCloseUpWithoutTouchingTheRest() {
        val order = listOf("s:snes", "", "tandem:stats", "s:gba", "folder:f1", "tandem:gallery", "", "col:fav")
        val closed = BarTiles.closeUp(order, setOf("tandem:stats", "tandem:gallery"))
        assertEquals(listOf("s:snes", "", "s:gba", "folder:f1", "", "col:fav"), closed)
        // Nothing taken: the saved arrangement as it is.
        assertEquals(order, BarTiles.closeUp(order, emptySet()))
    }

    @Test
    fun gridWithTheBarShowsNoGapsWhereTandemTilesWere() {
        // Saved in three lanes: Stats and Gallery among the systems. The bar takes them; nothing shows where they were.
        val order = listOf("s:snes", "tandem:stats", "s:gba", "s:nds", "tandem:gallery", "s:psp")
        val present = listOf("s:snes", "s:gba", "s:nds", "s:psp")
        val shown = GridSlots.shown(BarTiles.closeUp(order, setOf("tandem:stats", "tandem:gallery")), 3, 3, present)
        assertEquals(present, shown.filter { it.isNotEmpty() })
        assertEquals(present, GridSlots.trim(shown))
        // Without closing up, the old slots would have shown as gaps.
        val gapped = GridSlots.shown(order, 3, 3, present)
        assertEquals(listOf("s:snes", "tandem:stats", "s:gba", "s:nds", "tandem:gallery", "s:psp"), GridSlots.trim(gapped))
    }
}
