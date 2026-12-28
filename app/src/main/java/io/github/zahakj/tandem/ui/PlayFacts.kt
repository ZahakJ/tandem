package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.PlayHistory
import io.github.zahakj.tandem.data.PlayNext
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.PlayTotals
import io.github.zahakj.tandem.data.Store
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
    fun lastPlayed(g: Game): Long = PlayHistory.lastStarted(g.meta.lastPlayed, latest()[g.key], HomeStore.started?.takeIf { it.k == g.key }?.s ?: 0L)

    /** Whole days of the calendar from [then] to today: 0 for today, 1 for yesterday, whatever the hour. */
    fun daysSince(then: Long): Int = PlayNext.daysBetween(then, System.currentTimeMillis(), ZoneId.systemDefault())

    /** [all]: everything played, with and without sessions. [sessions]: what is in sessions, which is what the Journal can show. */
    class Total(val all: Long, val sessions: Long)

    /** [perGame] added up, and the time in [sessions]. */
    fun total(perGame: Map<String, Long>, sessions: List<PlaySession>): Total = Total(perGame.values.sum(), sessions.sumOf { it.d })

    /**
     * How long each game was played, by key ([PlayTotals]): the library's, and the ones that are gone but whose history was
     * kept. Only what [may] be told of: by default what may be shown now. Every total is these added up, by whatever.
     */
    fun perGame(may: (String) -> Boolean = Privacy::canShowKey): Map<String, Long> {
        val library = Libraries.games.associate { it.key to it.meta.playSeconds }
        return PlayTotals.perGame(library, Store.meta, HomeStore.sessions).filterKeys(may)
    }

    /** Time played, over the games that may be shown now. */
    fun total(): Total = total(perGame(), HomeStore.sessions.filter { Privacy.canShowKey(it.k) })
}
