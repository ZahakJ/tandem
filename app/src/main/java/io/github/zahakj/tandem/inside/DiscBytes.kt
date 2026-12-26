package io.github.zahakj.tandem.inside

import io.github.zahakj.tandem.RaDisc
import java.io.File
import java.util.zip.Inflater

/** A GameCube disc inside the file it is kept in, read as the plain disc: only the pieces asked for are unpacked. */
object DiscBytes {
    /** The disc in [file], or null when it is kept in a way this doesn't read. */
    fun open(file: File): Bytes? {
        val f = FileBytes(file)
        try {
            val head = f.read(0, 8)
            val disc: Bytes? = when {
                head.says(0, "CISO") -> Ciso(f)
                head.says(0, "RVZ\u0001") -> Rvz(f)
                head.le32(0) == 0xB10BC001L -> Gcz(f)
                head.says(0, "WIA\u0001") || head.says(0, "WBFS") -> null
                else -> f
            }
            if (disc == null) f.close()
            return disc
        } catch (e: Exception) {
            f.close()
            throw e
        }
    }

    /** A disc in pieces of [piece] bytes; the last one read is kept, as reads come close together. */
    private abstract class Pieces(protected val f: Bytes) : Bytes() {
        abstract val piece: Int
        /** Piece [i], whole; null: all zeros. */
        abstract fun piece(i: Long): ByteArray?
        private var held = -1L
        private var heldData: ByteArray? = null

        override fun fill(at: Long, into: ByteArray) {
            var n = 0
            while (n < into.size) {
                val i = (at + n) / piece
                val from = ((at + n) % piece).toInt()
                val take = minOf(piece - from, into.size - n)
                if (held != i) { held = -1; heldData = piece(i); held = i }
                heldData?.let { if (from + take > it.size) throw Broken("cut short"); it.copyInto(into, n, from, from + take) }
                n += take
            }
        }

        override fun close() = f.close()
    }

    /** .ciso: a list of which pieces of the disc are there, then those in order. */
    private class Ciso(f: Bytes) : Pieces(f) {
        private val map = f.read(8, 0x7FF8)
        override val piece = f.read(4, 4).le32(0).let { if (it < 0x8000 || it > Bytes.MOST || it.countOneBits() != 1) throw Broken("bad ciso"); it.toInt() }
        override val size: Long get() = map.size.toLong() * piece
        private val place = IntArray(map.size).also { var n = 0; for (i in map.indices) it[i] = if (map[i].toInt() == 1) n++ else -1 }
        override fun piece(i: Long): ByteArray? {
            val p = place[i.toInt()]
            if (p < 0) return null
            val at = 0x8000 + p.toLong() * piece
            // The last piece may stop where the disc does.
            return f.read(at, minOf(piece.toLong(), f.size - at)).let { if (it.size < piece) it.copyOf(piece) else it }
        }
    }

    /** .gcz: zlib pieces after a table of where each starts. */
    private class Gcz(f: Bytes) : Pieces(f) {
        private val head = f.read(0, 32)
        override val size: Long = head.le64(16)
        override val piece = head.le32(24).let { if (it < 512 || it > MOST_PIECE) throw Broken("bad gcz"); it.toInt() }
        private val count = head.le32(28)
        private val packed = head.le64(8)
        private val start = 32 + count * 12

        init { if (size <= 0 || size > MOST_DISC || count > size / piece + 1 || start > f.size) throw Broken("bad gcz") }

        override fun piece(i: Long): ByteArray {
            if (i >= count) throw Broken("outside the disc")
            val at = f.read(32 + i * 8, 8).le64(0)
            val end = if (i + 1 < count) f.read(32 + (i + 1) * 8, 8).le64(0) and Long.MAX_VALUE else packed
            val from = at and Long.MAX_VALUE
            if (end < from || end - from > piece + 1024L) throw Broken("bad gcz")
            val stored = f.read(start + from, end - from)
            if (at < 0) return stored.copyOf(piece)
            val out = ByteArray(piece)
            val inf = Inflater()
            try {
                inf.setInput(stored)
                var n = 0
                while (n < piece) { val r = inf.inflate(out, n, piece - n); if (r <= 0) break; n += r }
            } finally { inf.end() }
            return out
        }
    }

    /**
     * .rvz (Dolphin's docs/WiaAndRvz.md), GameCube discs only, stored plainly or in zstd, as Dolphin makes them. A Wii
     * disc's own data is left alone: it isn't in these pieces.
     */
    private class Rvz(f: Bytes) : Pieces(f) {
        private val disc = f.read(0x48, 0xD5)
        override val size: Long = f.read(0x24, 8).be64(0)
        private val zstd: Boolean
        override val piece: Int
        private val raw: ByteArray
        private val groups: ByteArray

        init {
            if (disc.be32(0) != 1L || size <= 0 || size > MOST_DISC) throw Broken("not a GameCube disc")
            zstd = when (disc.be32(4)) { 0L -> false; 5L -> true; else -> throw Broken("packed another way") }
            piece = disc.be32(12).let { if (it < 0x8000 || it > MOST_PIECE) throw Broken("bad rvz"); it.toInt() }
            // After the header's 0x80 bytes of the disc: 0x90 partitions, 0xB4 raw data, 0xC4 groups.
            val nRaw = disc.be32(0xB4)
            val nGroups = disc.be32(0xC4)
            if (nRaw > 4096 || nGroups > 200_000) throw Broken("bad rvz")
            raw = tableAt(disc.be64(0xB8), disc.be32(0xC0), (nRaw * 24).toInt())
            groups = tableAt(disc.be64(0xC8), disc.be32(0xD0), (nGroups * 12).toInt())
        }

        private fun tableAt(at: Long, stored: Long, n: Int): ByteArray {
            val b = f.read(at, stored)
            val t = if (zstd) Zstd.unpack(b, n) else b
            if (t.size < n) throw Broken("cut short")
            return t
        }

        override fun fill(at: Long, into: ByteArray) {
            super.fill(at, into)
            // The disc's first bytes are kept in the file's own header.
            if (at < 0x80) for (i in 0 until minOf(into.size, (0x80 - at).toInt())) into[i] = disc[0x10 + at.toInt() + i]
        }

        override fun piece(i: Long): ByteArray? {
            val at = i * piece
            for (r in 0 until raw.size / 24) {
                val off = raw.be64(r * 24)
                val from = off - off % 0x8000
                val end = off + raw.be64(r * 24 + 8)
                // Pieces are counted from where the stretch starts, which for a GameCube disc is its beginning.
                if (at < from || at >= end || (at - from) % piece != 0L) continue
                val k = (at - from) / piece
                if (k >= raw.be32(r * 24 + 20)) break
                return group(raw.be32(r * 24 + 16) + k, minOf(piece.toLong(), end - at).toInt())
            }
            throw Broken("outside the disc")
        }

        private fun group(g: Long, n: Int): ByteArray? {
            if ((g + 1) * 12 > groups.size) throw Broken("bad rvz")
            val o = (g * 12).toInt()
            val flag = groups.be32(o + 4)
            val stored = flag and 0x7FFFFFFFL
            if (stored == 0L) return null
            val packed = groups.be32(o + 8)
            if (packed > MOST_PIECE + 65536) throw Broken("bad rvz")
            var b = f.read(groups.be32(o) * 4, stored)
            if (flag and 0x80000000L != 0L) b = Zstd.unpack(b, if (packed > 0) packed.toInt() else n)
            if (packed > 0) b = loosen(b, n)
            // The last piece stops where the disc does.
            return if (b.size < piece) b.copyOf(piece) else b
        }

        /** Takes the runs of padding out of a piece: noise a disc is filled up with, left as zeros here. */
        private fun loosen(b: ByteArray, n: Int): ByteArray {
            val out = ByteArray(n)
            var p = 0
            var o = 0
            while (p + 4 <= b.size && o < n) {
                val h = b.be32(p)
                p += 4
                val run = h and 0x7FFFFFFFL
                if (run > n - o) throw Broken("bad rvz")
                if (h and 0x80000000L != 0L) p += 68
                else { if (run > b.size - p) throw Broken("cut short"); b.copyInto(out, o, p, p + run.toInt()); p += run.toInt() }
                o += run.toInt()
            }
            return out
        }
    }

    /** The biggest pieces Dolphin makes: one is in memory twice, packed and unpacked. */
    private const val MOST_PIECE = 2 * 1024 * 1024
    private const val MOST_DISC = 16L * 1024 * 1024 * 1024
}

/** A Dreamcast disc's games part, as its tracks are kept: the .gdi or .cue lists them. */
class DreamcastTracks private constructor(private val parts: List<Pair<IntRange, RaDisc.Track>>) : RaDisc.Track() {
    override val first: Int get() = START
    override fun read(sector: Int, buf: ByteArray, len: Int): Int = parts.firstOrNull { sector in it.first }?.second?.read(sector, buf, len) ?: 0
    override fun close() = parts.forEach { runCatching { it.second.close() } }

    companion object {
        /** Where the part of a GD-ROM with the game on it begins. */
        const val START = 45000

        private class Part(val file: File, val at: Int, val size: Int, val offset: Long)

        fun open(file: File): DreamcastTracks? {
            if (file.length() > 256 * 1024) return null
            val text = file.readText()
            val parts = if (file.extension.equals("gdi", ignoreCase = true)) gdi(text, file.parentFile) else cue(text, file.parentFile)
            if (parts.none { it.at == START }) return null
            val open = ArrayList<Pair<IntRange, RaDisc.Track>>()
            for (p in parts) {
                val sectors = ((p.file.length() - p.offset) / p.size).coerceIn(0, 600_000).toInt()
                if (sectors > 0) open += p.at until p.at + sectors to RaDisc.FileTrack(p.file, p.offset, p.size, if (p.size == 2352) 16 else 0, p.at)
            }
            return DreamcastTracks(open)
        }

        private fun inside(dir: File?, name: String): File? =
            if (name.contains('/') || name.contains('\\') || name.startsWith(".")) null else File(dir, name).takeIf { it.isFile }

        /** Each line: number, first sector, kind (4: data), bytes a sector, file, offset. */
        private fun gdi(text: String, dir: File?): List<Part> = text.lines().drop(1).take(99).mapNotNull { line ->
            val name = if ('"' in line) line.substringAfter('"').substringBeforeLast('"') else null
            val w = (if (name != null) line.replace("\"$name\"", "?") else line).trim().split(Regex("\\s+"))
            val at = w.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
            val size = w.getOrNull(3)?.toIntOrNull()
            if (w[2] != "4" || at < START || at > 600_000 || size != 2048 && size != 2352) return@mapNotNull null
            Part(inside(dir, name ?: w.getOrNull(4) ?: return@mapNotNull null) ?: return@mapNotNull null, at, size, w.getOrNull(5)?.toLongOrNull()?.coerceAtLeast(0) ?: 0)
        }

        /** A .cue marks where the games part begins, each track in a file of its own following the one before. */
        private fun cue(text: String, dir: File?): List<Part> {
            val high = text.substringAfter("HIGH-DENSITY AREA", "")
            if (high.isEmpty()) return emptyList()
            var at = START
            return RaDisc.parseCue(high).mapNotNull { t ->
                val f = inside(dir, t.file) ?: return emptyList()
                val here = at
                at += (f.length() / t.size).coerceAtMost(600_000).toInt()
                if (t.audio || t.size != 2352 && t.size != 2048) null else Part(f, here, t.size, 0)
            }
        }
    }
}
