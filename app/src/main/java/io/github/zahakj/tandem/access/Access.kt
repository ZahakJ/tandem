package io.github.zahakj.tandem.access

import android.content.Context
import android.os.IBinder
import android.os.SystemClock
import io.github.zahakj.tandem.Tx
import java.io.File

/**
 * Device access: the one place that says how Tandem may do what Android keeps from apps (docs/DEVICE-ACCESS.md), and
 * which way it goes: the handheld's own ([Handheld]), Shizuku, or not at all. Everything asks through Shell
 * (Launcher.kt), which goes by this.
 *
 * The handheld's own is used only once the player chose it, on this handheld: the choice is kept where no backup and no
 * transfer takes it. Without a choice everything is as it was before there was one: Shizuku, where Tandem is allowed.
 */
object Access {
    enum class Way(val id: String) { Handheld("handheld"), Shizuku("shizuku"), Off("off") }

    @Volatile private var chosen: Way? = null
    @Volatile private var readAt = -1L
    @Volatile private var mainProcess: Boolean? = null

    private fun file(ctx: Context) = File(ctx.applicationContext.noBackupFilesDir, "device-access")

    internal fun isMain(ctx: Context): Boolean = mainProcess ?: (android.app.Application.getProcessName() == ctx.packageName).also { mainProcess = it }

    /** What the player chose; null before any choice. Tandem's other process looks again every few seconds. */
    fun way(ctx: Context): Way? {
        val now = SystemClock.elapsedRealtime()
        if (readAt < 0 || !isMain(ctx) && now - readAt > AGAIN_MS) {
            readAt = now
            chosen = runCatching { file(ctx).takeIf { it.isFile }?.readText()?.trim() }.getOrNull()?.let { id -> Way.entries.firstOrNull { it.id == id } }
        }
        return chosen
    }

    fun handheld(ctx: Context) = way(ctx) == Way.Handheld
    /** Nothing at all: neither Shizuku nor root is asked for anything. */
    fun off(ctx: Context) = way(ctx) == Way.Off
    internal fun off(): Boolean = context()?.let(::off) == true

    /** Whether `su` may be asked for (RootShell): not where the player chose the handheld's own, which asks nothing, or nothing. */
    internal fun maySu(): Boolean = context()?.let(::way).let { it == null || it == Way.Shizuku }

    private fun context(): Context? = runCatching { Tx.context }.getOrNull()

    /** At the start of Tandem's main process: where it was turned on the helper starts, which shows that it still can. */
    fun init(ctx: Context) {
        if (handheld(ctx)) Handheld.wake(ctx) else Handheld.look()
    }

    /** The player chose [way], here and now. Turning the handheld's own on is [turnOn]. */
    fun choose(ctx: Context, way: Way) {
        val f = file(ctx)
        val next = File(f.path + ".new")
        next.writeText(way.id)
        if (!next.renameTo(f)) { f.writeText(way.id); next.delete() }
        chosen = way; readAt = SystemClock.elapsedRealtime()
        if (way != Way.Handheld) { Handheld.turnOff(); runCatching { io.github.zahakj.tandem.A11yHeal.settle(ctx.applicationContext) } }
        android.os.Handler(android.os.Looper.getMainLooper()).post { io.github.zahakj.tandem.ui.ShizukuWatch.version++ }
    }

    /** The way being changed to, while [leave] still puts things back. */
    @Volatile var leaving: Way? = null
        private set
    /** What Tandem did with device access and undoes before it goes; replaced by tests. */
    internal var farewell: (Context) -> Unit = { ctx ->
        val steps = listOf<() -> Unit>(
            { io.github.zahakj.tandem.SleepFreeze.letGo(ctx) },
            { io.github.zahakj.tandem.GameSound.letGo(ctx) },
            { if (io.github.zahakj.tandem.monitor.AynPanel.enabled(ctx) == false) io.github.zahakj.tandem.monitor.AynPanel.restore(ctx) },
        ).map { f -> Thread({ runCatching(f) }, "tandem-access-farewell").apply { isDaemon = true; start() } }
        val until = SystemClock.elapsedRealtime() + FAREWELL_MS
        for (t in steps) t.join((until - SystemClock.elapsedRealtime()).coerceAtLeast(1))
    }

    /**
     * The player chose another [way]. From the handheld's own, a paused game goes on and the maker's panel comes back
     * first, a few seconds at most: nothing could do either afterwards. Not on this thread; [then] on the main one.
     */
    fun leave(ctx: Context, way: Way, then: () -> Unit = {}) {
        val app = ctx.applicationContext
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        if (!handheld(app) || way == Way.Handheld) { choose(app, way); then(); return }
        if (leaving != null) { leaving = way; return }
        leaving = way
        main.post { io.github.zahakj.tandem.ui.ShizukuWatch.version++ }
        Thread({
            runCatching { farewell(app) }
            // Turned on again meanwhile: it stays.
            leaving?.let { choose(app, it) }; leaving = null
            main.post(then)
        }, "tandem-access-leave").start()
    }

    /** Turns the handheld's own on and starts it. Blocking. True when it is up; the choice stays either way. */
    fun turnOn(ctx: Context): Boolean {
        leaving = null
        choose(ctx, Way.Handheld)
        return Handheld.turnOn(ctx)
    }

    /** The handheld's own can be asked now; when it is on and couldn't be yet, it is started for next time. Cheap; any thread. */
    internal fun ready(): Boolean {
        val ctx = context()?.takeIf(::handheld) ?: return false
        return Handheld.ready() || false.also { Handheld.wake(ctx) }
    }

    /** The helper, when the player chose it, started and waited for if it rests: only for a call to be made now. */
    internal fun helper(): HelperLink? = context()?.takeIf(::handheld)?.let(Handheld::shell)

    /**
     * Something that will likely ask for device access has begun (a menu with such a row opens, a game starts): the
     * handheld's own is up by the time it is asked. Does nothing without it. Cheap; any thread.
     */
    fun ahead() { context()?.takeIf(::handheld)?.let { if (Handheld.ready()) Handheld.ahead(it) } }

    /** A call made now goes out at once: nothing has to be started for it first. Starts nothing. Any thread. */
    internal fun awake(): Boolean = context()?.takeIf(::handheld)?.let { Handheld.link() != null } ?: true

    /** The handheld's own is on: its helper goes when nothing asks, so nothing should ask only to look. */
    fun rests(): Boolean = context()?.let(::handheld) == true

    /**
     * A watch over [game] by the handheld's own access, or null without it: see [HelperLink.watch]. [ended] is told when
     * access is turned off, on any thread: whoever has the watch closes it then. Blocking.
     */
    internal fun watch(game: String, ended: () -> Unit): android.os.ParcelFileDescriptor? {
        val pipe = runCatching { helper()?.watch(game) }.getOrNull() ?: return null
        Handheld.watches += ended
        // Turned off just then.
        if (!rests()) { Handheld.watches -= ended; pipe.close(); return null }
        return pipe
    }

    /** The helper's root part, where the handheld's own is on. Blocking. */
    internal fun rootHelper(): HelperLink? {
        val ctx = context() ?: return null
        return if (handheld(ctx) && (Handheld.ready() || Handheld.shell(ctx) != null)) Handheld.rootLink(ctx) else null
    }

    /** Android's service [name], called with the shell's rights: the helper's, else Shizuku's. Null without either. */
    fun service(name: String): IBinder? = helper()?.service(name) ?: runCatching {
        if (!io.github.zahakj.tandem.Shell.shizuku()) return null
        rikka.shizuku.SystemServiceHelper.getSystemService(name)?.let { rikka.shizuku.ShizukuBinderWrapper(it) }
    }.getOrNull()

    /** Forgets the choice read, between tests. */
    internal fun reset() { chosen = null; leaving = null; readAt = -1; mainProcess = null }

    private const val AGAIN_MS = 3_000L
    private const val FAREWELL_MS = 6_000L
}
