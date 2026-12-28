package io.github.zahakj.tandem.data

import java.io.File
import java.util.Locale

/**
 * The last few times something on the home was drawn at another size than it has (ui/SizeWatch.kt), for the bug report the
 * player may save (BugReport.kt): one small file in Tandem's private storage. Nothing is sent, and no note names a game, an
 * app, a file, a folder, a theme or a person: they are made of numbers and of Tandem's own words only.
 */
class SizeNotes(private val file: File) {
    /** Adds [text], the oldest going when there are more than [KEEP]; blocking. */
    @Synchronized fun add(text: String) {
        val fresh = File(file.path + ".new")
        fresh.writeText((read() + text.trim().take(LONGEST)).takeLast(KEEP).joinToString(BETWEEN))
        if (!fresh.renameTo(file)) { file.delete(); fresh.renameTo(file) }
    }

    /** What is kept, the oldest first. */
    @Synchronized fun read(): List<String> =
        if (!file.isFile) emptyList() else file.readText().split(BETWEEN).map { it.trim() }.filter { it.isNotEmpty() }

    companion object {
        const val KEEP = 10
        const val LONGEST = 4000
        private const val BETWEEN = "\n====\n"
    }
}

/** The last [KEEP] things that happened to the home, each with when: two plain arrays, nothing made anew. */
class SizeSteps(private val clock: () -> Long) {
    private val what = arrayOfNulls<String>(KEEP)
    private val at = LongArray(KEEP)
    private var next = 0

    /** [step] is one of Tandem's own words, never a name. */
    fun add(step: String) {
        // Two copies of the home tell of the same thing in the same moment.
        val last = (next + KEEP - 1) % KEEP
        if (what[last] == step && clock() - at[last] < SAME) return
        what[next] = step
        at[next] = clock()
        next = (next + 1) % KEEP
    }

    /** "an app opens above, 0.4 s, back in front, 12.0 s": the oldest first, with the seconds to the one after it, and to now. */
    fun text(): String {
        val now = clock()
        val order = (0 until KEEP).map { (next + it) % KEEP }.filter { what[it] != null }
        return order.withIndex().joinToString(", ") { (n, i) ->
            "${what[i]}, " + String.format(Locale.ROOT, "%.1f s", ((order.getOrNull(n + 1)?.let { at[it] } ?: now) - at[i]) / 1000f)
        }
    }

    companion object { const val KEEP = 20; const val SAME = 100L }
}
