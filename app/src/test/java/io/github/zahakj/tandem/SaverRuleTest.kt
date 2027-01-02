package io.github.zahakj.tandem

import io.github.zahakj.tandem.SaverRule.Step
import io.github.zahakj.tandem.ui.CoverDrift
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

    /** A game on a second screen that ended while nobody pressed anything held the screensaver off for good. */
    @Test fun anOpenGameHoldsItOffOnlyOnceSeenToBeOpen() {
        fun first(next: Step, held: Boolean = true, now: Long = 10 * min, looked: Long = -1, touched: Long = 5 * min) = SaverRule.looksFirst(next, held, now, looked, touched)
        assertTrue(first(step(idle = 5 * min)))
        assertTrue(first(Step.Dark))
        // Not before its time, nor without a game, nor again and again while the game is open.
        assertFalse(first(step(idle = 4 * min)))
        assertFalse(first(Step.Show, held = false))
        assertFalse(first(Step.Show, looked = 9 * min))
        assertTrue(first(Step.Show, now = 14 * min, looked = 9 * min))
    }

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
        for ((a, b) in day.zipWithNext()) for ((x, y) in a.colors zip b.colors) {
            assertTrue(abs(x.red - y.red) < 0.02f && abs(x.green - y.green) < 0.02f && abs(x.blue - y.blue) < 0.02f)
        }
        assertTrue(SkyAt.at(13f).sun > 0f && SkyAt.at(13f).moon < 0f && SkyAt.at(13f).night == 0f)
        assertTrue(SkyAt.at(1f).sun < 0f && SkyAt.at(1f).moon > 0f && SkyAt.at(1f).night == 1f)
    }

    private val shapes = listOf(1f, 1.4f, 1.4f, 0.7f, 1.5f, 1f, 1.7f)
    private fun drift(w: Float, h: Float, n: Int, start: Long = 0L) = CoverDrift(w, h, List(n) { shapes[it % shapes.size] }, List(n) { "Game $it" }, start)

    /** For twenty minutes, on the top screen, the Duo's kind of size and two small ones: nothing ever passes the clock or Pip, only a far one passes behind a near one, and none leaves the screen. */
    @Test fun theDriftingCoversKeepOffTheClockPipAndEachOther() {
        for ((w, h) in listOf(832f to 468f, 960f to 540f, 640f to 480f, 569f to 427f)) for (n in listOf(1, 5, 9, 48)) {
            val sky = drift(w, h, n)
            var sum = 0; var least = 99; var steps = 0
            for (s in 0 until 20 * 60 * 2) {
                val ms = s * 500L
                val there = sky.shown(ms).filter { it.seen(ms) > 0f }
                assertTrue("a far one over a near one at $ms", there.zipWithNext().all { (a, b) -> a.near <= b.near })
                steps++; sum += there.size; least = minOf(least, there.size)
                for (d in there) {
                    val x = d.x(ms); val y = d.y(ms); val at = "$w x $h, ${d.id} of $n at $ms"
                    fun off(ox: Float, oy: Float, rx: Float, ry: Float) = abs(x - ox) > d.roomX + rx || abs(y - oy) > d.roomY + ry
                    assertTrue("off the screen $at", abs(x) + d.roomX * (1 - CoverDrift.OVER) <= w / 2 && abs(y) + d.roomY * (1 - CoverDrift.OVER) <= h / 2)
                    assertTrue("clock $at", off(sky.clockX(ms), sky.clockY(ms), sky.clockW / 2, sky.clockH / 2))
                    if (sky.pipSeen(ms) > 0f) assertTrue("Pip $at", off(sky.pipX(ms), sky.pipY(ms), sky.pip * 0.55f, sky.pip * 0.55f))
                    for (o in there) if (o !== d && abs(o.near - d.near) < CoverDrift.DEPTH) assertTrue("${o.id} and $at", off(o.x(ms), o.y(ms), o.roomX, o.roomY))
                    // Nor do they pile up: the plan looks at every second, the test at every half.
                    for (o in there) if (o !== d) assertTrue("${o.id} hides too much of $at", sky.hidden(d, o, ms) <= CoverDrift.HIDDEN + 0.05f)
                }
            }
            println("drifting covers, $n games on $w x $h: ${sum / steps.toFloat()} there, $least at least")
            if (n == 48) assertTrue("only ${sum / steps.toFloat()} there, $least at least", sum >= steps * 6.5f && least >= 3)
        }
    }

    /** They come and go one after another, each game's turn before the first comes again, never the same one twice at a time. */
    @Test fun aGameThatIsGoneMakesRoomForAnother() {
        val sky = drift(832f, 468f, 48)
        val seen = LinkedHashMap<Int, io.github.zahakj.tandem.ui.Drifting>()
        var before = emptyMap<Int, Triple<Float, Float, Float>>()
        for (s in 0 until 20 * 60 * 20) {
            val ms = s * 50L
            val there = sky.shown(ms)
            assertEquals(there.size, there.map { it.game }.toSet().size)
            for (d in there) seen[d.id] = d
            val now = there.associate { it.id to Triple(it.x(ms), it.y(ms), it.seen(ms)) }
            // No jump: a new one begins unseen, one that is gone had faded, and none moves a dp in a step.
            if (s > 0) for (id in now.keys + before.keys) {
                val a = before[id]; val b = now[id]
                if (a == null || b == null) assertTrue("$id jumps at $ms", (a ?: b)!!.third < 0.001f)
                else assertTrue("$id jumps at $ms", hypot(a.first - b.first, a.second - b.second) < 0.6f && abs(a.third - b.third) < 0.05f)
            }
            before = now
        }
        val all = seen.values.sortedBy { it.from }
        assertTrue(all.zipWithNext().all { (a, b) -> b.from - a.from >= CoverDrift.APART })
        assertTrue("${all.size} came", all.size > 100)
        assertEquals(48, all.map { it.game }.toSet().size)
        for ((a, b) in all.zipWithNext()) assertNotEquals(a.game, b.game)
        // The nearer, the larger.
        for ((a, b) in all.sortedBy { it.near }.zipWithNext()) assertTrue(a.side <= b.side)
        assertTrue(all.maxOf { it.side } > 2 * all.minOf { it.side })
    }

    /** Of a game there for two systems only one is there at a time, and a library of one or none is no trouble. */
    @Test fun neverTwoOfTheSameGame() {
        val twice = CoverDrift(832f, 468f, List(12) { 1f }, List(12) { "Game ${it / 2}" })
        for (s in 0 until 1200) { val l = twice.shown(s * 500L).filter { it.from <= s * 500L }; assertEquals(l.size, l.map { it.game / 2 }.toSet().size) }
        assertTrue(drift(832f, 468f, 0).shown(5_000).isEmpty())
        val one = drift(832f, 468f, 1)
        assertTrue((0 until 1200).all { one.shown(it * 500L).count { d -> d.from <= it * 500L } <= 1 })
    }

    /** For OLED screens: over an hour nothing that is always there keeps a pixel lit for long, and none of it is seen to move. */
    @Test fun nothingBrightStaysInOnePlaceForAnHour() {
        val sky = CoverDrift(832f, 468f)
        // How thick its lines are (the moon: how wide it is), and where its middle is. The moon at ten in the evening, going its way.
        val way = { ms: Long -> (4f + ms / 3_600_000f) / 13f }
        val things = listOf<Triple<String, Float, (Long) -> Pair<Float, Float>>>(
            Triple("the covers' clock", 6f) { sky.clockX(it) to sky.clockY(it) },
            Triple("the covers' Pip", 5f) { sky.pipX(it) to sky.pipY(it) },
            Triple("the lake's clock", 4f) { SaverCare.lakeClockX(it) to SaverCare.lakeClockY(it) },
            Triple("the lake's moon", 42f) { 832 * SaverCare.lightX(way(it), it) to 421 * SaverCare.lightY(way(it), it) },
            Triple("the wall's gaps", 12f) { SaverCare.wallX(it) to 0f },
        )
        val step = 2_000L; val steps = 1_800
        for (k in 1L..19L) assertTrue("Pip is seen changing corners", sky.pipSeen(k * CoverDrift.PIP_STAY) == 0f && sky.pipSeen(k * CoverDrift.PIP_STAY - 1) < 0.01f)
        for ((name, thick, at) in things) {
            val p = List(steps) { at(it * step) }
            var stay = 0; var lit = 0
            for (i in 0 until steps step 10) {
                fun near(k: Int) = hypot(p[k].first - p[i].first, p[k].second - p[i].second) < thick / 2
                var n = i; while (n + 1 < steps && near(n + 1)) n++
                stay = maxOf(stay, n - i); lit = maxOf(lit, (0 until steps).count(::near))
            }
            // Pip changes corners out of sight; that is no movement.
            val fastest = (1 until steps).filter { name != "the covers' Pip" || it * step % CoverDrift.PIP_STAY != 0L }.maxOf { hypot(p[it].first - p[it - 1].first, p[it].second - p[it - 1].second) } / (step / 1000f)
            println("$name: rests ${stay * step / 1000} s at most, over one place ${lit * 100 / steps} % of the hour, $fastest dp a second")
            assertTrue("$name rests ${stay * step / 1000} s", stay * step <= 5 * min)
            assertTrue("$name is over one place $lit of $steps", lit <= steps / 2)
            assertTrue("$name moves $fastest dp a second", fastest < 1f)
        }
    }
}
