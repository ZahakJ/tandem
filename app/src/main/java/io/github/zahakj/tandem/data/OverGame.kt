package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.MenuItem
import kotlinx.serialization.Serializable

/**
 * How the menu over a running game looks (InGameMenu.kt), as the player chose it: part of [Look], so saved setups, backups
 * and shared looks carry it. A Tandem from before the choice reads as the defaults.
 */
@Serializable
data class OverGame(
    /** [PLAIN], the menu as it always was, or [SIDE], [CARD] or [BAR]. */
    val look: String = PLAIN,
    /** Where its colors come from: [GAME], [THEME], [DARK] or [LIGHT]. */
    val colors: String = GAME,
    /** Pip keeps you company in it; the plain look never had Pip. */
    val pip: Boolean = true,
    /** The rows as the player put them, by [id]; empty: Tandem's order. One not named stands where Tandem has it. */
    val order: List<String> = emptyList(),
    /** The rows put away, by [id]: none, so a new one always shows. Resume always stays. */
    val hidden: List<String> = emptyList(),
) {
    /** What a file brings, with everything unknown to this Tandem left out. */
    fun clean(): OverGame = OverGame(
        worn, colors.takeIf { it in COLORS } ?: GAME, pip,
        order.filter { it in IDS }.distinct(), hidden.filter { it in IDS && it != id(MenuItem.Resume) }.distinct(),
    )

    /** [look], or the plain one where this Tandem doesn't know it. */
    val worn: String get() = look.takeIf { it in LOOKS } ?: PLAIN

    fun shows(i: MenuItem): Boolean = i == MenuItem.Resume || id(i) !in hidden

    /** [items] in the player's order, without those put away. */
    fun arrange(items: List<MenuItem>): List<MenuItem> = all().filter { it in items && shows(it) }

    /** Every row there can be, in the player's order, the ones put away too. */
    fun all(): List<MenuItem> {
        val line = order.mapNotNull { o -> MenuItem.entries.firstOrNull { id(it) == o } }.distinct().toMutableList()
        if (line.isEmpty()) return MenuItem.entries
        // One the player's order doesn't know follows the one it follows in Tandem's.
        for (i in MenuItem.entries) if (i !in line) line.add((i.ordinal - 1 downTo 0).firstNotNullOfOrNull { n -> line.indexOf(MenuItem.entries[n]).takeIf { it >= 0 } }?.plus(1) ?: 0, i)
        return line
    }

    /** [i] one place on ([by] 1) or back (-1); the same at the ends. */
    fun moved(i: MenuItem, by: Int): OverGame {
        val line = all().toMutableList()
        val at = line.indexOf(i); val to = at + by
        if (to !in line.indices) return this
        line.add(to, line.removeAt(at))
        return copy(order = if (line == MenuItem.entries) emptyList() else line.map(::id))
    }

    fun toggled(i: MenuItem): OverGame = when {
        i == MenuItem.Resume -> this
        id(i) in hidden -> copy(hidden = hidden - id(i))
        else -> copy(hidden = hidden + id(i))
    }

    companion object {
        const val SIDE = "side"
        const val CARD = "card"
        const val BAR = "bar"
        const val PLAIN = "plain"
        val LOOKS = listOf(PLAIN, SIDE, CARD, BAR)

        const val GAME = "game"
        const val THEME = "theme"
        const val DARK = "dark"
        const val LIGHT = "light"
        val COLORS = listOf(GAME, THEME, DARK, LIGHT)

        fun id(i: MenuItem): String = i.name.lowercase(java.util.Locale.ROOT)
        private val IDS = MenuItem.entries.map(::id)
    }
}
