package io.github.zahakj.tandem.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import io.github.zahakj.tandem.GameCompanion
import io.github.zahakj.tandem.InGameMenu
import io.github.zahakj.tandem.LaunchDisplay
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.monitor.MonitorLink
import java.io.File

/**
 * The menu over a running game (InGameMenu.kt), tried over the made-up game: `--es do menu --es what ...`
 * - `game --es kind plain|focus|stays`: starts it. "focus" stands still while its window hasn't the focus, "stays" once it
 *   was paused, until A, as some emulators do. `--ez below true`: on the bottom screen, with Tandem still up on the top one.
 *   `--ez companion true`: with its companion below, as when a game is started.
 * - `one`, `two`: this handheld as if it had one screen, or as it is.
 * - `access`: the rows as with device access (a picture then fails, but the menu goes away for it as always).
 * - `press`: the Monitor's button on one screen; `own`: the menu's own button with two.
 * - `lang --es tag ar`: Tandem in that language.
 * - `set`: that game gets a made-up set of achievements.
 * - `mark --es words "Chapter 5"`: how far the player says they are in it; without words, no mark; `--ez put false` only says the one there is.
 * The game runs in a process of its own and is asked through [GameReceiver], `--es what ...`:
 * - `tone`, `quiet`, `load --ei ms 9`: the game's sound, and work in every frame and beside it; `smooth`: how its frames and sound went.
 * - `end`: the game closes as one does whose player chose Quit: its window goes, then its process.
 * - `state`: what the game went through since `game`, and the keys that reached it.
 */
internal object InGameMenuTrial {
    private var kind = "plain"
    private var hasFocus = true
    private var inFront = true
    private var stuck = false
    private var gone = 0f
    private var last = 0L
    private var pressedAt = 0L
    private val story = java.util.concurrent.ConcurrentLinkedQueue<String>()

    private val stands: Boolean get() = stuck || kind == "focus" && !hasFocus || kind != "plain" && !inFront

    /** Seconds played, as the game itself counts them: it doesn't go on while it stands. */
    fun played(): Float {
        val now = SystemClock.uptimeMillis()
        if (last != 0L) { frames++; val gap = now - last; if (gap > longest) longest = gap; if (gap > LATE_MS) late++ }
        // Under load each frame takes most of its time to make, as a heavy game's does.
        if (load > 0) { val until = SystemClock.elapsedRealtimeNanos() + load * 1_000_000L; while (SystemClock.elapsedRealtimeNanos() < until) Unit }
        if (last != 0L && !stands) gone += (now - last) / 1000f
        last = now
        return gone
    }

    private const val LATE_MS = 25L
    /** Milliseconds of work in each frame, and as many threads at work beside it as the handheld has cores less two. */
    @Volatile private var load = 0
    private var frames = 0
    private var late = 0
    private var longest = 0L
    @Volatile private var sound: android.media.AudioTrack? = null

    /** The game's sound: a steady soft tone. A hole in it is an underrun, which Android counts. */
    private fun tone() {
        if (sound != null) return
        val rate = 48_000
        val size = android.media.AudioTrack.getMinBufferSize(rate, android.media.AudioFormat.CHANNEL_OUT_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT)
        val t = android.media.AudioTrack.Builder()
            .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_GAME).build())
            .setAudioFormat(android.media.AudioFormat.Builder().setSampleRate(rate).setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT).setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(size).build()
        sound = t
        kotlin.concurrent.thread(isDaemon = true, name = "made-up-tone") {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO)
            val b = ShortArray(480); var n = 0L
            t.play()
            while (sound === t) { for (i in b.indices) b[i] = (kotlin.math.sin(2 * Math.PI * 220 * n++ / rate) * 900).toInt().toShort(); t.write(b, 0, b.size) }
            t.release()
        }
    }

    private fun burden(ms: Int) {
        val was = load; load = ms
        if (ms > 0 && was == 0) repeat((Runtime.getRuntime().availableProcessors() - 2).coerceAtLeast(1)) {
            kotlin.concurrent.thread(isDaemon = true, name = "made-up-load") { var x = 1.0; while (load > 0) x = kotlin.math.sqrt(x + 2.0) }
        }
    }

    private var window = java.lang.ref.WeakReference<Activity>(null)

    fun game(a: Activity) { window = java.lang.ref.WeakReference(a); kind = a.intent.getStringExtra("kind") ?: "plain"; stuck = false; last = 0L; pushX = 0f; pushY = 0f; walkX = 0f; walkY = 0f; stepAt = 0L; gone = 0f; story.clear() }

    /** A made-up set of forty for [key], twelve earned, kept as after a look: nobody is asked for it. */
    private fun achievements(ctx: Context, key: String) {
        io.github.zahakj.tandem.data.HomeStore.updateRa { it.copy(user = "someone", key = "made-up", enabled = true, matches = mapOf(key to 77)) }
        val said = listOf("First Parcel" to "Deliver a parcel before the harbour bell rings", "Ring Runner" to "Fly through every ring of the third moon without a stop", "Light Load" to "Reach the lighthouse with nothing on board")
        val each = (1..40).joinToString(",") { n ->
            val (t, d) = said[n % said.size]
            """"$n":{"ID":$n,"Title":"$t $n","Description":"$d","Points":${5 * (1 + n % 3)},"BadgeName":"0","DisplayOrder":$n,"NumAwarded":${900 - n * 20},"NumAwardedHardcore":10${if (n % 10 < 3) ",\"DateEarned\":\"2026-05-01 10:00:00\"" else ""}}"""
        }
        File(ctx.filesDir, "ra").apply { mkdirs() }.resolve("progress-77.json").writeText("""{"ID":77,"Title":"Made up","NumAchievements":40,"NumDistinctPlayers":1000,"Achievements":{$each}}""")
        io.github.zahakj.tandem.RetroAchievements.init(ctx)
    }

    /** The game's picture got another size: a menu must never do that to it. */
    fun size(w: Int, h: Int) = tell("size ${w}x$h")

    private fun tell(what: String) { story += "$what +${SystemClock.uptimeMillis() - pressedAt}" }
    fun focus(has: Boolean) { hasFocus = has; tell(if (has) "focus" else "nofocus") }
    fun front(on: Boolean) { inFront = on; if (!on && kind == "stays") stuck = true; tell(if (on) "resumed" else "paused") }
    /** The game's figure walks as its stick last said, as in a real game: a push that carries over is seen. */
    @Volatile private var pushX = 0f
    @Volatile private var pushY = 0f
    var walkX = 0f; private set
    var walkY = 0f; private set
    private var stepAt = 0L
    fun walk() {
        val now = SystemClock.uptimeMillis(); val s = if (stepAt == 0L) 0f else (now - stepAt) / 1000f; stepAt = now
        walkX = (walkX + pushX * s * 0.2f).coerceIn(-0.4f, 0.4f); walkY = (walkY + pushY * s * 0.2f).coerceIn(-0.4f, 0.4f)
    }

    fun stick(e: android.view.MotionEvent) {
        val off = e.actionMasked == android.view.MotionEvent.ACTION_CANCEL
        pushX = if (off) 0f else e.getAxisValue(android.view.MotionEvent.AXIS_X); pushY = if (off) 0f else e.getAxisValue(android.view.MotionEvent.AXIS_Y)
        // Whatever else moved with it, and whose it was.
        val more = listOf("z" to android.view.MotionEvent.AXIS_Z, "rz" to android.view.MotionEvent.AXIS_RZ, "lt" to android.view.MotionEvent.AXIS_LTRIGGER, "rt" to android.view.MotionEvent.AXIS_RTRIGGER, "gas" to android.view.MotionEvent.AXIS_GAS, "brake" to android.view.MotionEvent.AXIS_BRAKE)
            .joinToString(" ") { (n, a) -> "$n %.1f".format(java.util.Locale.ROOT, e.getAxisValue(a)) }
        tell("pad ${e.deviceId} ${e.device?.isExternal} $more")
        tell((if (off) "cancelled " else "") + "stick %.1f %.1f".format(java.util.Locale.ROOT, e.getAxisValue(android.view.MotionEvent.AXIS_X), e.getAxisValue(android.view.MotionEvent.AXIS_Y)))
    }
    fun key(e: KeyEvent) { if (e.keyCode == KeyEvent.KEYCODE_BUTTON_A) stuck = false; tell("key ${e.keyCode} ${if (e.action == 0) "down" else "up"}") }

    /** What the game itself is asked, in its own process ([GameReceiver]). */
    fun play(ctx: Context, i: Intent): String = when (i.getStringExtra("what").orEmpty()) {
        "load" -> { burden(i.getIntExtra("ms", 0)); "ok" }
        "tone" -> { tone(); "ok" }
        "quiet" -> { sound = null; "ok" }
        "end" -> {
            (window.get() ?: error("no game")).finishAndRemoveTask()
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 300)
            "ending"
        }
        // The game's own frames and its sound since the last time this was asked.
        "smooth" -> "$frames frames, longest $longest ms, $late over $LATE_MS ms, sound holes ${sound?.underrunCount}, volume ${ctx.getSystemService(android.media.AudioManager::class.java).getStreamVolume(android.media.AudioManager.STREAM_MUSIC)}"
            .also { frames = 0; late = 0; longest = 0L }
        "state" -> "game $kind ${if (stands) "stands" else "goes on"} at ${"%.1f".format(java.util.Locale.ROOT, gone)} s, figure at ${"%.3f %.3f".format(java.util.Locale.ROOT, walkX, walkY)}; ${story.joinToString("; ")}".also { story.clear() }
        else -> error("what?")
    }

    fun act(ctx: Context, i: Intent): String = when (val what = i.getStringExtra("what").orEmpty()) {
        "game" -> {
            val g = Libraries.games.first { it.platform.id == (i.getStringExtra("system") ?: "snes") }
            ctx.getSharedPreferences("session", Context.MODE_PRIVATE).edit().putString("key", g.key).putString("title", g.title).putString("system", g.platform.id).putLong("start", WallClock.now() - 42 * 60_000L).commit()
            val below = if (i.getBooleanExtra("below", false)) LaunchDisplay.secondary(ctx) ?: error("one screen") else null
            if (below != null) { GameCompanion.show(ctx, g, ctx.packageName, bottom = true); io.github.zahakj.tandem.MainActivity.live?.get()?.hideBottomScreen(game = true) }
            if (i.getBooleanExtra("companion", false)) {
                io.github.zahakj.tandem.GameResume.madeUp = Intent(ctx, MadeUpGame::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                io.github.zahakj.tandem.data.Store.update(g.key) { it.copy(companion = GameCompanion.TANDEM) }
                GameCompanion.show(ctx, g, ctx.packageName, bottom = false)
            }
            ctx.startActivity(Intent(ctx, MadeUpGame::class.java).putExtra("kind", i.getStringExtra("kind")).putExtra("bars", i.getBooleanExtra("bars", false)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                // Named each time: without it Android takes the screen used last, the companion's, and the game lay under it.
                android.app.ActivityOptions.makeBasic().setLaunchDisplayId(below?.displayId ?: android.view.Display.DEFAULT_DISPLAY).toBundle())
            "ok ${g.title}"
        }
        "set" -> { achievements(ctx, Libraries.games.first { it.platform.id == "snes" }.key); "ok" }
        "mark" -> {
            val key = Libraries.games.first { it.platform.id == "snes" }.key
            if (i.getBooleanExtra("put", true)) io.github.zahakj.tandem.data.OwnStore.mark(key, i.getStringExtra("words")?.let { io.github.zahakj.tandem.data.OwnMark(it) })
            "mark ${io.github.zahakj.tandem.data.OwnStore.data.marks[key]?.words}"
        }
        "one", "two" -> {
            LaunchDisplay.plainOne = what == "one"
            // The menu isn't offered on a Thor, which always has two: there it is a handheld of no maker's.
            io.github.zahakj.tandem.monitor.MonitorDevice.javaClass.getDeclaredField("known").apply { isAccessible = true }
                .set(null, if (what == "one") io.github.zahakj.tandem.monitor.DeviceKind.entries.last() else null)
            MonitorLink.settings = MonitorLink.settings.copy(oneOpens = i.getStringExtra("opens") ?: "menu")
            "ok"
        }
        "lang" -> { io.github.zahakj.tandem.Lang.choose(i.getStringExtra("tag") ?: "en"); "ok" }
        "access" -> { InGameMenu.asWithAccess = true; "ok" }
        "beside" -> { MonitorLink.settings = MonitorLink.settings.copy(menu = true, menuKey = KeyEvent.KEYCODE_BUTTON_THUMBL); "ok" }
        "press" -> { pressedAt = SystemClock.uptimeMillis(); val took = GameCompanion.panelPress(ctx); "$took in ${SystemClock.uptimeMillis() - pressedAt} ms" }
        "own" -> { pressedAt = SystemClock.uptimeMillis(); InGameMenu.pressOwn(ctx); "in ${SystemClock.uptimeMillis() - pressedAt} ms" }
        "state" -> "menu ${InGameMenu.shown}"
        "files" -> listOf("ROMs/screenshots", "ROMs/clips").joinToString { d -> "$d: ${File(android.os.Environment.getExternalStorageDirectory(), d).list()?.size}" }
        else -> error("what?")
    }
}

/** The made-up game's own ear, in its process: only adb's shell may ask. */
class GameReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) { resultData = runCatching { InGameMenuTrial.play(ctx.applicationContext, i) }.getOrElse { "failed: ${it.message}" } }
}
