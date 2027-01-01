package io.github.zahakj.tandem.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LineTest {
    private fun hear(l: Line, n: Int): List<Int> = buildList { add(l.now); while (size < n && l.next()) add(l.now) }

    @Test fun inOrderAndThenItStops() = assertEquals(listOf(1, 2, 3), hear(Line(4, start = 1), 9))
    @Test fun roundAndRound() = assertEquals(listOf(1, 2, 0, 1, 2), hear(Line(3, 1, again = Again.All), 5))

    @Test fun shuffledEachPlaysOnceBeforeAnyAgain() {
        for (seed in 0 until 200) {
            val heard = hear(Line(7, 3, shuffle = true, again = Again.All, rnd = Random(seed)), 28)
            assertEquals(3, heard.first())
            for (round in heard.chunked(7)) assertEquals("$seed: $heard", (0 until 7).toSet(), round.toSet())
            heard.zipWithNext().forEach { (a, b) -> assertNotEquals("$seed: $heard", a, b) }
        }
    }

    @Test fun whatComesNextIsWhatPlays() {
        val l = Line(5, shuffle = true, again = Again.All, rnd = Random(1))
        repeat(40) { val said = l.peek(); assertEquals(said, l.peek()); assertTrue(l.next()); assertEquals(said, l.now) }
    }

    @Test fun oneSongRepeatsUntilSkipped() {
        val l = Line(3, again = Again.One)
        assertTrue(l.next()); assertEquals(0, l.now)
        for (n in listOf(1, 2, 0)) { assertTrue(l.next(skipped = true)); assertEquals(n, l.now) }
    }

    @Test fun shuffleOffGoesOnFromHere() {
        val l = Line(6, 2, shuffle = true, rnd = Random(4))
        l.next()
        val here = l.now
        l.shuffle(false)
        assertEquals((here until 6).toList(), hear(l, 9))
    }

    @Test fun aSongPickedWhileShuffledIsHeardOnce() {
        for (seed in 0 until 100) for (pick in 1 until 6) {
            val l = Line(6, shuffle = true, rnd = Random(seed))
            val heard = mutableListOf(l.now)
            l.jump(pick)
            assertEquals(pick, l.now)
            heard += hear(l, 9)
            assertEquals("$seed: $heard", (0 until 6).toList(), heard.sorted())
        }
    }

    @Test fun backIsWhatWasHeard() {
        val l = Line(5, shuffle = true, rnd = Random(9))
        val heard = hear(l, 5)
        assertEquals(heard.reversed(), buildList { add(l.now); while (l.back()) add(l.now) })
    }

    @Test fun emptyAndSingle() {
        val none = Line(0); assertEquals(-1, none.now); assertFalse(none.next()); none.shuffle(true)
        val one = Line(1, again = Again.All, shuffle = true); assertTrue(one.next()); assertEquals(0, one.now)
    }

    @Test fun whatComesIsWhatThenPlays() {
        val l = Line(4, start = 2, again = Again.All)
        assertEquals(listOf(3, 0, 1), l.ahead(5))
        assertEquals(listOf(3), Line(4, start = 2).ahead(5))
        assertEquals(emptyList<Int>(), Line(4, again = Again.One).ahead(2))
        assertEquals("two songs in turn: the other one", listOf(1), Line(2, again = Again.All).ahead(2))
        for (seed in 1..20) {
            val s = Line(6, shuffle = true, again = Again.All, rnd = Random(seed))
            repeat(14) { val said = s.ahead(1); s.next(); if (said.isNotEmpty()) assertEquals("seed $seed", said[0], s.now) }
        }
    }
}
