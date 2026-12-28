package io.github.zahakj.tandem.ui.setup

import androidx.compose.ui.geometry.Rect
import io.github.zahakj.tandem.ui.setup.Setup.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the first setup asks, and where things stand and move in it (ui/setup). */
class SetupTest {
    private fun steps(files: Boolean = true, folder: Boolean = true, access: Boolean = true, panel: Boolean = true, home: Boolean = false, answered: Set<Step> = emptySet(), cocoon: Boolean = false) =
        Setup.stepsFor(files, folder, access, panel, home, answered, cocoon)

    @Test fun withoutTheGamesOnlyWhatNeedsNoneIsAsked() = assertEquals(listOf(Step.Files, Step.Resume, Step.Panel, Step.HomeScreen), steps(files = false, folder = false))
    @Test fun theFolderFollowsTheAccess() = assertEquals(listOf(Step.Folder, Step.Home, Step.Covers, Step.Emulators, Step.Resume, Step.Panel, Step.HomeScreen), steps(folder = false))
    @Test fun nothingIsAskedThatTheHandheldLacks() = assertEquals(listOf(Step.Home, Step.Covers, Step.Emulators), steps(access = false, panel = false, home = true))
    @Test fun cocoonOnlyWhereItIsFound() = assertEquals(listOf(Step.Cocoon, Step.Home), steps(cocoon = true).take(2))
    @Test fun anAnsweredStepCanBeGoneBackTo() = assertTrue(Step.HomeScreen in steps(home = true, answered = setOf(Step.HomeScreen)))
    @Test fun aStepIsFoundByItsNameAgain() { for (s in Step.entries) assertEquals(s, Setup.stepOf(s.name)); assertEquals(null, Setup.stepOf("Gone")) }

    /** Only a question that shows something over it leaves room for it on a small screen. */
    @Test fun aSmallScreenGivesItsRoomToTheQuestion() {
        val over = setOf(Step.Files, Step.Folder, Step.Home)
        for (s in Step.entries) assertEquals(s.name, s in over, SetupSplit.bandOf(s) > 0f)
    }

    /** The covers develop as one reads, and the one in front is not greyed with those behind it. */
    @Test fun coversComeInReadingOrder() {
        val front = Rect(200f, 100f, 320f, 280f); val left = Rect(120f, 110f, 220f, 260f); val right = Rect(300f, 110f, 400f, 260f)
        val seen = HomeTravel.inOrder(listOf(right, front, left, Rect(0f, 0f, 10f, 10f)), rtl = false)
        assertEquals(listOf(left, front, right), seen.map { it.rect })
        assertEquals(listOf(listOf(front), emptyList<Rect>(), listOf(front)), seen.map { it.before })
        assertEquals(listOf(right, front, left), HomeTravel.inOrder(listOf(left, front, right), rtl = true).map { it.rect })
    }

    /** Covers fanned over each other go together: one alone on its way left a hole among them. */
    @Test fun aFanOfCoversTravelsAsOne() {
        fun r(x: Float, w: Float) = Rect(x, 100f, x + w, 300f)
        val on = HomeTravel.apart(listOf(Triple("g:a", r(0f, 120f), true), Triple("g:a", r(400f, 160f), true), Triple("g:b", r(320f, 140f), true), Triple("s:x", r(900f, 100f), false)))
        assertEquals(mapOf("g:a" to (r(0f, 120f) to true), "s:x" to (r(900f, 100f) to false)), on)
        // A folder with small covers in it travels, they go with it.
        assertEquals(setOf("f:1"), HomeTravel.apart(listOf(Triple("f:1", r(0f, 300f), false), Triple("g:a", Rect(20f, 120f, 80f, 200f), true))).keys)
    }

    @Test fun theShelfHoldsEveryNumber() {
        for ((w, h) in listOf(1920f to 840f, 1036f to 840f, 614f to 760f, 640f to 90f)) for (awake in listOf(0, 1, 4, 11, 30, 36)) for (asleep in listOf(0, 4, 11)) {
            if (awake + asleep == 0) continue
            val s = ShelfPlan.of(awake, asleep, w, h)
            val what = "$awake and $asleep on $w x $h"
            assertEquals(what, awake + asleep, s.size)
            for (a in s) assertTrue("$what: $a", a.size > 8f && a.x - a.size / 2 >= -1f && a.x + a.size / 2 <= w + 1f && a.y - a.size / 2 >= -h * 0.03f && a.y + a.size / 2 <= h * 1.01f)
            for (i in s.indices) for (j in i + 1 until s.size) assertTrue("$what: $i over $j", kotlin.math.max(kotlin.math.abs(s[i].x - s[j].x), kotlin.math.abs(s[i].y - s[j].y)) >= (s[i].size + s[j].size) / 2 - 1f)
        }
    }

    /** The point is never on both screens, and off both only for the hinge itself. */
    @Test fun theSparkCrossesOnce() {
        val low = SparkPlace.lower(1080f); val high = SparkPlace.upper(1080f)
        var hidden = 0
        for (t in 100..950) {
            val a = low.y(Spark.way(t.toFloat())) >= 0; val b = high.y(Spark.way(t.toFloat())) <= 1080
            assertTrue("$t", !(a && b)); if (!a && !b) hidden++
        }
        assertTrue("hidden for $hidden ms", hidden in 1..20)
        assertEquals(864f, low.y(Spark.way(0f)), 1f); assertEquals(540f, high.y(Spark.way(950f)), 1f)
    }

    /** Late frames neither slow the light down nor make it run on: it is where the time says. A press goes on from there. */
    @Test fun theLightGoesByTime() {
        fun ms(t: Int) = 5_000_000_000L + t * 1_000_000L
        val c = LightClock()
        assertEquals(0f, c.at(ms(0), 1f), 0.01f)
        assertEquals(17f, c.at(ms(17), 1f), 0.01f)
        assertEquals(217f, c.at(ms(217), 1f), 0.01f)
        assertEquals(234f, c.at(ms(234), 1f), 0.01f)
        assertEquals(234f + 170f, c.at(ms(251), 10f), 0.01f)
        assertEquals(Spark.END, c.at(ms(900), 10f), 0.01f)
    }

    /** From a card with a block of tiles beside it to a row of tiles under smaller cards, and back. */
    @Test fun tilesHardlyCrossOnTheirWay() {
        fun box(x: Float, y: Float, s: Float) = Rect(x, y, x + s, y + s)
        val block = List(9) { box(1020f + 240f * (it % 3), 150f + 240f * (it / 3), 190f) }
        val row = List(9) { box(90f + 215f * it, 560f, 190f) }
        val card = Rect(65f, 145f, 985f, 825f) to Rect(85f, 210f, 510f, 475f)
        for (back in listOf(false, true)) {
            val legs = block.indices.map { i -> if (back) Leg("$i", row[i], block[i], false) else Leg("$i", block[i], row[i], false) } +
                if (back) Leg("card", card.second, card.first, true) else Leg("card", card.first, card.second, true)
            val straight = TravelPlan.crossing(legs)
            TravelPlan.plan(legs)
            val planned = TravelPlan.crossing(legs)
            println("crossing, back $back: $straight, planned $planned")
            assertTrue("$planned of $straight", planned <= straight && planned < 1.2f)
            assertTrue(legs.maxOf { it.after } + TravelPlan.MOVE <= 600f)
        }
    }
}
