package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameMathTest {
    private val refresh = 16_666_666L

    /** A `--latency` dump of frames presented at [presents] (ns), with SurfaceFlinger's empty and pending slots. */
    private fun dump(presents: List<Long>, empty: Int = 0, pending: Boolean = false): String = buildString {
        append(refresh).append('\n')
        repeat(empty) { append("0\t0\t0\n") }
        for (p in presents) append(p - 2_000_000).append('\t').append(p).append('\t').append(p - 5_000_000).append('\n')
        if (pending) append("${presents.last() + refresh}\t${Long.MAX_VALUE}\t${presents.last() + refresh}\n")
        append('\n')
    }

    /** Presents every [stepsMs] (cycled), from [start] ns. */
    private fun presents(n: Int, start: Long, vararg stepsMs: Double): List<Long> {
        var t = start
        return List(n) { i -> t.also { t += (stepsMs[i % stepsMs.size] * 1_000_000).toLong() } }
    }

    @Test fun parsesSurfaceFlingersDump() {
        val d = SfLatency.parse(dump(listOf(1_000_000_000L, 1_016_666_666L, 1_033_333_332L), empty = 3, pending = true))!!
        assertEquals(refresh, d.refreshNs)
        assertEquals(3, d.presents.size)
        assertEquals(60f, d.refreshHz, 0.1f)
        assertEquals(1_000_000_000L - 5_000_000, d.readies[0])
    }

    @Test fun refusesWhatIsNotADump() {
        assertNull(SfLatency.parse(null))
        assertNull(SfLatency.parse(""))
        assertNull(SfLatency.parse("Unknown layer\n"))
        // A layer with no frames yet: the period alone.
        assertEquals(0, SfLatency.parse("16666666\n")!!.presents.size)
    }

    @Test fun dropsOutOfOrderAndRepeatedPresents() {
        val d = SfLatency.parse("16666666\n1 100 1\n2 100 2\n3 90 3\n4 200 4\n")!!
        assertEquals(listOf(100L, 200L), d.presents.toList())
    }

    @Test fun mergesOverlappingDumps() {
        val line = FrameLine()
        val all = presents(200, 5_000_000_000L, 16.6667)
        assertEquals(127, line.add(SfLatency.parse(dump(all.take(127)))!!))
        // The next poll overlaps by most of the ring: only the new frames count.
        assertEquals(73, line.add(SfLatency.parse(dump(all.drop(73)))!!))
        assertEquals(200, line.size)
        assertEquals(0, line.add(SfLatency.parse(dump(all.drop(73)))!!))
        assertEquals(199, line.intervals(10_000_000_000L).size)
    }

    @Test fun aGapBetweenPollsMakesNoFrameTime() {
        val line = FrameLine()
        val first = presents(127, 1_000_000_000L, 16.6667)
        line.add(SfLatency.parse(dump(first))!!)
        // A full dump that starts long after the last kept frame: frames were missed in between.
        val later = presents(127, first.last() + 3_000_000_000L, 16.6667)
        line.add(SfLatency.parse(dump(later))!!)
        val ms = line.intervals(100_000_000_000L)
        assertEquals(126 + 126, ms.size)
        assertTrue(ms.all { it < 20f })
    }

    @Test fun steadySixtyIsSmooth() {
        val ms = FloatArray(120) { 16.6667f }
        val s = FrameMath.stats(ms, 16.6667f)!!
        assertEquals(60f, s.fps, 0.1f)
        assertEquals(1, s.cadence)
        assertEquals(60f, s.target, 0.1f)
        assertEquals(0f, s.offCadence, 0.001f)
        assertEquals(0, s.held)
        assertFalse(s.behind)
        assertEquals(60f, s.low1, 0.1f)
    }

    @Test fun thirtyOnSixtyAimsAtThirty() {
        val s = FrameMath.stats(FloatArray(90) { 33.333f }, 16.6667f)!!
        assertEquals(2, s.cadence)
        assertEquals(30f, s.target, 0.1f)
        assertFalse(s.behind)
    }

    /** The playbook's case: a counter said 30–40 while presents came every 3 or 4 refreshes (14–20 fps). */
    @Test fun heldFramesShowAsJudderAndBehind() {
        val ms = FloatArray(100) { if (it % 3 == 0) 66.667f else 50f }
        val s = FrameMath.stats(ms, 16.6667f)!!
        assertEquals(3, s.cadence)
        assertEquals(20f, s.target, 0.1f)
        assertTrue(s.fps < 18f)
        assertTrue(s.behind)
        assertEquals(34, s.held)
        assertEquals(0.34f, s.offCadence, 0.01f)
        assertTrue(s.stdev > 7f)
    }

    @Test fun percentilesAndOnePercentLow() {
        val ms = FloatArray(200) { 16.6667f }
        ms[50] = 100f; ms[150] = 80f
        val s = FrameMath.stats(ms, 16.6667f)!!
        assertEquals(16.6667f, s.p50, 0.01f)
        assertEquals(16.6667f, s.p95, 0.01f)
        // The slowest 1 % of 200 frames are these two: (100 + 80) / 2 = 90 ms, 11 fps.
        assertEquals(11.1f, s.low1, 0.1f)
        assertEquals(2, s.stutters)
        assertEquals(2, s.held)
    }

    @Test fun tooFewFramesSayNothing() {
        assertNull(FrameMath.stats(FloatArray(5) { 16f }, 16.6667f))
        assertNotNull(FrameMath.stats(FloatArray(8) { 16f }, 16.6667f))
    }

    @Test fun pausesAreNotFrames() {
        val line = FrameLine()
        line.add(SfLatency.parse(dump(listOf(1_000_000_000L, 1_016_666_666L, 3_016_666_666L, 3_033_333_332L)))!!)
        assertEquals(2, line.intervals(10_000_000_000L).size)
    }

    @Test fun offBeatMarksTheGraph() {
        assertFalse(FrameMath.offBeat(33.3f, 16.6667f, 2))
        assertTrue(FrameMath.offBeat(50f, 16.6667f, 2))
        assertFalse(FrameMath.offBeat(50f, 0f, 2))
    }

    @Test fun pollsOftenEnoughToMissNothing() {
        assertEquals(2_000L, FrameMath.pollMs(0f))
        assertEquals(2_000L, FrameMath.pollMs(30f))
        // 127 frames at 60 fps last 2.1 s: poll at three quarters of that.
        assertEquals(1_587L, FrameMath.pollMs(60f))
        assertEquals(800L, FrameMath.pollMs(144f))
    }
}
