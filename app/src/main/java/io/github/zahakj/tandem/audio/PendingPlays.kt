package io.github.zahakj.tandem.audio

/**
 * Sounds asked for before their sample was ready. SoundPool loads samples asynchronously and silently drops a play
 * of one that hasn't finished loading, which is what happens in the first moments after Android recreates Tandem
 * (a game used the memory, say) and you press a button at once. A request waits here instead and plays when its
 * sample is ready, unless more than [maxAgeMs] went by: a late sound is worse than none. Pure, so it is unit tested.
 */
class PendingPlays<T>(private val maxAgeMs: Long = 700L, private val capacity: Int = 8) {
    private class Entry<T>(val item: T, val at: Long)

    private val entries = ArrayList<Entry<T>>()

    val size: Int get() = entries.size

    /** Keeps [item], asked for at [now]. The oldest goes when [capacity] is reached. */
    fun add(item: T, now: Long) {
        if (entries.size >= capacity) entries.removeAt(0)
        entries += Entry(item, now)
    }

    /**
     * Removes and returns, oldest first, each waiting item that [ready] says can play now, with how long it waited;
     * items that waited longer than [maxAgeMs] are dropped.
     */
    fun drain(now: Long, ready: (T) -> Boolean): List<Pair<T, Long>> {
        if (entries.isEmpty()) return emptyList()
        val out = ArrayList<Pair<T, Long>>()
        val it = entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            val waited = now - e.at
            when {
                waited > maxAgeMs -> it.remove()
                ready(e.item) -> { out += e.item to waited; it.remove() }
            }
        }
        return out
    }
}
