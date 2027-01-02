package io.github.zahakj.tandem.monitor

import android.content.Context
import android.os.Build
import android.os.IBinder
import android.os.Parcel
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import io.github.zahakj.tandem.AynDevice
import io.github.zahakj.tandem.GameResume
import io.github.zahakj.tandem.LaunchDisplay
import io.github.zahakj.tandem.MemoryMap
import io.github.zahakj.tandem.MemoryProbe
import io.github.zahakj.tandem.ProcState
import io.github.zahakj.tandem.RunningTasks
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.ShellCalls
import io.github.zahakj.tandem.ShellTool
import io.github.zahakj.tandem.ui.SystemControls
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * The panel's switches on the device (DeviceControls.kt has the plan). Everything here blocks: the monitor calls it on
 * its own worker thread, and only when the panel opens or a switch is pressed. Nothing polls.
 */
object DeviceLink {
    private fun int(ctx: Context, key: String): Int? =
        try { Settings.System.getInt(ctx.contentResolver, key) } catch (t: Throwable) { null }

    private fun string(ctx: Context, key: String): String? =
        runCatching { Settings.System.getString(ctx.contentResolver, key) }.getOrNull()

    /** The switches as they stand: one read of the settings, and one shell line for the LED when Shizuku answers. */
    fun read(ctx: Context): DeviceState {
        val shell = Shell.ready()
        val ayn = AynDevice(ctx)
        val perf = int(ctx, AynKeys.PERF)
        val prefs = MonitorPrefs.load(ctx)
        val led = if (perf == null) null
            else (if (shell) Shell.run("getprop", AynKeys.LED_SHOWN)?.trim()?.let { if (it.isEmpty()) null else it == "true" || it == "1" } else null)
                ?: DevicePlan.ledOn(string(ctx, AynKeys.LED))
        return DeviceState(
            perf = perf,
            fan = int(ctx, AynKeys.FAN),
            hz = ayn.hz(),
            rates = ayn.supportedHz(),
            focus = perf?.let { int(ctx, AynKeys.FOCUS) ?: 0 },
            style = perf?.let { int(ctx, AynKeys.STYLE) },
            bypass = perf?.let { (int(ctx, AynKeys.BYPASS) ?: 0) != 0 },
            vibrate = (int(ctx, AynKeys.VIBRATE) ?: 1) != 0,
            led = led,
            landscape = perf?.let { (int(ctx, AynKeys.LANDSCAPE) ?: 0) != 0 },
            screens = perf?.let { int(ctx, AynKeys.SCREENS) ?: 0 },
            wifi = SystemControls.wifiOn(ctx),
            bluetooth = SystemControls.bluetoothOn(ctx),
            brightness = SystemControls.brightnessLevel(ctx),
            volume = SystemControls.volume(ctx),
            maxVolume = SystemControls.maxVolume(ctx),
            canWrite = shell,
            bottomBrightness = Brightness.readLower(ctx)?.roundToInt(),
            lowerStuck = Brightness.stuck,
            lowerThere = Brightness.lowerThere(ctx),
            canBright = SystemControls.canSetBrightness(ctx),
            brightTogether = prefs.brightTogether,
            brightStep = prefs.brightStep,
            bottomVolume = perf?.let { int(ctx, AynKeys.BOTTOM_VOLUME) ?: 7 },
        )
    }

    /** The bottom screen: a presentation display, else any that isn't the main one. */
    private fun bottomDisplay(ctx: Context): Int? {
        return LaunchDisplay.secondary(ctx)?.displayId
    }

    /*
     * The bottom screen's light has two ways, and a handheld may have only one that works:
     *
     * - its backlight itself, a file of the kernel's. Everybody can read it, but on the Thor and the Retroid Pocket Duo only
     *   Android and root write it: this is the way of a Shizuku that runs as root;
     * - Android's display service, which sets one screen's brightness and keeps it. Android hides those two calls from apps
     *   (reflection finds neither), so they are made by their numbers, which a program of the shell's reads out (ShellTool).
     *
     * Up to Android 13 the file goes first, from 14 on the service. Where the first one refuses, the other is tried, and
     * what took a level is kept for as long as Tandem runs.
     */
    private enum class Light { File, Service }
    @Volatile private var took: Light? = null
    private val order: List<Light> get() = took?.let(::listOf) ?: if (Build.VERSION.SDK_INT >= 34) listOf(Light.Service, Light.File) else listOf(Light.File, Light.Service)

    /** The bottom screen's brightness, 0..BRIGHT_STEPS, as fine as it is kept; null where it can't be read. */
    fun bottomLight(ctx: Context): Float? {
        val id = bottomDisplay(ctx) ?: return null
        for (l in order) when (l) {
            Light.File -> panelBacklight()?.let { (raw, max) -> if (raw > 0) lastRaw = raw; return fine(raw, max) }
            Light.Service -> service(id, null)?.let { return levelOfShare(it, darkest(ctx)) }
        }
        Log.w(MonitorPrefs.TAG, "Bottom screen brightness: no way to read it")
        return null
    }

    fun bottomBrightness(ctx: Context): Int? = bottomLight(ctx)?.roundToInt()

    /**
     * Sets the bottom screen's [level], never off ([Brightness.lit]); false when it couldn't be. [quick]: another level
     * follows at once (a finger on the slider), so nothing is read back after a way that worked before.
     */
    fun setBottomLight(ctx: Context, level: Float, quick: Boolean = false): Boolean {
        val id = bottomDisplay(ctx) ?: return false
        val known = took
        for (l in order + Light.entries.filter { it !in order }) {
            val ok = when (l) {
                Light.File -> setBacklight(quick && known == l) { max -> Brightness.lit(level, max) }
                Light.Service -> {
                    val to = shareOf(level, darkest(ctx))
                    // Asked for what it believes the panel has, Android does nothing, and the file may have been written since.
                    if (known != l) service(id, if (to > 0.5f) to - 0.01f else to + 0.01f)
                    service(id, to) != null
                }
            }
            if (ok) { if (took != l) Log.i(MonitorPrefs.TAG, "Bottom screen brightness: set through $l"); took = l; return true }
        }
        return false
    }

    /**
     * The hold's cover (MiddleButton.kt): [level] 0 is really dark, and the level last read is put back exactly, for a level
     * is coarser than the backlight. Only on the backlight itself: what Android is told it keeps, and a screen must not stay
     * dark when Tandem ends under a cover. The cover is black either way.
     */
    fun coverBottom(level: Int): Boolean = order.first() == Light.File && setBacklight(false) { max ->
        val l = level.coerceIn(0, SystemControls.BRIGHT_STEPS) / SystemControls.BRIGHT_STEPS.toFloat()
        if (level <= 0) 0 else lastRaw?.takeIf { levelOf(it, max) == level } ?: (l * l * max).roundToInt().coerceIn(1, max)
    }

    private fun setBacklight(quick: Boolean, want: (Int) -> Int): Boolean {
        val max = most ?: panelBacklight()?.second ?: return false
        val raw = want(max)
        // Read back: a refused write says nothing by itself, for the shell runs all the same. Two lines, for device access
        // knows each by its whole text (Rules.shell).
        shell("echo $raw > $BOTTOM_BACKLIGHT/brightness")
        if (quick) return true
        val stands = panelBacklight()?.first
        // A panel may round what it is given: the same level will do, but never lit for dark or dark for lit.
        return (stands != null && (stands == 0) == (raw == 0) && levelOf(stands, max) == levelOf(raw, max))
            .also { if (!it) Log.w(MonitorPrefs.TAG, "Bottom screen's backlight not taken: asked $raw, stands at $stands") }
    }

    /** Runs a line for the backlight, says the numbers of Android's calls, and reaches its display service; replaced by tests. */
    internal var shell: (String) -> String? = { Shell.run("sh", "-c", it) }
    internal var numbers: () -> String? = { ShellCalls.lightNumbers() }
    internal var display: () -> IBinder? = { io.github.zahakj.tandem.access.Access.service("display") }

    /** Everything learned of this handheld's bottom screen, forgotten: for tests. */
    internal fun forget() { took = null; lastRaw = null; most = null; calls = null; askedAt = null }

    /** The bottom panel's backlight as last read (not 0), and its maximum. */
    @Volatile private var lastRaw: Int? = null
    @Volatile private var most: Int? = null

    /** The bottom panel's backlight and its maximum, through the shell; null without one. */
    private fun panelBacklight(): Pair<Int, Int>? {
        val out = shell("cat $BOTTOM_BACKLIGHT/brightness $BOTTOM_BACKLIGHT/max_brightness") ?: return null
        val n = out.lines().mapNotNull { it.trim().toIntOrNull() }
        return if (n.size == 2 && n[1] > 0) (n[0] to n[1]).also { most = n[1] } else null
    }

    /** The numbers of getBrightness and setBrightness here. Asked once; when nobody could say, again after a while. */
    private fun calls(): Map<String, Int>? {
        calls?.let { return it }
        val now = SystemClock.elapsedRealtime()
        if (askedAt?.let { now - it < AGAIN_MS } == true) return null
        askedAt = now
        val said = numbers().orEmpty()
        val found = ShellTool.LIGHT_CALLS.mapNotNull { n -> Regex("\\b$n=([0-9]{1,5})\\b").find(said)?.let { n to it.groupValues[1].toInt() } }.toMap()
        if (found.size < 2) { Log.w(MonitorPrefs.TAG, "Android's own screen brightness isn't to be had: ${said.trim().takeLast(120)}"); return null }
        return found.also { calls = it }
    }
    @Volatile private var calls: Map<String, Int>? = null
    @Volatile private var askedAt: Long? = null

    /** Android's own brightness of screen [id], 0..1, or [to] once that is set; null, with the reason in the log, when it refuses. */
    private fun service(id: Int, to: Float?): Float? {
        val code = (calls() ?: return null).getValue(if (to == null) "getBrightness" else "setBrightness")
        val data = Parcel.obtain(); val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken("android.hardware.display.IDisplayManager")
            data.writeInt(id)
            to?.let(data::writeFloat)
            if (display()?.transact(code, data, reply, 0) != true) return null
            reply.readException()
            // Not a number where a screen has no brightness.
            (to ?: reply.readFloat()).takeIf { it in 0f..1f }
        } catch (t: Exception) {
            Log.w(MonitorPrefs.TAG, "Android refused the bottom screen's brightness", t)
            null
        } finally { data.recycle(); reply.recycle() }
    }

    /**
     * [level] as the share of its light the bottom screen gets through Android: the share the top screen has at that level.
     * On the Thor both panels have one table, so that is the same number. On the Retroid Pocket Duo the top one's own
     * table starts at [darkest] of its light and the bottom one's at none, so it is given that start too. How light the
     * bottom panel is at a share isn't told there.
     */
    internal fun shareOf(level: Float, darkest: Float): Float {
        val l = Brightness.hold(level) / SystemControls.BRIGHT_STEPS
        return (darkest + (1 - darkest) * l * l).coerceAtLeast(Brightness.LEAST_LIT)
    }
    internal fun levelOfShare(share: Float, darkest: Float): Float =
        if (share <= Brightness.LEAST_LIT) Brightness.LOWEST.toFloat()
        else whole(sqrt(((share - darkest) / (1 - darkest)).coerceIn(0f, 1f)) * SystemControls.BRIGHT_STEPS)
    private fun darkest(ctx: Context): Float = if (MonitorDevice.maker(ctx) == Maker.Retroid) RETROID_DARKEST else 0f
    internal const val RETROID_DARKEST = 0.0354f

    private fun fine(raw: Int, max: Int): Float {
        val l = sqrt((raw.toFloat() / max).coerceIn(0f, 1f)) * SystemControls.BRIGHT_STEPS
        // What a whole level was rounded to is that level.
        return if (raw > 0 && l.roundToInt() > 0 && Brightness.lit(l.roundToInt().toFloat(), max) == raw) l.roundToInt().toFloat() else l
    }
    private fun whole(l: Float) = if (abs(l - l.roundToInt()) < 0.01f) l.roundToInt().toFloat() else l

    /** A backlight value as the slider's level (the same square-root curve as Android's). */
    internal fun levelOf(raw: Int, max: Int): Int =
        (sqrt((raw.toFloat() / max).coerceIn(0f, 1f)) * SystemControls.BRIGHT_STEPS).roundToInt()

    private const val AGAIN_MS = 30_000L
    /** The bottom panel of both handhelds (panel0 is the top one). */
    private const val BOTTOM_BACKLIGHT = "/sys/class/backlight/panel1-backlight"

    /** Writes [puts] in one trip through Shizuku. True when it ran. */
    fun put(puts: List<Put>): Boolean {
        if (puts.isEmpty()) return true
        return Shell.run("sh", "-c", DevicePlan.script(puts)) != null
    }

    /** The performance mode [to], with the fan moved when [fan] isn't offered there (as AYN's panel does). */
    fun setPerf(to: Int, fan: Int?) {
        put(listOfNotNull(AynKeys.PERF to to.toString(), DevicePlan.fanFor(to, fan)?.let { AynKeys.FAN to it.toString() }))
    }

    fun setFan(to: Int) = put(listOf(AynKeys.FAN to to.toString()))

    fun setHz(ctx: Context, to: Int) = AynDevice(ctx).setHz(to)

    fun setFocus(to: Int) = put(listOf(AynKeys.FOCUS to to.toString()))

    fun setStyle(to: Int) = put(DevicePlan.styleWrites(to))

    fun setFlag(key: String, on: Boolean) = put(listOf(key to if (on) "1" else "0"))

    /** The ambient LED, the way AYN's panel switches it: a broadcast its LED service hears. */
    fun setLed(on: Boolean) {
        Shell.run("am", "broadcast", "-a", AynKeys.LED_ACTION, "-f", "0x01000000", "--ez", "isShow", on.toString())
    }

    /** The screens: [to] 0 both, 1 top only, 2 bottom only, keeping and putting back the focus lock as AYN does. */
    fun setScreens(ctx: Context, to: Int): Boolean {
        val from = int(ctx, AynKeys.SCREENS) ?: 0
        val s = MonitorPrefs.load(ctx)
        val saved = s.savedFocus?.let { DevicePlan.SavedFocus(it, s.savedFocusKeys ?: 0) }
        // The screen staying on has the keys already: no lock is written, so AYN sends no Shift (DevicePlan.screens).
        val keysThere = from == 0 && to != 0 && io.github.zahakj.tandem.FocusGuard.parse(Shell.run("sh", "-c", io.github.zahakj.tandem.FocusGuard.COMMAND))?.top
            ?.let { if (to == 1) it == android.view.Display.DEFAULT_DISPLAY else it != android.view.Display.DEFAULT_DISPLAY } == true
        val (puts, keep) = DevicePlan.screens(from, to, int(ctx, AynKeys.FOCUS) ?: 0, int(ctx, AynKeys.FOCUS_KEYS) ?: 0, saved, keysThere)
        if (!put(puts)) return false
        MonitorPrefs.save(ctx, MonitorPrefs.load(ctx).copy(savedFocus = keep?.focus, savedFocusKeys = keep?.keys))
        Log.i(MonitorPrefs.TAG, "Screens: $from → $to" + if (puts.size == 1) " (focus lock left)" else "")
        return true
    }

    /** What Clean memory did: how many apps it closed and the memory free after. */
    data class Cleaned(val closed: Int, val free: String?)

    /**
     * Closes the apps in the background, as AYN's Clean memory does, by Tandem's rules: never the app in front, a
     * running one (music, a download), a game or emulator, the keyboard, the Home app or Android's own.
     */
    fun clean(ctx: Context): Cleaned {
        val look = MemoryProbe.look(ctx)
        if (!look.privileged) return Cleaned(0, null)
        val players = runCatching { ctx.assets.open("platforms.json").bufferedReader().use { it.readText() } }.getOrNull()?.let(KnownPlayers::packages).orEmpty()
        val close = MemoryMap.bulkClose(look.apps, players, ctx.packageName, MemoryProbe.inputs(ctx), MemoryProbe.home(ctx))
        val done = close.count { MemoryProbe.close(it.pkg) }
        val free = MemoryProbe.meminfo()?.available?.let { io.github.zahakj.tandem.Tx.size(it) }
        return Cleaned(done, free)
    }

    /** An app with a window open, for the Apps page: its task (to bring it back), and whether it is in front. */
    data class App(val pkg: String, val label: String, val task: Int, val display: Int, val front: Boolean, val game: Boolean)

    /** The apps with a window open now, the one in front first. Empty without Shizuku. */
    fun apps(ctx: Context): List<App> {
        val look = MemoryProbe.look(ctx)
        val tasks = look.tasks ?: return emptyList()
        val home = MemoryProbe.home(ctx)
        val state = look.apps.associate { it.pkg to it.state }
        val skip = setOf(ctx.packageName, home, "com.android.systemui", AynPanel.PACKAGE, "com.odin.gameassistant", "com.android.launcher3")
        val pm = ctx.packageManager
        return tasks.mapNotNull { (pkg, list) ->
            if (pkg in skip) return@mapNotNull null
            val a = list.firstOrNull { !it.finishing && it.task >= 0 } ?: return@mapNotNull null
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg.substringAfterLast('.'))
            App(pkg, label, a.task, a.display, state[pkg] == ProcState.Front, RunningTasks.inGame(tasks, pkg))
        }.sortedWith(compareByDescending<App> { it.front }.thenByDescending { it.game }.thenBy { it.label.lowercase() })
    }

    /** Brings [app]'s window back to the front of its screen. */
    fun switchTo(ctx: Context, app: App): Boolean = GameResume.bringBack(ctx, GameResume.Target(app.task, app.display))

    /** Force-stops [app] (Android's own Force stop). */
    fun close(app: App): Boolean = MemoryProbe.close(app.pkg)
}
