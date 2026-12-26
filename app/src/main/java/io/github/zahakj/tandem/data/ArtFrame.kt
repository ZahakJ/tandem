package io.github.zahakj.tandem.data

import kotlinx.serialization.Serializable
import java.io.File

/**
 * Which part of a picture a screen shows, chosen in the editor (ui/ArtFraming.kt): the point of the picture at the
 * middle of the screen ([x], [y], shares of the picture's own width and height) and how close it is ([zoom]: 1 just
 * fills the screen, less shows more of the picture, up to all of it). Kept in the picture's own proportions, so it
 * holds whatever size the picture is read at. No frame at all is Tandem's own crop.
 *
 * [bytes] is the picture file's length when it was framed: another picture saved over the same path is another
 * picture, and starts out automatic. 0 (a theme's own wallpaper) asks nothing.
 */
@Serializable
data class ArtFrame(val x: Float = 0.5f, val y: Float = 0.5f, val zoom: Float = 1f, val bytes: Long = 0) {
    /** Clamped to what the editor can make (a hand-edited or shared file can hold anything); null when it is no frame. */
    fun tidy(): ArtFrame? =
        if (!x.isFinite() || !y.isFinite() || !zoom.isFinite() || zoom <= 0f) null
        else copy(x = x.coerceIn(-FAR, 1f + FAR), y = y.coerceIn(-FAR, 1f + FAR), zoom = zoom.coerceIn(0.02f, Framing.MAX_ZOOM))

    /** Made for the picture now at [file]. */
    fun fits(file: File): Boolean = bytes == 0L || file.length() == bytes

    private companion object {
        /** A picture smaller than the screen can lie at the screen's edge, its middle then well outside the picture. */
        const val FAR = 30f
    }
}

/** The arithmetic of [ArtFrame]: a picture of one size on a screen of another. Any unit, so long as each pair shares one. */
object Framing {
    /** The closest a picture comes, over just filling the screen. */
    const val MAX_ZOOM = 4f

    /** Enlarged more than this, a picture looks soft (ui/ArtPick.kt's rule for the bottom screen). */
    const val SOFT = 1.5f

    /** Where a picture lies on the screen: its left and top edge and its size, in the screen's px. */
    data class Place(val left: Float, val top: Float, val width: Float, val height: Float) {
        /** It covers a screen of [w] x [h] edge to edge (half a px of rounding allowed). */
        fun covers(w: Float, h: Float): Boolean = left <= 0.5f && top <= 0.5f && left + width >= w - 0.5f && top + height >= h - 0.5f
    }

    /** How far a [pw] x [ph] picture is enlarged to just fill [w] x [h]. */
    fun cover(pw: Float, ph: Float, w: Float, h: Float): Float = maxOf(w / pw, h / ph)

    /** The zoom that shows all of the picture: 1 when it has the screen's own shape. */
    fun whole(pw: Float, ph: Float, w: Float, h: Float): Float = (minOf(w / pw, h / ph) / cover(pw, ph, w, h)).coerceAtMost(1f)

    /** One axis: where the picture (its size [d]) starts on a screen of [s] with its point [c] in the middle, never further than its edges allow. */
    private fun edge(d: Float, s: Float, c: Float): Float = (s / 2f - c * d).coerceIn(minOf(0f, s - d), maxOf(0f, s - d))

    /** Where [f] puts the picture. Larger than the screen it never shows an edge; smaller, it stays whole on it. */
    fun place(f: ArtFrame, pw: Float, ph: Float, w: Float, h: Float): Place {
        val k = cover(pw, ph, w, h) * f.zoom.coerceIn(0.02f, MAX_ZOOM)
        val dw = pw * k
        val dh = ph * k
        return Place(edge(dw, w, f.x), edge(dh, h, f.y), dw, dh)
    }

    /** The frame a picture lying at [p] on a [w] x [h] screen is seen through. */
    fun of(p: Place, pw: Float, ph: Float, w: Float, h: Float): ArtFrame =
        ArtFrame((w / 2f - p.left) / p.width, (h / 2f - p.top) / p.height, p.width / (pw * cover(pw, ph, w, h)))

    /** [f] with its middle and zoom brought to what it really shows, no less zoom than [least]. */
    fun settle(f: ArtFrame, pw: Float, ph: Float, w: Float, h: Float, least: Float): ArtFrame {
        val z = f.copy(zoom = f.zoom.coerceIn(least, MAX_ZOOM))
        val p = place(z, pw, ph, w, h)
        return z.copy(x = (w / 2f - p.left) / p.width, y = (h / 2f - p.top) / p.height)
    }

    /** The automatic crop as a frame: the picture filling the screen, its spare width and height shared out by the biases (-1 start, 1 end). */
    fun automatic(biasX: Float, biasY: Float, pw: Float, ph: Float, w: Float, h: Float): ArtFrame {
        val k = cover(pw, ph, w, h)
        return of(Place((w - pw * k) / 2f * (1f + biasX), (h - ph * k) / 2f * (1f + biasY), pw * k, ph * k), pw, ph, w, h)
    }

    /**
     * The part of the picture a screen of the shape [aspect] shows through [f], as shares of the picture (left, top,
     * right, bottom), cut off at its edges.
     */
    fun window(f: ArtFrame, pw: Float, ph: Float, aspect: Float): FloatArray {
        val p = place(f, pw, ph, aspect, 1f)
        return floatArrayOf(
            (-p.left / p.width).coerceIn(0f, 1f), (-p.top / p.height).coerceIn(0f, 1f),
            ((aspect - p.left) / p.width).coerceIn(0f, 1f), ((1f - p.top) / p.height).coerceIn(0f, 1f),
        )
    }

    /**
     * One step of the zoom from [from] to [to], stopping at just filling the screen on the way past: that is the place
     * most people want, whichever side they come from.
     */
    fun stop(from: Float, to: Float): Float = if ((from < 1f && to > 1f) || (from > 1f && to < 1f)) 1f else to
}
