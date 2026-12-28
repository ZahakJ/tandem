package io.github.zahakj.tandem.data

import java.io.ByteArrayOutputStream

/**
 * Moving WebP pictures: made from still ones, and one from somewhere else read, checked and written again with nothing
 * in it but its frames. Android writes still WebP only; a moving one is those stills' own data in a small container
 * (RIFF: VP8X, ANIM, then an ANMF for each frame). Plain Kotlin, no Android.
 */
object WebpAnim {
    /** One frame: its size, how long it shows in ms, and its picture data (ALPH, VP8, VP8L chunks) as it is in a file. */
    class Frame(val width: Int, val height: Int, val ms: Int, val data: ByteArray, val x: Int = 0, val y: Int = 0, val flags: Int = NO_BLEND)

    class Moving(val width: Int, val height: Int, val frames: List<Frame>) { val ms: Long get() = frames.sumOf { it.ms.toLong() } }

    /** The frame replaces what was there instead of lying over it. */
    private const val NO_BLEND = 2
    /** A shorter time is shown as this long by every player, so it is said so: a frame never flashes by, or spins. */
    private const val LEAST_MS = 20

    private fun u24(b: ByteArray, i: Int) = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8) or ((b[i + 2].toInt() and 0xFF) shl 16)
    private fun u32(b: ByteArray, i: Int): Long = u24(b, i).toLong() or ((b[i + 3].toLong() and 0xFF) shl 24)

    /** The chunks of [b] between [from] and [to]: each name with where its data starts and how long it is. Null when they don't add up. */
    private fun chunks(b: ByteArray, from: Int, to: Int): List<Triple<String, Int, Int>>? {
        val out = ArrayList<Triple<String, Int, Int>>()
        var i = from
        while (i < to) {
            if (i + 8 > to || out.size > 4000) return null
            val n = u32(b, i + 4)
            if (n > to - i - 8) return null
            out += Triple(String(b, i, 4, Charsets.ISO_8859_1), i + 8, n.toInt())
            i += 8 + n.toInt() + (n.toInt() and 1)
        }
        return out
    }

    private fun whole(b: ByteArray): Boolean = b.size >= 20 && String(b, 0, 4, Charsets.ISO_8859_1) == "RIFF" && String(b, 8, 4, Charsets.ISO_8859_1) == "WEBP"

    /** Whether [b] says it is a moving WebP. */
    fun moves(b: ByteArray): Boolean = whole(b) && b.size > 20 && String(b, 12, 4, Charsets.ISO_8859_1) == "VP8X" && b[20].toInt() and 2 != 0

    /** The size in the picture data itself. */
    private fun size(name: String, b: ByteArray, at: Int, n: Int): Pair<Int, Int>? = when {
        name == "VP8 " && n >= 10 && b[at + 3].toInt() == -99 && b[at + 4].toInt() == 1 && b[at + 5].toInt() == 0x2A ->
            ((b[at + 6].toInt() and 0xFF) or ((b[at + 7].toInt() and 0x3F) shl 8)) to ((b[at + 8].toInt() and 0xFF) or ((b[at + 9].toInt() and 0x3F) shl 8))
        name == "VP8L" && n >= 5 && b[at].toInt() == 0x2F -> u32(b, at + 1).toInt().let { bits -> ((bits and 0x3FFF) + 1) to (((bits ushr 14) and 0x3FFF) + 1) }
        else -> null
    }

    /** The picture data of one frame: an ALPH before a VP8, or a VP8L; anything else in it is left out. Null when there is none. */
    private fun picture(b: ByteArray, from: Int, to: Int): Triple<ByteArray, Int, Int>? {
        val all = chunks(b, from, to) ?: return null
        val main = all.singleOrNull { it.first == "VP8 " || it.first == "VP8L" } ?: return null
        val (w, h) = size(main.first, b, main.second, main.third) ?: return null
        val out = ByteArrayOutputStream()
        if (main.first == "VP8 ") all.firstOrNull { it.first == "ALPH" }?.let { chunk(out, "ALPH", b.copyOfRange(it.second, it.second + it.third)) }
        chunk(out, main.first, b.copyOfRange(main.second, main.second + main.third))
        return Triple(out.toByteArray(), w, h)
    }

    /** A still WebP as a frame shown for [ms]; null when [webp] is none. */
    fun frame(webp: ByteArray, ms: Int): Frame? {
        if (!whole(webp) || moves(webp)) return null
        val end = minOf(webp.size.toLong(), u32(webp, 4) + 8).toInt()
        return picture(webp, 12, end)?.let { (data, w, h) -> Frame(w, h, ms, data) }
    }

    /** The moving WebP in [b], every frame inside its picture; null when it is none or doesn't add up. */
    fun read(b: ByteArray): Moving? {
        if (!moves(b)) return null
        val all = chunks(b, 12, minOf(b.size.toLong(), u32(b, 4) + 8).toInt()) ?: return null
        val head = all.first().takeIf { it.third >= 10 } ?: return null
        val w = u24(b, head.second + 4) + 1
        val h = u24(b, head.second + 7) + 1
        val frames = all.filter { it.first == "ANMF" }.map { (_, at, n) ->
            if (n < 16) return null
            val x = u24(b, at) * 2
            val y = u24(b, at + 3) * 2
            val fw = u24(b, at + 6) + 1
            val fh = u24(b, at + 9) + 1
            val (data, dw, dh) = picture(b, at + 16, at + n) ?: return null
            if (dw != fw || dh != fh || x + fw > w || y + fh > h) return null
            Frame(fw, fh, u24(b, at + 12).coerceAtLeast(LEAST_MS), data, x, y, b[at + 15].toInt() and 3)
        }
        return if (frames.isEmpty()) null else Moving(w, h, frames)
    }

    fun write(m: Moving): ByteArray {
        val body = ByteArrayOutputStream()
        val head = ByteArrayOutputStream()
        // Moving, and maybe see-through: a player that sees no transparency is not troubled by the mark.
        head.write(0x12); repeat(3) { head.write(0) }
        put(head, m.width - 1, 3); put(head, m.height - 1, 3)
        chunk(body, "VP8X", head.toByteArray())
        // No colour behind it, round and round.
        chunk(body, "ANIM", ByteArray(6))
        for (f in m.frames) {
            val one = ByteArrayOutputStream()
            put(one, f.x / 2, 3); put(one, f.y / 2, 3); put(one, f.width - 1, 3); put(one, f.height - 1, 3)
            put(one, f.ms.coerceIn(LEAST_MS, 0xFFFFFF), 3); one.write(f.flags)
            one.write(f.data)
            chunk(body, "ANMF", one.toByteArray())
        }
        val out = ByteArrayOutputStream()
        out.write("RIFF".toByteArray(Charsets.ISO_8859_1)); put(out, body.size() + 4, 4); out.write("WEBP".toByteArray(Charsets.ISO_8859_1))
        body.writeTo(out)
        return out.toByteArray()
    }

    private fun put(o: ByteArrayOutputStream, v: Int, bytes: Int) { for (i in 0 until bytes) o.write((v ushr (8 * i)) and 0xFF) }

    private fun chunk(o: ByteArrayOutputStream, name: String, data: ByteArray) {
        o.write(name.toByteArray(Charsets.ISO_8859_1)); put(o, data.size, 4); o.write(data)
        if (data.size and 1 == 1) o.write(0)
    }
}
