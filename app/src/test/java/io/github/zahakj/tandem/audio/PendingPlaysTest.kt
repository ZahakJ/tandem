package io.github.zahakj.tandem.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A sound asked for before its sample loaded plays once it has, unless that is too late (PendingPlays.kt). */
class PendingPlaysTest {
    @Test fun aSoundWaitingForItsSamplePlaysWhenItLoads() {
        val q = PendingPlays<String>(maxAgeMs = 700)
        q.add("confirm", now = 1000)
        assertTrue(q.drain(1020) { false }.isEmpty())
        assertEquals(1, q.size)
        assertEquals(listOf("confirm" to 60L), q.drain(1060) { true })
        assertEquals(0, q.size)
    }

    @Test fun onlyTheReadyOnesPlayAndTheRestKeepWaiting() {
        val q = PendingPlays<String>()
        q.add("move", 0)
        q.add("confirm", 10)
        assertEquals(listOf("confirm"), q.drain(50) { it == "confirm" }.map { it.first })
        assertEquals(listOf("move"), q.drain(60) { true }.map { it.first })
    }

    @Test fun tooLateIsDroppedNotPlayed() {
        val q = PendingPlays<String>(maxAgeMs = 700)
        q.add("confirm", 0)
        assertTrue(q.drain(701) { true }.isEmpty())
        assertEquals(0, q.size)
    }

    @Test fun theyPlayInTheOrderTheyWereAskedFor() {
        val q = PendingPlays<Int>()
        for (i in 1..3) q.add(i, i.toLong())
        assertEquals(listOf(1, 2, 3), q.drain(10) { true }.map { it.first })
    }

    @Test fun aFloodKeepsOnlyTheNewest() {
        val q = PendingPlays<Int>(capacity = 3)
        for (i in 1..5) q.add(i, 0)
        assertEquals(listOf(3, 4, 5), q.drain(1) { true }.map { it.first })
    }
}
