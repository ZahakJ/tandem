package io.github.zahakj.tandem.monitor

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs

/*
 * The handheld's own numbers (pure, tested in SysMathTest): one `grep -H '' <files…>` through Tandem's shell reads every
 * sysfs and proc file of a sample in one process ([Batch]), and these turn its lines into CPU load, clocks, the GPU,
 * temperatures, power, memory and pressure. Everything unread stays null: nothing is ever guessed.
 */

/** `grep -H '' a b c` output: each file's lines, by path. A file that couldn't be read is simply absent. */
object Batch {
    fun parse(text: String?): Map<String, List<String>> {
        if (text.isNullOrEmpty()) return emptyMap()
        val out = LinkedHashMap<String, MutableList<String>>()
        for (line in text.lineSequence()) {
            // Paths never hold a colon; the content may.
            val c = line.indexOf(':')
            if (c <= 0 || line[0] != '/') continue
            out.getOrPut(line.substring(0, c)) { ArrayList(1) } += line.substring(c + 1)
        }
        return out
    }

    fun first(m: Map<String, List<String>>, path: String): String? = m[path]?.firstOrNull()?.trim()
    fun long(m: Map<String, List<String>>, path: String): Long? = first(m, path)?.toLongOrNull()
}

/** One core's CPU time from /proc/stat, in ticks: busy and all. */
data class CoreTicks(val busy: Long, val total: Long)

object Cpu {
    /** `cpuN …` lines of /proc/stat (the all-cores "cpu" line left out), by core. */
    fun parseStat(lines: List<String>?): Map<Int, CoreTicks> {
        lines ?: return emptyMap()
        val out = HashMap<Int, CoreTicks>()
        for (l in lines) {
            if (!l.startsWith("cpu") || l.length < 4 || !l[3].isDigit()) continue
            val parts = l.trim().split(Regex("\\s+"))
            val id = parts[0].removePrefix("cpu").toIntOrNull() ?: continue
            val v = parts.drop(1).mapNotNull { it.toLongOrNull() }
            if (v.size < 4) continue
            // user nice system idle iowait irq softirq steal (guest time is already in user)
            val idle = v[3] + (v.getOrNull(4) ?: 0)
            val total = v.take(8).sum()
            out[id] = CoreTicks(total - idle, total)
        }
        return out
    }

    /** Each core's load (0..1) between two reads; a core missing from either (offline) is left out. */
    fun load(before: Map<Int, CoreTicks>, after: Map<Int, CoreTicks>): Map<Int, Float> {
        val out = HashMap<Int, Float>()
        for ((id, a) in after) {
            val b = before[id] ?: continue
            val dt = a.total - b.total
            if (dt <= 0) continue
            out[id] = ((a.busy - b.busy).toFloat() / dt).coerceIn(0f, 1f)
        }
        return out
    }
}

/** One core now: its load, clock and the highest clock it may run at now and ever (kHz). */
data class CoreNow(val id: Int, val load: Float, val khz: Long?, val capKhz: Long?, val maxKhz: Long?) {
    /** Held below its top clock (by a power mode or the heat). */
    val capped: Boolean get() = capKhz != null && maxKhz != null && maxKhz > 0 && capKhz < maxKhz * 0.97
}

/**
 * The Thor's fan: a PWM line (`/sys/class/gpio5_pwm2`, found on the device; no hwmon or cooling device names it),
 * whose duty over its period is how hard the fan runs, as AYN's panel shows it.
 */
object Fan {
    const val DIR = "/sys/class/gpio5_pwm2"

    /** duty / period as a whole percent, or null when either can't be read or makes no sense. */
    fun percent(duty: String?, period: String?): Int? {
        val d = duty?.trim()?.toLongOrNull() ?: return null
        val p = period?.trim()?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        if (d < 0) return null
        return ((d * 100 + p / 2) / p).toInt().coerceIn(0, 100)
    }
}

object Gpu {
    /** kgsl's gpu_busy_percentage, "79 %": 79. */
    fun busy(text: String?): Int? = text?.trim()?.removeSuffix("%")?.trim()?.toIntOrNull()?.takeIf { it in 0..100 }

    /** A clock in Hz (gpuclk, devfreq/cur_freq) as MHz; some kernels already give MHz. */
    fun mhz(text: String?): Int? {
        val v = text?.trim()?.toLongOrNull() ?: return null
        if (v <= 0) return null
        return if (v > 100_000) (v / 1_000_000).toInt() else v.toInt()
    }
}

/** A thermal zone Tandem shows, and what it measures. */
enum class ZoneKind { Cpu, Gpu, Skin, Battery }

object Thermal {
    /** A zone's temp file in °C: millidegrees on almost every kernel, plain degrees on a few. Null out of range. */
    fun celsius(text: String?): Float? {
        val v = text?.trim()?.toLongOrNull() ?: return null
        val c = if (abs(v) >= 1000) v / 1000f else v.toFloat()
        return c.takeIf { it > -30f && it < 150f }
    }

    /**
     * Which zones to read, from every zone's type (zone number to type): the CPU cores' and the GPU's sensors (a few
     * each, the hottest shows), one skin sensor and the battery. Picked once; a sample reads only these.
     */
    fun pick(types: Map<Int, String>): Map<Int, ZoneKind> {
        val out = LinkedHashMap<Int, ZoneKind>()
        val sorted = types.entries.sortedBy { it.key }
        fun take(kind: ZoneKind, max: Int, test: (String) -> Boolean) {
            sorted.filter { (i, t) -> i !in out && test(t.lowercase()) }.take(max).forEach { out[it.key] = kind }
        }
        take(ZoneKind.Cpu, 8) { (it.startsWith("cpu-") || it.startsWith("cpuss") || it.startsWith("cpu_") || it == "cpu") && "usr" !in it }
        // Some kernels name the per-core sensors cpu-x-y-usr only.
        if (out.values.none { it == ZoneKind.Cpu }) take(ZoneKind.Cpu, 8) { it.startsWith("cpu") }
        take(ZoneKind.Gpu, 4) { it.startsWith("gpuss") || it.startsWith("gpu") }
        take(ZoneKind.Skin, 1) { "skin" in it }
        if (out.values.none { it == ZoneKind.Skin }) take(ZoneKind.Skin, 1) { it.startsWith("sys-therm") || it == "quiet-therm" || "xo-therm" in it }
        take(ZoneKind.Battery, 1) { it == "battery" || it.startsWith("batt") }
        return out
    }
}

/** What the battery gives (or takes) now. */
data class Power(val watts: Float, val charging: Boolean)

object Battery {
    /**
     * Watts from a current and a voltage. sysfs gives current_now in µA and voltage_now in µV; Android's
     * BatteryManager gives µA and mV. Some kernels give mA (and mV) instead.
     *
     * The current's unit: [microAmps] when the caller already knows it (it has seen a reading too big for mA from the
     * same source), else a reading of 10 000 or more is µA (10 A in mA is no handheld) and a smaller one mA. A
     * voltage under 100 000 is mV, else µV. The sign differs by kernel (the Thor's is negative while discharging), so
     * the draw is the current's size; [charging] says which way it flows, or the sign does (positive: into the
     * battery, as Android documents) when nothing else says.
     *
     * Null when nothing was read: a missing or unreadable file, Android's "not supported" (Long.MIN_VALUE or
     * Int.MIN_VALUE), no voltage, a zero current while not charging, or more than 100 W (a unit gone wrong). A full
     * battery on the charger is 0 W.
     */
    fun power(currentText: String?, voltageText: String?, charging: Boolean? = null, microAmps: Boolean? = null): Power? {
        val i = currentText?.trim()?.toLongOrNull() ?: return null
        val v = voltageText?.trim()?.toLongOrNull() ?: return null
        if (unsupported(i) || unsupported(v) || v <= 0) return null
        if (i == 0L) return if (charging == true) Power(0f, true) else null
        val size = abs(i)
        val amps = if (microAmps ?: (size >= MICRO_FROM)) size / 1e6f else size / 1e3f
        val volts = if (v < 100_000) v / 1e3f else v / 1e6f
        val watts = amps * volts
        if (!watts.isFinite() || watts > 100f) return null
        return Power(watts, charging ?: (i > 0))
    }

    /** True when a current is big enough that its source must count in µA. */
    fun showsMicro(currentText: String?): Boolean {
        val i = currentText?.trim()?.toLongOrNull() ?: return false
        return !unsupported(i) && abs(i) >= MICRO_FROM
    }

    private fun unsupported(x: Long) = x == Long.MIN_VALUE || x == Int.MIN_VALUE.toLong()

    private const val MICRO_FROM = 10_000L
}

/** /proc/pressure/memory: the share of time (0..100, the last 10 s) some or all tasks waited for memory. */
data class Pressure(val some10: Float, val full10: Float)

object Psi {
    fun parse(lines: List<String>?): Pressure? {
        lines ?: return null
        var some: Float? = null
        var full: Float? = null
        for (l in lines) {
            val v = Regex("avg10=([0-9.]+)").find(l)?.groupValues?.get(1)?.toFloatOrNull() ?: continue
            if (l.trim().startsWith("some")) some = v else if (l.trim().startsWith("full")) full = v
        }
        return if (some == null && full == null) null else Pressure(some ?: 0f, full ?: 0f)
    }
}

/** A process's CPU time from /proc/<pid>/stat, in clock ticks: its own, and its finished children's. */
data class ProcTicks(val own: Long, val children: Long) {
    val all: Long get() = own + children
}

object ProcStat {
    fun parse(text: String?): ProcTicks? {
        text ?: return null
        // The name is in brackets and may hold spaces: count fields after the last ')'.
        val rest = text.substringAfterLast(')', "").trim()
        if (rest.isEmpty()) return null
        val f = rest.split(Regex("\\s+"))
        // f[0] is field 3 (state): utime 14, stime 15, cutime 16, cstime 17.
        val u = f.getOrNull(11)?.toLongOrNull() ?: return null
        val s = f.getOrNull(12)?.toLongOrNull() ?: return null
        val cu = f.getOrNull(13)?.toLongOrNull() ?: 0
        val cs = f.getOrNull(14)?.toLongOrNull() ?: 0
        return ProcTicks(u + s, cu + cs)
    }

    /** Percent of one core used between two reads [dtMs] apart, at [hz] ticks a second. */
    fun percent(before: Long, after: Long, dtMs: Long, hz: Long): Float? {
        if (dtMs <= 0 || hz <= 0 || after < before) return null
        return (after - before) * 1000f / hz / dtMs * 100f
    }
}

/**
 * The game's own counters from Peanuts+ (`<app files>/ctl/frames.json`), when it writes them: its frame rate
 * (new game frames, which no one outside the game can count), the display's, pacing and why it is slow. Every field
 * is optional; a file older than [FRESH_MS] is stale (the game paused, or closed).
 *
 * Frame generation (Peanuts+ plus105): while it is on, the file also says `generated_fps`, the frames it made up
 * between the game's own. display_fps counts them, game_fps doesn't. Tandem never shows a made-up frame as a real one:
 * the headline, the verdict and "on pace" take [realFps]; the generated rate shows beside it, labelled. No field
 * (schema 1 and 2, or frame generation off): no frame generation.
 */
data class PeanutsFrames(
    val written: Long,
    val gameFps: Float?,
    val displayFps: Float?,
    val targetFps: Float?,
    val judderMs: Float?,
    val offCadence: Float?,
    val low1: Float?,
    val bottleneck: String?,
    /** Schema 2: the newest game frames, for the live graph (FrameFeed.kt). Null from schema 1. */
    val ring: PeanutsRing? = null,
    /** Frames a second made up by frame generation; null while it is off (or from a Peanuts+ without it). */
    val generatedFps: Float? = null,
    /**
     * The rate the game itself aims at, said outright (`cap_fps`: the emulator's cap, or what the game's present
     * interval makes it), and the game's present `interval` (1: every 60 Hz beat, 2: every second). Unlike target_fps,
     * which Peanuts+ guesses from the median frame time, these don't follow the frame rate (TargetTracker).
     */
    val capFps: Float? = null,
    val interval: Int? = null,
    /** The game's GPU time a frame and its emulator's CPU time a frame (ms), when it says (`gpu_ms`, `cpu_ms`). */
    val gpuMs: Float? = null,
    val cpuMs: Float? = null,
) {
    fun fresh(nowMs: Long): Boolean = written > 0 && abs(nowMs - written) <= FRESH_MS

    /** Frame generation is on: Peanuts+ writes generated_fps only then. */
    val fg: Boolean get() = generatedFps != null

    /** The game's real rate, never a generated frame: game_fps, else (frame generation on) display_fps less the generated ones. */
    val realFps: Float? get() = gameFps ?: generatedFps?.let { g -> displayFps?.let { (it - g).coerceAtLeast(0f) } }

    companion object {
        const val FRESH_MS = 5_000L
        const val FILE = "frames.json"
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        /** Peanuts Native and its builds (plus, dev) share the package's start. */
        fun isPeanuts(pkg: String?): Boolean = pkg?.startsWith("dev.nxnative.android.peanuts") == true

        fun path(pkg: String): String = "/sdcard/Android/data/$pkg/files/ctl/$FILE"

        fun parse(text: String?): PeanutsFrames? {
            if (text.isNullOrBlank()) return null
            val o = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
            fun num(vararg keys: String): Float? = keys.firstNotNullOfOrNull { k ->
                (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.toFloat()?.takeIf { v -> v.isFinite() && v >= 0f }
            }
            val written = (o["written"] as? JsonPrimitive)?.longOrNull ?: return null
            val bottleneck = (o["bottleneck"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() && it.length <= 40 }
            val f = PeanutsFrames(
                written, num("game_fps"), num("display_fps"), num("target_fps"), num("judder_ms"),
                num("off_cadence")?.let { if (it > 1f) it / 100f else it }, num("one_low_fps", "low1_fps"), bottleneck, ring(o),
                num("generated_fps"), num("cap_fps", "game_target_fps"),
                num("interval", "present_interval")?.takeIf { it >= 1f && it <= 4f && it == Math.round(it).toFloat() }?.toInt(),
                num("gpu_ms")?.takeIf { it in 0.05f..1000f }, num("cpu_ms")?.takeIf { it in 0.05f..1000f },
            )
            return f.takeIf { it.gameFps != null || it.displayFps != null || it.ring != null }
        }

        /** [shown] (a count of what the display showed, generated frames and all) with [p]'s generated frames taken out. */
        fun real(p: PeanutsFrames?, shown: Float?): Float? {
            shown ?: return null
            val g = p?.generatedFps ?: return shown
            return (shown - g).coerceAtLeast(0f)
        }

        /** How many frames show for each real one: 2 when frame generation turns 30 into 60; 1 without it. */
        fun fgFactor(real: Float?, shown: Float?): Int {
            if (real == null || shown == null || real <= 0.5f || shown <= real) return 1
            return Math.round(shown / real).coerceIn(1, 4)
        }

        /**
         * The rate real frames aim at: Peanuts+' own target, else the display cadence's [displayTarget], which with
         * frame generation on counts shown frames, so it is divided by how many show for each real one.
         */
        fun realTarget(p: PeanutsFrames?, displayTarget: Float?, displayFps: Float?): Float? {
            p?.targetFps?.takeIf { it > 0f }?.let { return it }
            val t = displayTarget?.takeIf { it > 0f } ?: return null
            if (p?.fg != true) return t
            val shown = p.displayFps ?: displayFps ?: return null
            val real = p.realFps ?: real(p, shown) ?: return null
            return t / fgFactor(real, shown)
        }

        /** Schema 2's ring: "seq", "last_ns", "now_ns" and "frame_us" (Peanuts+ GameStats.framesJson2); null when one is missing. */
        internal fun ring(o: JsonObject): PeanutsRing? {
            val seq = (o["seq"] as? JsonPrimitive)?.longOrNull?.takeIf { it >= 0 } ?: return null
            val last = (o["last_ns"] as? JsonPrimitive)?.longOrNull ?: return null
            val now = (o["now_ns"] as? JsonPrimitive)?.longOrNull ?: return null
            val arr = o["frame_us"] as? JsonArray ?: return null
            val us = IntArray(arr.size) { i -> ((arr[i] as? JsonPrimitive)?.intOrNull ?: 0).coerceAtLeast(0) }
            return PeanutsRing(seq, last, now, us)
        }
    }
}

object Layers {
    /**
     * Which of SurfaceFlinger's layers (`dumpsys SurfaceFlinger --list`, whole and in its order) may hold [pkg]'s
     * frames, likeliest first: a game draws into a SurfaceView, whose BLAST child holds the buffers; then the
     * SurfaceView itself (Android 11 and older name it `SurfaceView - pkg/…`); then the app's own window (NativeActivity
     * and TextureView apps draw there); then layers the app made under its window with names of its own (GameNative's
     * `gndrm-scanout#N`, a Winlator window: [owned]); then anything else of the package. Which one really has frames
     * is for FrameSource to find out: all are tried. Containers that never hold a buffer are left out, as are names
     * with a quote (they go to the shell in quotes) and names of a longer package that only starts with [pkg].
     */
    fun candidates(list: String?, pkg: String): List<String> {
        list ?: return emptyList()
        val lines = list.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && '\'' !in it }.toList()
        val own = lines.filter { mentions(it, pkg) }
        val names = (own + owned(lines, pkg)).distinct()
        fun rank(n: String): Int = when {
            NEVER.any { n.contains(it, ignoreCase = true) } || n.startsWith("Task=") -> 9
            n.startsWith("SurfaceView[") && "BLAST" in n -> 0
            n.startsWith("SurfaceView[") || n.startsWith("SurfaceView -") -> 1
            n.startsWith("$pkg/") && "#" in n -> 2
            !mentions(n, pkg) -> if ("cursor" in n.lowercase()) 9 else 3
            else -> 5
        }
        return names.sortedBy(::rank).filter { rank(it) < 9 }
    }

    /**
     * Layers listed inside [pkg]'s part of the hierarchy that don't carry its name: `--list` walks the tree depth
     * first, so a layer an app makes under its own window (ASurfaceControl_createFromWindow) is listed after the app's
     * layers and before the next task, window token or display area. Names that look like another app's (a dot or a
     * slash: a wallpaper, another activity) and nameless layers are not taken.
     */
    internal fun owned(lines: List<String>, pkg: String): List<String> {
        val out = ArrayList<String>()
        var inside = false
        for (l in lines) {
            when {
                mentions(l, pkg) -> inside = true
                BOUNDARY.containsMatchIn(l) -> inside = false
                inside && !l.startsWith("#") && '.' !in l && '/' !in l && '#' in l -> out += l
            }
        }
        return out
    }

    /** Where one app's part of the list ends: the next task, activity, window token, display or display area. */
    private val BOUNDARY = Regex("^(Task=|Display |DefaultTaskDisplayArea|ImeContainer|Input Consumer|[A-Za-z]+:\\d+:\\d+#)|ActivityRecord|WindowToken\\{")

    /** [name] is one of [pkg]'s own windows (not a SurfaceView, not a layer it made with a name of its own). */
    fun isWindow(name: String, pkg: String): Boolean = !name.startsWith("SurfaceView") && "$pkg/" in name && mentions(name, pkg)

    /** Layers that only group or decorate others. */
    private val NEVER = listOf("Splash", "BackgroundColorLayer", "Background for", "Bounds for", "InputSink", "Dim Layer", "Letterbox", "animation-leash", "WindowToken{", "ActivityRecord{")

    /** [name] names [pkg] itself (followed by `/`, `]`, `#`, `(`, a space or the end), not a package that starts with it. */
    internal fun mentions(name: String, pkg: String): Boolean {
        var i = name.indexOf(pkg)
        while (i >= 0) {
            val after = name.getOrNull(i + pkg.length)
            if (after == null || after in "/]#( )") return true
            i = name.indexOf(pkg, i + 1)
        }
        return false
    }

    /**
     * Whose frames to time: the package the caller asked for ([target], the companion's game) when some display really
     * has it in front, else the [game] in front. A stale target (a companion left from another game, an emulator opened
     * by hand) must not hide the app that is playing. Nothing known about the displays: [target] as it is.
     */
    fun pick(target: String?, focused: Map<Int, String>, self: String): String? {
        if (focused.isEmpty()) return target
        if (target != null && target in focused.values) return target
        return game(focused, self) ?: target
    }

    /**
     * The app each display has focused (`dumpsys window displays`, filtered to `mDisplayId=` and `mFocusedApp=` lines):
     * display id to package.
     */
    fun focused(text: String?): Map<Int, String> {
        text ?: return emptyMap()
        val out = LinkedHashMap<Int, String>()
        var display = -1
        val app = Regex("u\\d+ ([A-Za-z0-9_.]+)/")
        for (l in text.lineSequence()) {
            Regex("mDisplayId=(\\d+)").find(l)?.let { display = it.groupValues[1].toInt() }
            if ("mFocusedApp=" in l && display >= 0) {
                app.find(l.substringAfter("mFocusedApp="))?.let { out.putIfAbsent(display, it.groupValues[1]) }
            }
        }
        return out
    }

    /** The game among [focused]: the top screen's app first, never Tandem, AYN's own apps or Android's. */
    fun game(focused: Map<Int, String>, self: String): String? =
        focused.entries.sortedBy { if (it.key == 0) 0 else 1 }.map { it.value }
            .firstOrNull { it != self && !it.startsWith("com.odin.") && !it.startsWith("com.android.") && it != "android" && !it.startsWith("com.google.android.") }
}
