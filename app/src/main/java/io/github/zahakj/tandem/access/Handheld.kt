package io.github.zahakj.tandem.access

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The handheld's own device access: Tandem's helper ([Helper]), started through the maker's service ([MakerService]) and
 * kept while the player has it on ([Access]). Tandem's main process starts it; the Monitor's asks that one for it.
 * There is one with the shell's rights and a root part. Each ends by itself when nothing has needed it for a while, which
 * is resting, not trouble: access stays on ([ready]), and whatever needs it next starts it and waits ([shell]). What is
 * likely to need it soon starts it ahead ([ahead]).
 */
object Handheld {
    enum class State {
        /** Not asked for. */
        Off,
        Starting,
        /** Turned on and proven here: the helper is up, or rests until it is needed. */
        On,
        /** The service hung or didn't answer: it does again once the handheld restarted. */
        Silent,
        /** The service, or Android, didn't let the helper start (another firmware, say). */
        Refused,
    }

    @Volatile var state = State.Off
        internal set

    /** Whether this handheld's maker put the service there; null until looked ([look]). */
    @Volatile var offered: Boolean? = null
        internal set

    /** The service; replaced by tests. */
    internal var maker = MakerService()
    internal var takeMs = TAKE_MS
    /** Whether this Tandem has the program that starts the helper (a build without an NDK hasn't); replaced by tests. */
    internal var built: () -> Boolean = ::program

    private fun program() = runCatching { java.io.File(io.github.zahakj.tandem.Tx.context.applicationInfo.nativeLibraryDir, MakerService.PROGRAM).isFile }.getOrDefault(false)

    private class Kind(val shell: Boolean) {
        val lock = Any()
        @Volatile var link: HelperLink? = null
        @Volatile var asked: Asked? = null
        /** When the last starts were, to leave a helper that keeps ending alone; one that came to rest doesn't count. */
        val starts = ArrayDeque<Long>()
        @Volatile var upAt = 0L
    }

    /** One start: its token, and what came of it. */
    private class Asked(val token: String) {
        val answered = CountDownLatch(1)
        @Volatile var link: HelperLink? = null
        @Volatile var why: String? = null
    }

    private val shell = Kind(true)
    private val root = Kind(false)
    private val main = Handler(Looper.getMainLooper())
    private val up = ArrayList<() -> Unit>()

    /** Runs [f] (on a thread of its own) each time access comes to be there, not each time a helper wakes from its rest. */
    fun whenUp(f: () -> Unit) { synchronized(up) { up += f }; if (ready()) Thread(f, "tandem-access-up").start() }

    /** The helper with the shell's rights, when it is up. Any thread. */
    internal fun link(): HelperLink? = shell.link?.takeIf { it.alive }

    /** The helper is up or rests: what is asked of it is done. Cheap; any thread. */
    internal fun ready(): Boolean = state == State.On || link() != null

    /**
     * The helper, started and waited for when it isn't up (under half a second). On the main thread only one that rests is
     * waited for, and not for long.
     */
    internal fun shell(ctx: Context): HelperLink? {
        link()?.let { return it }
        // One start at a time: whoever comes meanwhile waits for that one's helper.
        if (Looper.myLooper() != Looper.getMainLooper()) return synchronized(shell.lock) { link() ?: if (mayStart()) start(ctx.applicationContext, shell) else null }
        if (state != State.On) return null.also { wake(ctx) }
        Log.i(Go.TAG, "The helper was needed on the main thread")
        var got: HelperLink? = null
        Thread({ got = shell(ctx) }, "tandem-access").apply { start(); join(MAIN_MS) }
        return got ?: link()
    }

    /** Something will likely need the helper in a moment: starts it, or keeps the one there from going just now. */
    internal fun ahead(ctx: Context) {
        val l = link() ?: return wake(ctx)
        Thread({ runCatching { l.hello() } }, "tandem-access-ahead").start()
    }

    /** The root part, started when it isn't up. Blocking (about a second the first time): off the main thread. */
    internal fun rootLink(ctx: Context): HelperLink? = root.link?.takeIf { it.alive } ?: start(ctx, root)

    /** Looks whether the handheld has the service. Asks nothing of it. */
    fun look() {
        // One not found may only not have been up yet, as the handheld started.
        if (offered == true) return
        Thread({ val was = offered; offered = built() && maker.there(); if (offered != was) changed() }, "tandem-access-look").start()
    }

    /** Whether a start of the shell's helper is under way. */
    @Volatile private var trying = false

    /** The helper is wanted and may be down: starts it, not on this thread, and not again and again. */
    fun wake(ctx: Context) {
        if (link() != null || trying || !mayStart(count = false)) return
        Thread({ shell(ctx) }, "tandem-access").start()
    }

    /** Whether the helper may be started once more by itself; [count]s it as started. */
    private fun mayStart(count: Boolean = true): Boolean {
        // Its end may not have been told yet.
        shell.link?.takeIf { !it.alive }?.let { died(shell, it) }
        if (state == State.Silent && maker.stuck) return false
        val now = SystemClock.elapsedRealtime()
        synchronized(shell.starts) {
            while (shell.starts.isNotEmpty() && now - shell.starts.first() > WINDOW_MS) shell.starts.removeFirst()
            if (shell.starts.size >= STARTS || shell.starts.isNotEmpty() && now - shell.starts.last() < GAP_MS) return false
            if (count) shell.starts += now
        }
        return true
    }

    /** The player turned it on (again): starts it now, whatever happened before. Blocking. True when it is up. */
    fun turnOn(ctx: Context): Boolean {
        synchronized(shell.starts) { shell.starts.clear() }
        return start(ctx.applicationContext, shell, player = true) != null
    }

    /** Whoever has a watch open ([Access.watch]): told when it is to be closed. */
    internal val watches = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()

    /** Turned off: the helper and its root part end now. */
    fun turnOff() {
        val gone = listOfNotNull(shell.link, root.link)
        shell.link = null; root.link = null
        shell.asked = null; root.asked = null
        state = State.Off
        changed()
        for (w in watches) { watches -= w; runCatching(w) }
        if (gone.isNotEmpty()) Thread({ gone.forEach { it.end() } }, "tandem-access-off").start()
    }

    /** [player]: somebody just turned it on. */
    private fun start(ctx: Context, kind: Kind, player: Boolean = false): HelperLink? = synchronized(kind.lock) {
        kind.link?.takeIf { it.alive }?.let { return it }
        if (!Access.handheld(ctx)) return null
        // Coming back from its rest is nobody's concern: it is on all the while.
        val rested = state == State.On
        // Nor is another try after a refusal: "not available" stands until one works.
        if (kind.shell && !rested && (player || state == State.Off)) { state = State.Starting; changed() }
        if (kind.shell) trying = true
        // Whatever goes wrong is a helper that didn't come, never a start without an end.
        val link = runCatching { if (Access.isMain(ctx)) startHere(ctx, kind) else fromMain(ctx, kind) }.onFailure { Log.w(Go.TAG, "No helper", it) }.getOrNull()
        kind.upAt = SystemClock.elapsedRealtime()
        val ok = link != null && runCatching { link.hello(); link.binder.linkToDeath({ died(kind, link) }, 0) }.isSuccess
        if (kind.shell) trying = false
        // Turned off while it started.
        if (ok && !Access.handheld(ctx)) { link!!.end(); if (kind.shell) state = State.Off; changed(); return null }
        if (ok) kind.link = link
        if (kind.shell) {
            state = when { ok -> State.On; maker.stuck -> State.Silent; else -> State.Refused }
            if (!ok || !rested) changed()
            if (ok && !rested) synchronized(up) { up.toList() }.forEach { runCatching(it) }
        }
        link?.takeIf { ok }
    }

    private fun startHere(ctx: Context, kind: Kind): HelperLink? {
        val asked = Asked(ByteArray(11).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) })
        val user = android.os.Process.myUid() / 100_000
        val line = MakerService.line(ctx.applicationInfo.nativeLibraryDir, kind.shell, user, asked.token) ?: return null.also { Log.w(Go.TAG, "Tandem isn't where Android installs apps") }
        kind.asked = asked
        val said = maker.start(line)
        if (said == MakerService.Said.Done) asked.answered.await(takeMs, TimeUnit.MILLISECONDS)
        kind.asked = null
        if (asked.link == null) Log.w(Go.TAG, "No helper${if (kind.shell) "" else " as root"}: the service said $said${asked.why?.let { ", the helper said $it" }.orEmpty()}")
        return asked.link
    }

    /** In the Monitor's process: the main one's helper. */
    private fun fromMain(ctx: Context, kind: Kind): HelperLink? = runCatching {
        val got = ctx.contentResolver.call(Uri.parse("content://${ctx.packageName}${AccessProvider.AUTHORITY}"), Wire.GET, if (kind.shell) Wire.SHELL else Wire.ROOT, null)
        got?.getBinder(Wire.X_BINDER)?.let { b -> HelperLink(b) { next(ctx, kind, it) } }
    }.getOrNull()

    /** For the other process: this one's helper, started when it isn't up. Blocking. */
    internal fun give(ctx: Context, root: Boolean): IBinder? =
        (if (root) rootLink(ctx) else shell(ctx))?.binder

    /** A helper says it is there (AccessProvider): taken only from the user it should run as, with the token of this start. */
    internal fun take(by: Int, token: String?, b: IBinder?): Boolean {
        val kind = when (by) { Rights.SHELL -> shell; 0 -> root; else -> return false }
        val asked = kind.asked?.takeIf { same(it.token, token) } ?: return false
        if (b == null || asked.link != null) return false
        asked.link = HelperLink(b) { gone -> runCatching { io.github.zahakj.tandem.Tx.context }.getOrNull()?.let { next(it, kind, gone) } }
        asked.answered.countDown()
        return true
    }

    /** A helper couldn't confirm that it has only the rights it should have, and ended. */
    internal fun failed(token: String?, why: String?) {
        for (kind in listOf(shell, root)) kind.asked?.takeIf { same(it.token, token) }?.let { it.why = why?.take(40); it.answered.countDown() }
    }

    private fun same(a: String, b: String?) = b != null && MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    /** [gone] turned out to have ended as it was called: the one to call instead. Not on the main thread for long. */
    private fun next(ctx: Context, kind: Kind, gone: HelperLink): HelperLink? {
        died(kind, gone)
        return if (!Access.handheld(ctx)) null else if (kind.shell) shell(ctx) else rootLink(ctx)
    }

    /** A helper ended, as it does when nothing needed it for a while. The next need starts it, unless it keeps ending. */
    private fun died(kind: Kind, link: HelperLink) {
        val often = synchronized(kind.starts) {
            if (kind.link !== link) return
            kind.link = null
            if (!kind.shell) return
            if (SystemClock.elapsedRealtime() - kind.upAt >= Helper.REST_MS) kind.starts.clear()
            kind.starts.size >= STARTS
        }
        Log.i(Go.TAG, "The helper is gone")
        if (often) { state = State.Refused; changed() }
    }

    private fun changed() { main.post { io.github.zahakj.tandem.ui.ShizukuWatch.version++ } }

    /** Forgets everything, between tests. */
    internal fun reset() {
        for (k in listOf(shell, root)) { k.link = null; k.asked = null; synchronized(k.starts) { k.starts.clear() } }
        synchronized(up) { up.clear() }
        state = State.Off; trying = false; watches.clear(); offered = null; maker = MakerService(); takeMs = TAKE_MS; built = ::program
    }

    /** From the service's answer to the helper's: two starts of a small program, under a second on both handhelds. */
    private const val TAKE_MS = 10_000L
    /** The longest the main thread is held for a helper that rests. */
    private const val MAIN_MS = 1_500L
    private const val GAP_MS = 1_500L
    /** At most this many starts by itself in [WINDOW_MS]. */
    private const val STARTS = 4
    private const val WINDOW_MS = 10 * 60_000L
}
