package io.github.zahakj.tandem.music

import java.io.File

/** Reads the music folders, only where something changed. Blocking; plain files, so it is tested as it is. */
class TuneScan(private val tags: (File) -> Tags, private val stop: () -> Boolean = { false }) {
    /** Files opened for what they say, by the last [run]: 0 when nothing changed. */
    var opened = 0
        private set

    /**
     * The index after a look at [roots], given the one [before]. [all]: folders that look unchanged are listed too (the
     * player asked). A folder that can't be read now (a card taken out) keeps what was known. Null when [stop] called it off.
     * [step] is told after each file how many were opened, and can ask for the index as it stands: a folder half read is in
     * it with the songs found so far, marked so that it is read to its end the next time should this look be cut short.
     */
    fun run(roots: List<File>, before: TuneIndex, all: Boolean = false, step: (Int, () -> TuneIndex) -> Unit = { _, _ -> }): TuneIndex? {
        opened = 0
        val out = LinkedHashMap<String, Shelved>()
        val real = HashSet<String>()
        fun keep(path: String) {
            val f = before.folders[path] ?: return
            if (out.putIfAbsent(path, f) == null) f.dirs.forEach { keep("$path/$it") }
        }
        fun look(dir: File, depth: Int): Boolean {
            if (stop()) return false
            // A link back up would go round for ever.
            if (dir.path in out || depth > DEEP || !real.add(runCatching { dir.canonicalPath }.getOrDefault(dir.path))) return true
            val was = before.folders[dir.path]
            val changed = dir.lastModified()
            var now = was
            if (was == null || was.changed != changed || all) {
                val list = dir.listFiles()
                if (list == null) { keep(dir.path); return true }
                val old = was?.tunes?.associateBy { it.name }.orEmpty()
                val dirs = list.filter { !it.name.startsWith(".") && it.isDirectory }.map { it.name }.sorted()
                val tunes = ArrayList<Tune>()
                val sofar = {
                    val got = tunes.mapTo(HashSet()) { it.name }
                    TuneIndex(before.folders + out + (dir.path to Shelved(dir.path, UNREAD, dirs, tunes + old.values.filter { it.name !in got })))
                }
                for (f in list.sortedBy { it.name }) {
                    if (stop()) return false
                    if (!plays(f.name) || !f.isFile) continue
                    val size = f.length(); val at = f.lastModified()
                    tunes += old[f.name]?.takeIf { it.size == size && it.changed == at }
                        ?: Tune(dir.path, f.name, size, at, read(f)).also { step(opened, sofar) }
                }
                now = Shelved(dir.path, changed, dirs, tunes)
            }
            out[dir.path] = now!!
            return now.dirs.all { look(File(dir, it), depth + 1) }
        }
        for (r in roots) if (r.isDirectory) { if (!look(r, 0)) return null } else keep(r.path)
        return TuneIndex(out)
    }

    private fun read(f: File): Tags { opened++; return runCatching { short(tags(f)) }.getOrDefault(Tags()) }

    /** A file can say a megabyte of title, and all of it would be kept, drawn and written with every favorite. */
    private fun short(t: Tags) = t.copy(title = short(t.title), artist = short(t.artist), album = short(t.album), albumArtist = short(t.albumArtist))
    private fun short(s: String?) = if (s == null || s.length <= TEXT) s else s.substring(0, if (s[TEXT - 1].isHighSurrogate()) TEXT - 1 else TEXT)

    companion object {
        private const val DEEP = 12
        /** Letters of a title or a name that are kept. */
        const val TEXT = 300
        /** No folder was ever changed then. */
        private const val UNREAD = -1L
        val KINDS = setOf("mp3", "ogg", "oga", "opus", "flac", "m4a", "aac", "wav")
        fun plays(name: String): Boolean = !name.startsWith(".") && name.substringAfterLast('.', "").lowercase() in KINDS

        /** "3", "3/12" and "03" are the third. */
        fun number(s: String?): Int = s?.trim()?.takeWhile { it.isDigit() }?.toIntOrNull()?.coerceIn(0, 9999) ?: 0
    }
}
