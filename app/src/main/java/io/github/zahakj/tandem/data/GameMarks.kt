package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx

/**
 * The player's mark of how far they are in a game, for whatever offers it: the game's page and the menu in a game. No
 * mark is ever asked for; it is there to be set.
 */
object GameMarks {
    /** Something to choose: its words, and the mark it sets; [mark] null takes the mark away. */
    data class Choice(val label: String, val mark: OwnMark?)

    /** The words of [key]'s mark, or null. */
    fun now(key: String): String? = OwnStore.data.marks[key]?.words

    /** One press for the most likely: the next one first, then no mark. The first mark of a game is its first chapter. */
    fun choices(key: String): List<Choice> {
        val has = OwnStore.data.marks[key]
        val next = if (has == null) OwnMark(Tx.s(R.string.howfar_mark_first)) else has.next()
        return listOfNotNull(next?.let { Choice(it.words, it) }, has?.let { Choice(Tx.s(R.string.howfar_mark_none), null) })
    }

    fun choose(key: String, choice: Choice, now: Long = System.currentTimeMillis()) = OwnStore.mark(key, choice.mark?.copy(at = now))
}
