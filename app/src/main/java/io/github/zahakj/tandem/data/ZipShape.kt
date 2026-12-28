package io.github.zahakj.tandem.data

/**
 * What a zip says it holds, when it is one zip and nothing else: its list at the end names every file in it, in the
 * order they lie, from the first byte to the list, and nothing follows. Some readers go by that list and others by the
 * files themselves; only such a zip is the same to both. The gallery's checks (tools/gallery-template) are the same.
 * Pure: no Android, nothing is unpacked.
 */
object ZipShape {
    /** One file: its name, its size unpacked as the zip says it, and whether it is a folder. */
    class Entry(val name: String, val size: Long) { val folder: Boolean get() = name.endsWith("/") }

    private const val FILE = 0x04034B50L
    private const val LISTED = 0x02014B50L
    private const val END = 0x06054B50L
    private const val AFTER = 0x08074B50L
    private const val END_SIZE = 22

    /** The files of [b] in order; null when it is no such zip. */
    fun of(b: ByteArray): List<Entry>? = try { read(b) } catch (_: IndexOutOfBoundsException) { null }

    private fun read(b: ByteArray): List<Entry>? {
        fun u16(i: Int) = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)
        fun u32(i: Int): Long = u16(i).toLong() or (u16(i + 2).toLong() shl 16)
        val end = b.size - END_SIZE
        // The end is the file's last bytes: no words after it, no second disk.
        if (end < 0 || u32(end) != END || u32(end + 4) != 0L || u16(end + 20) != 0) return null
        val count = u16(end + 10)
        val list = u32(end + 16)
        if (u16(end + 8) != count || list + u32(end + 12) != end.toLong()) return null
        var at = list.toInt()
        var next = 0L
        val out = ArrayList<Entry>(count)
        repeat(count) {
            if (u32(at) != LISTED) return null
            val flags = u16(at + 8)
            val method = u16(at + 10)
            val crc = u32(at + 16)
            val packed = u32(at + 20)
            val size = u32(at + 24)
            val named = u16(at + 28)
            // Locked files, and ways to pack that Tandem never uses.
            if (flags and 0x2041 != 0 || (method != 0 && method != 8) || (method == 0 && packed != size)) return null
            if (u16(at + 34) != 0 || u32(at + 42) != next) return null
            val here = next.toInt()
            if (u32(here) != FILE || u16(here + 6) != flags || u16(here + 8) != method || u16(here + 26) != named) return null
            for (i in 0 until named) if (b[here + 30 + i] != b[at + 46 + i]) return null
            val after = flags and 8 != 0
            // A stored file whose size comes after it has no end a reader could find.
            if (after && method == 0) return null
            fun says(i: Int) = u32(i) == crc && u32(i + 4) == packed && u32(i + 8) == size
            if (!after && !says(here + 14)) return null
            next = here + 30L + named + u16(here + 28) + packed
            if (next > list) return null
            if (after) {
                val i = next.toInt()
                next += if (u32(i) == AFTER && says(i + 4)) 16 else if (says(i)) 12 else return null
            }
            out += Entry(String(b, at + 46, named, Charsets.UTF_8), size)
            at += 46 + named + u16(at + 30) + u16(at + 32)
            if (at > end) return null
        }
        return out.takeIf { at == end && next == list }
    }
}
