package io.github.zahakj.tandem.inside

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Game files made here for the tests: only the parts Tandem reads, with drawn pictures and invented names. */
internal object MadeUp {
    class Out(size: Int) {
        val b = ByteArray(size)
        fun le(at: Int, v: Long, n: Int) = apply { for (i in 0 until n) b[at + i] = (v shr (8 * i)).toByte() }
        fun be(at: Int, v: Long, n: Int) = apply { for (i in 0 until n) b[at + i] = (v shr (8 * (n - 1 - i))).toByte() }
        fun put(at: Int, d: ByteArray) = apply { d.copyInto(b, at) }
        fun put(at: Int, s: String) = put(at, s.toByteArray(Charsets.ISO_8859_1))
        fun wide(at: Int, s: String) = put(at, s.toByteArray(Charsets.UTF_16LE))
    }

    private fun spread(v: Int): Int { var o = 0; for (i in 0 until 12) o = o or ((v shr i and 1) shl (2 * i)); return o }

    /** A .png of [w] x [h] with [draw]'s RGB colours. */
    fun png(w: Int, h: Int, draw: (Int, Int) -> Int): ByteArray {
        val raw = ByteArray(h * (1 + w * 3))
        for (y in 0 until h) for (x in 0 until w) { val c = draw(x, y); val p = y * (1 + w * 3) + 1 + x * 3; raw[p] = (c shr 16).toByte(); raw[p + 1] = (c shr 8).toByte(); raw[p + 2] = c.toByte() }
        val out = ByteArrayOutputStream()
        out.write(Out(8).be(0, 0x89504E470D0A1A0AuL.toLong(), 8).b)
        fun chunk(name: String, d: ByteArray) {
            val body = name.toByteArray() + d
            out.write(Out(4).be(0, d.size.toLong(), 4).b); out.write(body); out.write(Out(4).be(0, CRC32().apply { update(body) }.value, 4).b)
        }
        chunk("IHDR", Out(13).be(0, w.toLong(), 4).be(4, h.toLong(), 4).be(8, 0x0802000000, 5).b)
        val z = Deflater(); z.setInput(raw); z.finish()
        val packed = ByteArray(raw.size + 1000); val n = z.deflate(packed); z.end()
        chunk("IDAT", packed.copyOf(n)); chunk("IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun to565(c: Int) = ((c shr 19 and 31) shl 11) or ((c shr 10 and 63) shl 5) or (c shr 3 and 31)

    /** A DS game: [draw] gives a colour number (0: nothing there) out of [palette]. */
    fun nds(names: List<String>, palette: List<Int>, version: Int = 1, draw: (Int, Int) -> Int): ByteArray {
        val o = Out(0x8000 + 0xA40).le(0x68, 0x8000, 4).le(0x8000, version.toLong(), 2)
        for (y in 0 until 32) for (x in 0 until 32) {
            val i = (y / 8 * 4 + x / 8) * 64 + y % 8 * 8 + x % 8
            val at = 0x8020 + i / 2
            o.b[at] = (o.b[at].toInt() or (draw(x, y) shl (if (i and 1 == 0) 0 else 4))).toByte()
        }
        palette.forEachIndexed { i, c -> o.le(0x8220 + i * 2, ((c shr 19 and 31) or ((c shr 11 and 31) shl 5) or ((c shr 3 and 31) shl 10)).toLong(), 2) }
        names.forEachIndexed { i, n -> o.wide(0x8240 + i * 0x100, n) }
        return o.b
    }

    fun smdh(names: Map<Int, String>, draw: (Int, Int) -> Int): ByteArray {
        val o = Out(0x36C0).put(0, "SMDH")
        for ((i, n) in names) o.wide(8 + i * 0x200, "short").wide(8 + i * 0x200 + 0x80, n)
        for (y in 0 until 48) for (x in 0 until 48) o.le(0x24C0 + ((y / 8 * 6 + x / 8) * 64 + (spread(x and 7) or (spread(y and 7) shl 1))) * 2, to565(draw(x, y)).toLong(), 2)
        return o.b
    }

    /** A 3DS program with [smdh] in it, or with that part scrambled the way an encrypted one looks. */
    fun ncch(smdh: ByteArray, scrambled: Boolean = false): ByteArray {
        val o = Out(0xA00 + 0x200 + 0x200 + smdh.size).put(0x100, "NCCH").le(0x1A0, 5, 4)
        o.put(0xA00, "banner").le(0xA08, 0, 4).le(0xA0C, 0x200, 4).put(0xA10, "icon").le(0xA18, 0x200, 4).le(0xA1C, smdh.size.toLong(), 4)
        o.put(0xE00, smdh)
        if (scrambled) for (i in 0xA00 until o.b.size) o.b[i] = (o.b[i].toInt() xor (i * 31 + 77)).toByte()
        return o.b
    }

    fun ncsd(ncch: ByteArray) = Out(0x4000 + ncch.size).put(0x100, "NCSD").le(0x120, 0x20, 4).put(0x4000, ncch).b

    fun cia(content: ByteArray, smdh: ByteArray?): ByteArray {
        fun up(n: Int) = (n + 63) / 64 * 64
        val start = up(0x2020) + up(100) + up(200) + up(300)
        val o = Out(start + up(content.size) + if (smdh != null) 0x400 + smdh.size else 0)
        o.le(0, 0x2020, 4).le(8, 100, 4).le(12, 200, 4).le(16, 300, 4).le(20, if (smdh != null) 0x3AC0 else 0, 4).le(24, content.size.toLong(), 8).put(start, content)
        if (smdh != null) o.put(start + up(content.size) + 0x400, smdh)
        return o.b
    }

    fun sfo(values: Map<String, String>): ByteArray {
        val keys = values.keys.joinToString("") { "$it\u0000" }.toByteArray()
        val data = values.values.map { it.toByteArray() + 0 }
        val k = 20 + values.size * 16
        val d = k + (keys.size + 3) / 4 * 4
        val o = Out(d + data.sumOf { it.size }).put(0, "\u0000PSF").le(4, 0x101, 4).le(8, k.toLong(), 4).le(12, d.toLong(), 4).le(16, values.size.toLong(), 4).put(k, keys)
        var ka = 0
        var da = 0
        values.keys.forEachIndexed { i, key ->
            o.le(20 + i * 16, ka.toLong(), 2).le(22 + i * 16, 0x204, 2).le(24 + i * 16, data[i].size.toLong(), 4).le(28 + i * 16, data[i].size.toLong(), 4).le(32 + i * 16, da.toLong(), 4).put(d + da, data[i])
            ka += key.length + 1
            da += data[i].size
        }
        return o.b
    }

    /** Parts in a PBP's order: PARAM.SFO, ICON0, ICON1, PIC0, PIC1, sound, programs. */
    fun pbp(parts: List<ByteArray?>): ByteArray {
        val all = List(8) { parts.getOrNull(it) ?: ByteArray(0) }
        val o = Out(40 + all.sumOf { it.size }).put(0, "\u0000PBP")
        var at = 40
        all.forEachIndexed { i, p -> o.le(8 + i * 4, at.toLong(), 4).put(at, p); at += p.size }
        return o.b
    }

    /** A disc with [files] ("DIR/NAME", or just "NAME"), its first sector numbered [first] and starting with [head]. */
    fun iso(files: Map<String, ByteArray>, first: Int = 0, head: ByteArray = ByteArray(0)): ByteArray {
        val dirs = files.keys.mapNotNull { it.substringBefore('/', "").ifEmpty { null } }.distinct()
        var next = 20 + dirs.size
        val at = files.mapValues { (_, d) -> next.also { next += (d.size + 2047) / 2048 } }
        val o = Out(next * 2048).put(0, head)
        fun record(p: Int, name: ByteArray, sector: Int, size: Int, dir: Boolean): Int {
            val n = (33 + name.size + 1) / 2 * 2
            o.b[p] = n.toByte()
            o.le(p + 2, (sector + first).toLong(), 4).le(p + 10, size.toLong(), 4)
            o.b[p + 25] = if (dir) 2 else 0
            o.b[p + 32] = name.size.toByte()
            o.put(p + 33, name)
            return p + n
        }
        o.put(16 * 2048, "\u0001CD001\u0001").le(16 * 2048 + 128, 2048, 2)
        record(16 * 2048 + 156, byteArrayOf(0), 19, 2048, true)
        fun list(sector: Int, dir: String) {
            var p = record(sector * 2048, byteArrayOf(0), sector, 2048, true)
            p = record(p, byteArrayOf(1), 19, 2048, true)
            if (dir.isEmpty()) dirs.forEachIndexed { i, d -> p = record(p, d.toByteArray(), 20 + i, 2048, true) }
            for ((name, d) in files) if (name.substringBefore('/', "") == dir) p = record(p, (name.substringAfter('/') + ";1").toByteArray(), at[name]!!, d.size, false)
        }
        list(19, "")
        dirs.forEachIndexed { i, d -> list(20 + i, d) }
        for ((name, d) in files) o.put(at[name]!! * 2048, d)
        return o.b
    }

    fun banner(names: List<String>, draw: (Int, Int) -> Int): ByteArray {
        val o = Out(0x1820 + names.size * 0x140).put(0, if (names.size > 1) "BNR2" else "BNR1")
        for (y in 0 until 32) for (x in 0 until 96) {
            val c = draw(x, y)
            o.be(0x20 + ((y / 4 * 24 + x / 4) * 16 + y % 4 * 4 + x % 4) * 2, (0x8000 or ((c shr 19 and 31) shl 10) or ((c shr 11 and 31) shl 5) or (c shr 3 and 31)).toLong(), 2)
        }
        names.forEachIndexed { i, n -> o.put(0x1820 + i * 0x140, "Short").put(0x1860 + i * 0x140, n) }
        return o.b
    }

    /** A small GameCube disc: a folder with a decoy in it, then the banner at the top. */
    fun gameCube(banner: ByteArray, region: Char = 'E'): ByteArray {
        val names = "files\u0000opening.bnr\u0000last.dat\u0000"
        val at = 0x40000
        val list = Out(12 * 5 + names.length).be(0, 0x01000000, 4).be(8, 5, 4)
            .be(12, 0x01000000, 4).be(20, 3, 4)
            .be(24, 6, 4).be(28, 0x100, 4).be(32, 16, 4)
            .be(36, 6, 4).be(40, at.toLong(), 4).be(44, banner.size.toLong(), 4)
            .be(48, 18, 4).be(52, 0x200, 4).be(56, 16, 4).put(60, names).b
        val o = Out(0x58000).put(0, "GTM${region}01").be(0x1C, 0xC2339F3DL, 4).be(0x424, 0x2440, 4).be(0x428, list.size.toLong(), 4).put(0x2440, list).put(at, banner)
        return o.b
    }

    fun ciso(disc: ByteArray): ByteArray {
        val piece = 0x8000
        val n = disc.size / piece
        val used = (0 until n).filter { i -> (0 until piece).any { disc[i * piece + it].toInt() != 0 } }
        val o = Out(0x8000 + used.size * piece).put(0, "CISO").le(4, piece.toLong(), 4)
        used.forEachIndexed { k, i -> o.b[8 + i] = 1; disc.copyInto(o.b, 0x8000 + k * piece, i * piece, (i + 1) * piece) }
        return o.b
    }

    fun gcz(disc: ByteArray): ByteArray {
        val piece = 0x4000
        val n = disc.size / piece
        val pieces = (0 until n).map { i ->
            val z = Deflater(); z.setInput(disc, i * piece, piece); z.finish()
            val b = ByteArray(piece * 2); val len = z.deflate(b); z.end()
            // One kept as it is, as a piece that doesn't get smaller is.
            if (i == 0) disc.copyOf(piece) else b.copyOf(len)
        }
        val o = Out(32 + n * 12 + pieces.sumOf { it.size }).le(0, 0xB10BC001L, 4).le(8, pieces.sumOf { it.size }.toLong(), 8).le(16, disc.size.toLong(), 8).le(24, piece.toLong(), 4).le(28, n.toLong(), 4)
        var at = 0
        pieces.forEachIndexed { i, p -> o.le(32 + i * 8, at.toLong() or (if (i == 0) Long.MIN_VALUE else 0), 8).put(32 + n * 12 + at, p); at += p.size }
        return o.b
    }

    /** [d] as zstd data that isn't made any smaller: one frame of plain blocks. */
    fun zstd(d: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(Out(9).le(0, 0xFD2FB528L, 4).le(4, 0xA0, 1).le(5, d.size.toLong(), 4).b)
        var at = 0
        do {
            val n = minOf(d.size - at, 100_000)
            out.write(Out(3).le(0, ((n shl 3) or if (at + n == d.size) 1 else 0).toLong(), 3).b)
            out.write(d, at, n)
            at += n
        } while (at < d.size)
        return out.toByteArray()
    }

    /** An .rvz of [disc]; its second piece is written with a run of padding taken out. */
    fun rvz(disc: ByteArray): ByteArray {
        val piece = 0x20000
        val n = (disc.size + piece - 1) / piece
        val pieces = (0 until n).map { disc.copyOfRange(it * piece, minOf(disc.size, (it + 1) * piece)) }
        val out = ByteArrayOutputStream()
        out.write(ByteArray(0x48 + 0xDC))
        val groups = Out(n * 12)
        fun even() { while (out.size() % 4 != 0) out.write(0) }
        pieces.forEachIndexed { i, p ->
            even()
            val loose = if (i != 1) p else Out(4 + 0x100 + 4 + 68 + 4 + p.size - 0x300).be(0, 0x100, 4).put(4, p.copyOf(0x100)).be(0x104, 0x80000200L, 4).be(0x108 + 68, (p.size - 0x300).toLong(), 4).put(0x10C + 68, p.copyOfRange(0x300, p.size)).b
            val stored = zstd(loose)
            groups.be(i * 12, (out.size() / 4).toLong(), 4).be(i * 12 + 4, stored.size.toLong() or 0x80000000L, 4).be(i * 12 + 8, if (i == 1) loose.size.toLong() else 0, 4)
            out.write(stored)
        }
        even()
        val raw = zstd(Out(24).be(0, 0x80, 8).be(8, disc.size - 0x80L, 8).be(16, 0, 4).be(20, n.toLong(), 4).b)
        val rawAt = out.size(); out.write(raw); even()
        val g = zstd(groups.b)
        val groupsAt = out.size(); out.write(g)
        return Out(out.size()).put(0, out.toByteArray()).put(0, "RVZ\u0001").be(0x24, disc.size.toLong(), 8)
            .be(0x48, 1, 4).be(0x4C, 5, 4).be(0x54, piece.toLong(), 4).put(0x58, disc.copyOf(0x80))
            .be(0x48 + 0xB4, 1, 4).be(0x48 + 0xB8, rawAt.toLong(), 8).be(0x48 + 0xC0, raw.size.toLong(), 4)
            .be(0x48 + 0xC4, n.toLong(), 4).be(0x48 + 0xC8, groupsAt.toLong(), 8).be(0x48 + 0xD0, g.size.toLong(), 4).b
    }

    /** A Dreamcast picture of [side] x [side], plain (kind 1), with smaller copies (2), or by a book of squares (3). */
    fun pvr(side: Int, kind: Int, draw: (Int, Int) -> Int): ByteArray {
        fun z(x: Int, y: Int) = spread(x) shl 1 or spread(y)
        val small = if (kind == 2) 6 + generateSequence(1) { it * 2 }.takeWhile { it < side }.sumOf { it * it * 2 } else 0
        val n = if (kind == 3) 2048 + side * side / 4 else small + side * side * 2
        val o = Out(32 + n).put(0, "GBIX").le(4, 8, 4).put(16, "PVRT").le(20, 8L + n, 4).le(24, 1, 1).le(25, kind.toLong(), 1).le(28, side.toLong(), 2).le(30, side.toLong(), 2)
        if (kind == 3) {
            val book = LinkedHashMap<List<Int>, Int>()
            for (y in 0 until side step 2) for (x in 0 until side step 2) {
                val square = listOf(draw(x, y), draw(x, y + 1), draw(x + 1, y), draw(x + 1, y + 1)).map(::to565)
                o.b[32 + 2048 + z(x / 2, y / 2)] = book.getOrPut(square) { book.size }.toByte()
            }
            for ((s, i) in book) s.forEachIndexed { k, c -> o.le(32 + i * 8 + k * 2, c.toLong(), 2) }
        } else for (y in 0 until side) for (x in 0 until side) o.le(32 + small + z(x, y) * 2, to565(draw(x, y)).toLong(), 2)
        return o.b
    }

    fun tga(w: Int, h: Int, bytes: Int, draw: (Int, Int) -> Int): ByteArray {
        val o = Out(18 + w * h * bytes).le(2, 2, 1).le(12, w.toLong(), 2).le(14, h.toLong(), 2).le(16, bytes * 8L, 1)
        for (y in 0 until h) for (x in 0 until w) o.le(18 + ((h - 1 - y) * w + x) * bytes, (draw(x, y) or (0xff shl 24)).toLong(), bytes)
        return o.b
    }

    fun nro(icon: ByteArray, names: Map<Int, String>): ByteArray {
        val o = Out(0x1000 + 0x38 + icon.size + 0x4000).put(0x10, "NRO0").le(0x18, 0x1000, 4)
        o.put(0x1000, "ASET").le(0x1008, 0x38, 8).le(0x1010, icon.size.toLong(), 8).le(0x1018, 0x38L + icon.size, 8).le(0x1020, 0x4000, 8).put(0x1038, icon)
        for ((i, n) in names) o.put(0x1038 + icon.size + i * 0x300, n.toByteArray())
        return o.b
    }

    fun zip(files: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z -> for ((n, d) in files) { z.putNextEntry(ZipEntry(n)); z.write(d); z.closeEntry() } }
    }.toByteArray()
}
