package io.github.zahakj.tandem.access

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.util.Log
import io.github.zahakj.tandem.BuildConfig
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Tandem's helper: a small program of its own, from Tandem's installed APK, that does with the shell's rights what
 * Tandem asks (Rules.kt). The handheld's maker's service starts it (MakerService.kt) and is not used again.
 *
 *     libaccess.so <s|r> <user> <token>      (src/access/letgo.c: lets go of root, then)
 *     app_process / --nice-name=<app>.access io.github.zahakj.tandem.access.Go <s|r> <user> <token>
 *
 * Any app on such a handheld can start this same program, so it is worth nothing to anyone but Tandem:
 *  - It gives its binder to one place only: the provider of the installed app [BuildConfig.APPLICATION_ID], and only
 *    when its own code is that installed app's APK. Nothing is registered, written down or listened on.
 *  - Tandem takes it only with the token it made for this start, so a helper nobody asked for is told no, and ends.
 *  - Every call is checked again: from Tandem's uid, with Tandem still installed under it, signed as at the start.
 *  - What it does is Rules.kt's list, whoever asks.
 *
 * It runs with the shell's rights only (Rights.kt). The root part ([Wire.ROOT]) is the same program for the few things
 * that need more. Both end by themselves once nothing needs them ([Helper.REST_MS]); Tandem starts them again.
 */
object Go {
    @JvmStatic
    fun main(args: Array<String>) {
        try {
            Helper(args[0] == Wire.SHELL, args[1].toInt(), args[2]).run()
        } catch (t: Throwable) {
            Log.w(TAG, "Access helper couldn't start", t)
            // Some handhelds keep a helper's lines out of the log; nobody reads these unless it is started by hand.
            t.printStackTrace()
        }
        Runtime.getRuntime().halt(1)
    }

    const val TAG = "TandemAccess"
}

/** [Go], once it has only the rights it should have. */
internal class Helper(private val shell: Boolean, private val user: Int, private val token: String) {
    private val clock = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "clock").apply { isDaemon = true } }
    /** Tandem's processes that said they are there, and what each has running. */
    private val callers = HashMap<IBinder, MutableSet<Running>>()
    private var ending: ScheduledFuture<*>? = null
    /** Calls being answered, and whether it is over: from then on nothing is begun any more. Under the lock of [callers]. */
    private var answering = 0
    private var over = false
    /** What the root part has paused: never left so by its going. */
    private val paused = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    private lateinit var tandem: Tandem
    /** How loud the game in front is: never left so by the helper's going. Only the shell's helper has it. */
    private val level by lazy { GameLevel(GameLevel.Android { tandem.alone(it) }).also { it.news = ::levelNews } }
    private var levelTick: ScheduledFuture<*>? = null
    private val levelTold = java.util.concurrent.atomic.AtomicBoolean()
    /** Set with the first level asked for, so that looking whether one is held makes nothing. */
    @Volatile private var levels = false
    private val tidy = Tidy()
    /** Cleans up, behind everything else that runs: a game may. */
    private val cleaner = Executors.newSingleThreadScheduledExecutor { r ->
        Thread({ runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND) }; r.run() }, "tidy").apply { isDaemon = true }
    }

    fun run() {
        tandem = Tandem(Tandem.android(user), Tandem.sharing())
        if (!tandem.there) return end("Tandem isn't installed")
        if (System.getenv("CLASSPATH") != tandem.apk) return end("not the installed Tandem's code")
        Rules.own = tandem.apk
        Rules.user = user
        Rules.programs = tandem.programs
        val wrong = Rights.wrong(shell)
        if (wrong != null) {
            tell(Wire.FAILED, Wire.bundle { putString(Wire.X_TOKEN, token); putString(Wire.X_WHY, wrong) })
            return end("kept a right it shouldn't have ($wrong)")
        }
        val taken = tell(Wire.HERE, Wire.bundle { putString(Wire.X_TOKEN, token); putBinder(Wire.X_BINDER, binder) })
        if (!taken) return end("Tandem didn't ask for it")
        endOthers()
        worked()
        synchronized(callers) { if (callers.isEmpty()) endSoon(FIRST_MS) }
        Thread.currentThread().join()
    }

    private fun end(why: String) {
        Log.i(Go.TAG, "Access helper ends: $why")
        System.err.println("ends: $why")
        synchronized(callers) { over = true; callers.values.flatten() }.forEach { it.kill() }
        if (levels) runCatching { level.now() }
        if (paused.isNotEmpty()) runCatching { Signals({ tandem.ordinary(it) }).send(false, paused.toList()) }
        Runtime.getRuntime().halt(0)
    }

    /** Ends in [ms], unless somebody says hello, or work comes, before. Under the lock of [callers]. */
    private fun endSoon(ms: Long) {
        ending?.cancel(false)
        ending = clock.schedule({
            // Decided under the lock: a call either came before, and is answered, or finds it over and is made again.
            val gone = synchronized(callers) { if (callers.isNotEmpty() && busy()) return@schedule; over = true; callers.isEmpty() }
            end(if (gone) "Tandem is gone" else "nothing more to do")
        }, ms, TimeUnit.MILLISECONDS)
    }

    /** Something runs, is being answered or is paused. Under the lock of [callers]. */
    private fun busy() = answering > 0 || paused.isNotEmpty() || levels && level.holds || callers.values.any { it.isNotEmpty() }

    /** Ends after a while, now that nothing needs it. Under the lock of [callers]. */
    private fun rest() { if (callers.isNotEmpty()) { if (busy()) { ending?.cancel(false); ending = null } else endSoon(if (shell) REST_MS else ROOT_IDLE_MS) } }

    /** Answers a call, unless it is over: then the caller sees the helper go, as if it had been a moment later. */
    private fun <T> answer(f: () -> T): T {
        if (!synchronized(callers) { if (!over) answering++; !over }) while (true) Thread.sleep(1_000)
        try { return f() } finally { synchronized(callers) { answering--; rest() }; worked() }
    }

    /** Something was done, and left its garbage: cleaned up in a while (Tidy.kt). */
    private fun worked() { if (tidy.worked(SystemClock.elapsedRealtime())) cleaner.schedule(::clean, Tidy.QUIET_MS, TimeUnit.MILLISECONDS) }

    private fun clean() {
        tidy.due(SystemClock.elapsedRealtime())?.let { cleaner.schedule(::clean, it, TimeUnit.MILLISECONDS); return }
        val heap = Runtime.getRuntime()
        fun used() = heap.totalMemory() - heap.freeMemory()
        if (!tidy.worth(used())) return
        heap.gc()
        // Hands the emptied pages back to Android, the native ones too; without it they only stand ready for the next use.
        runCatching { Class.forName("dalvik.system.VMRuntime").run { getMethod("trimHeap").invoke(getMethod("getRuntime").invoke(null)) } }
        tidy.done(used())
    }

    /** One helper at a time: the ones a Tandem from before (killed, updated) left behind go now. */
    private fun endOthers() {
        val name = processName(BuildConfig.APPLICATION_ID, shell)
        val me = Os.getpid()
        for (p in File("/proc").listFiles().orEmpty()) {
            val pid = p.name.toIntOrNull()?.takeIf { it != me } ?: continue
            if (runCatching { File(p, "cmdline").readText().substringBefore('\u0000') == name && Os.stat(p.path).st_uid == Os.getuid() }.getOrDefault(false)) {
                // Stopped first, so that it starts nothing more; what it started would go on without it.
                runCatching { Os.kill(pid, OsConstants.SIGSTOP) }
                for (child in Family.under(pid) + pid) runCatching { Os.kill(child, OsConstants.SIGKILL) }
            }
        }
    }

    // ---- Handing itself to Tandem ----

    private fun tell(what: String, data: Bundle): Boolean = runCatching {
        val authority = BuildConfig.APPLICATION_ID + AccessProvider.AUTHORITY
        val manager = service("activity", "android.app.IActivityManager")
        val tag = Binder()
        val get = manager.javaClass.methods.first { it.name == "getContentProviderExternal" && it.parameterTypes.size == 4 }
        val holder = get.invoke(manager, authority, user, tag, "tandem") ?: return false
        try {
            val provider = holder.javaClass.getField("provider").apply { isAccessible = true }.get(holder) ?: return false
            val call = provider.javaClass.methods.filter { it.name == "call" }.maxBy { it.parameterTypes.size }
            val me = "com.android.shell".takeIf { shell }
            val args = if (Build.VERSION.SDK_INT >= 31) arrayOf(android.content.AttributionSource.Builder(Os.getuid()).setPackageName(me).build(), authority, what, null, data)
                else arrayOf(me, null, authority, what, null, data)
            (call.invoke(provider, *args) as? Bundle)?.getInt("ok") == 1
        } finally {
            runCatching {
                manager.javaClass.methods.first { it.name.startsWith("removeContentProviderExternal") && it.parameterTypes.size == (if (it.name.endsWith("AsUser")) 3 else 2) }
                    .let { m -> if (m.parameterTypes.size == 3) m.invoke(manager, authority, tag, user) else m.invoke(manager, authority, tag) }
            }
        }
    }.onFailure { Log.w(Go.TAG, "Access helper couldn't reach Tandem", it); it.printStackTrace() }.getOrDefault(false)

    // ---- Being asked ----

    private val binder = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            // Before anything else, whatever the call is.
            tandem.check(getCallingUid())
            if (code !in Wire.HELLO..Wire.LEVEL_OF) return false
            data.enforceInterface(Wire.HELPER)
            answer { asked(code, data, reply) }
            return true
        }

        private fun asked(code: Int, data: Parcel, reply: Parcel?) {
            when (code) {
                Wire.HELLO -> hello(data.readStrongBinder())
                Wire.START -> {
                    val by = data.readStrongBinder(); val cmd = data.createStringArrayList().orEmpty()
                    val ok = if (shell) Rules.shell(cmd) else Rules.root(cmd)
                    val run = if (!ok) null else if (shell) cmd else looked(cmd)
                    if (run == null) refuse(reply, cmd.firstOrNull()) else start(by, run, run == listOf("sh"), reply)
                }
                Wire.SCRIPT -> {
                    val by = data.readStrongBinder(); val name = data.readString().orEmpty(); val args = data.createStringArrayList().orEmpty()
                    if (shell || !Rules.script(name, args, { tandem.ordinary(it) })) refuse(reply, name)
                    else start(by, listOf("sh", "-c", script(name), name) + args, false, reply, longest(args))
                }
                Wire.CALL -> call(data, reply)
                Wire.WATCH -> watch(data.readString().orEmpty(), reply)
                Wire.LEVEL -> {
                    val by = data.readStrongBinder(); val game = data.readString().orEmpty(); val to = data.readFloat()
                    if (!shell || by == null) return refuse(reply, "level")
                    hello(by)
                    levels = true
                    val done = level.ask(by, game, to)
                    // Gone while it was done: nobody else would give it back.
                    if (synchronized(callers) { by !in callers }) level.gone(by)
                    if (level.holds) levelStart()
                    if (!done) refuse(reply, "level") else { reply?.writeNoException(); reply?.writeInt(Wire.OK) }
                }
                Wire.LEVEL_OF -> { val game = data.readString().orEmpty(); reply?.writeNoException(); reply?.writeFloat(if (levels) level.of(game) else 1f) }
                Wire.END -> { reply?.writeNoException(); clock.schedule({ end("turned off") }, 50, TimeUnit.MILLISECONDS) }
            }
        }
    }

    private fun refuse(reply: Parcel?, what: String?) {
        // The words themselves may be a player's own (a network's name): only what it was goes in the log.
        Log.w(Go.TAG, "Access helper refused: ${what?.take(40)}")
        reply?.writeNoException(); reply?.writeInt(Wire.NO)
    }

    private fun hello(by: IBinder?) {
        by ?: return
        synchronized(callers) {
            if (by !in callers) {
                try { by.linkToDeath({ gone(by) }, 0) } catch (e: android.os.RemoteException) { return }
                callers[by] = HashSet()
            }
            ending?.cancel(false); ending = null
        }
    }

    private fun gone(by: IBinder) {
        val left = synchronized(callers) { callers.remove(by).also { if (callers.isEmpty()) endSoon(if (shell) GONE_MS else 0) } }
        left?.forEach { it.kill() }
        if (levels) level.gone(by)
    }

    /** Looks after the game's level every second, for as long as it has one. */
    @Synchronized private fun levelStart() {
        if (levelTick != null) return
        levelTick = clock.scheduleWithFixedDelay({ runCatching { level.look(second = true) }; worked(); levelStop() }, 1, 1, TimeUnit.SECONDS)
    }

    @Synchronized private fun levelStop() {
        if (level.holds) return
        levelTick?.cancel(false); levelTick = null
        synchronized(callers) { rest() }
    }

    /** Many at once are one look. */
    private fun levelNews() { if (levelTold.compareAndSet(false, true)) clock.execute { levelTold.set(false); runCatching { level.look(second = false) } } }

    /**
     * Starts the watch over [game], which leaves this program at once: it is none of those that end with it, so the
     * helper can rest meanwhile. Only Tandem holds the pipe's other end, and the watch ends when that is closed.
     */
    private fun watch(game: String, reply: Parcel?) {
        if (!shell || !Rules.watched(game)) return refuse(reply, "watch")
        val pipe = ParcelFileDescriptor.createPipe()
        try {
            val left = try {
                ProcessBuilder("${Rules.programs}/libwatch.so", game).directory(File("/")).apply {
                    environment().remove("CLASSPATH")
                    redirectInput(File("/dev/null")); redirectError(File("/dev/null")); redirectOutput(File("/proc/self/fd/${pipe[1].fd}"))
                }.start()
            } catch (e: java.io.IOException) { return refuse(reply, "watch (${e.message})") } finally { pipe[1].close() }
            if (!left.waitFor(2, TimeUnit.SECONDS) || left.exitValue() != 0) { left.destroyForcibly(); return refuse(reply, "watch, which didn't start") }
            reply?.writeNoException(); reply?.writeInt(Wire.OK); reply?.let { pipe[0].writeToParcel(it, 0) }
        } finally { pipe[0].close() }
    }

    private fun start(by: IBinder?, cmd: List<String>, gate: Boolean, reply: Parcel?, longest: Long = ROOT_LONGEST_MS) {
        by ?: return refuse(reply, "no caller")
        reply ?: return
        hello(by)
        val run = try { Running(cmd, gate) } catch (e: java.io.IOException) { return refuse(reply, "${cmd[0]} (${e.message})") }
        val known = synchronized(callers) { callers[by]?.add(run) == true }
        if (!known) { run.kill(); run.letGo(); return refuse(reply, "a caller that is gone") }
        // Root is never left with something that doesn't end.
        val late = if (shell) null else clock.schedule({ Log.w(Go.TAG, "Access helper ended a step that took too long: ${cmd[0]}"); run.kill() }, longest, TimeUnit.MILLISECONDS)
        Thread({
            run.process.waitFor()
            late?.cancel(false)
            synchronized(callers) { callers[by]?.remove(run); rest() }
        }, "wait").apply { isDaemon = true; start() }
        reply.writeNoException(); reply.writeInt(Wire.OK)
        reply.writeStrongBinder(run)
        for (end in run.theirs) end.writeToParcel(reply, 0)
        run.letGo()
    }

    /**
     * What root starts for [cmd], once this program has looked at whom it is about; null when it mustn't, or can't tell.
     * `kill` it does itself, between two looks at each process, and only says how many there were.
     */
    private fun looked(cmd: List<String>): List<String>? = when (cmd[0]) {
        "ls" -> cmd.takeIf { Rules.listed(cmd[1], { tandem.ordinary(it) }) }
        "kill" -> {
            val pause = cmd[1] == "-STOP"; val pids = cmd.drop(2).map { it.toInt() }
            // Kept before, and until they do go on again: this part stays while a game is paused, and lets it go on if it must end.
            if (pause) paused += pids
            val sent = Signals({ tandem.ordinary(it) }).send(pause, pids)
            if (pause) { if ((sent ?: 0) == 0) paused -= pids.toSet(); sent?.let { listOf("echo", "$it") } }
            else {
                // Only those that are seen to go on, or to have ended, are forgotten. A number that is another process's by
                // now was sent nothing, and isn't paused: that one is forgotten too.
                val on = pids.filter { Signals.goesOn(it) }
                paused -= on.toSet()
                listOf("echo", on.joinToString(" ").ifEmpty { "none" })
            }
        }
        else -> cmd
    }

    /** One of Tandem's scripts, out of the installed APK this program runs from. */
    private fun script(name: String): String =
        Go::class.java.classLoader!!.getResourceAsStream("assets/$name")!!.use { it.readBytes().decodeToString() }

    private fun call(data: Parcel, reply: Parcel?) {
        val name = data.readString().orEmpty(); val code = data.readInt(); val flags = data.readInt()
        val (face, allowed) = Rules.calls[name] ?: throw SecurityException("not a service Tandem uses")
        // Their numbers differ from one Android to the next: this one's own say which they are.
        val stub = Class.forName("$face\$Stub")
        val numbers = allowed.mapNotNull { runCatching { stub.getDeclaredField("TRANSACTION_$it").apply { isAccessible = true }.getInt(null) }.getOrNull() }
        if (!shell || code !in numbers) throw SecurityException("not a call Tandem makes")
        val to = raw(name) ?: throw IllegalStateException("no $name")
        val pass = Parcel.obtain()
        val id = Binder.clearCallingIdentity()
        try {
            pass.appendFrom(data, data.dataPosition(), data.dataAvail())
            to.transact(code, pass, reply, flags)
        } finally { Binder.restoreCallingIdentity(id); pass.recycle() }
    }

    /** One program it started, with Tandem's ends of its pipes ([theirs]) until they are handed over. */
    private inner class Running(cmd: List<String>, gate: Boolean) : Binder() {
        private val input = ParcelFileDescriptor.createPipe()
        private val output = ParcelFileDescriptor.createPipe()
        private val errors = ParcelFileDescriptor.createPipe()
        val theirs = listOf(input[1], output[0], errors[0])
        val process: Process

        init {
            fun end(p: ParcelFileDescriptor) = File("/proc/self/fd/${p.fd}")
            try {
                process = ProcessBuilder(cmd).directory(File("/")).apply {
                    environment().remove("CLASSPATH")
                    if (!gate) redirectInput(end(input[0]))
                    redirectOutput(end(output[1])); redirectError(end(errors[1]))
                }.start()
            } catch (t: Throwable) { letGo(); input[0].close(); throw t } finally { output[1].close(); errors[1].close() }
            if (gate) gate() else input[0].close()
        }

        /** The one shell that stays open is told only what Rules.line knows; anything else, and it is closed. */
        private fun gate() {
            Thread({
                runCatching {
                    ParcelFileDescriptor.AutoCloseInputStream(input[0]).bufferedReader().use { from ->
                        process.outputStream.use { to ->
                            while (true) {
                                val l = from.readLine() ?: break
                                if (!Rules.line(l)) { Log.w(Go.TAG, "Access helper closed a shell: ${l.take(24)}"); kill(); break }
                                to.write((l + "\n").toByteArray()); to.flush()
                            }
                        }
                    }
                }
            }, "gate").apply { isDaemon = true; start() }
        }

        fun letGo() = theirs.forEach { runCatching { it.close() } }

        /** Ends it and everything it started: a script's own programs would go on without it. */
        fun kill() {
            for (p in Family.of(process)) runCatching { Os.kill(p, OsConstants.SIGKILL) }
            process.destroyForcibly()
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            tandem.check(getCallingUid())
            if (code != Wire.WAIT && code != Wire.KILL) return false
            data.enforceInterface(Wire.PROCESS)
            if (code == Wire.KILL) kill() else {
                val ended = process.waitFor(data.readLong().coerceIn(0, 2_000), TimeUnit.MILLISECONDS)
                reply?.writeNoException(); reply?.writeInt(if (ended) 1 else 0); reply?.writeInt(if (ended) process.exitValue() else 0)
            }
            return true
        }
    }

    companion object {
        /** Tandem has this long to say hello, and to come back once its last process is gone. */
        private const val FIRST_MS = 15_000L
        private const val GONE_MS = 20_000L
        /** Without a call, a program running or a game paused for so long, it ends: its memory is worth more than half a second. */
        const val REST_MS = 30_000L
        private const val ROOT_IDLE_MS = 20_000L
        /** Longer than any step of a small save takes. */
        const val ROOT_LONGEST_MS = 180_000L

        /**
         * How long a script with [args] may take: a save is copied and read back several times, so longer the more there
         * is in the first two folders it names, at 4 MB a second for all of it, and never more than half an hour.
         */
        fun longest(args: List<String>): Long {
            var bytes = 0L; var seen = 0
            for (a in args.filter { it.startsWith("/") }.take(2)) runCatching {
                for (f in File(a).walkTopDown().onEnter { !java.nio.file.Files.isSymbolicLink(it.toPath()) }) { if (++seen > 100_000) break; if (f.isFile) bytes += f.length() }
            }
            return (ROOT_LONGEST_MS + bytes / 4_000).coerceAtMost(30 * 60_000L)
        }

        fun processName(app: String, shell: Boolean) = "$app.access" + if (shell) "" else ".root"

        fun raw(name: String): IBinder? =
            Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, name) as IBinder?

        fun service(name: String, face: String): Any =
            Class.forName("$face\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, raw(name))!!
    }
}

/** An installed app, as Android's package service says. */
internal class Installed(val uid: Int, val apk: String?, val programs: String?, val signed: String?, val system: Boolean = false)

/** Tandem as it was installed when the helper started, and the check every call goes through. */
internal class Tandem(private val look: (String) -> Installed?, private val under: (Int) -> List<String>? = { null }) {
    private val was = look(NAME)?.takeIf { it.apk != null && it.signed != null }
    val there get() = was != null
    val uid get() = was!!.uid
    val apk get() = was!!.apk!!
    val programs get() = was!!.programs.orEmpty()

    /**
     * Throws unless [caller] is Tandem, still installed under that number and signed by the same key: once an app is
     * removed, its number can go to another.
     */
    fun check(caller: Int) {
        val now = if (was != null && caller == was.uid) look(NAME) else null
        if (now == null || now.uid != was!!.uid || now.signed != was.signed) throw SecurityException("only for Tandem")
    }

    /** [pkg] is an app somebody installed: not Android's or the maker's own, not Tandem. No when it can't be told. */
    fun ordinary(pkg: String): Boolean = pkg != NAME && look(pkg)?.let { isApp(it.uid) && it.uid != uid && !it.system } == true

    /** The number of [pkg], an [ordinary] app that shares it with nobody; null for any other. */
    fun alone(pkg: String): Int? = if (!ordinary(pkg)) null else look(pkg)?.uid?.takeIf { it / PER_USER == uid / PER_USER && under(it) == listOf(pkg) }

    /** Everything that runs as [number] is an [ordinary] app of this player's. */
    fun ordinary(number: Int): Boolean = isApp(number) && number / PER_USER == uid / PER_USER && number != uid &&
        under(number)?.let { all -> all.isNotEmpty() && all.all { ordinary(it) } } == true

    companion object {
        private const val NAME = BuildConfig.APPLICATION_ID
        private const val PER_USER = 100_000

        /** The number of an ordinary app, for any of the handheld's users. */
        fun isApp(uid: Int) = uid % PER_USER in 10_000..19_999

        /** Asks Android itself, as this program: it has no Context to ask with. */
        fun android(user: Int): (String) -> Installed? {
            val packages = Helper.service("package", "android.content.pm.IPackageManager")
            val get = packages.javaClass.methods.first { it.name == "getPackageInfo" && it.parameterTypes.size == 3 }
            val flags = PackageManager.GET_SIGNING_CERTIFICATES
            return { pkg ->
                val id = Binder.clearCallingIdentity()
                try {
                    (get.invoke(packages, pkg, if (get.parameterTypes[1] == Long::class.javaPrimitiveType) flags.toLong() else flags, user) as PackageInfo?)?.let { p ->
                        p.applicationInfo?.let { Installed(it.uid, it.sourceDir, it.nativeLibraryDir, signature(p), it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0) }
                    }
                } finally { Binder.restoreCallingIdentity(id) }
            }
        }

        /** The apps that share a number, as Android's package service says. */
        fun sharing(): (Int) -> List<String>? {
            val packages = Helper.service("package", "android.content.pm.IPackageManager")
            val get = packages.javaClass.methods.first { it.name == "getPackagesForUid" }
            return { uid ->
                val id = Binder.clearCallingIdentity()
                try { (get.invoke(packages, uid) as? Array<*>)?.filterIsInstance<String>() } finally { Binder.restoreCallingIdentity(id) }
            }
        }

        private fun signature(p: PackageInfo): String? = p.signingInfo?.apkContentsSigners?.takeIf { it.isNotEmpty() }
            ?.map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }?.sorted()?.joinToString()
    }
}

/**
 * Pausing games and letting them go on, for the root part. A process has only a number, which another gets once it ended:
 * whose it is and when it started are read before, and when it started once more after; had the number changed hands in
 * between, the pause is taken back at once. When one can't be read, none is touched; one that isn't an app's is left out.
 */
internal class Signals(
    private val ordinary: (Int) -> Boolean,
    /** Whose [pid] is and when it started; null when it ended. Throws when that can't be told. */
    private val look: (Int) -> Pair<Int, String>? = ::seen,
    private val signal: (Int, Int) -> Unit = { pid, what -> Os.kill(pid, what) },
) {
    /** How many got it; null, and nobody did, when none of [pids] is an app's this is for, or one can't be told. */
    fun send(pause: Boolean, pids: List<Int>): Int? {
        val there = try { look(1); pids.mapNotNull { p -> look(p)?.let { p to it } } } catch (e: Exception) { return null }.filter { ordinary(it.second.first) }
        if (there.isEmpty()) return null
        return there.count { (pid, was) ->
            runCatching {
                if (look(pid) != was) return@runCatching false
                signal(pid, if (pause) STOP else CONT)
                // Ended since is fine; somebody else's now, or not to be told, is not.
                val same = runCatching { look(pid).let { it == null || it == was } }.getOrDefault(false)
                if (pause && !same) signal(pid, CONT)
                same
            }.getOrDefault(false)
        }
    }

    companion object {
        const val STOP = 19
        const val CONT = 18

        /** Whether [pid] runs or has ended: a paused one says T. No when that can't be told. */
        fun goesOn(pid: Int, proc: File = File("/proc")): Boolean {
            repeat(5) {
                val stat = runCatching { File(proc, "$pid/stat").readText() }.getOrNull()
                if (stat == null) { if (!File(proc, "$pid").exists() && File(proc, "1").exists()) return true }
                else if (stat.substringAfterLast(')').trim().firstOrNull()?.let { it != 'T' } == true) return true
                Thread.sleep(10)
            }
            return false
        }

        private fun seen(pid: Int): Pair<Int, String>? {
            // Android can hide others' processes: when even the first can't be seen, "not there" says nothing.
            fun hidden() = runCatching { Os.stat("/proc/1") }.isFailure
            val uid = try { Os.stat("/proc/$pid").st_uid } catch (e: android.system.ErrnoException) {
                if (e.errno == OsConstants.ENOENT && pid != 1 && !hidden()) return null else throw e
            }
            // "pid (name) state parent …": when it started is the 20th after the name, which may hold anything.
            val stat = try { File("/proc/$pid/stat").readText() } catch (e: java.io.IOException) { if (File("/proc/$pid").exists() || hidden()) throw e else return null }
            return uid to stat.substringAfterLast(')').trim().split(' ')[19]
        }
    }
}

/** A program's children and theirs, from /proc. */
internal object Family {
    /** The programs [p] started, still running. Android's Process says its number only in words. */
    fun of(p: Process): List<Int> = Regex("""pid=(\d+)""").find(p.toString())?.let { under(it.groupValues[1].toInt()) }.orEmpty()

    fun under(pid: Int, all: Map<Int, Int> = parents()): List<Int> {
        val out = ArrayList<Int>(); val next = ArrayDeque(listOf(pid))
        while (next.isNotEmpty()) { val p = next.removeFirst(); for ((child, parent) in all) if (parent == p && child !in out && child != pid) { out += child; next += child } }
        return out
    }

    /** Each process and its parent. */
    private fun parents(): Map<Int, Int> = File("/proc").list().orEmpty().mapNotNull { it.toIntOrNull() }.mapNotNull { p ->
        // "pid (name) state parent …": the name may hold anything, so what follows its last bracket counts.
        runCatching { File("/proc/$p/stat").readText().substringAfterLast(')').trim().split(' ')[1].toInt() }.getOrNull()?.let { p to it }
    }.toMap()
}
