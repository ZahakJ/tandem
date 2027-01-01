package io.github.zahakj.tandem.music

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** A folder as it was last read: when it changed, the folders in it, and its songs. */
class Shelved(val path: String, val changed: Long, val dirs: List<String>, val tunes: List<Tune>)

/**
 * What the music folders held when they were last read, by folder. Kept as one small file, so that the songs are there
 * at once and a folder that didn't change is never read again. It can always be made anew: nothing of the player's is in it.
 */
class TuneIndex(val folders: Map<String, Shelved>) {
    fun tunes(roots: List<String>): List<Tune> {
        val out = ArrayList<Tune>()
        val seen = HashSet<String>()
        fun walk(path: String) {
            if (!seen.add(path)) return
            val f = folders[path] ?: return
            out += f.tunes
            for (d in f.dirs) walk("$path/$d")
        }
        roots.forEach(::walk)
        return out
    }

    fun write(to: OutputStream) {
        val out = DataOutputStream(BufferedOutputStream(to))
        // Artists and albums repeat on every song: each text is written once, and shared again when read.
        val texts = LinkedHashMap<String, Int>()
        fun id(s: String?): Int = if (s == null) -1 else texts.getOrPut(s) { texts.size }
        val bytes = java.io.ByteArrayOutputStream()
        val body = DataOutputStream(bytes)
        body.writeInt(folders.size)
        for (f in folders.values) {
            body.writeInt(id(f.path)); body.writeLong(f.changed)
            body.writeInt(f.dirs.size); f.dirs.forEach { body.writeInt(id(it)) }
            body.writeInt(f.tunes.size)
            for (t in f.tunes) {
                body.writeInt(id(t.name)); body.writeLong(t.size); body.writeLong(t.changed)
                val g = t.tags
                for (s in arrayOf(g.title, g.artist, g.album, g.albumArtist)) body.writeInt(id(s))
                body.writeShort(g.track); body.writeShort(g.disc); body.writeShort(g.year); body.writeLong(g.ms)
            }
        }
        out.writeInt(MAGIC)
        out.writeInt(texts.size)
        for (s in texts.keys) { val b = s.toByteArray(); out.writeInt(b.size); out.write(b) }
        bytes.writeTo(out)
        out.flush()
    }

    companion object {
        private const val MAGIC = 0x544D5531 // "TMU1": another shape gets another number, and the folders are read again
        val EMPTY = TuneIndex(emptyMap())

        fun read(from: InputStream): TuneIndex? = runCatching {
            val d = DataInputStream(BufferedInputStream(from, 1 shl 16))
            if (d.readInt() != MAGIC) return null
            // Grown as it is read: a count from a damaged file must not ask for gigabytes.
            val texts = ArrayList<String>()
            repeat(count(d)) { val b = ByteArray(count(d)); d.readFully(b); texts += String(b) }
            fun text(): String? = d.readInt().let { if (it < 0) null else texts[it] }
            val out = LinkedHashMap<String, Shelved>()
            repeat(count(d)) {
                val path = text()!!; val changed = d.readLong()
                val dirs = ArrayList<String>(); repeat(count(d)) { dirs += text()!! }
                val tunes = ArrayList<Tune>()
                repeat(count(d)) {
                    val name = text()!!; val size = d.readLong(); val at = d.readLong()
                    tunes += Tune(path, name, size, at, Tags(text(), text(), text(), text(), d.readShort().toInt(), d.readShort().toInt(), d.readShort().toInt(), d.readLong()))
                }
                out[path] = Shelved(path, changed, dirs, tunes)
            }
            TuneIndex(out)
        }.getOrNull()

        private fun count(d: DataInputStream): Int = d.readInt().also { require(it in 0..2_000_000) }

        fun load(f: File): TuneIndex = if (f.isFile) runCatching { f.inputStream().use(::read) }.getOrNull() ?: EMPTY else EMPTY

        fun save(f: File, index: TuneIndex) {
            val tmp = File(f.path + ".tmp")
            tmp.outputStream().use(index::write)
            tmp.renameTo(f)
        }
    }
}
