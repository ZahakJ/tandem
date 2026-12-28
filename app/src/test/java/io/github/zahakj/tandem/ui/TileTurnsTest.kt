package io.github.zahakj.tandem.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The order a zoom's icons take their new size in, and how many at once (TileTurns.kt). */
class TileTurnsTest {
    // Never dispatched: only the order is asked for.
    private val still = object : kotlinx.coroutines.CoroutineDispatcher() { override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) = Unit }
    private val turns = TileTurns<String>(CoroutineScope(Job() + still))

    @Test fun aWaitingIconKeepsItsCorner() {
        val had = 137.14286f
        val round = 0.225f
        val all = (60..400).map { val now = (it / 1.7f); cornerAt(androidx.compose.ui.unit.Dp(had), androidx.compose.ui.unit.Dp(now), androidx.compose.ui.unit.Dp(now * round)) }
        assertEquals("one and the same, to the last bit", 1, all.toSet().size)
        assertEquals(had * round, all[0].value, 0.05f)
    }

    @Test fun theNewOnesFirstThenTheNearest() {
        val old = (0 until 6).map { i -> turns.Turn("small").also { turns.ask(it, "big", far = 10 - i) } }
        val new = (0 until 5).map { i -> turns.Turn(null).also { turns.ask(it, "big", far = 20 - i) } }
        val order = ArrayList<TileTurns<String>.Turn>()
        while (turns.left > 0) order += turns.next().also { assertTrue(it.size <= TileTurns.EACH) }
        assertEquals(new.reversed() + old.reversed(), order)
    }

    /** No place on the screen may be empty: whatever is about to show is made now, however many there are. */
    @Test fun oneAboutToShowNeverWaits() {
        val shown = HashSet<Int>()
        val all = (0 until 7).map { i -> turns.Turn(null).also { turns.ask(it, "big", far = i) { i in shown } } }
        shown += listOf(3, 4, 5, 6)
        assertEquals("all four, and none that can wait", listOf(all[3], all[4], all[5], all[6]), turns.next())
        shown += 2
        assertEquals("that one first, then one more", listOf(all[2], all[0]), turns.next())
        assertEquals(listOf(all[1]), turns.next())
    }

    @Test fun anotherZoomBeforeItsTurnGoesStraightToTheLastSize() {
        val t = turns.Turn("small")
        turns.ask(t, "big", 3); turns.ask(t, "bigger", 2)
        assertEquals(1, turns.left)
        turns.next().single().take()
        assertEquals("bigger", t.has)
        assertNotSame("composed again", 0, t.tick)
    }

    @Test fun oneThatLeftIsNotWaitedFor() {
        val t = turns.Turn(null)
        turns.ask(t, "big", 1); turns.drop(t)
        assertEquals(0, turns.left)
    }
}
