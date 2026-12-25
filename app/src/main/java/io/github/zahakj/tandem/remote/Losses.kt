package io.github.zahakj.tandem.remote

/**
 * Tells games that were deleted on the PC from games that are only out of reach: its drive unplugged or not there yet,
 * while the PC itself answers. A share says the same of both (nothing there, or a folder that is empty), so it goes by
 * how much is missing at once:
 *
 * - nothing is left at all, a whole system's folder is empty or gone, a folder that held [FEW] games or more holds none,
 *   or a quarter of all games (and at least [FEW]) went together: out of reach. They stay in the list, marked;
 * - anything less was deleted, and leaves the list.
 *
 * What stays out of reach for [STANDS_MS], on a PC that answers all the while, was deleted after all. The person can
 * say so at once ([PcGames.letGo]). When a file is back, however long it was away, it keeps the day it was first seen.
 */
object Losses {
    const val FEW = 4
    const val STANDS_MS = 7L * 24 * 60 * 60_000
    /** Days kept for files that aren't there. */
    private const val MOST_DAYS = 20_000

    /** [now], with what of [before] is only out of reach. [games]: the paths of [before]'s games, files or folders. */
    fun keep(before: RemoteListing, now: RemoteListing, games: Set<String>, at: Long): RemoteListing {
        val have = HashSet<String>(now.files.size * 2)
        now.files.mapTo(have) { it.path }
        val known = before.files.associateBy { it.path }
        // A file with the name and size of one that is gone was moved.
        val new = now.files.filter { it.path !in known }.mapTo(HashSet()) { it.name to it.size }
        val lost = before.files.filter { it.path !in have && (it.name to it.size) !in new }
        val away = if (lost.isEmpty() || !outOfReach(lost, now, games)) emptyMap()
        else lost.associate { it.path to (before.away[it.path] ?: at) }.filterValues { at - it < STANDS_MS }
        val stay = lost.filter { it.path in away }

        val added = HashMap<String, Long>()
        for (f in now.files) {
            val day = before.added[f.path]
            // 0: here since the first look, though it was gone for a while.
            if (day != null) { if (day > 0 || f.path in before.gone) added[f.path] = day } else if (f.path !in known) added[f.path] = at
        }
        val gone = HashMap<String, Long>()
        for (f in before.files) if (f.path !in have) (before.added[f.path] ?: 0L).let { if (f.path in away) { if (it > 0) added[f.path] = it } else if (gone.size < MOST_DAYS) gone[f.path] = it }
        for ((p, d) in before.gone) if (p !in have && p !in away && gone.size < MOST_DAYS) gone.putIfAbsent(p, d)
        for ((p, d) in before.gone) if (p in have) { if (d > 0) added[p] = d else added.remove(p) }

        return RemoteListing(
            now.files + stay, now.folders,
            now.playlists + before.playlists.filterKeys { it in away }, now.details + stay(before, away), now.skipped, added, away = away, gone = gone,
        )
    }

    private fun stay(before: RemoteListing, away: Map<String, Long>): Map<String, RemoteDetails> {
        if (away.isEmpty() || before.details.isEmpty()) return emptyMap()
        val at = HashSet<String>()
        for (p in away.keys) { at += p; var d = p.substringBeforeLast('/', ""); while (d.isNotEmpty() && at.add(d)) d = d.substringBeforeLast('/', "") }
        return before.details.filterKeys { it in at }
    }

    private fun outOfReach(lost: List<RemoteFile>, now: RemoteListing, games: Set<String>): Boolean {
        if (now.files.isEmpty()) return true
        val left = folders(now.files.map { it.path })
        val paths = lost.mapTo(HashSet()) { it.path }
        val under = folders(paths)
        val missing = games.filter { it in paths || (it in under && it !in left) }
        if (missing.isEmpty()) return false
        if (missing.size >= maxOf(FEW, (games.size + 3) / 4)) return true
        val held = HashMap<String, Int>()
        for (g in missing) { var d = g.substringBeforeLast('/', ""); while (d.isNotEmpty()) { held.merge(d, 1, Int::plus); d = d.substringBeforeLast('/', "") } }
        return held.any { (dir, n) -> dir !in left && ('/' !in dir || n >= FEW) }
    }

    /** Every folder with one of [paths] somewhere in it. */
    private fun folders(paths: Collection<String>): Set<String> {
        val out = HashSet<String>()
        for (p in paths) { var d = p.substringBeforeLast('/', ""); while (d.isNotEmpty() && out.add(d)) d = d.substringBeforeLast('/', "") }
        return out
    }
}
