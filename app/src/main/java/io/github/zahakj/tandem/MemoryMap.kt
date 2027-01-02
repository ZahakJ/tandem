package io.github.zahakj.tandem

import io.github.zahakj.tandem.ui.IdleBudget

/*
 * The pure half of System › Memory (ui/SystemMemory.kt): reading /proc/meminfo, `ps` and `dumpsys activity lru`,
 * grouping processes into apps, what state each app is in, which apps may be closed, and how often to look while
 * the page is open. No Android here, so it is unit-tested (MemoryMapTest); SystemProbe.kt does the asking.
 */

/** /proc/meminfo, in bytes. [available] is the kernel's MemAvailable (what apps can have without pushing anything out). */
data class MemInfo(
    val total: Long,
    val available: Long,
    val free: Long,
    val cached: Long = 0,
    val buffers: Long = 0,
    val swapTotal: Long = 0,
    val swapFree: Long = 0,
    /** What the kernel itself can be seen to hold: its own tables and buffers. Its drivers hold more that it doesn't list. */
    val kernel: Long = 0,
) {
    val used: Long get() = (total - available).coerceAtLeast(0)
    val usedFraction: Float get() = if (total > 0) used.toFloat() / total else 0f
    val swapUsed: Long get() = (swapTotal - swapFree).coerceAtLeast(0)
    /** Cache Android hands back at once: counted as available, but not free. */
    val reclaimable: Long get() = (available - free).coerceAtLeast(0)
}

/** Where an app stands with Android, from its oom adjustment: in front, running (seen or heard), background, cached, or Android itself. */
enum class ProcState { Front, Active, Background, Cached, System }

/**
 * One line of `ps -A -o PID,UID,RSS,NAME`. [rssKb] counts what it shares with others in full, so it is never shown or added
 * up: [fairKb] is, its fair share (MemoryShare.kt), null while that isn't known.
 */
data class ProcLine(val pid: Int, val uid: Int, val rssKb: Long, val name: String, val fairKb: Long? = null) {
    val share: Long? get() = fairKb?.times(1024)
}

/** One process in `dumpsys activity lru`: its oom adjustment ("fg", "cch"…) and process state ("TOP", "CEM"…). */
data class LruEntry(val pid: Int, val process: String, val adj: String, val procState: String?, val activities: Boolean) {
    val state: ProcState get() = MemoryMap.stateOf(adj, procState)
}

/** Every process of one app (or, for [MemoryMap.NATIVE], every process that isn't an app), largest first. [MemoryMap.KERNEL] has one that stands for it. */
data class AppMemory(val pkg: String, val processes: List<ProcLine>, val state: ProcState, val uid: Int, val hasActivities: Boolean = false) {
    /** What it takes: the one size shown anywhere. Null while it isn't known. */
    val share: Long? get() = if (processes.any { it.fairKb == null }) null else processes.sumOf { it.fairKb!! } * 1024
    /** Shared memory counted in full: only good for an order while no [share] is known. */
    internal val rssKb: Long get() = processes.sumOf { it.rssKb }
    val isApp: Boolean get() = pkg != MemoryMap.NATIVE && pkg != MemoryMap.KERNEL && uid >= MemoryMap.FIRST_APP_UID
}

object MemoryMap {
    /** Android's first app uid (Process.FIRST_APPLICATION_UID); below it are Android's own users. */
    const val FIRST_APP_UID = 10_000
    /** The group every non-app process (daemons, Android's own services) is shown as. */
    const val NATIVE = "*native"
    /** What no process has: the kernel and its drivers. */
    const val KERNEL = "*kernel"

    val largestFirst: Comparator<AppMemory> = compareByDescending<AppMemory> { it.share ?: -1 }.thenByDescending { it.rssKb }.thenBy { it.pkg }

    fun parseMemInfo(text: String): MemInfo? {
        val kb = HashMap<String, Long>()
        for (line in text.lineSequence()) {
            val key = line.substringBefore(':', "").trim()
            if (key.isEmpty()) continue
            line.substringAfter(':').trim().substringBefore(' ').toLongOrNull()?.let { kb[key] = it * 1024 }
        }
        val total = kb["MemTotal"] ?: return null
        val free = kb["MemFree"] ?: 0
        val cached = kb["Cached"] ?: 0
        val buffers = kb["Buffers"] ?: 0
        // Kernels before 3.14 have no MemAvailable: free plus page cache is the old estimate.
        val available = (kb["MemAvailable"] ?: (free + cached + buffers)).coerceIn(0, total)
        // KernelStack is part of VmallocUsed.
        val kernel = listOf("SUnreclaim", "PageTables", "VmallocUsed", "Percpu").sumOf { kb[it] ?: 0 }
        return MemInfo(total, available, free, cached, buffers, kb["SwapTotal"] ?: 0, kb["SwapFree"] ?: 0, kernel)
    }

    /** `ps -A -o PID,UID,RSS,NAME`: the header and kernel threads (no memory of their own) left out. */
    fun parsePs(out: String): List<ProcLine> = out.lineSequence().mapNotNull { raw ->
        val parts = raw.trim().split(Regex("\\s+"), limit = 4)
        if (parts.size < 4) return@mapNotNull null
        val pid = parts[0].toIntOrNull() ?: return@mapNotNull null
        val uid = parts[1].toIntOrNull() ?: uidOf(parts[1]) ?: return@mapNotNull null
        val rss = parts[2].toLongOrNull() ?: return@mapNotNull null
        val name = parts[3].trim()
        if (rss <= 0 || name.isEmpty() || name.startsWith("[")) null else ProcLine(pid, uid, rss, name)
    }.toList()

    /** "u0_a123" (ps's user names) as a uid; "root", "system" and the like below [FIRST_APP_UID]. */
    fun uidOf(user: String): Int? {
        Regex("""^u(\d+)_a(\d+)$""").find(user)?.let { m -> return m.groupValues[1].toInt() * 100_000 + FIRST_APP_UID + m.groupValues[2].toInt() }
        Regex("""^u(\d+)_i(\d+)$""").find(user)?.let { m -> return m.groupValues[1].toInt() * 100_000 + 90_000 + m.groupValues[2].toInt() }
        return if (user.matches(Regex("[a-z_][a-z0-9_]*"))) 1000 else null
    }

    /** "  #75: fg     TOP  LCMNFUA  12345:com.foo/u0a123  act:activities|recents" */
    private val lruLine = Regex("""^#\s*\d+:\s+([a-z]+)\S*(?:\s*\+?\s*\d+)?\s+(?:([A-Z][A-Z0-9]{1,4})\s+)?.*?(\d+):([A-Za-z0-9_.:]+)/(\S+)(.*)$""")

    /** `dumpsys activity lru`, by pid. Empty when the dump says nothing usable. */
    fun parseLru(out: String): Map<Int, LruEntry> {
        val map = HashMap<Int, LruEntry>()
        for (raw in out.lineSequence()) {
            val m = lruLine.find(raw.trim()) ?: continue
            val pid = m.groupValues[3].toIntOrNull() ?: continue
            map[pid] = LruEntry(pid, m.groupValues[4], m.groupValues[1], m.groupValues[2].ifEmpty { null }, "act:" in m.groupValues[6])
        }
        return map
    }

    /** The oom adjustment's label (and the process state, when it is TOP) as a [ProcState]. */
    fun stateOf(adj: String, procState: String?): ProcState = when {
        procState == "TOP" -> ProcState.Front
        // Foreground adjustment without TOP: serving the app in front, a receiver or a service at work.
        adj == "fg" || adj == "top" -> if (procState == null) ProcState.Front else ProcState.Active
        adj in setOf("vis", "pvis", "percp", "prcp", "psvc", "fgs", "frgs") -> ProcState.Active
        adj.startsWith("cch") || adj == "cac" || adj == "empty" -> ProcState.Cached
        adj in setOf("sys", "pers", "ntv", "native") -> ProcState.System
        else -> ProcState.Background
    }

    /** A process's app: "com.foo:remote" belongs to com.foo. Null for names that aren't packages ("/system/bin/x", "surfaceflinger"). */
    fun packageOf(process: String): String? {
        val p = process.substringBefore(':')
        return p.takeIf { it.matches(Regex("""[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+""")) }
    }

    /**
     * Processes grouped into apps, largest first. An app takes the most awake state among its processes (in front
     * beats running beats background beats cached). Processes that aren't apps' go into one [NATIVE] group, shown
     * read-only. Without [lru] (the dump failed), apps are Background, Android's own users System.
     */
    fun group(ps: List<ProcLine>, lru: Map<Int, LruEntry>): List<AppMemory> {
        val byPkg = LinkedHashMap<String, MutableList<ProcLine>>()
        for (p in ps) {
            val pkg = packageOf(p.name)?.takeIf { p.uid >= FIRST_APP_UID || lru[p.pid] != null } ?: NATIVE
            byPkg.getOrPut(pkg) { ArrayList() } += p
        }
        return byPkg.map { (pkg, list) ->
            val states = list.mapNotNull { lru[it.pid]?.state }
            val uid = list.minOf { it.uid }
            val state = when {
                pkg == NATIVE -> ProcState.System
                states.isNotEmpty() -> states.min()
                uid < FIRST_APP_UID -> ProcState.System
                else -> ProcState.Background
            }
            AppMemory(pkg, list.sortedByDescending { it.fairKb ?: it.rssKb }, state, uid, list.any { lru[it.pid]?.activities == true })
        }.sortedWith(largestFirst)
    }

    // --- What may be closed ------------------------------------------------------------------------------------

    /** Why an app is shown read-only, or [Ok] when it may be closed. */
    enum class Guard { Ok, Self, Core, Input, Home, Persistent }

    /** Android's own pieces, which closing would break the handheld (or Tandem's way of seeing it). */
    private val CORE = setOf(
        "android", "system", "system_server", "com.android.systemui", "com.android.phone", "com.android.shell",
        "com.android.settings.intelligence", "com.android.permissioncontroller", "com.google.android.permissioncontroller",
        "com.android.externalstorage", "com.android.media", "com.google.android.ext.services", "com.android.vending",
        "moe.shizuku.privileged.api", "rikka.shizuku", "com.topjohnwu.magisk",
        "com.android.webview", "com.google.android.webview", "com.android.printspooler",
    )
    private val CORE_PREFIXES = listOf(
        "com.android.providers.", "com.android.networkstack", "com.android.bluetooth", "com.android.nfc", "com.android.se",
        "com.android.inputmethod", "com.android.server.", "com.android.ims", "com.android.cellbroadcast", "com.android.wifi",
        "com.android.connectivity", "com.android.adservices", "com.google.android.gms", "com.google.android.gsf",
        "com.google.android.providers.", "com.google.android.inputmethod", "com.qualcomm.", "com.qti.", "vendor.", "android.",
    )

    /**
     * Whether [a] may be closed from System. Never Tandem itself ([self]), Android's own users and services, the
     * keyboard ([inputs]: the enabled input methods), the Home app in use ([home]) or a persistent process.
     */
    fun guard(a: AppMemory, self: String, inputs: Set<String>, home: String?): Guard = when {
        a.pkg == self -> Guard.Self
        !a.isApp -> Guard.Core
        a.pkg in CORE || CORE_PREFIXES.any { a.pkg.startsWith(it) } -> Guard.Core
        a.pkg in inputs -> Guard.Input
        home != null && a.pkg == home -> Guard.Home
        a.state == ProcState.System -> Guard.Persistent
        else -> Guard.Ok
    }

    /**
     * What "Close background apps" closes: apps that may be closed, sitting in the background or cached, and not a
     * game or emulator ([games]): closing one of those can lose a game that isn't saved. Running apps (playing
     * music, a download in front of you) stay.
     */
    fun bulkClose(apps: List<AppMemory>, games: Set<String>, self: String, inputs: Set<String>, home: String?): List<AppMemory> =
        apps.filter { a ->
            guard(a, self, inputs, home) == Guard.Ok && a.pkg !in games && (a.state == ProcState.Background || a.state == ProcState.Cached)
        }

    // --- Pace --------------------------------------------------------------------------------------------------

    /**
     * How often the page reads /proc/meminfo for its graph: about once a second while someone is using Tandem,
     * nothing once it has settled (IdleBudget.kt): the graph holds, and wakes with the next press.
     */
    fun samplePeriodMs(stage: IdleBudget.Stage): Long? = when (stage) {
        IdleBudget.Stage.Active, IdleBudget.Stage.Calm, IdleBudget.Stage.Slow -> 1000L
        IdleBudget.Stage.Settled, IdleBudget.Stage.Resting -> null
    }

    /** How often the list of apps is asked for (a Shizuku call): every few seconds in use, never once settled. */
    fun listPeriodMs(stage: IdleBudget.Stage): Long? = when (stage) {
        IdleBudget.Stage.Active, IdleBudget.Stage.Calm -> 3000L
        IdleBudget.Stage.Slow -> 6000L
        IdleBudget.Stage.Settled, IdleBudget.Stage.Resting -> null
    }
}

/** The last [capacity] samples of used memory (0..1), oldest first, for the live graph. */
class MemoryHistory(val capacity: Int = 60) {
    private val values = FloatArray(capacity)
    private var start = 0
    var size = 0
        private set

    fun add(v: Float) {
        val at = (start + size) % capacity
        values[at] = v.coerceIn(0f, 1f)
        if (size < capacity) size++ else start = (start + 1) % capacity
    }

    operator fun get(i: Int): Float = values[(start + i) % capacity]

    fun toList(): List<Float> = List(size) { get(it) }

    fun clear() { start = 0; size = 0 }
}
