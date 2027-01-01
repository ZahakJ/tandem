package io.github.zahakj.tandem.monitor

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.access.Handheld
import io.github.zahakj.tandem.ui.SystemControls
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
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
 * Together, both screens get the level that is set, whatever they had; the one shown is the top screen's.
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

    /** The level a press goes to from [now], up or down ([way]): the next whole [percent], stopping at the ends. */
    fun step(now: Int, way: Int, percent: Int): Int {
        val n = (percent * MOST / 100).coerceAtLeast(1)
        return hold(if (way > 0) (Math.floorDiv(now, n) + 1) * n else -(Math.floorDiv(-now, n) + 1) * n)
    }

    /** [level] as the lower screen's backlight, of [most]: never off. */
    fun lit(level: Int, most: Int): Int {
        val l = hold(level) / MOST.toFloat()
        return max((l * l * most).roundToInt(), (LEAST_LIT * most).toInt()).coerceIn(1, most)
    }

    /** The lower screen's own light: reads its level (null: none), and sets it (false: it couldn't be). */
    internal class Lower(val read: (Context) -> Int?, val write: (Context, Int) -> Boolean)

    internal val Real = Lower({ if (Shell.ready()) DeviceLink.bottomBrightness(it) else null }, { c, l -> DeviceLink.setBottomBrightness(c, l, lit = true) })
    @Volatile internal var device = Real

    /** The lower screen's level as last read; null where it has none that can be set, and while it is turned off. */
    var lower by mutableStateOf<Int?>(null)
        private set

    /**
     * Writes the lower screen refused in a row. After two it has no slider, for one that does nothing helps nobody; a
     * while later it is tried again, as device access may have come back.
     */
    private var refused = 0
    private var refusedAt = 0L
    internal fun forget() { refused = 0 }

    /** Blocking. Reads [lower], never between a write and what is noted of it. */
    @Synchronized fun readLower(ctx: Context): Int? {
        if (refused >= 2 && SystemClock.elapsedRealtime() - refusedAt >= AGAIN_MS) refused = 0
        val off = Settings.System.getInt(ctx.contentResolver, AynKeys.SCREENS, 0) == 1
        return (if (off || refused >= 2) null else device.read(ctx)).also { lower = it }
    }

    /** Runs what it is given each time device access comes to be there; replaced by tests. */
    internal var whenAccess: (() -> Unit) -> Unit = { f ->
        Handheld.whenUp(f)
        Shizuku.addBinderReceivedListenerSticky { f() }
    }

    /**
     * Once, as Tandem starts: [lower] is known before the quick panel first opens, so its second slider is there from the
     * start. Device access comes a moment after Tandem does, or much later, and is told of: nothing waits for it.
     */
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        runCatching { whenAccess { look(app) } }.onFailure { Log.w(MonitorPrefs.TAG, "Brightness doesn't hear of device access", it) }
    }

    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "tandem-brightness").apply { isDaemon = true } }
    private val asked = Of.entries.associateWith { AtomicInteger() }

    /** Reads [lower] in the background, after what is still being set. */
    fun look(ctx: Context) {
        val app = ctx.applicationContext
        worker.execute { runCatching { readLower(app) } }
    }

    /** What was asked of [put] and what of it is done, counted: levels read while they differ, or before they moved, are old. */
    private val puts = AtomicInteger()
    private val ended = AtomicInteger()

    /** A mark to take before levels are read; [fresh] says afterwards whether they still count. */
    internal fun mark(): Int = puts.get().let { if (ended.get() == it) it else -1 }
    internal fun fresh(mark: Int): Boolean = mark == puts.get()

    /**
     * Sets [of] to [level] in the background, in turn; of a held button's many only the newest. [done] on that thread,
     * with false when the lower screen refused.
     */
    fun put(ctx: Context, of: Of, level: Int, done: (Boolean) -> Unit = {}) {
        val app = ctx.applicationContext
        puts.incrementAndGet()
        val mine = asked.getValue(of).incrementAndGet()
        worker.execute {
            val took = mine != asked.getValue(of).get() || runCatching { set(app, of, hold(level)) }.getOrDefault(false)
            ended.incrementAndGet()
            done(took)
        }
    }

    /** Blocking. False when the lower screen was to have it and refused. */
    internal fun set(ctx: Context, of: Of, level: Int): Boolean {
        if (of != Of.Bottom) SystemControls.setBrightnessLevel(ctx, level)
        return of == Of.Top || setLower(ctx, level)
    }

    @Synchronized private fun setLower(ctx: Context, level: Int): Boolean {
        // Turned off, it stays dark: its cover puts back the level it had.
        if (readLower(ctx) == null) return true
        return device.write(ctx, level).also { took ->
            if (took) { refused = 0; lower = level } else { refused++; refusedAt = SystemClock.elapsedRealtime() }
        }
    }

    internal const val AGAIN_MS = 30_000L
}
