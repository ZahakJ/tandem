package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Journal's week as one strip (JournalWeek.kt): nothing leaves it, nothing is too narrow to touch, more time is never less wide. */
class WeekStripTest {
    private fun of(vararg days: List<Pair<String, Long>>, width: Float = 860f) = WeekStripPlan.of(days.toList(), width, gap = 11f, between = 3f, rest = 38f, leastDay = 66f, leastSitting = 9f)
    private fun played(minutes: Int, key: String = "a") = listOf(key to minutes * 60L)

    private fun whole(p: WeekStripPlan, width: Float) {
        assertEquals("it fills the strip", width, p.days.last().let { it.x + it.width }, 0.5f)
        for ((a, b) in p.days.zipWithNext()) assertEquals(a.x + a.width + 11f, b.x, 0.01f)
        for (d in p.days) {
            if (d.sittings.isEmpty()) continue
            assertEquals(d.width, d.sittings.last().let { it.x + it.width }, 0.05f)
            for ((a, b) in d.sittings.zipWithNext()) assertEquals(a.x + a.width + 3f, b.x, 0.05f)
        }
    }

    @Test fun aLongerDayIsWiderAndADayOffIsNarrow() {
        val p = of(played(60), emptyList(), played(180), played(2), emptyList(), played(90), emptyList())
        whole(p, 860f)
        assertEquals(listOf(38f, 38f, 38f), listOf(1, 4, 6).map { p.days[it].width })
        assertTrue(p.days[2].width > p.days[5].width && p.days[5].width > p.days[0].width && p.days[0].width > p.days[3].width)
        assertEquals("two minutes can still be touched", 66f, p.days[3].width, 0.01f)
    }

    @Test fun sittingsStandInOrderAsWideAsTheyWereLong() {
        val d = WeekStripPlan.of(List(7) { i -> if (i == 0) listOf("a" to 3600L, "a" to 1800L, "b" to 5400L, "a" to 600L) else emptyList() }, 860f, 11f, 3f, 38f, 66f, 9f).days[0]
        assertEquals("two of one game after each other are one", listOf("a", "b", "a"), d.sittings.map { it.key })
        assertEquals(d.sittings[0].width, d.sittings[1].width, 0.01f)
        assertTrue(d.sittings[2].width >= 9f)
    }

    @Test fun whateverTheWeekItFits() {
        for (width in listOf(860f, 390f, 300f)) for (n in 0..40) {
            val days = List(7) { d -> if ((n + d) % 4 == 0) emptyList() else List(1 + (n * d) % 24) { i -> "g${(i * 7 + d) % 9}" to 60L * (1 + (i * 37 + n * 11) % 170) } }
            val p = WeekStripPlan.of(days, width, 11f, 3f, 22f, 34f, 9f)
            whole(p, width)
            assertTrue(p.days.all { it.width >= 21.9f && it.sittings.all { s -> s.width >= 8.9f || it.sittings.size == 1 } })
        }
    }

    @Test fun aWeekWithoutPlayIsSevenAlike() {
        val p = of(*Array(7) { emptyList<Pair<String, Long>>() })
        whole(p, 860f)
        assertEquals(1, p.days.map { it.width }.distinct().size)
    }
}
