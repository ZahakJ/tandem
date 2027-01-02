package io.github.zahakj.tandem.remote

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableLongStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.DeleteFile
import io.github.zahakj.tandem.DeletePlanner
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.NetGate
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.PrivateOffline
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.data.ArchiveFiles
import io.github.zahakj.tandem.data.ArchiveStore
import io.github.zahakj.tandem.data.Archived
import io.github.zahakj.tandem.ui.ArchiveGame
import io.github.zahakj.tandem.ui.DeleteGame
import io.github.zahakj.tandem.ui.LibraryScan
import io.github.zahakj.tandem.ui.Nav
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One game from "here" to "archived", every step in its order: the PC's copy compared (when there is a PC), the game
 * closed, the very same files still here, the PC asked once more, and only then the note and the deleting
 * ([ArchiveFiles.putAway]). Leaves by [Stay], [ArchiveStopped] or [PrivateOffline] with everything in place. Free of
 * Android; [Archiving] runs it.
 */
class ArchiveRun(
    private val note: (List<File>) -> Archived,
    /** What the game is made of on this device, its own file first; null when it can't be told. Asked again before deleting. */
    private val files: () -> List<File>?,
    private val open: () -> Boolean,
    /** Compares with the PC; null when the player answers for a copy of their own. */
    private val check: ((List<File>) -> ArchiveCheck)?,
    private val lock: Any = Any(),
    private val keep: (Archived) -> Boolean,
    private val drop: (Archived) -> Unit,
    private val delete: (File) -> Boolean,
) {
    fun go(): Archived {
        val mine = files()?.takeIf { it.isNotEmpty() } ?: throw Stay(Stays.Stuck)
        val a = note(mine)
        val proof = check?.invoke(mine)
        proof?.compare()
        if (open()) throw Stay(Stays.Open)
        if (files() != mine || !a.files.all(ArchiveFiles::same)) throw Stay(Stays.Changed)
        proof?.still()
        if (open()) throw Stay(Stays.Open)
        when (synchronized(lock) { ArchiveFiles.putAway(a, keep, drop, delete) }) {
            ArchiveFiles.End.Done -> return a
            ArchiveFiles.End.Unsaved -> throw Stay(Stays.Unsaved)
            ArchiveFiles.End.Changed -> throw Stay(Stays.Changed)
            ArchiveFiles.End.Stuck -> throw Stay(Stays.Stuck)
        }
    }
}

/** A game waiting to be compared with the PC's copy and archived. */
@Serializable
data class ArchiveJob(val key: String, val title: String, val bytes: Long)

/**
 * Archives games one at a time on a thread of its own: a big one takes as long as getting it would. The list is kept in
 * a file, so after a stop the comparing begins again; nothing is ever deleted on the strength of one that was cut short.
 */
object Archiving {
    private const val JOBS = "archive-jobs.json"
    private val main by lazy { Handler(Looper.getMainLooper()) }
    /** Held while files go and while a scan decides what is here again, so that neither sees the other half done. */
    private val lock = Any()
    @Volatile private var app: Context? = null
    @Volatile private var stop: String? = null
    private val running = AtomicBoolean(false)
    /** A test's PC runs on the same machine. */
    internal var thisDevice: (String) -> Boolean = { ArchiveCheck.thisDevice(it) }

    var jobs by mutableStateOf<List<ArchiveJob>>(emptyList())
        private set
    /** Bytes of the first of [jobs] compared so far. */
    var got by mutableLongStateOf(0L)
        private set

    val busy: Boolean get() = running.get()

    fun init(ctx: Context) { app = ctx.applicationContext; ArchiveStore.init(ctx) }

    /** The library is read anew: a game went or came back. */
    fun scan() { app?.let { LibraryScan.request(it, announce = false, onlyIfChanged = false) } }

    fun jobOf(g: Game): ArchiveJob? = if (jobs.isEmpty() || g.remote != null) null else jobs.firstOrNull { it.key == g.key }
    /** 0 to 1. */
    fun progressOf(j: ArchiveJob): Float = if (jobs.firstOrNull() != j || j.bytes <= 0) 0f else (got.toFloat() / j.bytes).coerceIn(0f, 1f)

    private fun set(list: List<ArchiveJob>) {
        synchronized(this) {
            jobs = list
            val f = File((app ?: return).noBackupFilesDir, JOBS)
            runCatching { if (list.isEmpty()) f.delete() else { val t = File(f.path + ".tmp"); t.writeText(Json.encodeToString(list)); t.renameTo(f) } }
        }
    }

    /** Compares [g] with the PC's copy and archives it if they are the same. Main thread. */
    fun add(ctx: Context, g: Game, bytes: Long) {
        app = ctx.applicationContext
        if (jobs.any { it.key == g.key }) return
        set(jobs + ArchiveJob(g.key, g.title, bytes))
        start()
    }

    fun stop(j: ArchiveJob) { stop = j.key; set(jobs.filter { it.key != j.key }) }

    /** The PC's games are known again after a start: goes on with what was asked for before. */
    fun resume(ctx: Context) {
        app = ctx.applicationContext
        if (running.get() || jobs.isNotEmpty()) return
        val f = File(ctx.noBackupFilesDir, JOBS)
        if (!f.isFile) return
        jobs = runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<List<ArchiveJob>>(f.readText()) }.getOrDefault(emptyList())
        if (jobs.isEmpty()) f.delete() else start()
    }

    private fun start() {
        val a = app ?: return
        if (!running.compareAndSet(false, true)) return
        DownloadService.start(a)
        Thread({
            try { while (true) { val j = jobs.firstOrNull() ?: break; one(a, j) } } finally { running.set(false) }
            main.post {
                // One more was asked for while the last one ended.
                if (jobs.isNotEmpty()) { start(); return@post }
                Awake.letGo()
                if (PcGames.jobs.none { it.open }) DownloadService.stop(a)
            }
        }, "tandem-archive").apply { priority = Thread.NORM_PRIORITY - 1 }.start()
    }

    private fun one(a: Context, j: ArchiveJob) {
        stop = null
        main.post { got = 0 }
        var why: Stays? = null
        var done: Archived? = null
        val g = Libraries.byKey(j.key)?.takeIf { it.remote == null }
        if (g != null) try { done = compared(a, g, j) } catch (e: Stay) { why = e.why } catch (_: PrivateOffline) { why = Stays.Private } catch (_: ArchiveStopped) {
        } catch (e: SourceError) { why = ArchiveCheck.why(e) } catch (e: Exception) {
            android.util.Log.w("Tandem", "archive: ${e.javaClass.simpleName}")
            why = Stays.Denied
        }
        set(jobs.filter { it.key != j.key })
        val end = done
        main.post { if (end != null) archived(a, end) else if (why != null) ArchiveGame.stayed(a, j, why) }
    }

    private fun compared(a: Context, g: Game, j: ArchiveJob): Archived {
        val pc = PcGames.onPc(g)?.takeIf { it.remote?.unpack == false } ?: throw Stay(Stays.Missing)
        if (thisDevice(Address.parse(PcStore.config.address).host)) throw Stay(Stays.Same)
        val parts = PcGames.offer(pc).parts
        val r = pc.remote!!
        val s = PcGames.source()
        var tick = 0L
        try {
            return ArchiveRun(
                note = { f -> note(g, f, r) }, files = { files(g) }, open = { open(a, g) },
                check = { f ->
                    ArchiveCheck(ArchiveCheck.pairs(g.file, f, r.home, parts) ?: throw Stay(Stays.Missing), s, gate = { if (stop == j.key) throw ArchiveStopped(); NetGate.check() }) { n ->
                        val t = System.nanoTime() / 1_000_000
                        if (t - tick > 400) { tick = t; main.post { got = n; Awake.hold(a); DownloadService.progress(a) } }
                    }
                },
                lock = lock, keep = ArchiveStore::put, drop = { ArchiveStore.remove(setOf(it.key)) }, delete = ::delete,
            ).go()
        } finally { s.close() }
    }

    /** Archives [g] on the player's word that they have a copy. [ended] hears why it stayed, or null. Main thread. */
    fun own(ctx: Context, g: Game, ended: (Stays?) -> Unit) {
        val a = ctx.applicationContext
        app = a
        Thread({
            var why: Stays? = null
            var done: Archived? = null
            try {
                done = ArchiveRun(note = { f -> note(g, f, null) }, files = { files(g) }, open = { open(a, g) }, check = null, lock = lock, keep = ArchiveStore::put, drop = { ArchiveStore.remove(setOf(it.key)) }, delete = ::delete).go()
            } catch (e: Stay) { why = e.why } catch (_: IOException) { why = Stays.Stuck }
            main.post { done?.let { archived(a, it) }; ended(why) }
        }, "tandem-archive-own").start()
    }

    private fun files(g: Game): List<File>? = DeleteGame.filesOf(g).takeIf { it.ok }?.files?.map { it.file.absoluteFile }?.sortedBy { it != g.file.absoluteFile }?.takeIf { it.firstOrNull() == g.file.absoluteFile && it.none(File::isDirectory) }

    private fun note(g: Game, files: List<File>, r: RemoteGame?) =
        Archived(g.key, g.platform.id, g.fileTitle, files.map(ArchiveFiles::note), g.discs.map { it.path }, g.group, r?.path, r?.home ?: g.file.name, System.currentTimeMillis())

    /** Whether [g] may be open: then its files stay. */
    private fun open(a: Context, g: Game): Boolean = RunningGames.mayRunNow(a).any { it.game?.key == g.key }

    private fun delete(f: File): Boolean { DeletePlanner.delete(listOf(DeleteFile(f, f.length())), DeleteGame.roots()); return !f.exists() }

    private fun archived(a: Context, x: Archived) {
        x.files.forEach { FileChecks.forget(it.path) }
        val g = Libraries.byKey(x.key)
        // In its place at once, not only after the scan.
        Libraries.all = Libraries.all?.let { libs -> ArchiveFiles.blend(libs, libs.map { it.platform }, listOf(x), Show.All) { ArtIndex(it.artIds, true, emptyList()) }.libs }
        val now = Libraries.byKey(x.key)
        if (now != null) {
            if ((Selection.current as? Selected.GameItem)?.game?.key == x.key) Selection.current = Selected.GameItem(now)
            if (Nav.menuFor?.key == x.key) Nav.menuFor = now
            Nav.focusTick++
        }
        if (g != null) PcGames.gone(g)
        ArchiveGame.archived(a, x)
        scan()
    }

    // --- The library --------------------------------------------------------------------------------------------------

    /** Before a scan: what a stop in the middle left behind goes now. */
    fun tidy() {
        if (ArchiveStore.data.games.none { it.left.isNotEmpty() }) return
        synchronized(lock) { ArchiveStore.data.games.forEach { ArchiveFiles.rest(it, ArchiveStore::put, ::delete) } }
    }

    /** Called by [io.github.zahakj.tandem.Library.scan]: [libs] with the archived games in their places, or [libs] itself when there are none. */
    fun blend(libs: List<PlatformLibrary>, platforms: List<Platform>, quick: Boolean, roots: List<File>): List<PlatformLibrary> {
        if (ArchiveStore.data.games.isEmpty()) return libs
        return synchronized(lock) {
            val b = ArchiveFiles.blend(libs, platforms, ArchiveStore.data.games, PcGames.show) { p -> ArtIndex(p.artIds, quick, roots, esde = { io.github.zahakj.tandem.data.EsDe.of(p, emptyList(), io.github.zahakj.tandem.data.ArtHome.all(), quick) }) }
            // Here again: from now on a game like any other.
            if (!quick) ArchiveStore.remove(b.back)
            b.libs
        }
    }
}
