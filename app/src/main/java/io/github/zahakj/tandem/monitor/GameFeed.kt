package io.github.zahakj.tandem.monitor

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.Process
import android.os.SystemClock
import android.util.Log

/*
 * A game's own frame figures, handed straight to Tandem: no Shizuku, no root, no file another app may not read.
 *
 * Peanuts+' game process already binds Tandem's GameKeepAlive service (so Tandem keeps the game's importance). The
 * binder it gets back is [Feed]: on it the game pushes the same text it writes to ctl/frames.json (schema 2: the
 * figures, the frame counter and the newest frame times), each time it writes it, as a one-way call. The Monitor
 * reads the newest one from here ([text]) before anything else.
 *
 * The protocol is small and versioned, so either side may be older:
 *  - [TX_PUSH] (one-way): the interface token [DESCRIPTOR], the sender's version (Int), the text (String). A sender of
 *    a later version may add fields to the text; the reader ignores what it doesn't know (PeanutsFrames.parse).
 *  - [TX_VERSION]: the reply holds [VERSION], for a sender that wants to know what this Tandem takes.
 *  - [TX_HELLO] (one-way, version 2): the game's own binder, on which the companion asks it to put its second screen
 *    away or bring it back ([secondScreen]), as Peanuts+' four-finger tap does.
 *  - [TX_PULL] (Tandem's own processes only): the newest push for a package, for the `:monitor` process, which the
 *    game doesn't bind.
 *  - An older Tandem answers every call with nothing (its binder is a plain Binder), and an older game never calls:
 *    the Monitor then times frames the way it did before (SurfaceFlinger).
 *
 * A push is kept under the package of the app that made it (from its uid), so an app can only ever speak for itself.
 */
object GameFeed {
    const val DESCRIPTOR = "io.github.zahakj.tandem.GameFeed"
    const val VERSION = 2
    const val TX_PUSH = IBinder.FIRST_CALL_TRANSACTION
    const val TX_VERSION = IBinder.FIRST_CALL_TRANSACTION + 1
    const val TX_PULL = IBinder.FIRST_CALL_TRANSACTION + 2
    /** From the game (version 2, one-way): its own binder, on which Tandem asks for its second screen ([secondScreen]). */
    const val TX_HELLO = IBinder.FIRST_CALL_TRANSACTION + 3
    /** On the game's binder: int want (-1 ask, 0 away, 1 shown); the reply: -1 none to change now, 0 away, 1 shown. */
    const val TX_SCREEN = IBinder.FIRST_CALL_TRANSACTION

    /** A push older than this is not the game's now (it paused, or closed). */
    const val FRESH_MS = 5_000L
    /** Longer is no frames.json (schema 2 is about 1 KB). */
    const val MAX_CHARS = 64 * 1024

    /** One push: who made it, its text, and when it arrived (elapsedRealtime). */
    class Entry(val pkg: String, val text: String, val at: Long)

    @Volatile private var latest: Entry? = null

    /** A push arrived (from [Feed], in Tandem's process). */
    fun put(pkg: String, text: String, at: Long = SystemClock.elapsedRealtime()) {
        if (text.isEmpty() || text.length > MAX_CHARS) return
        val was = latest
        latest = Entry(pkg, text, at)
        if (was?.pkg != pkg) runCatching { Log.i(MonitorPrefs.TAG, "Monitor gets $pkg's frames from the game itself") }
    }

    /** The newest push, when it is fresh at [now]. */
    fun fresh(now: Long = SystemClock.elapsedRealtime()): Entry? = latest?.takeIf { now - it.at in 0..FRESH_MS }

    /** For the tests. */
    internal fun clear() { latest = null; pulled = null }

    /**
     * [pkg]'s newest pushed text, when fresh: in Tandem's process straight from [put]; in `:monitor` pulled from
     * Tandem's process over GameKeepAlive's binder ([Puller]). Null when the game pushes nothing (an older build, or
     * another app). Blocking for a binder call at most: call it off the main thread in `:monitor`.
     */
    fun text(ctx: Context, pkg: String): String? = entry(ctx)?.takeIf { it.pkg == pkg }?.text

    /** The app pushing frames now, if any (the game, when nothing else says which one is in front). */
    fun pusher(ctx: Context): String? = entry(ctx)?.pkg

    private fun entry(ctx: Context): Entry? {
        fresh()?.let { return it }
        if (Puller.local(ctx)) return null
        return Puller.pull(ctx)
    }

    // ---- Tandem's process: the binder the game gets ----

    /** GameKeepAlive's binder: keeps Tandem at the game's importance (by being bound) and takes its pushes. */
    class Feed(private val ctx: Context) : Binder() {
        private var uid = -1
        private var pkg: String? = null

        private fun caller(): String? {
            val u = getCallingUid()
            if (u == uid) return pkg
            uid = u
            pkg = runCatching { ctx.packageManager.getPackagesForUid(u)?.firstOrNull() }.getOrNull()
            return pkg
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            when (code) {
                TX_PUSH -> {
                    if (!token(data)) return false
                    data.readInt() // the sender's version: every version's text is read the same way
                    val text = data.readString() ?: return true
                    caller()?.let { put(it, text) }
                    return true
                }
                TX_HELLO -> {
                    if (!token(data)) return false
                    data.readInt()
                    val b = data.readStrongBinder() ?: return true
                    caller()?.let { games[it] = b }
                    return true
                }
                TX_VERSION -> {
                    if (!token(data)) return false
                    reply?.writeInt(VERSION)
                    return true
                }
                TX_PULL -> {
                    if (!token(data) || getCallingUid() != Process.myUid()) return false
                    val e = fresh()
                    reply?.writeInt(VERSION)
                    reply?.writeString(e?.pkg)
                    reply?.writeString(e?.text)
                    reply?.writeLong(e?.let { SystemClock.elapsedRealtime() - it.at } ?: -1L)
                    return true
                }
            }
            return super.onTransact(code, data, reply, flags)
        }

        private fun token(data: Parcel): Boolean = runCatching { data.enforceInterface(DESCRIPTOR) }.isSuccess
    }

    private val games = java.util.concurrent.ConcurrentHashMap<String, IBinder>()

    /**
     * Asks the game [pkg] (Peanuts+ plus157 and later) to show (`true`) or put away (`false`) its own second screen, or
     * only says how it is (null): 1 shown, 0 away, -1 it has none to change now, -2 the game can't be asked (an older
     * build, another emulator). Blocking (the game answers from its main thread): never on the main thread.
     */
    fun secondScreen(pkg: String?, show: Boolean?): Int {
        val b = pkg?.let { games[it] } ?: return -2
        if (!b.isBinderAlive) { games.remove(pkg); return -2 }
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(DESCRIPTOR)
            data.writeInt(VERSION)
            data.writeInt(when (show) { null -> -1; true -> 1; false -> 0 })
            if (!b.transact(TX_SCREEN, data, reply, 0)) -2 else reply.readInt()
        } catch (t: Throwable) {
            -2
        } finally {
            data.recycle(); reply.recycle()
        }
    }

    // ---- `:monitor`: the newest push, pulled from Tandem's process ----

    @Volatile private var pulled: Entry? = null

    private object Puller : ServiceConnection {
        @Volatile private var binder: IBinder? = null
        private var bound = false
        private var isMain: Boolean? = null
        private var lastPull = 0L

        /** True in Tandem's own process, where pushes land directly. */
        fun local(ctx: Context): Boolean = isMain ?: (android.app.Application.getProcessName() == ctx.packageName).also { isMain = it }

        @Synchronized
        fun pull(ctx: Context): Entry? {
            val now = SystemClock.elapsedRealtime()
            // At most five times a second: the sampler's feed tick.
            if (now - lastPull < 150) return pulled?.takeIf { now - it.at in 0..FRESH_MS }
            lastPull = now
            val b = binder ?: run { connect(ctx); return null }
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            return try {
                data.writeInterfaceToken(DESCRIPTOR)
                if (!b.transact(TX_PULL, data, reply, 0)) return null
                reply.readInt()
                val pkg = reply.readString()
                val text = reply.readString()
                val age = reply.readLong()
                if (pkg == null || text == null || age < 0) null else Entry(pkg, text, now - age).also { pulled = it }
            } catch (t: Throwable) {
                binder = null
                null
            } finally {
                data.recycle(); reply.recycle()
            }
        }

        private fun connect(ctx: Context) {
            if (bound) return
            val a = ctx.applicationContext
            // No BIND_AUTO_CREATE: connected while the game's own binding keeps the service up, never starting it.
            bound = runCatching { a.bindService(Intent().setComponent(ComponentName(a, "io.github.zahakj.tandem.GameKeepAlive")), this, 0) }.getOrDefault(false)
        }

        override fun onServiceConnected(name: ComponentName?, service: IBinder?) { binder = service }
        override fun onServiceDisconnected(name: ComponentName?) { binder = null }
    }
}
