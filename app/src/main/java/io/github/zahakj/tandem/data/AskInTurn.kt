package io.github.zahakj.tandem.data

/**
 * Asks a service about one thing after another. One it has no answer for doesn't hold up those after it; [MISSES] in a
 * row are taken for no connection, and the rest waits for the next time. What went without an answer comes last then.
 */
class AskInTurn<T>(private val key: (T) -> String) {
    private val missed = LinkedHashSet<String>()

    /** [all] in the order to ask in. */
    fun order(all: List<T>): List<T> = all.sortedBy { key(it) in missed }

    /** [ask] says whether an answer came; [after]: one was asked about, the last of this run or not. */
    suspend fun run(all: List<T>, ask: suspend (T) -> Boolean, after: suspend (i: Int, last: Boolean) -> Unit) {
        var row = 0
        for ((i, one) in all.withIndex()) {
            if (ask(one)) { row = 0; missed -= key(one) } else { row++; missed += key(one) }
            val last = row >= MISSES || i == all.lastIndex
            after(i, last)
            if (last) return
        }
    }

    companion object { const val MISSES = 3 }
}
