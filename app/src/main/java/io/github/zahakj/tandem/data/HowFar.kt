package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * How long a game is, how far along it the player is and how much is left: the one place these are worked out, so the
 * game's page, the shelves and the search say the same. Everything comes from what is kept already, on the device.
 *
 * What is known best counts: that it is finished, then the steps of the story ([Steps]), then where the player says
 * they are ([Mark]), then the time played against the usual time. Trophies are not the story and are not counted here.
 * Where nothing is known the answer is null, never a guess. The player's [pace] is handed in: worked out once, it does
 * for a whole list.
 */
object HowFar {
    /** The steps of the story, from RetroAchievements: [done] of [all]. */
    data class Steps(val done: Int, val all: Int) {
        val through: Boolean get() = done >= all
    }

    /** What the player says: their own [words], and where on the way that is, 0..1, if they placed it. */
    data class Mark(val words: String, val way: Float? = null)

    /** Less than this played is a game not begun. */
    private const val BEGUN = 60L
    /** Fewer steps than this say too little about a story. */
    private const val FEWEST_STEPS = 4
    /** As many finished games make a pace. */
    const val FOR_A_PACE = 5
    private const val NEAREST = 0.95f

    /** The usual time to finish, in seconds: the main story, or with extras where only that is known. The same for everybody. */
    fun usual(m: GameMeta): Long? = m.timeToBeat?.let { t -> t.main.takeIf { it > 0 } ?: t.extra.takeIf { it > 0 } }?.toLong()

    fun finished(m: GameMeta): Boolean = m.finishedAt > 0 || GameStatus.of(m.status)?.beaten == true

    private fun underWay(m: GameMeta) = !finished(m) && m.status != GameStatus.Endless.id && m.playSeconds >= BEGUN

    private fun usual(m: GameMeta, pace: Float): Long? = usual(m)?.let { (it * pace).roundToLong() }

    /** Played longer than it usually takes, and not finished. */
    fun past(m: GameMeta, pace: Float = 1f): Boolean = underWay(m) && usual(m, pace)?.let { m.playSeconds >= it } == true

    /**
     * Seconds still to go at the player's [pace]. Null when the usual time isn't known, the game isn't begun, is finished
     * or never ends, and once the usual time is over: then nobody can say.
     */
    fun left(m: GameMeta, pace: Float = 1f): Long? = if (!underWay(m)) null else usual(m, pace)?.let { it - m.playSeconds }?.takeIf { it > 0 }

    /** How far along, 0..1; 1 only when it is finished. By time it goes in twentieths, for it is an estimate. */
    fun progress(m: GameMeta, steps: Steps? = null, mark: Mark? = null, pace: Float = 1f): Float? = when {
        finished(m) || steps?.through == true -> 1f
        m.status == GameStatus.Endless.id -> null
        steps != null && steps.done > 0 -> steps.done / steps.all.toFloat()
        mark?.way != null -> mark.way.coerceIn(0f, 0.99f)
        !underWay(m) || past(m, pace) -> null
        else -> usual(m, pace)?.let { ((m.playSeconds * 20f / it).roundToInt() / 20f).coerceAtMost(NEAREST) }?.takeIf { it > 0f }
    }

    /** [progress] as a number to show: whole, and 100 only when it is all done. */
    fun percent(progress: Float): Int = if (progress >= 1f) 100 else (progress * 100 + 0.01f).toInt().coerceIn(1, 99)

    /**
     * The steps of a story from its achievements, each its type and whether it is earned. The end is one step, however
     * many endings there are. Null where the set doesn't mark its story, or hardly.
     */
    fun steps(achievements: List<Pair<String, Boolean>>): Steps? {
        val way = achievements.filter { it.first == "progression" }
        val ends = achievements.filter { it.first == "win_condition" }
        val end = if (ends.isEmpty()) 0 else 1
        val all = way.size + end
        return if (all < FEWEST_STEPS) null else Steps(way.count { it.second } + if (ends.any { it.second }) end else 0, all)
    }

    /**
     * The player's pace: their time for a game against the usual one, the middle of all the games they finished, so one
     * odd game doesn't move it. 1 is the usual pace, and what it is before there are [FOR_A_PACE] such games.
     */
    fun pace(metas: Map<String, GameMeta>, sessions: List<PlaySession>): Float {
        val done = metas.filterValues { it.finishedAt > 0 && usual(it) != null && it.playSeconds >= BEGUN }
        if (done.size < FOR_A_PACE) return 1f
        // What was played after the end doesn't belong to the way there.
        val later = HashMap<String, Long>()
        for (s in sessions) { val end = done[s.k]?.finishedAt ?: continue; if (s.s >= end) later[s.k] = (later[s.k] ?: 0L) + s.d }
        val each = done.mapNotNull { (k, m) ->
            // Far off the usual time: finished somewhere else, or left running.
            ((m.playSeconds - (later[k] ?: 0L)) / usual(m)!!.toFloat()).takeIf { it in 0.25f..4f }
        }.sorted()
        if (each.size < FOR_A_PACE) return 1f
        val half = each.size / 2
        return if (each.size % 2 == 1) each[half] else (each[half - 1] + each[half]) / 2
    }

    /** "About 22 hours", "About 40 minutes": a length, in words that don't claim more than an average can. */
    fun about(seconds: Long): String = words(seconds, R.plurals.howfar_hours, R.plurals.howfar_minutes)

    /** "About 7 hours left"; [own]: "About 9 hours left at your pace". */
    fun aboutLeft(seconds: Long, own: Boolean = false): String =
        if (own) words(seconds, R.plurals.howfar_hours_pace, R.plurals.howfar_minutes_pace) else words(seconds, R.plurals.howfar_hours_left, R.plurals.howfar_minutes_left)

    /** "Usually about 22 hours". */
    fun usually(seconds: Long): String = words(seconds, R.plurals.howfar_hours_usual, R.plurals.howfar_minutes_usual)

    /** "Most finish in about 28 hours". */
    fun most(seconds: Long): String = words(seconds, R.plurals.howfar_hours_most, R.plurals.howfar_minutes_most)

    private fun words(seconds: Long, hours: Int, minutes: Int): String =
        if (seconds >= 57 * 60 + 30) Tx.p(hours, (seconds / 3600.0).roundToInt().coerceAtLeast(1))
        else Tx.p(minutes, ((seconds / 300.0).roundToInt() * 5).coerceAtLeast(5))
}
