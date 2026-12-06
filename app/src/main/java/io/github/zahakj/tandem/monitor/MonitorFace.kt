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

        /** How far back below a line the heat must go before the chip steps down again. */
        const val HYSTERESIS_C = 3f

        /**
         * [of], but sticky: from [before], it steps up at the line as [of] does and down only [HYSTERESIS_C] below
         * it, so a zone hovering at 60 or 80 °C doesn't flip the chip every second.
         */
        fun held(celsius: Float?, before: Warmth?): Warmth? {
            val now = of(celsius) ?: return null
            if (before == null || now >= before) return now
            val c = celsius ?: return now
            return when (before) {
                Hot -> if (c >= HOT_C - HYSTERESIS_C) Hot else if (c >= WARM_C - HYSTERESIS_C) Warm else Cool
                Warm -> if (c >= WARM_C - HYSTERESIS_C) Warm else Cool
                Cool -> now
            }
        }
    }
}

/*
 * Pip's face, and why it changes so seldom (MonitorFaceTest).
 *
 * It used to follow each second's verdict, and the verdict changes with every wobble of the frame rate: Pip pulled a
 * new face every few seconds, and the faces meant nothing. Now its face says one thing, how the game feels to play,
 * in four moods ([PipMood]), and it changes only when that really changed:
 *
 *  - Each sample (about a second) gives the pace, real frames over the target, and whether frames hitched (stutters,
 *    or a rhythm well off the beat). Pip looks at the last [MoodHold.WINDOW_MS]: the median pace (one slow second
 *    doesn't move it, a real drop moves it at once, not through the moods between) and the share of hitching samples.
 *  - Each mood has a band with a gap to the next ([MoodHold.mood]): it is entered past one edge and left only past
 *    the other, so a game hovering at a threshold keeps its face.
 *  - A new mood must hold for [MoodHold.SUSTAIN_MS] and the old face must have shown for [MoodHold.MIN_MS] before it
 *    changes. Waking up when a game starts needs only the first.
 *  - Heat (Warm) is the one other face: the hottest zone at [Warmth.HOT_C] or Android saying it throttles, gone below
 *    [MoodHold.COOL_C]. Sleepy: no game is timed.
 */

/** How the game feels: on pace and even; a little behind; well behind; on pace but hitching. */
enum class PipMood { Smooth, Ok, Struggling, Stuttering }

/** Pip on the monitor: its face follows the mood (MoodHold), not each second's numbers. */
enum class PipFace { Happy, Focused, Warm, Worried, Shaky, Sleepy;

    companion object {
        fun of(mood: PipMood): PipFace = when (mood) {
            PipMood.Smooth -> Happy
            PipMood.Ok -> Focused
            PipMood.Struggling -> Worried
            PipMood.Stuttering -> Shaky
        }

        /** One sample's face, unheld (the screenshots, a snapshot without a sampler): sleepy, warm, else the mood. */
        fun of(timing: Boolean, mood: PipMood, warmth: Warmth?, thermal: Boolean = false): PipFace = when {
            !timing -> Sleepy
            warmth == Warmth.Hot || thermal -> Warm
            else -> of(mood)
        }
    }
}

/** Pip's face over time: a smoothed, banded mood that changes only on a sustained shift (see above). */
class MoodHold {
    private class Sample(val at: Long, val pace: Float, val hitch: Boolean)

    private val window = ArrayDeque<Sample>()
    /** The face shown, and since when. */
    var face: PipFace? = null
        private set
    private var mood: PipMood = PipMood.Smooth
    private var since = 0L
    private var hot = false
    private var next: PipFace? = null
    private var nextSince = 0L

    fun reset() { window.clear(); face = null; mood = PipMood.Smooth; since = 0L; hot = false; next = null; nextSince = 0L }

    /**
     * One sample at [nowMs]: [timing] a game's frames are being timed now; [fps] its real rate against [target];
     * [hitch] it stuttered or lost its rhythm; [celsius] the hottest zone; [thermal] Android or the GPU say it throttles.
     */
    fun next(nowMs: Long, timing: Boolean, fps: Float?, target: Float?, hitch: Boolean, celsius: Float? = null, thermal: Boolean = false): PipFace {
        while (window.isNotEmpty() && nowMs - window.first().at > WINDOW_MS) window.removeFirst()
        if (timing && fps != null) window.addLast(Sample(nowMs, if (target != null && target > 0f) fps / target else 1f, hitch))
        hot = thermal || (celsius != null && (celsius >= Warmth.HOT_C || (hot && celsius >= COOL_C)))
        val want = when {
            !timing || window.isEmpty() -> PipFace.Sleepy
            hot -> PipFace.Warm
            else -> PipFace.of(mood(mood(), pace(), hitches()))
        }
        val shown = face
        if (shown == null) return commit(want, nowMs)
        if (want == shown) { next = null; return shown }
        if (want != next) { next = want; nextSince = nowMs }
        val held = nowMs - nextSince >= SUSTAIN_MS
        val long = shown == PipFace.Sleepy || nowMs - since >= MIN_MS
        return if (held && long) commit(want, nowMs) else shown
    }

    private fun commit(f: PipFace, nowMs: Long): PipFace {
        face = f; since = nowMs; next = null
        moodOf(f)?.let { mood = it }
        return f
    }

    private fun moodOf(f: PipFace): PipMood? = when (f) {
        PipFace.Happy -> PipMood.Smooth
        PipFace.Focused -> PipMood.Ok
        PipFace.Worried -> PipMood.Struggling
        PipFace.Shaky -> PipMood.Stuttering
        else -> null
    }

    /** The mood shown last (Smooth before any). */
    private fun mood(): PipMood = mood

    /** The median pace over the window. */
    private fun pace(): Float {
        val p = window.map { it.pace }.sorted()
        return if (p.isEmpty()) 1f else if (p.size % 2 == 1) p[p.size / 2] else (p[p.size / 2 - 1] + p[p.size / 2]) / 2f
    }

    private fun hitches(): Float = if (window.isEmpty()) 0f else window.count { it.hitch }.toFloat() / window.size

    companion object {
        /** The span the mood is judged over. */
        const val WINDOW_MS = 6_000L
        /** A new mood must hold this long… */
        const val SUSTAIN_MS = 4_000L
        /** …and a face shows at least this long. */
        const val MIN_MS = 9_000L
        /** Hot leaves below this (it comes at Warmth.HOT_C). */
        const val COOL_C = 76f

        /**
         * The mood for a median [pace] (real fps over the target) and a [hitches] share, from the mood [now]: each band is
         * entered past one edge and left past another, so a game at an edge keeps its mood.
         *  - Struggling: below 80 % of the target, until back above 85 %.
         *  - Stuttering: half the samples hitch, until fewer than a quarter do.
         *  - OK: below 93 %, until back to 96 %.
         *  - Smooth: the rest.
         */
        fun mood(now: PipMood, pace: Float, hitches: Float): PipMood = when {
            pace < (if (now == PipMood.Struggling) 0.85f else 0.80f) -> PipMood.Struggling
            hitches >= (if (now == PipMood.Stuttering) 0.25f else 0.5f) -> PipMood.Stuttering
            pace < (if (now == PipMood.Ok || now == PipMood.Struggling) 0.96f else 0.93f) -> PipMood.Ok
            else -> PipMood.Smooth
        }

        /** One sample's mood, unheld (the screenshots): [fps] against [target], [hitch] as above. */
        fun instant(fps: Float?, target: Float?, hitch: Boolean): PipMood =
            mood(PipMood.Smooth, if (fps != null && target != null && target > 0f) fps / target else 1f, if (hitch) 1f else 0f)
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
            if (h >= 24) return if (io.github.zahakj.tandem.Tx.ready) io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.monitor_hub_days_hours, (h / 24).toInt(), (h % 24).toInt())
                else String.format(java.util.Locale.ROOT, "%dd %dh", h / 24, h % 24)
            val m = (s % 3600) / 60
            val sec = s % 60
            return if (h > 0) String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, sec) else String.format(java.util.Locale.ROOT, "%d:%02d", m, sec)
        }
    }
}
