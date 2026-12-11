package io.github.zahakj.tandem.monitor

import android.content.Context
import android.util.Log
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The Monitor's second way to a privileged shell, when Shizuku isn't there: `su`, on a rooted handheld whose root
 * manager lets Tandem have it. Tried at most once a [RETRY_MS] after a refusal (a root manager may ask the player, and
 * must not ask again and again): the refusal is written down, in a file both of Tandem's processes read.
 */
object RootShell {
    /** After a refusal (or no answer), `su` is left alone this long. */
    const val RETRY_MS = 24 * 60 * 60_000L
    /** How long the root manager may take to answer (Magisk's prompt waits 10 s by default). */
    private const val ANSWER_MS = 15_000L

    private val dirs = listOf("/system/bin", "/system/xbin", "/sbin", "/debug_ramdisk", "/su/bin", "/system/sbin", "/vendor/bin")
    @Volatile private var mark: File? = null

    fun init(ctx: Context) { if (mark == null) mark = File(ctx.applicationContext.filesDir, "monitor-root-refused") }

    /** A `su` is on this handheld (whether Tandem may use it is another matter). */
    fun present(): Boolean = dirs.any { File(it, "su").exists() }

    private fun refusedLately(): Boolean = mark?.let { it.isFile && System.currentTimeMillis() - it.lastModified() in 0 until RETRY_MS } == true

    /** Root may be worth asking for now: a `su` exists, and it wasn't refused lately. */
    fun worthTrying(): Boolean = present() && !refusedLately()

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
        if (ok) { Log.i(MonitorPrefs.TAG, "Monitor shell: root (su), Shizuku isn't there"); return p }
        runCatching { p.destroy() }
        runCatching { p.waitFor(1, TimeUnit.SECONDS) }
        refused("su refused or didn't answer")
        return null
    }

    private fun refused(why: String) {
        Log.i(MonitorPrefs.TAG, "Monitor shell: no root ($why); asked again in a day")
        runCatching { mark?.let { it.writeText(why); it.setLastModified(System.currentTimeMillis()) } }
    }
}
