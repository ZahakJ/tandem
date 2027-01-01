package io.github.zahakj.tandem.ui

/**
 * Work waiting to be read in the background, one batch of at most [most] at a time. [add] while a batch is out only
 * queues it (the same [K] twice keeps the latest); when the batch is [start]ed's `done`, the next starts. However often it
 * is asked, at most one batch runs and the waiting list holds each key once.
 *
 * What a screen is waiting for ([add] with soon, [sooner]) goes before the rest, in the next batch: with one batch of a
 * whole library, a cover just saved had to wait for thousands of others, and its old picture stood there meanwhile.
 *
 * Not thread-safe: [add] and `done` run on one thread (CoverArts: the main thread).
 */
internal class ReadQueue<K, T>(private val most: Int = Int.MAX_VALUE, private val start: (batch: List<T>, done: () -> Unit) -> Unit) {
    private val first = LinkedHashMap<K, T>()
    private val waiting = LinkedHashMap<K, T>()
    private var running = false

    /** Items waiting for the next batches. */
    val size: Int get() = first.size + waiting.size

    /** True while a batch is being read. */
    val busy: Boolean get() = running

    fun add(key: K, item: T, soon: Boolean = false) {
        val ahead = first.remove(key) != null
        waiting.remove(key)
        (if (soon || ahead) first else waiting)[key] = item
        pump()
    }

    /** Somebody waits for [key] now. */
    fun sooner(key: K) { waiting.remove(key)?.let { first[key] = it } }

    private fun take(from: LinkedHashMap<K, T>, to: ArrayList<T>) {
        val each = from.entries.iterator()
        while (to.size < most && each.hasNext()) { to += each.next().value; each.remove() }
    }

    private fun pump() {
        if (running || size == 0) return
        running = true
        val batch = ArrayList<T>()
        take(first, batch)
        take(waiting, batch)
        var finished = false
        start(batch) {
            if (!finished) {
                finished = true
                running = false
                pump()
            }
        }
    }
}
