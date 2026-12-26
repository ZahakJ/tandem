package io.github.zahakj.tandem

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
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
 * without either nothing happens. The frozen
 * process ids are kept in preferences, so a Tandem restart thaws anything a previous process left stopped.
 */
object SleepFreeze {
    private const val TAG = "Tandem"
    private const val PREFS = "sleep_freeze"
    private const val KEY = "pids"
    private const val AFTER_MS = 60_000L

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var app: Context? = null
    private var receiver: BroadcastReceiver? = null

    private val freeze by lazy { Runnable { app?.let { ctx -> Thread({ freezeNow(ctx) }, "tandem-freeze").start() } } }

    /** Starts watching the screen; thaws anything left frozen. Main thread. */
    fun start(ctx: Context) {
        if (receiver != null) return
        val appCtx = ctx.applicationContext
        app = appCtx
        Thread({ thawNow(appCtx) }, "tandem-thaw").start()
        receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    Intent.ACTION_SCREEN_OFF -> if (HomeStore.settings.freezeAsleep) main.postDelayed(freeze, AFTER_MS)
                    Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                        main.removeCallbacks(freeze)
                        Thread({ thawNow(appCtx) }, "tandem-thaw").start()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching { appCtx.registerReceiver(receiver, filter) }
    }

    fun stop() {
        main.removeCallbacks(freeze)
        // Nothing would let them go on any more.
        app?.let { ctx -> Thread({ thawNow(ctx) }, "tandem-thaw").start() }
        receiver?.let { r -> runCatching { app?.unregisterReceiver(r) } }
        receiver = null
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
    fun letGo(ctx: Context) = thawNow(ctx)

    /** Of [pids], those still there in [ps]; null when [ps] can't tell (without the first process it doesn't show all). Plain, for tests. */
    fun still(ps: String?, pids: List<Int>): List<Int>? {
        val there = ps.orEmpty().lineSequence().mapNotNull { it.trim().substringBefore(' ').toIntOrNull() }.toSet()
        return if (1 in there) pids.filter { it in there } else null
    }

    @Synchronized
    private fun freezeNow(ctx: Context) {
        if (!Shell.ready()) return
        val snap = Processes.snapshot(maxAgeMs = 0) ?: return
        val games = RunningGames.emulatorPackages().filter { it != ctx.packageName && snap.playing(it) }
        if (games.isEmpty()) return
        val ps = Shell.run("ps", "-A", "-o", "PID,NAME")
        val pids = games.flatMap { pidsOf(ps, it) }
        if (pids.isEmpty()) return
        save(ctx, (load(ctx) + pids).distinct())
        Shell.asRoot("kill", "-STOP", *pids.map(Int::toString).toTypedArray())
        Log.i(TAG, "Asleep: froze ${games.joinToString()} (${pids.size} processes)")
        // Woken just as they were paused.
        if (ctx.getSystemService(android.os.PowerManager::class.java)?.isInteractive == true) thawNow(ctx)
    }

    /**
     * Lets them go on. They stay on the list until that is certain, or they are gone: whatever carries it out may have to
     * be started for it, and a game must never stay paused because that didn't work at once.
     */
    @Synchronized
    private fun thawNow(ctx: Context) {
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
