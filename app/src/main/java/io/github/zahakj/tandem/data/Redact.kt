package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.GameFinder

/**
 * Takes what a bug report must never carry out of a log line or a summary: secrets ([Redactor.secrets]: account
 * keys, passwords, tokens and user names Tandem knows, written out wherever they appear), the names of hidden games
 * ([Redactor.hidden], titles and file names), e-mail addresses, IP addresses, the values of key=, token=,
 * password=-like parameters, long tokens, content:// links, and in every file path the names of its folders and
 * files beyond those Tandem knows ([Redactor.safeNames]: ROMs, tandem, system folders…), so neither a game's name
 * nor a user's shows. Pure, so it is unit tested.
 */
class Redactor(
    secrets: Collection<String> = emptyList(),
    hidden: Collection<String> = emptyList(),
    safeNames: Collection<String> = emptyList(),
    games: Collection<String> = emptyList(),
    /** Every game's names, for [crash]. */
    titles: Collection<String> = emptyList(),
) {
    private val secrets = secrets.map { it.trim() }.filter { it.length >= 3 }.distinct().sortedByDescending { it.length }
    private val hidden = hidden.map { it.trim() }.filter { it.length >= 2 }.distinct().sortedByDescending { it.length }
    /** Every game's key ("psx/Game (USA).chd") and file name: a log line that names one says which game it is. */
    private val games = Names(games)
    private val titles = Names(titles)
    private val safe = (SAFE + safeNames.map { it.lowercase() }).toSet()

    fun line(text: String): String {
        var t = text
        for (s in secrets) t = t.replace(s, SECRET, ignoreCase = true)
        for (h in hidden) t = t.replace(h, HIDDEN, ignoreCase = true)
        t = games.outOf(t, GAME)
        t = FILE_URI.replace(t) { m -> m.groupValues[1] + path(m.groupValues[2]) }
        t = CONTENT.replace(t) { m -> m.groupValues[1] + "/" + REDACTED }
        t = DOC_ID.replace(t) { m -> m.groupValues[1] + path("/" + m.groupValues[2]).drop(1) }
        t = URL_USER.replace(t) { m -> m.groupValues[1] + REDACTED + "@" }
        t = EMAIL.replace(t, "<email>")
        t = BEARER.replace(t) { m -> m.groupValues[1] + REDACTED }
        t = PARAM.replace(t) { m -> m.groupValues[1] + m.groupValues[2] + REDACTED }
        t = IPV4.replace(t, "<ip>")
        t = IPV6.replace(t, "<ip>")
        t = MAC.replace(t, "<mac>")
        t = PATH.replace(t) { m -> path(m.value) }
        t = TOKEN.replace(t, REDACTED)
        return t
    }

    /**
     * [line] for what a crash says: its words may hold a game's name alone, so those go too, and so does anything
     * between quotes that reads like a name. Lines that only say where in the code it was are left to [line].
     */
    fun crash(text: String): String {
        val t = line(text)
        if (FRAME.containsMatchIn(t)) return t
        return QUOTED.replace(titles.outOf(t, GAME, words = true)) { m ->
            val said = m.value
            val mark = said.first()
            val closed = said.length > 1 && said.last() == (if (mark == '“') '”' else mark)
            val inside = said.substring(1, said.length - if (closed) 1 else 0)
            // A quote never closed was cut off, perhaps in the middle of a name.
            if (PLACEHOLDER.matches(inside) || closed && !NAMELIKE.containsMatchIn(inside)) said else mark + TEXT + if (closed) said.last() else ""
        }
    }

    fun text(text: String): String = text.lineSequence().joinToString("\n") { line(it) }

    /** A path with every name Tandem doesn't know replaced, keeping a file's extension: /storage/emulated/0/ROMs/psx/<name>.chd. */
    private fun path(p: String): String {
        val parts = p.split('/')
        return parts.mapIndexed { i, part ->
            when {
                part.isBlank() -> part
                part.lowercase() in safe -> part
                part.all { it.isDigit() } -> part
                // An SD card's volume id (1A2B-3C4D) says nothing about anyone.
                VOLUME.matches(part) -> part
                // A file keeps its kind: "<name>.chd".
                i == parts.lastIndex && EXT.containsMatchIn(part) -> "<name>." + EXT.findAll(part).last().groupValues[1]
                else -> "<name>"
            }
        }.joinToString("/")
    }

    companion object {
        const val REDACTED = "<redacted>"
        const val SECRET = "<secret>"
        const val HIDDEN = "<hidden game>"
        const val GAME = "<game>"
        const val TEXT = "<text>"

        /** The names of every game [meta] holds details of, whether it is in the library now or not. */
        fun names(meta: Map<String, GameMeta>): List<String> =
            meta.flatMap { (k, m) -> k.substringAfter('/').let { f -> listOfNotNull(f.substringBeforeLast('.'), GameFinder.cleanTitle(f.substringBeforeLast('.')), m.title) } }

        /** A line of a stack trace, by itself or in a log. */
        private val FRAME = Regex("""(?:^|: )\s*at (?:[\w$<>/-]+\.){2,}[\w$<>-]+\([^()]*\)\s*$""")
        /**
         * Each quote with the one that closes it, or the end of the line. All are taken in turn, also those that stay:
         * else the end of one and the start of the next would pass for a pair. An apostrophe inside a word is no quote,
         * and as one can also end a word, a single quote reaches to the last that could close it.
         */
        private val QUOTED = Regex(""""[^"]*(?:"|$)|“[^”]*(?:”|$)|(?<![\p{L}\p{N}])'(?:.*'(?![\p{L}\p{N}])|.*$)""")
        /** A space or a letter beyond English: what is between the quotes reads like a name. */
        private val NAMELIKE = Regex("""[\s\x{80}-\x{10ffff}]""")
        /** What stands for something already taken out. */
        private val PLACEHOLDER = Regex("""<[a-z ]+>""")

        /** Folder and file names that are Android's, Tandem's or a frontend's, never a person's or a game's. */
        val SAFE = setOf(
            "storage", "emulated", "sdcard", "self", "primary", "data", "user", "user_de", "mnt", "media", "android", "obb",
            "files", "cache", "code_cache", "shared_prefs", "databases", "app", "system", "vendor", "product", "apex", "proc",
            "dev", "lib", "lib64", "framework", "home", "tmp", "etc", "roms", "tandem", "reports", "downloaded_media", "manuals", "notes",
            "screenshots", "clips", "backups", "backup", "platforms", "themes", "bios", "saves", "states", "covers", "box2dfront",
            "hero", "logo", "logos", "marquees", "wheel", "fanart", "screenshot_title", "titlescreens", "videos", "icon",
            "es-de", "gamelists", "3dboxes", "backcovers", "miximages", "physicalmedia",
            "io.github.zahakj.tandem", "base.apk", "platforms.json", "settings.json", "library.json", "own.json", "home.json",
            "sessions.json", "icon-grid.json", "download", "documents", "pictures", "music", "movies", "dcim", "0",
        )
        private val CONTENT = Regex("""(content://[A-Za-z0-9._-]+)/\S+""", RegexOption.IGNORE_CASE)
        /** A file:// link: its path is cleaned like any other (the three slashes keep [PATH] from seeing it). */
        private val FILE_URI = Regex("""(file://)(/[^\s"'<>,;]*)""", RegexOption.IGNORE_CASE)
        /** A storage document id, "primary:ROMs/psx/Game.chd" or "1A2B-3C4D:…", as Android's document links write them. */
        private val DOC_ID = Regex("""(?<![\w%])((?:primary|[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}):)([^\s"'<>,;:]+/[^\s"'<>,;:]*|[^\s"'<>,;:/]+\.[A-Za-z0-9]{1,5}\b)""")
        private val URL_USER = Regex("""(\b[a-z][a-z0-9+.-]*://)[^\s/@:]+(?::[^\s/@]*)?@""", RegexOption.IGNORE_CASE)
        private val EMAIL = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
        private val PARAM = Regex(
            """\b((?:api[_-]?key|apikey|key|token|access[_-]?token|auth|authorization|password|passwd|pwd|secret|sspassword|devpassword|ssid|username|user|login|steamid|steamkey|client[_-]?secret)\b\s*)([=:]\s*"?)(?!(?:Bearer|Basic|OAuth)\s|<)[^\s&",;]+""",
            RegexOption.IGNORE_CASE,
        )
        private val BEARER = Regex("""(\b(?:Bearer|Basic|OAuth)\s+)[A-Za-z0-9._~+/=-]+""", RegexOption.IGNORE_CASE)
        private val IPV4 = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
        private val IPV6 = Regex("""\b(?:[0-9a-fA-F]{1,4}:){5,7}[0-9a-fA-F]{1,4}\b|(?<![\w:])(?:[0-9a-fA-F]{1,4}:)+:(?:[0-9a-fA-F]{1,4}:?)*[0-9a-fA-F]{0,4}""")
        private val MAC = Regex("""\b(?:[0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}\b""")
        /** A file path. Its names may hold spaces ("Final Fantasy VII (USA).chd"): it ends at a comma, a quote or the line's end. */
        private val PATH = Regex("""(?<![\w.:/])/(?:[^/:"'<>|,;=\n]+/)*[^/:"'<>|,;=\n]*""")
        private val EXT = Regex("""\.([A-Za-z0-9]{1,5})(?![A-Za-z0-9])""")
        private val VOLUME = Regex("""[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}""")
        /** Long runs of letters and digits mixed (keys, tokens, hashes): 24 characters or more, with a digit and a letter; not the names R8 gives to lambdas. */
        private val TOKEN = Regex("""\b(?!ExternalSyntheticLambda\d+\b)(?=[A-Za-z0-9_-]*\d)(?=[A-Za-z0-9_-]*[A-Za-z])[A-Za-z0-9_-]{24,}\b""")
    }
}

/** Which lines of a `logcat -v threadtime` dump are Tandem's own: its tags (Tandem, TandemPerf…) and its crashes. Pure. */
object ReportLog {
    /** "11-26 12:30:45.123  1234  1250 W Tandem  : message": the tag. */
    private val HEAD = Regex("""^\d\d-\d\d \d\d:\d\d:\d\d\.\d+\s+\d+\s+\d+ [VDIWEFA] (.+?)\s*: ?""")

    fun tagOf(line: String): String? = HEAD.find(line)?.groupValues?.get(1)?.trim()

    fun ours(lines: List<String>): List<String> = lines.filter { l ->
        val tag = tagOf(l) ?: return@filter false
        tag.startsWith("Tandem") || tag == "AndroidRuntime"
    }
}

/** Names to look for in a text, tens of thousands of them, by how they begin: each place in the text is looked at once. */
private class Names(all: Collection<String>) {
    private val byStart = all.map { it.trim() }.filter { it.length >= 3 }.distinct().groupBy { start(it, 0) }.mapValues { (_, l) -> l.sortedByDescending { it.length } }

    private fun start(s: String, i: Int): Long = (s[i].lowercaseChar().code.toLong() shl 32) or (s[i + 1].lowercaseChar().code.toLong() shl 16) or s[i + 2].lowercaseChar().code.toLong()

    /** [text] with [mark] for every name, the longest first; with [words] only where it is a word of its own ("Ico" isn't in "Unicode"). */
    fun outOf(text: String, mark: String, words: Boolean = false): String {
        if (byStart.isEmpty()) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val hit = if (i + 3 > text.length || (words && i > 0 && text[i - 1].isLetterOrDigit())) null else byStart[start(text, i)]?.firstOrNull { n ->
                text.regionMatches(i, n, 0, n.length, ignoreCase = true) && !(words && i + n.length < text.length && text[i + n.length].isLetterOrDigit())
            }
            if (hit == null) out.append(text[i++]) else { out.append(mark); i += hit.length }
        }
        return out.toString()
    }
}
