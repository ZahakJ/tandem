package io.github.zahakj.tandem

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File
import java.io.FileNotFoundException
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.channels.FileChannel
import java.nio.charset.Charset
import java.nio.file.CopyOption
import java.nio.file.Files
import java.nio.file.OpenOption
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.ConcurrentHashMap

/**
 * Debug builds only: a test app shows the handheld's real files, so nothing in it can delete, move, rename or overwrite
 * one. Everything that does so goes through here, put there while a debug build is made (`GuardCalls` in
 * app/build.gradle.kts): the pages know nothing of it, and a release has neither this class nor any call to it.
 *
 * Refused is what is on shared storage or in another app's own folder, except this app's folders, the folder
 * [TEST_FOLDER] at the top of a storage, and single files this very run made where there was none. Among what Tandem
 * keeps for itself there (ROMs/tandem) nothing new is made either: the player's own Tandem reads it and acts on it, and
 * would put a save in place that a test app left waiting. A refusal looks like storage that can't be written, and is logged.
 */
object TestGuard {
    /** The one folder for tests, at the top of internal storage or a card: made-up games go here. */
    const val TEST_FOLDER = "TandemTest"

    /** For tests: a folder that stands for the top of internal storage. */
    @JvmStatic internal var standIn: String? = null

    private val made: MutableSet<String> = ConcurrentHashMap.newKeySet()

    // Which paths

    private const val INTERNAL = "/storage/emulated/0"
    private val pkg = Regex.escape(BuildConfig.APPLICATION_ID)
    private val aliases = listOf(
        Regex("^/(?:sdcard|storage/self/primary|storage/sdcard0|storage/emulated/legacy|mnt/sdcard|mnt/(?:user|pass_through|androidwritable|installer)/[0-9]+/primary)(?=/|$)") to INTERNAL,
        Regex("^/data/media/(?=[0-9])") to "/storage/emulated/",
        Regex("^/mnt/(?:media_rw|(?:user|pass_through|androidwritable|installer)/[0-9]+|runtime/[a-z]+)/") to "/storage/",
        Regex("^/data/(?:data|user/[0-9]+|user_de/[0-9]+)/") to "/data/user/0/",
    )
    private val above = setOf("/", "/storage", "/storage/emulated", "/storage/self", "/mnt", "/mnt/media_rw", "/data", "/data/media", "/data/data", "/data/user", "/data/user/0", "/data/user_de", "/data/user_de/0")
    private val guarded = Regex("^/(?:storage|data/user/0)/.*")
    private val open = Regex("^(?:/storage/(?:emulated/[0-9]+|(?!emulated/|self/)[^/]+)/(?:Android/(?:data|media|obb)/$pkg|$TEST_FOLDER)|/data/user/0/$pkg)(?:/.*)?$")

    /** What Tandem keeps on shared storage, for every Tandem on the handheld. */
    private val kept = Regex("/tandem(?:/|$)", RegexOption.IGNORE_CASE)

    /** [path] by its one name: no `..`, and each other name of the same storage written as the usual one. */
    private fun plain(path: String): String {
        val parts = ArrayList<String>()
        for (p in path.split('/')) when (p) { "", "." -> Unit; ".." -> parts.removeLastOrNull(); else -> parts += p }
        var p = "/" + parts.joinToString("/")
        standIn?.let { if (p == it || p.startsWith("$it/")) p = INTERNAL + p.substring(it.length) }
        for ((from, to) in aliases) p = from.replaceFirst(p, to)
        return p
    }

    /** Whether what is at [path] may be changed. By the name alone. */
    @JvmStatic fun allows(path: String): Boolean = plain(path).let { it !in above && (!guarded.matches(it) || open.matches(it)) }

    /** The file itself, wherever links lead. */
    private fun real(f: File): String = try { f.canonicalPath } catch (_: IOException) { f.absolutePath }

    /** The name [f] in its folder, wherever links lead to that: what a delete or a rename changes. */
    private fun entry(f: File): String {
        val a = f.absoluteFile
        // "x/.." and "x/." name another entry than they say.
        return if (a.name == ".." || a.name == ".") real(a) else a.parentFile?.let { File(real(it), a.name).path } ?: a.path
    }

    private fun there(f: File) = Files.exists(f.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)

    private fun refuse(what: String, path: String): Boolean { runCatching { Log.w("TestGuard", "Refused to $what $path") }; return false }

    private fun mayRemove(f: File, what: String): Boolean =
        entry(f).let { p -> allows(p) || (plain(p) in made && !f.isDirectory) || refuse(what, f.path) }

    private fun mayWrite(f: File): Boolean {
        val p = real(f)
        if (allows(p) || plain(p) in made) return true
        if (there(f)) return refuse("overwrite", f.path)
        if (kept.containsMatchIn(plain(p))) return refuse("make", f.path)
        made += plain(p)
        return true
    }

    private fun remove(f: File, what: String) { if (!mayRemove(f, what)) throw FileNotFoundException("${f.path}: refused to $what in a test app") }
    private fun write(f: File) { if (!mayWrite(f)) throw FileNotFoundException("${f.path}: refused to overwrite in a test app") }

    // The calls, each with its own name and arguments (GuardCalls)

    @JvmStatic fun delete(f: File): Boolean = mayRemove(f, "delete") && f.delete()
    /** Android's shared storage makes nothing over a file that is there: what this makes is this run's own. */
    @JvmStatic fun createNewFile(f: File): Boolean = !there(f) && mayWrite(f) && f.createNewFile()
    @JvmStatic fun renameTo(f: File, to: File): Boolean = mayRemove(f, "move") && mayWrite(to) && f.renameTo(to)

    /** A second name for a file: writing to one changes the other, so both must be ours to write. */
    @JvmStatic fun link(from: String, to: String) { write(File(from)); write(File(to)); android.system.Os.link(from, to) }

    /** As Kotlin's, asked again for each file in it: a link inside may lead out. */
    @JvmStatic fun deleteRecursively(f: File): Boolean =
        mayRemove(f, "delete") && f.walkBottomUp().fold(true) { ok, x -> (delete(x) || !x.exists()) && ok }

    @JvmStatic fun writeText(f: File, text: String, charset: Charset) { write(f); f.writeText(text, charset) }
    @JvmStatic fun `writeText$default`(f: File, text: String, charset: Charset?, given: Int, x: Any?) = writeText(f, text, charset.takeIf { given and 2 == 0 } ?: Charsets.UTF_8)
    @JvmStatic fun appendText(f: File, text: String, charset: Charset) { write(f); f.appendText(text, charset) }
    @JvmStatic fun `appendText$default`(f: File, text: String, charset: Charset?, given: Int, x: Any?) = appendText(f, text, charset.takeIf { given and 2 == 0 } ?: Charsets.UTF_8)
    @JvmStatic fun writeBytes(f: File, bytes: ByteArray) { write(f); f.writeBytes(bytes) }
    @JvmStatic fun appendBytes(f: File, bytes: ByteArray) { write(f); f.appendBytes(bytes) }

    @JvmStatic fun copyTo(f: File, to: File, overwrite: Boolean, buffer: Int): File { write(to); return f.copyTo(to, overwrite, buffer) }
    @JvmStatic fun `copyTo$default`(f: File, to: File, overwrite: Boolean, buffer: Int, given: Int, x: Any?): File =
        copyTo(f, to, given and 2 == 0 && overwrite, if (given and 4 == 0) buffer else DEFAULT_BUFFER_SIZE)

    @JvmStatic fun copyRecursively(f: File, to: File, overwrite: Boolean, onError: (File, IOException) -> OnErrorAction): Boolean {
        // Into a folder that is there, it may replace what is in it; among what Tandem keeps, nothing new is made.
        if (!allows(real(to)) && (there(to) || kept.containsMatchIn(plain(real(to))))) {
            refuse("overwrite", to.path)
            onError(to, FileNotFoundException("${to.path}: refused to overwrite in a test app"))
            return false
        }
        return f.copyRecursively(to, overwrite, onError)
    }
    @JvmStatic fun `copyRecursively$default`(f: File, to: File, overwrite: Boolean, onError: ((File, IOException) -> OnErrorAction)?, given: Int, x: Any?): Boolean =
        copyRecursively(f, to, given and 2 == 0 && overwrite, onError.takeIf { given and 4 == 0 } ?: { _, e -> throw e })

    @JvmStatic fun delete(p: Path) { remove(p.toFile(), "delete"); Files.delete(p) }
    @JvmStatic fun deleteIfExists(p: Path): Boolean { remove(p.toFile(), "delete"); return Files.deleteIfExists(p) }
    @JvmStatic fun move(p: Path, to: Path, how: Array<CopyOption>): Path { remove(p.toFile(), "move"); write(to.toFile()); return Files.move(p, to, *how) }
    @JvmStatic fun copy(p: Path, to: Path, how: Array<CopyOption>): Path { write(to.toFile()); return Files.copy(p, to, *how) }
    @JvmStatic fun copy(from: InputStream, to: Path, how: Array<CopyOption>): Long { write(to.toFile()); return Files.copy(from, to, *how) }
    @JvmStatic fun write(p: Path, bytes: ByteArray, how: Array<OpenOption>): Path { write(p.toFile()); return Files.write(p, bytes, *how) }
    @JvmStatic fun newOutputStream(p: Path, how: Array<OpenOption>): OutputStream { write(p.toFile()); return Files.newOutputStream(p, *how) }

    /** `FileChannel.open`. */
    @JvmStatic fun open(p: Path, how: Array<OpenOption>): FileChannel {
        if (how.any { it != StandardOpenOption.READ }) write(p.toFile())
        return FileChannel.open(p, *how)
    }

    /** `ParcelFileDescriptor.open`. */
    @JvmStatic fun open(f: File, mode: Int): ParcelFileDescriptor {
        if (mode != ParcelFileDescriptor.MODE_READ_ONLY) write(f)
        return ParcelFileDescriptor.open(f, mode)
    }

    /** A document another app keeps: only an empty one is written, as the file picker makes for a new name. */
    @JvmStatic fun openOutputStream(r: ContentResolver, uri: Uri): OutputStream? {
        val holds = r.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0
        if (holds != 0L) { refuse("overwrite", uri.toString()); throw FileNotFoundException("$uri: refused to overwrite in a test app") }
        return r.openOutputStream(uri)
    }

    // Before a constructor that opens a file

    @JvmStatic fun opens(f: File) = write(f)
    @JvmStatic fun opens(f: File, append: Boolean) = write(f)
    @JvmStatic fun opens(f: File, mode: String) { if (mode != "r") write(f) }
    @JvmStatic fun opens(path: String) = write(File(path))
    @JvmStatic fun opens(path: String, append: Boolean) = write(File(path))
    @JvmStatic fun opens(path: String, mode: String) { if (mode != "r") write(File(path)) }
    @JvmStatic fun opens(path: String, format: Int) = write(File(path))

    // Commands

    @JvmStatic fun start(b: ProcessBuilder): Process { command(b.command()); return b.start() }
    @JvmStatic fun redirectOutput(b: ProcessBuilder, f: File): ProcessBuilder { write(f); return b.redirectOutput(f) }
    @JvmStatic fun redirectError(b: ProcessBuilder, f: File): ProcessBuilder { write(f); return b.redirectError(f) }
    @JvmStatic fun command(words: Array<String>) = command(words.asList())
    @JvmStatic fun command(words: List<String>) { if (changes(words, false)) refused(words.joinToString(" ")) }

    /** One of Tandem's own root scripts, run by its name. */
    @JvmStatic fun script(name: String, args: List<String>) { if (step(name, args)) refused("$name ${args.joinToString(" ")}") }

    private fun refused(line: String): Nothing { refuse("run", line.take(400)); throw IOException("Refused in a test app") }

    /** What a running shell is given to do is read as well: line by line, as it is written. */
    @JvmStatic fun getOutputStream(p: Process): OutputStream = object : FilterOutputStream(p.outputStream) {
        override fun write(b: ByteArray, off: Int, len: Int) {
            // Not a file that is piped in.
            if ((off until off + len).all { b[it] >= 32 || b[it] == 10.toByte() || b[it] == 9.toByte() || b[it] < 0 }) String(b, off, len).let { if (changes(it)) refused(it) }
            out.write(b, off, len)
        }
    }

    private val worth = Regex(""">|save-|app-games|\bsource\b|\bsh\b|(?:^|\s)\.\s|\b(?:rm|rmdir|unlink|shred|truncate|mv|cp|ln|install|rsync|dd|tee|touch|sed|find|tar|unzip|chmod|chown|chcon|restorecon|content|screencap|screenrecord)\b""")
    private val before = setOf("env", "exec", "nohup", "busybox", "toybox", "command", "do", "then", "else", "elif", "if", "while", "until", "!", "{", "eval", "timeout", "nice", "ionice", "setsid", "xargs", "time")
    private val assigned = Regex("[A-Za-z_][A-Za-z0-9_]*=.*", RegexOption.DOT_MATCHES_ALL)
    private const val UNKNOWN = '\u0001'
    private const val INTO = "\u0002"

    /** Whether a line for a shell would change what it may not. */
    @JvmStatic internal fun changes(line: String): Boolean {
        if (!worth.containsMatchIn(line)) return false
        val all = read(line)
        val moves = all.any { "cd" in it }
        return all.any { changes(it, moves) }
    }

    /** [line]'s commands, also those in `$(…)`; [UNKNOWN] is what only the shell knows, [INTO] comes before a file written to. */
    private fun read(line: String): List<List<String>> {
        val all = ArrayList<List<String>>(); var words = ArrayList<String>(); var word: StringBuilder? = null
        fun end() { word?.let { words += it.toString() }; word = null }
        fun over() { end(); if (words.isNotEmpty()) all += words; words = ArrayList() }
        fun add(c: Char) { (word ?: StringBuilder().also { word = it }).append(c) }
        var i = 0; var double = false
        // Whether double quotes were open where each `$(` or backtick began: inside, words are read anew.
        val outer = ArrayList<Pair<Char, Boolean>>()
        fun into(c: Char) { add(UNKNOWN); over(); outer += c to double; double = false }
        fun back() { over(); double = outer.removeLast().second }
        while (i < line.length) {
            val c = line[i++]
            when {
                c == '\\' && i < line.length -> line[i++].let { if (it != '\n') add(it) }
                c == '"' -> { double = !double; if (word == null) word = StringBuilder() }
                c == '$' && line.getOrNull(i) == '(' -> { into('('); i++ }
                c == '$' -> add(UNKNOWN)
                c == '`' -> if (outer.lastOrNull()?.first == c) back() else into(c)
                double -> add(c)
                c == '\'' -> { if (word == null) word = StringBuilder(); while (i < line.length && line[i] != '\'') add(line[i++]); i++ }
                c == '>' -> {
                    if (word?.all(Char::isDigit) == true) word = null
                    end()
                    while (i < line.length && line[i] in ">|") i++
                    if (line.getOrNull(i) == '&') { i++; while (i < line.length && (line[i].isDigit() || line[i] == '-')) i++ } else words += INTO
                }
                c == ')' && outer.lastOrNull()?.first == '(' -> back()
                c in ";|&()\n" -> over()
                c.isWhitespace() || c == '<' -> end()
                else -> add(c)
            }
        }
        over()
        return all
    }

    /** Whether a file named in a command may not be changed. [moves]: the command may run in another folder than the top one. */
    private fun barred(word: String, moves: Boolean): Boolean {
        if (UNKNOWN in word) return true
        if (!word.startsWith("/")) return moves || !allows("/$word")
        // Up to the first folder the shell itself looks for.
        val at = word.indexOfAny(charArrayOf('*', '?', '[', '{'))
        return !allows(if (at < 0) word else word.substring(0, word.lastIndexOf('/', at) + 1))
    }

    private fun changes(given: List<String>, moves: Boolean): Boolean {
        for (i in given.indices) if (given[i] == INTO && given.getOrNull(i + 1)?.let { !it.startsWith("/dev/") && barred(it, moves) } == true) return true
        val words = given.filterIndexed { i, w -> w != INTO && given.getOrNull(i - 1) != INTO }
            .dropWhile { it in before || assigned.matches(it) || it.startsWith("-") || it.toDoubleOrNull() != null }
        val name = words.firstOrNull()?.substringAfterLast('/') ?: return false
        val args = words.drop(1)
        val files = args.filter { !it.startsWith("-") }
        fun any(l: List<String>) = l.any { barred(it, moves) }
        return when (name) {
            "sh", "su", "bash", "mksh", "ash" -> {
                val c = args.indexOfFirst { it.startsWith("-") && !it.startsWith("--") && it.endsWith("c") }
                when {
                    // The whole text of one of Tandem's root scripts, then its name and what it is given (access/Helper.kt).
                    c >= 0 && args.getOrNull(c + 2) in reads -> step(args[c + 2], args.drop(c + 3))
                    c >= 0 -> args.getOrNull(c + 1)?.let(::changes) == true
                    name == "su" -> changes(args.dropWhile { it.startsWith("-") || it == "root" || it == "shell" }, moves)
                    else -> files.isNotEmpty() && (barred(files[0], moves) || step(files[0].substringAfterLast('/'), files.drop(1)))
                }
            }
            "source", "." -> true
            "rm", "rmdir", "unlink", "shred", "truncate", "mv", "tee", "touch", "chmod", "chown", "chcon", "restorecon", "tar", "unzip" ->
                // Not the mode or the owner, which come first.
                any(if (name in setOf("chmod", "chown", "chcon")) files.drop(1) else files)
            "cp", "ln", "install", "rsync" -> any(listOfNotNull(files.lastOrNull()) + args.filterIndexed { i, _ -> args.getOrNull(i - 1) == "-t" })
            "dd" -> any(args.filter { it.startsWith("of=") }.map { it.removePrefix("of=") })
            "sed" -> args.any { it.startsWith("-i") || it == "--in-place" } && any(files.drop(1))
            "find" -> args.any { it == "-delete" || it.startsWith("-exec") || it.startsWith("-ok") } && any(files.take(1))
            "content" -> args.any { it == "delete" || it == "update" || it == "write" } && args.any { it.startsWith("content://media") || it.startsWith("content://com.android.externalstorage") }
            "screencap", "screenrecord" -> files.lastOrNull()?.takeIf { it.startsWith("/") }?.let { !mayWrite(File(it)) } == true
            else -> false
        }
    }

    /**
     * The steps of Tandem's root scripts (src/main/assets) that only read what they are given, each with the word after it
     * that names what is written instead (-1: nothing is). Any other step, or one not known, may change all it is given:
     * save-sync.sh's stage first puts a save back that an install cut short set aside.
     */
    private val reads = mapOf(
        "save-store.sh" to mapOf("list" to -1, "users" to -1, "read" to 1),
        "save-sync.sh" to mapOf("users" to -1, "age" to -1),
        "app-games.sh" to mapOf("stat" to -1, "read" to -1, "copy" to 0),
    )

    /** Whether a step of a root script changes what it may not. A script that isn't Tandem's is never run: nobody has read it. */
    private fun step(script: String, args: List<String>): Boolean {
        val known = reads[script] ?: return true
        val words = args.drop(1)
        // The scripts also change what is beside a path, as "<path>.old": it has to be inside a free folder, not that folder.
        fun real(w: String) = UNKNOWN in w || '/' in w && (barred(w, false) || !allows(w.trimEnd('/').substringBeforeLast('/')))
        val at = known[args.firstOrNull()] ?: return args.any(::real)
        // A copy's names are put after its folder: they are names, not ways out of it.
        val names = if (script == "app-games.sh" && at == 0) words.filterIndexed { i, _ -> i >= 3 && i % 2 == 1 } else emptyList()
        return at >= 0 && words.getOrNull(at)?.let(::real) != false || names.any { UNKNOWN in it || '/' in it }
    }
}
