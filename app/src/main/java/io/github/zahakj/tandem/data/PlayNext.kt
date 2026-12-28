package io.github.zahakj.tandem.data

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/*
 * Play next: what to play now, for each length of time there is. Worked out on the device from what Tandem already
 * knows; pure Kotlin, no Android and no network. The page (PlayNextUi.kt) only draws what comes out of here.
 *
 * - Every length has a line of ideas of its own, and no game is in two of them: another length is another game.
 * - A game is said to fit a length only on proof ([PlayNext.fit]): its own sittings, or a known length and how far in.
 *   One proven not to fit is offered for it only when nothing else is left, the nearest first, and it says how long it
 *   is instead ([PlaySay.Closest]). Without proof its genre, system and story only move it up or down,
 *   and the page says that the length is not known.
 * - A reason is only ever built from the facts that prove it: no average without three sittings, no "left" without
 *   a known length, no "days ago" without a last play. With nothing to say, less is said.
 * - A game on your list is on your list, and never among the ideas as well. A game set aside with "Not now" stays away for a few days.
 *   Hidden games never take part.
 */

/**
 * A length of time to play. [sittings]: seconds of an average sitting that prove a game fits it. [story]: seconds left
 * of a main story that prove it can be finished in it; less than that is over too soon to fill it.
 */
enum class PlaySpan(val id: String, val sittings: IntRange, val story: IntRange) {
    Any("any", IntRange.EMPTY, IntRange.EMPTY),
    Short("short", 1..25 * 60, 1..30 * 60), Hours("hours", 25 * 60 + 1..2 * 3600, 30 * 60 + 1..2 * 3600), Evening("evening", 90 * 60..24 * 3600, 90 * 60..5 * 3600),
    Ten("ten", 1..15 * 60, 1..15 * 60), Half("half", 15 * 60 + 1..40 * 60, 15 * 60 + 1..40 * 60), Hour("hour", 40 * 60 + 1..90 * 60, 40 * 60 + 1..75 * 60);

    companion object {
        fun of(id: String?): PlaySpan = entries.firstOrNull { it.id == id } ?: Any
    }
}

/** The three lengths asked for. */
enum class PlayLengths(val id: String, val spans: List<PlaySpan>) {
    Evening("evening", listOf(PlaySpan.Short, PlaySpan.Hours, PlaySpan.Evening)), Short("short", listOf(PlaySpan.Ten, PlaySpan.Half, PlaySpan.Hour));

    companion object {
        fun of(id: String?): PlayLengths = entries.firstOrNull { it.id == id } ?: Evening
    }
}

/** Which games may be suggested. Your list is yours: it shows whatever this says. */
enum class PlayFrom(val id: String) {
    All("all"), Started("started"), Fresh("fresh");

    companion object {
        fun of(id: String?): PlayFrom = entries.firstOrNull { it.id == id } ?: All
    }
}

/** What a game is to you: one to carry on with, one nearly done, one never started, one finished (only on your list). */
enum class PlayKind { Carry, Near, Fresh, Done }

/** Whether a game fits a length: proven, proven not to, or nothing to prove it by. */
enum class PlayFit { Yes, No, Unknown }

/** A game as Play next sees it: the board's game and how many times it was started here ([plays]). */
data class PlayGame(val game: WeekGame, val plays: Int = 0) {
    val started: Boolean get() = game.playSeconds > 0 || plays > 0 || game.lastPlayed > 0
    /** Seconds of an average sitting; 0 until [PlayNext.SITTINGS] sittings have been counted. */
    val sitting: Int = if (plays >= PlayNext.SITTINGS && game.playSeconds > 0) (game.playSeconds / plays).toInt() else 0
    /** Seconds of the main story still to play; 0 when its length isn't known or there is nothing left to speak of. */
    val left: Int = if (game.ttbMain > 0 && game.gameStatus != GameStatus.Endless) (game.ttbMain - game.playSeconds).coerceAtLeast(0).toInt().let { if (it >= PlayNext.LEFT_LEAST) it else 0 } else 0
}

/** One reason: values only, worded by the page in the language of the moment. */
sealed interface PlaySay {
    /** Last played [days] calendar days ago (0: today). */
    data class Last(val days: Int) : PlaySay
    /** Started here, with no record of when. */
    data object Begun : PlaySay
    /** About [seconds] of the main story's [whole] left, by the game's stored length. */
    data class Left(val seconds: Int, val whole: Int) : PlaySay
    /** A sitting with this game runs about [seconds], over at least [PlayNext.SITTINGS] of them. */
    data class Sittings(val seconds: Int) : PlaySay
    /** [left] trophies short of all of them. */
    data class Trophies(val left: Int) : PlaySay
    /** Never started. */
    data object Unstarted : PlaySay
    /** Same series as [finished], which was finished. */
    data class Series(val finished: String) : PlaySay
    /** Same maker as [finished], which was finished. */
    data class Maker(val finished: String) : PlaySay
    /** Added [days] days ago (0: today). */
    data class Added(val days: Int) : PlaySay
    /** In the library since [since], and never started. */
    data class Waiting(val since: Long) : PlaySay
    /** The main story is about [seconds] long in all. */
    data class Whole(val seconds: Int) : PlaySay
    /** Fits no better than this, and nothing else does: about [seconds], [aTime] for a sitting or else for what is left of its story. */
    data class Closest(val seconds: Int, val aTime: Boolean) : PlaySay
    /** Finished. */
    data object Finished : PlaySay
}

/**
 * An idea: the game, what it is to you and up to two reasons, the more particular first ("Never started" before what
 * goes with it). [fits] and [misses]: the lengths it is proven to fit and proven not to. [known]: there is something to
 * go by at all. [off]: for the lengths it misses, by how many seconds. [played] and [whole] (seconds) are both set only when a length is known and not yet reached.
 */
data class PlayIdea(
    val key: String, val kind: PlayKind, val says: List<PlaySay>, val fits: Set<PlaySpan> = emptySet(), val misses: Set<PlaySpan> = emptySet(),
    val known: Boolean = false, val played: Long = 0, val whole: Int = 0, val off: Map<PlaySpan, Int> = emptyMap(),
) {
    fun fit(span: PlaySpan): PlayFit = if (span in fits) PlayFit.Yes else if (span in misses) PlayFit.No else PlayFit.Unknown
    /** The reason that tells this idea from the next. */
    val lead: PlaySay? get() = says.firstOrNull { it != PlaySay.Unstarted && it !is PlaySay.Last } ?: says.firstOrNull()
}

/** Why a length (or the whole page) has no idea. */
enum class PlayNote {
    /** No game in the library (that may be shown). */
    NoGames,
    /** Every game left is proven not to fit this length, or the choices leave none. */
    NothingFits,
    /** The other lengths have the games there are. */
    NoMore,
    /** Every game that could be one is on your list already. */
    OnList,
    /** Every idea was set aside for now. */
    AllSetAside,
}

/**
 * Everything Play next shows at once. [lines]: the ideas for each length, the first of them in its window; no game is
 * in two. [any]: the best ideas whatever the length. [listed]: the games of your own list, by key. [notes]: why a
 * length has none. [learning]: no game has been played often enough yet to know how long you play it.
 */
class PlayBoard(
    val spans: List<PlaySpan>, val lines: Map<PlaySpan, List<PlayIdea>>, val any: List<PlayIdea>, val listed: Map<String, PlayIdea>,
    private val notes: Map<PlaySpan, PlayNote>, val learning: Boolean,
) {
    fun line(span: PlaySpan): List<PlayIdea> = if (span == PlaySpan.Any) any else lines[span].orEmpty()
    fun lead(span: PlaySpan): PlayIdea? = line(span).firstOrNull()
    fun note(span: PlaySpan): PlayNote? = notes[span]

    /** The ideas under your list, for [span]: its own line first, then the others, and those that don't fit it last, the nearest first. Never a game on your list. */
    fun ideas(span: PlaySpan): List<PlayIdea> =
        (line(span) + any).distinctBy { it.key }.let { all -> if (span == PlaySpan.Any) all else all.sortedBy { it.off[span] ?: 0 } }

    companion object {
        val Empty = PlayBoard(PlayLengths.Evening.spans, emptyMap(), emptyList(), emptyMap(), (PlaySpan.entries).associateWith { PlayNote.NoGames }, true)
    }
}

object PlayNext {
    const val DAY = 86_400_000L
    private const val MINUTE = 60
    private const val HOUR = 3600

    /** Sittings counted before an average is said. */
    const val SITTINGS = 3
    /** Days a game stays away after "Not now". */
    const val NOT_NOW_DAYS = 3
    /** Ideas whatever the length, and for each length. */
    const val MOST = 12
    const val EACH = 5
    /** "Left" is said from this much; below it the game is as good as done. */
    const val LEFT_LEAST = 20 * MINUTE
    /** Nearly done: no more than this left, and at least half of it played. */
    const val NEAR_MOST = 3 * HOUR
    /** "Trophies left" is said up to this many. */
    const val TROPHIES_NEAR = 5
    /** "Added" is said for this many days. */
    const val ADDED_DAYS = 14
    /** "In your library since" is said from this many days. */
    const val WAITING_DAYS = 30

    /** Whole calendar days from [then] to [now] in [zone]: 0 the same day, 1 the day before, whatever the hours. */
    fun daysBetween(then: Long, now: Long, zone: ZoneId): Int {
        val a = Instant.ofEpochMilli(then).atZone(zone).toLocalDate()
        val b = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(a, b).toInt().coerceAtLeast(0)
    }

    /** "Not now" on [key] at [now]: away until [NOT_NOW_DAYS] later. Entries that have run out are dropped. */
    fun setAside(notNow: Map<String, Long>, key: String, now: Long): Map<String, Long> =
        notNow.filterValues { it > now } + (key to now + NOT_NOW_DAYS * DAY)

    // ------------------------------------------------------------------------------------------- what suits a time

    /**
     * Whether [p] fits [span], and how that is known. Its own sittings decide. Without them, what is left of its story:
     * that can be finished in the time, or is over too soon for it; a longer story says nothing about one sitting.
     */
    fun fit(p: PlayGame, span: PlaySpan): PlayFit = when {
        span == PlaySpan.Any -> PlayFit.Unknown
        p.sitting > 0 -> if (p.sitting in span.sittings) PlayFit.Yes else PlayFit.No
        p.left <= 0 || p.left > span.story.last -> PlayFit.Unknown
        p.left in span.story -> PlayFit.Yes
        else -> PlayFit.No
    }

    /** By how many seconds [p], proven not to fit [span], misses it. */
    private fun off(p: PlayGame, span: PlaySpan): Int {
        val (long, fits) = if (p.sitting > 0) p.sitting to span.sittings else p.left to span.story
        return if (long < fits.first) fits.first - long else (long - fits.last).coerceAtLeast(1)
    }

    /** For a game with nothing proven: how well its genre, system and story suit [span], from -1 to 1. A guess, never said. */
    internal fun suits(p: PlayGame, span: PlaySpan): Double =
        if (span == PlaySpan.Any) 0.0 else (0.7 * byStory(p.left, span) + 0.5 * byKind(p.game, span)).coerceIn(-1.0, 1.0)

    private fun byStory(s: Int, span: PlaySpan): Double = when {
        s <= 0 -> 0.0
        span == PlaySpan.Short || span == PlaySpan.Ten || span == PlaySpan.Half -> if (s <= HOUR) 0.4 else if (s <= 3 * HOUR) 0.0 else if (s <= 10 * HOUR) -0.3 else -0.8
        span == PlaySpan.Hours || span == PlaySpan.Hour -> if (s <= 3 * HOUR) 0.5 else if (s <= 10 * HOUR) 0.2 else -0.1
        else -> if (s <= 6 * HOUR) 0.8 else 0.5
    }

    // Genre buckets (Genres.kt) that are mostly played in short goes, in those or for an hour or two, for an hour or two, and at length.
    private val QUICK_KINDS = setOf("puzzle", "shooter", "fighting", "beatemup", "rhythm", "party", "board")
    private val EITHER_KINDS = setOf("sports", "racing")
    private val MIDDLE_KINDS = setOf("platformer", "action", "roguelike", "metroidvania", "stealth", "horror", "adventure", "sandbox")
    private val LONG_KINDS = setOf("rpg", "strategy", "visualnovel", "simulation")

    // Systems made for a few minutes at a time (handhelds of old, arcades, the first consoles), and for the sofa.
    private val QUICK_SYSTEMS = setOf(
        "gb", "gbc", "gba", "gamegear", "ngp", "ngpc", "wonderswan", "wonderswancolor", "pokemini", "gameandwatch", "atarilynx", "megaduck", "supervision",
        "j2me", "ngage", "pico8", "tic80", "wasm4", "lowresnx", "arduboy", "chip8", "arcade", "neogeo", "naomi", "atomiswave", "model3", "stv",
        "atari2600", "atari5200", "atari7800", "colecovision", "intellivision", "vectrex", "channelf", "odyssey2", "vc4000", "arcadia", "sg1000",
    )
    private val SOFA_SYSTEMS = setOf("gc", "wii", "wiiu", "switch", "switch2", "ps2", "ps3", "ps4", "xbox", "xbox360", "dreamcast", "windows")

    private fun byKind(g: WeekGame, span: PlaySpan): Double {
        val kinds = g.buckets.mapNotNull { b ->
            when (b) {
                in QUICK_KINDS -> of(span, 1.0, 0.1, -0.7)
                in EITHER_KINDS -> of(span, 0.6, 0.5, -0.4)
                in MIDDLE_KINDS -> of(span, -0.2, 0.6, 0.2)
                in LONG_KINDS -> of(span, -1.0, 0.1, 1.0)
                else -> null
            }
        }
        val system = when (g.platform) {
            in QUICK_SYSTEMS -> of(span, 0.8, 0.0, -0.5)
            in SOFA_SYSTEMS -> of(span, -0.3, 0.2, 0.4)
            else -> 0.0
        }
        return if (kinds.isEmpty()) system else 0.7 * kinds.average() + 0.3 * system
    }

    private fun of(span: PlaySpan, short: Double, hours: Double, evening: Double) = when (span) {
        PlaySpan.Short, PlaySpan.Ten, PlaySpan.Half -> short
        PlaySpan.Hours, PlaySpan.Hour -> hours
        PlaySpan.Evening -> evening
        PlaySpan.Any -> 0.0
    }

    // ------------------------------------------------------------------------------------------- the board

    /** A game with its idea and how it ranks whatever the time. */
    private class Cand(val game: PlayGame, val idea: PlayIdea, val score: Double)

    /** Below this a game with nothing proven doesn't suit the time, and leads only when nothing else does. */
    private const val SUITS_LEAST = -0.1

    /**
     * The whole page. [games]: the library; [list]: your own list's game keys, in order; [notNow]: games set aside and
     * until when; [notForMe]: games never to suggest.
     */
    fun board(
        games: List<PlayGame>, now: Long, zone: ZoneId, lengths: PlayLengths = PlayLengths.Evening, from: PlayFrom = PlayFrom.All,
        list: List<String> = emptyList(), notNow: Map<String, Long> = emptyMap(), notForMe: Set<String> = emptySet(),
    ): PlayBoard {
        val spans = lengths.spans
        val visible = games.filter { !it.game.hidden }
        // Finished games, newest first: what "same series" and "same maker" point back to.
        val finished = visible.filter { it.game.beaten }.sortedWith(compareByDescending<PlayGame> { maxOf(it.game.finishedAt, it.game.statusAt) }.thenBy { it.game.key })
        val bySeries = HashMap<String, PlayGame>()
        val byMaker = HashMap<String, PlayGame>()
        for (f in finished) { f.game.series?.let { bySeries.putIfAbsent(it, f) }; f.game.studio?.let { byMaker.putIfAbsent(it, f) } }

        fun idea(p: PlayGame, kind: PlayKind, says: List<PlaySay>): PlayIdea {
            val by = spans.groupBy { fit(p, it) }
            val bar = p.started && p.left > 0
            return PlayIdea(
                p.game.key, kind, says.take(2), by[PlayFit.Yes].orEmpty().toSet(), by[PlayFit.No].orEmpty().toSet(),
                known = p.sitting > 0 || p.left > 0, played = if (bar) p.game.playSeconds else 0, whole = if (bar) p.game.ttbMain else 0,
                off = by[PlayFit.No].orEmpty().associateWith { off(p, it) },
            )
        }

        fun carry(p: PlayGame): Cand {
            val g = p.game
            val days = if (g.lastPlayed > 0) daysBetween(g.lastPlayed, now, zone) else null
            val near = p.left in 1..NEAR_MOST && g.playSeconds * 2 >= g.ttbMain
            val trophies = if (g.achEarned >= 0 && g.achTotal > 0) g.achTotal - g.achEarned else 0
            val what = when {
                // Nearly done says why; otherwise how long you play it comes first, being about you.
                near -> PlaySay.Left(p.left, g.ttbMain)
                p.sitting >= 5 * MINUTE -> PlaySay.Sittings(p.sitting)
                p.left > 0 -> PlaySay.Left(p.left, g.ttbMain)
                trophies in 1..TROPHIES_NEAR -> PlaySay.Trophies(trophies)
                else -> null
            }
            var score = 100.0 - (days ?: 90).coerceAtMost(90)
            if (g.gameStatus == GameStatus.Playing) score += 15
            if (near) score += 10
            return Cand(p, idea(p, if (near) PlayKind.Near else PlayKind.Carry, listOfNotNull(what, days?.let { PlaySay.Last(it) }).ifEmpty { listOf(PlaySay.Begun) }), score)
        }

        fun fresh(p: PlayGame): Cand {
            val g = p.game
            val series = if (bySeries.isEmpty()) null else g.series?.let { bySeries[it] }
            val maker = g.studio?.let { byMaker[it] }
            val added = if (g.firstSeen > 0) daysBetween(g.firstSeen, now, zone) else null
            val whole = if (p.left > 0) PlaySay.Whole(p.left) else null
            val (why, bonus) = when {
                series != null -> PlaySay.Series(series.game.title) to 30.0
                maker != null -> PlaySay.Maker(maker.game.title) to 25.0
                added != null && added <= ADDED_DAYS -> (whole ?: PlaySay.Added(added)) to 20.0
                added != null && added >= WAITING_DAYS -> (whole ?: PlaySay.Waiting(g.firstSeen)) to 10.0
                else -> whole to 0.0
            }
            var score = bonus + 30.0 * (g.rating ?: 0.5f).coerceIn(0f, 1f) + (if (g.favorite) 10 else 0) + (if (g.gameStatus == GameStatus.Backlog) 5 else 0)
            return Cand(p, idea(p, PlayKind.Fresh, listOfNotNull(PlaySay.Unstarted, why)), score)
        }

        fun cand(p: PlayGame) = if (p.started) carry(p) else fresh(p)
        val byKey = visible.associateBy { it.game.key }
        val listed = LinkedHashMap<String, PlayIdea>()
        for (k in list) byKey[k]?.let { p -> listed[k] = if (p.game.beaten) idea(p, PlayKind.Done, listOf(PlaySay.Finished)) else cand(p).idea }

        val aside = notNow.filterValues { it > now }.keys
        val queued = list.toSet()
        val pool = visible.filter {
            it.game.key !in queued && it.game.key !in notForMe && !it.game.beaten && it.game.gameStatus != GameStatus.Shelved &&
                when (from) { PlayFrom.All -> true; PlayFrom.Started -> it.started; PlayFrom.Fresh -> !it.started }
        }
        val open = pool.filter { it.game.key !in aside }.map(::cand).sortedWith(compareByDescending<Cand> { it.score }.thenBy { it.idea.key })

        val lines = nearest(spans, open, share(spans, open))
        // Whatever the length: the best to carry on with and the best never started, in turn.
        val (fresh, begun) = open.partition { it.idea.kind == PlayKind.Fresh }
        val any = ArrayList<PlayIdea>()
        for (i in 0 until MOST) { begun.getOrNull(i)?.let { any += it.idea }; fresh.getOrNull(i)?.let { any += it.idea } }
        val notes = (spans + PlaySpan.Any).associateWith { s ->
            when {
                (if (s == PlaySpan.Any) any else lines.getValue(s)).isNotEmpty() -> null
                visible.isEmpty() -> PlayNote.NoGames
                open.isEmpty() -> if (pool.isNotEmpty()) PlayNote.AllSetAside else if (listed.isNotEmpty()) PlayNote.OnList else PlayNote.NothingFits
                open.any { it.idea.fit(s) != PlayFit.No } -> PlayNote.NoMore
                else -> PlayNote.NothingFits
            }
        }
        return PlayBoard(
            spans, lines, apart(any.take(MOST)), listed, notes.mapNotNull { (s, n) -> n?.let { s to it } }.toMap(), learning = visible.none { it.sitting > 0 },
        )
    }

    /**
     * Deals [open] (best first) out to [spans], a game to each in turn, so no game is in two lines. Each turn fills as
     * many lengths as it can; among the ways to do that it takes the one with the most proven fits, then the best games.
     * After the first turn only games that fit, or at least suit, are dealt: a line may be shorter than another.
     */
    private fun share(spans: List<PlaySpan>, open: List<Cand>): Map<PlaySpan, List<PlayIdea>> {
        class Way(val cand: Cand, val rank: Int, val score: Double)
        val ways = spans.map { s ->
            open.mapNotNull { c ->
                when (c.idea.fit(s)) {
                    PlayFit.No -> null
                    PlayFit.Yes -> Way(c, 0, c.score)
                    PlayFit.Unknown -> suits(c.game, s).let { Way(c, if (it >= SUITS_LEAST) 1 else 2, c.score / 2 + 50 * it) }
                }
            }.sortedWith(compareBy<Way> { it.rank }.thenByDescending { it.score }.thenBy { it.cand.idea.key })
        }
        val out = spans.associateWith { ArrayList<PlayIdea>() }
        val taken = HashSet<String>()
        for (turn in 0 until EACH) {
            // As many to choose from as there are lengths: one of them is always left.
            val tops = ways.map { w -> w.asSequence().filter { it.cand.idea.key !in taken && (turn == 0 || it.rank < 2) }.take(spans.size).toList() }
            var best: List<Way?> = emptyList()
            var bestWorth: Triple<Int, Int, Double>? = null
            fun give(i: Int, got: List<Way?>) {
                if (i == spans.size) {
                    val full = got.filterNotNull()
                    val worth = Triple(full.size, -full.sumOf { it.rank }, full.sumOf { it.score })
                    if (bestWorth == null || compareValuesBy(worth, bestWorth!!, { it.first }, { it.second }, { it.third }) > 0) { bestWorth = worth; best = got }
                    return
                }
                for (w in tops[i]) if (got.none { it?.cand === w.cand }) give(i + 1, got + w)
                give(i + 1, got + null)
            }
            give(0, emptyList())
            if (best.all { it == null }) break
            best.forEachIndexed { i, w -> if (w != null) { out.getValue(spans[i]) += w.cand.idea; taken += w.cand.idea.key } }
        }
        return out
    }

    /**
     * [lines] with the nearest games in the lengths that nothing fits: such a length says what comes closest rather than
     * stand empty. The first of another length stays there, so no game leads two; one from further down its line may come.
     */
    private fun nearest(spans: List<PlaySpan>, open: List<Cand>, lines: Map<PlaySpan, List<PlayIdea>>): Map<PlaySpan, List<PlayIdea>> {
        val out = LinkedHashMap(lines)
        for (s in spans) {
            if (out.getValue(s).isNotEmpty()) continue
            val leads = out.values.mapNotNull { it.firstOrNull()?.key }
            val near = open.filter { it.idea.fit(s) == PlayFit.No && it.idea.key !in leads }.sortedBy { it.idea.off[s] ?: 0 }
            val first = near.firstOrNull() ?: continue
            for ((other, line) in out.entries.toList()) out[other] = line.filter { it.key != first.idea.key }
            val taken = out.values.flatten().map { it.key }.toSet()
            val how = first.game.let { if (it.sitting > 0) PlaySay.Closest(it.sitting, true) else PlaySay.Closest(it.left, false) }
            out[s] = listOf(first.telling(how)) + near.drop(1).filter { it.idea.key !in taken }.take(EACH - 1).map { it.telling(length(it.game)) }
        }
        return out
    }

    /** How long [p] is, by what proves it: its sittings, or else what is left of its story. */
    private fun length(p: PlayGame): PlaySay = when {
        p.sitting > 0 -> PlaySay.Sittings(p.sitting)
        p.game.playSeconds > 0 -> PlaySay.Left(p.left, p.game.ttbMain)
        else -> PlaySay.Whole(p.left)
    }

    /** The idea saying [how] long it is, first unless it says so already: one that doesn't fit never passes for one that does. */
    private fun Cand.telling(how: PlaySay): PlayIdea =
        if (how in idea.says) idea else idea.copy(says = (listOf(how) + idea.says.filter { it !is PlaySay.Sittings && it !is PlaySay.Left && it !is PlaySay.Whole }).take(2))

    /** [ideas] with no two in a row leading with the same kind of reason, while another is left to put between them. */
    internal fun apart(ideas: List<PlayIdea>): List<PlayIdea> {
        val out = ideas.toMutableList()
        for (i in 1 until out.size) {
            val before = out[i - 1].lead?.let { it::class }
            if (out[i].lead?.let { it::class } != before) continue
            val j = (i + 1 until out.size).firstOrNull { out[it].lead?.let { l -> l::class } != before } ?: continue
            out.add(i, out.removeAt(j))
        }
        return out
    }
}
