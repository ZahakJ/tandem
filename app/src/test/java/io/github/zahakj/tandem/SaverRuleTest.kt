package io.github.zahakj.tandem

import io.github.zahakj.tandem.SaverRule.Step
import io.github.zahakj.tandem.ui.CoverRing
import io.github.zahakj.tandem.ui.Saver
import io.github.zahakj.tandem.ui.SaverCare
import io.github.zahakj.tandem.ui.SettingsSearch
import io.github.zahakj.tandem.ui.SkyAt
import io.github.zahakj.tandem.ui.somethingIsTyped
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

class SaverRuleTest {
    private val min = 60_000L
    private fun step(after: Int = 5, run: Int = 10, saver: String = "covers", idle: Long = 0, shown: Long? = null, asked: Boolean = false, low: Boolean = false) =
        SaverRule.step(after, run, saver, idle, shown, asked, low)

    /** The screen used to go off at the device's own minute, long before the screensaver's time. */
    @Test fun theScreenStaysOnUntilItsTimeAndNoLongerThanItRuns() {
        assertEquals(Step.Hold, step(idle = 1 * min))
        assertEquals(Step.Hold, step(idle = 5 * min - 1))
        assertEquals(Step.Show, step(idle = 5 * min))
        assertEquals(Step.Show, step(idle = 14 * min, shown = 9 * min))
        assertEquals(Step.Dark, step(idle = 15 * min, shown = 10 * min))
        assertTrue(SaverRule.holds(Step.Hold)); assertTrue(SaverRule.holds(Step.Show))
        assertFalse(SaverRule.holds(Step.Dark)); assertFalse(SaverRule.holds(Step.Leave))
    }

    @Test fun switchedOffNothingChanges() {
        assertEquals(Step.Leave, step(after = 0, idle = 0))
        assertEquals(Step.Leave, step(after = 0, idle = 600 * min))
        // Started by hand it still plays, and still ends.
        assertEquals(Step.Show, step(after = 0, idle = 0, shown = 0))
        assertEquals(Step.Dark, step(after = 0, idle = 0, shown = 10 * min))
    }

    @Test fun neverOverAQuestionNorWithAnAppOnTheOtherScreen() {
        assertEquals(Step.Leave, step(idle = 1 * min, asked = true))
        assertEquals(Step.Leave, step(idle = 60 * min, asked = true))
    }

    /** With 30 minutes to wait, a nearly empty battery used to light the screen for 29 of them. */
    @Test fun aLowBatteryLeavesTheScreenToTheDeviceUntilTheTime() {
        assertEquals(Step.Leave, step(after = 30, idle = 0, low = true))
        assertEquals(Step.Leave, step(after = 30, idle = 30 * min - 1, low = true))
        assertEquals(Step.Leave, step(saver = SaverRule.DARK, idle = 1 * min, low = true))
        assertEquals(Step.Dark, step(after = 30, idle = 30 * min, low = true))
        assertEquals(Step.Hold, step(after = 30, idle = 1 * min))
    }

    @Test fun aSearchLeftOpenCountsAsTyping() {
        assertFalse(somethingIsTyped())
        SettingsSearch.show()
        try { assertTrue(somethingIsTyped()) } finally { SettingsSearch.close() }
        assertFalse(somethingIsTyped())
    }

    @Test fun darkInPlaceOfAPicture() {
        assertEquals(Step.Hold, step(saver = SaverRule.DARK, idle = 4 * min))
        assertEquals(Step.Dark, step(saver = SaverRule.DARK, idle = 5 * min))
        assertEquals(Step.Dark, step(idle = 5 * min, low = true))
        assertEquals(Step.Dark, step(idle = 7 * min, shown = 2 * min, low = true))
        assertTrue(SaverRule.low(15, false)); assertFalse(SaverRule.low(16, false)); assertFalse(SaverRule.low(5, true)); assertFalse(SaverRule.low(-1, false))
    }

    @Test fun aShuffleShowsAnotherOneAndOnlyWhatTheLibraryCanFill() {
        val r = Random(3)
        repeat(50) { assertNotEquals(Saver.Lake, Saver.toShow(Saver.SHUFFLE, 40, 40, Saver.Lake, r)) }
        repeat(50) { assertTrue(Saver.toShow(Saver.SHUFFLE, 0, 0, null, r) in setOf(Saver.Lake, Saver.Clock)) }
        assertEquals(Saver.Lake, Saver.toShow("art", 40, 0, null, r))
        assertEquals(Saver.Lake, Saver.toShow("wall", 5, 5, null, r))
        assertEquals(Saver.Wall, Saver.toShow("wall", 6, 0, null, r))
        assertEquals(Saver.Covers, Saver.toShow("one from a later version", 9, 0, null, r))
    }

    @Test fun theSceneOnlyGetsDarkerAndNeverBlack() {
        val v = (0L..40 * min step 10_000L).map(SaverCare::veil)
        assertEquals(0f, v.first())
        assertTrue(v.zipWithNext().all { (a, b) -> b >= a && b - a < 0.05f })
        assertEquals(0.5f, v.last())
    }

    @Test fun theSkyHasNoSeamsAndTheSunOnlyByDay() {
        val day = (0 until 24 * 60).map { SkyAt.at(it / 60f) } + SkyAt.at(23.999f) + SkyAt.at(0f)
        for ((a, b) in day.zipWithNext()) for ((x, y) in listOf(a.top to b.top, a.middle to b.middle, a.low to b.low)) {
            assertTrue(abs(x.red - y.red) < 0.02f && abs(x.green - y.green) < 0.02f && abs(x.blue - y.blue) < 0.02f)
        }
        assertTrue(SkyAt.at(13f).sun > 0f && SkyAt.at(13f).moon < 0f && SkyAt.at(13f).night == 0f)
        assertTrue(SkyAt.at(1f).sun < 0f && SkyAt.at(1f).moon > 0f && SkyAt.at(1f).night == 1f)
    }

    /** Drifting covers used to pass behind the clock and lie on each other. On the top screen, the Duo's kind of size and a small one. */
    @Test fun theDriftingCoversKeepOffTheClockPipAndEachOther() {
        for ((w, h) in listOf(832f to 468f, 960f to 540f, 640f to 480f, 569f to 427f)) for (n in listOf(1, 5, 9)) for (s in 0 until 240) {
            val ring = CoverRing(w, h)
            val at = (0 until n).map { ring.at(it, n, s / 240f) }
            val r = (0 until n).map { ring.reach(it) }
            for (i in 0 until n) {
                val (x, y) = at[i]
                // Ring and clock keep different time, so in the end they meet in every way: the ring's place at each of the clock's.
                for (m in 0 until 60) { val ms = m * 47_000L
                val dx = (abs(x - ring.clockX(ms)) - ring.clockW / 2).coerceAtLeast(0f); val dy = (abs(y - ring.clockY(ms)) - ring.clockH / 2).coerceAtLeast(0f)
                assertTrue("clock $w x $h, cover $i of $n at $s", hypot(dx, dy) > r[i])
                assertTrue("Pip $w x $h, cover $i of $n at $s", hypot(x - ring.pipX(ms), y - ring.pipY(ms)) > r[i] + ring.pip * 0.6f) }
                for (k in 0 until i) assertTrue("covers $i and $k of $n in $w x $h at $s", hypot(x - at[k].first, y - at[k].second) > r[i] + r[k])
            }
        }
    }

    /** For OLED screens: over an hour nothing that is always there keeps a pixel lit for long, and none of it is seen to move. */
    @Test fun nothingBrightStaysInOnePlaceForAnHour() {
        val ring = CoverRing(832f, 468f)
        // How thick its lines are (the moon: how wide it is), and where its middle is. The moon at ten in the evening, going its way.
        val way = { ms: Long -> (4f + ms / 3_600_000f) / 13f }
        val things = listOf<Triple<String, Float, (Long) -> Pair<Float, Float>>>(
            Triple("the covers' clock", 6f) { ring.clockX(it) to ring.clockY(it) },
            Triple("the covers' Pip", 5f) { ring.pipX(it) to ring.pipY(it) },
            Triple("the lake's clock", 4f) { SaverCare.lakeClockX(it) to SaverCare.lakeClockY(it) },
            Triple("the lake's moon", 42f) { 832 * SaverCare.lightX(way(it), it) to 421 * SaverCare.lightY(way(it), it) },
            Triple("the wall's gaps", 12f) { SaverCare.wallX(it) to 0f },
        )
        val step = 2_000L; val steps = 1_800
        for (k in 1L..19L) assertTrue("Pip is seen changing corners", ring.pipSeen(k * CoverRing.PIP_STAY) == 0f && ring.pipSeen(k * CoverRing.PIP_STAY - 1) < 0.01f)
        for ((name, thick, at) in things) {
            val p = List(steps) { at(it * step) }
            var stay = 0; var lit = 0
            for (i in 0 until steps step 10) {
                fun near(k: Int) = hypot(p[k].first - p[i].first, p[k].second - p[i].second) < thick / 2
                var n = i; while (n + 1 < steps && near(n + 1)) n++
                stay = maxOf(stay, n - i); lit = maxOf(lit, (0 until steps).count(::near))
            }
            // Pip changes corners out of sight; that is no movement.
            val fastest = (1 until steps).filter { name != "the covers' Pip" || it * step % CoverRing.PIP_STAY != 0L }.maxOf { hypot(p[it].first - p[it - 1].first, p[it].second - p[it - 1].second) } / (step / 1000f)
            println("$name: rests ${stay * step / 1000} s at most, over one place ${lit * 100 / steps} % of the hour, $fastest dp a second")
            assertTrue("$name rests ${stay * step / 1000} s", stay * step <= 5 * min)
            assertTrue("$name is over one place $lit of $steps", lit <= steps / 2)
            assertTrue("$name moves $fastest dp a second", fastest < 1f)
        }
    }
}
