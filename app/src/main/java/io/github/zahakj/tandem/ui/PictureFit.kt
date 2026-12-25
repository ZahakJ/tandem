package io.github.zahakj.tandem.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min

/**
 * How a small drawing sits in the box of a tile or a card: sized from the box, never from the page it is on, with
 * clear space on every side, in the middle. The tags name the pieces, so a sweep of every tile can measure them
 * ([TILE] holds a [BOX] or a [BLEED]; what is drawn in a box is [INK]; a [MARK] sits at a corner).
 */
internal object PictureFit {
    /** The least room between a drawing and the edge of its box. */
    val Clear = 8.dp

    /** The least room between words, or a small drawing, and the edge of the box behind them. */
    val Words = 2.5.dp

    /** The least room between a box and the box it lies in. */
    val Nested = 1.4.dp

    /** How far from the middle of a small box the one thing in it may sit. */
    val Middle = 1.5.dp

    /** What a measure may be out by: half a pixel of the screen, rounded up. */
    val Slack = 0.3.dp

    /** Within this of both ends of its box, a thing is meant to span it. */
    val Reach = 0.6.dp

    /** The biggest a glyph's round chip gets. */
    val GlyphMost = 44.dp

    const val TILE = "picture-tile"
    const val BOX = "picture-box"

    /** A box whose picture fills it on purpose (a miniature of a screen): nothing inside is measured. */
    const val BLEED = "picture-bleed"
    const val INK = "picture-ink"
    const val MARK = "picture-mark"

    /** The side of a glyph's chip in a box of [w] by [h]: six tenths of the shorter side, [most] at most, [Clear] kept. */
    fun glyph(w: Dp, h: Dp, most: Dp = GlyphMost): Dp {
        val short = min(w, h)
        return min(min(short * 0.6f, most), short - Clear * 2).coerceAtLeast(0.dp)
    }

    /** How much a drawing of [w] by [h] px is scaled in a box of [boxW] by [boxH] px: up to [most], [clear] px kept. */
    fun scale(boxW: Int, boxH: Int, w: Int, h: Int, clear: Float, most: Float): Float {
        if (w <= 0 || h <= 0) return 1f
        return minOf(most, (boxW - clear * 2) / w, (boxH - clear * 2) / h).coerceAtLeast(0f)
    }

    /** Whether [thing] runs from one side of [box] to the other; [px] is how many of their units make a dp. */
    fun across(box: Rect, thing: Rect, px: Float): Boolean =
        kotlin.math.abs(thing.left - box.left) < Reach.value * px && kotlin.math.abs(box.right - thing.right) < Reach.value * px

    /** Whether [thing] runs from the top of [box] to its bottom. */
    fun down(box: Rect, thing: Rect, px: Float): Boolean =
        kotlin.math.abs(thing.top - box.top) < Reach.value * px && kotlin.math.abs(box.bottom - thing.bottom) < Reach.value * px

    /**
     * The clear-space rule, for every sweep: the sides on which [thing] has less than [least] to the edge of [box],
     * each with the room it has in dp (below zero: it leaves the box). Empty when it keeps its room. [spans]: a thing
     * that runs from end to end of the box one way is meant to, and is not measured that way.
     */
    fun tight(box: Rect, thing: Rect, least: Dp, px: Float, spans: Boolean = false): List<String> {
        val need = least.value - Slack.value
        val l = (thing.left - box.left) / px
        val r = (box.right - thing.right) / px
        val u = (thing.top - box.top) / px
        val d = (box.bottom - thing.bottom) / px
        return buildList {
            if (!(spans && across(box, thing, px))) {
                if (l < need) add("left %.1f".format(java.util.Locale.ROOT, l))
                if (r < need) add("right %.1f".format(java.util.Locale.ROOT, r))
            }
            if (!(spans && down(box, thing, px))) {
                if (u < need) add("top %.1f".format(java.util.Locale.ROOT, u))
                if (d < need) add("bottom %.1f".format(java.util.Locale.ROOT, d))
            }
        }
    }

    /** How far, in dp, the middle of [thing] is from the middle of [box]. */
    fun offMiddle(box: Rect, thing: Rect, px: Float): Offset = (thing.center - box.center) / px
}

/** The box of a tile's or a card's picture. [bleed]: its picture fills it on purpose. */
internal fun Modifier.pictureBox(bleed: Boolean = false): Modifier = testTag(if (bleed) PictureFit.BLEED else PictureFit.BOX)

/** [glyph] on its round chip in the middle of the box it is in, sized from that box ([PictureFit.glyph]). */
@Composable
internal fun FitGlyph(glyph: Glyph, color: Color, modifier: Modifier = Modifier, most: Dp = PictureFit.GlyphMost) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        GlyphChip(glyph, color, PictureFit.glyph(maxWidth, maxHeight, most), Modifier.testTag(PictureFit.INK), round = true)
    }
}

/**
 * [content] at its own size in the middle of the box it is in, scaled up to [most] times and down as far as the box
 * asks, so [PictureFit.Clear] stays free on every side.
 */
@Composable
internal fun FitPicture(modifier: Modifier = Modifier, most: Float = 1f, content: @Composable () -> Unit) {
    Layout({ Box(Modifier.testTag(PictureFit.INK)) { content() } }, modifier.fillMaxSize()) { measurables, constraints ->
        val p = measurables.first().measure(Constraints())
        val w = if (constraints.hasBoundedWidth) constraints.maxWidth else p.width
        val h = if (constraints.hasBoundedHeight) constraints.maxHeight else p.height
        val s = PictureFit.scale(w, h, p.width, p.height, PictureFit.Clear.toPx(), most)
        layout(w, h) {
            p.placeWithLayer((w - p.width) / 2, (h - p.height) / 2) { scaleX = s; scaleY = s }
        }
    }
}
