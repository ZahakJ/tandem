package io.github.zahakj.tandem.saves

import java.security.MessageDigest

/**
 * Tells a save that holds nothing yet: the memory card or save file an emulator makes for itself on a new or reset
 * device before anything was played. Such a save must never take the place of a real one, here or on the PC, without
 * the player saying so, and is not worth keeping when there is nothing else.
 *
 * A save is blank when every file in it is: empty, filled with one byte (0x00 or 0xFF, as fresh battery saves are),
 * or blank in the way of its kind ([byKind], for cards that are formatted when made, such as [Ps1Card]). A file
 * filled with one byte is told by its length and hash alone, so nothing is read from the PC for it. Anything not
 * known to be blank is taken as a real save.
 */
class Blanks(private val byKind: Map<String, (path: String, bytes: ByteArray) -> Boolean> = emptyMap()) {
    fun blank(c: Content): Boolean {
        if (c.snapshot.empty) return true
        val known = byKind[c.snapshot.kind]
        return c.snapshot.files.all { f ->
            f.size == 0L || filled(f) || (known != null && f.size <= LARGEST && c.open(f).use { it.upTo(LARGEST + 1) }.let { it.size.toLong() == f.size && known(f.path, it) })
        }
    }

    private fun filled(f: SaveFile): Boolean = f.size <= MOST_FILLED && (f.sha == of(f.size, 0x00) || f.sha == of(f.size, 0xFF))

    private fun of(size: Long, byte: Int): String {
        val d = MessageDigest.getInstance("SHA-256")
        val block = ByteArray(64 * 1024) { byte.toByte() }
        var left = size
        while (left > 0) { val n = minOf(left, block.size.toLong()).toInt(); d.update(block, 0, n); left -= n }
        return Hashes.hex(d.digest())
    }

    companion object {
        /** A card checked by its kind is read whole into memory; larger files are taken as real saves. */
        const val LARGEST = 16 * 1024 * 1024
        const val MOST_FILLED = 256L * 1024 * 1024
    }
}

/**
 * A PlayStation memory card image: 128 KiB, the first frame starting "MC", then fifteen directory frames of 128 bytes,
 * one for each block. The first byte of a directory frame says whether its block is in use (0x5_) or free (0xA_).
 * A card none of whose blocks is in use holds no save.
 */
object Ps1Card {
    const val SIZE = 128 * 1024
    fun blank(bytes: ByteArray): Boolean {
        if (bytes.size != SIZE || bytes[0] != 'M'.code.toByte() || bytes[1] != 'C'.code.toByte()) return false
        return (1..15).all { (bytes[it * 128].toInt() and 0xF0) == 0xA0 }
    }
}
