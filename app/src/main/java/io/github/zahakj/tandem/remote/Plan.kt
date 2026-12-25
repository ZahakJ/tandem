package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.DeletePlanner
import kotlinx.serialization.Serializable

/** One file a download brings: where it is on the PC, and [to], where it goes inside the system's folder here. */
@Serializable
data class Part(
    val path: String,
    val size: Long,
    val modified: Long = 0,
    val md5: String? = null,
    val ref: String? = null,
    val to: String,
    /** The version being fetched, to go on with after a stop ([RemoteStream.validator]). */
    val validator: String? = null,
    /** All of it is here and checked. */
    val got: Boolean = false,
) {
    val remote: RemoteFile get() = RemoteFile(path, size, modified, md5, ref)
}

/** Which files a game is made of: itself, its discs, and every track its sheets list, read from the PC. */
object Plans {
    private val SHEETS = setOf("cue", "gdi", "m3u", "m3u8")
    private const val MAX_SHEET = 256 * 1024
    private const val MOST_PARTS = 5_000

    /** Blocking. Throws [SourceError] when the PC can't be read or the game is no longer there. */
    fun make(source: Source, index: RemoteIndex, game: RemoteGame, discs: List<String> = emptyList()): List<Part> {
        val folder = game.path.substringBeforeLast('/', "")
        val within = if (folder.isEmpty()) "" else "$folder/"
        // The game's own folders under the system's folder are kept, so it is found in the same place here.
        val under = game.home.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        val out = LinkedHashMap<String, Part>()
        fun add(f: RemoteFile) {
            if (f.path in out) return
            if (out.size >= MOST_PARTS) throw SourceError(SourceError.Kind.TooBig)
            // A part outside the game's own folder has no safe place here.
            if (!f.path.startsWith(within)) throw SourceError(SourceError.Kind.Gone)
            out[f.path] = Part(f.path, f.size, f.modified, f.md5, f.ref, under + f.path.removePrefix(within))
        }
        if (game.folder) {
            index.under(game.path).forEach(::add)
        } else {
            fun visit(path: String, depth: Int) {
                val f = index.file(path) ?: return
                if (f.path in out) return
                add(f)
                if (depth < 3) partsOf(source, index, f).forEach { visit(it, depth + 1) }
            }
            visit(game.path, 0)
            discs.forEach { visit(it, 1) }
        }
        if (out.isEmpty()) throw SourceError(SourceError.Kind.Gone)
        // The game's own file lands last: until every part is there, the scanner sees no game.
        return out.values.sortedBy { it.path == game.path }
    }

    private fun partsOf(source: Source, index: RemoteIndex, sheet: RemoteFile): List<String> {
        val ext = sheet.name.substringAfterLast('.', "").lowercase()
        val stem = sheet.name.substringBeforeLast('.')
        val dir = sheet.path.substringBeforeLast('/', "")
        val names = when (ext) {
            "ccd" -> listOf("$stem.img", "$stem.sub")
            "mds" -> listOf("$stem.mdf")
            in SHEETS -> {
                if (sheet.size > MAX_SHEET) return emptyList()
                val text = source.open(sheet).use { s ->
                    val b = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192)
                    while (true) { val n = s.stream.read(buf); if (n < 0) break; b.write(buf, 0, n); if (b.size() > MAX_SHEET) return emptyList() }
                    String(b.toByteArray(), Charsets.UTF_8)
                }
                DeletePlanner.listedIn(ext, text.lines())
            }
            else -> return emptyList()
        }
        return names.mapNotNull { n ->
            val p = SafePath.beside(sheet.path, n) ?: return@mapNotNull null
            // Sheets written on Windows don't mind capitals.
            index.file(p)?.path ?: index.inFolder(p.substringBeforeLast('/', "")).firstOrNull { it.equals(p.substringAfterLast('/'), true) }
                ?.let { if (dir.isEmpty() && '/' !in p) it else p.substringBeforeLast('/', "") + "/" + it }
        }.distinct()
    }
}
