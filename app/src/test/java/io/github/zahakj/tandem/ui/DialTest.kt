package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Number rows ([Dial]): every dial Tandem has is walked from one end to the other, one press a step. */
class DialTest {
    /** Each dial as its row gives it: label, minimum, maximum, step, and what it is set to out of the box. */
    private val dials = listOf(
        Triple("Icon roundness", floatArrayOf(0f, 0.5f, 0.05f), 0.2f),
        Triple("Space between icons", floatArrayOf(0.1f, 0.5f, 0.04f), 0.26f),
        Triple("Hero split", floatArrayOf(0f, 0.5f, 0.05f), 0f),
        Triple("Picture dimming", floatArrayOf(0f, 0.8f, 0.05f), 0.35f),
        Triple("Logo size", floatArrayOf(0.3f, 1f, 0.1f), 0.7f),
        Triple("Sound volume", floatArrayOf(0.1f, 1f, 0.1f), 0.5f),
        Triple("Music volume", floatArrayOf(0.1f, 1f, 0.1f), 0.4f),
        Triple("Soundbite volume", floatArrayOf(0.05f, 1f, 0.05f), 0.35f),
        Triple("Trackpad sensitivity", floatArrayOf(0.5f, 3f, 0.25f), 1.5f),
    )

    private fun pct(v: Float) = Math.round(v * 100)

    @Test
    fun everyDialWalksFromEndToEndOnePressAStep() {
        for ((name, r, _) in dials) {
            val d = Dial(r[0], r[1], r[2])
            var v: Float? = d.value(0)
            assertEquals("$name starts at its minimum", r[0], v!!, 0.0001f)
            val seen = ArrayList<Float>()
            seen += v
            while (true) {
                val m = d.move(v, nullable = false, d = 1, wrap = false)
                if (!m.moved) break
                assertTrue("$name: a press changes the value", m.to != v)
                v = m.to
                seen += v!!
                assertTrue("$name never runs away", seen.size <= d.count)
            }
            assertEquals("$name has a press for every step", d.count, seen.size)
            assertEquals("$name ends at its maximum", r[1], seen.last(), 0.0001f)
            assertEquals("$name: no step twice", seen.size, seen.toSet().size)
            // And back down the same steps.
            val back = ArrayList<Float>()
            back += v!!
            while (true) {
                val m = d.move(v, nullable = false, d = -1, wrap = false)
                if (!m.moved) break
                v = m.to
                back += v!!
            }
            assertEquals(name, seen, back.reversed())
            // Each step on its own rung of the ladder.
            assertEquals(name, seen.indices.toList(), seen.map { d.at(it) })
        }
    }

    @Test
    fun theValueOutOfTheBoxIsAStep() {
        for ((name, r, start) in dials) {
            val d = Dial(r[0], r[1], r[2])
            assertEquals("$name's default is one of its steps", start, d.value(d.at(start)), 0.0001f)
        }
    }

    @Test
    fun percentStepsEachReadDifferently() {
        for ((name, r, _) in dials.filter { it.second[1] <= 1f }) {
            val d = Dial(r[0], r[1], r[2])
            val names = (0 until d.count).map { pct(d.value(it)) }
            assertEquals("$name: every step has its own number", names.size, names.toSet().size)
        }
    }

    @Test
    fun noTwoStepsOfIconRoundnessShareAName() {
        // A step reads as its word and its number, or as its number alone: both parts together are never repeated,
        // and a word belongs to one step only.
        val d = Dial(0f, 0.5f, 0.05f)
        val steps = (0 until d.count).map { d.value(it) }
        val words = steps.mapNotNull { cornerWord(it) }
        assertEquals("Each word names one step", words.size, words.toSet().size)
        val names = steps.map { (cornerWord(it)?.toString() ?: "") + "/" + pct(it) }
        assertEquals(names.size, names.toSet().size)
        assertEquals("Both ends have a word", 2, listOf(steps.first(), steps.last()).mapNotNull { cornerWord(it) }.size)
    }

    @Test
    fun spaceBetweenIconsStepsFromItsMinimum() {
        val d = Dial(0.1f, 0.5f, 0.04f)
        assertEquals(listOf(10, 14, 18, 22, 26, 30, 34, 38, 42, 46, 50), (0 until d.count).map { pct(d.value(it)) })
    }

    @Test
    fun aValueBetweenStepsLandsOnTheNextRealOne() {
        val d = Dial(0.1f, 0.5f, 0.04f)
        // 12% (the old steps were multiples of 4): up is 14%, down is 10%, never a step further.
        assertEquals(0.14f, d.move(0.12f, false, 1, false).to!!, 0.0001f)
        assertEquals(0.10f, d.move(0.12f, false, -1, false).to!!, 0.0001f)
        // Above the top or below the bottom comes back to the end.
        assertEquals(0.5f, d.value(d.at(0.9f)), 0.0001f)
        assertEquals(0.1f, d.value(d.at(0f)), 0.0001f)
    }

    @Test
    fun aRangeTheStepDoesNotDivideEndsOnItsMaximum() {
        val d = Dial(0f, 1f, 0.3f)
        assertEquals(listOf(0f, 0.3f, 0.6f, 0.9f, 1f), (0 until d.count).map { d.value(it) })
        assertEquals(0.9f, d.move(1f, false, -1, false).to!!, 0.0001f)
        assertEquals(1f, d.move(0.9f, false, 1, false).to!!, 0.0001f)
    }

    @Test
    fun themeIsTheStepBelowTheFirst() {
        val d = Dial(1f, 4f, 1f)
        assertNull(d.move(1f, nullable = true, d = -1, wrap = false).to)
        assertTrue(d.move(1f, nullable = true, d = -1, wrap = false).moved)
        assertEquals(1f, d.move(null, nullable = true, d = 1, wrap = false).to!!, 0f)
        assertFalse(d.move(null, nullable = true, d = -1, wrap = false).moved)
    }

    @Test
    fun aGoesRoundAtTheEnds() {
        val d = Dial(0f, 0.5f, 0.05f)
        assertFalse(d.move(0.5f, false, 1, wrap = false).moved)
        assertEquals(0f, d.move(0.5f, false, 1, wrap = true).to!!, 0f)
        assertNull(d.move(0.5f, nullable = true, d = 1, wrap = true).to)
        assertEquals(0.5f, d.move(null, nullable = true, d = -1, wrap = true).to!!, 0f)
    }
}
