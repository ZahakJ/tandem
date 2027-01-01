package io.github.zahakj.tandem.data

/** By how much a picture is shrunk as it is read (inSampleSize). */
object Shrink {
    /** Most pixels a small picture is unpacked to: 16 MB. */
    private const val PIXELS = 4L * 1024 * 1024

    /**
     * [n], or more where a picture of [w] x [h] would still be larger than [most] pixels: a long strip has one short
     * side, which says nothing of how large it is.
     */
    fun held(w: Int, h: Int, n: Int, most: Long = PIXELS): Int {
        var by = n.coerceAtLeast(1)
        while (maxOf(1L, w.toLong() / by) * maxOf(1, h / by) > most) by *= 2
        return by
    }
}
