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
import androidx.compose.runtime.derivedStateOf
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
import io.github.zahakj.tandem.data.BarColors
import io.github.zahakj.tandem.data.OwnPlace
import io.github.zahakj.tandem.data.Store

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

    /** Which colour the highlight is on while an icon's are open ([paint]), in [shades]; null: they are shut. */
    var shade by mutableStateOf<Int?>(null)
        private set
    val painting: Boolean get() = shade != null

    /** What there is to choose: null is the original one. */
    val shades: List<String?> = listOf<String?>(null) + BarColors.ALL
    /** How many stand in a line, as the board laid them out. */
    internal var across = 8

    /** The colours and the bar's own look as they were when the colours were opened. */
    private var unpainted: Pair<Map<String, String>, String>? = null

    fun start() { stop(); at = board.at }

    /** Let go of without putting it down: it is back where it was, and in the colour it had. */
    fun stop() { carried = null; finger = null; unpaint() }

    /** Y: the colours of the icon under the highlight, in the shelf's place. */
    fun paint() {
        val b = board
        val id = b.at ?: return
        if (b.held || painting) { Sounds.error(); return }
        at = id
        val look = Store.allSettings.look
        unpainted = look.barColors to look.barButtons
        shade = shades.indexOf(look.barColors[id]).coerceAtLeast(0)
        Sounds.select()
    }

    fun shade(i: Int) {
        if (i !in shades.indices || i == shade) return
        shade = i
        Sounds.move()
    }

    /** The colour under the highlight goes on the icon: in the bar, on the home and wherever else it stands. */
    fun wear(chosen: Boolean = true) {
        val (colors, buttons) = unpainted ?: return
        val id = at ?: return
        val name = shades[shade ?: return]
        // A muted bar has no colours to show: one chosen for an icon there brings them back.
        val shown = if (name != null && id in board.bar && (chosen || name != colors[id])) "colourful" else buttons
        val now = Store.allSettings.look
        val next = now.copy(barColors = BarColors.with(colors, id, name), barButtons = shown)
        if (next != now) Store.updateSettings { it.copy(look = next) }
    }

    /** A: the colour is kept. */
    private fun keepShade() {
        wear()
        shade = null
        unpainted = null
        Sounds.confirm()
        Feel.thump()
        Studio.noteRows()
    }

    /** X and Start: the colors shut with the one on show on the icon. Only looked at, nothing changes. */
    fun keepShown() {
        if (!painting) return
        wear(chosen = false)
        shade = null
        unpainted = null
        Studio.noteRows()
    }

    private fun unpaint() {
        val (colors, buttons) = unpainted ?: return
        shade = null
        unpainted = null
        val now = Store.allSettings.look
        if (now.barColors != colors || now.barButtons != buttons) Store.updateSettings { it.copy(look = it.look.copy(barColors = colors, barButtons = buttons)) }
    }

    /** A tap on a colour puts it on; on the one that is on, it is kept. */
    fun tapShade(i: Int) { if (!painting) return; if (shade == i) keepShade() else { shade(i); wear() } }

    private fun show(b: BarBoard?) {
        if (b == null) { Sounds.error(); return }
        at = b.at
        if (b.held) carried = b
        Sounds.move()
    }

    fun pad(dx: Int, dy: Int) {
        if (finger != null) return
        shade?.let { s ->
            // Along a line and on to the next; up and down stay in the column.
            shade(if (dx != 0) s + dx else s + dy * across)
            return
        }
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
        if (painting) { keepShade(); return }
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
        if (painting) { unpaint(); Sounds.back(); return true }
        if (!held) return false
        stop()
        Sounds.back()
        return true
    }

    /** A tap: from the bar to the shelf, from the shelf to the bar. */
    fun tap(id: String) {
        // With the colours open another icon's are shown; the colour on this one is kept.
        if (painting) { if (id != at) { keepShade(); at = id; paint() }; return }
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
    val painting = BarPicker.painting
    // The shelf makes way for the colours and comes back after them.
    val turn = animateFloatAsState(if (painting) 1f else 0f, Motion.fade(200), label = "bar-paint")
    // One after the other, never both at once: the first half is the shelf's, the second the colours'.
    val away = remember { derivedStateOf { (turn.value * 2f).coerceIn(0f, 1f) } }
    val colors by remember { derivedStateOf { turn.value > 0.5f } }
    // The home has the colour once the highlight rests on it, so running along them never waits for the home.
    LaunchedEffect(BarPicker.shade, Studio.comparing) { if (BarPicker.painting && !Studio.comparing) { kotlinx.coroutines.delay(120); BarPicker.wear(chosen = false) } }
    Column(Modifier.fillMaxSize()) {
        BarWords(row, board)
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = AbsoluteAlignment.TopLeft) {
            val density = LocalDensity.current
            val wide = maxWidth
            val tall = maxHeight
            val label = with(density) { MaterialTheme.typography.labelMedium.lineHeight.toDp() } + 6.dp
            val rtl = isRtl
            val fit = remember(board, maxWidth, maxHeight, label, rtl) { BarBoardFit.of(board, maxWidth.value, maxHeight.value, label.value, rtl) }
            androidx.compose.runtime.SideEffect { BarPicker.fit = fit }
            val latest by rememberUpdatedState(fit)
            // Where the finger came down: by the time it counts as a drag it may be over the icon beside.
            val pressed = remember { arrayOf(Offset.Zero) }
            Box(
                Modifier.fillMaxSize().testTag("bar-board")
                    .pointerInput(Unit) { detectTapGestures { p -> latest.hit(p.x / density.density, p.y / density.density)?.takeIf { !BarPicker.painting || BarPicker.board.place(it) == OwnPlace.Bar }?.let(Studio::tapBarIcon) } }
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
                    Ground(box, over == p, Palette.Card.copy(alpha = 0.6f), "bar-well", away)
                    val at = animateFloatAsState(box.y, settle(), label = "bar-well-word")
                    Box(Modifier.absoluteOffset(box.x.dp, box.y.dp).size(box.w.dp, label).graphicsLayer { translationY = (at.value - box.y).dp.toPx(); alpha = 1f - away.value }, contentAlignment = Alignment.Center) {
                        ShrinkText(OwnApps.name(p), MaterialTheme.typography.labelMedium, Modifier.padding(horizontal = 8.dp), maxLines = 1, minScale = 0.7f, color = Palette.Muted)
                    }
                }
                for (id in board.all.sorted()) key(id) { fit.spots[id]?.let { BoardIcon(id, it, fit.icon, id == board.at, id == board.at && board.held, away.takeIf { id !in board.bar }) } }
                if (painting || colors) board.at?.let { id ->
                    val top = fit.bar.y + fit.bar.h + 10f
                    Shades(id, Modifier.absoluteOffset(0.dp, top.dp).size(wide, (tall - top.dp).coerceAtLeast(40.dp)).graphicsLayer { alpha = (turn.value * 2f - 1f).coerceIn(0f, 1f) })
                }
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
private fun Ground(b: BarBoardFit.Box, over: Boolean, color: Color, tag: String, away: androidx.compose.runtime.State<Float>? = null) {
    val lit = animateFloatAsState(if (over) 1f else 0f, Motion.fade(140), label = "bar-over")
    val accent = Palette.Accent
    val top = animateFloatAsState(b.y, settle(), label = "bar-ground-y")
    val tall = animateFloatAsState(b.h, settle(), label = "bar-ground-h")
    Box(
        Modifier.absoluteOffset(b.x.dp, b.y.dp).size(b.w.dp, b.h.dp).testTag(tag).graphicsLayer { alpha = 1f - (away?.value ?: 0f) }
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
 * finger, growing in the hand) is read while drawing. Highlighted it is lit as in the bar itself (BarLight.kt), in the frame that takes the press.
 */
@Composable
private fun BoxScope.BoardIcon(id: String, spot: BarBoardFit.Spot, size: Float, on: Boolean, held: Boolean, away: androidx.compose.runtime.State<Float>?) {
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
    // With its colours open the highlight is on one of them, and this shows that colour.
    val here = on && BarPicker.shade == null
    val lit = animateFloatAsState(if (here) 1f else 0f, if (here) snap() else Motion.fade(110), label = "bar-lit")
    val chosen = animateFloatAsState(if (on) 1f else 0f, if (on) snap() else Motion.fade(110), label = "bar-chosen")
    Box(
        Modifier.zIndex(if (held) 2f else if (on) 1f else 0f).size(BarBoardFit.LARGE.dp).graphicsLayer {
            val f = if (held) BarPicker.finger else null
            if (f != null) from[0] = f
            val p = f ?: from[0] ?: pos.value
            translationX = p.x - this.size.width / 2
            translationY = p.y - this.size.height / 2 - up.value * 5.dp.toPx()
            val s = scale.value * (0.88f + 0.1f * chosen.value + 0.13f * up.value)
            scaleX = s; scaleY = s
            alpha = 1f - (away?.value ?: 0f)
        }.testTag("bar-icon:$id").drawBehind {
            if (up.value > 0.01f) drawCircle(Color.Black, this.size.minDimension * 0.5f, center + Offset(0f, 9.dp.toPx() * up.value), alpha = 0.28f * up.value.coerceIn(0f, 1f))
        },
        contentAlignment = Alignment.Center,
    ) { LitBarButton(id, BarBoardFit.LARGE.dp, here, lit, ink = Palette.Text) }
}

/** The colours an icon can have, in its shelf's place: the original one, the theme's, then the rest, each with the icon's own glyph on it. */
@Composable
private fun Shades(id: String, modifier: Modifier) = BoxWithConstraints(modifier.testTag("bar-shades"), contentAlignment = Alignment.Center) {
    val n = BarPicker.shades.size
    // The lines that leave them largest.
    fun cell(c: Int) = minOf(maxWidth / c, maxHeight / ((n + c - 1) / c), 60.dp)
    val across = listOf(8, 6, 4, 16).maxBy { cell(it).value }
    val cell = cell(across)
    androidx.compose.runtime.SideEffect { BarPicker.across = across }
    Column {
        for (line in BarPicker.shades.indices.chunked(across)) Row { for (i in line) Shade(id, i, cell) }
    }
}

@Composable
private fun Shade(id: String, i: Int, cell: androidx.compose.ui.unit.Dp) {
    val name = BarPicker.shades[i]
    val on = BarPicker.shade == i
    val lit = animateFloatAsState(if (on) 1f else 0f, if (on) snap() else Motion.fade(110), label = "bar-shade")
    val tap by rememberUpdatedState { BarPicker.tapShade(i) }
    Box(Modifier.size(cell).testTag("bar-shade:${name ?: "original"}").pointerInput(Unit) { detectTapGestures { tap() } }, contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer { val s = 0.9f + 0.14f * lit.value; scaleX = s; scaleY = s }) {
            LitBarButton(
                id, cell - 10.dp, on, lit, ink = Palette.Text, own = name?.let { SystemBar.pick(it) } ?: SystemBar.own(id),
                glyph = when (name) { null -> Glyph.Undo; BarColors.THEME -> Glyph.Theme; else -> SystemBar.glyph(id) },
            )
        }
    }
}

internal fun shadeName(name: String?): Int = when (name) {
    null -> R.string.look_bar_color_original
    BarColors.THEME -> R.string.look_accent_theme
    "rose" -> R.string.look_bar_color_rose
    "red" -> R.string.look_bar_color_red
    "amber" -> R.string.look_bar_color_amber
    "gold" -> R.string.look_swatch_gold
    "moss" -> R.string.look_bar_color_moss
    "green" -> R.string.look_bar_color_green
    "teal" -> R.string.look_swatch_teal
    "sky" -> R.string.look_bar_color_sky
    "blue" -> R.string.look_bar_color_blue
    "indigo" -> R.string.look_bar_color_indigo
    "violet" -> R.string.look_bar_color_violet
    "orchid" -> R.string.look_bar_color_orchid
    "sand" -> R.string.look_bar_color_sand
    else -> R.string.look_bar_color_slate
}

/** What the highlight is on: its name, and in one word where it stands; with its colours open, the icon as it will be and that colour's name. */
@Composable
private fun BarWords(row: SettingRow, board: BarBoard) {
    val app = board.at?.let(SystemBar::item)
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        val shade = BarPicker.shade
        if (shade != null && app != null) {
            val name = BarPicker.shades[shade]
            BarButton(app.id, 26.dp, own = name?.let { SystemBar.pick(it) } ?: SystemBar.own(app.id))
            Spacer(Modifier.width(8.dp))
            ShrinkText(app.title, MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), Modifier.weight(1f, fill = false), maxLines = 1, minScale = 0.7f, color = Palette.Text)
            Spacer(Modifier.width(10.dp))
            Text(Tx.s(shadeName(name)), Modifier.testTag("bar-shade-name"), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            return@Row
        }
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
