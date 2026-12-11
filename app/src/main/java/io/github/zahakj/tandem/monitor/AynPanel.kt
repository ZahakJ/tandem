package io.github.zahakj.tandem.monitor

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import io.github.zahakj.tandem.Shell
import java.io.File
import java.io.RandomAccessFile

/*
 * AYN's own panel (com.odin.dualscreen.assistant), as far as Tandem's panel has to deal with it. Read from its APK:
 *
 * - The app is persistent (Android keeps it running and restarts it when it dies). Its Application binds one service,
 *   TccServices, once at start. TccServices registers the receiver for the middle button's broadcast, draws the panel
 *   (a window of type 2021, TYPE_BOOT_PROGRESS, above every app overlay, so nothing of Tandem's can cover it), and
 *   applies the screen modes (`dual_screen_display_mode`: a black cover window and `sys.temp.disabled.touch` on the
 *   screen that is off). It also stretches the volume past the top and bottom into the second speaker's level.
 * - The framework sends the broadcast whatever the accessibility service does with the key, so the press can't be kept
 *   from AYN. What can be done cleanly is to keep TccServices from running: disabled as a component (root), the
 *   assistant's Application finds nothing to bind and AYN's panel never exists. Enabling it again and restarting the
 *   assistant (Android brings a persistent app back at once) gives everything back as it was.
 * - Disabling the component doesn't stop a TccServices already bound: Android leaves a persistent app's services
 *   alone when one of its components changes. So what counts is what runs (`dumpsys activity services`), not what is
 *   stored: an assistant whose service runs while it should be off (or the other way round) is restarted ([set]).
 *
 * So Tandem lends the button to AYN exactly when AYN should have it ([aynWanted]): when the player chose AYN, and when
 * Tandem's panel isn't answering. Otherwise TccServices is off, and a screen turned off is covered by Tandem itself.
 * Should AYN's panel open with Tandem's all the same, the press closes it and puts its service back off
 * ([closeIfOpen]). Without root nothing is disabled; then AYN's panel, opened by the same press, is closed again,
 * which shows it for a moment.
 */
object AynPanel {
    const val PACKAGE = "com.odin.dualscreen.assistant"
    const val SERVICE = "com.odin.dualscreen.assistant.services.TccServices"
    val component = ComponentName(PACKAGE, SERVICE)

    /** AYN's panel ignores a second release within this much of the last one it acted on. */
    const val DEBOUNCE_MS = 400L

    /**
     * Whether AYN's panel service should run: the button is AYN's, or Tandem's panel is down. (A screen off is Tandem's
     * own cover now: turning AYN's service on for it restarted AYN's assistant, which flickered the screen.)
     */
    fun aynWanted(mode: MiddleMode, tandemAnswers: Boolean): Boolean = mode == MiddleMode.Ayn || !tandemAnswers

    /** The root shell line that stores AYN's panel service as on or off (what runs is [set]'s business). */
    fun script(on: Boolean): String =
        if (on) "pm default-state $PACKAGE/$SERVICE >/dev/null 2>&1 || pm enable $PACKAGE/$SERVICE >/dev/null 2>&1; echo done"
        else "pm disable $PACKAGE/$SERVICE >/dev/null 2>&1; echo done"

    /** The root shell line that restarts AYN's assistant (Android brings a persistent app back at once). */
    const val RESTART = "p=\$(pidof $PACKAGE); [ -n \"\$p\" ] && kill \$p; echo done"

    /** The shell command whose output [running] reads. */
    const val SERVICES = "dumpsys activity services $PACKAGE"

    /** Whether TccServices runs, in a `dumpsys activity services <package>` text (null: no text to read). */
    fun running(dump: String?): Boolean? {
        if (dump.isNullOrBlank()) return null
        return dump.lineSequence().any { "ServiceRecord{" in it && "TccServices" in it }
    }

    /** Whether AYN's panel service is stored as on (null: not an AYN handheld). */
    fun enabled(ctx: Context): Boolean? = runCatching {
        ctx.packageManager.getComponentEnabledSetting(component) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }.getOrNull()

    private fun root(line: String): String? = if (Shell.root()) Shell.run("sh", "-c", line) else Shell.run("su", "-c", line)

    private fun live(): Boolean? = running(root(SERVICES))

    /**
     * Turns AYN's panel service [on] or off, as stored and as running: whenever the running assistant doesn't match,
     * it is restarted and looked at again once it is back. Both of Tandem's processes call this (the monitor's, and
     * Tandem's when the monitor's goes away), so they take turns through a file lock. Blocking (root through Shizuku):
     * call it off the main thread. True when it ends up as asked.
     */
    fun set(ctx: Context, on: Boolean): Boolean = synchronized(this) {
        if (enabled(ctx) == null) return on
        if (!Shell.ready()) return false
        crossProcess(ctx) { apply(ctx, on) }
    }

    private fun apply(ctx: Context, on: Boolean): Boolean {
        if (enabled(ctx) != on) root(script(on))
        val stored = enabled(ctx) == on
        var runs = live()
        var restarts = 0
        while (stored && runs != null && runs != on && restarts < 3) {
            root(RESTART)
            restarts++
            // Its Application binds the service as it starts: give it a moment to come back.
            val until = SystemClock.uptimeMillis() + 3_000
            do { Thread.sleep(250); runs = live() } while (runs != on && SystemClock.uptimeMillis() < until)
        }
        val done = stored && runs != !on
        Log.i(MonitorPrefs.TAG, when {
            !done -> "AYN's panel service not ${if (on) "on" else "off"} (no root?): stored ${enabled(ctx)}, running $runs"
            restarts > 0 -> "AYN's panel service ${if (on) "back on" else "off"}, assistant restarted"
            else -> "AYN's panel service ${if (on) "on" else "off"}"
        })
        return done
    }

    private inline fun <T> crossProcess(ctx: Context, block: () -> T): T {
        val f = runCatching { RandomAccessFile(File(ctx.filesDir, "ayn-panel.lock"), "rw") }.getOrNull() ?: return block()
        return f.use { raf ->
            val lock = runCatching { raf.channel.lock() }.getOrNull()
            try { block() } finally { runCatching { lock?.release() } }
        }
    }

    /** The shell command whose output [open] reads: the window list's header lines only. */
    const val COMMAND = "dumpsys window windows | grep 'Window #'"

    private val untitled = Regex("""Window\{\S+ u\d+ ${Regex.escape(PACKAGE)}\}""")

    /**
     * Whether AYN's panel is open in a `dumpsys window windows` text: a window of AYN's package named by the package
     * (its panel and the dialogs on it are untitled; its screen covers are titled and don't count).
     */
    fun open(dump: String?): Boolean = dump != null && dump.lineSequence().any { untitled.containsMatchIn(it) }

    /**
     * After a press of Tandem's that AYN's broadcast went with: closes AYN's panel if the same press opened it, with a
     * release only AYN hears. Without root that is all there is; with root AYN's panel opening means its service runs
     * when it shouldn't ([wanted] false), so it is put back off. Blocking; call it [DEBOUNCE_MS] or more after the
     * press. True when it was open.
     */
    fun closeIfOpen(ctx: Context, wanted: Boolean): Boolean {
        if (enabled(ctx) == null) return false
        if (!open(Shell.run("sh", "-c", COMMAND))) return false
        Shell.run("am", "broadcast", "-a", MonitorService.MIDDLE_ACTION, "-p", PACKAGE, "--ez", MiddleExtras.X_DOWN, "false", "--ez", MiddleExtras.X_LONG, "false")
        Log.i(MonitorPrefs.TAG, "AYN's panel opened with Tandem's; closed it")
        if (!wanted) set(ctx, false)
        return true
    }
}
