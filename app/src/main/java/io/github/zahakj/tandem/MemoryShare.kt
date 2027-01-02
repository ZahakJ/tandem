package io.github.zahakj.tandem

/*
 * What each process really takes, for System › Memory and the "biggest" lists. Most of an app's memory (Android's own
 * code and pictures, mainly) is shared with every other app: `ps` counts it in full for each, so its sizes add up to
 * far more than the device has. Android's own count (PSS) gives every process its part of what it shares.
 *
 * It is asked for with `dumpsys meminfo -c --oom`, which wakes no app and reads only each process's totals (0.3 to 0.8 s
 * measured; 0.8 to 2.2 s without --oom, 6 s with -s, which asks every app). Once at opening, then seldom ([due]); in
 * between, the sizes follow `ps` ([now]). No Android here (MemoryShareTest); SystemProbe.kt does the asking.
 */

/** `dumpsys meminfo -c --oom`: each process's PSS in kB, swapped memory counted whole, and what all swap takes in memory. */
class MeminfoDump(val pss: Map<Int, Long>, val swapHeldKb: Long?)

/** One measuring: what each process took then ([kb]), next to what `ps` said at that moment. */
class MemoryShares(private val parts: Map<Int, Part>, val at: Long) {
    class Part(val name: String, val rssKb: Long, val kb: Long)

    /** What a kB of `ps` is worth, all in all: for a process that wasn't there yet. */
    private val worth = parts.values.sumOf { it.rssKb }.let { rss -> if (rss > 0) (parts.values.sumOf { it.kb }.toDouble() / rss).coerceIn(0.0, 1.0) else 0.0 }

    private fun of(p: ProcLine) = parts[p.pid]?.takeIf { it.name == p.name }

    /** [ps] with every process's share as it is now: as measured, grown or shrunk as `ps` says it has. */
    fun now(ps: List<ProcLine>): List<ProcLine> = ps.map { p ->
        val was = of(p)
        p.copy(fairKb = if (was != null) (was.kb * (p.rssKb.toDouble() / was.rssKb)).toLong() else (p.rssKb * worth).toLong())
    }

    /** Whether to measure again at [now]: after a minute, or sooner when a lot has come or changed since. */
    fun due(ps: List<ProcLine>, now: Long): Boolean {
        val age = now - at
        if (age !in 0 until EVERY_MS) return true
        return age >= SOON_MS && ps.sumOf { p -> of(p)?.let { kotlin.math.abs(p.rssKb - it.rssKb) } ?: p.rssKb } > LOT_KB
    }

    companion object {
        const val EVERY_MS = 60_000L
        const val SOON_MS = 10_000L
        private const val LOT_KB = 200 * 1024L
        /**
         * Whether to measure at [now], the [last] good one known or not: when it is due, or wasn't tried since somebody [asked].
         * After one that [failed] only a minute after it was [tried], whatever was known before.
         */
        fun wanted(last: MemoryShares?, ps: List<ProcLine>, now: Long, tried: Long, failed: Boolean, asked: Long): Boolean = when {
            asked > tried -> true
            failed && now - tried < EVERY_MS -> false
            else -> last?.due(ps, now) ?: true
        }

        /** What swapped memory takes, packed, where Android doesn't say: about a third. */
        private const val PACKED = 0.33

        // proc,<state>,<name>,<pid>,<kB>[,<swap kB or N/A>],<a|e>   (a name may hold a comma)
        private val proc = Regex("""^proc,[^,]*,.*?,(\d+),(\d+),(?:\d+|N/A)?,?[ae]$""")

        /** Null when it isn't such a dump. Since Android 11 every process is listed twice, by RSS and then by PSS: the last counts. */
        fun parse(out: String): MeminfoDump? {
            val pss = HashMap<Int, Long>()
            var held: Long? = null
            for (raw in out.lineSequence()) {
                val l = raw.trim()
                if (l.startsWith("zram,")) held = l.split(',').getOrNull(1)?.toLongOrNull()
                val m = proc.find(l) ?: continue
                pss[m.groupValues[1].toIntOrNull() ?: continue] = m.groupValues[2].toLongOrNull() ?: continue
            }
            return if (pss.size < 3) null else MeminfoDump(pss, held)
        }

        /** "/proc/123/status:VmSwap:     3868 kB", by pid, in kB. */
        fun parseSwap(out: String): Map<Int, Long> = Regex("""/proc/(\d+)/status:VmSwap:\s+(\d+) kB""").findAll(out)
            .mapNotNull { m -> (m.groupValues[1].toIntOrNull() ?: return@mapNotNull null) to (m.groupValues[2].toLongOrNull() ?: return@mapNotNull null) }.toMap()

        /** How much of a swapped kB still takes memory: it is kept packed there (or is on the storage, and takes none). */
        fun packed(swapHeldKb: Long?, mem: MemInfo?): Double {
            val out = (mem?.swapUsed ?: 0) / 1024
            return if (out <= 0) 1.0 else if (swapHeldKb == null) PACKED else (swapHeldKb.toDouble() / out).coerceIn(0.0, 1.0)
        }

        /**
         * The shares of [dump], next to what [ps] says of the same moment. Swapped memory counts for everyone as what it
         * takes packed. [swap] counts memory several processes share for each of them, so it is brought down to what is
         * swapped in all; where it can't be read, everybody gives the same part.
         */
        fun of(dump: MeminfoDump, swap: Map<Int, Long>, mem: MemInfo?, ps: List<ProcLine>, at: Long): MemoryShares {
            val out = (mem?.swapUsed ?: 0) / 1024
            val saved = 1 - packed(dump.swapHeldKb, mem)
            val listed = swap.values.sum()
            val part = if (listed > 0) minOf(1.0, out.toDouble() / listed) else 0.0
            val all = dump.pss.values.sum()
            val same = if (listed > 0 || all <= 0) 0.0 else (out * saved / all).coerceIn(0.0, 1.0)
            return MemoryShares(ps.mapNotNull { p ->
                val pss = dump.pss[p.pid] ?: return@mapNotNull null
                val swapped = minOf(pss.toDouble(), (swap[p.pid] ?: 0) * part)
                p.pid to Part(p.name, p.rssKb, (pss - swapped * saved - pss * same).toLong().coerceAtLeast(0))
            }.toMap(), at)
        }

        /**
         * [apps] and one more for what is in use and no process has ([MemoryMap.KERNEL]: the kernel, its drivers, what it
         * keeps back), largest first: together exactly what the device uses. Files an app reads are its share and yet
         * count as free (Android can drop them): where that would make it more than is used, all give the same part.
         */
        fun fit(apps: List<AppMemory>, mem: MemInfo?): List<AppMemory> {
            if (mem == null || apps.any { it.share == null }) return apps
            val all = apps.sumOf { it.share ?: 0 }
            val room = (mem.used - mem.kernel).coerceAtLeast(0)
            val fitted = if (all <= room) apps else apps.map { a ->
                a.copy(processes = a.processes.map { it.copy(fairKb = (it.fairKb!! * (room.toDouble() / all)).toLong()) })
            }
            val rest = (mem.used - fitted.sumOf { it.share ?: 0 }) / 1024
            val kernel = AppMemory(MemoryMap.KERNEL, listOf(ProcLine(0, 0, 0, "kernel", rest)), ProcState.System, 0)
            return (if (rest > 0) fitted + kernel else fitted).sortedWith(MemoryMap.largestFirst)
        }
    }
}
