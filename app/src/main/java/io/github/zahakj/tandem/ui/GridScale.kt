package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Look

/*
 * The one scale the icon grid's size goes by: rows of icons, or columns where the grid scrolls up and down. L1 / R1, Icon
 * size and the layout switcher's Size all step along it, one row (or column) at a time. A grid that has not been told
 * how many ([Look.gridRows] 0) fits its rows by itself, and the first step from there goes to the row count beside the
 * one it shows.
 */
internal object GridScale {
    /** The smallest icon still easy to read and to touch; with the gap after it, about a fingertip. */
    val LEAST = 44.dp
    /** However large the screen. */
    const val MAX_ROWS = 8
    /** Columns of an up-and-down grid. */
    const val MIN_ACROSS = 4
    const val MAX_ACROSS = 10
    /** What the bottom screen shows of a larger number until it has been zoomed out there itself. */
    const val BELOW = 3

    /** The rows the grid shows now, on whichever screen it is. */
    var shown by mutableIntStateOf(3)
    /** How many rows, and columns, of icons no smaller than [LEAST] fit there. */
    var most by mutableIntStateOf(5)
    var mostAcross by mutableIntStateOf(MAX_ACROSS)

    /** The rows a grid on the bottom screen has: as many as chosen, no more than were ever chosen there. */
    fun below(rows: Int, below: Int): Int = if (rows <= 0) BELOW else rows.coerceAtMost(below.coerceIn(BELOW, MAX_ROWS))

    /** As many rows as fit [w] by [h] with icons no smaller than [LEAST]. */
    fun mostRows(w: Dp, h: Dp, mode: String, gap: Float, labels: Boolean): Int =
        (MAX_ROWS downTo 2).firstOrNull { gridMetrics(w, h, mode, 7, gap, labels, rows = it).tile >= LEAST } ?: 1

    fun mostColumns(w: Dp, h: Dp, gap: Float, labels: Boolean): Int =
        (MAX_ACROSS downTo MIN_ACROSS).firstOrNull { gridMetrics(w, h, "vertical", it, gap, labels).tile >= LEAST } ?: MIN_ACROSS

    fun vertical(l: Look): Boolean = l.gridScroll == "vertical"

    /** Where [l] is on the scale. */
    fun now(l: Look, bottom: Boolean = IconGrid.onBottom): Int = when {
        vertical(l) -> l.gridAcross.coerceIn(MIN_ACROSS, MAX_ACROSS)
        bottom -> below(l.gridRows, l.gridRowsBelow)
        l.gridRows > 0 -> l.gridRows.coerceAtMost(MAX_ROWS)
        else -> shown
    }

    /** The scale's two ends. What is shown is always on it, even where icons that small would not be offered. */
    fun range(l: Look, bottom: Boolean = IconGrid.onBottom): IntRange =
        if (vertical(l)) MIN_ACROSS..maxOf(mostAcross, now(l, bottom)) else 1..maxOf(most, now(l, bottom))

    /** [l] with [n] rows (columns, up and down). */
    fun with(l: Look, n: Int, bottom: Boolean = IconGrid.onBottom): Look = when {
        n == now(l, bottom) -> l
        vertical(l) -> l.copy(gridAcross = n)
        bottom -> l.copy(gridRows = n, gridRowsBelow = maxOf(BELOW, n))
        else -> l.copy(gridRows = n)
    }

    /**
     * The slot of the empty spot that was slot [i] of [old], [from] a line, once the grid shows [new] with [to] a line: in its
     * line and lane where the tiles kept theirs, else as many lines after the tile before it (as many slots in that tile's
     * own line), so the tiles beside it stay beside it. The nearest empty one if that is taken; null without any.
     */
    fun spotAfter(i: Int, from: Int, to: Int, old: List<String>, new: List<String>): Int? {
        val kept = old.indices.any { !isGapKey(old[it]) && !isCoveredKey(old[it]) && new.getOrNull(it) != old[it] }
        val lane = (i % from.coerceAtLeast(1)).coerceAtMost(to - 1)
        val last = (minOf(i, old.size) - 1 downTo 0).firstOrNull { !isGapKey(old[it]) && !isCoveredKey(old[it]) }
        val lines = if (last == null) 0 else i / from.coerceAtLeast(1) - last / from.coerceAtLeast(1)
        val moved = last?.let { new.indexOf(old[it]) } ?: -1
        val want = when {
            kept -> i / from.coerceAtLeast(1) * to + lane
            lines > 0 && moved >= 0 -> (moved / to + lines) * to + lane
            else -> i
        }
        fun far(n: Int) = kotlin.math.abs(n / to - want / to) * to + kotlin.math.abs(n % to - want % to)
        return new.indices.filter { isGapKey(new[it]) }.minByOrNull(::far)
    }

    fun name(l: Look, n: Int): String = Tx.p(if (vertical(l)) R.plurals.home_grid_size_columns else R.plurals.look_grid_rows_n, n)

    /** Every step, the biggest icons first. */
    fun options(l: Look): List<Pair<String, String>> = range(l).map { it.toString() to name(l, it) }
}

/** A press past the end of the scale: the icons give a little the way it asked, and spring back. */
@Composable
internal fun Modifier.zoomNudge(on: Boolean = true): Modifier {
    val push = remember { Animatable(0f) }
    val seen = remember { intArrayOf(IconGrid.nudged.first) }
    val (count, by) = IconGrid.nudged
    LaunchedEffect(count) {
        if (seen[0] == count) return@LaunchedEffect
        seen[0] = count
        if (on && !Motion.still) push.animateTo(0f, spring(0.5f, 900f), initialVelocity = -by * 1.1f)
    }
    return graphicsLayer { if (push.value != 0f) { val s = 1f + push.value; scaleX = s; scaleY = s } }
}
