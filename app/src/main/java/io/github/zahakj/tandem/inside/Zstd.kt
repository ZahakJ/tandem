package io.github.zahakj.tandem.inside

/**
 * Unpacks Zstandard data (RFC 8878), for disc images kept in it. Written from the RFC. Only whole frames held in
 * memory and no dictionaries; anything out of range fails with [Broken], and nothing grows past the size the caller
 * allows.
 */
object Zstd {
    private const val MAGIC = 0xFD2FB528L
    private const val BLOCK = 128 * 1024

    /** [data] unpacked: at most [most] bytes. */
    fun unpack(data: ByteArray, most: Int): ByteArray = try {
        Frames(data, most).run()
    } catch (e: IndexOutOfBoundsException) {
        throw Broken("bad zstd data")
    }

    /** Bits read from the end of a stretch of bytes towards its start, the way entropy-coded parts are laid out. */
    private class Back(private val d: ByteArray, private val from: Int, end: Int) {
        /** Bits left, counted from [from]. Goes below 0 when more was read than there was (zeros then). */
        var left: Int

        init {
            if (end <= from || d[end - 1].toInt() == 0) throw Broken("bad bit stream")
            left = (end - from) * 8 - (Integer.numberOfLeadingZeros(d.u8(end - 1)) - 24) - 1
        }

        /** The next [n] bits without taking them, zeros past the start. */
        fun peek(n: Int): Int {
            var v = 0
            // A byte at a time: n is at most 31.
            var at = left - n
            var got = 0
            while (got < n) {
                val bit = at and 7
                val byte = if (at >= 0) d.u8(from + (at shr 3)) else 0
                val take = minOf(8 - bit, n - got)
                v = v or (((byte shr bit) and ((1 shl take) - 1)) shl got)
                got += take
                at += take
            }
            return v
        }

        fun take(n: Int): Int = if (n == 0) 0 else peek(n).also { left -= n }
    }

    private class Fse(val log: Int, val symbol: IntArray, val bits: IntArray, val base: IntArray)

    /** The decoding table for [counts] (a -1 is a symbol less likely than one). */
    private fun table(counts: IntArray, log: Int): Fse {
        val size = 1 shl log
        val symbol = IntArray(size)
        val next = IntArray(counts.size)
        var high = size - 1
        for (s in counts.indices) if (counts[s] == -1) { symbol[high--] = s; next[s] = 1 } else next[s] = counts[s]
        val step = (size shr 1) + (size shr 3) + 3
        var pos = 0
        for (s in counts.indices) for (i in 0 until counts[s]) {
            symbol[pos] = s
            do pos = (pos + step) and (size - 1) while (pos > high)
        }
        if (pos != 0) throw Broken("bad table")
        val bits = IntArray(size)
        val base = IntArray(size)
        for (i in 0 until size) {
            val x = next[symbol[i]]++
            bits[i] = log - (31 - Integer.numberOfLeadingZeros(x))
            base[i] = (x shl bits[i]) - size
        }
        return Fse(log, symbol, bits, base)
    }

    private fun flat(symbol: Int) = Fse(0, intArrayOf(symbol), intArrayOf(0), intArrayOf(0))

    private val LL_BASE = IntArray(36).also { b -> for (i in 0..15) b[i] = i; intArrayOf(16, 18, 20, 22, 24, 28, 32, 40, 48, 64, 128, 256, 512, 1024, 2048, 4096, 8192, 16384, 32768, 65536).copyInto(b, 16) }
    private val LL_BITS = IntArray(36).also { intArrayOf(1, 1, 1, 1, 2, 2, 3, 3, 4, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16).copyInto(it, 16) }
    private val ML_BASE = IntArray(53).also { b -> for (i in 0..31) b[i] = i + 3; intArrayOf(35, 37, 39, 41, 43, 47, 51, 59, 67, 83, 99, 131, 259, 515, 1027, 2051, 4099, 8195, 16387, 32771, 65539).copyInto(b, 32) }
    private val ML_BITS = IntArray(53).also { intArrayOf(1, 1, 1, 1, 2, 2, 3, 3, 4, 4, 5, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16).copyInto(it, 32) }
    private val LL_USUAL by lazy { table(intArrayOf(4, 3, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1, 1, 1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 3, 2, 1, 1, 1, 1, 1, -1, -1, -1, -1), 6) }
    private val ML_USUAL by lazy {
        table(intArrayOf(1, 4, 3, 2, 2, 2, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, -1, -1, -1, -1, -1, -1, -1), 6)
    }
    private val OF_USUAL by lazy { table(intArrayOf(1, 1, 1, 1, 1, 1, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, -1, -1, -1, -1, -1), 5) }

    private class Huffman(val log: Int, val symbol: ByteArray, val bits: ByteArray)

    private class Frames(private val d: ByteArray, private val most: Int) {
        private var at = 0
        private var out = ByteArray(minOf(most, 256 * 1024))
        private var n = 0
        private var frame = 0

        private var huffman: Huffman? = null
        private var ll: Fse? = null
        private var of: Fse? = null
        private var ml: Fse? = null
        private val before = IntArray(3)

        fun run(): ByteArray {
            var any = false
            while (at + 4 <= d.size) {
                val magic = d.le32(at)
                if (magic and 0xFFFFFFF0L == 0x184D2A50L) { val skip = d.le32(at + 4); if (skip > d.size) throw Broken("bad frame"); at += 8 + skip.toInt(); continue }
                if (magic != MAGIC) { if (any) break; throw Broken("not zstd") }
                at += 4
                frame()
                any = true
            }
            if (!any) throw Broken("not zstd")
            return out.copyOf(n)
        }

        private fun room(more: Int) {
            if (more < 0 || n + more > most) throw Broken("unpacks to too much")
            if (n + more > out.size) out = out.copyOf(maxOf(n + more, minOf(most.toLong(), out.size * 2L).toInt()))
        }

        private fun frame() {
            val head = d.u8(at++)
            val single = head and 0x20 != 0
            if (head and 8 != 0) throw Broken("bad frame")
            if (!single) at++
            val dict = intArrayOf(0, 1, 2, 4)[head and 3]
            for (i in 0 until dict) if (d[at + i].toInt() != 0) throw Broken("needs a dictionary")
            at += dict
            at += when (head shr 6) { 0 -> if (single) 1 else 0; 1 -> 2; 2 -> 4; else -> 8 }
            frame = n
            huffman = null; ll = null; of = null; ml = null
            before[0] = 1; before[1] = 4; before[2] = 8
            do {
                val h = d.le16(at) or (d.u8(at + 2) shl 16)
                at += 3
                val size = h shr 3
                when ((h shr 1) and 3) {
                    0 -> { if (size > d.size - at) throw Broken("cut short"); room(size); d.copyInto(out, n, at, at + size); n += size; at += size }
                    1 -> { room(size); out.fill(d[at], n, n + size); n += size; at++ }
                    2 -> { if (size > d.size - at || size > BLOCK) throw Broken("cut short"); block(at, at + size); at += size }
                    else -> throw Broken("bad block")
                }
            } while (h and 1 == 0)
            if (head and 4 != 0) at += 4
        }

        private fun block(from: Int, end: Int) {
            var p = from
            // Literals.
            val h = d.u8(p)
            val kind = h and 3
            val form = (h shr 2) and 3
            val lits: ByteArray
            if (kind < 2) {
                val size = when (form) { 1 -> d.le16(p) shr 4; 3 -> (d.le16(p) or (d.u8(p + 2) shl 16)) shr 4; else -> h shr 3 }
                p += when (form) { 1 -> 2; 3 -> 3; else -> 1 }
                if (size > BLOCK) throw Broken("bad block")
                if (kind == 0) { if (size > end - p) throw Broken("cut short"); lits = d.copyOfRange(p, p + size); p += size }
                else { lits = ByteArray(size); lits.fill(d[p++]) }
            } else {
                val wide = when (form) { 0, 1 -> 10; 2 -> 14; else -> 18 }
                val bytes = when (form) { 0, 1 -> 3; 2 -> 4; else -> 5 }
                var v = 0L
                for (i in 0 until bytes) v = v or (d.u8(p + i).toLong() shl (8 * i))
                p += bytes
                val size = ((v shr 4) and ((1L shl wide) - 1)).toInt()
                val packed = ((v shr (4 + wide)) and ((1L shl wide) - 1)).toInt()
                if (size > BLOCK || packed > end - p) throw Broken("bad block")
                val stop = p + packed
                if (kind == 2) p = weights(p, stop)
                val t = huffman ?: throw Broken("no table")
                lits = ByteArray(size)
                if (form == 0) stream(t, p, stop, lits, 0, size)
                else {
                    val a = d.le16(p); val b = d.le16(p + 2); val c = d.le16(p + 4)
                    val s = p + 6
                    if (s + a + b + c > stop) throw Broken("bad streams")
                    val each = (size + 3) / 4
                    if (each * 3 > size) throw Broken("bad streams")
                    stream(t, s, s + a, lits, 0, each)
                    stream(t, s + a, s + a + b, lits, each, each * 2)
                    stream(t, s + a + b, s + a + b + c, lits, each * 2, each * 3)
                    stream(t, s + a + b + c, stop, lits, each * 3, size)
                }
                p = stop
            }
            // Sequences.
            var count = d.u8(p++)
            if (count >= 128) count = if (count < 255) ((count - 128) shl 8) + d.u8(p++) else { p += 2; d.le16(p - 2) + 0x7F00 }
            var lit = 0
            if (count > 0) {
                val modes = d.u8(p++)
                val at = intArrayOf(p)
                ll = coded(modes shr 6, at, end, 35, 9, LL_USUAL, ll)
                of = coded((modes shr 4) and 3, at, end, 31, 8, OF_USUAL, of)
                ml = coded((modes shr 2) and 3, at, end, 52, 9, ML_USUAL, ml)
                val l = ll!!; val o = of!!; val m = ml!!
                val bits = Back(d, at[0], end)
                var sl = bits.take(l.log); var so = bits.take(o.log); var sm = bits.take(m.log)
                for (i in 0 until count) {
                    val oc = o.symbol[so]
                    if (oc > 30) throw Broken("too far back")
                    val ov = (1 shl oc) + bits.take(oc)
                    val mc = m.symbol[sm]
                    val match = ML_BASE[mc] + bits.take(ML_BITS[mc])
                    val lc = l.symbol[sl]
                    val length = LL_BASE[lc] + bits.take(LL_BITS[lc])
                    if (i + 1 < count) {
                        sl = l.base[sl] + bits.take(l.bits[sl])
                        sm = m.base[sm] + bits.take(m.bits[sm])
                        so = o.base[so] + bits.take(o.bits[so])
                    }
                    if (bits.left < 0) throw Broken("cut short")
                    val back: Int
                    if (ov > 3) { back = ov - 3; before[2] = before[1]; before[1] = before[0]; before[0] = back }
                    else {
                        val which = ov - 1 + if (length == 0) 1 else 0
                        back = if (which == 3) before[0] - 1 else before[which]
                        if (which >= 2) before[2] = before[1]
                        if (which >= 1) { before[1] = before[0]; before[0] = back }
                    }
                    if (length > lits.size - lit) throw Broken("bad sequence")
                    room(length + match)
                    lits.copyInto(out, n, lit, lit + length)
                    n += length; lit += length
                    if (back <= 0 || back > n - frame) throw Broken("too far back")
                    // One by one: a copy may run into what it is writing.
                    for (k in 0 until match) out[n + k] = out[n + k - back]
                    n += match
                }
                if (bits.left != 0) throw Broken("bad sequence")
            }
            val rest = lits.size - lit
            room(rest)
            lits.copyInto(out, n, lit, lits.size)
            n += rest
        }

        private fun coded(mode: Int, at: IntArray, end: Int, top: Int, maxLog: Int, usual: Fse, last: Fse?): Fse = when (mode) {
            0 -> usual
            1 -> flat(d.u8(at[0]++).also { if (it > top) throw Broken("bad table") })
            2 -> spread(at, end, top, maxLog)
            else -> last ?: throw Broken("no table")
        }

        /** An FSE table as it is written, from [at] on, which moves past it. */
        private fun spread(at: IntArray, end: Int, top: Int, maxLog: Int): Fse {
            var bit = at[0].toLong() * 8
            fun peek(n: Int): Int {
                var v = 0
                for (i in 0 until n) { val b = bit + i; val byte = (b shr 3).toInt(); if (byte < end) v = v or (((d.u8(byte) shr (b and 7).toInt()) and 1) shl i) }
                return v
            }
            val log = peek(4) + 5
            bit += 4
            if (log > maxLog) throw Broken("bad table")
            val counts = IntArray(top + 1)
            var left = (1 shl log) + 1
            var s = 0
            while (left > 1) {
                if (s > top) throw Broken("bad table")
                val width = 32 - Integer.numberOfLeadingZeros(left)
                // Values up to a point take one bit less.
                val short = (1 shl width) - 1 - left
                var v = peek(width)
                val low = v and ((1 shl (width - 1)) - 1)
                if (low < short) { v = low; bit += width - 1 } else { if (v >= (1 shl (width - 1))) v -= short; bit += width }
                val c = v - 1
                counts[s++] = c
                left -= if (c < 0) -c else c
                if (c == 0) do {
                    val zeros = peek(2)
                    bit += 2
                    s += zeros
                } while (zeros == 3)
            }
            if (left != 1 || (bit + 7) shr 3 > end) throw Broken("bad table")
            at[0] = ((bit + 7) shr 3).toInt()
            return table(counts.copyOf(minOf(s, top + 1)), log)
        }

        /** The Huffman table written at [from]; where the streams start after it. */
        private fun weights(from: Int, end: Int): Int {
            val h = d.u8(from)
            val w = IntArray(256)
            var count = 0
            val stop: Int
            if (h >= 128) {
                count = h - 127
                stop = from + 1 + (count + 1) / 2
                if (stop > end) throw Broken("bad weights")
                for (i in 0 until count) { val b = d.u8(from + 1 + i / 2); w[i] = if (i % 2 == 0) b shr 4 else b and 15 }
            } else {
                stop = from + 1 + h
                if (h == 0 || stop > end) throw Broken("bad weights")
                val at = intArrayOf(from + 1)
                val t = spread(at, stop, 255, 6)
                val bits = Back(d, at[0], stop)
                var a = bits.take(t.log); var b = bits.take(t.log)
                while (true) {
                    if (count >= 254) throw Broken("bad weights")
                    w[count++] = t.symbol[a]
                    a = t.base[a] + bits.take(t.bits[a])
                    if (bits.left < 0) { w[count++] = t.symbol[b]; break }
                    if (count >= 254) throw Broken("bad weights")
                    w[count++] = t.symbol[b]
                    b = t.base[b] + bits.take(t.bits[b])
                    if (bits.left < 0) { w[count++] = t.symbol[a]; break }
                }
            }
            var sum = 0
            for (i in 0 until count) { if (w[i] > 11) throw Broken("bad weights"); if (w[i] > 0) sum += 1 shl (w[i] - 1) }
            if (sum == 0) throw Broken("bad weights")
            // The last weight is whatever makes the whole a power of two.
            val log = 32 - Integer.numberOfLeadingZeros(sum)
            val rest = (1 shl log) - sum
            if (log > 11 || Integer.bitCount(rest) != 1 || count > 255) throw Broken("bad weights")
            w[count++] = 32 - Integer.numberOfLeadingZeros(rest)
            val symbol = ByteArray(1 shl log)
            val bits = ByteArray(1 shl log)
            var pos = 0
            for (weight in 1..log) for (s in 0 until count) if (w[s] == weight) {
                val run = 1 shl (weight - 1)
                symbol.fill(s.toByte(), pos, pos + run)
                bits.fill((log + 1 - weight).toByte(), pos, pos + run)
                pos += run
            }
            huffman = Huffman(log, symbol, bits)
            return stop
        }

        private fun stream(t: Huffman, from: Int, end: Int, into: ByteArray, first: Int, last: Int) {
            val b = Back(d, from, end)
            for (i in first until last) {
                val v = b.peek(t.log)
                into[i] = t.symbol[v]
                b.left -= t.bits[v]
            }
            if (b.left != 0) throw Broken("bad stream")
        }
    }
}
