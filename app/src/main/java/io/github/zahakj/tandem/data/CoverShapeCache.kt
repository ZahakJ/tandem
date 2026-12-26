package io.github.zahakj.tandem.data

import java.io.File

/**
 * `cover-shapes.tsv`, where the Shelf and Spotlight keep each cover's measured shape across launches (ui.CoverShapes).
 * A shape belongs to one picture: a line holds the game's key, the shape, and the picture's path, size and time, and
 * is only taken back while the game's cover is still that very picture. A cover picked or scraped since, a box scan
 * that now comes before an icon, or the same file edited is measured again. A file from before this format (no
 * [HEADER]) is dropped whole: its shapes were kept by size alone, and a Switch 2 game's square icon outlived the fix
 * that put it in its case.
 */
object CoverShapeCache {
    const val HEADER = "# tandem cover shapes 2"

    /** The picture a shape was measured from. */
    data class Stamp(val path: String, val size: Long, val modified: Long) {
        fun matches(f: File): Boolean = f.path == path && f.length() == size && f.lastModified() == modified

        companion object {
            fun of(f: File) = Stamp(f.path, f.length(), f.lastModified())
        }
    }

    /**
     * The shapes to put right after a scrape: of the pictures in [known] (by any id, with the game's key), those saved over
     * in the same place, measured again. One that is gone or can't be read keeps the shape it had.
     */
    fun replaced(known: Map<String, Pair<String, Stamp>>, measure: (File) -> Float?): Map<String, Pair<Float, Stamp>> {
        val out = LinkedHashMap<String, Pair<Float, Stamp>>()
        for ((id, kept) in known) {
            val file = File(kept.second.path)
            if (kept.second.matches(file) || !file.isFile) continue
            val stamp = Stamp.of(file)
            measure(file)?.let { out[id] = it to stamp }
        }
        return out
    }

    fun line(key: String, ratio: Float, stamp: Stamp): String = "$key\t$ratio\t${stamp.path}\t${stamp.size}\t${stamp.modified}"

    fun text(lines: List<String>): String = (listOf(HEADER) + lines).joinToString("\n")

    /** True when [lines] are in this format; anything else is dropped. */
    fun current(lines: List<String>): Boolean = lines.firstOrNull()?.trim() == HEADER

    /**
     * The shapes in [lines] still good, by game key: [cover] gives a game's cover picture now, or null for a game not in
     * the library or one whose shape isn't measured at all (a Switch game's is its case's).
     */
    fun read(lines: List<String>, cover: (String) -> File?): Map<String, Pair<Float, Stamp>> {
        if (!current(lines)) return emptyMap()
        val out = LinkedHashMap<String, Pair<Float, Stamp>>()
        for (line in lines.drop(1)) {
            val parts = line.split('\t')
            if (parts.size != 5) continue
            val ratio = parts[1].toFloatOrNull()?.takeIf { it > 0f } ?: continue
            val stamp = Stamp(parts[2], parts[3].toLongOrNull() ?: continue, parts[4].toLongOrNull() ?: continue)
            val file = cover(parts[0]) ?: continue
            if (!stamp.matches(file)) continue
            out[parts[0]] = ratio to stamp
        }
        return out
    }
}
