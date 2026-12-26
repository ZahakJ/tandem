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
    /** A sitting this long or shorter is proven to fit an hour or two. */
    const val HOURS_FIT = 2 * HOUR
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

    private class Cand(val idea: PlayIdea, val score: Double)

    /**
     * The line of ideas. [games]: the library; [list]: your own list's game keys, in order; [notNow]: games set aside
     * and until when; [notForMe]: games never to suggest. [kind] null: a bit of each.
     */
    fun ideas(
        games: List<PlayGame>, now: Long, zone: ZoneId, span: PlaySpan = PlaySpan.Any, kind: PlayKind? = null,
        list: List<String> = emptyList(), notNow: Map<String, Long> = emptyMap(), notForMe: Set<String> = emptySet(),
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

        fun carry(p: PlayGame): Cand? {
            val g = p.game
            if (!p.started) return null
            // Proven too long for twenty minutes: not offered for them.
            if (span == PlaySpan.Short && p.sitting > SHORT_MISS) return null
            val days = if (g.lastPlayed > 0) daysBetween(g.lastPlayed, now, zone) else null
            val left = if (g.ttbMain > 0 && g.gameStatus != GameStatus.Endless) (g.ttbMain - g.playSeconds).coerceAtLeast(0).toInt() else 0
            val trophies = if (g.achEarned >= 0 && g.achTotal > 0) g.achTotal - g.achEarned else 0
            val short = p.sitting in 1..SHORT_FIT
            val second = when {
                span == PlaySpan.Short && short -> PlaySay.Sittings(p.sitting)
                left >= LEFT_LEAST -> PlaySay.Left(left)
                trophies in 1..TROPHIES_NEAR -> PlaySay.Trophies(trophies)
                p.sitting >= 5 * MINUTE -> PlaySay.Sittings(p.sitting)
                else -> null
            }
            val says = listOfNotNull(days?.let { PlaySay.Last(it) }, second).ifEmpty { listOf(PlaySay.Begun) }
            val fits = when (span) {
                PlaySpan.Short -> short
                PlaySpan.Hours -> p.sitting in 1..HOURS_FIT
                else -> false
            }
            var score = 100.0 - (days ?: 90).coerceAtMost(90)
            if (g.gameStatus == GameStatus.Playing) score += 15
            if (left in LEFT_LEAST..QUICK_MOST) score += 10
            if (g.key in queued) score += 20
            if (fits) score += 40
            val bar = left > 0
            return Cand(PlayIdea(g.key, PlayKind.Carry, says, fits, if (bar) g.playSeconds else 0, if (bar) g.ttbMain else 0), score)
        }

        fun fresh(p: PlayGame): Cand? {
            val g = p.game
            if (p.started) return null
            val series = if (bySeries.isEmpty()) null else g.series?.let { bySeries[it] }
            val maker = g.studio?.let { byMaker[it] }
            val added = if (g.firstSeen > 0) daysBetween(g.firstSeen, now, zone) else null
            val (says, bonus) = when {
                g.key in queued -> listOf(PlaySay.Queued) to 50.0
                series != null -> listOf(PlaySay.Unstarted, PlaySay.Series(series.game.title)) to 30.0
                maker != null -> listOf(PlaySay.Unstarted, PlaySay.Maker(maker.game.title)) to 25.0
                added != null && added <= ADDED_DAYS -> listOf<PlaySay>(PlaySay.Added(added)) to 20.0
                added != null && added >= WAITING_DAYS -> listOf<PlaySay>(PlaySay.Waiting(g.firstSeen)) to 10.0
                else -> listOf<PlaySay>(PlaySay.Unstarted) to 0.0
            }
            val score = bonus + 30.0 * (g.rating ?: 0.5f).coerceIn(0f, 1f) + (if (g.favorite) 10 else 0) + (if (g.gameStatus == GameStatus.Backlog) 5 else 0)
            return Cand(PlayIdea(g.key, PlayKind.Fresh, says), score)
        }

        fun quick(p: PlayGame): Cand? {
            val g = p.game
            if (g.ttbMain <= 0 || g.gameStatus == GameStatus.Endless) return null
            if (span == PlaySpan.Short && p.sitting > SHORT_MISS) return null
            val rating = 20.0 * (g.rating ?: 0.5f).coerceIn(0f, 1f)
            if (!p.started) {
                if (g.ttbMain > QUICK_MOST) return null
                return Cand(PlayIdea(g.key, PlayKind.Quick, listOf(PlaySay.Whole(g.ttbMain))), 60.0 - 10.0 * g.ttbMain / HOUR + rating)
            }
            val left = (g.ttbMain - g.playSeconds).toInt()
            if (left !in LEFT_LEAST..QUICK_MOST) return null
            val days = if (g.lastPlayed > 0) daysBetween(g.lastPlayed, now, zone) else null
            return Cand(PlayIdea(g.key, PlayKind.Quick, listOfNotNull(days?.let { PlaySay.Last(it) }, PlaySay.Left(left)), played = g.playSeconds, whole = g.ttbMain), 70.0 - 10.0 * left / HOUR + rating)
        }

        fun ranked(from: List<PlayGame>, make: (PlayGame) -> Cand?): List<PlayIdea> =
            from.mapNotNull(make).sortedWith(compareByDescending<Cand> { it.score }.thenBy { it.idea.key }).map { it.idea }

        fun line(from: List<PlayGame>): List<PlayIdea> {
            val rows = when (kind) {
                PlayKind.Carry -> listOf(ranked(from, ::carry))
                PlayKind.Fresh -> listOf(ranked(from, ::fresh))
                PlayKind.Quick -> listOf(ranked(from, ::quick))
                null -> listOf(ranked(from, ::carry), ranked(from, ::fresh), ranked(from, ::quick))
            }
            // A bit of each: the best of every kind in turn, a game once.
            val out = ArrayList<PlayIdea>()
            val seen = HashSet<String>()
            val at = IntArray(rows.size)
            while (out.size < MOST) {
                var took = false
                for (r in rows.indices) {
                    while (at[r] < rows[r].size && rows[r][at[r]].key in seen) at[r]++
                    if (at[r] < rows[r].size && out.size < MOST) { val i = rows[r][at[r]++]; seen += i.key; out += i; took = true }
                }
                if (!took) break
            }
            return apart(out)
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
