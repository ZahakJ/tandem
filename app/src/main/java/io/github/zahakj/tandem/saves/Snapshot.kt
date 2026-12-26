package io.github.zahakj.tandem.saves

import io.github.zahakj.tandem.remote.SafePath
import java.io.FilterInputStream
import java.io.InputStream
import java.security.MessageDigest

/** One file of a save: where it is in the save, how long it is and the SHA-256 of its bytes (lower-case hex). */
data class SaveFile(val path: String, val size: Long, val sha: String)

/**
 * A save as it was at one moment: its kind (which app's way of keeping this game's save) and its files. [hash] names
 * the whole: the same for the same kind, paths and bytes, whatever order the files were found in and whatever their
 * dates. Paths are relative and safe; two that differ only by case are refused, since the PC or the device may not
 * tell them apart. A save that is one file has one path.
 */
class Snapshot(val kind: String, files: Collection<SaveFile>) {
    val files: List<SaveFile> = files.sortedBy { it.path }
    val bytes: Long get() = files.sumOf { it.size }
    /** No files, or nothing in them: never a reason to replace or remove a save anywhere. */
    val empty: Boolean get() = files.isEmpty() || bytes == 0L

    val hash: String by lazy {
        val d = MessageDigest.getInstance("SHA-256")
        d.update("tandem-save 1\n$kind\n".toByteArray(Charsets.UTF_8))
        for (f in this.files) d.update("${f.sha} ${f.size} ${f.path}\n".toByteArray(Charsets.UTF_8))
        Hashes.hex(d.digest())
    }

    init {
        if (!kind(kind)) throw SaveDamaged("not a save kind")
        problem(this.files)?.let { throw SaveDamaged(it) }
    }

    override fun equals(other: Any?) = other is Snapshot && other.hash == hash
    override fun hashCode() = hash.hashCode()

    companion object {
        private val KIND = Regex("[a-z0-9][a-z0-9._@-]{0,63}")
        fun kind(k: String) = KIND.matches(k)

        /** Why [files] can't be a save, or null: an unsafe path, the same path twice (in any letter case), a file inside a file. */
        fun problem(files: List<SaveFile>): String? {
            val seen = HashSet<String>()
            for (f in files) {
                if (!SafePath.path(f.path)) return "unsafe path"
                if (f.size < 0 || !Hashes.isSha(f.sha)) return "bad file line"
                if (!seen.add(f.path.lowercase())) return "the same path twice"
            }
            for (f in files) {
                var at = f.path.lowercase()
                while ('/' in at) { at = at.substringBeforeLast('/'); if (at in seen) return "a file inside a file" }
            }
            return null
        }
    }
}

object Hashes {
    private const val HEX = "0123456789abcdef"
    fun hex(b: ByteArray): String = buildString(b.size * 2) { for (x in b) { append(HEX[(x.toInt() shr 4) and 15]); append(HEX[x.toInt() and 15]) } }
    fun isHex(s: String) = s.isNotEmpty() && s.all { it in HEX }
    fun isSha(s: String) = s.length == 64 && isHex(s)
    fun sha(b: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(b))
    fun sha(s: String): String = sha(s.toByteArray(Charsets.UTF_8))

    /** The SHA-256 and length of everything [input] gives; closes it. */
    fun of(input: InputStream): Pair<String, Long> {
        val c = Counting(input)
        c.use { val buf = ByteArray(64 * 1024); while (it.read(buf) >= 0) Unit }
        return c.sha() to c.count
    }

    /** A stream that hashes what goes through it: [sha] is of the bytes actually read. */
    class Counting(input: InputStream) : FilterInputStream(input) {
        private val d = MessageDigest.getInstance("SHA-256")
        var count = 0L
            private set
        override fun read(): Int { val b = super.read(); if (b >= 0) { d.update(b.toByte()); count++ }; return b }
        override fun read(b: ByteArray, off: Int, len: Int): Int { val n = super.read(b, off, len); if (n > 0) { d.update(b, off, n); count += n }; return n }
        override fun markSupported() = false
        fun sha(): String = hex((d.clone() as MessageDigest).digest())
    }
}

/**
 * A snapshot as it is written on the PC (the "manifest" of a kept save): plain lines a person can read. Who made it
 * and when are for showing only. [parse] trusts nothing: every line must be as expected, every path safe, and the
 * whole must hash to the name it was asked for.
 */
class Version(val snapshot: Snapshot, val device: String, val deviceName: String, val time: Long) {
    fun text(): String = buildString {
        append("tandem-save 1\n")
        append("kind ${snapshot.kind}\n")
        append("device $device ${deviceName.filter { it >= ' ' }.take(60)}\n")
        append("time $time\n")
        for (f in snapshot.files) append("file ${f.sha} ${f.size} ${f.path}\n")
    }

    companion object {
        const val LONGEST = 4 * 1024 * 1024

        fun parse(text: String, hash: String): Version {
            val lines = text.split('\n')
            if (lines.size < 5 || lines[0] != "tandem-save 1" || lines.last().isNotEmpty()) throw SaveDamaged("not a save description")
            val kind = lines[1].removePrefix("kind ").takeIf { lines[1].startsWith("kind ") && Snapshot.kind(it) } ?: throw SaveDamaged("no kind")
            if (!lines[2].startsWith("device ")) throw SaveDamaged("no device")
            val dev = lines[2].removePrefix("device ")
            val time = lines[3].removePrefix("time ").takeIf { lines[3].startsWith("time ") }?.toLongOrNull() ?: throw SaveDamaged("no time")
            val files = lines.subList(4, lines.size - 1).map { l ->
                val p = l.split(' ', limit = 4)
                if (p.size != 4 || p[0] != "file") throw SaveDamaged("bad file line")
                SaveFile(p[3], p[2].toLongOrNull() ?: throw SaveDamaged("bad file line"), p[1])
            }
            val snap = Snapshot(kind, files)
            if (snap.files != files) throw SaveDamaged("files out of order")
            if (snap.hash != hash) throw SaveDamaged("description doesn't match its name")
            return Version(snap, dev.substringBefore(' '), dev.substringAfter(' ', ""), time)
        }
    }
}

/** A save's files with a way to read each: what is uploaded, converted or put in place. [time] is for showing only. */
class Content(val snapshot: Snapshot, val time: Long, val open: (SaveFile) -> InputStream)

/**
 * The first [most] bytes of a stream, or all of it when it is shorter. In place of InputStream.readNBytes, which
 * Android has only from version 13.
 */
internal fun InputStream.upTo(most: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < most) {
        val n = read(buf, 0, minOf(buf.size, most - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
