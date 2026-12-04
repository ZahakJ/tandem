package io.github.zahakj.tandem.monitor

import kotlin.math.abs

/*
 * The rate a game aims at ("of 60"), held steady (pure, tested in TargetTest).
 *
 * It used to be read off the frames of the last three seconds: the display cadence most frames kept (FrameStats.target)
 * or Peanuts+' target_fps, which Peanuts+ itself guesses from the median frame time unless its frame step holds the
 * rate. Either way it followed the frame rate: a game presenting every refresh (interval 1, aiming at 60) that fell to
 * 25 fps on the GPU had most of its frames on screen for two refreshes, so the monitor said "25 of 30", on pace, when it
 * was well behind "of 60". The target is the game's beat, not how fast it manages to go, so:
 *
 *  - Said outright beats everything: a cap or swap interval the game's emulator reports (frames.json `cap_fps`, or
 *    `interval`, the Switch's present interval on its 60 Hz beat) is the target at once.
 *  - Otherwise it is inferred, and it only rises easily. A game running faster than its target proves a higher one: a
 *    rate above the target for [UP_MS] raises it to the lowest standard rate that holds it (60 for 52 fps).
 *  - It falls only to a lock: real frames sitting on a lower rate, within [LOCK_FPS] of it on average and nearly all of
 *    them ([LOCK_SHARE]) within [LOCK_MS_TOL] of its frame time, without a break. A game that never ran faster (a
 *    30 fps game from the start) locks in [LOCK_SHORT_MS]; one that has run above that rate since it was last set
 *    needs [LOCK_LONG_MS]. A struggling game wanders (25 fps on a 60 Hz panel is frames of two and three refreshes):
 *    it never locks, so it stays "25 of 60".
 *  - It starts at the panel's rate up to 60 (what a Switch game and most Android games aim at), so a game that starts
 *    slow reads behind, not on pace; a real 30 fps game locks to 30 within seconds.
 *  - Frame generation: everything is in real frames (the game's own frame times, never the display's, which hold
 *    made-up frames), so the target is what real frames aim at.
 *  - Another app, or a long stop (a new game in the same emulator), starts again.
 */

class TargetTracker {
    /** The target now (frames a second), null until the first frame rate. */
    var target: Float? = null
        private set
    /** The highest frame rate held for [UP_MS] since the target last fell: a lock below it needs [LOCK_LONG_MS]. */
    private var peak = 0f
    private val recent = ArrayDeque<Pair<Long, Float>>()
    private var upRate = 0f
    private var upSince = -1L
    private var lockRate = 0f
    private var lockSince = -1L
    private var staleSince = -1L

    fun reset() {
        target = null; peak = 0f; recent.clear(); upRate = 0f; upSince = -1L; lockRate = 0f; lockSince = -1L; staleSince = -1L
    }

    /**
     * One sample at [nowMs]: [fps] the real frame rate (null: none now), [ms] real frame times (ms) to look for a lock
     * in (the game's own, or the display's when they are the game's: no frame generation), [refreshHz] the panel's
     * rate (0: unknown), [said] a target the game's emulator states outright, [hint] one it guessed (Peanuts+'
     * target_fps: used for a lock only when there are no frame times to check), [stale] frames have stopped.
     */
    fun next(nowMs: Long, fps: Float?, ms: FloatArray?, refreshHz: Float, said: Float? = null, hint: Float? = null, stale: Boolean = false): Float? {
        if (stale || fps == null || !(fps > 0f)) {
            if (staleSince < 0) staleSince = nowMs
            if (nowMs - staleSince >= FORGET_MS) reset()
            upSince = -1L; lockSince = -1L; recent.clear()
            return target
        }
        staleSince = -1L
        if (said != null && said > 0f) {
            target = said
            upSince = -1L; lockSince = -1L
            return target
        }
        // The rate held for UP_MS: the lowest sample over that span.
        recent.addLast(nowMs to fps)
        while (recent.size > 1 && nowMs - recent[1].first >= UP_MS) recent.removeFirst()
        if (nowMs - recent.first().first >= UP_MS) peak = maxOf(peak, recent.minOf { it.second })

        val rates = ladder(refreshHz)
        val up = holds(fps, rates)
        val cur = target ?: maxOf(start(refreshHz), up).also { target = it }
        // Up: faster than the target for a while proves a higher one.
        if (up > cur * 1.001f) {
            if (upSince < 0 || abs(upRate - up) > 0.5f) { upSince = nowMs; upRate = up }
            if (nowMs - upSince >= UP_MS) { target = up; upSince = -1L; lockSince = -1L }
            return target
        }
        upSince = -1L
        // Down: only to a lock, held without a break.
        val lock = lock(fps, ms, rates)
            ?: hint?.takeIf { ms == null || ms.size < LOCK_MIN_FRAMES }?.let { h -> rates.firstOrNull { abs(it - h) < 0.5f && abs(fps - it) <= it * LOCK_FPS } }
        if (lock == null || lock >= cur * 0.999f) { lockSince = -1L; return target }
        if (lockSince < 0 || abs(lockRate - lock) > 0.5f) { lockSince = nowMs; lockRate = lock }
        val need = if (peak > lock * (1f + OVER)) LOCK_LONG_MS else LOCK_SHORT_MS
        if (nowMs - lockSince >= need) { target = lock; peak = 0f; recent.clear(); lockSince = -1L }
        return target
    }

    companion object {
        /** Faster than the target this long: it rises. */
        const val UP_MS = 2_000L
        /** A lock this long brings a target down that the game never ran above. */
        const val LOCK_SHORT_MS = 3_000L
        /** And this long when it did run above it (a struggling 60 fps game that happens to sit near 30). */
        const val LOCK_LONG_MS = 20_000L
        /** Stopped this long: another game may come next, start again. */
        const val FORGET_MS = 20_000L
        /** A lock: the rate within this share of a standard rate… */
        const val LOCK_FPS = 0.05f
        /** …and this share of the frame times within [LOCK_MS_TOL] of its frame time. */
        const val LOCK_SHARE = 0.9f
        const val LOCK_MS_TOL = 0.1f
        const val LOCK_MIN_FRAMES = 20
        /** A rate within this share above a standard rate still aims at it (timing noise). */
        const val OVER = 0.06f

        /** The rates a game aims at on a panel of [refreshHz]: whole divisions of it, and the Switch's 60, 30 and 20. */
        fun ladder(refreshHz: Float): List<Float> {
            val out = sortedSetOf(60f, 30f, 20f)
            if (refreshHz > 1f) {
                out.removeAll { it > refreshHz * 1.02f }
                for (k in 1..6) {
                    val r = refreshHz / k
                    // 59.9 Hz is the Switch's 60: one rate, not two a hair apart.
                    if (r >= 15f && out.none { abs(it - r) <= it * 0.02f }) out += Math.round(r * 10f) / 10f
                }
            }
            return out.toList()
        }

        /** Where a game's target starts: the panel's rate up to 60 (60 when not known). */
        fun start(refreshHz: Float): Float = if (refreshHz > 1f && refreshHz < 60f * 0.98f) refreshHz else 60f

        /** The lowest rate of [rates] that [fps] doesn't run above (the highest when it runs above them all). */
        fun holds(fps: Float, rates: List<Float>): Float = rates.firstOrNull { fps <= it * (1f + OVER) } ?: rates.last()

        /** The rate [ms] (real frame times) are locked to, if any: [fps] on it and nearly every frame at its time. */
        fun lock(fps: Float, ms: FloatArray?, rates: List<Float>): Float? {
            if (ms == null || ms.size < LOCK_MIN_FRAMES) return null
            for (r in rates) {
                if (abs(fps - r) > r * LOCK_FPS) continue
                val want = 1000f / r
                val on = ms.count { abs(it - want) <= want * LOCK_MS_TOL }
                if (on >= ms.size * LOCK_SHARE) return r
            }
            return null
        }

        /** A target said outright: [capFps] (the game's own rate, a cap or its present interval's), else 60 / [interval]. */
        fun said(capFps: Float?, interval: Int?): Float? =
            capFps?.takeIf { it > 0f } ?: interval?.takeIf { it in 1..4 }?.let { 60f / it }
    }
}
