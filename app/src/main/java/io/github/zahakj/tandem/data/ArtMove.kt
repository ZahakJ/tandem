package io.github.zahakj.tandem.data

import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import java.io.File

/**
 * Moving what is downloaded already to where art is saved now ([ArtMover]), in the background while Tandem is on
 * screen: it waits while a game is played or a scrape runs. Nothing is written down about it: what is left to move is
 * whatever is still in another place, so it goes on after a stop, a card taken out or Tandem closed.
 */
object ArtMove {
    /** [files] and [bytes] to move, or being moved, with [done] of them seen to and [stayed] left where they were. */
    data class State(val files: Int, val bytes: Long, val done: Int = 0, val stayed: Int = 0)

    var state by mutableStateOf<State?>(null)
        internal set
    var running by mutableStateOf(false)
        internal set
    @Volatile private var stop = false

    private val main = Handler(Looper.getMainLooper())

    /** Settings files that name no art, or only as a cache or a record of what was. */
    private val SKIPPED = setOf("library.json", "scan-cache.json", "system-storage.json", "widget-cache.json", "cocoon-undo.json", "icon-grid-undo.json", "archive.json")

    private fun mover(): ArtMover? {
        val list = Media.list ?: return null
        val homes = if (ArtHome.withGames) ArtMover.homes(Libraries.games) else null
        val base = ArtHome.picked ?: Library.romsDir
        val names = Media.filesDir()?.listFiles { f -> f.extension == "json" && f.name !in SKIPPED }.orEmpty()
        return ArtMover(
            list, ArtHome.media(), belongs = { rel, _ -> if (homes != null) homes[ArtMover.gameOf(rel)] else base },
            inUse = ArtMover.named(names.asSequence().mapNotNull { runCatching { it.readText() }.getOrNull() }), quiet = ::quiet, repoint = ::repoint,
        )
    }

    /** Why nothing can be moved, seen by the last [waiting]. */
    @Volatile internal var near: ArtMover.Near? = null
        private set

    /** What there is to move now: files and bytes. Reads the disk; nothing at all for those who never chose a place. */
    fun waiting(): State? {
        val d = SystemPrefs.data
        near = null
        if (d.artPlace.isEmpty() && d.artPlaces.isEmpty()) return null
        val m = mover() ?: return null
        return m.plan().also { near = m.near }.takeIf { it.isNotEmpty() }?.let { p -> State(p.size, p.sumOf { it.size }) }
    }

    /** Starts moving. [ended] hears on the main thread how it went, and how much room is missing when there isn't enough. */
    internal fun start(ended: (ArtMover.End, State, missing: Long) -> Unit) {
        if (running) return
        running = true
        stop = false
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            var now = State(0, 0)
            var end = ArtMover.End.Stopped
            var missing = 0L
            runCatching {
                val m = mover() ?: return@runCatching
                val steps = m.plan()
                now = State(steps.size, steps.sumOf { it.size })
                tell(now)
                missing = m.missing(steps)
                if (missing > 0) { end = ArtMover.End.Full; return@runCatching }
                var told = 0L
                end = m.run(steps, ::mayGoOn) { _, moved ->
                    now = now.copy(done = now.done + 1, stayed = now.stayed + if (moved) 0 else 1)
                    val t = System.nanoTime() / 1_000_000
                    // The last one always: the library takes the files over after it, and the count would stand still short of the end.
                    if (t - told > 250 || now.done == now.files) { told = t; tell(now) }
                }
                tidy()
            }.onFailure { android.util.Log.w("Tandem", "Moving art stopped", it) }
            Media.forgetFolders()
            main.post { state = null; running = false; ended(end, now, missing) }
        }, "tandem-art-move").apply { isDaemon = true }.start()
    }

    fun stop() { stop = true }

    private fun tell(s: State) { main.post { if (running) state = s } }

    private fun mayGoOn(): Boolean {
        while (!stop && (Scraper.backgrounded.value || Scraper.running)) Thread.sleep(2_000)
        return !stop
    }

    /** Until nothing has been pressed for a moment, or [LONGEST_WAIT] has gone by. */
    private fun quiet() {
        val until = SystemClock.elapsedRealtime() + LONGEST_WAIT
        while (SystemClock.elapsedRealtime() < until && (io.github.zahakj.tandem.Selection.held || SystemClock.elapsedRealtime() - io.github.zahakj.tandem.Idle.last < STILL)) Thread.sleep(100)
    }

    private const val STILL = 1_200L
    private const val LONGEST_WAIT = 60_000L

    /** A place that has been left, with nothing of anyone's in it any more, needn't be looked in. */
    private fun tidy() {
        val empty = SystemPrefs.data.artPlaces.filter { p ->
            val f = File(p, ArtHome.FOLDER)
            p.startsWith("/") && !ArtHome.away(f) && f.list().isNullOrEmpty()
        }
        if (empty.isNotEmpty()) SystemPrefs.update { it.copy(artPlaces = it.artPlaces - empty.toSet()) }
    }

    /** The library names each file by its new place from here on: its details, its pins, their frames and its source. */
    internal fun repoint(files: Map<File, File>) {
        val to = files.entries.associate { it.key.path to it.value.path }
        for ((from, now) in files) {
            Media.noteSource(now, Media.sourceOf(from.path))
            ArtHome.moved.remove(now.path)
            ArtHome.moved[from.path] = now
            FileChecks.forget(from.path); FileChecks.forget(now.path)
        }
        io.github.zahakj.tandem.ui.Images.moved(to)
        val at = ArtPaths(to)
        fun touches(m: GameMeta) = MediaKind.entries.any { it.get(m) in at } || m.topArt in at || m.bottomArt in at ||
            m.topFrames.orEmpty().keys.any { it in at } || m.bottomFrames.orEmpty().keys.any { it in at }
        Store.updateAll(Store.meta.filterValues(::touches).mapValues { { m: GameMeta -> renamed(m, at) } })
        // On the disk before the old files go: a pin whose picture went would be lost.
        Store.flush()
    }

    private fun renamed(m: GameMeta, to: ArtPaths<String>): GameMeta {
        var out = MediaKind.entries.fold(m) { acc, k -> to[k.get(acc)]?.let { k.set(acc, it) } ?: acc }
        out = out.copy(topArt = to[out.topArt] ?: out.topArt, bottomArt = to[out.bottomArt] ?: out.bottomArt)
        return out.copy(topFrames = out.topFrames?.mapKeys { to[it.key] ?: it.key }, bottomFrames = out.bottomFrames?.mapKeys { to[it.key] ?: it.key })
    }
}
