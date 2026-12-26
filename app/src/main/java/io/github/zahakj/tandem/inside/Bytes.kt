package io.github.zahakj.tandem.inside

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.zip.ZipFile

/** A game file that isn't what it says it is, or asks for more than this reads. */
class Broken(why: String) : IOException(why)

/**
 * A game file (or the disc inside a compressed one) read at any place. Every read says how much it wants, is held to
 * [MOST], and fails with [Broken] when the bytes aren't all there: nothing a file claims about its own sizes is
 * trusted.
 */
abstract class Bytes : Closeable {
    abstract val size: Long

    /** Fills [into] from [at]. Only ever asked for what [read] has checked. */
    protected abstract fun fill(at: Long, into: ByteArray)

    fun read(at: Long, n: Int): ByteArray {
        if (n < 0 || n > MOST || at < 0 || at > size - n) throw Broken("outside the file")
        val out = ByteArray(n)
        if (n > 0) fill(at, out)
        return out
    }

    /** [read] for a length a file gave: anything that isn't a sensible size is refused. */
    fun read(at: Long, n: Long): ByteArray = if (n < 0 || n > MOST) throw Broken("too big") else read(at, n.toInt())

    override fun close() {}

    companion object {
        /** The most read in one go: a full-screen picture is a few megabytes. */
        const val MOST = 6 * 1024 * 1024
    }
}

class FileBytes(file: File) : Bytes() {
    private val raf = RandomAccessFile(file, "r")
    override val size: Long = raf.length()
    override fun fill(at: Long, into: ByteArray) { raf.seek(at); raf.readFully(into) }
    override fun close() = raf.close()
}

/** Bytes already in memory. */
class HeldBytes(private val all: ByteArray) : Bytes() {
    override val size: Long get() = all.size.toLong()
    override fun fill(at: Long, into: ByteArray) { all.copyInto(into, 0, at.toInt(), at.toInt() + into.size) }
}

/**
 * One file in a .zip, unpacked only as far as it is read: what is asked for sits near the front of the games this is
 * for. Reads go forward; going back starts over. Never unpacks more than [FAR].
 */
class ZipBytes private constructor(private val zip: ZipFile, private val open: () -> InputStream, override val size: Long) : Bytes() {
    private var stream: InputStream? = null
    private var pos = 0L

    override fun fill(at: Long, into: ByteArray) {
        if (at + into.size > FAR) throw Broken("too far into the archive")
        if (stream == null || at < pos) { stream?.close(); stream = open(); pos = 0 }
        val s = stream!!
        while (pos < at) {
            val n = s.skip(at - pos)
            if (n <= 0) { if (s.read() < 0) throw Broken("cut short"); pos++ } else pos += n
        }
        var n = 0
        while (n < into.size) { val r = s.read(into, n, into.size - n); if (r < 0) throw Broken("cut short"); n += r }
        pos += n
    }

    override fun close() { runCatching { stream?.close() }; zip.close() }

    companion object {
        const val FAR = 32L * 1024 * 1024

        /** The only game in [file]: its one entry ending in one of [kinds]. Null when there is none, or several. */
        fun only(file: File, kinds: Set<String>): ZipBytes? {
            val zip = ZipFile(file)
            val e = zip.entries().asSequence().take(200).filter { !it.isDirectory && it.name.substringAfterLast('.', "").lowercase() in kinds }.take(2).toList().singleOrNull()
            if (e == null || e.size <= 0) { zip.close(); return null }
            return ZipBytes(zip, { zip.getInputStream(e) }, e.size)
        }
    }
}

internal fun ByteArray.u8(at: Int): Int = this[at].toInt() and 0xff
internal fun ByteArray.le16(at: Int): Int = u8(at) or (u8(at + 1) shl 8)
internal fun ByteArray.be16(at: Int): Int = (u8(at) shl 8) or u8(at + 1)
internal fun ByteArray.le32(at: Int): Long = le16(at).toLong() or (le16(at + 2).toLong() shl 16)
internal fun ByteArray.be32(at: Int): Long = (be16(at).toLong() shl 16) or be16(at + 2).toLong()
internal fun ByteArray.le64(at: Int): Long = le32(at) or (le32(at + 4) shl 32)
internal fun ByteArray.be64(at: Int): Long = (be32(at) shl 32) or be32(at + 4)
internal fun ByteArray.says(at: Int, word: String): Boolean = at >= 0 && at + word.length <= size && word.indices.all { u8(at + it) == word[it].code }
