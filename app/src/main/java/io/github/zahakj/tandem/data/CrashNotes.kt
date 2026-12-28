package io.github.zahakj.tandem.data

import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The last few times something went so wrong that Tandem closed, for the bug report the player may save (BugReport.kt):
 * one small file in Tandem's private storage with [SLOTS] places of [SLOT] bytes, the oldest written over. Nothing is
 * sent. What a crash says may name a game, so the file is read only through [Redactor.crash]. That can't run while Tandem
 * closes, so more of a message is kept ([KEPT]) than a report shows ([SHOWN]): it is cleaned first and cut after. Where
 * a message has to end here already, the word it ends in goes too, or the first part of a key would pass for a word.
 *
 * The room is taken when Tandem starts: at the end there may be no memory left to ask for.
 */
class CrashNotes(private val file: File, private val version: String, private val clock: () -> Long = System::currentTimeMillis) {
    private val out = ByteArray(SLOT)
    private val head = ByteArray(DIGITS)
    private var at = 0
    private val busy = AtomicBoolean(false)

    /** Notes [e], then does what was done before ([earlier]), whatever becomes of the note. */
    fun handler(earlier: Thread.UncaughtExceptionHandler?) = Thread.UncaughtExceptionHandler { t, e ->
        try { note(t, e) } catch (_: Throwable) { } finally { earlier?.uncaughtException(t, e) }
    }

    internal fun note(t: Thread, e: Throwable) {
        // Two threads at once: the first is the one that counts.
        if (!busy.compareAndSet(false, true)) return
        try {
            at = 0
            // As much of it as there is memory for.
            try { write(t, e) } catch (_: Throwable) { }
            while (at < SLOT) out[at++] = '\n'.code.toByte()
            save()
        } finally { busy.set(false) }
    }

    private fun write(t: Thread, e: Throwable) {
        number(clock(), DIGITS)
        put("\nTandem "); put(version); put(", thread "); put(t.name, 60)
        val r = Runtime.getRuntime()
        put(", memory "); number((r.totalMemory() - r.freeMemory()) shr 20); put(" of "); number(r.maxMemory() shr 20); put(" MB\n")
        var x: Throwable? = e
        var depth = 0
        while (x != null && depth < CAUSES) {
            if (depth > 0) put("Caused by: ")
            put(x.javaClass.name)
            // Its first line: the rest may be a whole answer of a server.
            x.message?.let { put(": "); message(it) }
            put("\n")
            val next = x.cause?.takeIf { it !== x }
            val frames = x.stackTrace
            var i = 0
            // What it began with says the most: the ones around it leave it room.
            while (i < frames.size && i < (if (next != null) 8 else 40) && at < SLOT) {
                val f = frames[i++]
                put("  at "); put(f.className); put("."); put(f.methodName); put("("); put(f.fileName ?: "?"); put(":"); number(f.lineNumber.toLong().coerceAtLeast(0)); put(")\n")
            }
            x = next
            depth++
        }
    }

    private fun byte(b: Int) { if (at < SLOT) out[at++] = b.toByte() }

    /** The first line of [s], without a word that was cut. */
    private fun message(s: String) {
        val from = at
        if (put(s, KEPT, line = true) && at < SLOT) return
        while (at > from && out[at - 1] != ' '.code.toByte() && out[at - 1] != '\t'.code.toByte()) at--
        put(CUT)
    }

    /** [s] as UTF-8 without making anything new; false when [max] cut it. */
    private fun put(s: String, max: Int = 200, line: Boolean = false): Boolean {
        var i = 0
        while (i < s.length) {
            val c = s[i++].code
            if (line && (c == 10 || c == 13)) return true
            if (i > max) return false
            when {
                c < 0x80 -> byte(c)
                c < 0x800 -> { byte(0xC0 or (c shr 6)); byte(0x80 or (c and 0x3F)) }
                c in 0xD800..0xDFFF -> byte('?'.code)
                else -> { byte(0xE0 or (c shr 12)); byte(0x80 or (c shr 6 and 0x3F)); byte(0x80 or (c and 0x3F)) }
            }
        }
        return true
    }

    private fun number(n: Long, width: Int = 1) {
        var d = 1L
        var w = 1
        while (w < width || n / d >= 10) { d *= 10; w++ }
        while (d > 0) { byte('0'.code + (n / d % 10).toInt()); d /= 10 }
    }

    /** Over the oldest. */
    private fun save() {
        RandomAccessFile(file, "rw").use { f ->
            var slot = 0
            var oldest = Long.MAX_VALUE
            for (i in 0 until SLOTS) {
                f.seek(i.toLong() * SLOT)
                var time = 0L
                if (f.read(head) == DIGITS) for (b in head) time = if (b in 48..57) time * 10 + (b - 48) else 0
                if (time < oldest) { oldest = time; slot = i }
            }
            f.seek(slot.toLong() * SLOT)
            f.write(out)
        }
    }

    /** One note: when, and what it says. */
    class Note(val time: Long, val text: String)

    companion object {
        const val SLOTS = 3
        const val SLOT = 4096
        private const val DIGITS = 13
        private const val CAUSES = 4
        /** Letters of a message kept in the file. */
        private const val KEPT = 480
        /** Letters of it in a report. Notes from 0.16 and before end after as many, in the middle of a word or not. */
        private const val SHOWN = 240
        private const val CUT = "..."

        /** A message's line: what kind of error, and its words. */
        private val SAID = Regex("""^((?:Caused by: )?[^\s:]+: )(.*)$""")

        /** [line] of a note for the report: cleaned whole, then cut. */
        fun shown(line: String, r: Redactor): String {
            val (kind, words) = SAID.find(line)?.destructured ?: return r.crash(line)
            return r.crash(kind + if (words.length == SHOWN) words.withoutLastWord() else words).cutAt(kind.length + SHOWN)
        }

        /** At most [max] letters of it, and no half word. */
        fun String.cutAt(max: Int): String = if (length <= max) this else take(max).withoutLastWord()

        private fun String.withoutLastWord() = dropLastWhile { !it.isWhitespace() } + CUT

        /** What [file] holds, newest first; whatever is not a note is left out. */
        fun read(file: File): List<Note> {
            if (!file.isFile) return emptyList()
            val all = file.inputStream().use { i -> ByteArray(SLOTS * SLOT).let { b -> var n = 0; while (n < b.size) { val r = i.read(b, n, b.size - n); if (r < 0) break; n += r }; b.copyOf(n) } }
            return (0 until SLOTS).mapNotNull { i ->
                if (i * SLOT >= all.size) return@mapNotNull null
                val whole = String(all, i * SLOT, minOf(SLOT, all.size - i * SLOT))
                // Full to the last byte: it ends wherever that was.
                val s = if (whole.endsWith('\n')) whole else whole.withoutLastWord()
                val time = s.take(DIGITS).toLongOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                Note(time, s.drop(DIGITS).trim())
            }.sortedByDescending { it.time }
        }
    }
}
