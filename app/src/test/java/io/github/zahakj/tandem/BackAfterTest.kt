package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BackAfterTest {
    private val frames = ArrayDeque<() -> Unit>()
    private var ms = 0L
    private val back = BackAfter({ ms }) { frames.addLast(it) }
    private var did = 0

    private fun frame(n: Int = 1) = repeat(n) { ms += 16; val now = frames.toList(); frames.clear(); now.forEach { it() } }

    @Test fun rightAfterAPressItWaitsForWhatOpens() {
        back.opening()
        back.back { did++ }
        frame(2); assertEquals(0, did)
        frame(); assertEquals(1, did)
        frame(5); assertEquals("only once", 1, did)
        assertEquals("no frame asked for any more", 0, frames.size)
    }

    @Test fun onItsOwnItIsAtOnce() {
        back.back { did++ }
        assertEquals(1, did)
        back.opening(); back.opening(); frame(3)
        assertFalse(back.busy)
        back.back { did++ }
        assertEquals(2, did)
    }

    /** B is down before A is let go: A opens on that release, and B is for what it opened. */
    @Test fun whileTheOtherButtonIsStillDown() {
        back.down(1); back.opening()
        frame(4)
        back.back { did++ }
        frame(4); assertEquals(0, did)
        back.up(1); back.opening()
        frame(2); assertEquals(0, did)
        frame(); assertEquals(1, did)
    }

    /** A button that stays down, or whose release never came, holds nothing up. */
    @Test fun notBehindAHeldButton() {
        back.down(1); back.back { did++ }
        frame(20); assertEquals(1, did)
        back.back { did++ }
        assertEquals(2, did)
        // One that has had its command (a zoom on the way down) isn't waited for.
        back.down(2); back.answered(); frame(3)
        back.back { did++ }
        assertEquals(3, did)
    }

    /** Two of them: the second is for what shows after the first. */
    @Test fun oneAfterTheOther() {
        back.opening(); back.back { did++ }; back.back { did++ }
        frame(3); assertEquals(1, did)
        frame(2); assertEquals(1, did)
        frame(); assertEquals(2, did)
    }

    private var lit = true
    private val order = ArrayList<String>()
    private val both = BackAfter({ ms }, { lit }) { frames.addLast(it) }

    /** A right after B is for what B goes back to: it waits until that has the highlight, and a B after it for what it opens. */
    @Test fun aPressAfterBackWaitsForTheHighlight() {
        both.wentBack(); lit = false
        both.then(1) { order += "a"; both.opening() }
        both.back { order += "b"; both.wentBack() }
        frame(6); assertEquals(emptyList<String>(), order)
        lit = true
        frame(); assertEquals(listOf("a"), order)
        both.then(1) { order += "a2" }
        frame(2); assertEquals(listOf("a"), order)
        frame(); assertEquals(listOf("a", "b"), order)
        frame(); assertEquals("the page is still going", listOf("a", "b"), order)
        frame(3); assertEquals(listOf("a", "b", "a2"), order)
        assertFalse(both.behind)
        both.then(1) { order += "at once" }
        assertEquals("at once", order.last())
    }

    /** A page where nothing takes the highlight keeps nobody waiting for long. */
    @Test fun notForAHighlightThatNeverComes() {
        lit = false
        both.wentBack(); both.then(1) { did++ }
        frame((BackAfter.LAND_MS / 16).toInt() - 1); assertEquals(0, did)
        frame(2); assertEquals(1, did)
        assertEquals(0, frames.size)
    }

    /** A thumb that rolls from A to B: B is down before A is let go. A's release goes with its press, never behind that B. */
    @Test fun aRollingThumb() {
        both.down(1); both.opening(); frame(4)
        both.back { order += "b" }
        assertFalse("its press went, so its release goes too", both.rest(1) { order += "up" })
        both.up(1); both.opening()
        frame(3); assertEquals(listOf("b"), order)
        order.clear()

        both.wentBack(); lit = false
        both.then(1) { both.down(1); order += "down"; both.opening() }
        both.back { order += "b" }
        assertEquals("behind its press, before the B", true, both.rest(1) { both.up(1); order += "up"; both.opening() })
        frame(3); assertEquals(emptyList<String>(), order)
        lit = true
        frame(); assertEquals(listOf("down", "up"), order)
        frame(3); assertEquals(listOf("down", "up", "b"), order)
    }
}
