package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.data.CrashNotes.Companion.cutAt

/**
 * One time a process of Tandem ended, as Android remembers it (ActivityManager.getHistoricalProcessExitReasons).
 * [frames] is where it was, for a freeze or a crash outside Kotlin: only names of functions and libraries.
 */
class Exit(
    val time: Long, val process: String, val reason: Int, val status: Int, val importance: Int,
    val pssMb: Long, val rssMb: Long, val description: String?, val frames: List<String> = emptyList(),
) {
    companion object {
        const val CRASH = 4
        const val NATIVE = 5
        const val ANR = 6

        fun reasonName(r: Int) = when (r) {
            1 -> "ended itself"; 2 -> "signal"; 3 -> "low memory"; CRASH -> "crash"; NATIVE -> "native crash"; ANR -> "not responding"
            7 -> "could not start"; 8 -> "permission change"; 9 -> "too much used"; 10 -> "closed by the player"; 11 -> "user stopped"
            12 -> "what it needed ended"; 13 -> "other"; 14 -> "frozen"; 15 -> "package changed"; 16 -> "updated"
            else -> "unknown"
        }

        private val LIB = Regex("""^\s*(?:native: )?#(\d+) pc ([0-9a-f]+)\s+(\S+)(?: \((?!BuildId)([^\s()]+(?:\([^()]*\))?[^\s()]*)\))?.*$""")

        /** The main thread's part of Android's text about a freeze: where it stood, without folders or build ids. */
        fun mainThread(text: Sequence<String>, max: Int = 45): List<String> =
            text.dropWhile { !it.startsWith("\"main\"") }.takeWhile { it.isNotBlank() }.drop(1)
                .mapNotNull { l ->
                    LIB.find(l)?.let { m -> "  #${m.groupValues[1]} ${lib(m.groupValues[3])} ${m.groupValues[4]}".trimEnd() }
                        ?: l.trim().takeIf { it.startsWith("at ") || it.startsWith("- ") }?.let { "  $it" }
                }.take(max).toList()

        private fun lib(path: String) = path.substringAfterLast('/').substringAfterLast('!')

        /**
         * The crashed thread's functions out of Android's record of a native crash (its tombstone, a protocol buffer).
         * What else it holds, memory and open files among it, is never looked at.
         */
        fun tombstone(b: ByteArray, max: Int = 32): List<String> {
            var tid = 0L
            val threads = ArrayList<Pair<Long, Proto>>()
            Proto(b, 0, b.size).each { field, n, sub ->
                if (field == 6 && sub == null) tid = n
                if (field == 16 && sub != null) {
                    var id = 0L
                    var thread: Proto? = null
                    sub.each { f, v, s -> if (f == 1 && s == null) id = v; if (f == 2 && s != null) thread = s }
                    thread?.let { threads += id to it }
                }
            }
            val out = ArrayList<String>()
            threads.firstOrNull { it.first == tid }?.second?.each { f, _, frame ->
                if (f == 4 && frame != null && out.size < max) {
                    var name = ""
                    var file = ""
                    var off = 0L
                    var pc = 0L
                    frame.each { k, v, s -> when (k) { 1 -> pc = v; 4 -> name = s?.text().orEmpty(); 5 -> off = v; 6 -> file = s?.text().orEmpty() } }
                    out += "  #%02d %s %s".format(out.size, lib(file), if (name.isEmpty()) java.lang.Long.toHexString(pc) else "$name+$off")
                }
            }
            return out
        }

        /** Just enough of a protocol buffer's reader. */
        private class Proto(val b: ByteArray, val from: Int, val to: Int) {
            fun text() = String(b, from, to - from)
            fun each(seen: (field: Int, number: Long, sub: Proto?) -> Unit) {
                var at = from
                fun varint(): Long {
                    var r = 0L
                    var shift = 0
                    while (at < to && shift < 64) { val c = b[at++].toInt(); r = r or ((c and 0x7F).toLong() shl shift); if (c >= 0) return r; shift += 7 }
                    throw IllegalArgumentException("cut off")
                }
                while (at < to) {
                    val key = varint()
                    val field = (key ushr 3).toInt()
                    when ((key and 7).toInt()) {
                        0 -> seen(field, varint(), null)
                        1 -> at += 8
                        2 -> { val n = varint(); require(n in 0..(to - at).toLong()); seen(field, 0, Proto(b, at, at + n.toInt())); at += n.toInt() }
                        5 -> at += 4
                        else -> throw IllegalArgumentException("not a protocol buffer")
                    }
                }
            }
        }
    }
}

/** crashes.txt of a bug report: the notes Tandem made itself, then how Android says its processes ended. Redacted. */
object CrashReport {
    /** Another app in Android's own words about an exit. */
    private val PACKAGE = Regex("""\b(?!io\.github\.zahakj\.tandem\b|android\.|com\.android\.|androidx\.|java\.|kotlin)[a-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+""")

    fun text(notes: List<CrashNotes.Note>, exits: List<Exit>?, r: Redactor, date: (Long) -> String): String = buildString {
        appendLine("Crashes Tandem noted:") // tx-ok: a file for developers, always English
        if (notes.isEmpty()) appendLine("  none")
        for (n in notes) { appendLine(); appendLine(date(n.time)); n.text.lineSequence().forEach { appendLine(CrashNotes.shown(it, r)) } }
        appendLine()
        appendLine("How Android says Tandem ended lately:")
        if (exits == null) appendLine("  Android gave no answer") else if (exits.isEmpty()) appendLine("  nothing known")
        for (e in exits.orEmpty()) {
            appendLine("${date(e.time)}  ${e.process}: ${Exit.reasonName(e.reason)} (${e.reason}), status ${e.status}, importance ${e.importance}, ${e.pssMb} MB (${e.rssMb} MB resident)" +
                e.description?.lineSequence()?.first()?.takeIf { it.isNotBlank() }?.let { ", " + PACKAGE.replace(r.crash(it), "<app>").cutAt(200) }.orEmpty())
            // Frames from Android hold no text of Tandem's: long names of functions would only be taken for keys.
            for (f in e.frames) appendLine(if (f.startsWith("  #")) f else r.line(f))
        }
    }
}
