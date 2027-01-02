package io.github.zahakj.tandem.monitor

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.LaunchDisplay
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.access.Handheld
import io.github.zahakj.tandem.ui.SystemControls
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import rikka.shizuku.Shizuku

/**
 * The brightness of one or two screens, for everything in Tandem that sets it (the Monitor's Controls, the quick panel,
 * the companion). Levels are 0..[MOST], as SystemControls has them. Three calls: [of] says which levels to show, [step]
 * gives the level a press goes to, [put] sets it.
 *
 * A level a person sets never goes under [LOWEST]. The Thor's lower backlight at 0 is off, not dim: a black screen with
 * the slider on it. Only the cover of a screen that is turned off writes 0 (DeviceLink.setBottomBrightness).
 *
 * Together, both screens get the level that is set, whatever they had; the one shown is the top screen's. The quick panel
 * and the side panel always do that, with one slider; only the Monitor's Controls can set each on its own.
 *
 * Each screen has a thread of its own: a bottom screen that is slow, or never answers, holds up neither the top one nor the
 * slider under the finger.
 */
object Brightness {
    const val MOST = SystemControls.BRIGHT_STEPS
    /** The lowest level a person can set, 5 %. */
    const val LOWEST = 1
    /** The least of its backlight the lower screen keeps: about 4 nits on the Thor, whose panels' darkest is 2. */
    const val LEAST_LIT = 0.0055f
    /** What a press can change it by, in percent. */
    val STEPS = listOf(5, 10)

    enum class Of { Top, Bottom, Both }

    /** The levels there are to set: only one where the lower screen has none ([lower] null) or both go together. */
    fun of(together: Boolean, lower: Int?): List<Of> = when {
        lower == null -> listOf(Of.Top)
        together -> listOf(Of.Both)
        else -> listOf(Of.Top, Of.Bottom)
    }

    fun hold(level: Int): Int = level.coerceIn(LOWEST, MOST)
    fun hold(level: Float): Float = level.coerceIn(LOWEST.toFloat(), MOST.toFloat())

    /** The level a press goes to from [now], up or down ([way]): the next whole [percent], stopping at the ends. */
    fun step(now: Int, way: Int, percent: Int): Int = step(now.toFloat(), way, percent)
    fun step(now: Float, way: Int, percent: Int): Int {
        val n = (percent * MOST / 100).coerceAtLeast(1)
        return hold(if (way > 0) (floor(now / n).toInt() + 1) * n else -(floor(-now / n).toInt() + 1) * n)
    }

    /** [level] as it is written, in percent. */
    fun percent(level: Float): Int = (level * 100 / MOST).roundToInt()

    /** [level] as the lower screen's backlight, of [most]: never off. */
    fun lit(level: Float, most: Int): Int {
        val l = hold(level) / MOST
        return max((l * l * most).roundToInt(), (LEAST_LIT * most).toInt()).coerceIn(1, most)
    }

    /**
     * The lower screen's own light: reads its level (null: none), and sets it (false: it refused; null: nobody is there to
     * ask). The last word of [write]: another level follows at once.
     */
    internal class Lower(val read: (Context) -> Float?, val write: (Context, Float, Boolean) -> Boolean?)

    internal val Real = Lower(
        { if (Shell.ready()) DeviceLink.bottomLight(it) else null },
        { c, l, quick -> if (Shell.ready()) DeviceLink.setBottomLight(c, l, quick) else null },
    )
    @Volatile internal var device = Real

    /** The lower screen's level as last read; null where it has none that can be read, and while it is turned off. */
    var lower by mutableStateOf<Float?>(null)
        private set

    /**
     * The lower screen refused the last level it was given. Who shows its slider decides what to do with it, and never while
     * it is being used (Hub.kt). Taken back when it takes one, and when device access comes back.
     */
    @Volatile var stuck = false
        private set
    private var refusedAt = 0L
    internal fun forget() { stuck = false; lower = null }

    /** There is a lower screen, and it is on. Cheap. */
    fun lowerThere(ctx: Context): Boolean = !off(ctx) && LaunchDisplay.secondary(ctx) != null
    private fun off(ctx: Context) = Settings.System.getInt(ctx.contentResolver, AynKeys.SCREENS, 0) == 1

    /** Blocking. Reads [lower], never between a write and what is noted of it. */
    @Synchronized fun readLower(ctx: Context): Float? = (if (off(ctx)) null else device.read(ctx)).also { lower = it }

    /** Runs what it is given each time device access comes to be there; replaced by tests. */
    internal var whenAccess: (() -> Unit) -> Unit = { f ->
        Handheld.whenUp(f)
        Shizuku.addBinderReceivedListenerSticky { f() }
    }

    /**
     * Once, as Tandem starts: [lower] is known before the Monitor first opens, so the Monitor has its slider from the
     * start. Device access comes a moment after Tandem does, or much later, and is told of: nothing waits for it.
     */
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        runCatching { whenAccess { stuck = false; look(app) } }.onFailure { Log.w(MonitorPrefs.TAG, "Brightness doesn't hear of device access", it) }
    }

    private fun worker(name: String) = Executors.newSingleThreadExecutor { r -> Thread(r, name).apply { isDaemon = true } }
    private val workers = mapOf(Of.Top to worker("tandem-brightness"), Of.Bottom to worker("tandem-brightness-lower"))
    private val asked = workers.mapValues { AtomicInteger() }

    /** Reads [lower] in the background, after what is still being set. */
    fun look(ctx: Context) {
        val app = ctx.applicationContext
        workers.getValue(Of.Bottom).execute { runCatching { readLower(app) } }
    }

    /** What was asked of [put] and what of it is done, counted: levels read while they differ, or before they moved, are old. */
    private val puts = AtomicInteger()
    private val ended = AtomicInteger()

    /** A mark to take before levels are read; [fresh] says afterwards whether they still count. */
    internal fun mark(): Int = puts.get().let { if (ended.get() == it) it else -1 }
    internal fun fresh(mark: Int): Boolean = mark == puts.get()

    /**
     * Sets [of] to [level] in the background; of many (a held button, a finger on the slider) only the newest, each screen as
     * fast as it can. [done] once, on any thread, when the last of them has it: with false when the lower screen refused.
     */
    fun put(ctx: Context, of: Of, level: Float, done: (Boolean) -> Unit = {}) {
        val app = ctx.applicationContext
        val to = hold(level)
        puts.incrementAndGet()
        val screens = if (of == Of.Both) listOf(Of.Top, Of.Bottom) else listOf(of)
        val left = AtomicInteger(screens.size)
        val took = AtomicBoolean(true)
        for (s in screens) {
            val newest = asked.getValue(s)
            val mine = newest.incrementAndGet()
            workers.getValue(s).execute {
                if (mine == newest.get()) runCatching {
                    if (s == Of.Top) SystemControls.setBrightnessLevel(app, to)
                    else if (!setLower(app, to, alone = of == Of.Bottom) { mine != newest.get() }) took.set(false)
                }.onFailure { Log.w(MonitorPrefs.TAG, "Brightness couldn't be set", it) }
                if (left.decrementAndGet() == 0) { ended.incrementAndGet(); done(took.get()) }
            }
        }
    }
    fun put(ctx: Context, of: Of, level: Int, done: (Boolean) -> Unit = {}) = put(ctx, of, level.toFloat(), done)

    /** Waits until all that was asked so far is done, [ms] at most; false when it isn't. For tests. */
    internal fun settled(ms: Long): Boolean = runCatching { workers.values.map { it.submit {} }.forEach { it.get(ms, TimeUnit.MILLISECONDS) } }.isSuccess

    /**
     * Blocking. False when the lower screen refused. A level meant for both ([alone] false) doesn't ask again for a while
     * once it did: the top one has its level, and that is all there is to say.
     */
    @Synchronized private fun setLower(ctx: Context, level: Float, alone: Boolean, more: () -> Boolean): Boolean {
        // Turned off, it stays dark: its cover puts back the level it had.
        if (off(ctx)) return true
        if (stuck && !alone && SystemClock.elapsedRealtime() - refusedAt < AGAIN_MS) return true
        // None there, or none that can be read: then there is nothing to set either.
        if (lower == null && readLower(ctx) == null) return true
        val quick = more()
        val took = device.write(ctx, level, quick) ?: return true
        if (took) { stuck = false; lower = level } else { stuck = true; refusedAt = SystemClock.elapsedRealtime() }
        return took
    }

    internal const val AGAIN_MS = 30_000L
}
