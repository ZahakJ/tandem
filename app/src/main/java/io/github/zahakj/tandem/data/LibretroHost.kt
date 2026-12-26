package io.github.zahakj.tandem.data

/**
 * Where libretro-thumbnails' pictures are served from: its own server, or the same files in its GitHub repositories
 * (one per system) when that server answers nothing for a system.
 */
enum class LibretroHost(val marker: String) {
    Server("server"),
    GitHub("github");

    /** The address of the picture called [name] in [folder] ("Named_Boxarts"…) of [system] ("Sega - Mega Drive - Genesis"). */
    fun url(system: String, folder: String, name: String): String = when (this) {
        Server -> "https://thumbnails.libretro.com/${Net.enc(system)}/$folder/${Net.enc(name)}.png"
        GitHub -> "https://raw.githubusercontent.com/$ORG/${repository(system)}/$BRANCH/$folder/${Net.enc(name)}.png"
    }

    companion object {
        const val ORG = "libretro-thumbnails"
        const val BRANCH = "master"

        /** The repository of a system: its libretro name with every space an underscore ("Sega - Master System" → "Sega_-_Master_System"). */
        fun repository(system: String): String = system.replace(' ', '_')

        /** GitHub's listing of every file in a system's repository, in one answer. */
        fun treeUrl(system: String): String = "https://api.github.com/repos/$ORG/${repository(system)}/git/trees/$BRANCH?recursive=1"

        /** When GitHub's listings may be asked for again, after it refused one ([refused]); 0 while it answers. */
        @Volatile var gitHubRetryAt = 0L

        /** True when [error] is GitHub saying this address asked too much (403 or 429), not that a repository is missing. */
        fun refused(error: Throwable): Boolean = error is HttpError && (error.code == 403 || error.code == 429)
    }
}

/** The picture names of one folder of a system, and which host listed them (kept on disk, so a cached list knows where to fetch from). */
class LibretroListing(val host: LibretroHost, val names: List<String>) {
    /** The cache file's text: a first line naming the host, then one picture name per line. */
    fun serialize(): String = "#${host.marker}\n" + names.joinToString("\n")

    companion object {
        private const val PICTURE = ".png"

        /** Reads [serialize]'s text; a file with no host line (older ones) came from the server. */
        fun parse(lines: List<String>): LibretroListing {
            val first = lines.firstOrNull().orEmpty()
            val host = LibretroHost.entries.firstOrNull { first == "#${it.marker}" }
            val body = if (first.startsWith("#")) lines.drop(1) else lines
            return LibretroListing(host ?: LibretroHost.Server, body.filter { it.isNotBlank() })
        }

        /** An ordinary file, and one marked as a program, as most of MAME's pictures are. */
        private val FILES = setOf("100644", "100755")

        /**
         * The names of [folder]'s pictures in GitHub's tree answer for a repository, e.g. `"path":"Named_Boxarts/Alien (USA).png",
         * "mode":"100644"` gives `Alien (USA)`. Other folders and types are left out, and so are the symbolic links
         * (mode 120000), many of the repositories' files: the raw address of a link answers with the name of its target
         * as text, not a picture, and the target itself stays listed.
         */
        fun fromGitHubTree(json: String, folder: String): List<String> = fromGitHubTree(json, listOf(folder)).getValue(folder)

        /** The same for several [folders] in one pass: the answer for a system can be over 10 MB. */
        fun fromGitHubTree(json: String, folders: Collection<String>): Map<String, List<String>> = fromGitHubTree(json.reader(), folders)

        /** True when GitHub's answer in [json] lists every file: it cuts a very long one short and says so at its end. */
        fun isWhole(json: java.io.File): Boolean = java.io.RandomAccessFile(json, "r").use { f ->
            val end = ByteArray(minOf(f.length(), 200L).toInt())
            f.seek(f.length() - end.size); f.readFully(end)
            Regex("\"truncated\"\\s*:\\s*false").containsMatchIn(String(end))
        }

        /** The same read piece by piece, so the whole answer is never in memory. */
        fun fromGitHubTree(json: java.io.Reader, folders: Collection<String>): Map<String, List<String>> {
            val out = folders.associateWith { ArrayList<String>() }
            val held = StringBuilder()
            val piece = CharArray(64 * 1024)
            while (true) {
                val n = json.read(piece)
                if (n < 0) break
                held.appendRange(piece, 0, n)
                // The last file may go on in the next piece, and so may the word that begins it.
                val end = held.lastIndexOf(PATH).let { if (it < 0) (held.length - PATH.length).coerceAtLeast(0) else it }
                if (end > 0) { collect(held.substring(0, end), out); held.delete(0, end) }
            }
            collect(held.toString(), out)
            return out
        }

        private fun collect(json: String, out: Map<String, MutableList<String>>) {
            var at = json.indexOf(PATH)
            while (at >= 0) {
                val start = valueAt(json, at + PATH.length)
                val end = if (start < 0) -1 else json.indexOf('"', start)
                if (end < 0) break
                val slash = json.indexOf('/', start)
                val names = if (slash in start until end) out.entries.firstOrNull { (f, _) -> f.length == slash - start && json.startsWith(f, start) }?.value else null
                if (names != null && json.startsWith(PICTURE, end - PICTURE.length) && json.indexOf('/', slash + 1).let { it < 0 || it > end } && end - PICTURE.length > slash + 1) {
                    // The mode is the next field.
                    val mode = json.indexOf(MODE, end).takeIf { it in end..end + 24 }?.let { valueAt(json, it + MODE.length) } ?: -1
                    if (mode >= 0 && FILES.any { json.startsWith(it, mode) }) names += json.substring(slash + 1, end - PICTURE.length)
                }
                at = json.indexOf(PATH, end)
            }
        }

        private const val PATH = "\"path\""
        private const val MODE = "\"mode\""

        /** Where the text value after a field's name starts, inside its quotes; -1 when none follows. */
        private fun valueAt(json: String, from: Int): Int {
            var i = from
            while (i < json.length && (json[i] == ':' || json[i].isWhitespace())) i++
            return if (i < json.length && json[i] == '"') i + 1 else -1
        }

        private val LINK = Regex("""href="([^"?/]+)\.png"""")

        /** The names in the server's own page of a folder. */
        fun fromServerPage(html: String): List<String> {
            val out = ArrayList<String>()
            LINK.eachIn(html) { m -> out += java.net.URLDecoder.decode(m.group(1)!!.replace("+", "%2B"), "UTF-8") }
            return out
        }
    }
}
