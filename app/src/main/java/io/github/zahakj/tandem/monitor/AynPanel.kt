package io.github.zahakj.tandem.monitor

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import io.github.zahakj.tandem.Shell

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
 *
 * So Tandem lends the button to AYN exactly when AYN should have it ([aynWanted]): when the player chose AYN, and when
 * Tandem's panel isn't answering. Otherwise TccServices is off, and a screen turned off is covered by Tandem itself. Without root nothing is disabled; then AYN's panel,
 * opened by the same press, is closed again ([closeIfOpen]), which shows it for a moment.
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

    /** The root shell line that turns AYN's panel service on or off and restarts the assistant so it takes effect. */
    fun script(on: Boolean): String =
        (if (on) "pm default-state $PACKAGE/$SERVICE >/dev/null 2>&1 || pm enable $PACKAGE/$SERVICE >/dev/null 2>&1; " else "pm disable $PACKAGE/$SERVICE >/dev/null 2>&1; ") +
            "p=\$(pidof $PACKAGE); [ -n \"\$p\" ] && kill \$p; echo done"

    /** Whether AYN's panel service is on (null: not an AYN handheld). */
    fun enabled(ctx: Context): Boolean? = runCatching {
        ctx.packageManager.getComponentEnabledSetting(component) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }.getOrNull()

    /**
     * Turns AYN's panel service [on] or off when it isn't already. Blocking (root through Shizuku): call it off the main
     * thread. True when it ends up as asked.
     */
    @Synchronized
    fun set(ctx: Context, on: Boolean): Boolean {
        val now = enabled(ctx) ?: return on
        if (now == on) return true
        if (!Shell.ready()) return false
        val line = script(on)
        if (Shell.root()) Shell.run("sh", "-c", line) else Shell.run("su", "-c", line)
        val done = enabled(ctx) == on
        Log.i(MonitorPrefs.TAG, if (done) "AYN's panel service ${if (on) "back on" else "off"}" else "AYN's panel service unchanged (no root?)")
        return done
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
     * Without root only: closes AYN's panel if the same press opened it, with a release only AYN hears. Blocking; call
     * it [DEBOUNCE_MS] or more after the press. True when it was open.
     */
    fun closeIfOpen(ctx: Context): Boolean {
        if (enabled(ctx) != true) return false
        if (!open(Shell.run("sh", "-c", COMMAND))) return false
        Shell.run("am", "broadcast", "-a", MonitorService.MIDDLE_ACTION, "-p", PACKAGE, "--ez", MiddleExtras.X_DOWN, "false", "--ez", MiddleExtras.X_LONG, "false")
        Log.i(MonitorPrefs.TAG, "AYN's panel opened with Tandem's; closed it")
        return true
    }
}
