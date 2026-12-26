package io.github.zahakj.tandem.monitor

import android.content.Context
import android.util.Log
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.ShellTool

/*
 * The game's true frame rate where the emulator says nothing of it (Peanuts+ does: GameFeed.kt). SurfaceFlinger counts
 * presents, and an emulator that runs the game at 18 fps on a 36 fps swap chain presents each picture twice: the
 * display's count says 36. So, while the Monitor is open on a game that doesn't count its own frames, the shell runs a
 * small program from Tandem's APK (ShellTool `content`) that captures the game's screen very small, in a quarter-second
 * burst each second at about the refresh rate, and counts how often the picture really changes. It runs only while
 * the Monitor's full view shows a game (never for the frame-rate tag or Pip during play) and only while this renews
 * its lease each second: stopped, or Tandem killed, it ends within three seconds, and only one ever runs.
 *
 * [trueFps] is plain (ContentRateTest): the changes are believed only when they are clearly fewer than the presents
 * (repeats really happen); otherwise the presents stand, since sampling can miss a change but never invent one.
 */
class ContentRate(private val app: Context) {
    @Volatile private var proc: Process? = null
    @Volatile private var display: Long? = null
    /** Changes a second over the last few bursts; null before a reading. */
    @Volatile var changes: Float? = null
        private set
    @Volatile private var at = 0L

    /** Runs while [on], on the screen with physical id [physicalId]. Any thread; cheap when nothing changes. */
    @Synchronized
    fun want(on: Boolean, physicalId: Long?) {
        if (!on || physicalId == null) { stop(); return }
        if (proc?.let(Shell::alive) == true && display == physicalId) return
        stop()
        val apk = runCatching { app.applicationInfo.sourceDir }.getOrNull() ?: return
        // exec: the counter is the shell's own process, so nothing is left behind when it goes.
        val p = Shell.spawn(listOf("sh", "-c", "exec env CLASSPATH='$apk' app_process / ${ShellTool::class.java.name} content $physicalId $MAX_S")) ?: return
        proc = p
        display = physicalId
        val bursts = Bursts()
        Thread({
            runCatching {
                p.inputStream.bufferedReader().forEachLine { line ->
                    Bursts.parse(line)?.let { b -> changes = bursts.add(b); at = android.os.SystemClock.uptimeMillis() }
                }
            }
        }, "tandem-content-rate").apply { isDaemon = true; start() }
        // Its lease: a line a second while this is the counter wanted. Stopped (or Tandem gone), it ends by itself.
        Thread({
            runCatching {
                val out = p.outputStream
                while (proc === p) { out.write('k'.code); out.write('\n'.code); out.flush(); Thread.sleep(1_000) }
            }
            runCatching { p.outputStream.close() }
        }, "tandem-content-lease").apply { isDaemon = true; start() }
        Log.i(MonitorPrefs.TAG, "Monitor: counting the game's real frames on display $physicalId")
    }

    /** The reading, if fresh (the last few seconds). */
    fun fresh(): Float? = changes?.takeIf { android.os.SystemClock.uptimeMillis() - at < 3_000 }

    @Synchronized
    fun stop() {
        val p = proc ?: return
        proc = null
        display = null
        changes = null
        runCatching { p.outputStream.close() }
        runCatching { p.destroy() }
    }

    /** The last few bursts' changes over their time together: one burst of a quarter second is too few frames alone. */
    class Bursts(private val keep: Int = 4) {
        data class Burst(val changes: Int, val ms: Long, val taken: Int)
        private val last = ArrayDeque<Burst>()

        /** Adds [b]; the changes a second over the kept bursts, or null with too little to go on. */
        fun add(b: Burst): Float? {
            if (b.taken < 8 || b.ms <= 0) return null
            last.addLast(b)
            while (last.size > keep) last.removeFirst()
            val ms = last.sumOf { it.ms }
            return if (ms < 400) null else last.sumOf { it.changes } * 1000f / ms
        }

        companion object {
            fun parse(line: String): Burst? {
                val p = line.trim().split(' ')
                if (p.size != 4 || p[0] != "burst") return null
                return Burst(p[1].toIntOrNull() ?: return null, p[2].toLongOrNull() ?: return null, p[3].toIntOrNull() ?: return null)
            }
        }
    }

    companion object {
        private const val MAX_S = 600

        /** The game's real frames a second from the [presents] the display showed and the [changes] counted, or null. */
        fun trueFps(presents: Float?, changes: Float?): Float? {
            if (presents == null || changes == null || presents <= 0f) return null
            // Never more than were presented; believed only when clearly fewer (repeats), and when there are some.
            if (changes < 1f || changes > presents * 0.85f) return null
            return changes
        }
    }
}
