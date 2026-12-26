package io.github.zahakj.tandem.audio

/**
 * The music's volume on its way to what is wanted: it never jumps, so starting, stopping, ducking and changing songs
 * are all heard as a swell or a fade and never as a click. One per audio thread; [apply] allocates nothing.
 */
class Fade {
    /** The volume now, 0..1. Music begins from silence. */
    var gain = 0f
        private set

    /**
     * Scales [frames] stereo frames of [buf] in place, moving a little towards [want] with every frame, at a speed that
     * goes from silence to full volume in [seconds].
     */
    fun apply(buf: FloatArray, frames: Int, want: Float, seconds: Float, rate: Int) {
        val step = 1f / (seconds * rate)
        var g = gain
        var i = 0
        val end = frames * 2
        while (i < end) {
            if (g < want) g = minOf(want, g + step) else if (g > want) g = maxOf(want, g - step)
            buf[i] *= g; buf[i + 1] *= g
            i += 2
        }
        gain = g
    }
}
