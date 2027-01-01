package io.github.zahakj.tandem.monitor

import android.content.Context
import android.util.Log
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Tandem's second way to a privileged shell, when Shizuku isn't there: `su`, on a rooted handheld whose root manager
 * lets Tandem have it. Everything that runs `su` asks [allowed] first. A root manager may ask the player and says so on
 * the screen each time it refuses, so one refusal counts for as long as the process runs. The Monitor's process also
 * writes it down, for [RETRY_MS]. Root is asked for again only when the player turns on something that uses it
 * ([askAgain]).
 */
object RootShell {
    /** After a refusal (or no answer), `su` is left alone this long. */
    const val RETRY_MS = 24 * 60 * 60_000L
    /** How long the root manager may take to answer (Magisk's prompt waits 10 s by default). */
    private const val ANSWER_MS = 15_000L
    private const val MARK = "monitor-root-refused"

    private val dirs = listOf("/system/bin", "/system/xbin", "/sbin", "/debug_ramdisk", "/su/bin", "/system/sbin", "/vendor/bin")
    @Volatile private var mark: File? = null

    /** Refused in this process, and nowhere to write it down. */
    @Volatile private var refusedHere = false
    @Volatile var granted = false
        private set

    /** Both replaced by tests. */
    internal var there: () -> Boolean = { dirs.any { File(it, "su").exists() } }
    internal var ask: () -> Boolean = ::askSu

    fun init(ctx: Context) { if (mark == null) mark = File(ctx.applicationContext.filesDir, MARK) }

    /** A `su` is on this handheld (whether Tandem may use it is another matter). */
    fun present(): Boolean = there()

    private fun refusedLately(): Boolean = mark?.let { it.isFile && System.currentTimeMillis() - it.lastModified() in 0 until RETRY_MS } == true

    /** The root manager said no (or nothing), here or lately: not the same as nobody having asked yet, or no `su`. */
    fun wasRefused(): Boolean = !granted && (refusedHere || refusedLately())

    /** Root may be worth asking for now: a `su` exists, and it wasn't refused lately. */
    fun worthTrying(): Boolean = io.github.zahakj.tandem.access.Access.maySu() && !refusedHere && present() && !refusedLately()

    /**
     * Whether `su` may be run now: the root manager is asked the first time, and its answer kept. Blocking for as long
     * as it takes to answer: call it off the main thread.
     */
    @Synchronized
    fun allowed(): Boolean {
        if (!worthTrying()) return false
        if (!granted) { if (ask()) granted = true else refused("su refused or didn't answer") }
        return granted
    }

    /** The player turned on something that uses root: a refusal from before no longer counts. */
    fun askAgain(ctx: Context) = askAgain(File(ctx.applicationContext.filesDir, MARK))
    internal fun askAgain(mark: File?) { refusedHere = false; runCatching { mark?.delete() } }

    private fun askSu(): Boolean = runCatching {
        val p = ProcessBuilder("su", "-c", "id -u").redirectErrorStream(true).start()
        p.outputStream.close()
        val said = p.waitFor(ANSWER_MS, TimeUnit.MILLISECONDS)
        if (!said) p.destroy()
        said && p.inputStream.bufferedReader().readText().trim() == "0"
    }.getOrDefault(false).also { if (!it) Log.i(MonitorPrefs.TAG, "No root: su refused or didn't answer") }

    /**
     * A root shell (`su`), checked with `id -u`, or null: no `su`, refused lately, or refused now (written down).
     * Blocking for as long as the root manager takes to answer: call it off the main thread.
     */
    fun spawn(): Process? {
        if (!worthTrying()) return null
        val p = runCatching { ProcessBuilder("su").redirectErrorStream(false).start() }.getOrNull() ?: run { refused("no su"); return null }
        val ok = runCatching {
            p.outputStream.write("id -u\n".toByteArray()); p.outputStream.flush()
            var line: String? = null
            val t = Thread { line = runCatching { p.inputStream.bufferedReader().readLine() }.getOrNull() }.apply { isDaemon = true; start() }
            t.join(ANSWER_MS)
            line?.trim() == "0"
        }.getOrDefault(false)
        if (ok) { granted = true; Log.i(MonitorPrefs.TAG, "Monitor shell: root (su), Shizuku isn't there"); return p }
        runCatching { p.destroy() }
        runCatching { p.waitFor(1, TimeUnit.SECONDS) }
        Log.i(MonitorPrefs.TAG, "Monitor shell: no root (su refused or didn't answer)")
        refused("su refused or didn't answer")
        return null
    }

    private fun refused(why: String) {
        granted = false
        val written = runCatching { mark?.let { it.writeText(why); it.setLastModified(System.currentTimeMillis()) } }.getOrNull() == true
        if (!written) refusedHere = true
    }
}
