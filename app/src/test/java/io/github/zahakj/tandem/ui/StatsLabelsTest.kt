package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate

/** The heights of the hills, the way from one view to the next, and the colors. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StatsLabelsTest {
    @Test fun twiceTheTimeIsTwiceTheHeight() {
        val h = HillSpots.of(listOf(400L, 200L, 100L, 0L))
        assertEquals(listOf(1f, 0.5f, 0.25f, 0f), h.map { it.high })
    }

    @Test fun aWeekOverNewYearNamesItsYearOnceAtMost() {
        fun week(back: Int, today: LocalDate) = StatsText.dates(StatTimes.back(StatSpan.Week, back, today, DayOfWeek.SUNDAY), today)
        assertEquals("Dec 27 to Jan 2", week(0, LocalDate.of(2026, 12, 27)))
        assertEquals("Dec 27 to Jan 2", week(1, LocalDate.of(2027, 1, 5)))
        assertEquals("Dec 27 to Jan 2, 2027", week(53, LocalDate.of(2028, 1, 5)))
    }

    @Test fun everyHillStandsOnThePicture() {
        for (n in 1..8) {
            val h = HillSpots.of(List(n) { 10L - it }); val half = HillSpots.half(n)
            assertTrue("$n", h.all { it.middle - half >= -1e-4f && it.middle + half <= 1.0001f })
            assertEquals(n, h.map { Math.round(it.middle * 1000) }.distinct().size)
        }
    }

    /** The words of hills on their way out go with them, and come back from where they were when the turn is turned round. */
    @Test fun wordsLeaveWithTheirHills() {
        fun set(vararg l: Pair<String, Long>) = HillSet(l.map { (k, a) -> Hill(k, k, a, "", "") })
        val week = set("a" to 5L, "b" to 3L); val month = set("a" to 9L, "c" to 4L)
        val t = HillTurn()
        t.to(week, still = false); t.t = 1f; t.rest()
        assertEquals(1f, t.said(), 0f)
        t.to(month, still = false)
        assertEquals("the week's words are still there", 1f - 0.04f / 0.3f, t.said(t.out.single()), 1e-4f)
        assertEquals(0f, t.said(), 0f)
        t.t = 0.15f
        val was = t.said(t.out.single()); val high = t.out.single().from * (1f - t.along())
        assertEquals(0.5f, was, 1e-4f)
        // Turned round: the same words, from as far as they had gone, and the month's never came.
        t.to(set("a" to 5L, "b" to 3L), still = false); t.t = 0f
        assertEquals(was, t.said(), 1e-4f); assertEquals(high, t.high(), 1e-4f)
        assertEquals(0f, t.said(t.out.single()), 0f)
        // Never two sets of words at once.
        t.t = 1f; t.rest(); t.to(month, still = false)
        for (i in 0..100) { t.t = i / 100f; assertTrue("at $i", t.said() == 0f || t.said(t.out.single()) == 0f) }
    }

    @Test fun noTwoGamesAreNearlyOneColor() {
        val same = List(5) { Color(0xFF3A8F6A) }
        val near = listOf(Color(0xFF7CC4FF), Color(0xFF80C0FA), Color(0xFF78CCFF), Color(0xFF88BFFF), null)
        for (l in listOf(same, near, List<Color?>(6) { null }, List(6) { Color(0xFF000000) }, List(6) { Color.White }, List(9) { Color(0xFF3A8F6A) }, List(9) { null })) {
            val c = StatsInks.of(l) { StatsInks.shape(it) }
            for (i in c.indices) for (j in i + 1 until c.size) assertTrue("$i $j: ${StatsInks.distance(c[i], c[j])} of $l", StatsInks.distance(c[i], c[j]) >= 0.07f)
        }
        assertEquals("the first keeps its cover's own", Color(0xFF7CC4FF), StatsInks.of(near)[0])
    }

    @Test fun onPaperAGameStillLooksLikeItsCover() {
        val paper = Color(0xFFE8DCC8); val ink = Color(0xFF2A211A)
        val fit = { c: Color -> Contrast.readable(c, paper, ink, Contrast.LARGE) }
        fun hue(c: Color) = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }[0]
        val teal = Color(0xFF3CC8AA); val green = Color(0xFF3CC878); val leaf = Color(0xFF7AC83C); val sky = Color(0xFF3C8CC8); val sea = Color(0xFF3C6EC8)
        for (l in listOf(listOf(teal, green), listOf(leaf, teal, sky, sea, green), listOf(leaf, sky, teal, sea, green))) {
            val c = StatsInks.of(l, light = true, fit)
            for (i in c.indices) {
                val by = kotlin.math.abs(hue(c[i]) - hue(l[i])).let { minOf(it, 360f - it) }
                assertTrue("$i of $l turned by $by", by <= 14f)
                for (j in i + 1 until c.size) assertTrue("$i $j: ${StatsInks.distance(c[i], c[j])} of $l", StatsInks.distance(c[i], c[j]) >= 0.07f)
            }
        }
    }
}
