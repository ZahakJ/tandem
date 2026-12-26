package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.PlayHistory
import io.github.zahakj.tandem.data.PlayNext
import io.github.zahakj.tandem.data.PlaySession
import java.time.ZoneId

/*
 * What Play next, the Journal, Trophies and Stats all say of your play, worked out in one place so they say the same:
 * when a game was last played, and how much has been played in all.
 */
object PlayFacts {
    private var from: List<PlaySession>? = null
    private var latest: Map<String, PlaySession> = emptyMap()

    private fun latest(): Map<String, PlaySession> = synchronized(this) {
        val s = HomeStore.sessions
        if (s !== from) {
            val m = HashMap<String, PlaySession>()
            for (x in s) { val had = m[x.k]; if (had == null || x.s > had.s) m[x.k] = x }
            latest = m; from = s
        }
        latest
    }

    /** When [g] was last played: the moment it was last started ([PlayHistory.lastStarted]); 0 for never. */
    fun lastPlayed(g: Game): Long = PlayHistory.lastStarted(g.meta.lastPlayed, latest()[g.key])

    /** Whole days of the calendar from [then] to today: 0 for today, 1 for yesterday, whatever the hour. */
    fun daysSince(then: Long): Int = PlayNext.daysBetween(then, System.currentTimeMillis(), ZoneId.systemDefault())

    /** [all]: everything played, with and without sessions. [sessions]: what is in sessions, which is what the Journal can show. */
    class Total(val all: Long, val sessions: Long)

    /**
     * The rule, for [own] (each game in the library and its own total) and [sessions]: every game's own total, and
     * the sessions of games that are gone. It is what Stats lists under All time, row by row.
     */
    fun total(own: Map<String, Long>, sessions: List<PlaySession>): Total =
        Total(own.values.sum() + sessions.filter { it.k !in own }.sumOf { it.d }, sessions.sumOf { it.d })

    /**
     * Time played, over the games that may be shown now. A game's own total holds its sessions and whatever it had
     * without one (time brought from another frontend, or from before sessions were kept); the sessions of a game
     * that is gone but whose history was kept count too.
     */
    fun total(): Total {
        val games = Libraries.games.filter { Privacy.canShow(it) }
        return total(games.associate { it.key to it.meta.playSeconds }, HomeStore.sessions.filter { Privacy.canShowKey(it.k) })
    }
}
