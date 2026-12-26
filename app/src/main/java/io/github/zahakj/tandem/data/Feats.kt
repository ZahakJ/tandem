package io.github.zahakj.tandem.data

/*
 * Everything there is to earn, in one list: Tandem's own trophies and the achievements of RetroAchievements and
 * Steam, each with only what is known of it. The Trophies page draws from here; nothing in this file draws or
 * reads a store, so the order, the filters and every number said about a trophy are tested on their own.
 */

enum class FeatFrom { Tandem, Retro, Steam }

/** What the list shows: the closest to being earned, everything, what is still locked, what can be missed, the finished games. */
enum class FeatView { Closest, All, Locked, Missable, Finished }

/**
 * One thing to earn. A Tandem trophy has [have] of [goal] ([seconds]: both are play time; [best]: [have] is the best
 * so far, as with the longest sitting, not a sum that grows). A game's achievement has its [game], how many of the
 * game's [inGame] are still [left] (this one among them while it is locked), how many of its [players] hold it
 * ([holders]; [players] 0 when nobody said) and whether it [missable].
 */
data class Feat(
    val key: String,
    val from: FeatFrom,
    val title: String,
    val detail: String,
    val earned: Boolean,
    val earnedAt: Long = 0,
    val have: Long = 0,
    val goal: Long = 1,
    val seconds: Boolean = false,
    val best: Boolean = false,
    val tier: TrophyTier? = null,
    val game: String? = null,
    val gameTitle: String = "",
    val left: Int = 0,
    val inGame: Int = 0,
    val holders: Int = 0,
    val players: Int = 0,
    val missable: Boolean = false,
    val badge: String = "",
) {
    /** A finished game, kept as something earned: it is in no count of trophies and under the Finished view only. */
    val finished: Boolean get() = key.startsWith("f:")

    /** How far along, 0..1: a trophy by its count, an achievement by how much of its game is done. */
    val progress: Float
        get() = when {
            earned -> 1f
            game != null -> if (inGame > 0) ((inGame - left).toFloat() / inGame).coerceIn(0f, 1f) else 0f
            goal <= 0 -> 0f
            else -> (have.toFloat() / goal).coerceIn(0f, 1f)
        }
}

/** An achievement as its service gave it, before it is counted into its game. */
data class FeatItem(val id: String, val title: String, val detail: String, val earned: Boolean, val earnedAt: Long = 0, val holders: Int = 0, val missable: Boolean = false, val badge: String = "")

object Feats {
    /** "Within reach": four fifths of the way for a trophy, three or fewer left in a game. */
    const val NEAR_LEFT = 3
    private const val NEAR_NUM = 4
    private const val NEAR_DEN = 5

    /** Trophies that keep a best, not a sum: their distance is not "so much to go". */
    private val BEST = setOf("marathon", "devoted", "second-home", "week", "month", "monthly")

    fun near(f: Feat): Boolean = when {
        f.earned -> false
        f.game != null -> f.left in 1..NEAR_LEFT
        else -> f.goal > 0 && f.have * NEAR_DEN >= f.goal * NEAR_NUM
    }

    /** What is still missing of a counted trophy; 0 once earned. */
    fun toGo(f: Feat): Long = if (f.earned) 0 else (f.goal - f.have).coerceAtLeast(0)

    /**
     * How many of a hundred players hold [f], rounded down so it never says more than is so; 0 means fewer than one
     * in a hundred. Null when nobody said how many play, or nobody holds it.
     */
    fun percent(f: Feat): Int? {
        if (f.players <= 0 || f.holders <= 0) return null
        return (f.holders.toLong() * 100 / f.players).toInt().coerceAtMost(100)
    }

    /** Tandem's own trophies as feats, with the day each was first earned. [words]: a trophy's name and how to earn it. */
    fun tandem(trophies: List<Trophy>, facts: TrophyFacts, earnedAt: Map<String, Long>, words: (Trophy) -> Pair<String, String> = { it.title to it.detail }): List<Feat> = trophies.map { t ->
        val (title, detail) = words(t)
        Feat(
            key = "t:${t.id}", from = FeatFrom.Tandem, title = title, detail = detail, earned = t.earned(facts), earnedAt = earnedAt[t.id] ?: 0,
            have = t.have(facts).coerceIn(0L, t.goal), goal = t.goal, seconds = t.goal >= 3600, best = t.id in BEST, tier = t.tier,
        )
    }

    /** One game's achievements as feats: each knows how many of the game's are left. */
    fun ofGame(from: FeatFrom, game: String, title: String, players: Int, items: List<FeatItem>): List<Feat> {
        val left = items.count { !it.earned }
        return items.map {
            Feat(
                key = "${if (from == FeatFrom.Steam) "s" else "r"}:$game:${it.id}", from = from, title = it.title, detail = it.detail, earned = it.earned, earnedAt = it.earnedAt,
                have = if (it.earned) 1 else 0, game = game, gameTitle = title, left = left, inGame = items.size, holders = it.holders.coerceAtLeast(0), players = players.coerceAtLeast(0),
                missable = it.missable, badge = it.badge,
            )
        }
    }

    /** A finished game: [label] is its status in words, [at] the day it was finished (0 when nobody noted it). */
    fun finished(game: String, title: String, label: String, at: Long, completed: Boolean): Feat = Feat(
        key = "f:$game", from = FeatFrom.Tandem, title = title, detail = label, earned = true, earnedAt = at.coerceAtLeast(0), have = 1,
        tier = if (completed) TrophyTier.Platinum else TrophyTier.Gold, game = game,
    )

    private val closest = compareByDescending<Feat> { it.progress }.thenByDescending { it.missable }.thenByDescending { it.holders }.thenBy { it.title.lowercase() }

    /**
     * [all] as [view] shows it, from one source or ([from] null) from every one.
     * Closest: what is locked, nearest first, and of a game only the one most players hold, so one game with fifty
     * left does not fill the list. All: the earned ones, newest first, then the rest. Locked and Missable: all of
     * them, nearest first. Finished: the finished games from anywhere, the latest first, those without a day last.
     */
    fun list(all: List<Feat>, view: FeatView, from: FeatFrom?): List<Feat> {
        val mine = all.filter { !it.finished && (from == null || it.from == from) }
        return when (view) {
            FeatView.Closest -> {
                val locked = mine.filter { !it.earned }
                val perGame = locked.filter { it.game != null }.groupBy { it.from to it.game }.values.map { g -> g.sortedWith(closest).first() }
                (locked.filter { it.game == null } + perGame).sortedWith(closest)
            }
            FeatView.All -> mine.filter { it.earned }.sortedWith(compareByDescending<Feat> { it.earnedAt }.thenBy { it.title.lowercase() }) + mine.filter { !it.earned }.sortedWith(closest)
            FeatView.Locked -> mine.filter { !it.earned }.sortedWith(closest)
            FeatView.Missable -> mine.filter { !it.earned && it.missable }.sortedWith(closest)
            FeatView.Finished -> all.filter { it.finished }.sortedWith(compareByDescending<Feat> { it.earnedAt }.thenBy { it.title.lowercase() })
        }
    }

    /** Games with every achievement earned, by source and game key. */
    fun crowned(all: List<Feat>): Set<String> = all.filter { it.game != null && !it.finished }.groupBy { it.game!! }.filterValues { g -> g.isNotEmpty() && g.all { it.earned } }.keys
}
