package io.github.zahakj.tandem

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap

/**
 * Peanuts Native's `.nup` packages: one file holding a Switch game's base, updates and add-ons (the NUP format,
 * format 1). A game Peanuts keeps only as a .nup sits in a folder named after it, with the folder it builds in beside
 * it: `switch/Some Game/Some Game.nup` and `switch/Some Game/<title ID>-work/`.
 */
object NupFiles {
    const val EXT = "nup"

    /** `0100ABCD12340000-work`: the folder Peanuts builds a game in, named for its title ID. */
    private val WORK = Regex("([0-9A-Fa-f]{16})-work")

    fun isNup(name: String): Boolean = name.substringAfterLast('.', "").equals(EXT, ignoreCase = true)

    /** The title ID a build folder's name gives, upper case; null for any other folder. */
    fun workId(dirName: String): String? = WORK.matchEntire(dirName)?.groupValues?.get(1)?.uppercase()

    /** A Switch 2 game (its title ID starts 04): only Peanuts Native+ plays those. */
    fun switch2(titleId: String?): Boolean = titleId?.startsWith("04") == true

    private val read = ConcurrentHashMap<String, Pair<Long, String?>>()

    /** [file]'s title ID from its header, read once per file and size (two small reads). Null if it isn't a NUP file. */
    fun titleId(file: File): String? {
        val size = file.length()
        read[file.path]?.takeIf { it.first == size }?.let { return it.second }
        val id = runCatching { RandomAccessFile(file, "r").use { f -> titleId { off, n -> ByteArray(n).also { f.seek(off); f.readFully(it) } } } }.getOrNull()
        read[file.path] = size to id
        return id
    }

    /**
     * The title ID in a NUP file read through [at] (offset, length): the base package's, else the first package's.
     * The superblock (0x80 bytes) gives the TOC's offset and the package count; the package records follow the TOC's
     * 0x30-byte header, 0x40 bytes each, the title ID first and the kind (0 base) at 0x18.
     */
    internal fun titleId(at: (Long, Int) -> ByteArray): String? {
        val sb = ByteBuffer.wrap(at(0, 0x80)).order(ByteOrder.LITTLE_ENDIAN)
        if (sb.get(0) != 'N'.code.toByte() || sb.get(1) != 'U'.code.toByte() || sb.get(2) != 'P'.code.toByte() || sb.get(3) != 1.toByte()) return null
        val toc = sb.getLong(8)
        val packages = sb.getInt(72).coerceIn(0, 16)
        if (toc < 0x80 || packages == 0) return null
        val recs = ByteBuffer.wrap(at(toc + 0x30, 0x40 * packages)).order(ByteOrder.LITTLE_ENDIAN)
        val base = (0 until packages).firstOrNull { recs.get(it * 0x40 + 0x18).toInt() == 0 } ?: 0
        return "%016X".format(recs.getLong(base * 0x40))
    }
}
