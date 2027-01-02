package io.github.zahakj.tandem.data

/**
 * The frame every icon on the icon grid wears ([Look.tileFrame]): a border in the icon's own colour that lies inside
 * its place, so no icon moves and none gets bigger when it is chosen. Pure sizes, in any unit.
 */
object TileFrame {
    const val NONE = "none"
    const val THIN = "thin"
    const val THICK = "thick"
    val ids = listOf(NONE, THIN, THICK)

    fun of(id: String?): String = id?.takeIf { it in ids } ?: NONE

    /** How wide the frame is, as a share of a single icon's side (a big one's frame is no wider). */
    fun share(id: String?): Float = when (id) { THIN -> 0.035f; THICK -> 0.075f; else -> 0f }

    /** The corner of the picture inside a frame [width] wide whose own corner is [corner]: the two curves run side by side. */
    fun inner(corner: Float, width: Float): Float = (corner - width).coerceAtLeast(0f)
}
