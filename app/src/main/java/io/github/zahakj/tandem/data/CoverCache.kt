package io.github.zahakj.tandem.data

/**
 * `covers.tsv`: each game's cover pictures as last read (ui.CoverArts), so the first cover drawn after a start is the
 * one the game had, chosen by the same rule from the same pictures, before any folder or picture is looked at. A line
 * per picture, a game's lines together and in order: its key, what the picture is, its width and height, the file's
 * size and date, and its path.
 */
object CoverCache {
    const val HEADER = "# tandem covers 1"

    data class Entry(val path: String, val source: CoverSource, val width: Int, val height: Int, val size: Long, val modified: Long)

    fun text(games: Map<String, List<Entry>>): String = buildString {
        append(HEADER).append('\n')
        for ((key, list) in games) {
            // A name with a tab or a line break in it is read again at every start instead.
            if (list.isEmpty() || (list.map { it.path } + key).any { s -> s.any { it == '\t' || it == '\n' || it == '\r' } }) continue
            for (e in list) append(key).append('\t').append(e.source.name).append('\t').append(e.width).append('\t').append(e.height).append('\t')
                .append(e.size).append('\t').append(e.modified).append('\t').append(e.path).append('\n')
        }
    }

    /** The games in [text]; nothing from another version's file, and a line that can't be read is skipped. */
    fun read(text: String): Map<String, List<Entry>> {
        val lines = text.lineSequence().iterator()
        if (!lines.hasNext() || lines.next() != HEADER) return emptyMap()
        val sources = CoverSource.entries.associateBy { it.name }
        val out = LinkedHashMap<String, MutableList<Entry>>()
        for (line in lines) {
            val p = line.split('\t')
            if (p.size != 7) continue
            val w = p[2].toIntOrNull()?.takeIf { it > 0 } ?: continue
            val h = p[3].toIntOrNull()?.takeIf { it > 0 } ?: continue
            // Read whole before the game is named: one with no picture left isn't in the list at all.
            val e = Entry(p[6], sources[p[1]] ?: continue, w, h, p[4].toLongOrNull() ?: continue, p[5].toLongOrNull() ?: continue)
            out.getOrPut(p[0]) { ArrayList(4) } += e
        }
        return out
    }
}
