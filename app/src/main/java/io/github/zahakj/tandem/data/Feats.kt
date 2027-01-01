package io.github.zahakj.tandem.data

/*
 * What the games have to earn, in one list: the achievements of RetroAchievements and Steam, each with only what is
 * known of it, and the games they belong to. The Achievements page, the panels and the Journal draw from here; nothing
 * in this file draws or reads a store, so the order, the views and every number said are tested on their own.
 */

enum class FeatFrom { Retro, Steam }

/**
 * One achievement of [game]: how many of the game's [inGame] are still [left] (this one among them while it is locked),
 * how many of its [players] hold it ([holders]; [players] 0 when nobody said) and whether it [missable].
 */
data class Feat(
    val key: String,
    val from: FeatFrom,
    val title: String,
    val detail: String,
    val earned: Boolean,
    val earnedAt: Long = 0,
    val game: String,
    val gameTitle: String = "",
    val left: Int = 0,
    val inGame: Int = 0,
    val holders: Int = 0,
    val players: Int = 0,
    val missable: Boolean = false,
    val badge: String = "",
    /** The game hides what it is until it is earned. */
    val secret: Boolean = false,
    val points: Int = 0,
    /** Earned without save states and the like; null where the service knows no such thing. */
    val hardcore: Boolean? = null,
    /** Its place in the game's own order. */
    val place: Int = 0,
    /** A step of the game's story, or its end. */
    val story: Boolean = false,
) {
    /** How much of its game is done, 0..1; 1 for one that is earned. */
    val progress: Float get() = if (earned) 1f else if (inGame > 0) ((inGame - left).toFloat() / inGame).coerceIn(0f, 1f) else 0f
}

/** An achievement as its service gave it, before it is counted into its game. */
data class FeatItem(
    val id: String, val title: String, val detail: String, val earned: Boolean, val earnedAt: Long = 0, val holders: Int = 0, val missable: Boolean = false,
    val badge: String = "", val secret: Boolean = false, val points: Int = 0, val hardcore: Boolean? = null, val story: Boolean = false,
)

/** The order of the games. */
enum class FeatSort(val id: String) { Played("played"), Earned("earned"), Nearest("nearest"), Latest("latest") }

/** What the list of one game shows. */
enum class FeatView { Closest, All, Missable, Earned }

/** The order of one game's list. */
enum class FeatOrder { Likeliest, Rarest, Points, Own }

/** One game's achievements: the earned ones first, the newest of them last, then what is left with the likeliest first. */
class FeatGame(val key: String, val from: FeatFrom, val game: String, val title: String, val feats: List<Feat>) {
    val total: Int = feats.size
    val earned: Int = feats.count { it.earned }
    val left: Int get() = total - earned
    val done: Boolean get() = total > 0 && left == 0
    val part: Float get() = if (total == 0) 0f else earned.toFloat() / total

    /** The likeliest one to come next. One the game hides, or a step of its story, only when nothing else is left: its name would tell. */
    val next: Feat? get() = feats.subList(earned, total).let { l -> l.firstOrNull { !it.secret && !it.story } ?: l.firstOrNull { !it.secret } ?: l.firstOrNull() }

    /** The closest one that can be named beside how far the story is: a step still to come tells the story by its name. */
    val nextOutsideStory: Feat? = feats.subList(earned, total).firstOrNull { !it.story }

    /** Where the play page's row leads: the one it names, else the newest earned, never a step of the story still to come. */
    val landing: Feat? get() = nextOutsideStory ?: feats.getOrNull(earned - 1)

    /** When one was earned here last; 0: never, or nobody said. */
    val lastEarned: Long get() = feats.getOrNull(earned - 1)?.earnedAt ?: 0

    val points: Int get() = feats.sumOf { it.points }
    val pointsEarned: Int get() = feats.sumOf { if (it.earned) it.points else 0 }

    /** What its list can be kept to. Only RetroAchievements says what can be missed: elsewhere nothing asks for it. */
    val views: List<FeatView> = FeatView.entries.filter { it != FeatView.Missable || from == FeatFrom.Retro }

    fun view(v: FeatView, order: FeatOrder = FeatOrder.Likeliest): List<Feat> {
        val open = feats.subList(earned, total)
        val had = feats.subList(0, earned).asReversed()
        val some = when (v) {
            FeatView.Closest -> open
            FeatView.Earned -> had
            FeatView.All -> had + open
            FeatView.Missable -> open.filter { it.missable }
        }
        return when (order) {
            FeatOrder.Likeliest -> some
            FeatOrder.Rarest -> some.sortedWith(compareBy({ Feats.share(it).let { s -> if (s < 0) 2f else s } }, { it.place }))
            FeatOrder.Points -> some.sortedWith(compareBy({ -it.points }, { it.place }))
            FeatOrder.Own -> some.sortedBy { it.place }
        }
    }
}

/** All of the games, made once when what they are made from changes. */
class FeatGames(val games: List<FeatGame>) {
    val earned: Int = games.sumOf { it.earned }
    val total: Int = games.sumOf { it.total }

    /** Everything earned, the newest first; what nobody dated comes last. */
    val latest: List<Feat> by lazy { games.flatMap { g -> g.feats.subList(0, g.earned) }.sortedByDescending { it.earnedAt } }

    /** The next one of every game there is something left in, the nearest first. */
    val closest: List<Feat> by lazy { Feats.closest(games) }

    companion object { val None = FeatGames(emptyList()) }
}

object Feats {
    /** Three or fewer left in a game: "3 to go" says more than how many players have one. */
    const val NEAR_LEFT = 3

    /** Half of the players of a game have it: it comes sooner or later. */
    const val COMMON = 50

    /** Where in [latest] (newest first) another day begins; those without a date are a day of their own. */
    fun days(latest: List<Feat>, zone: java.time.ZoneId): List<Int> {
        fun day(f: Feat) = if (f.earnedAt > 0) JournalDays.dayOf(f.earnedAt, zone) else null
        return latest.indices.filter { it == 0 || day(latest[it]) != day(latest[it - 1]) }
    }

    fun share(f: Feat): Float = if (f.players > 0) f.holders.toFloat() / f.players else -1f

    /** The likeliest next first: what most players have, then the game's own order. */
    private val likeliest = compareByDescending<Feat> { share(it) }

    /**
     * How many of a hundred players hold [f], rounded down so it never says more than is so; 0 means fewer than one
     * in a hundred. Null when nobody said how many play, or nobody holds it.
     */
    fun percent(f: Feat): Int? {
        if (f.players <= 0 || f.holders <= 0) return null
        return (f.holders.toLong() * 100 / f.players).toInt().coerceAtMost(100)
    }

    /**
     * Within reach, and only by what is known: the last few of a game, or one that half the players of a game already
     * begun have. Neither service says how far along a single achievement is, so nothing here claims it.
     */
    fun reachable(f: Feat): Boolean = when {
        f.earned || f.secret -> false
        f.left == f.inGame -> false
        else -> f.left <= NEAR_LEFT || (percent(f) ?: 0) >= COMMON
    }

    /** One game's achievements as feats: each knows how many of the game's are left. */
    fun ofGame(from: FeatFrom, game: String, title: String, players: Int, items: List<FeatItem>): List<Feat> {
        val left = items.count { !it.earned }
        return items.mapIndexed { i, it ->
            Feat(
                key = "${if (from == FeatFrom.Steam) "s" else "r"}:$game:${it.id}", from = from, title = it.title, detail = it.detail, earned = it.earned, earnedAt = it.earnedAt,
                game = game, gameTitle = title, left = left, inGame = items.size, holders = it.holders.coerceAtLeast(0), players = players.coerceAtLeast(0),
                missable = it.missable, badge = it.badge, secret = it.secret, points = it.points, hardcore = it.hardcore, place = i, story = it.story,
            )
        }
    }

    /**
     * [all] with every key once: a list on screen throws on a key it has seen, and two achievements of a set with one
     * title at one second did crash the page. Whatever a service sends, a repeat gets a name of its own.
     */
    fun unique(all: List<Feat>): List<Feat> {
        val keys = io.github.zahakj.tandem.RaList.distinctKeys(all.map { it.key })
        return all.mapIndexed { i, f -> if (f.key == keys[i]) f else f.copy(key = keys[i]) }
    }

    fun keyOf(from: FeatFrom, game: String) = "$from:$game"

    /** [all] (keys unique, see [unique]) by game. [played]: when each game was last played, by its key. */
    fun games(all: List<Feat>, by: FeatSort = FeatSort.Played, played: Map<String, Long> = emptyMap()): FeatGames {
        val games = all.groupBy { it.from to it.game }.map { (k, v) ->
            val (earned, left) = v.partition { it.earned }
            FeatGame(keyOf(k.first, k.second), k.first, k.second, v.first().gameTitle, earned.sortedBy { it.earnedAt } + left.sortedWith(likeliest))
        }
        val byName = compareBy<FeatGame>({ it.title.lowercase() }, { it.key })
        val recent = compareByDescending<FeatGame> { played[it.game] ?: 0L }
        return FeatGames(games.sortedWith(when (by) {
            FeatSort.Played -> recent.then(byName)
            FeatSort.Earned -> compareByDescending<FeatGame> { it.earned }.then(recent).then(byName)
            // Nothing left is not near, it is there: those come last. Not begun is as far as it gets.
            FeatSort.Nearest -> compareBy<FeatGame> { if (it.done) 2 else if (it.earned == 0) 1 else 0 }.thenBy { it.left }.then(recent).then(byName)
            FeatSort.Latest -> compareByDescending<FeatGame> { it.lastEarned }.then(recent).then(byName)
        }))
    }

    /** The next one of each game: those within reach first, then by how much of the game is done. */
    fun closest(games: List<FeatGame>): List<Feat> {
        // A game may hide its likeliest one, or it is a step of the story: the first within reach that can be named speaks for it.
        val next = games.mapNotNull { g -> g.feats.subList(g.earned, g.total).let { l -> l.firstOrNull { reachable(it) && !it.story } ?: l.firstOrNull { !it.story } ?: l.firstOrNull() } }
        val (near, rest) = next.partition(::reachable)
        return near.sortedWith(compareBy<Feat> { if (it.left <= NEAR_LEFT) it.left else NEAR_LEFT + 1 }.thenByDescending { share(it) }.thenBy { it.title.lowercase() }) +
            rest.sortedByDescending { it.progress }
    }

    /** Those of [all] from [from]; all of them for null, and where that service has none (signed out, turned off). */
    fun from(all: List<Feat>, from: FeatFrom?): List<Feat> = if (from == null) all else all.filter { it.from == from }.ifEmpty { all }
}
