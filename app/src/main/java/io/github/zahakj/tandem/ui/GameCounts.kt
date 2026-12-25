package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.data.Store
import kotlin.math.sqrt

/**
 * The number of games in the corner of a folder's icon (Look.gameCounts). [on] is the one place that decides which
 * tiles wear it, so the grid, its menus and the other screen's picture of a tile always agree.
 */
object GameCounts {
    const val OFF = "off"
    const val SMART = "smart"
    const val ALL = "all"

    /** The setting, with anything unknown as the default. */
    val mode: String get() = of(Store.settings.look.gameCounts)

    fun of(saved: String): String = if (saved == OFF || saved == ALL) saved else SMART

    /** Whether a tile of [kind] with [games] wears its number: a system and any home folder count, an empty one never. */
    fun counts(kind: TileKind, smart: Boolean, games: Int, mode: String): Boolean = games > 0 && when (mode) {
        ALL -> kind == TileKind.System || kind == TileKind.Folder
        SMART -> smart
        else -> false
    }

    /** [art] of a tile of [kind], with its number where one shows. */
    fun on(art: TileArt, kind: TileKind, smart: Boolean, games: Int, mode: String = this.mode): TileArt =
        if (counts(kind, smart, games, mode)) TileArt.Counted(art.bare, games) else art.bare

    /**
     * How far the number stands in from a tile's edges, as a share of its side, when its corners are rounded by
     * [corner] (a share too, half is a circle): far enough that the curve never cuts it.
     */
    fun inset(corner: Float): Float {
        val end = CHIP / 2f
        return maxOf(INSET, corner - end - (corner - end - CLEAR) / sqrt(2f))
    }

    /** The number's height, its room from a square edge, and from a round one. */
    private const val CHIP = 0.18f
    private const val INSET = 0.07f
    private const val CLEAR = 0.03f
}
