package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.BarBoard
import io.github.zahakj.tandem.data.BarBoardFit
import io.github.zahakj.tandem.data.OwnPlace

/**
 * Bar icons, in the Studio: the top bar itself, large, and under it a shelf with Tandem's other apps in the place each
 * one stands (the home, the dock, only in Start). A picks one up, the pad or a finger carries it, A puts it down; one
 * picked up from the shelf goes straight up to the bar. The home follows once it is put down, so carrying never waits
 * for it. The board's rules are data/BarBoard.kt.
 */
internal object BarPicker {
    /** The row this is, by its English label. */
    const val ROW = "Bar icons"

    /** The icon under the highlight. */
    var at by mutableStateOf<String?>(null)
        private set

    /** The board while an icon is in the air; null: it is as the stores have it. */
    private var carried by mutableStateOf<BarBoard?>(null)

    /** Where the finger is on the board, in px, while it carries the icon. Read while drawing. */
    var finger by mutableStateOf<Offset?>(null)
        private set

    /** Set as the board is laid out: what stands over and under what. */
    internal var fit: BarBoardFit? = null

    val board: BarBoard get() = carried ?: BarBoard.of(OwnApps.state(Studio.ctx), OwnApps.spots(), at)
    val held: Boolean get() = carried != null

    fun start() { stop(); at = board.at }

    /** Let go of without putting it down: it is back where it was. */
    fun stop() { carried = null; finger = null }

    private fun show(b: BarBoard?) {
        if (b == null) { Sounds.error(); return }
        at = b.at
        if (b.held) carried = b
        Sounds.move()
    }

    fun pad(dx: Int, dy: Int) {
        if (finger != null) return
        val b = board
        val next = if (dx != 0) b.side(dx) else fit?.let { b.line(dy, it) }
        // An end met is quiet, as in every strip; only a full bar says so.
        if (next == null) { if (b.held && dy < 0 && b.at !in b.bar) full(); return }
        show(next)
    }

    /** L1 / R1: the icon under the highlight one along the bar, without picking it up. */
    fun nudge(by: Int) {
        val b = board
        if (b.held) { pad(by, 0); return }
        val next = b.at?.takeIf { it in b.bar }?.let { b.copy(held = true).side(by) } ?: run { Sounds.error(); return }
        keep(next)
        Sounds.move()
    }

    fun a() {
        val b = board
        val id = b.at ?: return
        if (b.held) { put(b); return }
        // From the shelf it rises into the bar, still in the hand; with the bar full it is carried along the shelf.
        val up = b.copy(held = true)
        carried = if (id in b.bar) up else up.put(id, OwnPlace.Bar) ?: up
        Feel.thump()
        Sounds.select()
    }

    /** B with an icon in the hand puts it back. */
    fun back(): Boolean {
        if (!held) return false
        stop()
        Sounds.back()
        return true
    }

    /** A tap: from the bar to the shelf, from the shelf to the bar. */
    fun tap(id: String) {
        stop()
        at = id
        val b = board.copy(at = id)
        val next = b.put(id, if (id in b.bar) OwnPlace.Start else OwnPlace.Bar) ?: return full()
        keep(next)
        Sounds.toggle(id in next.bar)
        Feel.thump()
    }

    fun lift(id: String, p: Offset) {
        stop()
        at = id
        carried = board.copy(at = id, held = true)
        finger = p
        Feel.thump()
        Sounds.select()
    }

    /** The finger moved to [p], [x] and [y] in the board's own measure. */
    fun drag(p: Offset, x: Float, y: Float) {
        val b = carried ?: return
        val f = fit ?: return
        finger = p
        val id = b.at ?: return
        val to = f.placeAt(x, y)
        val next = b.put(id, to, f.barIndex(x, y)) ?: return
        if (next == b) return
        carried = next
        Sounds.move()
    }

    fun drop() {
        val b = carried ?: return
        finger = null
        put(b)
    }

    private fun put(b: BarBoard) {
        keep(b)
        Sounds.confirm()
        Feel.thump()
    }

    private fun keep(b: BarBoard) {
        val ctx = Studio.ctx
        carried = null
        val id = b.at
        if (ctx != null && id != null) OwnApps.keep(ctx, id, b)
        Studio.noteRows()
    }

    private fun full() { Sounds.error(); Toasts.show(Tx.s(R.string.look_place_full)) }
}

/** The way an icon goes to its new spot: a soft spring for those making room, a quick one for what is in the hand. */
private fun glide(held: Boolean): FiniteAnimationSpec<Offset> = when {
    Motion.still -> snap()
    Motion.style == AnimationStyle.Minimal -> tween(110)
    held -> spring(0.82f, 900f)
    Motion.style == AnimationStyle.Bouncy -> spring(0.7f, 420f)
    else -> spring(0.9f, 420f)
}

/** Bar icons, held (see [BarPicker]): the same board under the home, on a screen of its own and in a panel. */
@Composable
internal fun HeldBar(row: SettingRow) {
    val board = BarPicker.board
    Column(Modifier.fillMaxSize()) {
        BarWords(row, board)
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = AbsoluteAlignment.TopLeft) {
            val density = LocalDensity.current
            val label = with(density) { MaterialTheme.typography.labelMedium.lineHeight.toDp() } + 6.dp
            val rtl = isRtl
            val fit = remember(board, maxWidth, maxHeight, label, rtl) { BarBoardFit.of(board, maxWidth.value, maxHeight.value, label.value, rtl) }
            androidx.compose.runtime.SideEffect { BarPicker.fit = fit }
            val latest by rememberUpdatedState(fit)
            // Where the finger came down: by the time it counts as a drag it may be over the icon beside.
            val pressed = remember { arrayOf(Offset.Zero) }
            Box(
                Modifier.fillMaxSize().testTag("bar-board")
                    .pointerInput(Unit) { detectTapGestures { p -> latest.hit(p.x / density.density, p.y / density.density)?.let(Studio::tapBarIcon) } }
                    .pointerInput(Unit) { awaitEachGesture { pressed[0] = awaitFirstDown(requireUnconsumed = false).position } }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { p -> latest.hit(pressed[0].x / density.density, pressed[0].y / density.density)?.let { if (Studio.dragsBar()) BarPicker.lift(it, p) } },
                            onDragEnd = { BarPicker.drop() }, onDragCancel = { BarPicker.stop() },
                        ) { change, _ ->
                            change.consume()
                            BarPicker.drag(change.position, change.position.x / density.density, change.position.y / density.density)
                        }
                    },
                contentAlignment = AbsoluteAlignment.TopLeft,
            ) {
                val over = if (board.held) board.at?.let(board::place) else null
                Ground(fit.bar, over == OwnPlace.Bar, Palette.NightDeep.copy(alpha = 0.7f), "bar-ground")
                for ((p, box) in fit.wells) key(p) {
                    Ground(box, over == p, Palette.Card.copy(alpha = 0.6f), "bar-well")
                    val at = animateFloatAsState(box.y, settle(), label = "bar-well-word")
                    Box(Modifier.absoluteOffset(box.x.dp, box.y.dp).size(box.w.dp, label).graphicsLayer { translationY = (at.value - box.y).dp.toPx() }, contentAlignment = Alignment.Center) {
                        ShrinkText(OwnApps.name(p), MaterialTheme.typography.labelMedium, Modifier.padding(horizontal = 8.dp), maxLines = 1, minScale = 0.7f, color = Palette.Muted)
                    }
                }
                for (id in board.all.sorted()) key(id) { fit.spots[id]?.let { BoardIcon(id, it, fit.icon, id == board.at, id == board.at && board.held) } }
            }
        }
    }
}

/** How a well under others moves up or down with them, as the icons on it do ([glide]). */
private fun settle(): FiniteAnimationSpec<Float> = when {
    Motion.still -> snap()
    Motion.style == AnimationStyle.Minimal -> tween(110)
    else -> spring(0.9f, 420f)
}

/** The bar's or a well's ground; [over]: what is in the hand is above it. Laid out where it ends up, drawn on its way there. */
@Composable
private fun Ground(b: BarBoardFit.Box, over: Boolean, color: Color, tag: String) {
    val lit = animateFloatAsState(if (over) 1f else 0f, Motion.fade(140), label = "bar-over")
    val accent = Palette.Accent
    val top = animateFloatAsState(b.y, settle(), label = "bar-ground-y")
    val tall = animateFloatAsState(b.h, settle(), label = "bar-ground-h")
    Box(
        Modifier.absoluteOffset(b.x.dp, b.y.dp).size(b.w.dp, b.h.dp).testTag(tag)
            .drawBehind {
                val w = 2.dp.toPx()
                val r = 20.dp.toPx()
                val y = (top.value - b.y).dp.toPx()
                val h = tall.value.dp.toPx()
                drawRoundRect(color, Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, h), androidx.compose.ui.geometry.CornerRadius(r))
                if (lit.value > 0.01f) drawRoundRect(
                    accent, Offset(w / 2, y + w / 2), androidx.compose.ui.geometry.Size(size.width - w, h - w),
                    androidx.compose.ui.geometry.CornerRadius(r - w / 2), Stroke(w), alpha = lit.value * 0.7f,
                )
            },
    )
}

/**
 * One icon. It is laid out once, at the size of the largest, and everything it does (gliding to its spot, following the
 * finger, growing in the hand) is read while drawing. Its ring is there in the frame that takes the press.
 */
@Composable
private fun BoxScope.BoardIcon(id: String, spot: BarBoardFit.Spot, size: Float, on: Boolean, held: Boolean) {
    val density = LocalDensity.current
    val target = with(density) { Offset(spot.x.dp.toPx(), spot.y.dp.toPx()) }
    val pos = remember { Animatable(target, Offset.VectorConverter) }
    // Let go by a finger, it glides from where the finger left it.
    val finger = if (held) BarPicker.finger != null else false
    val from = remember { arrayOfNulls<Offset>(1) }
    LaunchedEffect(target, finger) {
        if (finger) return@LaunchedEffect
        from[0]?.let { from[0] = null; pos.snapTo(it) }
        if (pos.value != target || pos.targetValue != target) pos.animateTo(target, glide(held))
    }
    val scale = animateFloatAsState(size / BarBoardFit.LARGE, Motion.move(), label = "bar-size")
    val up = animateFloatAsState(if (held) 1f else 0f, Motion.focus(), label = "bar-held")
    val lit = animateFloatAsState(if (on) 1f else 0f, if (on) snap() else Motion.fade(110), label = "bar-lit")
    val accent = Palette.Accent
    Box(
        Modifier.zIndex(if (held) 2f else if (on) 1f else 0f).size(BarBoardFit.LARGE.dp).graphicsLayer {
            val f = if (held) BarPicker.finger else null
            if (f != null) from[0] = f
            val p = f ?: from[0] ?: pos.value
            translationX = p.x - this.size.width / 2
            translationY = p.y - this.size.height / 2 - up.value * 5.dp.toPx()
            val s = scale.value * (0.9f + 0.05f * lit.value + 0.16f * up.value)
            scaleX = s; scaleY = s
        }.testTag("bar-icon:$id").drawBehind {
            val a = lit.value
            if (up.value > 0.01f) drawCircle(Color.Black, this.size.minDimension * 0.5f, center + Offset(0f, 9.dp.toPx() * up.value), alpha = 0.28f * up.value.coerceIn(0f, 1f))
            if (a > 0.01f) drawCircle(accent, this.size.minDimension / 2 + 3.5.dp.toPx(), style = Stroke(3.dp.toPx()), alpha = a)
        },
        contentAlignment = Alignment.Center,
    ) { BarButton(id, BarBoardFit.LARGE.dp) }
}

/** What the highlight is on: its name, and in one word where it stands. */
@Composable
private fun BarWords(row: SettingRow, board: BarBoard) {
    val app = board.at?.let(SystemBar::item)
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        ShrinkText(app?.title ?: row.label, MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), Modifier.weight(1f, fill = false), maxLines = 1, minScale = 0.7f, color = Palette.Text)
        val place = board.at?.let(board::place) ?: return@Row
        Spacer(Modifier.width(10.dp))
        Text(OwnApps.name(place), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** On the other screen, over the home: the app under Bar icons' highlight, with its picture and what it is for. */
@Composable
internal fun BarAppCard(modifier: Modifier = Modifier) {
    val id = BarPicker.at ?: return
    KeyedContent(
        id, modifier, contentKey = { it }, label = "bar-app",
        transitionSpec = { androidx.compose.animation.ContentTransform(androidx.compose.animation.fadeIn(Motion.fade(140)), androidx.compose.animation.fadeOut(Motion.fade(90))) },
    ) { shown ->
        val app = SystemBar.item(shown) ?: return@KeyedContent
        Column(
            Modifier.width(300.dp).clip(RoundedCornerShape(26.dp)).background(Palette.Card.copy(alpha = 1f)).border(1.dp, app.color.copy(alpha = 0.5f), RoundedCornerShape(26.dp))
                .padding(20.dp).testTag("bar-app"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(104.dp).clip(RoundedCornerShape(24.dp))) { TandemIconTile(app.icon, app.color) }
            Spacer(Modifier.height(12.dp))
            ShrinkText(app.title, MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center), maxLines = 1, minScale = 0.7f, color = Palette.Text)
            Text(app.blurb, Modifier.widthIn(max = 260.dp).height(44.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
