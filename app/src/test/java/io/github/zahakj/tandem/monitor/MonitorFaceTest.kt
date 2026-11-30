package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonitorFaceTest {
    @Test fun warmthFromTheHottestZone() {
        assertNull(Warmth.of(null))
        assertEquals(Warmth.Cool, Warmth.of(47f))
        assertEquals(Warmth.Warm, Warmth.of(60f))
        assertEquals(Warmth.Hot, Warmth.of(80f))
    }

    @Test fun pipsFaceFollowsTheNumbers() {
        assertEquals(PipFace.Sleepy, PipFace.of(timing = false, VerdictKind.Smooth, Warmth.Cool))
        assertEquals(PipFace.Happy, PipFace.of(timing = true, VerdictKind.Smooth, Warmth.Cool))
        assertEquals(PipFace.Focused, PipFace.of(timing = true, VerdictKind.GpuBound, Warmth.Warm))
        assertEquals(PipFace.Focused, PipFace.of(timing = true, VerdictKind.CpuSingle, null))
        // Heat wins over what holds the game back.
        assertEquals(PipFace.Warm, PipFace.of(timing = true, VerdictKind.GpuBound, Warmth.Hot))
        assertEquals(PipFace.Warm, PipFace.of(timing = true, VerdictKind.Thermal, Warmth.Warm))
        assertEquals(PipFace.Worried, PipFace.of(timing = true, VerdictKind.Memory, Warmth.Cool))
        assertEquals(PipFace.Worried, PipFace.of(timing = true, VerdictKind.Uneven, Warmth.Cool))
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
