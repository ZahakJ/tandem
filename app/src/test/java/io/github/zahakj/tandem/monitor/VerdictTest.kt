package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Test

class VerdictTest {
    private val refresh = 16.6667f

    /** 17 fps on a 20 fps cadence (behind), or steady 30 fps (on target). */
    private val behind = FrameMath.stats(FloatArray(100) { if (it % 3 == 0) 66.667f else 50f }, refresh)!!
    private val onTarget = FrameMath.stats(FloatArray(90) { 33.333f }, refresh)!!

    private fun cores(vararg loads: Float) = loads.mapIndexed { i, l -> CoreNow(i, l, 2_000_000, 3_000_000, 3_000_000) }

    private fun judge(v: VerdictIn) = Verdicts.judge(v).kind

    @Test fun nothingToJudge() {
        assertEquals(VerdictKind.NoAccess, judge(VerdictIn(access = false, stats = null)))
        assertEquals(VerdictKind.Waiting, judge(VerdictIn(access = true, stats = null)))
        assertEquals(VerdictKind.Paused, judge(VerdictIn(access = true, stats = null, stale = true)))
        assertEquals(VerdictKind.Paused, judge(VerdictIn(access = true, stats = onTarget, stale = true)))
    }

    @Test fun heatComesFirst() {
        assertEquals(VerdictKind.Thermal, judge(VerdictIn(true, onTarget, thermalStatus = 2, gpuBusy = 99)))
        assertEquals(VerdictKind.Thermal, judge(VerdictIn(true, behind, gpuBusy = 97, gpuThermalLevel = 2, gpuMhz = 492)))
        // A GPU capped for heat but not full is not what holds the game back.
        assertEquals(VerdictKind.Waits, judge(VerdictIn(true, behind, gpuBusy = 40, gpuThermalLevel = 2, cores = cores(0.3f, 0.3f))))
    }

    @Test fun gpuBound() {
        val v = Verdicts.judge(VerdictIn(true, behind, gpuBusy = 98, gpuMhz = 680, gpuMaxMhz = 719, cores = cores(0.95f, 0.2f)))
        assertEquals(VerdictKind.GpuBound, v.kind)
        assertEquals(680, v.mhz)
        // Full while held far below its top: a power mode or a cap.
        assertEquals(VerdictKind.GpuHeldLow, judge(VerdictIn(true, behind, gpuBusy = 98, gpuMhz = 350, gpuMaxMhz = 719)))
    }

    @Test fun cpuBound() {
        val v = Verdicts.judge(VerdictIn(true, behind, gpuBusy = 60, cores = cores(0.2f, 0.3f, 0.1f, 0.25f, 0.2f, 0.1f, 0.3f, 0.97f)))
        assertEquals(VerdictKind.CpuSingle, v.kind)
        assertEquals(7, v.core)
        assertEquals(2f, v.ghz!!, 0.001f)
        assertEquals(VerdictKind.CpuAll, judge(VerdictIn(true, behind, gpuBusy = 60, cores = cores(0.85f, 0.9f, 0.8f, 0.82f))))
    }

    @Test fun memoryBeforeTheChips() {
        assertEquals(VerdictKind.Memory, judge(VerdictIn(true, behind, gpuBusy = 99, pressure = Pressure(30f, 8f))))
        assertEquals(VerdictKind.Memory, judge(VerdictIn(true, behind, memAvailable = 0.04f)))
        // Memory pressure while on target isn't the verdict.
        assertEquals(VerdictKind.Smooth, judge(VerdictIn(true, onTarget, pressure = Pressure(30f, 8f))))
    }

    @Test fun waitsWhenNothingIsFull() {
        assertEquals(VerdictKind.Waits, judge(VerdictIn(true, behind, gpuBusy = 55, cores = cores(0.5f, 0.4f, 0.3f))))
    }

    @Test fun pacing() {
        val uneven = FrameMath.stats(FloatArray(100) { if (it % 5 == 0) 50f else 33.333f }, refresh)!!
        assertEquals(VerdictKind.Uneven, judge(VerdictIn(true, uneven.copy(fps = 30f))))
        assertEquals(VerdictKind.Smooth, judge(VerdictIn(true, onTarget, gpuBusy = 99)))
    }

    @Test fun theGamesOwnCountWins() {
        // The display shows a steady 30 (each frame twice), but the game makes 17 of the 30 it aims at, GPU full.
        assertEquals(VerdictKind.GpuBound, judge(VerdictIn(true, onTarget, gameFps = 17f, gameTarget = 30f, gpuBusy = 97)))
        assertEquals(VerdictKind.Compiling, judge(VerdictIn(true, onTarget, gameFps = 12f, gameTarget = 30f, peanutsBottleneck = "COMPILING")))
        assertEquals(VerdictKind.Thermal, judge(VerdictIn(true, onTarget, gameFps = 29f, gameTarget = 30f, peanutsBottleneck = "THROTTLING")))
        // Its numbers alone, with no frames timed yet.
        assertEquals(VerdictKind.Smooth, judge(VerdictIn(true, null, gameFps = 30f, gameTarget = 30f)))
    }
}
