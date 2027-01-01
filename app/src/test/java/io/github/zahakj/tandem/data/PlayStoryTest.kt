package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

class PlayStoryTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 12, 27)
    private fun sat(day: LocalDate, minutes: Long, hour: Int = 20) = PlaySession("g", day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(), minutes * 60)
    private fun story(list: List<PlaySession>, seconds: Long = list.sumOf { it.d }, times: Int = list.size) = PlayStory.of(list, seconds, times, today, zone)

    @Test fun theFacts() {
        val s = story(listOf(sat(today, 30), sat(today, 60, 9), sat(today.minusDays(1), 90), sat(today.minusDays(9), 20), sat(today.minusDays(10), 20), sat(today.minusDays(11), 20)))
        assertEquals(240 * 60L, s.seconds)
        assertEquals(6, s.times)
        assertEquals(40 * 60L, s.average)
        assertEquals(90 * 60L, s.longest)
        assertEquals(3, s.bestRun)
        assertEquals(2, s.run)
        assertEquals(today.minusDays(11), s.since)
        assertEquals(today, s.last)
        assertEquals(90 * 60L, s.days[today])
    }

    @Test fun aRunEndsWhenADayIsMissed() {
        assertEquals(1, story(listOf(sat(today.minusDays(1), 30))).run)
        assertEquals(0, story(listOf(sat(today.minusDays(2), 30))).run)
    }

    @Test fun timeFromElsewhereCountsButClaimsNoFirstDay() {
        val s = story(listOf(sat(today, 60)), seconds = 10 * 3600L, times = 12)
        assertEquals(10 * 3600L, s.seconds)
        assertEquals(12, s.times)
        assertEquals(9 * 3600L, s.untold)
        assertEquals(3600L, s.average)
        assertNull(s.since)
        assertFalse(s.once)
        // One day of it is known: level land, and a rise with its light.
        val land = PlayLand(s)
        assertTrue(land.height(0f) < 0.4f)
        assertTrue(land.height(land.at(land.lights.single())) > land.height(0f) + 0.2f)
        val two = story(listOf(sat(today.minusDays(9), 30), sat(today, 30)), seconds = 10 * 3600L, times = 12)
        assertEquals("it lies under all of it from the start", 0.9f, PlayLand(two).height(0f), 0.001f)
    }

    @Test fun neverPlayedIsFlat() {
        val s = story(emptyList())
        assertNull(s.first)
        assertEquals(0, s.span)
        assertTrue(s.lights().isEmpty())
        for (i in 0..10) assertEquals(0f, PlayLand(s).height(i / 10f), 0f)
    }

    @Test fun playedOnceIsAHillHigherTheLongerItWas() {
        val short = story(listOf(sat(today.minusDays(24), 42)))
        val long = story(listOf(sat(today.minusDays(24), 724)))
        assertTrue(short.once)
        val at = PlayLand(short).run { at(lights.single()) }
        assertTrue(PlayLand(short).height(at) > PlayLand(short).height(0f) + 0.2f)
        assertTrue(PlayLand(long).height(at) > PlayLand(short).height(at) + 0.3f)
        assertTrue(PlayLand(long).height(at) <= 1f)
    }

    @Test fun theLandOnlyRises() {
        for (list in listOf(week(), years())) {
            val land = PlayLand(story(list))
            assertEquals(0f, land.height(0f), 0.001f)
            assertEquals(1f, land.height(1f), 0.001f)
            for (i in 1..200) assertTrue("falls at $i", land.height(i / 200f) >= land.height((i - 1) / 200f) - 0.0001f)
        }
    }

    @Test fun sixYearsAreAFewLightsAndLoseNothing() {
        val s = story(years())
        val lights = s.lights()
        assertTrue("${lights.size} lights", lights.size in 10..38)
        assertEquals(s.seconds, lights.sumOf { it.seconds })
        assertTrue(lights.zipWithNext().all { (a, b) -> a.day < b.day })
        assertEquals(7, story(week()).lights().size)
    }

    @Test fun aGameLeftLongAgoKeepsItsLand() {
        val s = story(listOf(sat(today.minusDays(1040), 60), sat(today.minusDays(1000), 60)))
        assertEquals(40 + 20, s.span)
        assertEquals(today, story(listOf(sat(today.minusDays(40), 60), sat(today.minusDays(5), 60))).until)
    }

    @Test fun theWeeksEndWithThisOneAndSayNothingOfDaysToCome() {
        // The 27th is a Sunday: the last day of a week from Monday, the first of one from Sunday.
        val s = story(listOf(sat(today, 60)))
        val monday = s.weeks(today, DayOfWeek.MONDAY)
        assertEquals(12, monday.size)
        assertEquals(3600L, monday.last()[6])
        val sunday = s.weeks(today, DayOfWeek.SUNDAY).last()
        assertEquals(3600L, sunday[0])
        assertTrue(sunday.drop(1).all { it == null })
    }

    @Test fun marksAreFewAndKeepApart() {
        val marks = List(48) { PlayMark("t$it", false, it * 45f) } + List(60) { PlayMark("p$it", true, it * 36f) }
        val half = { m: PlayMark -> if (m.picture) 52f else 14f }
        val got = PlayMarks.choose(marks, 960f, 30f, 18f, half, { it.day / 2200f * 960f }) { m, x -> !m.picture || x < 830f }
        assertEquals(PlayMarks.PICTURES, got.count { it.mark.picture })
        assertEquals(PlayMarks.TROPHIES, got.count { !it.mark.picture })
        for ((a, b) in got.zipWithNext()) assertTrue("$a too near $b", abs(a.x - b.x) >= half(a.mark) + half(b.mark) + 30f)
        for (p in got) assertTrue(p.x - half(p.mark) >= 18f && p.x + half(p.mark) <= 942f)
        assertTrue("the newest trophy is there", got.any { it.mark.id == "t47" })
    }

    private fun week() = List(7) { sat(today.minusDays(6L - it), 30L + it * 10) }
    private fun years() = (0L until 2210L).filter { it % 3 == 0L || it % 400 < 90 }.map { sat(today.minusDays(it), 20 + it % 97) }
}
