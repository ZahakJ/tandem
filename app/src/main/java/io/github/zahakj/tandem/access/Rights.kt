package io.github.zahakj.tandem.access

import java.io.File

/**
 * That the helper (Helper.kt) let go of root. The maker's service starts everything as root; what Tandem needs is what
 * Android's own shell user may do, so a small program of Tandem's (src/access/letgo.c) becomes that user for good before
 * any of this runs: groups, group, user, every capability (also the ones a program started later could get back), and
 * "no new privileges". Here is read back, from the kernel and for every thread, that nothing was kept; the helper ends
 * when a single thing isn't as it should be.
 */
internal object Rights {
    const val SHELL = 2000
    /**
     * The shell user's groups that Tandem's commands need (the same list is in letgo.c): input, log (only for
     * src/access/watch.c; Rules.kt lets nothing else read it), sdcard_rw, sdcard_r, ext_data_rw, ext_obb_rw,
     * readproc, uhid (the controller helper).
     */
    val GROUPS = intArrayOf(1004, 1007, 1015, 1028, 1078, 1079, 3009, 3011)

    /** The root part's one group: without it Android hides every process of others, and whose one is couldn't be told. */
    const val READPROC = 3009

    /** What the root part keeps: other apps' files (owner, mode) and signals, by capability number. */
    private val KEPT = setOf(0 /* chown */, 1 /* dac_override */, 2 /* dac_read_search */, 3 /* fowner */, 4 /* fsetid */, 5 /* kill */)
    val KEPT_MASK = KEPT.fold(0L) { m, c -> m or (1L shl c) }

    /** What is wrong with this program's rights, on any of its threads; null when they are as they should be. */
    fun wrong(toShell: Boolean): String? {
        val threads = File("/proc/self/task").listFiles().orEmpty()
        if (threads.isEmpty()) return "no threads to read"
        val me = android.os.Process.myPid().toString()
        var own = false
        for (t in threads) {
            // A thread may end while it is looked at.
            val status = try { File(t, "status").readText() } catch (e: java.io.IOException) { if (t.exists()) return "unread" else continue }
            wrong(status, toShell)?.let { return it }
            if (t.name == me) own = true
        }
        // The first thread lives as long as the program: without its answer, nothing was read at all.
        return if (own) null else "unread"
    }

    /** What isn't as it should be in one thread's /proc status text; null when all is. Plain, for tests. */
    fun wrong(status: String, toShell: Boolean): String? {
        val said = status.lineSequence().mapNotNull { l -> l.indexOf(':').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1).trim() } }.toMap()
        fun ids(key: String) = said[key]?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }?.map { it.toIntOrNull() }
        fun caps(key: String) = said[key]?.toULongOrNull(16)?.toLong()
        if (said["NoNewPrivs"] != "1") return "NoNewPrivs"
        if (toShell) {
            for (key in listOf("Uid", "Gid")) if (ids(key) != List(4) { SHELL }) return key
            if (ids("Groups")?.toSet() != GROUPS.toSet()) return "Groups"
            for (key in listOf("CapInh", "CapPrm", "CapEff", "CapBnd", "CapAmb")) if (caps(key) != 0L) return key
        } else {
            for (key in listOf("Uid", "Gid")) if (ids(key) != List(4) { 0 }) return key
            if (ids("Groups") != listOf(READPROC)) return "Groups"
            for (key in listOf("CapInh", "CapPrm", "CapEff", "CapBnd", "CapAmb")) { val c = caps(key) ?: return key; if (c and KEPT_MASK.inv() != 0L) return key }
        }
        return null
    }
}
