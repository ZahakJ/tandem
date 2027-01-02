package io.github.zahakj.tandem

import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.PlayBoard
import io.github.zahakj.tandem.data.PlayFrom
import io.github.zahakj.tandem.data.PlayGame
import io.github.zahakj.tandem.data.PlayIdea
import io.github.zahakj.tandem.data.PlayLengths
import io.github.zahakj.tandem.data.PlayNext
import io.github.zahakj.tandem.data.PlayNextStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.ToolLook
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsStore
import io.github.zahakj.tandem.data.WeekStore
import io.github.zahakj.tandem.ui.NewWrap
import io.github.zahakj.tandem.ui.PlayFacts
import java.time.ZoneId

/**
 * Play next on the device: [PlayNext] fed from the library. Going over the library is the slow part, so the games
 * as the picker wants them are kept for as long as the library, the games' details and what is hidden stay the same
 * ([warm] makes them ahead, off the main thread); a board of ideas from them is quick enough to make on a press.
 * Hidden games never take part, revealed or not; a game still on the PC cannot be played now and is left out,
 * and so is a present: an idea would say what is in it.
 */
object PlayNextPicks {
    /** A board of ideas and the games they are about. */
    class Picks(val board: PlayBoard, private val games: Map<String, Game>) {
        fun game(idea: PlayIdea?): Game? = idea?.let { games[it.key] }
    }

    private class Inputs(val library: Any?, val meta: Any?, val view: Any?, val sessions: Any?, val presents: Set<String>, val games: Map<String, Game>, val input: List<PlayGame>)

    @Volatile private var inputs: Inputs? = null

    /** The games as the picker wants them: from memory while nothing they are made of has changed. */
    private fun inputs(): Inputs {
        val library = Libraries.all
        val meta = Store.meta
        val view = Privacy.view
        val sessions = HomeStore.sessions
        val presents = NewWrap.waits
        inputs?.let { if (it.library === library && it.meta === meta && it.view == view && it.sessions === sessions && it.presents == presents) return it }
        val all = NewWrap.told(Libraries.games.filter { it.remote == null })
        val made = Inputs(library, meta, view, sessions, presents, all.associateBy { it.key }, all.map { PlayGame(ThisWeek.weekGame(it).copy(lastPlayed = PlayFacts.lastPlayed(it)), it.meta.playCount) })
        inputs = made
        return made
    }

    /** Makes the games ready ahead, so opening the page finds them. Any thread. */
    fun warm() { inputs() }

    /** The ideas for every length, by the choices in [look]. */
    fun board(look: ToolLook = ToolsStore.of(ToolPlans.PlayNext), now: Long = System.currentTimeMillis()): Picks {
        val from = inputs()
        val plan = ToolPlans.PlayNext
        val board = PlayNext.board(
            from.input, now, ZoneId.systemDefault(), PlayLengths.of(look.value(plan, ToolPlans.LENGTHS)), PlayFrom.of(look.value(plan, ToolPlans.FROM)),
            PlayNextStore.list.mapNotNull { it.key }, PlayNextStore.state.notNow, WeekStore.state.notForMe,
        )
        return Picks(board, from.games)
    }

    /** "Not now" on [key]: away for a few days. */
    fun notNow(key: String, now: Long = System.currentTimeMillis()) =
        PlayNextStore.update { it.copy(notNow = PlayNext.setAside(it.notNow, key, now)) }
}
