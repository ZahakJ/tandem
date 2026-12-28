package io.github.zahakj.tandem.data

/**
 * The pictures of a GIF one after another, each whole as it is seen (what the one before left, with this one's part
 * drawn over it). Plain Kotlin, no Android: a GIF is walked once, a picture at a time, when it is packed for sharing.
 *
 * A large one is read smaller: every second dot, or third, until its longest side is within [MAX_SIDE]. Only those dots
 * are ever kept, so the largest there is takes a few megabytes, not hundreds.
 */
object GifFrames {
    /** More than this many pixels is no GIF for a small screen; it is not opened. */
    private const val MAX_PIXELS = 4096 * 4096

    /** The longest side a picture is given with: three times what is made of it, so a part of it is sharp too. */
    const val MAX_SIDE = 1024

    /**
     * Calls [each] with every picture's pixels (the same array each time, ARGB), its width and height as given
     * ([MAX_SIDE]), and how long it shows in ms, for as long as it answers true: the rest is not
     * unpacked. False when [b] is no GIF, or stops making sense before its first picture.
     */
    fun walk(b: ByteArray, each: (pixels: IntArray, width: Int, height: Int, ms: Int) -> Boolean): Boolean {
        fun u(i: Int) = b[i].toInt() and 0xFF
        fun u16(i: Int) = u(i) or (u(i + 1) shl 8)
        if (b.size < 14 || String(b, 0, 4, Charsets.US_ASCII) != "GIF8") return false
        val w = u16(6)
        val h = u16(8)
        if (w == 0 || h == 0 || w.toLong() * h > MAX_PIXELS) return false
        var i = 13
        fun colours(n: Int): IntArray = IntArray(n) { c -> (0xFF shl 24) or (u(i + c * 3) shl 16) or (u(i + c * 3 + 1) shl 8) or u(i + c * 3 + 2) }.also { i += n * 3 }
        var seen = 0
        try {
            val shared = if (u(10) and 0x80 != 0) colours(1 shl ((u(10) and 7) + 1)) else null
            // Every [step]th dot each way, from the first.
            val step = (maxOf(w, h) + MAX_SIDE - 1) / MAX_SIDE
            val cw = (w + step - 1) / step
            val ch = (h + step - 1) / step
            fun kept(at: Int, end: Int) = if (at < end && at % step == 0) at / step else -1
            val canvas = IntArray(cw * ch)
            var before: IntArray? = null
            var delay = 100
            var clear = -1
            var leave = 0
            while (i < b.size) {
                when (u(i)) {
                    0x21 -> {
                        val label = u(i + 1)
                        i += 2
                        if (label == 0xF9 && u(i) >= 4) {
                            leave = (u(i + 1) shr 2) and 7
                            // A delay under two hundredths is shown as ten, as browsers and Android do.
                            delay = u16(i + 2).let { if (it < 2) 100 else it * 10 }
                            clear = if (u(i + 1) and 1 != 0) u(i + 4) else -1
                        }
                        while (u(i) != 0) i += u(i) + 1
                        i++
                    }
                    0x2C -> {
                        val x = u16(i + 1)
                        val y = u16(i + 3)
                        val fw = u16(i + 5)
                        val fh = u16(i + 7)
                        val flags = u(i + 9)
                        i += 10
                        val table = (if (flags and 0x80 != 0) colours(1 shl ((flags and 7) + 1)) else shared) ?: return seen > 0
                        if (fw.toLong() * fh > MAX_PIXELS) return seen > 0
                        val least = u(i++)
                        val data = java.io.ByteArrayOutputStream()
                        while (u(i) != 0) { data.write(b, i + 1, u(i)); i += u(i) + 1 }
                        i++
                        // Where each of its rows, in the order they come, and each of its columns goes; -1: nowhere.
                        val rows = (if (flags and 0x40 != 0) ((0 until fh step 8) + (4 until fh step 8) + (2 until fh step 4) + (1 until fh step 2)) else (0 until fh).toList()).map { kept(y + it, h) }.toIntArray()
                        val cols = IntArray(fw) { kept(x + it, w) }
                        val part = unpack(data.toByteArray(), least, rows, cols, cw, ch) ?: return seen > 0
                        if (leave == 3) before = canvas.copyOf()
                        for (row in rows) if (row >= 0) for (col in cols) if (col >= 0) {
                            val c = part[row * cw + col].toInt() and 0xFF
                            if (c != clear && c < table.size) canvas[row * cw + col] = table[c]
                        }
                        seen++
                        if (!each(canvas, cw, ch, delay)) return true
                        when (leave) {
                            2 -> for (row in rows) if (row >= 0) for (col in cols) if (col >= 0) canvas[row * cw + col] = 0
                            3 -> before?.copyInto(canvas)
                        }
                        delay = 100; clear = -1; leave = 0
                    }
                    0x3B -> return seen > 0
                    else -> return seen > 0
                }
            }
        } catch (_: IndexOutOfBoundsException) {
            // Cut short: what came whole is what there is.
        }
        return seen > 0
    }

    /**
     * One picture's colour numbers from its packed data, each where [rows] and [cols] put it on a canvas of [cw] by [ch];
     * those missing at the end are 0. Null when it is not packed as it should be.
     */
    private fun unpack(d: ByteArray, least: Int, rows: IntArray, cols: IntArray, cw: Int, ch: Int): ByteArray? {
        if (least !in 1..11) return null
        val size = rows.size * cols.size
        val out = ByteArray(cw * ch)
        var row = 0
        var col = 0
        fun put(c: Byte) {
            if (rows[row] >= 0 && cols[col] >= 0) out[rows[row] * cw + cols[col]] = c
            if (++col == cols.size) { col = 0; row++ }
        }
        val prefix = IntArray(4096)
        val last = ByteArray(4096)
        val stack = ByteArray(4097)
        val clear = 1 shl least
        for (c in 0 until minOf(clear, 4096)) last[c] = c.toByte()
        var bits = least + 1
        var next = clear + 2
        var old = -1
        var first = 0
        var hold = 0
        var have = 0
        var at = 0
        var n = 0
        while (n < size) {
            while (have < bits) { if (at >= d.size) return out; hold = hold or ((d[at++].toInt() and 0xFF) shl have); have += 8 }
            val code = hold and ((1 shl bits) - 1)
            hold = hold ushr bits
            have -= bits
            if (code == clear) { bits = least + 1; next = clear + 2; old = -1; continue }
            if (code == clear + 1) return out
            if (old < 0) {
                if (code >= clear) return null
                put(code.toByte()); n++; old = code; first = code
                continue
            }
            if (code > next) return null
            var top = 0
            var c = code
            if (code == next) { stack[top++] = first.toByte(); c = old }
            while (c >= clear) { stack[top++] = last[c]; c = prefix[c] }
            first = c
            stack[top++] = c.toByte()
            while (top > 0 && n < size) { put(stack[--top]); n++ }
            if (next < 4096) {
                prefix[next] = old; last[next] = first.toByte(); next++
                if (next == (1 shl bits) && bits < 12) bits++
            }
            old = code
        }
        return out
    }
}
