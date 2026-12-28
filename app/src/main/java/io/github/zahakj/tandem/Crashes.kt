package io.github.zahakj.tandem

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import io.github.zahakj.tandem.data.CrashNotes
import io.github.zahakj.tandem.data.CrashReport
import io.github.zahakj.tandem.data.Exit
import io.github.zahakj.tandem.data.Redactor
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Why Tandem closed, for the bug report (BugReport.kt): its own notes ([CrashNotes]) and what Android remembers. Never sent. */
object Crashes {
    private const val EXITS = 8
    private const val MAX_TRACE = 6 shl 20

    /** Where neither a backup nor a move to a new device takes it. */
    private fun file(ctx: Context, main: Boolean) = File(ctx.noBackupFilesDir, if (main) "crashes.txt" else "crashes-monitor.txt")

    /** From the start of each of Tandem's processes. Android's own handling goes on as before. */
    fun watch(ctx: Context, main: Boolean) = Thread.setDefaultUncaughtExceptionHandler(
        CrashNotes(file(ctx, main), "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})").handler(Thread.getDefaultUncaughtExceptionHandler()),
    )

    /** The report's crashes.txt; blocking. */
    fun report(ctx: Context, redactor: Redactor): String {
        val day = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT)
        val notes = listOf(true, false).flatMap { main -> runCatching { CrashNotes.read(file(ctx, main)) }.getOrDefault(emptyList()) }.sortedByDescending { it.time }
        return CrashReport.text(notes, runCatching { exits(ctx) }.getOrNull(), redactor) { day.format(Date(it)) }
    }

    private fun exits(ctx: Context): List<Exit> =
        ctx.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, EXITS).map { x ->
            Exit(x.timestamp, x.processName.removePrefix(ctx.packageName).ifEmpty { "Tandem" }, x.reason, x.status, x.importance, x.pss / 1024, x.rss / 1024,
                x.description, runCatching { frames(x) }.getOrDefault(emptyList()))
        }

    private fun frames(x: ApplicationExitInfo): List<String> = when {
        x.reason == Exit.ANR -> x.traceInputStream?.bufferedReader()?.use { Exit.mainThread(it.lineSequence()) }
        x.reason == Exit.NATIVE && Build.VERSION.SDK_INT >= 31 -> x.traceInputStream?.use { i ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(32 * 1024)
            while (out.size() <= MAX_TRACE) { val n = i.read(buf); if (n < 0) break; out.write(buf, 0, n) }
            if (out.size() > MAX_TRACE) null else Exit.tombstone(out.toByteArray())
        }
        else -> null
    }.orEmpty()
}
