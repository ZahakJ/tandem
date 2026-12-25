package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.PrivateOffline
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Where a download stands. */
@Serializable
enum class Stage { Waiting, Running, Paused, Failed, Done }

/** Why a download stopped, beyond what [SourceError] says. */
@Serializable
enum class Trouble {
    Denied, Gone, Server,
    /** The file on the PC isn't the one that was listed. */
    Changed,
    /** It arrived damaged: its hash isn't the one the PC gave. */
    Damaged,
    /** Another file of the same name is already here. */
    Exists,
    NoRoom,
    /** The chosen folder isn't there (a card taken out) or can't be written to. */
    NoFolder,
    /** The .zip can't be unpacked safely. */
    BadZip,
}

/** What the queue waits for before it goes on by itself. */
enum class Waits { Pc, Power, /** The PC is there, the drive with its games isn't. */ Files }

/** One game being fetched. [id] is its path on the PC. */
@Serializable
data class Job(
    val id: String,
    /** The game's key in the library (Game.key). */
    val key: String,
    val title: String,
    val system: String,
    /** The game folder it goes under, and the system's own folder in it. */
    val root: String,
    val folder: String,
    val parts: List<Part>,
    val unpack: Boolean = false,
    val stage: Stage = Stage.Waiting,
    val trouble: Trouble? = null,
    val added: Long = 0,
) {
    val bytes: Long get() = parts.sumOf { it.size.coerceAtLeast(0) }
    val open: Boolean get() = stage == Stage.Waiting || stage == Stage.Running
}

/**
 * The downloads: one at a time, in order, written to a hidden folder on the same storage as the game's own and moved
 * into place only when every file is whole. The list is kept in [store], so it goes on where it was after Tandem or
 * the handheld stopped. Free of Android: [io.github.zahakj.tandem.remote.PcGames] runs it on a thread of its own and
 * keeps the service up meanwhile.
 */
class Queue(
    private val store: File,
    private val source: () -> Source?,
    /** After every change of the list (any thread). */
    private val changed: (List<Job>) -> Unit = {},
    /** A game is in place, with the file names it came to under its system's folder. */
    private val finished: (Job, List<String>) -> Unit = { _, _ -> },
    private val closed: () -> Boolean = { false },
    /** The battery is low and nothing charges it: nothing is fetched meanwhile. */
    private val weak: () -> Boolean = { false },
    /** A file isn't there: whether the games beside it are missing too. */
    private val lost: (Source, RemoteFile) -> Boolean = { _, _ -> false },
    private val nap: (Long) -> Unit = { Thread.sleep(it) },
    private val now: () -> Long = System::currentTimeMillis,
    /** Room left on the storage [File] is on. */
    private val room: (File) -> Long = { it.usableSpace },
) {
    @Volatile var jobs: List<Job> = emptyList()
        private set
    /** The running download and how many of its bytes are here. */
    @Volatile var running: String? = null
        private set
    @Volatile var gotBytes = 0L
        private set

    /** The running download can't reach the PC and is waiting to try again. */
    @Volatile var stalled = false
        private set

    /** Why [work] left off with something still waiting; null while it runs. */
    @Volatile var waits: Waits? = null
        private set

    @Volatile private var halt: String? = null
    @Volatile private var hurried = false
    private val lock = Any()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    /** Reads the list kept from before; whatever was running goes back in line. */
    fun load() {
        val kept = runCatching { json.decodeFromString<List<Job>>(store.readText()) }.getOrDefault(emptyList())
        synchronized(lock) { jobs = kept.filter(::sane).distinctBy { it.id }.map { if (it.stage == Stage.Running) it.copy(stage = Stage.Waiting) else it } }
        changed(jobs)
    }

    private fun sane(j: Job) = j.parts.isNotEmpty() && j.parts.all { SafePath.path(it.to) }

    private fun edit(change: (List<Job>) -> List<Job>) {
        synchronized(lock) {
            val next = change(jobs)
            if (next == jobs) return
            jobs = next
            runCatching {
                if (next.isEmpty()) store.delete() else {
                    val tmp = File(store.path + ".tmp")
                    tmp.outputStream().use { o -> o.write(json.encodeToString(next).toByteArray()); o.fd.sync() }
                    tmp.renameTo(store)
                }
            }
        }
        changed(jobs)
    }

    private fun edit(id: String, change: (Job) -> Job) = edit { l -> l.map { if (it.id == id) change(it) else it } }

    /** Someone asked: a download waiting for the PC tries again now, with all its tries before it. */
    fun hurry() { hurried = true }

    val pending: Boolean get() = jobs.any { it.open }

    fun job(id: String): Job? = jobs.firstOrNull { it.id == id }

    fun add(job: Job) = edit { l -> l.filter { it.id != job.id } + job.copy(added = now(), stage = Stage.Waiting, trouble = null) }

    fun pause(id: String) { edit(id) { if (it.open) it.copy(stage = Stage.Paused) else it }; halt = id }
    fun pauseAll() { edit { l -> l.map { if (it.open) it.copy(stage = Stage.Paused) else it } }; halt = running }
    fun resume(id: String) = edit(id) { if (it.stage == Stage.Paused || it.stage == Stage.Failed) it.copy(stage = Stage.Waiting, trouble = null) else it }
    fun resumeAll() = edit { l -> l.map { if (it.stage == Stage.Paused || it.stage == Stage.Failed) it.copy(stage = Stage.Waiting, trouble = null) else it } }
    /** Next in line; what runs now keeps its place and waits. */
    fun first(id: String) {
        edit { l -> val j = l.firstOrNull { it.id == id } ?: return@edit l; listOf(j.copy(stage = if (j.stage == Stage.Running) j.stage else Stage.Waiting, trouble = null)) + (l - j).map { if (it.stage == Stage.Running) it.copy(stage = Stage.Waiting) else it } }
        if (running != id) halt = running
    }
    /** Forgets it, with what was fetched so far. Nothing already in place is touched. */
    fun cancel(id: String) {
        val j = job(id) ?: return
        halt = id
        edit { l -> l.filter { it.id != id } }
        if (running != id && j.stage != Stage.Done) drop(j)
    }
    fun clearDone() = edit { l -> l.filter { it.stage != Stage.Done } }
    fun clear() { halt = running; val all = jobs; edit { emptyList() }; all.filter { it.id != running && it.stage != Stage.Done }.forEach(::drop) }

    /** Bytes of [j] that are here, without the running count. */
    fun got(j: Job): Long = when {
        j.stage == Stage.Done -> j.bytes
        j.id == running -> gotBytes
        else -> kept(j)
    }

    private fun kept(j: Job): Long = j.parts.withIndex().sumOf { (i, p) -> if (p.got) p.size.coerceAtLeast(0) else File(staging(j), "$i.part").length() }

    /** Leaves off on purpose, unlike a line that broke. */
    private sealed class Break : IOException()
    private class Halted : Break()
    private class Weak : Break()
    private class Stop(val why: Trouble) : Break()

    /**
     * Works through the list until nothing waits, private mode closes the network, or it has to wait itself: for a PC
     * that didn't answer for some minutes, or for power ([waits]). Blocking, on one thread.
     */
    fun work() {
        // Still said while a PC that was away is tried again; its first bytes take it back.
        stalled = waits == Waits.Pc || waits == Waits.Files
        waits = null
        try { run() } finally { stalled = false }
    }

    private fun run() {
        while (!closed()) {
            val j = jobs.firstOrNull { it.stage == Stage.Waiting } ?: return
            if (weak()) { waits = Waits.Power; return }
            val s = source() ?: run { waits = Waits.Pc; return }
            halt = null
            running = j.id
            gotBytes = 0
            edit(j.id) { if (it.stage == Stage.Waiting) it.copy(stage = Stage.Running) else it }
            var end: Trouble? = null
            try {
                val names = fetch(s, j.id)
                val done = job(j.id)
                edit(j.id) { it.copy(stage = Stage.Done, trouble = null) }
                if (done != null) finished(done, names)
            } catch (_: Halted) {
                // Paused, moved back in line or cancelled: the list already says which.
                if (job(j.id) == null) drop(j)
            } catch (_: PrivateOffline) {
                back(j.id)
                return
            } catch (_: Weak) {
                waits = Waits.Power
                back(j.id)
                return
            } catch (e: Stop) { end = e.why } catch (e: SourceError) {
                // The others wouldn't fare better: all of them wait for the PC, in their order.
                if (e.kind == SourceError.Kind.Unreachable) { waits = Waits.Pc; back(j.id); return }
                // The same when the PC is there and its games aren't: what is here already is kept, and goes on from there.
                if (e.kind == SourceError.Kind.Gone && e.code != 416) {
                    val near = try { job(j.id)?.parts?.firstOrNull { !it.got }?.let { lost(s, it.remote) } == true }
                        // The PC went away while it was asked about the others.
                        catch (_: IOException) { waits = Waits.Pc; back(j.id); return }
                    if (near) { waits = Waits.Files; back(j.id); return }
                }
                end = troubleOf(e)
            } catch (_: Unzip.NoRoom) { end = Trouble.NoRoom
            } catch (_: FileAlreadyExistsException) { end = Trouble.Exists } catch (_: IOException) { end = if (room(File(j.root)) < MARGIN / 4) Trouble.NoRoom else Trouble.NoFolder }
            finally { running = null }
            end?.let { t -> edit(j.id) { it.copy(stage = Stage.Failed, trouble = t) } }
        }
    }

    /** Back in line, unless it was paused or cancelled meanwhile. */
    private fun back(id: String) = edit(id) { if (it.stage == Stage.Running) it.copy(stage = Stage.Waiting) else it }

    private fun troubleOf(e: SourceError): Trouble = when (e.kind) {
        SourceError.Kind.Denied, SourceError.Kind.Scope, SourceError.Kind.OtherCertificate, SourceError.Kind.NewCertificate -> Trouble.Denied
        SourceError.Kind.Gone -> Trouble.Gone
        else -> Trouble.Server
    }

    private fun check(id: String) {
        if (halt == id || job(id)?.stage != Stage.Running) throw Halted()
        if (closed()) throw PrivateOffline()
        if (weak()) throw Weak()
    }

    private fun fetch(s: Source, id: String): List<String> {
        val j = job(id) ?: throw Halted()
        val root = File(j.root)
        if (!root.isDirectory) throw Stop(Trouble.NoFolder)
        // The system's folder under it, or the game folder itself when all of it is one system's.
        val folder = if (j.folder == j.root) root.canonicalFile else SafePath.inside(root, j.folder.removePrefix(j.root).trimStart('/'))
        val stage = staging(j)
        if (!stage.isDirectory && !stage.mkdirs()) throw Stop(Trouble.NoFolder)
        val left = j.bytes - kept(j).coerceAtMost(j.bytes)
        if (room(root) < left + MARGIN) throw Stop(Trouble.NoRoom)
        // Before anything is fetched: a file of that name is never replaced.
        if (!j.unpack) for (p in j.parts) { val to = SafePath.inside(folder, p.to); if (to.exists() && !(to.isFile && to.length() == p.size)) throw Stop(Trouble.Exists) }
        var before = 0L
        for (i in j.parts.indices) {
            val p = job(id)?.parts?.getOrNull(i) ?: throw Halted()
            val to = SafePath.inside(folder, p.to)
            // Already here (another game of the same discs, or moved just before Tandem stopped).
            if (!p.got && !(!j.unpack && to.isFile && to.length() == p.size && p.size > 0)) one(s, id, i, before)
            before += p.size.coerceAtLeast(0)
            gotBytes = before
            check(id)
        }
        val done = job(id) ?: throw Halted()
        val names = if (j.unpack) unpack(done, stage, folder) else place(done, stage, folder)
        drop(done)
        return names
    }

    /** Fetches part [i] to its partial file, going on where it stopped, until it is whole and checked. */
    private fun one(s: Source, id: String, i: Int, before: Long) = try { fetch(s, id, i, before) } finally { stalled = false }

    private fun fetch(s: Source, id: String, i: Int, before: Long) {
        var tries = 0
        while (true) {
            check(id)
            val p = job(id)?.parts?.getOrNull(i) ?: throw Halted()
            val part = File(staging(job(id) ?: throw Halted()), "$i.part")
            try {
                if (part.length() > 0 && p.size > 0 && part.length() == p.size) { finish(id, i, part, p); return }
                val from = if (p.validator != null && p.size > 0 && part.length() < p.size) part.length() else 0L
                s.open(p.remote, from, p.validator).use { r ->
                    if (p.size >= 0 && r.total >= 0 && r.total != p.size) throw Stop(Trouble.Changed)
                    if (r.validator != p.validator) editPart(id, i) { it.copy(validator = r.validator) }
                    val limit = if (p.size >= 0) p.size else if (r.total >= 0) r.total else MOST_UNKNOWN
                    RandomAccessFile(part, "rw").use { f ->
                        f.setLength(r.from)
                        f.seek(r.from)
                        var at = r.from
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            check(id)
                            val n = r.stream.read(buf)
                            if (n < 0) break
                            if (at + n > limit) throw Stop(Trouble.Changed)
                            try { f.write(buf, 0, n) } catch (e: IOException) { throw Stop(if (room(part.parentFile!!) < MARGIN / 4) Trouble.NoRoom else Trouble.NoFolder) }
                            at += n
                            gotBytes = before + at
                            tries = 0
                            stalled = false
                        }
                        f.fd.sync()
                    }
                }
                if (p.size >= 0 && part.length() != p.size) throw SourceError(SourceError.Kind.Unreachable)
                finish(id, i, part, p)
                return
            } catch (e: Break) { throw e } catch (e: PrivateOffline) { throw e } catch (e: IOException) {
                // The PC asleep, the Wi-Fi away: wait a little longer each time, a few minutes in all, then leave it for later.
                if (e is SourceError && !e.passing) {
                    if (e.code == 416 && part.length() > 0) { part.delete(); continue }
                    throw e
                }
                if (tries >= WAITS.size) throw SourceError(SourceError.Kind.Unreachable)
                // One short break is nothing to show.
                if (tries > 0) stalled = true
                var ms = WAITS[tries++]
                hurried = false
                while (ms > 0) { check(id); if (hurried) { tries = 1; break }; nap(minOf(ms, 500L)); ms -= 500 }
            }
        }
    }

    private fun finish(id: String, i: Int, part: File, p: Part) {
        if (p.md5 != null) {
            val d = MessageDigest.getInstance("MD5")
            part.inputStream().use { s -> val b = ByteArray(256 * 1024); while (true) { check(id); val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }
            if (!d.digest().joinToString("") { "%02x".format(java.util.Locale.ROOT, it.toInt() and 0xff) }.equals(p.md5, true)) {
                part.delete()
                editPart(id, i) { it.copy(validator = null) }
                throw Stop(Trouble.Damaged)
            }
        }
        editPart(id, i) { it.copy(got = true, size = part.length()) }
    }

    private fun editPart(id: String, i: Int, change: (Part) -> Part) = edit(id) { j -> j.copy(parts = j.parts.mapIndexed { n, p -> if (n == i) change(p) else p }) }

    private fun place(j: Job, stage: File, folder: File): List<String> {
        for ((i, p) in j.parts.withIndex()) {
            val part = File(stage, "$i.part")
            val to = SafePath.inside(folder, p.to)
            // Moved already, just before a stop.
            if (!part.exists() && to.isFile && to.length() == p.size) continue
            move(part, to)
        }
        return j.parts.map { it.to }
    }

    private fun unpack(j: Job, stage: File, folder: File): List<String> {
        val inner = File(stage, "unpacked")
        inner.deleteRecursively()
        inner.mkdirs()
        val names = try { Unzip.unpack(File(stage, "0.part"), inner, room(stage) - MARGIN) { check(j.id) } }
        catch (e: Break) { throw e } catch (e: Unzip.NoRoom) { throw e } catch (e: PrivateOffline) { throw e } catch (_: IOException) { throw Stop(Trouble.BadZip) }
        val at = j.parts.first().to.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        for (n in names) if (SafePath.inside(folder, at + n).exists()) throw Stop(Trouble.Exists)
        for (n in names) move(File(inner, n), SafePath.inside(folder, at + n))
        return names.map { at + it }
    }

    /** Into place in one step, on the same storage, never over something that is there. */
    private fun move(from: File, to: File) {
        val dir = to.parentFile ?: throw Stop(Trouble.NoFolder)
        if (!dir.isDirectory && !dir.mkdirs()) throw Stop(Trouble.NoFolder)
        if (to.exists()) throw Stop(Trouble.Exists)
        // Without REPLACE_EXISTING this refuses to replace; ATOMIC_MOVE would replace silently.
        Files.move(from.toPath(), to.toPath(), *emptyArray<StandardCopyOption>())
    }

    /** Throws away what was fetched of [j]; the hidden folder goes with the last of it. */
    private fun drop(j: Job) { staging(j).deleteRecursively(); File(j.root, HIDDEN).delete() }

    private fun staging(j: Job): File = File(File(j.root, HIDDEN), MessageDigest.getInstance("SHA-256").digest(j.id.toByteArray()).take(8).joinToString("") { "%02x".format(java.util.Locale.ROOT, it.toInt() and 0xff) })

    companion object {
        /** The hidden folder partial files wait in, in the game folder the game goes to; the scanner skips it. */
        const val HIDDEN = ".tandem-get"
        /** Always left free. */
        const val MARGIN = 200L * 1024 * 1024
        private const val MOST_UNKNOWN = 64L * 1024 * 1024 * 1024
        private val WAITS = longArrayOf(1_000, 3_000, 8_000, 20_000, 40_000, 60_000)
    }
}
