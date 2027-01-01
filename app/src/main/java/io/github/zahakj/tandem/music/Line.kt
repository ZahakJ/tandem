package io.github.zahakj.tandem.music

import kotlin.random.Random

/** What happens at the end: the music stops, starts over, or the same song plays again. */
enum class Again { Off, All, One }

/**
 * The songs in the order they play, by their number in the list they came from (0 until [size]). Shuffled, every song
 * plays once before any plays again, and the last of a round never opens the next. Not thread-safe: main thread.
 */
class Line(val size: Int, start: Int = 0, shuffle: Boolean = false, again: Again = Again.Off, private val rnd: Random = Random.Default) {
    private var order = IntArray(size) { it }
    private var at = start.coerceIn(0, maxOf(0, size - 1))
    /** The round after this one, once somebody asked what comes: it has to be the one that then plays. */
    private var coming: IntArray? = null

    var again: Again = again
    var shuffled = false
        private set

    init { if (shuffle) shuffle(true) }

    val now: Int get() = if (size == 0) -1 else order[at]

    /** On: the song playing stays and the others follow mixed. Off: the list goes on from it. */
    fun shuffle(on: Boolean) {
        if (on == shuffled) return
        shuffled = on
        coming = null
        val here = now
        if (here < 0) return
        if (on) { order = mixed(first = here); at = 0 } else { order = IntArray(size) { it }; at = here }
    }

    /** What plays when this song ends, or -1. One repeats only by itself: [skipped] moves on. */
    fun peek(skipped: Boolean = false): Int = when {
        size == 0 -> -1
        again == Again.One && !skipped -> now
        at + 1 < size -> order[at + 1]
        again == Again.Off -> -1
        else -> round()[0]
    }

    /** The next [n] in the order they will play, up to this one again; fewer at the end. With one song on repeat, none. */
    fun ahead(n: Int): List<Int> = when {
        size < 2 || again == Again.One -> emptyList()
        else -> (at + 1 until size).take(n).map { order[it] }.let { l ->
            // Mixed anew, the next round is only known once this one's last song plays.
            if (l.size < n && again == Again.All && (!shuffled || at + 1 == size)) l + round().takeWhile { it != now }.take(n - l.size) else l
        }
    }

    /** Moves on to what [peek] said; false at the end, staying where it is. */
    fun next(skipped: Boolean = false): Boolean {
        if (peek(skipped) < 0) return false
        if (again == Again.One && !skipped) return true
        if (at + 1 < size) at++ else { order = round(); coming = null; at = 0 }
        return true
    }

    /** The song before in the order heard; false at the start. */
    fun back(): Boolean = if (at > 0) { at--; true } else false

    /** Plays song [i] now. Shuffled, it is taken from where it was still to come, so it isn't heard twice in a round. */
    fun jump(i: Int) {
        if (i !in 0 until size || i == now) return
        val from = order.indexOf(i)
        if (!shuffled || from < at) { at = from; return }
        for (k in from downTo at + 2) order[k] = order[k - 1]
        order[at + 1] = i
        at++
    }

    private fun round(): IntArray = coming ?: (if (shuffled) mixed(last = now) else IntArray(size) { it }).also { coming = it }

    private fun mixed(first: Int = -1, last: Int = -1): IntArray {
        val o = IntArray(size) { it }.also { it.shuffle(rnd) }
        fun swap(a: Int, b: Int) { val x = o[a]; o[a] = o[b]; o[b] = x }
        if (first >= 0) swap(0, o.indexOf(first))
        else if (size > 1 && o[0] == last) swap(0, 1 + rnd.nextInt(size - 1))
        return o
    }
}
