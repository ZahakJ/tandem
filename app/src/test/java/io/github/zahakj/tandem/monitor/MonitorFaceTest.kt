package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorFaceTest {
    @Test fun warmthFromTheHottestZone() {
        assertNull(Warmth.of(null))
        assertEquals(Warmth.Cool, Warmth.of(47f))
        assertEquals(Warmth.Warm, Warmth.of(60f))
        assertEquals(Warmth.Hot, Warmth.of(80f))
    }

    @Test fun warmthChipIsSticky() {
        // Up at the line, as before.
        assertEquals(Warmth.Warm, Warmth.held(60f, Warmth.Cool))
        assertEquals(Warmth.Hot, Warmth.held(80.5f, Warmth.Warm))
        // Hovering just under it: stays.
        assertEquals(Warmth.Warm, Warmth.held(58f, Warmth.Warm))
        assertEquals(Warmth.Hot, Warmth.held(78f, Warmth.Hot))
        // Clearly below: steps down.
        assertEquals(Warmth.Cool, Warmth.held(56f, Warmth.Warm))
        assertEquals(Warmth.Warm, Warmth.held(70f, Warmth.Hot))
        assertEquals(Warmth.Cool, Warmth.held(40f, Warmth.Hot))
        assertNull(Warmth.held(null, Warmth.Hot))
    }

    @Test fun pipsFaceFollowsTheMood() {
        assertEquals(PipFace.Sleepy, PipFace.of(timing = false, PipMood.Smooth, Warmth.Cool))
        assertEquals(PipFace.Happy, PipFace.of(timing = true, PipMood.Smooth, Warmth.Cool))
        assertEquals(PipFace.Focused, PipFace.of(timing = true, PipMood.Ok, Warmth.Warm))
        assertEquals(PipFace.Worried, PipFace.of(timing = true, PipMood.Struggling, null))
        assertEquals(PipFace.Shaky, PipFace.of(timing = true, PipMood.Stuttering, Warmth.Cool))
        // Heat wins over the mood.
        assertEquals(PipFace.Warm, PipFace.of(timing = true, PipMood.Struggling, Warmth.Hot))
        assertEquals(PipFace.Warm, PipFace.of(timing = true, PipMood.Smooth, Warmth.Warm, thermal = true))
    }

    @Test fun moodBandsHaveAGap() {
        // 52 of 60 is a little behind; 25 of 60 well behind; 58 of 60 smooth.
        assertEquals(PipMood.Ok, MoodHold.instant(52f, 60f, false))
        assertEquals(PipMood.Struggling, MoodHold.instant(25f, 60f, false))
        assertEquals(PipMood.Smooth, MoodHold.instant(58f, 60f, false))
        assertEquals(PipMood.Stuttering, MoodHold.instant(60f, 60f, true))
        // At 82 % a struggling game stays struggling (it leaves above 85 %); a smooth one only drops to OK.
        assertEquals(PipMood.Struggling, MoodHold.mood(PipMood.Struggling, 0.82f, 0f))
        assertEquals(PipMood.Ok, MoodHold.mood(PipMood.Smooth, 0.82f, 0f))
        // At 94 % OK stays OK (it leaves at 96 %), Smooth stays Smooth (it leaves below 93 %).
        assertEquals(PipMood.Ok, MoodHold.mood(PipMood.Ok, 0.94f, 0f))
        assertEquals(PipMood.Smooth, MoodHold.mood(PipMood.Smooth, 0.94f, 0f))
        // A third of the samples hitching: stuttering stays, smooth doesn't start.
        assertEquals(PipMood.Stuttering, MoodHold.mood(PipMood.Stuttering, 1f, 0.33f))
        assertEquals(PipMood.Smooth, MoodHold.mood(PipMood.Smooth, 1f, 0.33f))
    }

    /** Feeds [fps] (one a second from [from]) against a 60 target; returns every face change as (second, face). */
    private fun run(h: MoodHold, from: Int, fps: List<Float>, hitch: (Int) -> Boolean = { false }, changes: MutableList<Pair<Int, PipFace>>) {
        for ((i, f) in fps.withIndex()) {
            val t = from + i
            val before = h.face
            val now = h.next(t * 1000L, timing = true, fps = f, target = 60f, hitch = hitch(t), celsius = 50f)
            if (now != before) changes += t to now
        }
    }

    @Test fun noisyFramesAroundAThresholdDontFlicker() {
        // A game hovering at the smooth / OK edge: 54 to 58 of 60, every second different, for two minutes.
        val h = MoodHold()
        val changes = ArrayList<Pair<Int, PipFace>>()
        val noisy = List(120) { i -> floatArrayOf(58f, 54.5f, 57f, 55f, 58.5f, 54f, 56f)[i % 7] }
        run(h, 0, noisy, changes = changes)
        assertEquals("one face for the whole run: $changes", 1, changes.size)
        // Around the struggling edge too: 46 to 52 (77 % to 87 %).
        val h2 = MoodHold()
        val c2 = ArrayList<Pair<Int, PipFace>>()
        run(h2, 0, List(120) { i -> floatArrayOf(47f, 51f, 46f, 52f, 49f, 50.5f)[i % 6] }, changes = c2)
        assertEquals("$c2", 1, c2.size)
        // A hitch now and then (a third of the seconds) on a smooth game: still happy.
        val h3 = MoodHold()
        val c3 = ArrayList<Pair<Int, PipFace>>()
        run(h3, 0, List(120) { 60f }, hitch = { it % 3 == 2 }, changes = c3)
        assertEquals(listOf(0 to PipFace.Happy), c3)
    }

    @Test fun aSustainedDropIsOneChange() {
        val h = MoodHold()
        val changes = ArrayList<Pair<Int, PipFace>>()
        // Smooth at 60 for 30 s, then GPU-bound at 24 to 28 for 40 s.
        run(h, 0, List(30) { 60f } + List(40) { i -> if (i % 2 == 0) 24f else 28f }, changes = changes)
        assertEquals(2, changes.size)
        assertEquals(0 to PipFace.Happy, changes[0])
        assertEquals(PipFace.Worried, changes[1].second)
        // It changed straight to worried (not through focused), a few seconds after the drop.
        assertTrue("changed at ${changes[1].first}", changes[1].first in 33..40)
    }

    @Test fun aFaceShowsAtLeastItsMinimum() {
        val h = MoodHold()
        val changes = ArrayList<Pair<Int, PipFace>>()
        // Smooth, then well behind for 6 s, back to smooth, behind again: the face changes no faster than MIN_MS.
        run(h, 0, List(10) { 60f } + List(8) { 25f } + List(8) { 60f } + List(30) { 25f }, changes = changes)
        for (i in 1 until changes.size) assertTrue("$changes", (changes[i].first - changes[i - 1].first) * 1000L >= MoodHold.MIN_MS)
    }

    @Test fun heatHasHysteresis() {
        val h = MoodHold()
        var face: PipFace? = null
        // 79 to 81 °C back and forth: warm once it is hot, and it stays warm until under 76 °C.
        for (t in 0 until 60) face = h.next(t * 1000L, true, 60f, 60f, false, celsius = if (t % 2 == 0) 81f else 78f)
        assertEquals(PipFace.Warm, face)
        for (t in 60 until 90) face = h.next(t * 1000L, true, 60f, 60f, false, celsius = 70f)
        assertEquals(PipFace.Happy, face)
    }

    @Test fun pipSleepsWithNoGameAndWakesWhenOneStarts() {
        val h = MoodHold()
        assertEquals(PipFace.Sleepy, h.next(0, timing = false, fps = null, target = null, hitch = false))
        var face: PipFace? = null
        for (t in 1..5) face = h.next(t * 1000L, true, 60f, 60f, false)
        assertEquals(PipFace.Happy, face)
    }

    @Test fun aRunsLength() {
        val p = NowPlaying("Game", null, "pkg", start = 1_000L, earlier = 60_000L)
        assertEquals(410_000L, p.played(351_000L))
        assertEquals("6:50", NowPlaying.clock(p.played(351_000L)))
        assertEquals("1:02:07", NowPlaying.clock(3_727_000L))
        assertEquals("0:00", NowPlaying.clock(0L))
        assertEquals("28d 21h", NowPlaying.clock((693L * 3600 + 33 * 60) * 1000))
    }
}
