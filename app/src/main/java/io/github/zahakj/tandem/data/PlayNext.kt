package io.github.zahakj.tandem.data

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/*
 * Play next: a short line of ideas for what to play now, one at a time, each with a reason. Worked out on the device
 * from what Tandem already knows; pure Kotlin, no Android and no network. The page (PlayNextUi.kt) only draws what
 * comes out of here, whichever way it draws it.
 *
 * - A reason is only ever built from the facts that prove it: no average without three sittings, no "left" without
 *   a known length, no "days ago" without a last play. With nothing to say, less is said.
 * - The time chosen decides by a game's own sittings; without them by the length of its story, and by its genre and
 *   system. Those two are a guess: they move a game up or down and are never said.
 * - Each time leads with a game of its own, while the library has another that suits it.
 * - Two ideas in a row never lead with the same kind of reason while another is left.
 * - A game set aside with "Not now" stays away for a few days. Hidden games never take part.
 */

/** How long there is to play: any time, about twenty minutes, an hour or two, the whole evening. */
enum class PlaySpan(val id: String) {
    Any("any"), Short("short"), Hours("hours"), Evening("evening");

    companion object {
        fun of(id: String?): PlaySpan = entries.firstOrNull { it.id == id } ?: Any
    }
}

/** What an idea is: a game to carry on with, one never started, or one that is soon finished. */
enum class PlayKind(val id: String) {
    Carry("carry"), Fresh("fresh"), Quick("quick");

    companion object {
        fun of(id: String?): PlayKind? = entries.firstOrNull { it.id == id }
    }
}

/** A game as Play next sees it: the board's game and how many times it was started here ([plays]). */
data class PlayGame(val game: WeekGame, val plays: Int = 0) {
    val started: Boolean get() = game.playSeconds > 0 || plays > 0 || game.lastPlayed > 0
    /** Seconds of an average sitting; 0 until [PlayNext.SITTINGS] sittings have been counted. */
    val sitting: Int = if (plays >= PlayNext.SITTINGS && game.playSeconds > 0) (game.playSeconds / plays).toInt() else 0
}

/** One half of a reason: values only, worded by the page in the language of the moment. */
sealed interface PlaySay {
    /** Last played [days] calendar days ago (0: today). */
    data class Last(val days: Int) : PlaySay
    /** Started here, with no record of when. */
    data object Begun : PlaySay
    /** About [seconds] of the main story left, by the game's stored length. */
    data class Left(val seconds: Int) : PlaySay
    /** A sitting with this game runs about [seconds], over at least [PlayNext.SITTINGS] of them. */
    data class Sittings(val seconds: Int) : PlaySay
    /** [left] trophies short of all of them. */
    data class Trophies(val left: Int) : PlaySay
    /** On your own list. */
    data object Queued : PlaySay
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
}

/**
 * An idea: the game, what kind of idea it is and up to two things to say about it. [fits]: the chosen time is proven
 * to fit by the game's own sittings. [played] and [whole] (seconds) are both set only when a length is known and not
 * yet reached, for the line that shows how far along it is.
 */
data class PlayIdea(val key: String, val kind: PlayKind, val says: List<PlaySay>, val fits: Boolean = false, val played: Long = 0, val whole: Int = 0) {
    /** What the reason leads with: the more particular of its halves. */
    val lead: PlaySay? get() = says.lastOrNull()
}

/** What to say beside, or instead of, the ideas. */
enum class PlayNote {
    /** No game in the library (that may be shown). */
    NoGames,
    /** Games, but none played yet: the ideas are places to start. */
    NoHistory,
    /** The chosen time and kind leave nothing. */
    NothingFits,
    /** Every idea was set aside for now. */
    AllSetAside,
}

data class PlayIdeas(val ideas: List<PlayIdea>, val note: PlayNote? = null) {
    companion object {
        val Empty = PlayIdeas(emptyList(), PlayNote.NoGames)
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
    /** Ideas in a line. */
    const val MOST = 12
    /** A sitting this long or shorter is proven to fit twenty minutes; one longer than [SHORT_MISS] proven not to. */
    const val SHORT_FIT = 25 * MINUTE
    const val SHORT_MISS = 45 * MINUTE
    /** A sitting from [HOURS_LEAST] to this is proven to fit an hour or two. */
    const val HOURS_FIT = 2 * HOUR
    const val HOURS_LEAST = 30 * MINUTE
    /** A sitting this long or longer is proven to fill an evening. */
    const val EVENING_LEAST = 90 * MINUTE
    /** "Left" is said from this much; below it the game is as good as done. */
    const val LEFT_LEAST = 20 * MINUTE
    /** Quick to finish: this much of the main story, whole or left. */
    const val QUICK_MOST = 3 * HOUR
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

    /** Whether [sitting], an average of at least [SITTINGS], proves that a game fits [span]. */
    internal fun fits(sitting: Int, span: PlaySpan): Boolean = when (span) {
        PlaySpan.Any -> false
        PlaySpan.Short -> sitting in 1..SHORT_FIT
        PlaySpan.Hours -> sitting in HOURS_LEAST..HOURS_FIT
        PlaySpan.Evening -> sitting >= EVENING_LEAST
    }

    /**
     * How well a game suits [span], from -1 (badly) by way of 0 (nothing to go by) to 1. Its own sittings decide.
     * Without them it is a guess: from [story], the seconds of its main story still to play (0: not known), and from
     * its genre and system.
     */
    internal fun suits(p: PlayGame, story: Int, span: PlaySpan): Double = when {
        span == PlaySpan.Any -> 0.0
        p.sitting > 0 -> bySitting(p.sitting, span)
        else -> (0.7 * byStory(story, span) + 0.5 * byKind(p.game, span)).coerceIn(-1.0, 1.0)
    }

    private fun bySitting(s: Int, span: PlaySpan): Double = when {
        fits(s, span) -> 1.0
        span == PlaySpan.Short -> if (s <= SHORT_MISS) 0.2 else -1.0
        span == PlaySpan.Hours -> if (s < HOURS_LEAST) -0.3 else if (s <= 3 * HOUR) 0.1 else -0.6
        else -> if (s >= SHORT_MISS) 0.2 else -0.7
    }

    private fun byStory(s: Int, span: PlaySpan): Double = when {
        s <= 0 -> 0.0
        span == PlaySpan.Short -> if (s <= 30 * MINUTE) 1.0 else if (s <= HOUR) 0.4 else if (s <= 3 * HOUR) 0.0 else if (s <= 10 * HOUR) -0.3 else -0.8
        span == PlaySpan.Hours -> if (s <= 2 * HOUR) 1.0 else if (s <= 3 * HOUR) 0.5 else if (s <= 10 * HOUR) 0.2 else -0.1
        else -> if (s < HOUR) -0.8 else if (s <= 2 * HOUR) -0.2 else if (s <= 6 * HOUR) 0.8 else 0.5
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

    private fun of(span: PlaySpan, short: Double, hours: Double, evening: Double) =
        when (span) { PlaySpan.Short -> short; PlaySpan.Hours -> hours; PlaySpan.Evening -> evening; PlaySpan.Any -> 0.0 }

    // ------------------------------------------------------------------------------------------- the line

    /** An idea, how it ranks among its kind, and how well it suits the time ([suits]). */
    private class Cand(val idea: PlayIdea, val score: Double, val suits: Double)

    /** Below this a game doesn't suit the time, and leads only when nothing else does. */
    private const val SUITS_LEAST = -0.1
    /** How far down a game goes that was shown for another time. */
    private const val SHOWN = 40.0

    /**
     * The line of ideas. [games]: the library; [list]: your own list's game keys, in order; [notNow]: games set aside
     * and until when; [notForMe]: games never to suggest. [kind] null: a bit of each. [shown]: games just shown for
     * another time, which go down and lead only when nothing else suits.
     */
    fun ideas(
        games: List<PlayGame>, now: Long, zone: ZoneId, span: PlaySpan = PlaySpan.Any, kind: PlayKind? = null,
        list: List<String> = emptyList(), notNow: Map<String, Long> = emptyMap(), notForMe: Set<String> = emptySet(),
        shown: Set<String> = emptySet(),
    ): PlayIdeas {
        val visible = games.filter { !it.game.hidden }
        if (visible.isEmpty()) return PlayIdeas.Empty
        val aside = notNow.filterValues { it > now }.keys
        val pool = visible.filter { it.game.key !in notForMe && !it.game.beaten && it.game.gameStatus != GameStatus.Shelved }
        val open = pool.filter { it.game.key !in aside }
        val queued = list.toSet()
        // Finished games, newest first: what "same series" and "same maker" point back to.
        val finished = visible.filter { it.game.beaten }.sortedWith(compareByDescending<PlayGame> { maxOf(it.game.finishedAt, it.game.statusAt) }.thenBy { it.game.key })
        val bySeries = HashMap<String, PlayGame>()
        val byMaker = HashMap<String, PlayGame>()
        for (f in finished) { f.game.series?.let { bySeries.putIfAbsent(it, f) }; f.game.studio?.let { byMaker.putIfAbsent(it, f) } }

        fun carry(p: PlayGame, span: PlaySpan): Cand? {
            val g = p.game
            if (!p.started) return null
            // Proven too long for twenty minutes: not offered for them.
            if (span == PlaySpan.Short && p.sitting > SHORT_MISS) return null
            val days = if (g.lastPlayed > 0) daysBetween(g.lastPlayed, now, zone) else null
            val left = if (g.ttbMain > 0 && g.gameStatus != GameStatus.Endless) (g.ttbMain - g.playSeconds).coerceAtLeast(0).toInt() else 0
            val trophies = if (g.achEarned >= 0 && g.achTotal > 0) g.achTotal - g.achEarned else 0
            val fits = fits(p.sitting, span)
            val second = when {
                fits -> PlaySay.Sittings(p.sitting)
                left >= LEFT_LEAST -> PlaySay.Left(left)
                trophies in 1..TROPHIES_NEAR -> PlaySay.Trophies(trophies)
                p.sitting >= 5 * MINUTE -> PlaySay.Sittings(p.sitting)
                else -> null
            }
            val says = listOfNotNull(days?.let { PlaySay.Last(it) }, second).ifEmpty { listOf(PlaySay.Begun) }
            val suits = suits(p, left, span)
            // With a time chosen, what suits it counts for more than what was played last.
            val ago = (days ?: 90).coerceAtMost(90)
            var score = if (span == PlaySpan.Any) 100.0 - ago else 40.0 - 40.0 * ago / 90 + 60 * suits
            if (g.gameStatus == GameStatus.Playing) score += 15
            if (left in LEFT_LEAST..QUICK_MOST) score += 10
            if (g.key in queued) score += 20
            val bar = left > 0
            return Cand(PlayIdea(g.key, PlayKind.Carry, says, fits, if (bar) g.playSeconds else 0, if (bar) g.ttbMain else 0), score, suits)
        }

        fun fresh(p: PlayGame, span: PlaySpan): Cand? {
            val g = p.game
            if (p.started) return null
            val series = if (bySeries.isEmpty()) null else g.series?.let { bySeries[it] }
            val maker = g.studio?.let { byMaker[it] }
            val added = if (g.firstSeen > 0) daysBetween(g.firstSeen, now, zone) else null
            val story = if (g.gameStatus == GameStatus.Endless) 0 else g.ttbMain
            // The length is said where it is why the game suits the time.
            val whole = if (byStory(story, span) >= 0.5) listOf(PlaySay.Whole(story)) else emptyList()
            val (says, bonus) = when {
                g.key in queued -> listOf(PlaySay.Queued) to 50.0
                series != null -> listOf(PlaySay.Unstarted, PlaySay.Series(series.game.title)) to 30.0
                maker != null -> listOf(PlaySay.Unstarted, PlaySay.Maker(maker.game.title)) to 25.0
                added != null && added <= ADDED_DAYS -> listOf(PlaySay.Added(added)) + whole to 20.0
                added != null && added >= WAITING_DAYS -> listOf(PlaySay.Waiting(g.firstSeen)) + whole to 10.0
                else -> listOf(PlaySay.Unstarted) + whole to 0.0
            }
            val suits = suits(p, story, span)
            val score = 50 * suits + bonus + 30.0 * (g.rating ?: 0.5f).coerceIn(0f, 1f) + (if (g.favorite) 10 else 0) + (if (g.gameStatus == GameStatus.Backlog) 5 else 0)
            return Cand(PlayIdea(g.key, PlayKind.Fresh, says), score, suits)
        }

        fun quick(p: PlayGame, span: PlaySpan): Cand? {
            val g = p.game
            if (g.ttbMain <= 0 || g.gameStatus == GameStatus.Endless) return null
            if (span == PlaySpan.Short && p.sitting > SHORT_MISS) return null
            val left = (g.ttbMain - g.playSeconds).coerceAtLeast(0).toInt()
            val suits = suits(p, left, span)
            val more = 40 * suits + 20.0 * (g.rating ?: 0.5f).coerceIn(0f, 1f)
            if (!p.started) {
                if (g.ttbMain > QUICK_MOST) return null
                return Cand(PlayIdea(g.key, PlayKind.Quick, listOf(PlaySay.Whole(g.ttbMain))), 60.0 - 10.0 * g.ttbMain / HOUR + more, suits)
            }
            if (left !in LEFT_LEAST..QUICK_MOST) return null
            val days = if (g.lastPlayed > 0) daysBetween(g.lastPlayed, now, zone) else null
            return Cand(PlayIdea(g.key, PlayKind.Quick, listOfNotNull(days?.let { PlaySay.Last(it) }, PlaySay.Left(left)), played = g.playSeconds, whole = g.ttbMain), 70.0 - 10.0 * left / HOUR + more, suits)
        }

        /** Every kind's games for [span], best first. [elsewhere]: what other times show. */
        fun rows(from: List<PlayGame>, span: PlaySpan, elsewhere: Set<String>): List<List<Cand>> {
            fun ranked(make: (PlayGame, PlaySpan) -> Cand?): List<Cand> {
                fun rank(c: Cand) = if (c.idea.key in elsewhere) c.score - SHOWN else c.score
                return from.mapNotNull { make(it, span) }.sortedWith(compareByDescending(::rank).thenBy { it.idea.key })
            }
            return when (kind) {
                PlayKind.Carry -> listOf(ranked(::carry))
                PlayKind.Fresh -> listOf(ranked(::fresh))
                PlayKind.Quick -> listOf(ranked(::quick))
                null -> listOf(ranked(::carry), ranked(::fresh), ranked(::quick))
            }
        }

        /** What each time leads with: a game that suits it and no other time has, as far as there are such games. */
        fun leads(from: List<PlayGame>): Map<PlaySpan, String> {
            val spans = PlaySpan.entries
            // As many to choose from as there are times: one of them is always left.
            val suiting = spans.map { s -> rows(from, s, emptySet()).asSequence().flatten().filter { it.suits >= SUITS_LEAST }.map { it.idea.key }.distinct().take(spans.size).toList() }
            fun give(i: Int, taken: Map<PlaySpan, String>): Map<PlaySpan, String> {
                if (i == spans.size) return taken
                val ways = suiting[i].filter { it !in taken.values }.map { give(i + 1, taken + (spans[i] to it)) } + give(i + 1, taken)
                return ways.maxBy { it.size }
            }
            // With no time chosen it is the best there is, whatever the times have.
            return give(1, suiting[0].take(1).associateBy { PlaySpan.Any })
        }

        fun line(from: List<PlayGame>): List<PlayIdea> {
            val leads = if (span == PlaySpan.Any) emptyMap() else leads(from)
            val elsewhere = shown + (leads - span).values
            val made = rows(from, span, elsewhere)
            val all = made.asSequence().flatten()
            val first = (all.firstOrNull { it.idea.key == leads[span] && it.idea.key !in shown }
                ?: all.firstOrNull { it.suits >= SUITS_LEAST && it.idea.key !in elsewhere }
                ?: all.firstOrNull { it.suits >= SUITS_LEAST } ?: all.firstOrNull() ?: return emptyList()).idea
            // A bit of each: the best of every kind in turn, a game once. What doesn't suit the time comes after all that does.
            val out = arrayListOf(first)
            val seen = hashSetOf(first.key)
            fun inTurn(rows: List<List<PlayIdea>>) {
                val at = IntArray(rows.size)
                // The first one's own kind has had its turn.
                var had = rows.indexOfFirst { r -> r.any { it === first } }
                while (out.size < MOST) {
                    var took = false
                    for (r in rows.indices) {
                        if (r == had) { had = -1; took = true; continue }
                        while (at[r] < rows[r].size && rows[r][at[r]].key in seen) at[r]++
                        if (at[r] < rows[r].size && out.size < MOST) { val i = rows[r][at[r]++]; seen += i.key; out += i; took = true }
                    }
                    if (!took) break
                }
            }
            inTurn(made.map { r -> r.filter { it.suits >= SUITS_LEAST }.map { it.idea } })
            val suiting = apart(out)
            out.clear(); out += suiting
            inTurn(made.map { r -> r.filter { it.suits < SUITS_LEAST }.map { it.idea } })
            return out
        }

        val ideas = line(open)
        val note = when {
            ideas.isEmpty() && line(pool).isNotEmpty() -> PlayNote.AllSetAside
            ideas.isEmpty() -> if (span != PlaySpan.Any || kind != null) PlayNote.NothingFits else PlayNote.NoGames
            visible.none { it.started || it.game.beaten } -> PlayNote.NoHistory
            else -> null
        }
        return PlayIdeas(ideas, note)
    }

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
