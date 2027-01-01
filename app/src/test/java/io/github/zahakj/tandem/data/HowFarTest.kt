package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HowFarTest {
    private fun h(n: Double) = (n * 3600).toLong()
    private fun game(played: Double, main: Double = 0.0, extra: Double = 0.0, status: GameStatus? = null, finished: Long = 0) =
        GameMeta(playSeconds = h(played), status = status?.id, finishedAt = finished, timeToBeat = if (main + extra == 0.0) null else TimeToBeat(h(main).toInt(), h(extra).toInt()))
    private fun set(done: Int, all: Int, wins: List<Boolean> = listOf(false), others: Int = 20) =
        List(all) { "progression" to (it < done) } + wins.map { "win_condition" to it } + List(others) { "" to true }

    @Test fun theUsualTime() {
        assertEquals(h(28.0), HowFar.usual(game(0.0, 28.0, 40.0)))
        assertEquals("only with extras known", h(40.0), HowFar.usual(game(0.0, 0.0, 40.0)))
        assertNull(HowFar.usual(game(3.0)))
    }

    @Test fun whatIsLeft() {
        assertEquals(h(8.0), HowFar.left(game(20.0, 28.0)))
        assertNull("nothing known", HowFar.left(game(20.0)))
        assertNull("not begun", HowFar.left(game(0.0, 28.0)))
        assertNull("over the usual time", HowFar.left(game(33.0, 28.0)))
        assertTrue(HowFar.past(game(33.0, 28.0)))
        assertNull(HowFar.left(game(20.0, 28.0, status = GameStatus.Endless)))
        assertNull(HowFar.left(game(20.0, 28.0, status = GameStatus.Finished)))
        assertNull("finished before and played again", HowFar.left(game(20.0, 28.0, status = GameStatus.Playing, finished = 5)))
        assertFalse(HowFar.past(game(33.0, 28.0, status = GameStatus.Completed)))
    }

    @Test fun byTimeItIsAnEstimate() {
        assertEquals(0.8f, HowFar.progress(game(33.3, 42.0))!!, 0.001f)
        assertEquals("never quite there", 0.95f, HowFar.progress(game(41.9, 42.0))!!, 0.001f)
        assertNull("and nothing past it", HowFar.progress(game(43.0, 42.0)))
        assertNull(HowFar.progress(game(43.0)))
        assertNull("a first look", HowFar.progress(game(0.2, 42.0)))
        assertEquals(1f, HowFar.progress(game(5.0, 42.0, status = GameStatus.Finished))!!, 0f)
        assertNull(HowFar.progress(game(5.0, 42.0, status = GameStatus.Endless)))
    }

    @Test fun theStoryCountsBeforeTheMarkAndTheMarkBeforeTheTime() {
        val m = game(33.3, 42.0)
        val mark = HowFar.Mark("Chapter 5", 0.4f)
        val steps = HowFar.steps(set(9, 13))!!
        assertEquals(HowFar.Steps(9, 14), steps)
        assertEquals(64, HowFar.percent(HowFar.progress(m, steps, mark)!!))
        assertEquals(40, HowFar.percent(HowFar.progress(m, null, mark)!!))
        assertEquals("words alone say no number", 80, HowFar.percent(HowFar.progress(m, null, HowFar.Mark("Chapter 5"))!!))
        assertEquals("a story not begun leaves the time", 80, HowFar.percent(HowFar.progress(m, HowFar.Steps(0, 14))!!))
    }

    @Test fun theStepsOfAStory() {
        assertNull("a set that doesn't mark it", HowFar.steps(set(0, 0, emptyList())))
        assertNull("or hardly", HowFar.steps(set(1, 2)))
        assertEquals("one end of three is the end", HowFar.Steps(6, 6), HowFar.steps(set(5, 5, listOf(false, true, false))))
        assertEquals("no single end", HowFar.Steps(3, 5), HowFar.steps(set(3, 5, emptyList())))
        assertFalse("all but the end", HowFar.steps(set(13, 13))!!.through)
        assertEquals(1f, HowFar.progress(game(3.0), HowFar.steps(set(13, 13, listOf(true))))!!, 0f)
    }

    @Test fun numbersToShow() {
        assertEquals(100, HowFar.percent(1f))
        assertEquals(99, HowFar.percent(0.999f))
        assertEquals(1, HowFar.percent(0.002f))
        for (n in 1..19) assertEquals(n * 5, HowFar.percent(n / 20f))
    }

    @Test fun aPaceFromFiveGamesOn() {
        fun done(vararg times: Double) = times.withIndex().associate { (i, t) -> "g$i" to game(10 * t, 10.0, status = GameStatus.Finished, finished = 1000) }
        assertEquals(1f, HowFar.pace(done(2.0, 2.0, 2.0, 2.0), emptyList()), 0f)
        assertEquals("the middle one, not the average", 1.2f, HowFar.pace(done(1.0, 1.1, 1.2, 1.3, 3.9), emptyList()), 0.001f)
        assertEquals("between the two middle ones", 1.25f, HowFar.pace(done(1.0, 1.1, 1.2, 1.3, 1.4, 1.5), emptyList()), 0.001f)
        assertEquals("one that can't be right doesn't count", 1f, HowFar.pace(done(2.0, 2.0, 2.0, 2.0, 0.01), emptyList()), 0f)
        val again = List(5) { PlaySession("g$it", 2000, h(10.0)) }
        assertEquals("nor what was played after the end", 1f, HowFar.pace(done(2.0, 2.0, 2.0, 2.0, 2.0), again), 0.001f)
        val slow = game(20.0, 28.0)
        assertEquals(h(22.0), HowFar.left(slow, 1.5f))
        assertEquals("the number goes along", 50, HowFar.percent(HowFar.progress(slow, pace = 1.5f)!!))
        assertFalse(HowFar.past(game(33.0, 28.0), 1.5f))
    }
}
