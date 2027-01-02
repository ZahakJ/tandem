package io.github.zahakj.tandem.access

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.A11yHeal
import io.github.zahakj.tandem.ControllerHomeService
import io.github.zahakj.tandem.Immersion
import io.github.zahakj.tandem.Notes
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.monitor.MonitorLink

/**
 * One yes to device access is enough (docs/DEVICE-ACCESS.md, "One yes"): what Android would ask for on a page of its own,
 * Tandem switches on for itself, when a chosen feature needs it and only that. Everything here is for Tandem alone;
 * access/Rules.kt lets nothing else through. Without device access nothing is done, and the caller opens Android's page.
 */
object OneYes {
    enum class Need {
        /** Hearing a picked button in games: Tandem's accessibility service. */
        Keys,
        /** Showing over games. */
        Overlay,
        /** Do Not Disturb. */
        Quiet,
        /** Notifications, for the side panel. */
        Notes,
    }

    private val main = Handler(Looper.getMainLooper())

    /** Moves when one of these changed, for what shows them. */
    var changed by mutableIntStateOf(0)
        private set
    internal fun bump() { main.post { changed++ } }

    fun has(ctx: Context, n: Need): Boolean = when (n) {
        Need.Keys -> ControllerHomeService.enabled(ctx)
        Need.Overlay -> Settings.canDrawOverlays(ctx)
        Need.Quiet -> Immersion.granted(ctx)
        Need.Notes -> Notes.allowed(ctx)
    }.also { if (it && n != Need.Keys) runCatching { given(ctx, n).let { f -> if (!f.exists()) { f.parentFile?.mkdirs(); f.createNewFile() } } } }

    /** There once [n] was seen allowed. A file, as the Monitor's own process looks too. */
    private fun given(ctx: Context, n: Need) = java.io.File(ctx.applicationContext.noBackupFilesDir, "access-given/${n.name.lowercase()}")

    /** The player took [n] away in Android's settings: it was allowed and isn't. Tandem never brings that back without a question. */
    fun off(ctx: Context, n: Need): Boolean = if (n == Need.Keys) A11yHeal.off(ctx) else !has(ctx, n) && given(ctx, n).exists()

    /** Device access is there, waiting for the handheld's own when it is only just starting. Blocking. */
    fun ready(ctx: Context): Boolean = Shell.ready() || Access.handheld(ctx) && Access.helper() != null

    /** Switches [n] on unless it is, and looks that it is. [want]: see [A11yHeal.turnOn]. Blocking. */
    fun allow(ctx: Context, n: Need, want: String? = null): Boolean {
        val app = ctx.applicationContext
        if (n == Need.Keys) return A11yHeal.turnOn(app, want).also { bump() }
        if (has(app, n)) return true
        if (!ready(app)) return false
        when (n) {
            Need.Overlay -> MonitorLink.grantOverlay(app)
            Need.Quiet -> Immersion.allow(app)
            else -> Notes.allowWithShizuku(app)
        }
        // Android may take a moment to say so.
        waitFor(SAID_MS) { has(app, n) }
        return has(app, n).also { bump() }
    }

    @Volatile private var allowing = false
    @Volatile private var refused = false

    /**
     * A press in a game needs to show over it and may not yet: allowed now, then [go] on the main thread. False when there is
     * nothing to wait for: it may already, can't be allowed here, or the player took it away. Any thread.
     */
    fun overlayFirst(ctx: Context, go: () -> Unit): Boolean {
        if (has(ctx, Need.Overlay) || refused || off(ctx, Need.Overlay) || !Shell.ready()) return false
        if (allowing) return true
        allowing = true
        Thread({
            val ok = runCatching { allow(ctx, Need.Overlay) }.getOrDefault(false)
            main.post {
                // For this press only, which would ask again at once. The next one tries again.
                refused = !ok
                allowing = false
                try { go() } finally { refused = false }
            }
        }, "tandem-allow-overlay").start()
        return true
    }

    /**
     * Looks for [what] every few milliseconds, for about [ms]: a number of looks, so it ends whatever the clock does. Nothing
     * may be held meanwhile. Blocking.
     */
    internal fun waitFor(ms: Long, every: Long = 50, what: () -> Boolean): Boolean {
        repeat((ms / every).toInt().coerceAtLeast(1)) { if (what()) return true; Thread.sleep(every) }
        return what()
    }

    /** [what] on a thread of its own; false when it hasn't ended after [ms]. Blocking. */
    internal fun within(ms: Long, what: () -> Boolean): Boolean {
        val said = java.util.concurrent.atomic.AtomicBoolean(false)
        Thread({ said.set(runCatching(what).getOrDefault(false)) }, "tandem-one-yes-do").apply { isDaemon = true; start() }.join(ms)
        return said.get()
    }

    /** Forgets everything, between tests. */
    internal fun reset(ctx: Context) { allowing = false; refused = false; given(ctx, Need.Overlay).parentFile?.deleteRecursively() }

    private const val SAID_MS = 1_000L
}
