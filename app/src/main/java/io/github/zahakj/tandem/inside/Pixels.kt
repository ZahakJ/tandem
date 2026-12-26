package io.github.zahakj.tandem.inside

/** A picture as rows of ARGB pixels. */
class Raster(val width: Int, val height: Int, val argb: IntArray) {
    init { if (width !in 1..MOST || height !in 1..MOST || argb.size > PIXELS || argb.size != width * height) throw Broken("bad picture") }

    /** Nothing to see: one colour all over, or see-through. */
    val blank: Boolean get() = argb.all { it ushr 24 < 8 } || argb.all { it == argb[0] }

    companion object {
        const val MOST = 2048
        /** The most pixels unpacked here: 1280 x 720, or 1024 x 1024. */
        const val PIXELS = 1 shl 20
    }
}

/** The ways consoles keep their pixels, each as [Raster]. */
internal object Pixels {
    private fun up5(v: Int) = (v shl 3) or (v shr 2)
    private fun up6(v: Int) = (v shl 2) or (v shr 4)
    private fun up4(v: Int) = v * 17
    private fun up3(v: Int) = (v shl 5) or (v shl 2) or (v shr 1)
    private fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b

    fun rgb565(v: Int) = argb(255, up5(v shr 11 and 31), up6(v shr 5 and 63), up5(v and 31))
    fun argb1555(v: Int) = argb(if (v and 0x8000 != 0) 255 else 0, up5(v shr 10 and 31), up5(v shr 5 and 31), up5(v and 31))
    fun argb4444(v: Int) = argb(up4(v shr 12 and 15), up4(v shr 8 and 15), up4(v shr 4 and 15), up4(v and 15))
    /** GameCube: with the top bit 5 bits a colour, without it 4 and 3 of see-through. */
    fun rgb5a3(v: Int) = if (v and 0x8000 != 0) argb1555(v) else argb(up3(v shr 12 and 7), up4(v shr 8 and 15), up4(v shr 4 and 15), up4(v and 15))
    /** DS: blue on top; [see]: the colour that means nothing is there. */
    fun bgr555(v: Int, see: Boolean) = if (see) 0 else argb(255, up5(v and 31), up5(v shr 5 and 31), up5(v shr 10 and 31))

    /** DS icons: 32 x 32 in tiles of 8 x 8, 16 colours, the low half of a byte on the left. */
    fun ds(bitmap: ByteArray, palette: ByteArray): Raster {
        val out = IntArray(32 * 32)
        for (i in 0 until 32 * 32) {
            val b = bitmap.u8(i / 2)
            val c = if (i and 1 == 0) b and 15 else b shr 4
            val tile = i / 64
            val x = tile % 4 * 8 + i % 8
            val y = tile / 4 * 8 + i % 64 / 8
            out[y * 32 + x] = bgr555(palette.le16(c * 2), c == 0)
        }
        return Raster(32, 32, out)
    }

    /** The bits of [v] spread out, one place between each. */
    private fun spread(v: Int): Int { var o = 0; for (i in 0 until 12) o = o or ((v shr i and 1) shl (2 * i)); return o }

    /** 3DS icons: tiles of 8 x 8, each in Z order, x first. */
    fun tiles565(d: ByteArray, at: Int, side: Int): Raster {
        val out = IntArray(side * side)
        for (y in 0 until side) for (x in 0 until side) {
            val tile = (y / 8) * (side / 8) + x / 8
            val i = tile * 64 + (spread(x and 7) or (spread(y and 7) shl 1))
            out[y * side + x] = rgb565(d.le16(at + i * 2))
        }
        return Raster(side, side, out)
    }

    /** GameCube: tiles of 4 x 4, row by row. */
    fun tiles5a3(d: ByteArray, at: Int, w: Int, h: Int): Raster {
        val out = IntArray(w * h)
        var p = at
        for (ty in 0 until h step 4) for (tx in 0 until w step 4) for (y in 0 until 4) for (x in 0 until 4) {
            out[(ty + y) * w + tx + x] = rgb5a3(d.be16(p))
            p += 2
        }
        return Raster(w, h, out)
    }

    /** Dreamcast .pvr: 16-bit colours, in Z order (y first), plain rows, or by a book of 256 small squares. */
    fun pvr(d: ByteArray): Raster? {
        var p = 0
        if (d.says(0, "GBIX")) p = 8 + d.le32(4).coerceAtMost(4096).toInt()
        if (!d.says(p, "PVRT")) return null
        val colour = d.u8(p + 8)
        val kind = d.u8(p + 9)
        val w = d.le16(p + 12)
        val h = d.le16(p + 14)
        if (w !in 8..1024 || h !in 8..1024 || w.countOneBits() != 1 || h.countOneBits() != 1) return null
        val pixel: (Int) -> Int = when (colour) { 0 -> ::argb1555; 1 -> ::rgb565; 2 -> ::argb4444; else -> return null }
        val at = p + 16
        val side = minOf(w, h)
        fun z(x: Int, y: Int, side: Int) = (spread(x % side) shl 1 or spread(y % side)) + (x / side + y / side) * side * side
        val out = IntArray(w * h)
        when (kind) {
            0x01, 0x02, 0x0D, 0x12 -> {
                // Smaller copies come before the picture itself, which ends the data.
                val from = if (kind == 0x01 || kind == 0x0D) at else at + (d.le32(p + 4).toInt() - 8).coerceIn(0, d.size - at) - w * h * 2
                if (from < at || from + w * h * 2 > d.size) return null
                for (y in 0 until h) for (x in 0 until w) out[y * w + x] = pixel(d.le16(from + z(x, y, side) * 2))
            }
            0x09 -> { if (at + w * h * 2 > d.size) return null; for (i in out.indices) out[i] = pixel(d.le16(at + i * 2)) }
            0x03, 0x04 -> {
                if (w != h) return null
                // One place for the smallest copy, then each copy a quarter of the next.
                var from = at + 2048
                if (kind == 0x04) { from += 1; var s = 2; while (s < w) { from += s * s / 4; s *= 2 } }
                if (from + w * h / 4 > d.size) return null
                for (y in 0 until h) for (x in 0 until w) {
                    val book = d.u8(from + z(x / 2, y / 2, side / 2))
                    out[y * w + x] = pixel(d.le16(at + book * 8 + ((x and 1) * 2 + (y and 1)) * 2))
                }
            }
            else -> return null
        }
        return Raster(w, h, out)
    }

    /** A plain .tga: 24 or 32 bits, not packed, as Wii U games keep theirs. */
    fun tga(d: ByteArray): Raster? {
        if (d.size < 18 || d.u8(1) != 0 || d.u8(2) != 2) return null
        val w = d.le16(12)
        val h = d.le16(14)
        val bytes = d.u8(16) / 8
        val at = 18 + d.u8(0)
        if (w !in 1..Raster.MOST || h !in 1..Raster.MOST || w * h > Raster.PIXELS || bytes != 3 && bytes != 4 || at + w * h * bytes > d.size) return null
        val down = d.u8(17) and 0x20 != 0
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val p = at + ((if (down) y else h - 1 - y) * w + x) * bytes
            out[y * w + x] = argb(if (bytes == 4) d.u8(p + 3) else 255, d.u8(p + 2), d.u8(p + 1), d.u8(p))
        }
        return Raster(w, h, out)
    }

    private val PICO = intArrayOf(
        0x000000, 0x1D2B53, 0x7E2553, 0x008751, 0xAB5236, 0x5F574F, 0xC2C3C7, 0xFFF1E8, 0xFF004D, 0xFFA300, 0xFFEC27, 0x00E436, 0x29ADFF, 0x83769C, 0xFF77A8, 0xFFCCAA,
        0x291814, 0x111D35, 0x422136, 0x125359, 0x742F29, 0x49333B, 0xA28879, 0xF3EF7D, 0xBE1250, 0xFF6C24, 0xA8E72E, 0x00B543, 0x065AB5, 0x754665, 0xFF6E59, 0xFF9D81,
    )

    /** The label in a PICO-8 .p8's text: 128 rows of 128 colours, a character each. */
    fun pico(text: String): Raster? {
        val rows = text.substringAfter("__label__", "").trimStart('\r', '\n').lineSequence().map { it.trim() }.take(128).toList()
        if (rows.size < 128 || rows.any { it.length != 128 }) return null
        val out = IntArray(128 * 128)
        for (y in 0 until 128) for (x in 0 until 128) {
            val c = rows[y][x].digitToIntOrNull(32) ?: return null
            out[y * 128 + x] = PICO[c] or (0xff shl 24)
        }
        return Raster(128, 128, out)
    }
}
