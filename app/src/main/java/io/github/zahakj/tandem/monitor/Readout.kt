package io.github.zahakj.tandem.monitor

/*
 * The frame rate the panel leads with, held steady (pure, tested in ReadoutTest).
 *
 * Samples come and go: the game pauses a moment, a frame record arrives late, Peanuts+' file misses a beat. Shown raw,
 * the number and the whole page flipped between a game and no game. Instead the last real reading stays up, marked
 * stale, for as long as the same app is still in front; only another app in front (or Tandem's own) ends it. The game's
 * own count (Peanuts+) is kept for a while after its file goes quiet before the display's count takes over, so the
 * figure doesn't jump between the two.
 */

/** What the panel shows: the rate, whether the game counted it, and whether it is the last reading held over. */
data class Readout(val fps: Float, val game: Boolean, val stale: Boolean, val target: Float?)

class ReadoutHold(private val gameGraceMs: Long = 8_000) {
    private var last: Readout? = null
    private var lastPkg: String? = null
    private var lastGameAt = Long.MIN_VALUE / 2

    fun reset() { last = null; lastPkg = null; lastGameAt = Long.MIN_VALUE / 2 }

    /**
     * The next reading, from a sample at [now] (ms): [live] when frames are being timed now, [gameFps] / [displayFps]
     * the two counts (either may be missing), [target] the rate aimed at, [pkg] the app in front. Null: nothing to show.
     */
    fun next(live: Boolean, gameFps: Float?, displayFps: Float?, target: Float?, pkg: String?, now: Long): Readout? {
        if (pkg != null && lastPkg != null && pkg != lastPkg) reset()
        val held = last
        if (live && (gameFps != null || displayFps != null)) {
            val r = when {
                gameFps != null -> { lastGameAt = now; Readout(gameFps, true, false, target) }
                // The game's own count went quiet a moment ago: keep its last figure rather than jump to the display's.
                held != null && held.game && now - lastGameAt <= gameGraceMs -> held.copy(stale = true)
                else -> Readout(displayFps!!, false, false, target)
            }
            last = r
            if (pkg != null) lastPkg = pkg
            return r
        }
        val l = last ?: return null
        return l.copy(stale = true)
    }
}
