package io.github.zahakj.tandem.data

/**
 * The names of one folder's pictures, to be looked through by name, title and words. A system has up to 12 000 in each
 * of its three folders, and a scrape goes through every system of the library: so besides the names themselves only
 * numbers are kept (the hash of each title and word, with the place of its name), a fifth of what the titles and words
 * would take. A name found by its hash is checked against the name itself.
 */
internal class PictureNames(list: List<String>) {
    /** Sorted: hosts list the same names in another order, and equals keep this one. */
    private val names: Array<String> = list.toSortedSet().toTypedArray()
    private val titles = LongArray(names.size)
    private val words: LongArray
    private val counts = ByteArray(names.size)

    init {
        var all = LongArray(names.size * 6 + 16)
        var n = 0
        names.forEachIndexed { i, name ->
            val tokens = Match.tokens(name)
            titles[i] = entry(tokens.joinToString(" "), i)
            val own = tokens.toSet()
            counts[i] = own.size.coerceAtMost(Byte.MAX_VALUE.toInt()).toByte()
            if (n + own.size > all.size) all = all.copyOf(maxOf(all.size * 2, n + own.size))
            for (w in own) all[n++] = entry(w, i)
        }
        titles.sort()
        words = all.copyOf(n).apply { sort() }
    }

    val size: Int get() = names.size

    operator fun contains(name: String): Boolean = names.binarySearch(name) >= 0

    /** The names whose title has the [key] of [Match.key], in order. */
    fun titled(key: String): List<String> = ArrayList<String>().also { out ->
        places(titles, key) { i -> if (Match.key(names[i]) == key) out += names[i] }
    }

    /** The names that share enough of [wanted]'s words, each with how much ([Match.similarity]), [least] or more. */
    fun near(wanted: Set<String>, least: Float): List<Pair<String, Float>> {
        val shared = HashMap<Int, Int>()
        for (w in wanted) places(words, w) { i -> shared[i] = (shared[i] ?: 0) + 1 }
        return shared.entries.filter { (i, n) -> 2f * n / (counts[i] + wanted.size) >= least }.map { it.key }.sorted().mapNotNull { i ->
            val own = Match.tokens(names[i]).toSet()
            val s = 2f * own.intersect(wanted).size / (own.size + wanted.size)
            if (s >= least) names[i] to s else null
        }
    }

    private fun entry(text: String, place: Int): Long = (text.hashCode().toLong() shl 32) or place.toLong()

    private inline fun places(of: LongArray, text: String, found: (Int) -> Unit) {
        val hash = text.hashCode()
        var at = of.binarySearch(entry(text, 0)).let { if (it < 0) -it - 1 else it }
        while (at < of.size && (of[at] shr 32).toInt() == hash) found((of[at++] and 0xFFFFFFFFL).toInt())
    }
}

/**
 * The lists a scrape has read, by "system/folder": the ones used last, at most [MOST] names in all. A library of every
 * system would else fill the app's memory with them, and a list let go of is read again from the disk ([onDisk]) if a
 * game still wants it. One that isn't there stays.
 */
internal class PictureListCache(private val most: Int = MOST, private val onDisk: (String) -> Boolean) {
    /** What a folder's list came to; null when no host has one. */
    class Known(val index: PictureNames?)

    private val lists = LinkedHashMap<String, Known>(16, 0.75f, true)

    /** The names held now. */
    val names: Int get() = synchronized(lists) { lists.values.sumOf { it.index?.size ?: 0 } }

    operator fun get(key: String): Known? = synchronized(lists) { lists[key] }

    operator fun set(key: String, known: Known): Unit = synchronized(lists) {
        lists[key] = known
        var held = names
        val oldest = lists.entries.iterator()
        while (held > most && oldest.hasNext()) {
            val (k, list) = oldest.next()
            val n = list.index?.size ?: 0
            if (n > 0 && k != key && onDisk(k)) { oldest.remove(); held -= n }
        }
    }

    companion object {
        /** The three lists of the biggest systems for each game worked on at once, about 15 MB. */
        const val MOST = 120_000
    }
}
