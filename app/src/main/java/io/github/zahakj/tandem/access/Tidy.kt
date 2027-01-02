package io.github.zahakj.tandem.access

/**
 * When the helper (Helper.kt) gives back what its work left behind. Android lets a program of this kind pile up some
 * twenty megabytes before it cleans up by itself, and the handheld's own settings for that come after any limit its
 * start could name, so it has no smaller one. So it is done here: once it has been quiet for [QUIET_MS], also while a
 * program of its own still runs (the Monitor's shell), and under calls that never stop every [MOST_MS]. Plain, for tests.
 */
internal class Tidy {
    private var last = 0L
    private var first = -1L
    /** What was in use after the last time. */
    private var left = 0L

    /** Work was done at [now]. True when a look ([due]) has to be planned, in [QUIET_MS]: none is yet. */
    @Synchronized fun worked(now: Long): Boolean {
        last = now
        if (first >= 0) return false
        first = now
        return true
    }

    /** The look at [now]: null when it is time to clean up, else in how many milliseconds to look again. */
    @Synchronized fun due(now: Long): Long? {
        val wait = minOf(last + QUIET_MS, first + MOST_MS) - now
        if (first >= 0 && wait > 0) return wait
        first = -1
        return null
    }

    /** Whether cleaning up is worth its few milliseconds with [used] bytes in use. */
    @Synchronized fun worth(used: Long): Boolean = used - left >= LEAST

    @Synchronized fun done(used: Long) { left = used }

    companion object {
        const val QUIET_MS = 2_000L
        const val MOST_MS = 15_000L
        const val LEAST = 2L shl 20
    }
}
