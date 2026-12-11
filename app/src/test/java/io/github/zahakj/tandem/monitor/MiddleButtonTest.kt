package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiddleButtonTest {
    @Test fun readsWhateverTheExtrasSay() {
        assertEquals(MiddleExtras.DOWN, MiddleExtras.action(mapOf("action" to 0)))
        assertEquals(MiddleExtras.UP, MiddleExtras.action(mapOf("keyAction" to 1)))
        assertEquals(MiddleExtras.DOWN, MiddleExtras.action(mapOf("state" to "down")))
        assertEquals(MiddleExtras.UP, MiddleExtras.action(mapOf("event" to "ACTION_UP")))
        assertEquals(MiddleExtras.DOWN, MiddleExtras.action(mapOf("isDown" to true)))
        assertEquals(MiddleExtras.UP, MiddleExtras.action(mapOf("pressed" to false)))
        assertEquals(MiddleExtras.LONG, MiddleExtras.action(mapOf("type" to "long_press")))
        assertEquals(MiddleExtras.LONG, MiddleExtras.action(mapOf("longPress" to true)))
        // Nothing that says down or up.
        assertNull(MiddleExtras.action(emptyMap()))
        assertNull(MiddleExtras.action(mapOf("keycode" to 290, "time" to 12345L)))
    }

    /** What AYN's framework really sends (seen on the Thor): two Booleans. */
    @Test fun readsAynsOwnExtras() {
        val press = mapOf<String, Any?>("key_action_down" to true, "key_isLongPress" to false)
        val long = mapOf<String, Any?>("key_action_down" to true, "key_isLongPress" to true)
        val release = mapOf<String, Any?>("key_action_down" to false, "key_isLongPress" to false)
        val releaseAfterLong = mapOf<String, Any?>("key_action_down" to false, "key_isLongPress" to true)
        assertEquals(MiddleExtras.DOWN, MiddleExtras.action(press))
        assertEquals(MiddleExtras.LONG, MiddleExtras.action(long))
        assertEquals(MiddleExtras.UP, MiddleExtras.action(release))
        assertEquals(MiddleExtras.UP, MiddleExtras.action(releaseAfterLong))
        // A quick press and release is a tap; a press the framework calls long is a hold, its release used up.
        val p = MiddlePress()
        assertNull(p.event(MiddleExtras.action(press), 1_000))
        assertEquals(Press.Tap, p.event(MiddleExtras.action(release), 1_090))
        assertNull(p.event(MiddleExtras.action(press), 3_000))
        assertEquals(Press.Hold, p.event(MiddleExtras.action(long), 3_500))
        assertNull(p.event(MiddleExtras.action(releaseAfterLong), 3_900))
        assertNull(p.event(MiddleExtras.action(press), 6_000))
        assertEquals(Press.Tap, p.event(MiddleExtras.action(release), 6_100))
    }

    @Test fun onePressSeenTwiceCountsOnce() {
        val g = PressGate(windowMs = 400)
        // The key, then AYN's broadcast for the same press.
        assertTrue(g.accept(PressSource.Key, 1_000))
        assertFalse(g.accept(PressSource.Broadcast, 1_040))
        // The broadcast first works the same.
        assertTrue(g.accept(PressSource.Broadcast, 5_000))
        assertFalse(g.accept(PressSource.Key, 5_030))
        // Two quick presses from one source are two presses.
        assertTrue(g.accept(PressSource.Broadcast, 8_000))
        assertTrue(g.accept(PressSource.Broadcast, 8_250))
        // Long apart: separate presses even from different sources.
        assertTrue(g.accept(PressSource.Key, 9_000))
        assertTrue(g.accept(PressSource.Broadcast, 9_900))
    }

    @Test fun aTapAndAHold() {
        val p = MiddlePress(holdMs = 500)
        assertNull(p.event(MiddleExtras.DOWN, 1_000))
        assertEquals(Press.Tap, p.event(MiddleExtras.UP, 1_120))
        assertNull(p.event(MiddleExtras.DOWN, 5_000))
        assertEquals(Press.Hold, p.event(MiddleExtras.UP, 5_700))
        // A long press the framework reports is a hold at once; its release is used up.
        assertNull(p.event(MiddleExtras.DOWN, 9_000))
        assertEquals(Press.Hold, p.event(MiddleExtras.LONG, 9_500))
        assertNull(p.event(MiddleExtras.LONG, 9_600))
        assertNull(p.event(MiddleExtras.UP, 10_000))
        // An up with no down seen is a tap.
        assertEquals(Press.Tap, p.event(MiddleExtras.UP, 12_000))
        // A down long before its up (an up lost in between) is never a hold: a tap.
        assertNull(p.event(MiddleExtras.DOWN, 20_000))
        assertEquals(Press.Tap, p.event(MiddleExtras.UP, 20_000 + MiddlePress.STALE_MS + 1))
        // Out of the box a hold is a deliberate press, well past a tap.
        val q = MiddlePress()
        assertNull(q.event(MiddleExtras.DOWN, 1_000))
        assertEquals(Press.Tap, q.event(MiddleExtras.UP, 1_600))
    }

    @Test fun pairsUnknownBroadcasts() {
        val p = MiddlePress(holdMs = 500, pairMs = 3_000)
        assertNull(p.event(null, 1_000))
        assertEquals(Press.Tap, p.event(null, 1_100))
        assertNull(p.event(null, 2_000))
        assertEquals(Press.Hold, p.event(null, 2_800))
        // A down whose up never came: the next broadcast starts a new press.
        assertNull(p.event(null, 10_000))
        assertNull(p.event(null, 20_000))
        assertEquals(Press.Tap, p.event(null, 20_050))
    }

    @Test fun whoAnswers() {
        assertTrue(MiddleMode.Monitor.ours(Press.Tap))
        assertTrue(MiddleMode.Monitor.ours(Press.Hold))
        assertFalse(MiddleMode.Ayn.ours(Press.Tap))
        assertTrue(MiddleMode.Split.ours(Press.Tap))
        assertFalse(MiddleMode.Split.ours(Press.Hold))
        // Tandem's panel unless the player chose otherwise.
        assertEquals(MiddleMode.Monitor, MiddleMode.of(null))
        assertEquals(MiddleMode.Monitor, MiddleMode.of("something-old"))
        assertEquals(MiddleMode.Ayn, MiddleMode.of("ayn"))
        assertEquals(MiddleMode.Monitor, MonitorSettings().middleMode)
        assertEquals(MiddleMode.Split, MiddleMode.of("split"))
    }

    @Test fun learnsTheKeyFromAMatchingBroadcast() {
        assertEquals(290, MiddleLearn.learn(290, 1_000, 1_050))
        assertNull(MiddleLearn.learn(290, 1_000, 2_000))
        assertNull(MiddleLearn.learn(290, 1_050, 1_000))
        // The handheld's own buttons are never it.
        assertNull(MiddleLearn.learn(96, 1_000, 1_010))
        assertFalse(MiddleLearn.candidate(24))
        assertTrue(MiddleLearn.candidate(110))
    }
}
