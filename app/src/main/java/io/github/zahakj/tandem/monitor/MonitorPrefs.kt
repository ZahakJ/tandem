package io.github.zahakj.tandem.monitor

import android.content.Context
import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Tandem Monitor's settings, in their own small file (`files/monitor/prefs.json`) because two processes read them:
 * Tandem's, whose Settings rows write it, and the monitor's own (MonitorService, `:monitor`), which reads it again each
 * time it shows. No Tandem store is loaded for that.
 */
@Serializable
data class MonitorSettings(
    /** MiddleMode's id. Tandem's panel unless the player picks AYN's, or the split, in Settings. */
    val middle: String = MiddleMode.Monitor.id,
    /** The whole bottom screen, or the small readout in a corner. */
    val mini: Boolean = false,
    val graph: Boolean = true,
    val gpu: Boolean = true,
    val cpu: Boolean = true,
    val temps: Boolean = true,
    val power: Boolean = true,
    val memory: Boolean = true,
    /** The monitor's own cost, the middle button's last broadcast: for checking it on the device. */
    val debug: Boolean = false,
    /** While one screen is off (the panel's Screens, or a held middle button): the focus lock to put back after. */
    val savedFocus: Int? = null,
    val savedFocusKeys: Int? = null,
) {
    val middleMode: MiddleMode get() = MiddleMode.of(middle)
}

object MonitorPrefs {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    fun dir(ctx: Context): File = File(ctx.applicationContext.filesDir, "monitor").apply { mkdirs() }

    private fun file(ctx: Context) = File(dir(ctx), "prefs.json")

    fun load(ctx: Context): MonitorSettings =
        runCatching { json.decodeFromString<MonitorSettings>(file(ctx).readText()) }.getOrDefault(MonitorSettings())

    fun save(ctx: Context, s: MonitorSettings) {
        val f = file(ctx)
        val tmp = File(f.parentFile, f.name + ".tmp")
        runCatching { tmp.writeText(json.encodeToString(s)); tmp.renameTo(f) }.onFailure { Log.w(TAG, "Monitor settings not saved", it) }
    }

    /** The middle button's key code once learned (MiddleLearn), or null. */
    fun learnedKey(ctx: Context): Int? = runCatching { File(dir(ctx), "middle-key").readText().trim().toInt() }.getOrNull()

    fun learnKey(ctx: Context, code: Int) {
        runCatching { File(dir(ctx), "middle-key").writeText(code.toString()) }
    }

    /** The monitor process's last crash: when, and what (a few lines), or null. */
    fun lastCrash(ctx: Context): String? = runCatching { File(dir(ctx), "crash.txt").readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }

    fun writeCrash(ctx: Context, t: Throwable) {
        val head = (listOf(t.toString()) + t.stackTrace.take(12).map { "  at $it" } + listOfNotNull(t.cause?.let { "caused by $it" })).joinToString("\n")
        runCatching { File(dir(ctx), "crash.txt").writeText("${System.currentTimeMillis()}\n$head\n") }
    }

    /** The last middle-button broadcast's extras, for checking on the device (also in the log). */
    fun writeLastPress(ctx: Context, text: String) {
        runCatching { File(dir(ctx), "middle-last.txt").writeText(text) }
    }

    fun lastPress(ctx: Context): String? = runCatching { File(dir(ctx), "middle-last.txt").readText() }.getOrNull()

    const val TAG = "TandemMonitor"
}
