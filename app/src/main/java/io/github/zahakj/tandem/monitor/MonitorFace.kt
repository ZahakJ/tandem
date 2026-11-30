package io.github.zahakj.tandem.monitor

import android.content.Context

/*
 * What the monitor page says about the game at a glance: how warm the handheld is, how Pip looks about it, and which
 * game is playing (the bottom-screen companion's record). The judgements are plain functions (MonitorFaceTest).
 */

/** The handheld's warmth, from its hottest CPU or GPU zone. */
enum class Warmth { Cool, Warm, Hot;

    companion object {
        const val WARM_C = 60f
        const val HOT_C = 80f

        fun of(celsius: Float?): Warmth? = when {
            celsius == null -> null
            celsius >= HOT_C -> Hot
            celsius >= WARM_C -> Warm
            else -> Cool
        }
    }
}

/** Pip on the monitor: its face follows what the numbers say. */
enum class PipFace { Happy, Focused, Warm, Worried, Sleepy;

    companion object {
        /**
         * Sleepy with no game being timed; warm when the handheld runs hot or throttles; worried when memory runs out
         * or the pacing is uneven; focused when the GPU or CPU is the limit (or shaders build); happy on pace.
         */
        fun of(timing: Boolean, verdict: VerdictKind, warmth: Warmth?): PipFace = when {
            !timing -> Sleepy
            warmth == Warmth.Hot || verdict == VerdictKind.Thermal -> Warm
            verdict == VerdictKind.Memory || verdict == VerdictKind.Uneven -> Worried
            verdict in setOf(VerdictKind.GpuBound, VerdictKind.GpuHeldLow, VerdictKind.CpuSingle, VerdictKind.CpuAll, VerdictKind.Compiling, VerdictKind.Waits) -> Focused
            else -> Happy
        }
    }
}

/** The game on the bottom screen's companion: its title, cover and when it started. */
data class NowPlaying(val title: String, val box: String?, val pkg: String?, val start: Long, val earlier: Long) {
    /** How long this run has gone, in ms, at [now]. */
    fun played(now: Long): Long = (now - start).coerceAtLeast(0) + earlier

    companion object {
        /**
         * The companion's record (CompanionRestore, written by Tandem's process), read afresh each time: it changes in
         * the other process. Null when no game is playing.
         */
        @Suppress("DEPRECATION")
        fun read(ctx: Context): NowPlaying? = runCatching {
            val p = ctx.getSharedPreferences("companion", Context.MODE_MULTI_PROCESS)
            p.getString("key", null) ?: return null
            NowPlaying(p.getString("title", null).orEmpty(), p.getString("box", null), p.getString("pkg", null), p.getLong("start", 0L), p.getLong("earlier", 0L))
        }.getOrNull()

        /** "5:50", "1:02:07", and past a day "28d 21h" (the handheld's uptime): a run's length. */
        fun clock(ms: Long): String {
            val s = ms / 1000
            val h = s / 3600
            if (h >= 24) return String.format(java.util.Locale.ROOT, "%dd %dh", h / 24, h % 24)
            val m = (s % 3600) / 60
            val sec = s % 60
            return if (h > 0) String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, sec) else String.format(java.util.Locale.ROOT, "%d:%02d", m, sec)
        }
    }
}
