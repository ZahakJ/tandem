package io.github.zahakj.tandem.data

/*
 * The trophies as a cabinet: a shelf for each game with its own, from the one list data/Feats.kt makes. Which shelf
 * comes first, what stands on it, what is within reach, what a list under a tab holds and how much of a long row
 * shows are all decided here. Nothing in this file draws or reads a store, so all of it is tested on its own.
 */

/** The order of the games. */
enum class ShelvesBy(val id: String) { Played("played"), Earned("earned"), Nearest("nearest") }

/** What the list of one game shows. */
enum class ShelfTab { Closest, All, Missable, Earned }

/** One game's trophies: the earned ones first, the newest of them last, then what is left with the likeliest first. */
class TrophyShelf(val key: String, val from: FeatFrom, val game: String?, val title: String, val feats: List<Feat>) {
    val total: Int = feats.size
    val earned: Int = feats.count { it.earned }
    val left: Int get() = total - earned
    val done: Boolean get() = total > 0 && left == 0

    /** Where somebody opening this shelf looks first: what comes next, or the newest of a finished one. */
    val start: Int = if (earned < total) earned else (total - 1).coerceAtLeast(0)

    val next: Feat? get() = feats.getOrNull(earned)

    /** What its list can be kept to. Only RetroAchievements says what can be missed: elsewhere nothing asks for it. */
    val tabs: List<ShelfTab> = ShelfTab.entries.filter { it != ShelfTab.Missable || from == FeatFrom.Retro }

    fun tab(t: ShelfTab): List<Feat> = when (t) {
        ShelfTab.Closest -> feats.subList(earned, total)
        ShelfTab.Earned -> feats.subList(0, earned).asReversed()
        ShelfTab.All -> tab(ShelfTab.Earned) + tab(ShelfTab.Closest)
        ShelfTab.Missable -> feats.filter { it.missable && !it.earned }
    }
}

/** What of a row shows: [count] from [first] on, with [before] and [after] more to either side, each said in a place of its own. */
data class RowPart(val first: Int, val count: Int, val before: Int, val after: Int) {
    /** The places taken, the two that say how many more among them. */
    val slots: Int get() = count + (if (before > 0) 1 else 0) + (if (after > 0) 1 else 0)

    /** Which place item [i] stands in. */
    fun slot(i: Int): Int = i - first + if (before > 0) 1 else 0
}

/** The whole cabinet, made once when what it is made from changes. */
class CabinetData(val shelves: List<TrophyShelf>, val reach: List<Feat>, val latest: List<Feat>, val closest: List<Feat>) {
    val earned: Int = shelves.sumOf { it.earned }
    val total: Int = shelves.sumOf { it.total }
    val games: Int = shelves.count { it.game != null }

    companion object { val None = CabinetData(emptyList(), emptyList(), emptyList(), emptyList()) }
}

object Cabinet {
    /** Half of the players of a game have it: it comes sooner or later. */
    const val COMMON = 50

    /** The likeliest next first: what most players have, then the game's own order. */
    private val likeliest = compareByDescending<Feat> { share(it) }

    private fun share(f: Feat): Float = if (f.players > 0) f.holders.toFloat() / f.players else -1f

    /**
     * Within reach, and only by what is known: the last few of a game, or one that half the players of a game already
     * begun have. Neither service says how far along a single achievement is, so nothing here claims it.
     */
    fun reachable(f: Feat): Boolean = when {
        f.earned || f.secret -> false
        f.game == null -> Feats.near(f)
        f.left == f.inGame -> false
        else -> f.left <= Feats.NEAR_LEFT || (Feats.percent(f) ?: 0) >= COMMON
    }

    /** [all] (keys unique, see [Feats.unique]) as shelves. [played]: when each game was last played, by its key. */
    fun shelves(all: List<Feat>, by: ShelvesBy, played: Map<String, Long>, own: String): List<TrophyShelf> {
        val games = all.filter { it.game != null }.groupBy { it.from to it.game!! }.map { (k, v) ->
            shelf("${k.first}:${k.second}", k.first, k.second, v.first().gameTitle, v)
        }
        val byName = compareBy<TrophyShelf>({ it.title.lowercase() }, { it.key })
        val recent = compareByDescending<TrophyShelf> { played[it.game] ?: 0L }
        val order = when (by) {
            ShelvesBy.Played -> recent.then(byName)
            ShelvesBy.Earned -> compareByDescending<TrophyShelf> { it.earned }.then(recent).then(byName)
            // Nothing left is not near, it is there: those come last. Not begun is as far as it gets.
            ShelvesBy.Nearest -> compareBy<TrophyShelf> { if (it.done) 2 else if (it.earned == 0) 1 else 0 }.thenBy { it.left }.then(recent).then(byName)
        }
        // Tandem's own stand at the end, whatever the order.
        val tandem = all.filter { it.game == null }
        return games.sortedWith(order) + if (tandem.isEmpty()) emptyList() else listOf(shelf("tandem", FeatFrom.Tandem, null, own, tandem))
    }

    private fun shelf(key: String, from: FeatFrom, game: String?, title: String, feats: List<Feat>): TrophyShelf {
        val (earned, left) = feats.partition { it.earned }
        val next = if (game == null) compareByDescending<Feat> { it.progress } else likeliest
        return TrophyShelf(key, from, game, title, earned.sortedBy { it.earnedAt } + left.sortedWith(next))
    }

    /** The nearest of each game, nearest first: those within reach, one for a game. */
    fun reach(shelves: List<TrophyShelf>): List<Feat> = shelves.mapNotNull { s -> s.feats.subList(s.earned, s.total).firstOrNull { reachable(it) } }
        .sortedWith(compareBy<Feat> { if (it.game != null && it.left <= Feats.NEAR_LEFT) it.left else Feats.NEAR_LEFT + 1 }.thenByDescending { share(it) }.thenBy { it.title.lowercase() })

    /** The nearest one of every game there is something left in, games begun first. */
    fun closest(shelves: List<TrophyShelf>): List<Feat> {
        val near = reach(shelves)
        val from = near.mapTo(HashSet()) { it.key }
        val had = near.mapTo(HashSet()) { it.from to it.game }
        val rest = shelves.filter { it.game != null && (it.from to it.game) !in had }.mapNotNull { it.next }
            .sortedByDescending { it.progress }
        val own = shelves.filter { it.game == null }.flatMap { s -> s.tab(ShelfTab.Closest).filter { it.key !in from } }
        return near + (rest + own).sortedByDescending { it.progress }
    }

    /** What was earned, the newest first; without a day it can't be placed and stays out. */
    fun latest(shelves: List<TrophyShelf>): List<Feat> = shelves.flatMap { s -> s.feats.filter { it.earned && it.earnedAt > 0 } }
        .sortedWith(compareByDescending<Feat> { it.earnedAt }.thenBy { it.title.lowercase() })

    fun of(all: List<Feat>, by: ShelvesBy, played: Map<String, Long>, own: String): CabinetData {
        val s = shelves(all, by, played, own)
        return CabinetData(s, reach(s), latest(s), closest(s))
    }

    /** Those of [all] from [from]; all of them for null, and where that service has none (signed out, turned off). */
    fun from(all: List<Feat>, from: FeatFrom?): List<Feat> = if (from == null) all else all.filter { it.from == from }.ifEmpty { all }

    /**
     * What of [total] shows in [slots] places with [at] among it. All of it when it fits. Else page by page, so the row
     * stands still while the highlight goes along it, and wherever more follows a place says how many.
     */
    fun part(total: Int, at: Int, slots: Int): RowPart {
        if (total <= slots) return RowPart(0, total, 0, 0)
        val room = slots.coerceAtLeast(3)
        val i = at.coerceIn(0, total - 1)
        val end = room - 1
        val mid = room - 2
        return when {
            i < end -> RowPart(0, end, 0, total - end)
            i >= total - end -> RowPart(total - end, end, total - end, 0)
            else -> { val first = end + (i - end) / mid * mid; RowPart(first, mid, first, total - first - mid) }
        }
    }
}
