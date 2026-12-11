package io.github.zahakj.tandem.data

/**
 * The Gallery's picks while selecting several screenshots (GalleryApp.kt): plain sets of file paths, so the rules
 * (one at a time, a run, all of them) are the same whatever the grid shows.
 */
object ShotPicks {
    /** This one in or out. */
    fun toggle(picked: Set<String>, key: String): Set<String> = if (key in picked) picked - key else picked + key

    /**
     * Everything from [anchor] (the last one picked by hand) to [to], both ends included, in the order the grid shows
     * them, added to what is already picked. With no anchor on the screen it picks just [to].
     */
    fun range(order: List<String>, picked: Set<String>, anchor: String?, to: String): Set<String> {
        val end = order.indexOf(to)
        if (end < 0) return picked
        val start = anchor?.let(order::indexOf)?.takeIf { it >= 0 } ?: end
        return picked + order.subList(minOf(start, end), maxOf(start, end) + 1)
    }

    /** Every one shown picked; or, when they all are already, none of them (what is picked elsewhere stays). */
    fun all(order: List<String>, picked: Set<String>): Set<String> =
        if (order.isNotEmpty() && picked.containsAll(order)) picked - order.toSet() else picked + order

    /** Whether [all] would now take them off rather than pick them. */
    fun allPicked(order: List<String>, picked: Set<String>): Boolean = order.isNotEmpty() && picked.containsAll(order)

    /** The picks that still exist (a scan can drop deleted files): what the counter counts and Delete deletes. */
    fun present(picked: Set<String>, existing: Collection<String>): Set<String> {
        val here = existing as? Set<String> ?: existing.toHashSet()
        return picked.filterTo(LinkedHashSet()) { it in here }
    }
}
