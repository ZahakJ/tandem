package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class TargetTest {
    private val rnd = Random(7)

    /** [n] frame times (ms) of a game running at [fps] that waits on nothing (GPU-bound): each frame wanders ±25 %. */
    private fun ragged(fps: Float, n: Int = 120) = FloatArray(n) { 1000f / fps * (0.75f + rnd.nextFloat() * 0.5f) }

    /** [n] frame times of a game locked to [fps] by its own cap: within a millisecond of the beat. */
    private fun locked(fps: Float, n: Int = 120) = FloatArray(n) { 1000f / fps + (rnd.nextFloat() - 0.5f) }

    /** One sample a second from [from] for [secs] seconds; returns the target after the last. */
    private fun feed(t: TargetTracker, from: Int, secs: Int, fps: (Int) -> Float, ms: (Float) -> FloatArray, refresh: Float = 60f, said: Float? = null, hint: Float? = null): Float? {
        var out: Float? = null
        for (s in from until from + secs) { val f = fps(s); out = t.next(s * 1000L, f, ms(f), refresh, said, hint) }
        return out
    }

    @Test fun aSixtyFpsGameDroppingToTwentyFiveStaysAtSixty() {
        // Donkey Kong Bananza: 52 fps of 60 at present interval 1, then GPU-bound at 24 to 30 for two minutes.
        val t = TargetTracker()
        assertEquals(60f, feed(t, 0, 20, { 52f + it % 3 }, ::ragged)!!, 0.01f)
        assertEquals(60f, feed(t, 20, 120, { 24f + (it % 7) }, ::ragged)!!, 0.01f)
        // Peanuts+' own guess (target_fps from the median, 30 at 27 fps) doesn't pull it down while frame times say otherwise.
        assertEquals(60f, feed(t, 140, 60, { 27f }, ::ragged, hint = 30f)!!, 0.01f)
    }

    @Test fun aStrugglingGameThatHappensToSitAtThirtyNeedsALongLock() {
        val t = TargetTracker()
        feed(t, 0, 20, { 58f }, ::ragged)
        // Ten seconds at a steady 30 after running at 58: still 60 (it could be a struggling 60 fps game).
        assertEquals(60f, feed(t, 20, 10, { 30f }, ::locked)!!, 0.01f)
        // Locked for longer than LOCK_LONG_MS (a game switching to its 30 fps mode, Mario Kart World's): 30.
        assertEquals(30f, feed(t, 30, 25, { 30f }, ::locked)!!, 0.01f)
    }

    @Test fun aRealThirtyFpsGameReadsThirty() {
        // Fire Emblem: 30 from the start, every frame on the beat.
        val t = TargetTracker()
        assertEquals(30f, feed(t, 0, 5, { 29.8f }, ::locked)!!, 0.01f)
        // A dip to 24 in a busy scene reads 24 of 30, not a new target.
        assertEquals(30f, feed(t, 5, 30, { 24f }, ::ragged)!!, 0.01f)
        // Past 30 (it really aims higher) for UP_MS: up at once.
        assertEquals(60f, feed(t, 35, 3, { 45f }, ::ragged)!!, 0.01f)
    }

    @Test fun aTargetSaidOutrightWins() {
        val t = TargetTracker()
        // The emulator says its cap (or the game's interval 2): 30, even at 22 fps or while frames look like 60.
        assertEquals(30f, feed(t, 0, 3, { 22f }, ::ragged, said = TargetTracker.said(null, 2))!!, 0.01f)
        assertEquals(60f, feed(t, 3, 1, { 25f }, ::ragged, said = TargetTracker.said(60f, 2))!!, 0.01f)
        val p = PeanutsFrames.parse("""{"schema":2,"written":5,"game_fps":25,"target_fps":30,"cap_fps":60,"interval":1}""")!!
        assertEquals(60f, p.capFps!!, 0.01f)
        assertEquals(1, p.interval)
        assertEquals(30f, PeanutsFrames.parse("""{"written":5,"game_fps":25,"interval":2}""")!!.let { TargetTracker.said(it.capFps, it.interval) }!!, 0.01f)
        assertEquals(null, PeanutsFrames.parse("""{"written":5,"game_fps":25,"interval":1.5}""")!!.interval)
    }

    @Test fun frameGenerationTargetsRealFrames() {
        // Frame generation turns 30 real frames into 60 shown: the target is the real frames' 30, judged on the game's
        // own frame times (the display's hold the made-up ones and would say 60).
        val t = TargetTracker()
        assertEquals(30f, feed(t, 0, 5, { 30f }, ::locked)!!, 0.01f)
        // And a game aiming at 60 real frames, generated up to 120 on a 120 Hz panel, struggling at 40 real: 60.
        val u = TargetTracker()
        feed(u, 0, 10, { 59f }, ::ragged, refresh = 120f)
        assertEquals(60f, feed(u, 10, 60, { 40f }, ::ragged, refresh = 120f)!!, 0.01f)
    }

    @Test fun aHundredTwentyHertzPanelHasItsOwnRates() {
        assertEquals(listOf(20f, 24f, 30f, 40f, 60f, 120f), TargetTracker.ladder(120f))
        // 59.9 Hz is the Switch's 60, not a rate of its own.
        assertEquals(listOf(20f, 30f, 60f), TargetTracker.ladder(59.9f))
        val t = TargetTracker()
        assertEquals(120f, feed(t, 0, 4, { 118f }, ::ragged, refresh = 120f)!!, 0.01f)
    }

    @Test fun anotherGameStartsAgain() {
        val t = TargetTracker()
        feed(t, 0, 20, { 60f }, ::ragged)
        // Stopped for longer than FORGET_MS (the next game loading): forgotten, so a 30 fps game locks quickly.
        for (s in 20 until 45) t.next(s * 1000L, null, null, 60f, stale = true)
        assertEquals(30f, feed(t, 45, 5, { 30f }, ::locked)!!, 0.01f)
    }
}
