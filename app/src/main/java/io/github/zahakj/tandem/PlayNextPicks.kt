package io.github.zahakj.tandem

import io.github.zahakj.tandem.data.PlayGame
import io.github.zahakj.tandem.data.PlayIdea
import io.github.zahakj.tandem.data.PlayIdeas
import io.github.zahakj.tandem.data.PlayKind
import io.github.zahakj.tandem.data.PlayNext
import io.github.zahakj.tandem.data.PlayNextStore
import io.github.zahakj.tandem.data.PlaySpan
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.WeekStore
import io.github.zahakj.tandem.data.WidgetStore
import java.time.ZoneId

/**
 * Play next on the device: [PlayNext] fed from the library. Going over the library is the slow part, so the games
 * as the picker wants them are kept for as long as the library, the games' details and what is hidden stay the same
 * ([warm] makes them ahead, off the main thread); a line of ideas from them is quick enough to make on a press.
 * Hidden games never take part, revealed or not; a game still on the PC cannot be played now and is left out.
 */
object PlayNextPicks {
    /** A line of ideas and the games they are about. */
    class Line(val ideas: PlayIdeas, private val games: Map<String, Game>) {
        val size: Int get() = ideas.ideas.size
        operator fun get(i: Int): PlayIdea? = ideas.ideas.getOrNull(i)
        fun game(idea: PlayIdea?): Game? = idea?.let { games[it.key] }
        fun game(i: Int): Game? = game(get(i))
    }

    private class Inputs(val library: Any?, val meta: Any?, val view: Any?, val games: Map<String, Game>, val input: List<PlayGame>)

    @Volatile private var inputs: Inputs? = null

    /** The games as the picker wants them: from memory while nothing they are made of has changed. */
    private fun inputs(): Inputs {
        val library = Libraries.all
        val meta = Store.meta
        val view = Privacy.view
        inputs?.let { if (it.library === library && it.meta === meta && it.view == view) return it }
        val all = Libraries.games.filter { it.remote == null }
        val made = Inputs(library, meta, view, all.associateBy { it.key }, all.map { PlayGame(ThisWeek.weekGame(it), it.meta.playCount) })
        inputs = made
        return made
    }

    /** Makes the games ready ahead, so opening the page finds them. Any thread. */
    fun warm() { inputs() }

    /** The ideas for [span] and [kind] at [now]. [shown]: the games just shown for another time. */
    fun line(span: PlaySpan = PlaySpan.Any, kind: PlayKind? = null, shown: Set<String> = emptySet(), now: Long = System.currentTimeMillis()): Line {
        val from = inputs()
        val list = WidgetStore.config.upNext.mapNotNull { it.key }
        val ideas = PlayNext.ideas(from.input, now, ZoneId.systemDefault(), span, kind, list, PlayNextStore.state.notNow, WeekStore.state.notForMe, shown)
        return Line(ideas, from.games)
    }

    /** "Not now" on [key]: away for a few days. */
    fun notNow(key: String, now: Long = System.currentTimeMillis()) =
        PlayNextStore.update { it.copy(notNow = PlayNext.setAside(it.notNow, key, now)) }
}
