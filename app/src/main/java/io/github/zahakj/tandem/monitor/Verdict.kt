package io.github.zahakj.tandem.monitor

/*
 * The monitor's one-line verdict (pure, tested in VerdictTest): why the game runs as it does, from what was measured.
 * The order is the order of causes: heat cuts every clock, so it comes first; then, only while the game is behind its
 * cadence (FrameStats.behind), memory, the GPU and the CPU; then pacing for a game that keeps its rate but not its rhythm.
 * Peanuts+ knows its own bottleneck (shader compiles, say) better than any outside reading, so its word wins there.
 */

enum class VerdictKind {
    /** No Shizuku: no frames, no GPU or CPU to judge by. */
    NoAccess,
    /** Frames are being read; not enough yet. */
    Waiting,
    /** The game stopped presenting (paused, or a still menu). */
    Paused,
    Thermal,
    Memory,
    /** Peanuts+ says it builds shaders. */
    Compiling,
    GpuBound,
    /** The GPU is full while its clock is held well under its top (a power mode, or a cap). */
    GpuHeldLow,
    CpuSingle,
    CpuAll,
    /** Behind, with neither the GPU nor the CPU full: it waits on something (sync, loading, the emulator's own pacing). */
    Waits,
    Uneven,
    Smooth,
}

data class Verdict(val kind: VerdictKind, val mhz: Int? = null, val core: Int? = null, val ghz: Float? = null, val fps: Float? = null)

data class VerdictIn(
    val access: Boolean,
    val stats: FrameStats?,
    /** No new frame for a while. */
    val stale: Boolean = false,
    /** The game's own rate and target (Peanuts+), when known: they beat the display's. */
    val gameFps: Float? = null,
    val gameTarget: Float? = null,
    val gpuBusy: Int? = null,
    val gpuMhz: Int? = null,
    val gpuMaxMhz: Int? = null,
    /** kgsl's thermal_pwrlevel: above 0 the GPU's top clocks are cut for heat. */
    val gpuThermalLevel: Int? = null,
    val cores: List<CoreNow> = emptyList(),
    /** PowerManager's thermal status (0 none … 6 shutdown), -1 unknown. */
    val thermalStatus: Int = -1,
    val pressure: Pressure? = null,
    val memAvailable: Float? = null,
    val peanutsBottleneck: String? = null,
)

object Verdicts {
    const val GPU_FULL = 90
    const val CORE_FULL = 0.9f
    const val ALL_FULL = 0.8f

    fun judge(v: VerdictIn): Verdict {
        val s = v.stats
        val fps = v.gameFps ?: s?.fps
        if (s == null && v.gameFps == null) {
            return Verdict(if (!v.access) VerdictKind.NoAccess else if (v.stale) VerdictKind.Paused else VerdictKind.Waiting)
        }
        if (v.stale) return Verdict(VerdictKind.Paused)
        val target = v.gameTarget ?: s?.target
        val behind = if (v.gameFps != null && target != null && target > 0f) v.gameFps < target * 0.93f else s?.behind == true
        val peanuts = v.peanutsBottleneck?.uppercase()
        if (v.thermalStatus >= 2 || peanuts == "THROTTLING" || (behind && (v.gpuThermalLevel ?: 0) > 0 && (v.gpuBusy ?: 0) >= GPU_FULL)) {
            return Verdict(VerdictKind.Thermal, mhz = v.gpuMhz, fps = fps)
        }
        if (behind) {
            when (peanuts) {
                "COMPILING" -> return Verdict(VerdictKind.Compiling, fps = fps)
                "MEMORY" -> return Verdict(VerdictKind.Memory, fps = fps)
                "GPU-BOUND", "GPU_BOUND" -> return gpu(v, fps)
                "CPU-BOUND", "CPU_BOUND" -> return cpu(v, fps) ?: Verdict(VerdictKind.CpuAll, fps = fps)
            }
            val p = v.pressure
            if ((p != null && (p.full10 >= 5f || p.some10 >= 25f)) || (v.memAvailable != null && v.memAvailable < 0.06f)) {
                return Verdict(VerdictKind.Memory, fps = fps)
            }
            if ((v.gpuBusy ?: 0) >= GPU_FULL) return gpu(v, fps)
            cpu(v, fps)?.let { return it }
            return Verdict(VerdictKind.Waits, fps = fps)
        }
        if (s != null && (s.offCadence >= 0.15f || s.stutters >= 2)) return Verdict(VerdictKind.Uneven, fps = fps)
        return Verdict(VerdictKind.Smooth, fps = fps)
    }

    private fun gpu(v: VerdictIn, fps: Float?): Verdict {
        val mhz = v.gpuMhz
        val max = v.gpuMaxMhz
        val low = mhz != null && max != null && max > 0 && mhz < max * 0.8f
        return Verdict(if (low) VerdictKind.GpuHeldLow else VerdictKind.GpuBound, mhz = mhz, fps = fps)
    }

    /** One core full while the rest idle along (a game's main thread), or all of them busy; null when neither. */
    private fun cpu(v: VerdictIn, fps: Float?): Verdict? {
        if (v.cores.isEmpty()) return null
        val top = v.cores.maxBy { it.load }
        val others = v.cores.filter { it !== top }
        val rest = if (others.isEmpty()) 0f else others.map { it.load }.average().toFloat()
        if (top.load >= CORE_FULL && rest < 0.6f) return Verdict(VerdictKind.CpuSingle, core = top.id, ghz = top.khz?.let { it / 1e6f }, fps = fps)
        if (v.cores.map { it.load }.average() >= ALL_FULL) return Verdict(VerdictKind.CpuAll, fps = fps)
        return null
    }
}
