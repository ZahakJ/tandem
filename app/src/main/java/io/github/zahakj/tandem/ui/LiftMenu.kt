package io.github.zahakj.tandem.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import kotlin.math.roundToInt

/*
 * Every Y menu. What Y was pressed on stays where it is, whole and sharp, while the screen behind blurs and dims, and a
 * short card floats next to it: beside it when there is room, else under or over it, never on it and never at the
 * screen's edge. A tile or a cover rises and grows a little with its name under it; a wide row stays as it stands, for its
 * name is on it. On an empty spot of the icon grid only the card shows. Groups (New ›, Status ›, More… ›) open in place.
 * One highlight serves the whole card: it appears on the first row's icon, stretches over the whole row,
 * and glides from row to row. On the icon grid Pip sits on the card's top edge. B (or Y) puts everything back the way it
 * came. See [MenuSpec].
 */

/** Which way the card lies from what it is about. */
internal enum class LiftSide { Left, Right, Above, Below }

/** Where everything of a Y menu goes, in px. Pure, so it is unit tested (LiftPlaceTest). */
internal class LiftPlace(
    /** The item as lifted. */
    val item: Rect,
    val side: LiftSide,
    /** The card's left edge and width, and the band of the screen it may use. */
    val cardLeft: Float, val cardWidth: Float, val top: Float, val bottom: Float,
    /** The item is a row across the screen: it neither grows nor moves, and says its own name. */
    val row: Boolean,
) {
    companion object {
        /**
         * [src] is the item, on a [w] × [h] screen; the card is [card] wide (a tenth less beside a row that leaves it that) and would like to be [wants] tall. [edge] is
         * kept clear round the item and [rim] round the card, [gap] between item and card, [name] under an item that has its name there; [most] is as
         * wide as growing makes one. [whole]: the item is the screen's own picture of it (a row may stay a row). [least]: where neither under
         * nor over it so much of the card has room, a big item is made smaller and the card stands beside it.
         */
        fun of(src: Rect, w: Float, h: Float, card: Float, wants: Float, edge: Float, gap: Float, name: Float, most: Float, rtl: Boolean, whole: Boolean, rim: Float = edge, least: Float = 0f): LiftPlace {
            val row = whole && src.width > src.height * 2.4f
            val under = if (row) 0f else name
            val grow = if (row) 1f else minOf(1.18f, most / src.width.coerceAtLeast(1f), (h - edge * 2 - under) / src.height.coerceAtLeast(1f)).coerceAtLeast(1f)
            val tw = src.width * grow
            val th = src.height * grow
            var cx = if (row) src.center.x else src.center.x.coerceIn(edge + tw / 2, (w - edge - tw / 2).coerceAtLeast(edge + tw / 2))
            val cy = if (row) src.center.y else src.center.y.coerceIn(edge + th / 2, (h - edge - under - th / 2).coerceAtLeast(edge + th / 2))
            val roomRight = w - (cx + tw / 2) - gap - rim
            val roomLeft = (cx - tw / 2) - gap - rim
            // On the end side (the right; the left in right to left) when it fits there, else on the side with more room.
            var right = if ((if (rtl) roomLeft else roomRight) >= (if (row) card * 0.9f else card)) !rtl else roomRight >= roomLeft
            val wide = if (row) maxOf(roomLeft, roomRight).coerceIn(card * 0.9f, card) else card
            var beside = maxOf(roomLeft, roomRight) >= wide
            // A cover in the middle of a narrow screen moves over by just what the card needs.
            if (!beside && !row && tw + gap + card + edge + rim <= w) {
                beside = true
                if (roomRight == roomLeft) right = !rtl
                cx = if (right) w - rim - card - gap - tw / 2 else rim + card + gap + tw / 2
            }
            val item = Rect(Offset(cx - tw / 2, cy - th / 2), Size(tw, th))
            if (beside) return LiftPlace(item, if (right) LiftSide.Right else LiftSide.Left, if (right) item.right + gap else item.left - gap - wide, wide, 0f, h, row)
            // No room on either side: under it, or over it when only that is tall enough, or else wherever there is more.
            val below = h - rim - item.bottom - under - gap
            val above = item.top - gap - rim
            val small = w - rim - card - gap - edge
            if (!row && maxOf(below, above) < minOf(least, wants) && small > src.width * 0.3f) {
                val by = small / src.width
                val high = src.height * by
                val y = src.center.y.coerceIn(edge + high / 2, (h - edge - under - high / 2).coerceAtLeast(edge + high / 2))
                val x = if (rtl) w - edge - small else edge
                return LiftPlace(Rect(Offset(x, y - high / 2), Size(small, high)), if (rtl) LiftSide.Left else LiftSide.Right, if (rtl) x - gap - card else x + small + gap, card, 0f, h, false)
            }
            val down = below >= wants || (above < wants && below >= above)
            // From the item's start, where a row has its name.
            val left = (if (rtl) item.right - card else item.left).coerceIn(rim, (w - rim - card).coerceAtLeast(rim))
            return if (down) LiftPlace(item, LiftSide.Below, left, card, item.bottom + under + gap, h - rim, row)
            else LiftPlace(item, LiftSide.Above, left, card, rim, item.top - gap, row)
        }
    }
}

/** The lifted item, its name, and the card next to it, all placed in window coordinates where the item sits. */
@Composable
internal fun LiftLayout(s: MenuSpec, lift: () -> Float) {
    val density = LocalDensity.current
    var self by remember { mutableStateOf(Offset.Zero) }
    val rtl = isRtl
    // Under a place that fills the screen (the Journal) lies the button it was opened from: nothing to lift, and what is behind isn't drawn.
    val slot = LocalScreenSlot.current
    val hidden = remember(s.routeKey) { PlaceCover.covers(slot) }
    androidx.compose.runtime.DisposableEffect(s.routeKey) { if (!hidden) ActionMenu.about = ActionMenu.originLit; onDispose { ActionMenu.about = null } }
    val origin = remember(s.routeKey) { ActionMenu.origin?.takeIf { it.isAttached && !hidden } }
    // The screen's own picture of it, but on the icon grid, which draws its tile afresh.
    val behind = remember(s.routeKey) { if (s.compact) null else ActionMenu.behind(origin) }
    // Its place, and with its picture the highlighted look's: a little bigger and higher. Moved along from this menu, the
    // item is lifted from where it stands then: its picture is cut out of the screen's, and the old place shows its neighbour.
    val seen = remember(s.routeKey) { ActionMenu.originSeen }
    val last = remember(s.routeKey) { arrayOfNulls<Rect>(1) }
    val now = {
        origin?.takeIf { it.isAttached }?.boundsInRoot()?.takeIf { it.width > 4f && it.height > 4f }?.let { if (behind != null) seen?.invoke(it) ?: it else it }?.also { last[0] = it } ?: last[0]
    }
    val from: Rect? = remember(s.routeKey, ActionMenu.moves.intValue) { now() }
    val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
    val stands by androidx.compose.runtime.key(s.routeKey) {
        androidx.compose.animation.core.animateRectAsState(from ?: Rect.Zero, if (still) androidx.compose.animation.core.snap() else Motion.timed(120), label = "lift-from")
    }
    val lit = remember(s.routeKey) { ActionMenu.originLit != null }
    val words = androidx.compose.ui.text.rememberTextMeasurer()
    val titleStyle = MaterialTheme.typography.titleMedium
    val underStyle = MaterialTheme.typography.labelMedium
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { self = it.positionInRoot() }, contentAlignment = AbsoluteAlignment.TopLeft) {
        val wPx = constraints.maxWidth.toFloat()
        // With one screen the menu says its own buttons at the foot, and everything of it ends above them.
        val alone = ScreenRoles.alone
        val tall = if (alone) maxHeight - OneFoot.room + FootOver else maxHeight
        val hPx = with(density) { tall.toPx() }
        fun px(d: androidx.compose.ui.unit.Dp) = with(density) { d.toPx() }
        val margin = px(14.dp)
        val edge = px(24.dp)
        val fullW = px(LiftCardWidth)
        val src = (if (from != null) stands else null)?.translate(-self.x, -self.y) ?: run {
            val side = px(120.dp)
            Rect(Offset(wPx * (if (rtl) 0.66f else 0.34f) - side / 2, hPx / 2 - side / 2), Size(side, side / s.aspect))
        }
        // Pip gives up its seat before a row does.
        val pip = if (LiftFit.tall(38.dp, s.actions.size, false, pipPerch(s.pip), density.fontScale, density) <= tall - PanelMargin * 2) s.pip else PipPeek.None
        val perch = pipPerch(pip)
        val says = s.named && behind != null
        val gap = px(20.dp)
        // Large text may wrap the line under the name, too, before it is cut.
        val under2 = if (density.fontScale > 1.15f || oneNarrow) 2 else 1
        // As tall as its words need beneath it, where the card leaves them no more than its own width and the gap.
        val under = remember(s.title, s.subtitle, src.width, s.compact, titleStyle, density) {
            if (s.compact) px(46.dp) else {
                val room = androidx.compose.ui.unit.Constraints(maxWidth = (minOf(src.width * 1.18f, maxOf(px(190.dp), src.width)) + px(12.dp)).roundToInt().coerceAtLeast(1))
                words.measure(s.title, titleStyle, maxLines = 2, constraints = room).size.height +
                    (if (s.subtitle.isNullOrBlank()) 0 else words.measure(s.subtitle, underStyle, maxLines = under2, constraints = room).size.height) + px(8.dp)
            }
        }
        val place = LiftPlace.of(
            src, wPx, hPx, fullW, px(LiftFit.tall(LiftRowHeight, s.actions.size, s.footer != null, perch, density.fontScale, density)),
            edge = if (s.compact) margin else edge, gap = gap, name = if (says) 0f else under, most = px(190.dp), rtl = rtl, whole = behind != null, rim = margin,
            // A big tile on the smaller screen left the card half a row over it: there, too, the tile makes room.
            least = px(LiftFit.tall(LiftRowHeight, 4, false, if (alone) 0.dp else perch, density.fontScale, density)),
        )
        val target = place.item
        // Over a tool the game stands in the middle of its page: that steps well back, or the name lies on somebody else's picture.
        val veil = Palette.Night
        val deep = if (Themes.live.dark) 0.8f else 0.9f
        if (hidden && s.showItem) Box(Modifier.fillMaxSize().drawBehind { drawRect(veil, alpha = deep * lift().coerceIn(0f, 1f)) })
        val listW = if (s.showItem) place.cardWidth else fullW
        // An empty spot shows no item: the card opens right where the spot is, from its edge.
        val open = if (s.showItem) place.side else if ((if (rtl) src.right else wPx - src.left) >= listW + margin) (if (rtl) LiftSide.Left else LiftSide.Right) else if (rtl) LiftSide.Right else LiftSide.Left
        val near = if (s.showItem) place.cardLeft else if (open == LiftSide.Right) src.left else src.right - listW
        val listX = near.coerceIn(margin, (wPx - margin - listW).coerceAtLeast(margin))
        val round = ActionMenu.originRound
        val shapeOf = remember(s.routeKey) { ActionMenu.originShape }
        androidx.compose.runtime.SideEffect { ActionMenu.lifted = target.translate(self).takeIf { s.showItem } }
        // The lifted item: drawn at its own size and moved and scaled in a layer, so nothing re-lays out per frame.
        val grow = target.width / src.width.coerceAtLeast(1f)
        // Its place in the picture of the screen behind, as last drawn.
        val own = remember(s.routeKey) { arrayOfNulls<Rect>(1) }
        if (s.showItem) Box(
            Modifier.absoluteOffset { IntOffset(src.left.roundToInt(), src.top.roundToInt()) }
                .size(with(density) { src.width.toDp() }, with(density) { src.height.toDp() })
                .graphicsLayer {
                    val p = lift()
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    // "Customize this…": the home steps back while the menu goes, so the item lands where its tile is by then.
                    val tile = own[0]?.takeIf { Studio.open }?.let { behind?.inRoot(it) }?.translate(-self.x, -self.y) ?: src
                    translationX = (tile.left - src.left) * (1f - p) + (target.left - src.left) * p
                    translationY = (tile.top - src.top) * (1f - p) + (target.top - src.top) * p
                    val rest = tile.width / src.width.coerceAtLeast(1f)
                    val sc = rest + (grow - rest) * p
                    scaleX = sc; scaleY = sc
                    // Lifted from nowhere: there is no tile to land on, so it fades.
                    if (from == null) alpha = p.coerceIn(0f, 1f)
                    shape = shapeOf?.takeIf { behind != null } ?: RoundedCornerShape(percent = (round * 100).roundToInt().coerceIn(0, 50))
                    clip = true
                    shadowElevation = 30f * this.density * p.coerceIn(0f, 1.2f)
                    spotShadowColor = s.color
                    ambientShadowColor = s.color
                }
                .testTag(LIFTED_TAG)
                .then(if (behind == null || from == null) Modifier else {
                    // A row is often clear between its words: a ground of its own keeps the blur from showing through.
                    val ring = lerp(Palette.highlightFor(s.color), Palette.Text, 0.2f)
                    val ground = if (place.row) Palette.Card.copy(alpha = 1f) else Color.Transparent
                    Modifier.drawBehind {
                        drawRect(ground)
                        // Where it is in this frame, which [from] knows only in the next.
                        ActionMenu.moves.intValue
                        val cut = (if (origin?.isAttached == true) null else own[0]) ?: behind.inPicture(now() ?: from)
                        own[0] = cut
                        translate(-cut.left, -cut.top) { drawLayer(behind.picture) }
                        // One that doesn't keep its highlight's look gets a ring, so it is plain which one this is.
                        if (!lit) drawOutline(
                            (shapeOf ?: RoundedCornerShape(percent = (round * 100).roundToInt().coerceIn(0, 50))).createOutline(size, layoutDirection, this), ring, alpha = lift().coerceIn(0f, 1f), style = Stroke(4.dp.toPx()),
                        )
                    }
                }),
        ) { if (behind == null) s.art() }
        // Its name under it, on the screen and clear of the card. A row says its own.
        if (s.showItem && !place.row && !says) {
            // Never under the card: on the card's side it stops short of it (a long name wraps to a second line).
            val side = if (s.compact) margin else edge
            val lo = if (place.side == LiftSide.Left) maxOf(side, listX + listW + px(8.dp)) else side
            val hi = if (place.side == LiftSide.Right) minOf(wPx - side, listX - px(8.dp)) else wPx - side
            // As wide as its words, so it stays under the middle of the item wherever it can.
            val long = remember(s.title, s.subtitle, titleStyle, underStyle) {
                maxOf(words.measure(s.title, titleStyle, maxLines = 1).size.width, s.subtitle?.let { words.measure(it, underStyle, maxLines = 1).size.width } ?: 0) + px(4.dp)
            }
            val nameW = maxOf(target.width, long.coerceAtMost(px(200.dp))).coerceAtMost((hi - lo).coerceAtLeast(target.width))
            val nameX = (target.center.x - nameW / 2).coerceIn(lo, (hi - nameW).coerceAtLeast(lo))
            Column(
                Modifier.absoluteOffset { IntOffset(nameX.roundToInt(), (target.bottom + px(8.dp)).roundToInt()) }
                    .width(with(density) { nameW.toDp() })
                    .graphicsLayer { val p = lift().coerceIn(0f, 1f); alpha = p; translationY = (1f - p) * 12f * this.density },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ShrinkText(s.title, MaterialTheme.typography.titleMedium.onArtInk(), maxLines = 2, textAlign = TextAlign.Center)
                if (!s.subtitle.isNullOrBlank()) ShrinkText(s.subtitle, MaterialTheme.typography.labelMedium.onArtInk(), maxLines = under2, minScale = 0.7f, color = lerp(s.color, Palette.Text, 0.45f), textAlign = TextAlign.Center)
            }
        }
        // Beside the item the card has the screen's height; over or under it, what is left there.
        val beside = open == LiftSide.Left || open == LiftSide.Right
        val room = if (beside) tall else with(density) { (place.bottom - place.top).toDp() } + PanelMargin * 2
        val fit = remember(room, s.actions.size, s.footer != null, pip, density) { LiftFit.of(room, s.actions.size, s.footer != null, perch, density.fontScale, low = alone, on = density) }
        // The tallest a level may be: whole rows only.
        val most = LiftFit.whole(room - (if (beside) fit.edge else PanelMargin) * 2 - perch, fit.row, density)
        Box(
            if (beside) Modifier.absoluteOffset { IntOffset(listX.roundToInt(), 0) }.width(with(density) { listW.toDp() }).height(tall).padding(vertical = fit.edge)
            else Modifier.absoluteOffset { IntOffset(listX.roundToInt(), place.top.roundToInt()) }.width(LiftCardWidth).height(with(density) { (place.bottom - place.top).toDp() }),
            contentAlignment = when (open) { LiftSide.Below -> Alignment.TopStart; LiftSide.Above -> Alignment.BottomStart; else -> Alignment.CenterStart },
        ) {
            Box(
                Modifier.graphicsLayer {
                    // The card (under Pip's perch) lined up with the item's middle, as far as the screen allows; Pip
                    // always stays on the screen with it.
                    if (beside) {
                        val spare = ((hPx - fit.edge.toPx() * 2) - size.height) / 2f
                        translationY = (target.center.y - hPx / 2 - perch.toPx() / 2).coerceIn(-spare.coerceAtLeast(0f), spare.coerceAtLeast(0f))
                    }
                }.testTag(LIFT_CARD_TAG),
            ) {
                if (rememberNextFrame(s.routeKey)) androidx.compose.runtime.CompositionLocalProvider(LocalLiftRow provides fit.row) { LiftCard(s, pip, open, fit.footer, most, lift) }
            }
        }
        if (alone) MenuFoot(s, Modifier.align(AbsoluteAlignment.BottomLeft), lift)
    }
}

/** How far the card may reach into the foot's room, whose hints have air over them already. */
private val FootOver = 8.dp

/** With one screen: the menu's own buttons where the page has its, bright over the dim. */
@Composable
private fun MenuFoot(s: MenuSpec, modifier: Modifier, lift: () -> Float) {
    androidx.compose.runtime.DisposableEffect(Unit) { ActionMenu.atFoot = true; onDispose { ActionMenu.atFoot = false } }
    val deeper = ActionMenu.group != null || ActionMenu.choosing != null || s.page != null
    Box(modifier.fillMaxWidth().height(OneFoot.room).padding(horizontal = 8.dp).graphicsLayer { alpha = lift().coerceIn(0f, 1f) }.testTag(LIFT_FOOT_TAG), contentAlignment = Alignment.Center) {
        HintPill {
            FitHints {
                ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
                ButtonHint("B", Tx.s(if (deeper) R.string.common_back else R.string.common_close), Palette.Lavender)
            }
        }
    }
}

const val LIFT_FOOT_TAG = "lift-foot"
const val LIFTED_TAG = "lifted"
const val LIFT_CARD_TAG = "lift-card"

internal val LiftCardWidth = 256.dp
internal val LiftRowHeight = 44.dp
/** The rows' height on the card in hand: lower when a tile has many of them ([LiftFit]). */
private val LocalLiftRow = androidx.compose.runtime.staticCompositionLocalOf { LiftRowHeight }
/** Room above the first row and below the last, inside the scroll, for the highlight's halo and growth. */
internal val LiftListRoom = 9.dp

/**
 * How a card with [row]-tall rows stands on the screen, [edge] from its top and bottom, so that every row of the first
 * level is whole: a tile with many of them has the card reach further, then lower rows, and gives up the hint under
 * them ([footer]) before any row is cut. More than that scrolls.
 */
internal class LiftFit(val row: androidx.compose.ui.unit.Dp, val edge: androidx.compose.ui.unit.Dp, val footer: Boolean) {
    companion object {
        /** The hint's line, as tall as its text makes it. */
        private fun footerRoom(font: Float) = maxOf(34.dp, 8.dp + 20.dp * font)

        /** How tall a card with [rows] rows is, Pip on it included. */
        fun tall(row: androidx.compose.ui.unit.Dp, rows: Int, footer: Boolean, perch: androidx.compose.ui.unit.Dp, font: Float, screen: Density = Plain) =
            perch + list(row, rows, screen) + (if (footer) footerRoom(font) else 0.dp)

        private val Plain = Density(1f)

        /**
         * A list of [rows] rows as tall as it is laid out on [screen]: each row, each gap and the room at the ends is a whole
         * number of pixels. Added up in dp, ten rows came out a pixel or more taller than the card, which then had an arrow with nothing under it.
         */
        fun list(row: androidx.compose.ui.unit.Dp, rows: Int, screen: Density): androidx.compose.ui.unit.Dp = with(screen) {
            (LiftListRoom.roundToPx() * 2 + row.roundToPx() * rows + 2.dp.roundToPx() * (rows - 1).coerceAtLeast(0)).toDp()
        }

        /** The tallest a list in [room] may be with no row cut at its foot. */
        fun whole(room: androidx.compose.ui.unit.Dp, row: androidx.compose.ui.unit.Dp, screen: Density = Plain): androidx.compose.ui.unit.Dp {
            val rows = with(screen) { ((room.toPx() + 0.01f).toInt() - LiftListRoom.roundToPx() * 2 + 2.dp.roundToPx()) / (row.roundToPx() + 2.dp.roundToPx()) }.coerceAtLeast(1)
            return list(row, rows, screen)
        }

        /** [low]: with one screen, where the foot takes some of it, rows may be lower still. */
        fun of(screen: androidx.compose.ui.unit.Dp, rows: Int, footer: Boolean, perch: androidx.compose.ui.unit.Dp, font: Float = 1f, low: Boolean = false, on: Density = Plain): LiftFit {
            val wide = PanelMargin + 22.dp
            val ways = listOf(
                LiftFit(LiftRowHeight, wide, footer), LiftFit(LiftRowHeight, PanelMargin, footer), LiftFit(40.dp, PanelMargin, footer),
                LiftFit(LiftRowHeight, PanelMargin, false), LiftFit(40.dp, PanelMargin, false), LiftFit(38.dp, PanelMargin, false),
            ) + if (low) listOf(LiftFit(35.dp, PanelMargin, false)) else emptyList()
            return ways.firstOrNull { w ->
                tall(w.row, rows, w.footer, perch, font, on) <= screen - w.edge * 2
            } ?: ways[5]
        }
    }
}

/**
 * A row's picture of its value (the edit screen's artwork, colour, hero and logo): 7 dp clear of the highlight's top
 * and bottom, and [RowEndRoom] in from its end, where the pill's round end (a 22 dp radius) is still 39 dp tall, so the
 * picture's corners stay inside the ring with room to spare.
 */
private val RowPictureHeight = LiftRowHeight - 14.dp
internal val RowEndRoom = 12.dp

/** How big Pip is on a compact menu: a friend beside a tile, the host on an empty spot. */
private fun pipSize(p: PipPeek) = when (p) {
    PipPeek.None -> 0.dp
    PipPeek.Small -> 56.dp
    PipPeek.Big -> 76.dp
}

/** The room Pip takes above the card: its whole height, but for the bottom edge tucked behind the card's. */
private fun pipPerch(p: PipPeek) = pipSize(p) * 0.86f

/** The card: its rows (a group's or a page's when one is open) and Pip sitting on its top edge. */
@Composable
private fun LiftCard(s: MenuSpec, pip: PipPeek, side: LiftSide, footer: Boolean, most: androidx.compose.ui.unit.Dp, lift: () -> Float) {
    val fromRight = side == LiftSide.Right
    val beside = fromRight || side == LiftSide.Left
    val group = ActionMenu.group?.let { id -> s.actions.firstOrNull { it.id == id && it.children != null } }
    val pool = group?.children ?: s.actions
    val choosing = ActionMenu.choosing?.let { id -> pool.firstOrNull { it.id == id && it.choices != null } }
    val page = s.page
    val level = when {
        choosing != null -> "choose:${choosing.id}"
        page != null -> "page:${page.title}"
        group != null -> "group:${group.id}"
        else -> "main"
    }
    // A level opened or left: its highlight lands by itself, so no ticks until the player moves (before any row asks).
    remember(level) { Sounds.hushLanding() }
    var focusedAction by remember { mutableStateOf<MenuAction?>(null) }
    val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
    Column {
        if (pip != PipPeek.None) {
            // Worried over something that can't be taken back, excited inside a group, happy otherwise (PipMoods).
            val mood = PipMoods.lift(focusedAction?.id, deeper = level != "main")
            PerchedPip(pip, mood, level, fromRight, still, lift)
        }
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth()
                .graphicsLayer {
                    val p = lift().coerceIn(0f, 1f)
                    alpha = p
                    // Out from the item, whichever way it lies.
                    if (beside) translationX = (1f - p) * (if (fromRight) -34f else 34f) * density
                    else translationY = (1f - p) * (if (side == LiftSide.Below) -24f else 24f) * density
                    val sc = 0.94f + 0.06f * p
                    scaleX = sc; scaleY = sc
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (!beside) 0.5f else if (fromRight) 0f else 1f, if (beside) 0.5f else if (side == LiftSide.Below) 0f else 1f)
                    shape = RoundedCornerShape(Radius.XL); clip = true; shadowElevation = 22f * density
                }
                .background(Palette.Card.copy(alpha = 0.97f))
                .swallowTaps()
                .animateContentSize(if (still) tween(0) else spring(0.86f, 520f)),
        ) {
            val toEnd = if (isRtl) -1 else 1
            AnimatedContent(
                level,
                transitionSpec = {
                    val forward = targetState != "main" && (initialState == "main" || targetState.startsWith("choose:") || targetState.startsWith("page:"))
                    Motion.turn(if (forward) toEnd else -toEnd)
                },
                modifier = Modifier.weight(1f, fill = false).heightIn(max = most),
                label = "lift-level",
            ) { key ->
                val routeKey = s.routeKey + ":" + key
                val back: (String) -> MenuAction = { title -> MenuAction("back", title, Glyph.Back, Palette.Lavender) {
                    when {
                        key.startsWith("choose:") -> ActionMenu.choosing = null
                        key.startsWith("page:") -> page?.onBack?.invoke()
                        else -> ActionMenu.group = null
                    }
                } }
                // Where a level's rows come from is gone the moment it is left: it slides out with the rows it had, not
                // as the level that is coming in.
                val had = remember(key) { arrayOfNulls<List<MenuAction>>(1) }
                val rows: List<MenuAction> = when {
                    key != level && had[0] != null -> had[0]!!
                    key.startsWith("choose:") && choosing != null -> listOf(back(choosing.label)) + choosing.choices.orEmpty().mapIndexed { i, c ->
                        MenuAction("ch:$i", c.label, c.glyph ?: choosing.glyph, choosing.color, value = if (c.selected) "✓" else null, sub = c.sub, art = c.art) {
                            c.pick()
                            ActionMenu.choosing = null
                        }
                    }
                    key.startsWith("page:") && page != null -> listOf(back(page.title)) + page.actions
                    key.startsWith("group:") && group != null -> listOf(back(group.label)) + group.children.orEmpty()
                    else -> s.actions
                }.also { had[0] = it }
                val scroll = androidx.compose.foundation.rememberScrollState()
                Box {
                    PaddedScrolling(LiftListRoom) { LiftRows(routeKey, rows, onFocus = { focusedAction = it }, scroll = scroll, whole = ScreenRoles.alone) }
                    // Rows are never cut in half, so a small arrow says there are more. Not for the bare room past the last row.
                    val bare = if (ScreenRoles.alone) with(LocalDensity.current) { LiftListRoom.roundToPx() } else 0
                    val over by remember(scroll, bare) { androidx.compose.runtime.derivedStateOf { scroll.value > bare } }
                    val under by remember(scroll, bare) { androidx.compose.runtime.derivedStateOf { scroll.maxValue - scroll.value > bare } }
                    if (over) GlyphIcon(Glyph.Chevron, Palette.Muted, Modifier.align(Alignment.TopCenter).size(9.dp).graphicsLayer { rotationZ = if (toEnd > 0) -90f else 90f })
                    if (under) GlyphIcon(Glyph.Chevron, Palette.Muted, Modifier.align(Alignment.BottomCenter).size(9.dp).graphicsLayer { rotationZ = if (toEnd > 0) 90f else -90f })
                }
            }
            // What else the button does here (hold to pick the tile up), on the first level only.
            // Said on the other screen it takes no room here.
            if (s.footer != null && level == "main" && !hintsHere()) ButtonHint("Y", s.footer, Palette.Muted, tappable = false)
            else if (footer && s.footer != null && level == "main") Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { ButtonHint("Y", s.footer, Palette.Muted, tappable = false) }
        }
    }
}

/**
 * Pip, sitting on the card's top edge at its far end (away from the item), whole and in plain sight, above the rows so
 * it never covers a word or the highlight. It pops up from behind the card a moment after the card arrives, with a
 * little wobble, and ducks back behind it as it goes; it blinks and bobs while it waits (Pip's own idle), leans in
 * towards the card, hops when a group or page opens, and looks worried over a row that can't be taken back. Reduce
 * motion: simply there, still. The side follows the card, so it mirrors with the layout in right to left.
 */
@Composable
private fun PerchedPip(peek: PipPeek, mood: Int, level: String, fromRight: Boolean, still: Boolean, lift: () -> Float) {
    val size = pipSize(peek)
    // The host on an empty spot greets you; any Pip hops when a group or a page slides in.
    LaunchedEffect(Unit) {
        if (still || peek != PipPeek.Big) return@LaunchedEffect
        kotlinx.coroutines.delay(320)
        PipMind.cheer()
    }
    val firstLevel = remember { level }
    LaunchedEffect(level) { if (!still && level != firstLevel) PipMind.cheer() }
    // As tall as its perch; drawn before (so behind) the card, whose top edge hides Pip's bottom one.
    Box(Modifier.fillMaxWidth().height(pipPerch(peek))) {
        Pip(
            size, mood = mood,
            modifier = Modifier.align(if (fromRight) AbsoluteAlignment.BottomRight else AbsoluteAlignment.BottomLeft)
                .absoluteOffset(x = if (fromRight) (-16).dp else 16.dp)
                .graphicsLayer {
                    val p = if (still) 1f else ((lift() - 0.35f) / 0.65f).coerceIn(0f, 1f)
                    val tucked = size.toPx() * 0.14f
                    // Rises out from behind the card, growing a little; then sits, leaning towards the card's middle.
                    translationY = tucked + (1f - p) * size.toPx() * 0.7f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                    val sc = 0.7f + 0.3f * p
                    scaleX = sc; scaleY = sc
                    alpha = if (still) lift().coerceIn(0f, 1f) else p.coerceAtLeast(0.001f)
                    val lean = if (fromRight) -5f else 5f
                    rotationZ = lean + (1f - p) * (if (fromRight) 14f else -14f)
                },
        )
    }
}

/**
 * The gliding highlight's place and shape: where its pill is, and how far the small circle it first shows as has
 * stretched into the full bar. Everything [pill] reads is snapshot state, all of it read before it can return early, so
 * the drawing that calls it redraws the moment the pill is first placed and on every frame of the stretch. (A plain
 * flag once kept the drawing from reading the stretch at all: the circle stayed a circle until the highlight moved.)
 */
@Stable
internal class Glide {
    private val y = Animatable(0f)
    private val stretch = Animatable(0f)
    private var placed by mutableStateOf(false)
    val shown: Boolean get() = placed

    /** Where it is right now. */
    val top: Float get() = y.value

    /**
     * The first time: there at once, as the circle (the whole bar when [still]). After that: glides to [top], by [spec].
     * [lead]: how much of the way it has gone in the frame of the press itself, before the spring has it. [moved] is told
     * every place on the way: a list that scrolls along takes its own place from it.
     */
    suspend fun moveTo(top: Float, still: Boolean, spec: androidx.compose.animation.core.AnimationSpec<Float> = spring(0.8f, 600f), lead: Float = 0f, moved: (Float) -> Unit = {}) {
        if (!placed) {
            y.snapTo(top)
            stretch.snapTo(if (still) 1f else 0f)
            placed = true
            moved(top)
        } else if (still) { y.snapTo(top); moved(top) } else {
            if (lead > 0f && !y.isRunning) { val v = y.velocity; y.snapTo(y.value + (top - y.value) * lead); moved(y.value); y.animateTo(top, spec, v) { moved(value) } }
            else y.animateTo(top, spec) { moved(value) }
        }
    }

    /** Stretches the circle into the bar, in about a fifth of a second (at once when [still]). */
    suspend fun open(still: Boolean) {
        if (!placed) return
        if (still) stretch.snapTo(1f) else stretch.animateTo(1f, spring(0.8f, 700f))
    }

    /** The pill in a [full]-wide list of [rowH]-tall rows (its round end on the start side), or null before it is placed. */
    fun pill(full: Float, rowH: Float, rtl: Boolean): Rect? {
        val s = stretch.value.coerceIn(0f, 1f)
        val top = y.value
        if (!placed) return null
        val w = rowH + (full - rowH).coerceAtLeast(0f) * s
        val x = if (rtl) full - w else 0f
        return Rect(Offset(x, top), Size(w, rowH))
    }
}

/**
 * The rows of one level, under one highlight (a button's, AnswerRow.kt) that first shows on the focused row's icon, stretches
 * to the whole row as the list opens, and glides from row to row on a spring (in a layer: nothing recomposes as it moves).
 */
@Composable
internal fun LiftRows(
    routeKey: String, rows: List<MenuAction>, onFocus: (MenuAction) -> Unit,
    // The row to highlight; a screen with more than these rows on one focus route (the game edit screen's Art) passes its own.
    target: String? = rememberFocusTarget(routeKey, rows.map { it.id }),
    // The card's own scroll, when the rows may be taller than the room it has (a screen that scrolls them itself
    // passes none).
    scroll: androidx.compose.foundation.ScrollState? = null,
    // Rows of unequal height (large text): one the list's edge would cut isn't drawn, and takes no tap.
    whole: Boolean = false,
) {
    val tops = remember(routeKey) { mutableStateMapOf<Int, Float>() }
    // A row whose description takes two lines is taller: the highlight is as tall as the row it is on.
    val talls = remember(routeKey) { mutableStateMapOf<Int, Float>() }
    // By id: a row appearing or going away above it moves the highlight along with its row. Its place is kept for the
    // moment between a pressed row going away and the next one taking the highlight.
    // In a panel that glides in, the row it will be on has the highlight from the start, whole.
    val comes = LocalComesWhole.current
    var focusedId by remember(routeKey) { mutableStateOf(target.takeIf { comes }) }
    val lastAt = remember(routeKey) { intArrayOf(-1) }
    val focused = rows.indexOfFirst { it.id == focusedId }.let { if (it >= 0) it else lastAt[0].coerceAtMost(rows.lastIndex) }
    lastAt[0] = focused
    val glide = remember(routeKey) { Glide() }
    val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
    val at = tops[focused]
    LaunchedEffect(focused, at) { glide.moveTo(at ?: return@LaunchedEffect, still || comes && !glide.shown) }
    // Its own effect: a glide starting while the circle stretches never stops the stretch halfway.
    LaunchedEffect(glide, glide.shown) { glide.open(still) }
    val color by animateColorAsState(rows.getOrNull(focused)?.color ?: Palette.Mint, if (still) tween(0) else tween(180), label = "lift-pill")
    val density = LocalDensity.current
    val rowH = with(density) { LocalLiftRow.current.toPx() }
    val rtl = isRtl
    val ink = AnswerInk.theme
    val path = remember { Path() }
    // The padding is inside the scroll: room for the highlight's halo and growth at the first and last rows, which
    // scrolling brings into view with the row (PaddedScrolling).
    // The card's list goes round: Up from the first row is the last one, Down from the last the first. A held D-pad stops
    // at the end, so it never runs in circles.
    val ends = remember(routeKey) { HashMap<String, FocusRequester>() }
    val round = if (scroll == null || rows.size < 3) Modifier else Modifier.onPreviewKeyEvent { e ->
        val to = when (e.key) {
            Key.DirectionUp -> rows.last().takeIf { focused == 0 }
            Key.DirectionDown -> rows.first().takeIf { focused == rows.lastIndex }
            else -> null
        } ?: return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) ends[to.id]?.let { runCatching { it.requestFocus() } }
        true
    }
    fun seen(i: Int): Float {
        val view = scroll?.viewportSize ?: 0
        if (!whole || scroll == null || view == 0) return 1f
        val h = talls[i] ?: return 1f
        val top = (tops[i] ?: return 1f) + with(density) { LiftListRoom.toPx() } - scroll.value
        val shown = (minOf(top + h, view.toFloat()) - maxOf(top, 0f)) / h
        return ((shown - 0.93f) / 0.05f).coerceIn(0f, 1f)
    }
    // The first rows with the card, the others a few at a time in the next two frames, before their turn to come in is there: all of
    // them in one frame were more than it holds. A row that may grow (a line under it, two lines on a small screen) is with the first.
    val parted = scroll != null && !comes && !still && !oneNarrow
    var made by remember(routeKey) { mutableStateOf(0) }
    if (parted) LaunchedEffect(routeKey) { while (made < ROW_WAVES) { androidx.compose.runtime.withFrameNanos {}; made++ } }
    Box(
        round.then(if (scroll != null) Modifier.verticalScroll(scroll) else Modifier).padding(horizontal = 8.dp, vertical = LiftListRoom).drawBehind {
            val pill = glide.pill(size.width, rowH, rtl) ?: return@drawBehind
            if (focused < 0) return@drawBehind
            val tall = maxOf(rowH, talls[focused] ?: rowH)
            translate(pill.left, pill.top) { answerLight(ink.lit(color), pill.width, tall, 1f, 0f, path) }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // Each row is its own, not whatever stands at its place: a row that goes away takes only its own focus with it.
            rows.forEachIndexed { i, a -> androidx.compose.runtime.key(a.id) {
                val wave = if (!parted || a.id == target || a.sub != null) 0 else minOf(i / ROWS_A_WAVE, ROW_WAVES)
                if (wave > made) Spacer(Modifier.fillMaxWidth().height(LocalLiftRow.current))
                else LiftRow(
                    a, routeKey, a.id == target, i, wave, ends.getOrPut(a.id) { FocusRequester() },
                    Modifier.onPlaced { tops[i] = it.positionInParent().y; talls[i] = it.size.height.toFloat() }.then(if (whole) Modifier.graphicsLayer { alpha = seen(i) } else Modifier),
                    seen = { seen(i) > 0f },
                    onFocused = { focusedId = a.id; onFocus(a) },
                )
            } }
        }
    }
}

/** How many rows of a menu are made in one frame, and how many frames after the first have some. */
private const val ROWS_A_WAVE = 4
private const val ROW_WAVES = 2

/** One row of the card: an icon chip, the label (and a quieter line), a value, and › on a group. */
@Composable
private fun LiftRow(a: MenuAction, routeKey: String, wanted: Boolean, index: Int, wave: Int, requester: FocusRequester, modifier: Modifier, seen: () -> Boolean, onFocused: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var pressed by remember { mutableStateOf(false) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val click: () -> Unit = {
        when {
            a.children != null -> {
                // On what is chosen now (a status), else its first row.
                val at = routeKey.substringBeforeLast(":main") + ":group:" + a.id
                a.children.firstOrNull { it.value == "✓" }?.let { FocusMemory.remember(at, it.id) } ?: FocusMemory.forget(at)
                ActionMenu.group = a.id
                Sounds.select()
            }
            a.choices != null -> {
                // On the one chosen now.
                val at = (if (":group:" in routeKey) routeKey.substringBeforeLast(":group:") else routeKey.substringBeforeLast(":main")) + ":choose:" + a.id
                a.choices.indexOfFirst { it.selected }.let { i -> if (i >= 0) FocusMemory.remember(at, "ch:$i") else FocusMemory.forget(at) }
                ActionMenu.choosing = a.id
                Sounds.select()
            }
            else -> { a.onClick(); Sounds.select() }
        }
    }
    val size = androidx.compose.animation.core.animateFloatAsState(
        if (Motion.still) 1f else if (pressed) 0.97f else if (focused) 1.015f else 1f, Motion.press(pressed), label = "menu-row",
    )
    val hold = if (a.hold) rememberHold(holdHint(a.label.lowercase().removeSuffix("…")), a.label.removeSuffix("…")) { a.onClick() } else null
    val color = a.color
    val tall = LocalLiftRow.current
    Row(
        // A row whose description takes two lines grows by what they need; the others keep the row's height.
        modifier.fillMaxWidth().heightIn(min = tall)
            .riseIn(routeKey, index, 8.dp, 0.96f, delayMs = (menuRowDelay(index, wanted) - wave * 16L).coerceAtLeast(0L), spec = Flair.quick)
            .takesFocus(routeKey, a.id, wanted)
            .focusRequester(requester)
            .then(if (hold != null) Modifier.holdToConfirm(hold, requester).holdFill(hold, color, AnswerCorner) else Modifier)
            .sideSteps(a.step)
            .onFocusChanged { if (it.isFocused) { Sounds.landed(); onFocused(); a.onFocus?.invoke() } else pressed = false }
            // Clipped to the highlight's own shape, so nothing in the row ever pokes out of it.
            .graphicsLayer {
                val sc = size.value
                scaleX = sc; scaleY = sc
                shape = ButtonShape; clip = true
            }
            .focusable(interactionSource = interaction)
            .onKeyEvent { e ->
                val select = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.ButtonA
                if (!select) return@onKeyEvent false
                val was = pressed
                pressed = e.type == KeyEventType.KeyDown
                if (pressed && !was && e.nativeKeyEvent.repeatCount == 0) Sounds.press()
                if (e.type == KeyEventType.KeyUp && was) click()
                true
            }
            .pointerInput(a) {
                detectTapGestures(
                    onPress = { if (!seen()) return@detectTapGestures; pressed = true; tryAwaitRelease(); pressed = false },
                    onTap = { if (seen()) { runCatching { requester.requestFocus() }; click() } },
                    // A long press explains the row's value, when it has an explanation; otherwise nothing happens.
                    onLongPress = if (a.hold) null else hold@{ _: Offset ->
                        if (!seen()) return@hold
                        runCatching { requester.requestFocus() }
                        if (a.help != null) { Touch.buzz(haptic); Toasts.show(a.help, 5000) }
                    },
                )
            }
            .padding(start = rowIconInset, end = RowEndRoom),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiftFace(a, focused, tall, if (hold != null) Modifier.holdArc(hold, color) else Modifier)
    }
}

/** What a row shows: its icon chip, the label (and a quieter line), a value, and › on a group. In a tool's menu as well ([ToolMenu]). */
@Composable
internal fun RowScope.LiftFace(a: MenuAction, focused: Boolean, tall: androidx.compose.ui.unit.Dp, arc: Modifier = Modifier) {
    val color = a.color
    val opens = a.opens || a.children != null || a.choices != null
    Box(
        Modifier.size(30.dp).graphicsLayer { shape = RoundedCornerShape(9.dp); clip = true }
            .background(color.copy(alpha = if (focused) 0.32f else 0.2f)).then(arc),
        contentAlignment = Alignment.Center,
    ) {
        when {
            a.art != null -> a.art.invoke()
            a.icon != null -> Box(Modifier.size(22.dp)) { TIconGlyph(a.icon, color) }
            a.glyph != null -> Box(Modifier.size(19.dp)) { GlyphIcon(a.glyph, color) }
        }
    }
    Spacer(Modifier.width(10.dp))
    // A description may take two lines: then the label sits a little closer, and the row grows by what the lines
    // need, so the highlight's ring never runs over the feet of the last one.
    val two = a.sub != null && tall >= LiftRowHeight
    LabelFirst(Modifier.weight(1f), label = { Column(Modifier.padding(vertical = if (two) 4.dp else 0.dp)) {
        ShrinkText(a.label, if (two) MaterialTheme.typography.titleSmall.copy(lineHeight = 18.sp) else MaterialTheme.typography.titleSmall, Modifier.fillMaxWidth(), maxLines = if (oneNarrow && a.sub == null) 2 else 1, minScale = if (oneNarrow && a.sub == null) 0.8f else 0.72f)
        // Two lines for the line under it: beside a value ("Peanuts Native") one line left it as "Plays the ve…".
        if (a.sub != null) ShrinkText(a.sub, MaterialTheme.typography.labelSmall.copy(lineHeight = 12.sp), Modifier.fillMaxWidth().testTag("row-sub"), maxLines = if (tall < LiftRowHeight) 1 else 2, minScale = 0.66f, color = Palette.Muted)
    } }, value = if (a.preview != null) ({ a.preview.invoke(RowPictureHeight) })
        else if (a.value != null && oneNarrow && " · " in a.value) ({ HalvesChip(a.value, color, 96.dp) })
        else if (a.value != null) ({ ValueChip(a.value, color, cycles = a.step != null && a.choices == null, maxWidth = 96.dp) }) else null, gives = a.preview == null && a.sub == null)
    if (opens) {
        Spacer(Modifier.width(4.dp))
        GlyphIcon(Glyph.Chevron, color.copy(alpha = if (focused) 0.95f else 0.6f), Modifier.size(14.dp))
    }
}

/** A value of two halves ("Default · Don't change") on a small screen: one under the other when they don't fit side by side. */
@Composable
private fun HalvesChip(value: String, color: Color, maxWidth: androidx.compose.ui.unit.Dp) {
    val style = MaterialTheme.typography.labelMedium
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    BoxWithConstraints(Modifier.widthIn(max = maxWidth).padding(horizontal = 6.dp)) {
        val room = constraints.maxWidth
        val fits = remember(value, style, room) { measurer.measure(value, style, maxLines = 1, softWrap = false).size.width <= room }
        if (fits) Text(value, style = style, color = color, maxLines = 1, softWrap = false)
        else Column(horizontalAlignment = Alignment.End) { for (half in value.split(" · ", limit = 2)) FitText(half, style, color = color) }
    }
}

/**
 * A row's [label] and, at its end, its [value]. The value keeps its size while the label fits beside it; when both don't
 * (long words, large text) the value [gives] way first, down to [LeastValue], and only then does the label shrink.
 */
@Composable
private fun LabelFirst(modifier: Modifier, label: @Composable () -> Unit, value: (@Composable () -> Unit)?, gives: Boolean) {
    // On a small one-screen handheld the label has a second line to go to, so the value keeps its words.
    val least = if (oneNarrow) 96.dp else LeastValue
    androidx.compose.ui.layout.Layout(content = { Box { label() }; if (value != null) Box { value() } }, modifier) { ms, c ->
        val gap = 8.dp.roundToPx()
        val chip = ms.getOrNull(1)?.let {
            // Only a value that gives way asks how long the label is: that is a whole text laid out.
            fun left() = c.maxWidth - gap - ms[0].maxIntrinsicWidth(androidx.compose.ui.unit.Constraints.Infinity)
            it.measure(c.copy(minWidth = 0, minHeight = 0, maxWidth = if (gives) left().coerceIn(minOf(least.roundToPx(), c.maxWidth), c.maxWidth) else c.maxWidth))
        }
        val room = (c.maxWidth - (chip?.let { it.width + gap } ?: 0)).coerceAtLeast(0)
        val words = ms[0].measure(c.copy(minWidth = room, maxWidth = room, minHeight = 0))
        val h = maxOf(words.height, chip?.height ?: 0, c.minHeight)
        layout(c.maxWidth, h) {
            words.placeRelative(0, (h - words.height) / 2)
            chip?.placeRelative(c.maxWidth - chip.width, (h - chip.height) / 2)
        }
    }
}

private val LeastValue = 56.dp
