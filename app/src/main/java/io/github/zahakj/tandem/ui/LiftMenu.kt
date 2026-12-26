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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.data.Store
import kotlin.math.roundToInt

/*
 * The icon grid's lift (Y on a tile or an empty spot). The tile rises and grows a little right where it sits (it never
 * slides away), the grid behind blurs and dims, and a short card floats beside it: Open and Edit on a tile; on an empty
 * spot a few groups (New ›, Sort ›…) whose second level slides in where the card is. One highlight serves the whole
 * card: it appears as a small circle on the first row's icon, stretches into the full bar, and glides from row to row.
 * Pip sits on the card's top edge. B (or Y) puts everything back the way it came. See [MenuSpec.compact].
 */

/** The lifted item, its name, and the card beside it, all placed in window coordinates where the item sits. */
@Composable
internal fun LiftLayout(s: MenuSpec, lift: () -> Float) {
    val density = LocalDensity.current
    var self by remember { mutableStateOf(Offset.Zero) }
    val rtl = isRtl
    val from: Rect? = remember(s.routeKey) {
        ActionMenu.origin?.takeIf { it.isAttached }?.boundsInRoot()?.takeIf { it.width > 4f && it.height > 4f }
    }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { self = it.positionInRoot() }, contentAlignment = AbsoluteAlignment.TopLeft) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        fun px(d: androidx.compose.ui.unit.Dp) = with(density) { d.toPx() }
        val margin = px(14.dp)
        val listW = px(LiftCardWidth)
        val gap = px(20.dp)
        val nameH = px(46.dp)
        val src = from?.translate(-self.x, -self.y) ?: run {
            val side = px(120.dp)
            Rect(Offset(wPx * (if (rtl) 0.66f else 0.34f) - side / 2, hPx / 2 - side / 2), Size(side, side / s.aspect))
        }
        // It grows where it is, by up to a fifth and never past 190 dp, kept on the screen with room for its name.
        val grow = minOf(1.18f, px(190.dp) / src.width.coerceAtLeast(1f)).coerceAtLeast(1f)
        val tw = src.width * grow
        val th = src.height * grow
        val cx = src.center.x.coerceIn(margin + tw / 2, (wPx - margin - tw / 2).coerceAtLeast(margin + tw / 2))
        val cy = src.center.y.coerceIn(margin + th / 2, (hPx - margin - nameH - th / 2).coerceAtLeast(margin + th / 2))
        val target = Rect(Offset(cx - tw / 2, cy - th / 2), Size(tw, th))
        // The card goes on the end side (the right; the left in right to left) when it fits there, else on the side
        // with more room, and stays on the screen whatever happens.
        val roomRight = wPx - target.right - gap - margin
        val roomLeft = target.left - gap - margin
        val right = if ((if (rtl) roomLeft else roomRight) >= listW) !rtl else roomRight >= roomLeft
        // An empty spot shows no item: the card opens right where the spot is, from its edge.
        val near = if (s.showItem) (if (right) target.right + gap else target.left - gap - listW) else (if (right) src.left else src.right - listW)
        val listX = near.coerceIn(margin, (wPx - margin - listW).coerceAtLeast(margin))
        val round = ActionMenu.originRound
        androidx.compose.runtime.SideEffect { ActionMenu.lifted = target.translate(self).takeIf { s.showItem } }
        // The lifted item: drawn at its own size and moved and scaled in a layer, so nothing re-lays out per frame.
        if (s.showItem) Box(
            Modifier.absoluteOffset { IntOffset(src.left.roundToInt(), src.top.roundToInt()) }
                .size(with(density) { src.width.toDp() }, with(density) { src.height.toDp() })
                .graphicsLayer {
                    val p = lift()
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    translationX = (target.left - src.left) * p
                    translationY = (target.top - src.top) * p
                    val sc = 1f + (grow - 1f) * p
                    scaleX = sc; scaleY = sc
                    // Lifted from nowhere: there is no tile to land on, so it fades.
                    if (from == null) alpha = p.coerceIn(0f, 1f)
                    shape = RoundedCornerShape(percent = (round * 100).roundToInt().coerceIn(0, 50))
                    clip = true
                    shadowElevation = 30f * this.density * p.coerceIn(0f, 1.2f)
                    spotShadowColor = s.color
                    ambientShadowColor = s.color
                },
        ) { s.art() }
        // Its name under it, on the screen and clear of the card.
        if (s.showItem) {
            // Never under the card: on the card's side it stops short of it (a long name wraps to a second line).
            val lo = if (right) margin else maxOf(margin, listX + listW + px(8.dp))
            val hi = if (right) minOf(wPx - margin, listX - px(8.dp)) else wPx - margin
            val nameW = maxOf(tw, px(200.dp)).coerceAtMost((hi - lo).coerceAtLeast(tw))
            val nameX = (target.center.x - nameW / 2).coerceIn(lo, (hi - nameW).coerceAtLeast(lo))
            Column(
                Modifier.absoluteOffset { IntOffset(nameX.roundToInt(), (target.bottom + px(8.dp)).roundToInt()) }
                    .width(with(density) { nameW.toDp() })
                    .graphicsLayer { val p = lift().coerceIn(0f, 1f); alpha = p; translationY = (1f - p) * 12f * this.density },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ShrinkText(s.title, MaterialTheme.typography.titleMedium.onArtInk(), maxLines = 2, textAlign = TextAlign.Center)
                if (!s.subtitle.isNullOrBlank()) Text(
                    s.subtitle, style = MaterialTheme.typography.labelMedium.onArtInk(), color = lerp(s.color, Palette.Text, 0.45f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val fit = remember(maxHeight, s.actions.size, s.footer != null, s.pip, density.fontScale) { LiftFit.of(maxHeight, s.actions.size, s.footer != null, pipPerch(s.pip), density.fontScale) }
        Box(
            Modifier.absoluteOffset { IntOffset(listX.roundToInt(), 0) }.width(LiftCardWidth).fillMaxHeight().padding(vertical = fit.edge),
            contentAlignment = Alignment.CenterStart,
        ) {
            val perch = px(pipPerch(s.pip))
            Box(
                Modifier.graphicsLayer {
                    // The card (under Pip's perch) lined up with the item's middle, as far as the screen allows; Pip
                    // always stays on the screen with it.
                    val room = ((hPx - fit.edge.toPx() * 2) - size.height) / 2f
                    translationY = (cy - hPx / 2 - perch / 2).coerceIn(-room.coerceAtLeast(0f), room.coerceAtLeast(0f))
                },
            ) {
                if (rememberNextFrame(s.routeKey)) androidx.compose.runtime.CompositionLocalProvider(LocalLiftRow provides fit.row) { LiftCard(s, right, fit.footer, lift) }
            }
        }
    }
}

private val LiftCardWidth = 256.dp
private val LiftRowHeight = 44.dp
/** The rows' height on the card in hand: lower when a tile has many of them ([LiftFit]). */
private val LocalLiftRow = androidx.compose.runtime.staticCompositionLocalOf { LiftRowHeight }
/** Room above the first row and below the last, inside the scroll, for the highlight's halo and growth. */
private val LiftListRoom = 9.dp
private val RowShape = RoundedCornerShape(percent = 50)

/**
 * How a card with [row]-tall rows stands on the screen, [edge] from its top and bottom, so that every row of the first
 * level is whole: a tile with many of them has the card reach further, then lower rows, and gives up the hint under
 * them ([footer]) before any row is cut. More than that scrolls.
 */
internal class LiftFit(val row: androidx.compose.ui.unit.Dp, val edge: androidx.compose.ui.unit.Dp, val footer: Boolean) {
    companion object {
        /** The hint's line, as tall as its text makes it. */
        private fun footerRoom(font: Float) = maxOf(34.dp, 8.dp + 20.dp * font)

        fun of(screen: androidx.compose.ui.unit.Dp, rows: Int, footer: Boolean, perch: androidx.compose.ui.unit.Dp, font: Float = 1f): LiftFit {
            val wide = PanelMargin + 22.dp
            val ways = listOf(
                LiftFit(LiftRowHeight, wide, footer), LiftFit(LiftRowHeight, PanelMargin, footer), LiftFit(40.dp, PanelMargin, footer),
                LiftFit(LiftRowHeight, PanelMargin, false), LiftFit(40.dp, PanelMargin, false), LiftFit(38.dp, PanelMargin, false),
            )
            return ways.firstOrNull { w ->
                perch + LiftListRoom * 2 + w.row * rows + 2.dp * (rows - 1).coerceAtLeast(0) + (if (w.footer) footerRoom(font) else 0.dp) <= screen - w.edge * 2
            } ?: ways.last()
        }
    }
}

/**
 * A row's picture of its value (the edit screen's artwork, colour, hero and logo): 7 dp clear of the highlight's top
 * and bottom, and [RowEndRoom] in from its end, where the pill's round end (a 22 dp radius) is still 39 dp tall, so the
 * picture's corners stay inside the ring with room to spare.
 */
private val RowPictureHeight = LiftRowHeight - 14.dp
private val RowEndRoom = 12.dp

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
private fun LiftCard(s: MenuSpec, fromRight: Boolean, footer: Boolean, lift: () -> Float) {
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
        if (s.pip != PipPeek.None) {
            // Worried over something that can't be taken back, excited inside a group, happy otherwise (PipMoods).
            val mood = PipMoods.lift(focusedAction?.id, deeper = level != "main")
            PerchedPip(s.pip, mood, level, fromRight, still, lift)
        }
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth()
                .graphicsLayer {
                    val p = lift().coerceIn(0f, 1f)
                    alpha = p
                    translationX = (1f - p) * (if (fromRight) -34f else 34f) * density
                    val sc = 0.94f + 0.06f * p
                    scaleX = sc; scaleY = sc
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (fromRight) 0f else 1f, 0.5f)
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
                modifier = Modifier.weight(1f, fill = false),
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
                PaddedScrolling(LiftListRoom) { LiftRows(routeKey, rows, onFocus = { focusedAction = it }, scroll = scroll) }
            }
            // What else the button does here (hold to pick the tile up), on the first level only.
            if (footer && s.footer != null && level == "main") Row(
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

    /** The first time: there at once, as the circle (the whole bar when [still]). After that: glides to [top]. */
    suspend fun moveTo(top: Float, still: Boolean) {
        if (!placed) {
            y.snapTo(top)
            stretch.snapTo(if (still) 1f else 0f)
            placed = true
        } else if (still) y.snapTo(top) else y.animateTo(top, spring(0.8f, 600f))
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
 * The rows of one level, under one highlight: a pill that first shows as a circle on the focused row's icon, stretches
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
) {
    val tops = remember(routeKey) { mutableStateMapOf<Int, Float>() }
    // A row whose description takes two lines is taller: the highlight is as tall as the row it is on.
    val talls = remember(routeKey) { mutableStateMapOf<Int, Float>() }
    // By id: a row appearing or going away above it moves the highlight along with its row. Its place is kept for the
    // moment between a pressed row going away and the next one taking the highlight.
    var focusedId by remember(routeKey) { mutableStateOf<String?>(null) }
    val lastAt = remember(routeKey) { intArrayOf(-1) }
    val focused = rows.indexOfFirst { it.id == focusedId }.let { if (it >= 0) it else lastAt[0].coerceAtMost(rows.lastIndex) }
    lastAt[0] = focused
    val glide = remember(routeKey) { Glide() }
    val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
    val at = tops[focused]
    LaunchedEffect(focused, at) { glide.moveTo(at ?: return@LaunchedEffect, still) }
    // Its own effect: a glide starting while the circle stretches never stops the stretch halfway.
    LaunchedEffect(glide, glide.shown) { glide.open(still) }
    val color by animateColorAsState(rows.getOrNull(focused)?.color ?: Palette.Mint, if (still) tween(0) else tween(180), label = "lift-pill")
    val density = LocalDensity.current
    val rowH = with(density) { LocalLiftRow.current.toPx() }
    val stroke = with(density) { 2.dp.toPx() }
    val rtl = isRtl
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
    Box(
        round.then(if (scroll != null) Modifier.verticalScroll(scroll) else Modifier).padding(horizontal = 8.dp, vertical = LiftListRoom).drawBehind {
            val pill = glide.pill(size.width, rowH, rtl) ?: return@drawBehind
            if (focused < 0) return@drawBehind
            val w = pill.width
            val x = pill.left
            val top = pill.top
            val r = CornerRadius(rowH / 2f)
            val tall = maxOf(rowH, talls[focused] ?: rowH)
            val halo = Brush.horizontalGradient(listOf(color.copy(alpha = 0.26f), Color.Transparent), startX = if (rtl) x + w else x, endX = if (rtl) x else x + w)
            drawRoundRect(halo, Offset(x - stroke * 2, top - stroke * 2), Size(w + stroke * 4, tall + stroke * 4), CornerRadius(r.x + stroke * 2), alpha = 0.8f)
            val fill = Brush.horizontalGradient(listOf(color.copy(alpha = 0.3f), color.copy(alpha = 0.1f)), startX = if (rtl) x + w else x, endX = if (rtl) x else x + w)
            drawRoundRect(fill, Offset(x, top), Size(w, tall), r)
            val ring = Brush.linearGradient(listOf(lerp(color, Color.White, 0.6f), color, lerp(color, Color.White, 0.3f)), Offset(x, top), Offset(x + w, top + tall))
            drawRoundRect(ring, Offset(x + stroke / 2, top + stroke / 2), Size(w - stroke, tall - stroke), r, style = Stroke(stroke))
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // Each row is its own, not whatever stands at its place: a row that goes away takes only its own focus with it.
            rows.forEachIndexed { i, a -> androidx.compose.runtime.key(a.id) {
                LiftRow(
                    a, routeKey, a.id == target, i, ends.getOrPut(a.id) { FocusRequester() },
                    Modifier.onPlaced { tops[i] = it.positionInParent().y; talls[i] = it.size.height.toFloat() },
                    onFocused = { focusedId = a.id; onFocus(a) },
                )
            } }
        }
    }
}

/** One row of the card: an icon chip, the label (and a quieter line), a value, and › on a group. */
@Composable
private fun LiftRow(a: MenuAction, routeKey: String, wanted: Boolean, index: Int, requester: FocusRequester, modifier: Modifier, onFocused: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var pressed by remember { mutableStateOf(false) }
    val opens = a.children != null || a.choices != null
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
                ActionMenu.choosing = a.id
                Sounds.select()
            }
            else -> { a.onClick(); Sounds.select() }
        }
    }
    val hold = if (a.hold) rememberHold(holdHint(a.label.lowercase().removeSuffix("…"))) { a.onClick() } else null
    val color = a.color
    val tall = LocalLiftRow.current
    Row(
        // A row whose description takes two lines grows by what they need; the others keep the row's height.
        modifier.fillMaxWidth().heightIn(min = tall)
            .riseIn(routeKey, index, 8.dp, 0.96f, delayMs = menuRowDelay(index, wanted), spec = Flair.quick)
            .takesFocus(routeKey, a.id, wanted)
            .focusRequester(requester)
            .then(if (hold != null) Modifier.holdToConfirm(hold, requester).holdFill(hold, color, tall / 2) else Modifier)
            .sideSteps(a.step)
            .onFocusChanged { if (it.isFocused) { Sounds.move(); onFocused(); a.onFocus?.invoke() } else pressed = false }
            // Clipped to the highlight's own shape (a pill as tall as the row), so nothing in the row ever pokes out of it.
            .graphicsLayer {
                val sc = if (pressed) 0.97f else if (focused) 1.015f else 1f
                scaleX = sc; scaleY = sc
                shape = RowShape; clip = true
            }
            .focusable(interactionSource = interaction)
            .onKeyEvent { e ->
                val select = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.ButtonA
                if (!select) return@onKeyEvent false
                val was = pressed
                pressed = e.type == KeyEventType.KeyDown
                if (e.type == KeyEventType.KeyUp && was) click()
                true
            }
            .pointerInput(a) {
                detectTapGestures(
                    onPress = { pressed = true; tryAwaitRelease(); pressed = false },
                    onTap = { runCatching { requester.requestFocus() }; click() },
                )
            }
            // The icon chip sits in the pill's round start; the end leaves the pill's round end room for a picture or
            // a value (see [RowPictureHeight]).
            .padding(start = rowIconInset, end = RowEndRoom),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(30.dp).graphicsLayer { shape = RoundedCornerShape(if (a.art != null) 9.dp else 15.dp); clip = true }
                .background(color.copy(alpha = if (focused) 0.32f else 0.2f)).then(if (hold != null) Modifier.holdArc(hold, color) else Modifier),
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
        Column(Modifier.weight(1f).padding(vertical = if (two) 4.dp else 0.dp)) {
            ShrinkText(a.label, if (two) MaterialTheme.typography.titleSmall.copy(lineHeight = 18.sp) else MaterialTheme.typography.titleSmall, Modifier.fillMaxWidth(), maxLines = 1, minScale = 0.72f)
            // Two lines for the line under it: beside a value ("Peanuts Native") one line left it as "Plays the ve…".
            if (a.sub != null) ShrinkText(a.sub, MaterialTheme.typography.labelSmall.copy(lineHeight = 12.sp), Modifier.fillMaxWidth(), maxLines = if (tall < LiftRowHeight) 1 else 2, minScale = 0.66f, color = Palette.Muted)
        }
        if (a.preview != null) {
            Spacer(Modifier.width(8.dp))
            a.preview.invoke(RowPictureHeight)
        } else if (a.value != null) {
            Spacer(Modifier.width(6.dp))
            ValueChip(a.value, color, cycles = a.step != null && a.choices == null, maxWidth = 96.dp)
        }
        if (opens) {
            Spacer(Modifier.width(4.dp))
            GlyphIcon(Glyph.Chevron, color.copy(alpha = if (focused) 0.95f else 0.6f), Modifier.size(14.dp))
        }
    }
}
