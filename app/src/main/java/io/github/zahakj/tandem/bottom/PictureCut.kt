package io.github.zahakj.tandem.bottom

import io.github.zahakj.tandem.data.ArtFrame
import io.github.zahakj.tandem.data.Framing
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * A picture passed on is cut to what is seen of it: what lies outside its frame stays with the player. A picture shown
 * in several places keeps all that is seen in any of them. Pure: no Android, no files.
 */
object PictureCut {
    /** The part of a picture that goes, as shares of its width and height. */
    data class Part(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        /** That part of a [w] x [h] picture in whole pixels, never less than one: x, y, width, height. */
        fun of(w: Int, h: Int): List<Int> {
            val x = floor(left * w + 0.01f).toInt().coerceIn(0, w - 1)
            val y = floor(top * h + 0.01f).toInt().coerceIn(0, h - 1)
            return listOf(x, y, ceil(right * w - 0.01f).toInt().coerceIn(x + 1, w) - x, ceil(bottom * h - 0.01f).toInt().coerceIn(y + 1, h) - y)
        }
        /** All of the picture, or so nearly that there is nothing to cut. */
        val whole: Boolean get() = left <= NONE && top <= NONE && right >= 1f - NONE && bottom >= 1f - NONE
    }

    private const val NONE = 0.004f

    /** A place a picture is seen in: its shape, and the frame it is seen through. */
    private class Seen(val aspect: Float, val frame: ArtFrame)

    /** The shape of a piece of [w] x [h] squares, the gaps between them included. */
    private fun shape(w: Int, h: Int): Float = (84f * w + 7f * (w - 1)) / (84f * h + 7f * (h - 1))

    private fun frame(f: List<Float>?): ArtFrame = f?.takeIf { it.size == 3 }?.let { ArtFrame(it[0], it[1], it[2]).tidy() } ?: ArtFrame()

    /** Where every piece of [c] lies, on its pages and in its groups. */
    private fun lying(c: BottomShare.Content): List<Piece> = c.setup?.pages.orEmpty().flatMap { it.pieces } + c.pieces.flatMap { OwnMake.group(it) }

    private fun spots(c: BottomShare.Content, id: String): List<Float> {
        val all = lying(c).filter { it.kind == OwnMake.kindId(id) }.map { shape(it.w, it.h) }.distinct()
        return all.ifEmpty { OwnMake.squares(OwnKinds.PICTURE).let { (w, h) -> listOf(shape(w, h)) } }
    }

    private fun seen(c: BottomShare.Content, screen: Float): Map<String, List<Seen>> {
        val out = LinkedHashMap<String, ArrayList<Seen>>()
        fun add(id: String?, s: Seen) { if (id != null) out.getOrPut(id) { ArrayList() } += s }
        c.setup?.background?.let { b -> add(b.picture, Seen(screen, frame(b.frame))) }
        for (p in c.pieces) OwnMake.picture(p)?.let { (of, _, f) -> spots(c, p.id).forEach { add(of, Seen(it, frame(f))) } }
        for (p in lying(c)) if (p.kind == Kinds.PICTURE) add(p.dial("of")?.takeIf { it != "art" && it != "box" }, Seen(shape(p.w, p.h), ArtFrame()))
        return out
    }

    /** What is seen of each picture of [c] that isn't seen whole, on a bottom screen of the shape [screen]. [size]: a picture's width and height; null: it can't be read. */
    fun parts(c: BottomShare.Content, screen: Float, size: (String) -> Pair<Int, Int>?): Map<String, Part> = seen(c, screen).mapNotNull { (id, places) ->
        val (w, h) = size(id) ?: return@mapNotNull null
        val each = places.map { Framing.window(it.frame, w.toFloat(), h.toFloat(), it.aspect) }
        // On the picture's own pixels, so the frame it gets fits what is really cut.
        val (x, y, pw, ph) = Part(each.minOf { it[0] }, each.minOf { it[1] }, each.maxOf { it[2] }, each.maxOf { it[3] }).of(w, h)
        (id to Part(x / w.toFloat(), y / h.toFloat(), (x + pw) / w.toFloat(), (y + ph) / h.toFloat())).takeIf { !it.second.whole }
    }.toMap()

    /** [f] on the picture once it is cut to [part]: the same is seen in a place of the shape [aspect]. Null: it just fills it. */
    fun after(f: List<Float>?, part: Part, w: Int, h: Int, aspect: Float): List<Float>? {
        val at = Framing.place(frame(f), w.toFloat(), h.toFloat(), aspect, 1f)
        val cw = part.right - part.left
        val ch = part.bottom - part.top
        val now = Framing.of(Framing.Place(at.left + part.left * at.width, at.top + part.top * at.height, at.width * cw, at.height * ch), w * cw, h * ch, aspect, 1f)
        return if (abs(now.x - 0.5f) < 0.02f && abs(now.y - 0.5f) < 0.02f && abs(now.zoom - 1f) < 0.02f) null else listOf(now.x, now.y, now.zoom)
    }

    /** [c] with every frame made to fit its picture cut to [parts]. */
    fun fitted(c: BottomShare.Content, parts: Map<String, Part>, screen: Float, size: (String) -> Pair<Int, Int>?): BottomShare.Content {
        if (parts.isEmpty()) return c
        fun again(id: String?, f: List<Float>?, aspect: Float): List<Float>? {
            val part = parts[id ?: return f] ?: return f
            val (w, h) = size(id) ?: return f
            return after(f, part, w, h, aspect)
        }
        return c.copy(
            setup = c.setup?.let { s -> s.copy(background = s.background?.let { b -> b.copy(frame = again(b.picture, b.frame, screen)) }) },
            pieces = c.pieces.map { p -> OwnMake.picture(p)?.let { (of, gif, f) -> OwnMake.picture(p, of, gif, again(of, f, spots(c, p.id).first())) } ?: p },
        )
    }
}
