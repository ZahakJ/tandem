package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.data.Store

/** Grid size, card shape and the other layout choices from Appearance, in one place for all screens. */
object Grid {
    // Getters, not lists kept: the labels are in the language of the moment.
    val sizes: List<Pair<String, String>>
        get() = listOf(
            "small" to Tx.s(R.string.home_grid_size_small), "medium" to Tx.s(R.string.home_grid_size_medium),
            "large" to Tx.s(R.string.home_grid_size_large), "huge" to Tx.s(R.string.home_grid_size_huge),
        ) + (4..8).filter { n -> n !in named || look.gridSize == "cols:$n" }.map { n -> "cols:$n" to Tx.p(R.plurals.home_grid_size_columns, n) }

    /** The four sizes that fit by themselves, and the columns each gives on this screen. */
    private val named: List<Int> get() = listOf("small", "medium", "large", "huge").map { columns(it, pageWidth) }

    /** The top screen's width in dp: where a system's games show. */
    private val pageWidth: Float get() = android.content.res.Resources.getSystem().displayMetrics.let { it.widthPixels / it.density }

    /** How wide a card of the size [size] is before the theme's scale: the grid fits as many as the page takes. */
    fun cellOf(size: String): Float = when (size) { "small" -> 84f; "large" -> 132f; "huge" -> 164f; else -> 104f }

    /**
     * The columns of games the size [size] gives on a page [widthDp] wide (22 dp at each side, 14 dp between cards,
     * as the page lays them out): a size by name fits what it can, "cols:n" is n.
     */
    fun columns(size: String, widthDp: Float = pageWidth, scale: Float = Themes.live.iconScale): Int =
        size.removePrefix("cols:").toIntOrNull()?.coerceIn(2, 12) ?: (((widthDp - 44f + 14f) / (cellOf(size) * scale + 14f)).toInt()).coerceAtLeast(1)

    /** The width in dp of the page of games last laid out ([counted]); 0 before the first. */
    @Volatile private var laidOut = 0f
    private val width: Float get() = laidOut.takeIf { it > 0f } ?: pageWidth

    /** The columns the size [size] has on the page of games on screen. */
    fun shownColumns(size: String): Int = columns(size, width)

    /** A card's width there with [n] columns. */
    fun cardWidth(n: Int): Dp = ((width - 44f + 14f) / n - 14f).dp

    /** The columns L1 and R1 go through there, with cards no narrower than 64 dp. */
    fun zoomRange(now: Int): IntRange = minOf(3, now)..maxOf(columns("", width, 64f / cellOf("")).coerceIn(3, 12), now)

    /** The size with [n] columns there: one by its name where that fits as many, so other screens keep to it. */
    fun sized(n: Int): String = listOf("medium", "large", "small", "huge").firstOrNull { shownColumns(it) == n } ?: "cols:$n"

    /** [cells] for the page of games, noting how wide it is. */
    fun counted(): GridCells = Counted(cells())

    private data class Counted(val of: GridCells) : GridCells {
        override fun androidx.compose.ui.unit.Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
            laidOut = availableSize / density + 44f
            return with(of) { calculateCrossAxisCellSizes(availableSize, spacing) }
        }
    }

    val shapes: List<Pair<String, String>>
        get() = listOf(
            "rounded" to Tx.s(R.string.home_card_shape_rounded), "square" to Tx.s(R.string.home_card_shape_square),
            "circle" to Tx.s(R.string.home_card_shape_circle), "portrait" to Tx.s(R.string.home_card_shape_portrait),
            "landscape" to Tx.s(R.string.home_card_shape_landscape),
        )
    val tileStyles: List<Pair<String, String>>
        get() = listOf(
            "pastel" to Tx.s(R.string.home_tile_style_pastel), "solid" to Tx.s(R.string.home_tile_style_solid),
            "glass" to Tx.s(R.string.home_tile_style_glass), "mono" to Tx.s(R.string.home_tile_style_mono),
        )

    fun label(list: List<Pair<String, String>>, id: String) = list.firstOrNull { it.first == id }?.second ?: id

    private val look get() = Store.settings.look

    /** The target width of one game card. */
    val cell: Dp
        get() = cellOf(look.gridSize).dp * Themes.live.iconScale

    fun cells(): GridCells = look.gridSize.removePrefix("cols:").toIntOrNull()?.let { GridCells.Fixed(it.coerceIn(2, 12)) }
        ?: GridCells.Adaptive(cell)

    /** Width / height of a game card (with room for the title underneath when titles are shown). */
    fun aspect(showTitles: Boolean): Float {
        val art = when (look.cardShape) { "portrait" -> 0.7f; "landscape" -> 1.45f; else -> 1f }
        return if (showTitles) art * 0.82f else art
    }

    /** The shape for game art cards, or the theme's standard card shape. */
    val gameShape: Shape
        get() = when (look.cardShape) {
            "circle" -> CircleShape
            "square" -> RoundedCornerShape(3.dp)
            else -> Palette.cardShape
        }

    /** The player chose a card shape of its own (wide, round): every cover fills it, whatever shape of cover they like. */
    val fixedShape: Boolean get() = look.cardShape == "landscape" || look.cardShape == "circle"

    /** [card] in a row for a game whose cover is [own], in the shape the player chose: as tall as the others, as wide as it is. */
    fun rowCard(card: DpSize, own: CoverArts.Art?): DpSize =
        if (own == null || fixedShape || io.github.zahakj.tandem.data.CoverRule.near(own.ratio, card.width / card.height)) card
        else DpSize(card.height * own.ratio, card.height)

    /** A game card in a horizontal row on the home screen. */
    val homeCard: DpSize
        get() {
            val base = cell.coerceIn(88.dp, 132.dp)
            return when (look.cardShape) {
                "portrait" -> DpSize(base * 0.78f, base * 1.12f)
                "landscape" -> DpSize(base * 1.5f, base)
                else -> DpSize(base, base)
            }
        }

    /**
     * [homeCard] for [game]: a Switch or Switch 2 game stands as its tall case at the row's height, at the shape
     * every view draws its case (Packaging.frontRatio), not a square with the case inside. A wide or round card
     * keeps its shape, the case standing inside it.
     */
    /**
     * One card size for a row of [games]: the cases' shape when every game in it is a Switch case, else [homeCard], so a
     * row never mixes tall cases with squares.
     */
    fun rowCard(games: List<io.github.zahakj.tandem.Game>): DpSize =
        games.firstOrNull()?.takeIf { _ -> games.all { io.github.zahakj.tandem.data.Packaging.casesFirst(it.platform.id) } }?.let { homeCard(it) } ?: homeCard

    fun homeCard(game: io.github.zahakj.tandem.Game): DpSize {
        val card = homeCard
        if (!io.github.zahakj.tandem.data.Packaging.casesFirst(game.platform.id) || fixedShape) return card
        val ratio = io.github.zahakj.tandem.data.Packaging.frontRatio(Cases.spec(game), null, null)
        return DpSize(card.height * ratio, card.height)
    }
}
