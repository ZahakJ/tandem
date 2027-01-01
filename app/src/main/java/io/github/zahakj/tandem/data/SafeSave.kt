package io.github.zahakj.tandem.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * How Tandem's stores write their files. A file is written whole beside the old one and takes its place in one step
 * ([whole]), so whatever goes wrong the old file stays. A save that fails (a full storage, a busy file) is tried again by
 * itself with what is newest, for as long as Tandem runs; when that goes on for a while the player is told, once.
 */
object SafeSave {
    enum class Trouble { Full, Other }

    /** Saving has been failing for a while: what to tell the player. Null when all is saved. */
    var trouble by mutableStateOf<Trouble?>(null)
        private set

    private class Owed(val file: File, val writer: ExecutorService, val since: Long, val tries: Int, val job: () -> Unit)

    /** What still has to be written, by path: only the newest of each file. */
    private val owed = HashMap<String, Owed>()

    /** One write of a file at a time, a restore's too. */
    private val locks = ConcurrentHashMap<String, Any>()
    private fun lock(f: File): Any = locks.computeIfAbsent(f.path) { Any() }

    /** How long after each failure in a row it is tried again; the last one goes on. Tests make it short. */
    internal var waits = listOf(2_000L, 5_000L, 15_000L, 60_000L)
    /** How long it has to go on failing before the player hears of it. */
    internal var patience = 15_000L

    private val timer by lazy {
        ScheduledThreadPoolExecutor(1) { r -> Thread(r, "tandem-save-again").apply { isDaemon = true } }.apply { setKeepAliveTime(10, TimeUnit.SECONDS); allowCoreThreadTimeOut(true) }
    }

    /**
     * Runs [job], which writes [file] through [whole], here and now; call it on [writer], the store's own thread, where it
     * is also tried again. Never throws: on that thread it would end the app. False when it has to be tried again.
     */
    fun keep(file: File, writer: ExecutorService, job: () -> Unit): Boolean = synchronized(lock(file)) { attempt(file, writer, job) }

    private fun attempt(file: File, writer: ExecutorService, job: () -> Unit): Boolean {
        val e = runCatching(job).exceptionOrNull()
        val now = System.nanoTime() / 1_000_000
        synchronized(owed) {
            if (e == null) {
                owed.remove(file.path)
                if (owed.isEmpty()) trouble = null
                return true
            }
            val was = owed[file.path]
            val o = Owed(file, writer, was?.since ?: now, (was?.tries ?: 0) + 1, job)
            owed[file.path] = o
            if (now - o.since >= patience) trouble = if (full(file, e)) Trouble.Full else Trouble.Other
            timer.schedule({ again(o) }, waits[(o.tries - 1).coerceAtMost(waits.size - 1)], TimeUnit.MILLISECONDS)
        }
        runCatching { android.util.Log.w("Tandem", "Could not save ${file.name}, trying again", e) }
        return false
    }

    private fun again(o: Owed) {
        runCatching { o.writer.execute { synchronized(lock(o.file)) { if (synchronized(owed) { owed[o.file.path] === o }) attempt(o.file, o.writer, o.job) } } }
    }

    /** Tries everything still owed at once, as Tandem goes to the background. Never waits. */
    fun flush() { synchronized(owed) { owed.values.toList() }.forEach(::again) }

    /** The threads the stores write on. */
    private val writers = java.util.concurrent.CopyOnWriteArrayList<ExecutorService>()

    /** The thread one store writes its files on: known here, so [settled] can wait for what is still queued. */
    fun writer(of: ExecutorService = Executors.newSingleThreadExecutor()): ExecutorService = of.also { writers += it }

    /**
     * Whether everything the stores hold is in their files: waits for what is queued, and tries once more what failed. For
     * who changes files behind the stores and has them read again (a backup): what was not written yet would be lost.
     * Not on a store's own thread.
     */
    fun settled(): Boolean {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        fun wait(w: ExecutorService, job: () -> Unit) = runCatching { w.submit(job).get((end - System.nanoTime()).coerceAtLeast(0), TimeUnit.NANOSECONDS) }.isSuccess
        val queued = writers.filterNot { it.isShutdown }.map { wait(it) {} }.all { it }
        for (o in synchronized(owed) { owed.values.toList() }) wait(o.writer) { synchronized(lock(o.file)) { if (synchronized(owed) { owed[o.file.path] === o }) attempt(o.file, o.writer, o.job) } }
        return queued && synchronized(owed) { owed.isEmpty() }
    }

    /** [write] puts something else in [file]'s place (a backup): what was still owed to it is no longer wanted. */
    fun instead(file: File, write: () -> Unit) = synchronized(lock(file)) {
        write()
        synchronized(owed) { owed.remove(file.path); if (owed.isEmpty()) trouble = null }
    }

    private fun full(file: File, e: Throwable): Boolean =
        generateSequence(e) { it.cause }.take(5).any { it.message.orEmpty().let { m -> "ENOSPC" in m || "No space left" in m } } ||
            runCatching { file.parentFile?.usableSpace ?: Long.MAX_VALUE }.getOrDefault(Long.MAX_VALUE) < ROOM

    private const val ROOM = 4L shl 20

    /**
     * Has [fill] write [file] through a temporary one, which is on the storage for good before it takes the old one's
     * place, and never when it is empty: a phone that dies right after would otherwise find an empty file. [ready] looks at
     * the finished one first. Throws when anything fails, and then the old file is as it was and nothing is left beside it.
     */
    fun whole(file: File, ready: (File) -> Unit = {}, fill: (File) -> Unit) {
        val tmp = File(file.path + ".tmp")
        try {
            fill(tmp)
            RandomAccessFile(tmp, "rw").use { it.fd.sync() }
            if (tmp.length() == 0L) throw IOException("${file.name}: nothing written")
            ready(tmp)
            if (!tmp.renameTo(file)) throw IOException("${file.name}: not renamed")
        } catch (e: Throwable) {
            runCatching { tmp.delete() }
            throw e
        }
    }

    /** [keep] for a store whose file is one text, worked out by [text] on the writer thread. */
    fun text(file: File, writer: ExecutorService, text: () -> String): Boolean = keep(file, writer) { val t = text(); whole(file) { it.writeText(t) } }
}
