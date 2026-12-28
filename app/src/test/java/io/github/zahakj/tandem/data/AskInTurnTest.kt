package io.github.zahakj.tandem.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AskInTurnTest {
    private val turns = AskInTurn<String> { it }

    /** What is asked about, in order, when only [answered] get an answer. */
    private fun run(all: List<String>, answered: Set<String>): List<String> = runBlocking {
        val asked = ArrayList<String>()
        var ends = 0
        turns.run(turns.order(all), ask = { asked += it; it in answered }) { _, last -> if (last) ends++ }
        assertEquals("the end is said once", if (all.isEmpty()) 0 else 1, ends)
        asked
    }

    @Test fun oneWithoutAnAnswerHoldsNobodyUp() {
        assertEquals(listOf("a", "b", "c", "d"), run(listOf("a", "b", "c", "d"), setOf("b", "d")))
        assertEquals("and comes last the next time", listOf("e", "a", "c"), run(listOf("a", "c", "e"), setOf("e")))
    }

    @Test fun offlineStopsSoonAndTheNextTimeOthersComeFirst() {
        assertEquals(listOf("a", "b", "c"), run(listOf("a", "b", "c", "d", "e"), emptySet()))
        assertEquals(listOf("d", "e", "a", "b", "c"), run(listOf("a", "b", "c", "d", "e"), setOf("d", "e", "b")))
    }

    @Test fun nothingToAsk() = assertEquals(emptyList<String>(), run(emptyList(), emptySet()))
}
