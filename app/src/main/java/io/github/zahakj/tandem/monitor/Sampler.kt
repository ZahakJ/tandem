package io.github.zahakj.tandem.monitor

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.util.Log
import io.github.zahakj.tandem.MemInfo
import io.github.zahakj.tandem.MemoryMap
import io.github.zahakj.tandem.Shell
import java.io.BufferedReader
import java.io.File
import java.io.OutputStreamWriter
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/*
 * Tandem Monitor's sampling. Its first rule is that it must not cost the game anything it could notice:
 *
 *  - One `sh` through Shizuku for as long as the monitor shows ([PersistentShell]); a sample is one line written to
 *    it, not a new Shizuku process. All sysfs and proc files of a sample come from one `grep -H` (one fork, in the
 *    shell, not in the game), about once a second (every two in the mini readout, every three while the game shows
 *    no new frames).
 *  - Frame timing is `dumpsys SurfaceFlinger --latency` every 0.8 to 2 s ([FrameMath.pollMs]): SurfaceFlinger keeps
 *    the last 127 presents, so each read gets everything since the last one instead of polling per frame. It runs on
 *    SurfaceFlinger's main thread for well under a millisecond; at one read a second or two that is the one cost the
 *    game's display pipeline sees.
 *  - Which files to read (the thermal zones worth showing, the cores' top clocks) is worked out once per start.
 *  - Hidden, or the screen off: [stop]; no thread runs, no shell lives, nothing wakes.
 *  - Its own cost is measured, not assumed: Tandem's process time from /proc/self/stat and the shell's (with its
 *    finished children: every grep and dumpsys) from /proc/<sh>/stat, as a percentage of one core over the last
 *    minute ([Snapshot.selfPct], [Snapshot.shellPct]).
 *
 * Without Shizuku the same files are read directly where Android lets an app (memory, some temperatures, the
 * battery): no frames, no GPU, no CPU load, and the panel says why.
 */

/** Everything the monitor shows at one moment. Immutable: the screen gets a new one per sample. */
data class Snapshot(
    val at: Long = 0,
    val access: Boolean = false,
    val pkg: String? = null,
    val frames: FrameStats? = null,
    /** The 1 % low over the last 20 s (the headline's stretch is too short for it). */
    val low1: Float? = null,
    /** The last few seconds' frame times (ms), oldest first, for the graph. */
    val graph: FloatArray = FloatArray(0),
    val refreshHz: Float = 0f,
    val stale: Boolean = false,
    val peanuts: PeanutsFrames? = null,
    val gpuBusy: Int? = null,
    val gpuMhz: Int? = null,
    val gpuMaxMhz: Int? = null,
    val gpuThermal: Int? = null,
    val cores: List<CoreNow> = emptyList(),
    val temps: Map<ZoneKind, Float> = emptyMap(),
    val power: Power? = null,
    /** No source ever gave the battery's draw: the card shows the level instead of an empty value. */
    val noPower: Boolean = false,
    val battery: Int? = null,
    val mem: MemInfo? = null,
    val pressure: Pressure? = null,
    val fan: Int? = null,
    /** How hard the fan runs, 0..100 (Fan), where the handheld says. */
    val fanPct: Int? = null,
    val thermalStatus: Int = -1,
    val verdict: Verdict = Verdict(VerdictKind.Waiting),
    /** The last minute's display (or game) rate, one value a sample; NaN where there was none. */
    val history: FloatArray = FloatArray(0),
    val selfPct: Float? = null,
    val shellPct: Float? = null,
) {
    /** The rate to lead with: the game's own when Peanuts+ says it, else what the display got. */
    val headline: Float? get() = peanuts?.gameFps ?: frames?.fps
    val gameCounted: Boolean get() = peanuts?.gameFps != null
}

/** One `sh` through Shizuku, kept open: [run] writes a command and reads its output up to an end mark. */
class PersistentShell {
    private var proc: Process? = null
    private var input: OutputStreamWriter? = null
    private var output: BufferedReader? = null
    private val watchdog = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "tandem-monitor-watch").apply { isDaemon = true } }

    val alive: Boolean get() = proc != null

    private fun open(): Boolean {
        if (proc != null) return true
        val p = Shell.spawn(listOf("sh")) ?: return false
        proc = p
        input = OutputStreamWriter(p.outputStream)
        output = p.inputStream.bufferedReader()
        // Nothing reads stderr: send it nowhere, so it can never fill up and stall the shell.
        input?.apply { write("exec 2>/dev/null\n"); flush() }
        return true
    }

    /** [cmd]'s output, or null when the shell isn't there or the command took longer than [timeoutMs]. Blocking. */
    @Synchronized
    fun run(cmd: String, timeoutMs: Long = 4_000): String? {
        if (!open()) return null
        val w = input ?: return null
        val r = output ?: return null
        var guard: ScheduledFuture<*>? = null
        return try {
            guard = watchdog.schedule({ close() }, timeoutMs, TimeUnit.MILLISECONDS)
            w.write(cmd); w.write("\necho $END\n"); w.flush()
            val sb = StringBuilder()
            while (true) {
                val line = r.readLine() ?: run { close(); return null }
                if (line == END) break
                sb.append(line).append('\n')
            }
            sb.toString()
        } catch (t: Throwable) {
            close()
            null
        } finally {
            guard?.cancel(false)
        }
    }

    fun close() {
        val p = proc ?: return
        proc = null
        runCatching { input?.close() }
        input = null
        output = null
        Shell.release(p)
    }

    fun shutdown() { close(); watchdog.shutdownNow() }

    companion object { const val END = "__tandem_monitor_end__" }
}

/**
 * Samples while [start]ed, on its own thread, and hands each [Snapshot] to [onSample] on the main thread. [target]
 * says whose frames to time (the game's package; null: find the app in front).
 */
class Sampler(ctx: Context, private val onSample: (Snapshot) -> Unit) {
    private val app = ctx.applicationContext
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    @Volatile private var thread: Thread? = null
    @Volatile var target: String? = null
    /** The mini readout: half the sample rate. */
    @Volatile var mini: Boolean = false

    private val shell = PersistentShell()
    private val line = FrameLine()
    private val hz: Long = runCatching { Os.sysconf(OsConstants._SC_CLK_TCK) }.getOrDefault(100L).coerceAtLeast(1)

    // Worked out once per start.
    private var zones: Map<Int, ZoneKind> = emptyMap()
    private var maxKhz: Map<Int, Long> = emptyMap()
    private var coreIds: List<Int> = emptyList()
    private var gpuMax: Int? = null
    private var fanDevice: Int? = null

    // Between samples.
    private var lastTicks: Map<Int, CoreTicks> = emptyMap()
    private var layer: String? = null
    private var layerFor: String? = null
    private var layerTries: List<String> = emptyList()
    private var emptyPolls = 0
    private var nextSf = 0L
    private var lastFound = 0L
    private var foundPkg: String? = null
    private val history = ArrayDeque<Float>()
    private val selfTicks = ArrayDeque<Pair<Long, Long>>()
    private val shellTicks = ArrayDeque<Pair<Long, Long>>()

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "tandem-monitor").apply {
            // Below the game's threads: the sampler waits, the game doesn't.
            priority = Thread.MIN_PRIORITY
            start()
        }
    }

    fun stop() {
        running = false
        thread?.interrupt()
        thread = null
    }

    private fun loop() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        try {
            prepare()
            while (running) {
                val t0 = SystemClock.uptimeMillis()
                val s = runCatching { sample() }.onFailure { Log.w(MonitorPrefs.TAG, "Sample failed", it) }.getOrNull()
                if (s != null && running) main.post { if (running) onSample(s) }
                val every = when {
                    s?.stale == true -> 3_000L
                    mini -> 2_000L
                    else -> 1_000L
                }
                val wait = every - (SystemClock.uptimeMillis() - t0)
                if (wait > 0) Thread.sleep(wait)
            }
        } catch (_: InterruptedException) {
        } finally {
            shell.close()
            line.clear()
            lastTicks = emptyMap()
            layer = null
            layerFor = null
        }
    }

    private fun read(paths: List<String>, filter: Boolean): Map<String, List<String>> {
        if (Shell.ready()) {
            val quoted = paths.joinToString(" ")
            // /proc/stat's interrupt lines are thousands of numbers long and say nothing here.
            val cmd = if (filter) "grep -H -v -e '^intr' -e '^softirq' $quoted /proc/\$\$/stat" else "grep -H '' $quoted"
            shell.run(cmd)?.let { return Batch.parse(it) }
        }
        // Without Shizuku: what Android lets an app read itself.
        val out = HashMap<String, List<String>>()
        for (p in paths) {
            if ('*' in p) continue
            runCatching { File(p).readLines() }.getOrNull()?.let { out[p] = it }
        }
        return out
    }

    private fun prepare() {
        val once = read(
            listOf(
                "/sys/class/thermal/thermal_zone*/type", "/sys/devices/system/cpu/cpu*/cpufreq/cpuinfo_max_freq",
                "$KGSL/max_gpuclk", "/sys/class/thermal/cooling_device*/type",
            ),
            filter = false,
        )
        val types = HashMap<Int, String>()
        val cores = HashMap<Int, Long>()
        for ((path, lines) in once) {
            val v = lines.firstOrNull()?.trim() ?: continue
            Regex("thermal_zone(\\d+)/type$").find(path)?.let { types[it.groupValues[1].toInt()] = v }
            Regex("/cpu(\\d+)/cpufreq/cpuinfo_max_freq$").find(path)?.let { m -> v.toLongOrNull()?.let { cores[m.groupValues[1].toInt()] = it } }
            Regex("cooling_device(\\d+)/type$").find(path)?.let { m -> if ("fan" in v.lowercase()) fanDevice = m.groupValues[1].toInt() }
        }
        zones = Thermal.pick(types)
        maxKhz = cores
        coreIds = cores.keys.sorted().ifEmpty { (0 until Runtime.getRuntime().availableProcessors()).toList() }
        gpuMax = Gpu.mhz(Batch.first(once, "$KGSL/max_gpuclk"))
        Log.i(MonitorPrefs.TAG, "Monitor reads ${zones.size} zones ${zones.entries.joinToString { "${it.key}=${types[it.key]}" }}, ${coreIds.size} cores, GPU max $gpuMax MHz, fan ${fanDevice ?: "-"}, Shizuku ${Shell.ready()}")
    }

    private fun sample(): Snapshot {
        val access = Shell.ready()
        val pkg = target ?: findGame(access)
        val peanutsPath = pkg?.takeIf { PeanutsFrames.isPeanuts(it) }?.let { PeanutsFrames.path(it) }
        val paths = buildList {
            add("/proc/stat")
            for (c in coreIds) { add("$CPU/cpu$c/cpufreq/scaling_cur_freq"); add("$CPU/cpu$c/cpufreq/scaling_max_freq") }
            add("$KGSL/gpu_busy_percentage"); add("$KGSL/gpuclk"); add("$KGSL/devfreq/cur_freq"); add("$KGSL/thermal_pwrlevel")
            for (z in zones.keys) add("/sys/class/thermal/thermal_zone$z/temp")
            add("$BAT/current_now"); add("$BAT/voltage_now"); add("$BAT/capacity"); add("$BAT/status")
            add("/proc/meminfo"); add("/proc/pressure/memory")
            fanDevice?.let { add("/sys/class/thermal/cooling_device$it/cur_state") }
            add("${Fan.DIR}/duty"); add("${Fan.DIR}/period")
            peanutsPath?.let(::add)
        }
        val b = read(paths, filter = true)
        val now = System.currentTimeMillis()

        // Frames: only as often as the ring needs.
        val up = SystemClock.uptimeMillis()
        if (access && pkg != null && up >= nextSf) {
            pollFrames(pkg)
            nextSf = up + FrameMath.pollMs(statsFps())
        }
        val refreshMs = if (line.refreshNs > 0) line.refreshNs / 1e6f else 0f
        val stats = FrameMath.stats(line.intervals(3_000_000_000L), refreshMs)
        val low1 = FrameMath.stats(line.intervals(20_000_000_000L), refreshMs)?.low1
        val stale = line.size > 0 && (System.nanoTime() - line.newest) > 1_500_000_000L

        val ticks = Cpu.parseStat(b["/proc/stat"])
        val loads = Cpu.load(lastTicks, ticks)
        lastTicks = ticks
        val cores = coreIds.map { c ->
            CoreNow(c, loads[c] ?: 0f, Batch.long(b, "$CPU/cpu$c/cpufreq/scaling_cur_freq"), Batch.long(b, "$CPU/cpu$c/cpufreq/scaling_max_freq"), maxKhz[c])
        }.filter { loads.containsKey(it.id) || it.khz != null }

        val temps = HashMap<ZoneKind, Float>()
        for ((z, kind) in zones) {
            val c = Thermal.celsius(Batch.first(b, "/sys/class/thermal/thermal_zone$z/temp")) ?: continue
            if (c > (temps[kind] ?: -100f)) temps[kind] = c
        }
        val status = Batch.first(b, "$BAT/status")
        val power = batteryPower(b, status)
        if (ZoneKind.Battery !in temps) sticky()?.let { s -> if (s.fourth > 0) temps[ZoneKind.Battery] = s.fourth / 10f }
        val mem = b["/proc/meminfo"]?.let { MemoryMap.parseMemInfo(it.joinToString("\n")) }
        val pressure = Psi.parse(b["/proc/pressure/memory"])
        val peanuts = peanutsPath?.let { p -> PeanutsFrames.parse(b[p]?.joinToString("\n")) }?.takeIf { it.fresh(now) }
        val thermal = runCatching { app.getSystemService(PowerManager::class.java)?.currentThermalStatus ?: -1 }.getOrDefault(-1)
        val gpuBusy = Gpu.busy(Batch.first(b, "$KGSL/gpu_busy_percentage"))
        val gpuMhz = Gpu.mhz(Batch.first(b, "$KGSL/gpuclk")) ?: Gpu.mhz(Batch.first(b, "$KGSL/devfreq/cur_freq"))
        val gpuThermal = Batch.first(b, "$KGSL/thermal_pwrlevel")?.toIntOrNull()

        val verdict = Verdicts.judge(
            VerdictIn(
                access = access, stats = stats, stale = stale, gameFps = peanuts?.gameFps, gameTarget = peanuts?.targetFps,
                gpuBusy = gpuBusy, gpuMhz = gpuMhz, gpuMaxMhz = gpuMax, gpuThermalLevel = gpuThermal, cores = cores,
                thermalStatus = thermal, pressure = pressure, memAvailable = mem?.let { if (it.total > 0) it.available.toFloat() / it.total else null },
                peanutsBottleneck = peanuts?.bottleneck,
            ),
        )
        val head = peanuts?.gameFps ?: stats?.fps
        history.addLast(if (stale || head == null) Float.NaN else head)
        while (history.size > HISTORY) history.removeFirst()

        // The monitor's own cost, over the last minute.
        val selfPct = cost(selfTicks, ProcStat.parse(runCatching { File("/proc/self/stat").readText() }.getOrNull())?.own, up)
        val shellPct = cost(shellTicks, b.entries.firstOrNull { it.key.startsWith("/proc/") && it.key.endsWith("/stat") && it.key != "/proc/stat" }?.value?.firstOrNull()?.let { ProcStat.parse(it)?.all }, up)

        return Snapshot(
            at = now, access = access, pkg = pkg, frames = stats, low1 = low1, graph = line.intervals(6_000_000_000L),
            refreshHz = if (refreshMs > 0) 1000f / refreshMs else 0f, stale = stale, peanuts = peanuts,
            gpuBusy = gpuBusy, gpuMhz = gpuMhz, gpuMaxMhz = gpuMax, gpuThermal = gpuThermal, cores = cores, temps = temps,
            power = power, noPower = power == null && powerMisses >= NO_POWER_AFTER && !powerSeen, battery = Batch.first(b, "$BAT/capacity")?.toIntOrNull() ?: sticky()?.fifth?.takeIf { it >= 0 }, mem = mem, pressure = pressure,
            fan = fanDevice?.let { Batch.first(b, "/sys/class/thermal/cooling_device$it/cur_state")?.toIntOrNull() },
            fanPct = Fan.percent(fanFile(b, "duty"), fanFile(b, "period")),
            thermalStatus = thermal, verdict = verdict, history = history.toFloatArray(), selfPct = selfPct, shellPct = shellPct,
        )
    }

    /** One of the fan's files: from the sample's batch, else read directly (they are world-readable on the Thor). */
    private fun fanFile(b: Map<String, List<String>>, name: String): String? =
        Batch.first(b, "${Fan.DIR}/$name") ?: runCatching { File("${Fan.DIR}/$name").readText() }.getOrNull()

    private fun statsFps(): Float {
        val refreshMs = if (line.refreshNs > 0) line.refreshNs / 1e6f else 0f
        return FrameMath.stats(line.intervals(3_000_000_000L), refreshMs)?.fps ?: 0f
    }

    /** CPU time as % of one core between now and the oldest kept reading (up to a minute back). */
    private fun cost(q: ArrayDeque<Pair<Long, Long>>, ticks: Long?, up: Long): Float? {
        ticks ?: return null
        q.addLast(up to ticks)
        while (q.size > 2 && up - q[1].first >= 60_000) q.removeFirst()
        val (t0, k0) = q.first()
        return if (up - t0 < 5_000) null else ProcStat.percent(k0, ticks, up - t0, hz)
    }

    /** The app in front on the game's screen, when no one said which (the middle button outside a game). */
    private fun findGame(access: Boolean): String? {
        if (!access) return null
        val up = SystemClock.uptimeMillis()
        // Looked for again only when its frames stop (a dump of every window is not cheap), at most every 10 s.
        if (foundPkg != null && (emptyPolls < 3 || up - lastFound < 10_000)) return foundPkg
        lastFound = up
        val out = shell.run("dumpsys window displays | grep -E 'mDisplayId=|mFocusedApp='")
        foundPkg = Layers.game(Layers.focused(out), app.packageName) ?: foundPkg
        return foundPkg
    }

    private fun pollFrames(pkg: String) {
        if (layerFor != pkg || (emptyPolls >= 3 && layerTries.isEmpty())) {
            layerFor = pkg
            layer = null
            line.clear()
            layerTries = Layers.candidates(shell.run("dumpsys SurfaceFlinger --list | grep -F '$pkg'"), pkg)
            emptyPolls = 0
        }
        val name = layer ?: layerTries.firstOrNull() ?: return
        val dump = SfLatency.parse(shell.run("dumpsys SurfaceFlinger --latency '$name'"))
        val added = dump?.let { line.add(it) } ?: 0
        if (dump != null && dump.presents.isNotEmpty()) {
            if (layer == null) Log.i(MonitorPrefs.TAG, "Monitor times $pkg on layer $name at ${dump.refreshHz} Hz")
            layer = name
            emptyPolls = if (added > 0) 0 else emptyPolls + 1
        } else {
            emptyPolls++
            // This layer holds no frames: try the next one.
            if (layer == null) layerTries = layerTries.drop(1) else if (emptyPolls >= 3) { layer = null; layerTries = layerTries.drop(1) }
        }
    }

    private var stickyAt = -1L
    private var stickyNow: Sticky? = null

    // Whether each power source counts its current in µA, learned from the first reading too big for mA.
    private var sysMicro = false
    private var managerMicro = false
    private var powerSeen = false
    private var powerMisses = 0

    /**
     * The battery's draw: from sysfs (through Shizuku, or directly where Android lets an app read it), else from
     * Android's BatteryManager. Shizuku's shell often may not read the battery's sysfs files (SELinux), and the card
     * used to stay empty then; BatteryManager answers any app.
     */
    private fun batteryPower(b: Map<String, List<String>>, status: String?): Power? {
        val charging = status?.let { it.equals("Charging", true) || it.equals("Full", true) }
        val current = Batch.first(b, "$BAT/current_now")
        if (Battery.showsMicro(current)) sysMicro = true
        val p = Battery.power(current, Batch.first(b, "$BAT/voltage_now"), charging, sysMicro.takeIf { it })
            ?: sticky()?.let { s ->
                val i = s.first.toString()
                if (Battery.showsMicro(i)) managerMicro = true
                Battery.power(i, s.second.toString(), charging ?: s.third, managerMicro.takeIf { it })
            }
        if (p != null) { powerSeen = true; powerMisses = 0 } else powerMisses++
        return p
    }

    /** The battery from Android, at most once a sample. */
    private fun sticky(): Sticky? {
        val now = SystemClock.uptimeMillis()
        if (stickyAt < 0 || now - stickyAt > 500) { stickyNow = stickyOf(app); stickyAt = now }
        return stickyNow
    }

    fun shutdown() { stop(); shell.shutdown() }

    companion object {
        const val KGSL = "/sys/class/kgsl/kgsl-3d0"
        const val CPU = "/sys/devices/system/cpu"
        const val BAT = "/sys/class/power_supply/battery"
        const val HISTORY = 60
        /** Samples without any power reading before the card stops waiting for one. */
        const val NO_POWER_AFTER = 3
    }
}

internal data class Sticky(val first: Long, val second: Int, val third: Boolean, val fourth: Int, val fifth: Int)

/**
 * Without Shizuku: the battery as Android tells any app (current in µA, voltage in mV, charging, temperature in tenths
 * of a degree, level): one sticky broadcast and one BatteryManager call.
 */
internal fun stickyOf(ctx: android.content.Context): Sticky? = runCatching {
    val i = ctx.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)) ?: return null
    val bm = ctx.getSystemService(android.os.BatteryManager::class.java)
    val status = i.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
    val level = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
    val scale = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    Sticky(
        bm?.getLongProperty(android.os.BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0L,
        i.getIntExtra(android.os.BatteryManager.EXTRA_VOLTAGE, 0),
        status == android.os.BatteryManager.BATTERY_STATUS_CHARGING || status == android.os.BatteryManager.BATTERY_STATUS_FULL,
        i.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0),
        if (level >= 0) level * 100 / scale else -1,
    )
}.getOrNull()
