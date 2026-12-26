package io.github.zahakj.tandem.saves

import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.Within
import io.github.zahakj.tandem.shellLine
import java.io.File
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption

/** This device's own storage, where Tandem may read and write by itself. Paths are whole ones, from "/". */
class PlainStore : LocalStore {
    override fun list(dir: String): List<SaveStore.Entry> {
        val d = File(dir)
        if (!d.exists()) return emptyList()
        return (d.listFiles() ?: throw IOException("a folder can't be read")).map { f ->
            if (Files.isSymbolicLink(f.toPath())) throw IOException("a link where a save should be")
            SaveStore.Entry(f.name, if (f.isDirectory) 0 else f.length(), f.isDirectory, f.lastModified())
        }
    }

    override fun read(path: String): InputStream { val f = File(path); if (!f.isFile) throw SaveMissing(path); return FileInputStream(f) }

    override fun write(path: String, data: InputStream) {
        val f = File(path)
        try {
            Files.createDirectories(f.parentFile!!.toPath())
            f.outputStream().use { o -> data.copyTo(o); o.fd.sync() }
        } catch (e: IOException) { throw if (full(e)) SaveStoreFull() else e }
    }

    override fun delete(path: String) {
        val p = File(path).toPath()
        if (!Files.exists(p, LinkOption.NOFOLLOW_LINKS)) return
        // A link is removed, never followed.
        Files.walk(p).use { all -> all.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) } }
    }

    override fun rename(from: String, to: String) {
        val f = File(from); val t = File(to)
        if (!f.exists()) throw SaveMissing(from)
        if (t.exists()) throw IOException("something is there already")
        Files.createDirectories(t.parentFile!!.toPath())
        Files.move(f.toPath(), t.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }

    override fun swap(from: String, to: String) {
        val f = File(from).toPath(); val t = File(to).toPath()
        if (!Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS)) throw SaveMissing(from)
        if (Files.exists(t, LinkOption.NOFOLLOW_LINKS) && !Files.isRegularFile(t, LinkOption.NOFOLLOW_LINKS)) throw IOException("not a file where a save should be")
        Files.createDirectories(t.parent)
        // The file itself was put on the drive for good when it was written ([write]).
        Files.move(f, t, StandardCopyOption.ATOMIC_MOVE)
        // Its new name too, where the drive lets a folder be asked for that.
        runCatching { java.nio.channels.FileChannel.open(t.parent, java.nio.file.StandardOpenOption.READ).use { it.force(true) } }
    }

    override fun touch(path: String) {
        val now = java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis())
        // Links are neither followed nor given a time.
        Files.walk(File(path).toPath()).use { all -> all.filter { Files.isRegularFile(it, LinkOption.NOFOLLOW_LINKS) }.forEach { Files.setLastModifiedTime(it, now) } }
    }

    private fun full(e: Throwable): Boolean = generateSequence(e) { it.cause }.take(6).any { it.message.orEmpty().let { m -> "ENOSPC" in m || "No space left" in m } }
}

/**
 * Other apps' storage, through save-store.sh as root. [sh] runs it with these arguments and gives what it said, null
 * when root can't be had. Files pass through [cache], a folder of Tandem's own. [work] says which of the places a save
 * is moved to have a working copy beside them (Peanuts Native keeps `<title>.work`): that is kept the same.
 */
class RootStore(private val cache: File, private val work: (String) -> Boolean = { false }, private val sh: (List<String>) -> String?) : LocalStore {
    private fun ask(vararg args: String): List<String> {
        if (args.any { a -> a.any { it < ' ' } }) throw IOException("a name that can't be used")
        val said = (sh(args.asList()) ?: throw NoRoot()).trimEnd('\n').split('\n')
        when (said.last()) { "ok" -> return said.dropLast(1); "none" -> throw SaveMissing(args[1]); "full" -> throw SaveStoreFull(); "" -> throw NoRoot(); else -> throw IOException("save-store ${args[0]} failed") }
    }

    override fun list(dir: String): List<SaveStore.Entry> = try {
        ask("list", dir).map { l ->
            val m = LINE.matchEntire(l) ?: throw IOException("a name that can't be used")
            val type = m.groupValues[1].toInt(16) and 0xf000
            if (type != 0x4000 && type != 0x8000) throw IOException("a link where a save should be")
            SaveStore.Entry(m.groupValues[4], if (type == 0x4000) 0 else m.groupValues[2].toLong(), type == 0x4000, m.groupValues[3].toLong() * 1000)
        }
    } catch (e: SaveMissing) { emptyList() }

    override fun read(path: String): InputStream {
        cache.mkdirs()
        val tmp = File.createTempFile("read", null, cache)
        try {
            ask("read", path, tmp.path, cache.path)
            return object : FilterInputStream(FileInputStream(tmp)) { override fun close() { super.close(); tmp.delete() } }
        } catch (e: IOException) { tmp.delete(); throw e }
    }

    override fun write(path: String, data: InputStream) {
        cache.mkdirs()
        val tmp = File.createTempFile("write", null, cache)
        try { tmp.outputStream().use { data.copyTo(it) }; ask("write", tmp.path, path) } finally { tmp.delete() }
    }

    override fun delete(path: String) { ask("delete", path) }
    override fun rename(from: String, to: String) { if (work(to)) ask("move", from, to, "work") else ask("move", from, to) }

    /** The script's write is that one step: a whole copy beside [to], compared, then one move. */
    override fun swap(from: String, to: String) { read(from).use { write(to, it) }; delete(from) }

    override fun touch(path: String) { if (work(path)) ask("touch", path, "work") else ask("touch", path) }

    /** The user folders in [root] with a save of [title], the biggest first. */
    fun users(root: String, title: String): List<String> = ask("users", root, title)

    private companion object { val LINE = Regex("""([0-9a-f]{1,8}) (\d{1,18}) (\d{1,12})(?:\.\d+)? \./(.+)""") }
}

/** Where saves are made up to try this ([SaveLink.only]), root is let near nothing outside [places], whatever is asked. */
internal fun fence(args: List<String>, places: List<File>) {
    for (a in args.drop(1)) if ('/' in a && (a.split('/').any { it == ".." || it == "." } || places.none { a == it.path || a.startsWith(it.path + "/") })) throw IOException("outside the folder for this")
}

/** Root can't be had (any more). */
class NoRoot : IOException("no root")

/**
 * One shell kept open for [RootStore], so that each of its many small steps doesn't ask for root again. [start] opens
 * it (`su`). Nothing here waits longer than [longestMs]: a shell that doesn't answer is given up and the next step
 * gets a new one. No shell, or one that never says a word (root refused), is no root (null); one that stops answering
 * later is an error, as the step may have been under way.
 */
class KeptShell(private val script: String, private val longestMs: Long = STEP_MS, private val start: () -> Process?) : java.io.Closeable {
    private class Open(val p: Process) { val out = p.inputStream.bufferedReader() }
    private var open: Open? = null

    /** What [args] says, given [ms]; null without a shell. */
    @Synchronized fun ask(args: List<String>, ms: Long = longestMs): String? {
        val had = open; open = null
        val o = had?.takeIf { limited(it) { Shell.alive(it.p) } == true } ?: begin() ?: return null
        val said = try { limited(o, ms) { say(o, shellLine(listOf("sh", script) + args) + " 2>/dev/null; echo") } } catch (e: IOException) { end(o); throw IOException("the root shell ended", e) }
        open = o.takeIf { said != null }
        return said ?: throw IOException("the root shell didn't answer in time")
    }

    /** A shell that has said a first word, or null. */
    private fun begin(): Open? {
        val lock = Any(); var late = false; var made: Open? = null
        return try {
            Within.run(longestMs, stop = { synchronized(lock) { late = true; made }?.let(::end) }) {
                val o = start()?.let(::Open)
                if (o == null) null
                else if (synchronized(lock) { made = o; late }) { end(o); null }
                else try { say(o, "true"); o } catch (e: IOException) { end(o); null }
            }
        } catch (e: Within.Late) { SaveTrouble.saw("The root shell didn't open", e); null }
    }

    /** [f], or null when it took too long: [o] is given up then. */
    private fun <T : Any> limited(o: Open, ms: Long = longestMs, f: () -> T): T? = try { Within.run(ms, stop = { end(o) }, ask = f) } catch (e: Within.Late) { SaveTrouble.saw("A step on this device", e); null }

    /** What [line] prints. An [IOException] when the shell ends first. */
    private fun say(o: Open, line: String): String {
        val mark = "tandem-" + java.util.UUID.randomUUID()
        o.p.outputStream.apply { write("$line; echo $mark\n".toByteArray()); flush() }
        val said = StringBuilder()
        while (true) {
            val l = o.out.readLine() ?: throw IOException("the shell ended")
            if (l == mark) return said.toString().trimEnd('\n')
            said.append(l).append('\n')
        }
    }

    private fun end(o: Open) { runCatching { o.p.outputStream.close() }; Shell.release(o.p) }

    @Synchronized override fun close() { open?.let(::end); open = null }

    companion object { const val STEP_MS = 25_000L }
}
