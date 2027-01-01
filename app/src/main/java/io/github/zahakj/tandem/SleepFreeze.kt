package io.github.zahakj.tandem

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import io.github.zahakj.tandem.data.HomeStore

/**
 * Games paused while the handheld sleeps. An emulator left open keeps its audio output running even with the screen
 * off (Azahar does), and Android stays awake while any app's audio is open: about 1.25 % an hour on the Thor
 * instead of a fraction of that. A minute after the screen goes off, the processes of the games still open are
 * stopped (SIGSTOP, as Android's own freezer does to cached apps), so their audio goes quiet and the device can
 * suspend; the screen coming on lets them carry on (SIGCONT) exactly where they were.
 *
 * Needs the handheld's own device access, or a Shizuku that runs as root (it can signal other apps' processes);
 * without either nothing happens.
 *
 * A game is only paused while something keeps Tandem's process there to hear the screen come on ([hold]): the
 * controller's Home button service where the player has it on, else [SleepPauseService] while a game is open. Android
 * may stop any other process, or keep the news of the screen from it, and the game would stay paused.
 *
 * And it goes on without Tandem too. The frozen process ids are kept in preferences, so a new process of Tandem lets go
 * what an earlier one left ([start]). Before that, the moment Tandem is gone, the helper's root part lets them go on
 * (access/Helper.kt), or with Shizuku the little guard that paused them ([GUARD]).
 */
object SleepFreeze {
    private const val TAG = "Tandem"
    private const val PREFS = "sleep_freeze"
    private const val KEY = "pids"
    private const val GAMES = "games"
    private const val AFTER_MS = 60_000L
    /** So long after a launch, seeing no game yet doesn't mean that it ended. */
    private const val STARTING_MS = 60_000L

    /**
     * Pauses the processes it is given and lets them go on once its input ends, which it does when Tandem lets go, is
     * killed, or Shizuku stops. In a shell of its own: Shizuku ends the outer one when Tandem is gone, not this.
     */
    internal const val GUARD = "exec 3<&0; ( trap '' TERM HUP INT; kill -STOP \"$@\"; echo on; read x <&3; kill -CONT \"$@\" ) & wait"

    private val main by lazy { Handler(Looper.getMainLooper()) }
    @Volatile private var app: Context? = null
    private var receiver: BroadcastReceiver? = null
    /** What keeps this process there. Main thread writes. */
    @Volatile private var holders: Set<Any> = emptySet()
    /** The guard over what is paused now, with Shizuku. */
    private var guard: Process? = null
    @Volatile private var launchedAt = -STARTING_MS

    private val freeze by lazy { Runnable { app?.let { ctx -> Thread({ freezeNow(ctx) }, "tandem-freeze").start() } } }

    /** With Tandem's process: lets go anything an earlier one left paused. */
    fun start(ctx: Context) {
        val c = ctx.applicationContext
        app = c
        thaw(c)
    }

    private fun thaw(ctx: Context) = Thread({ thawNow(ctx) }, "tandem-thaw").start()

    private fun awake(ctx: Context) = ctx.getSystemService(android.os.PowerManager::class.java)?.isInteractive != false

    /** [who] keeps Tandem's process there from now on: games are paused in sleep. Main thread. */
    fun hold(ctx: Context, who: Any) {
        val c = ctx.applicationContext
        app = c
        holders = holders + who
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                main.removeCallbacks(freeze)
                if (i.action == Intent.ACTION_SCREEN_OFF) main.postDelayed(freeze, AFTER_MS) else thaw(c)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (runCatching { c.registerReceiver(r, filter) }.isFailure) { holders = emptySet(); return }
        receiver = r
        // Started again in the middle of a sleep.
        if (!awake(c)) main.postDelayed(freeze, AFTER_MS)
    }

    /** [who] is gone. With the last of them nothing would let a game go on any more: it does so now. Main thread. */
    fun release(who: Any) {
        if (who !in holders) return
        holders = holders - who
        if (holders.isNotEmpty()) return
        main.removeCallbacks(freeze)
        val c = app ?: return
        receiver?.let { r -> runCatching { c.unregisterReceiver(r) } }
        receiver = null
        thaw(c)
    }

    /** Tandem starts a game in [pkg], and is still in front. Not on the main thread. */
    fun launched(ctx: Context, pkg: String) {
        launchedAt = SystemClock.elapsedRealtime()
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val was = p.getStringSet(GAMES, null).orEmpty()
        if (pkg !in was) p.edit().putStringSet(GAMES, was + pkg).apply()
        follow(ctx, setOf(pkg))
        GameSound.launched(ctx, pkg)
        io.github.zahakj.tandem.music.GameMix.started(ctx)
    }

    /** Every app Tandem has started a game in. */
    fun launchedIn(ctx: Context): Set<String> = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(GAMES, null).orEmpty()

    /** Tandem saw which games are open ([running]): [SleepPauseService] is there for as long as one is. Not on the main thread. */
    fun follow(ctx: Context, running: Set<String>) {
        when (keep(running.isNotEmpty(), SystemClock.elapsedRealtime() - launchedAt < STARTING_MS, SleepPauseService.on, wanted(running))) {
            true -> SleepPauseService.start(ctx)
            false -> SleepPauseService.stop()
            null -> Unit
        }
    }

    private fun wanted(running: Set<String>) = (running.isNotEmpty() || SleepPauseService.on) &&
        HomeStore.settings.freezeAsleep && ControllerHomeService.instance == null && Shell.root()

    /** Whether the service should be started (true), stopped (false) or left as it is (null). Plain, for tests. */
    fun keep(running: Boolean, starting: Boolean, on: Boolean, wanted: Boolean): Boolean? = when {
        !wanted -> if (on) false else null
        running -> if (on) null else true
        else -> if (on && !starting) false else null
    }

    /** The process ids of [pkg] and its sub-processes (`pkg:name`), from `ps -A -o PID,NAME`. Plain, for tests. */
    fun pidsOf(ps: String?, pkg: String): List<Int> = ps.orEmpty().lineSequence().mapNotNull { line ->
        val w = line.trim().split(Regex("\\s+"))
        val name = w.getOrNull(1) ?: return@mapNotNull null
        if (name == pkg || name.startsWith("$pkg:")) w[0].toIntOrNull() else null
    }.toList()

    /** Which of [pids] go on, from what `kill` [said]: the helper names them, a root shell says nothing at all. Plain, for tests. */
    fun wentOn(said: String?, pids: List<Int>): Set<Int> = when {
        said == null -> emptySet()
        said.isBlank() -> pids.toSet()
        else -> said.trim().split(' ').mapNotNull { it.toIntOrNull() }.toSet().intersect(pids.toSet())
    }

    /** Lets go on whatever is paused, before the way to do it is given up. Blocking. */
    fun letGo(ctx: Context) { SleepPauseService.stop(); thawNow(ctx) }

    /** Of [pids], those still there in [ps]; null when [ps] can't tell (without the first process it doesn't show all). Plain, for tests. */
    fun still(ps: String?, pids: List<Int>): List<Int>? {
        val there = ps.orEmpty().lineSequence().mapNotNull { it.trim().substringBefore(' ').toIntOrNull() }.toSet()
        return if (1 in there) pids.filter { it in there } else null
    }

    /** What has a game open in [snap]: the library's emulators, and whatever Tandem has started a game in (a new process has no library yet). */
    fun games(ctx: Context, snap: Processes.Snapshot): Set<String> =
        (RunningGames.emulatorPackages() + ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(GAMES, null).orEmpty())
            .filter { it != ctx.packageName && snap.playing(it) }.toSet()

    @Synchronized
    private fun freezeNow(ctx: Context) {
        if (holders.isEmpty() || awake(ctx)) return
        // Nothing can be paused any more: nothing to be there for either.
        if (!Shell.root()) { SleepPauseService.stop(); return }
        // A process started by Android alone has read nothing yet.
        HomeStore.init(ctx)
        if (!HomeStore.settings.freezeAsleep) return
        val snap = Processes.snapshot(maxAgeMs = 0) ?: return
        val games = games(ctx, snap)
        if (games.isEmpty()) { SleepPauseService.stop(); return }
        val ps = Shell.run("ps", "-A", "-o", "PID,NAME")
        val pids = games.flatMap { pidsOf(ps, it) }
        if (pids.isEmpty()) return
        save(ctx, (load(ctx) + pids).distinct())
        if (!pause(pids)) Log.w(TAG, "Asleep: couldn't pause ${games.joinToString()}")
        else Log.i(TAG, "Asleep: froze ${games.joinToString()} (${pids.size} processes)")
        // Woken, or left alone, just as they were paused.
        if (awake(ctx) || holders.isEmpty()) thawNow(ctx)
    }

    /** Pauses [pids] so that they go on should Tandem be gone. */
    private fun pause(pids: List<Int>): Boolean {
        val words = pids.map(Int::toString)
        if (io.github.zahakj.tandem.access.Access.rests()) return Shell.asRoot("kill", "-STOP", *words.toTypedArray()) != null
        val p = Shell.spawn(listOf("sh", "-c", GUARD, "guard") + words) ?: return false
        guard = p
        return runCatching { p.inputStream.bufferedReader().readLine() }.getOrNull() == "on"
    }

    private fun letGuardGo() {
        val p = guard ?: return
        guard = null
        runCatching { p.outputStream.close() }
        Shell.release(p)
    }

    /**
     * Lets them go on. They stay on the list until that is certain, or they are gone: whatever carries it out may have to
     * be started for it, and a game must never stay paused because that didn't work at once.
     */
    @Synchronized
    private fun thawNow(ctx: Context) {
        letGuardGo()
        for (wait in RETRY_MS) {
            val pids = load(ctx)
            if (pids.isEmpty()) return
            if (Shell.waitReady(5_000)) {
                val on = wentOn(Shell.asRoot("kill", "-CONT", *pids.map(Int::toString).toTypedArray()), pids)
                val rest = (pids - on).let { r -> if (r.isEmpty()) r else still(Shell.run("ps", "-A", "-o", "PID,NAME"), r) ?: r }
                save(ctx, rest)
                if (rest.isEmpty()) {
                    Log.i(TAG, "Awake: thawed ${pids.size} processes")
                    return
                }
            }
            Log.w(TAG, "Awake: ${load(ctx).size} processes are still frozen")
            Thread.sleep(wait)
        }
    }

    /** How long after each try the next comes; after the last, the screen's next coming on is one. */
    private val RETRY_MS = longArrayOf(500, 1_000, 2_000, 5_000, 10_000, 30_000)

    private fun save(ctx: Context, pids: List<Int>) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, pids.joinToString(",")).commit()
    }

    private fun load(ctx: Context): List<Int> =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
}
