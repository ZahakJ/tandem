package io.github.zahakj.tandem.audio

import kotlin.math.abs

/**
 * A short tune laid over the music: the music steps back a little before the first note, goes on playing under the
 * tune, and comes up again while the last notes ring. Nothing stops, so there is no gap and nothing to click.
 * One per audio thread; the tune is made elsewhere ([Player] sets its instruments up) and [mix] allocates nothing.
 */
class Over(private val rate: Int, private val most: Int) {
    private val own = FloatArray(most * 2)
    private var tune: Player? = null
    private var wait = 0
    /** How far the music has stepped back: 0 not at all, 1 all the way to [LOW]. */
    private var back = 0f

    /** The tune or its tail is heard, or the music isn't all the way back yet. */
    val busy: Boolean get() = tune != null || back > 0f

    /** The tune hasn't rung out yet. */
    val rings: Boolean get() = tune != null
    /** It hasn't even played all its notes. */
    val cut: Boolean get() = tune?.finished == false

    /** Lays [p] over the music, its first note [after] frames from now. */
    fun start(p: Player, after: Int) { tune = p; wait = after }

    /** The music changes or sleeps: the tune was for what played then. Only while nothing is heard. */
    fun clear() { tune = null; back = 0f }

    /** Steps [buf]'s music back and adds the tune: [frames] stereo frames, at most what this was made for. */
    fun mix(buf: FloatArray, frames: Int) {
        if (!busy) return
        val p = tune
        val down = p != null && !p.finished && wait <= DOWN * rate
        val step = if (down) 1f / (DOWN * rate) else -1f / (UP * rate)
        var b = back
        for (i in 0 until frames) {
            b = (b + step).coerceIn(0f, 1f)
            val g = 1f - (1f - LOW) * b * b * (3f - 2f * b)
            buf[i * 2] *= g; buf[i * 2 + 1] *= g
        }
        back = b
        if (p == null) return
        val skip = minOf(wait, frames)
        wait -= skip
        val n = frames - skip
        if (n == 0) return
        p.render(own, n)
        var peak = 0f
        for (i in 0 until n * 2) { val x = own[i]; buf[skip * 2 + i] += x; if (abs(x) > peak) peak = abs(x) }
        // Rung out: what is left is far below anything that can be heard.
        if (p.finished && peak < SILENT) tune = null
    }

    companion object {
        /** The music's level under the tune (4 dB down). */
        const val LOW = 0.63f
        /** Seconds to step back, and to come up again. */
        const val DOWN = 0.35f
        const val UP = 1.8f
        /** 70 dB under full scale, and the music plays on over it. */
        internal const val SILENT = 3e-4f

        /** Frames until the tune starts over [music]: a moment for the news' own sound, then the next beat of the groove. */
        fun lead(music: Player): Int = music.toBeat((LEAD * music.rate).toInt(), if (music.song.bpm < 80) 2.0 else 4.0)
        private const val LEAD = 0.4
    }
}
