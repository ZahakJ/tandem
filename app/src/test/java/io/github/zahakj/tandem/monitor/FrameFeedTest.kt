package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FrameFeedTest {
    private val ms = 1_000_000L

    /** What Peanuts+ writes at [nowNs] after [seq] frames of [frameUs] each, the newest first seen at [lastNs]. */
    private fun ring(seq: Long, lastNs: Long, nowNs: Long, frameUs: Int = 33_333, n: Int = 120) =
        PeanutsRing(seq, lastNs, nowNs, IntArray(minOf(n.toLong(), seq).toInt()) { frameUs })

    @Test fun readsSchemaTwoAndStillSchemaOne() {
        val two = PeanutsFrames.parse("""{"schema":2,"written":5,"game_fps":30.0,"seq":42,"last_ns":1000,"now_ns":1200,"frame_us":[16700,50000]}""")!!
        assertEquals(30f, two.gameFps)
        val r = two.ring!!
        assertEquals(42L, r.seq)
        assertEquals(1000L, r.lastNs)
        assertEquals(1200L, r.nowNs)
        assertEquals(listOf(16_700, 50_000), r.us.toList())
        val one = PeanutsFrames.parse("""{"schema":1,"written":5,"game_fps":30.0}""")!!
        assertNull(one.ring)
        assertEquals(30f, one.gameFps)
        // A ring alone (the figures come once a second) is still worth reading.
        assertNotNull(PeanutsFrames.parse("""{"schema":2,"written":5,"seq":1,"last_ns":1,"now_ns":2,"frame_us":[16700]}""")?.ring)
    }

    @Test fun ringFramesLieEndToEndAcrossWrites() {
        val t = FrameTrack()
        // Writes every 200 ms at 30 fps: six new frames each, stamps late by a jittering part of the writer's tick.
        var seq = 120L
        var real = 10_000 * ms
        assertEquals(120, t.addRing(ring(seq, real, real), real))
        val jitter = longArrayOf(0, 150 * ms, 30 * ms, 190 * ms, 70 * ms, 10 * ms)
        for (w in 1..30) {
            seq += 6; real += 200 * ms
            val added = t.addRing(ring(seq, real + jitter[w % jitter.size], real + 200 * ms), real + 250 * ms)
            assertEquals(6, added)
        }
        val win = t.window()
        assertTrue(win.game)
        // No gaps, no overlaps beyond the small nudge: each frame starts within a few ms of where the last one ended.
        for (i in 1 until win.size) {
            if (win.gap[i]) continue
            val start = win.ends[i] - (win.ms[i] * 1e6f).toLong()
            assertTrue("frame $i starts ${(start - win.ends[i - 1]) / 1e6} ms off", abs(start - win.ends[i - 1]) <= FrameTrack.NUDGE_NS + ms)
        }
        assertTrue(win.lagNs in 1..600 * ms)
    }

    @Test fun anUnchangedWriteAddsNothingAndAStallStops() {
        val t = FrameTrack()
        val now = 5_000 * ms
        t.addRing(ring(60, now, now), now)
        assertEquals(0, t.addRing(ring(60, now, now), now + 200 * ms))
        // The writer still writes (now_ns moves on) but the game makes no frames: live, yet stopped after a while.
        assertEquals(0, t.addRing(ring(60, now, now + 1_000 * ms), now + 1_000 * ms))
        assertTrue(t.ringLive(now + 1_100 * ms))
        assertFalse(t.window().stopped(now + 1_000 * ms))
        assertTrue(t.window().stopped(now + 2_000 * ms))
    }

    @Test fun aResetOrALongPauseStartsANewStretch() {
        val t = FrameTrack()
        val now = 5_000 * ms
        t.addRing(ring(120, now, now), now)
        // The game came back after ten seconds: the stamp is far from the laid line.
        t.addRing(ring(126, now + 10_000 * ms, now + 10_000 * ms), now + 10_000 * ms)
        val w = t.window()
        assertEquals(now + 10_000 * ms, w.newest)
        assertTrue(w.gap[w.size - 6])
        // Peanuts+ restarted: its count went back.
        t.addRing(ring(10, now + 11_000 * ms, now + 11_000 * ms), now + 11_000 * ms)
        assertEquals(now + 11_000 * ms, t.window().newest)
    }

    @Test fun presentsAreTheirOwnTimesAndWaitWhileTheRingIsLive() {
        val t = FrameTrack()
        val p = LongArray(10) { 1_000 * ms + it * 16_666_667L }
        assertEquals(10, t.addPresents(p, true, 1_200 * ms))
        val w = t.window()
        assertFalse(w.game)
        assertTrue(w.gap[0])
        assertEquals(16.67f, w.ms[5], 0.01f)
        // Overlapping dumps add only what is new.
        assertEquals(2, t.addPresents(longArrayOf(p[9], p[9] + 16_666_667L, p[9] + 33_333_334L), false, 1_300 * ms))
        // The game's ring takes over; presents wait until it goes quiet.
        t.addRing(ring(60, 2_000 * ms, 2_000 * ms), 2_000 * ms)
        assertEquals(0, t.addPresents(longArrayOf(2_100 * ms), false, 2_100 * ms))
        assertEquals(1, t.addPresents(longArrayOf(9_000 * ms), false, 9_000 * ms))
        assertFalse(t.window().game)
    }

    @Test fun playoutTrailsByTheLagAndNeverJumps() {
        val p = Playout()
        val w = FrameWindow(longArrayOf(1_000 * ms), floatArrayOf(16f), booleanArrayOf(false), true, 300 * ms, 1_000 * ms)
        val first = p.at(1_000 * ms, w)
        assertEquals(1_000 * ms - 340 * ms, first)
        // The lag rises to a second: the delay follows at a limited rate, frame by frame.
        val late = FrameWindow(w.ends, w.ms, w.gap, true, 1_000 * ms, 1_000 * ms)
        var prev = first
        var now = 1_000 * ms
        repeat(30) {
            now += 33 * ms
            val at = p.at(now, late)
            val step = at - prev
            assertTrue("step ${step / 1e6} ms", step in (33 * ms * 0.79).toLong()..(33 * ms * 1.21).toLong())
            prev = at
        }
    }

    @Test fun playoutStopsWhenFramesStop() {
        val p = Playout()
        val w = FrameWindow(longArrayOf(1_000 * ms), floatArrayOf(16f), booleanArrayOf(false), true, 0, 1_000 * ms)
        val a = p.at(1_000 * ms + FrameFeed.STALE_NS + 100 * ms, w)
        val b = p.at(1_000 * ms + FrameFeed.STALE_NS + 5_000 * ms, w)
        assertEquals(a, b)
    }

    @Test fun stillWindowFromFrameTimes() {
        val w = FrameWindow.of(floatArrayOf(10f, 20f, 30f), end = 100 * ms)
        assertEquals(listOf(50 * ms, 70 * ms, 100 * ms), w.ends.toList())
    }
}
