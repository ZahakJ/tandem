package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.MenuItem
import io.github.zahakj.tandem.RaList
import io.github.zahakj.tandem.RetroAchievements

/*
 * The menu over a game in its three looks with Pip (the plain one is GameSheet, InGameLook.kt), all of the same parts: the
 * game's picture as a place behind a hill, the plain menu's line pictures for the rows, one raised key for the
 * highlight, and one line at the foot for the buttons, the battery and the clock.
 */

/** What Pip needs to know; null where it is switched off. */
internal class PipSeen(val item: MenuItem, val playing: Boolean, val leaving: Boolean, val hour: Int = menuHour(), val spec: io.github.zahakj.tandem.pass.AvatarSpec? = ownPip())

private val Scale @Composable get() = LocalDensity.current.fontScale.coerceIn(1f, 1.3f)
private val KeyRound = 13.dp
private val CardShape = RoundedCornerShape(26.dp)

/** How tall the window of the bar is: its own height, and the room over it that Pip stands in. */
internal fun menuBarHeight(fontScale: Float): Dp = BarPip + BarIcons + 12.dp + 48.dp * fontScale.coerceIn(1f, 1.3f)
private val BarPip = 38.dp
private val BarIcons = 48.dp

/** One beat as the highlight comes to a row: the thing in it moves once. */
@Composable
private fun beatOf(at: Any?, still: Boolean): Animatable<Float, *> {
    val beat = remember { Animatable(1f) }
    LaunchedEffect(at, still) { if (still) beat.snapTo(1f) else { beat.snapTo(0f); beat.animateTo(1f, tween(480, easing = LinearEasing)) } }
    return beat
}

/** The highlight: a key that stands up from the ground, and goes down under the button. */
private fun DrawScope.key(ink: MenuInk, at: Offset, size: Size, down: Boolean) {
    val lip = 3.dp.toPx(); val sink = if (down) 2.dp.toPx() else 0f
    val r = CornerRadius(KeyRound.toPx())
    drawRoundRect(ink.lip, at + Offset(0f, lip), Size(size.width, size.height - lip), r)
    val face = Size(size.width, size.height - lip); val top = at + Offset(0f, sink)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(ink.key, Color.White, if (ink.light) 0.14f else 0.5f), ink.key), top.y, top.y + face.height), top, face, r)
    drawRoundRect(Color.White.copy(alpha = if (ink.light) 0.22f else 0.75f), top + Offset(0.6.dp.toPx(), 0.6.dp.toPx()), Size(face.width - 1.2.dp.toPx(), face.height - 1.2.dp.toPx()), CornerRadius(KeyRound.toPx() - 1), style = Stroke(1.2.dp.toPx()))
}

/** In whole pixels: nine rows each a part of one off put the last one beside its key. */
@Composable
private fun Dp.whole(): Dp = with(LocalDensity.current) { kotlin.math.floor(toPx()).toDp() }

/** The rows, and the key gliding from one to the next with the words on it in its own ink. */
@Composable
private fun KeyRows(rows: List<PlayRow>, at: Int, ink: MenuInk, high: Dp, wide: Dp, large: Boolean, still: Boolean, pressed: Boolean, modifier: Modifier, onRow: (Int) -> Unit) {
    val rowH = high.whole()
    val fit = rowFit(rows, wide, large)
    val y = animateDpAsState(rowH * at.coerceAtLeast(0), if (still) snap() else spring(0.74f, 1500f), label = "key")
    val beat = beatOf(rows.getOrNull(at)?.id, still)
    val lit = at in rows.indices
    // The words and the things are kept as they are while only the key moves (a layer each, redrawn when they change).
    Box(modifier.drawBehind { if (lit) key(ink, Offset(0f, y.value.toPx() + 1.dp.toPx()), Size(size.width, rowH.toPx() - 1.dp.toPx()), pressed && !still) }) {
        KeyWords(rows, at, ink.ink, ink.quiet, rowH, fit, beat.asState(), Modifier.graphicsLayer { }) { n -> Modifier.clip(RoundedCornerShape(KeyRound)).onlyTouched().clickable { onRow(n) }.semantics { selected = n == at } }
        if (lit) KeyWords(rows, at, ink.onKey, ink.onKey, rowH, fit, beat.asState(), Modifier.matchParentSize().graphicsLayer { }.drawWithContent {
            val top = y.value.toPx()
            clipRect(top = top, bottom = top + rowH.toPx()) { this@drawWithContent.drawContent() }
        }.graphicsLayer { }) { Modifier }
    }
}

/** Its note is a count or a level ("12 / 40"): cut, it would say another one, so it always stands whole. */
internal val PlayRow.counts: Boolean get() = note != null && note.length <= 11 && note.none(Char::isLetter)

/** The measures of the rows' words, the same for all of them. */
private class RowFit(val name: TextStyle, val note: TextStyle, val side: Dp, val start: Dp, val gap: Dp, val before: Dp, val end: Dp)

/** The largest in which each name and the count beside it stand whole in [wide]: closer together first, then a little smaller. */
@Composable
private fun rowFit(rows: List<PlayRow>, wide: Dp, large: Boolean): RowFit {
    val type = MaterialTheme.typography
    val d = LocalDensity.current
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val said = rows.filter { it.counts }.map { it.label to it.note.orEmpty() }
    return remember(said, wide, large, type, d) {
        val small = type.titleSmall.copy(fontWeight = FontWeight.Bold)
        fun close(by: Float) = RowFit(small.copy(fontSize = small.fontSize * by), type.labelLarge.copy(fontSize = type.labelLarge.fontSize * by), 23.dp, 9.dp, 9.dp, 7.dp, 10.dp)
        val steps = listOfNotNull(
            RowFit(type.titleMedium.copy(fontWeight = FontWeight.Bold), type.labelLarge, 27.dp, 11.dp, 11.dp, 10.dp, 12.dp).takeIf { large },
            RowFit(small, type.labelLarge, 23.dp, 11.dp, 11.dp, 10.dp, 12.dp), close(1f), close(0.94f), close(0.88f), close(0.82f),
        )
        fun long(t: String, s: TextStyle) = with(d) { measure.measure(t, s, maxLines = 1).size.width.toDp() }
        steps.firstOrNull { f -> said.all { (l, n) -> f.start + f.side + f.gap + long(l, f.name) + f.before + long(n, f.note) + f.end + 2.dp <= wide } } ?: steps.last()
    }
}

@Composable
private fun KeyWords(rows: List<PlayRow>, at: Int, ink: Color, quiet: Color, rowH: Dp, fit: RowFit, beat: State<Float>?, modifier: Modifier, each: (Int) -> Modifier) {
    Column(modifier) {
        rows.forEachIndexed { n, r ->
            Row(Modifier.fillMaxWidth().height(rowH).then(each(n)).padding(start = fit.start, end = fit.end, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                RowSign(r, fit.side, if (n == at) beat else null, ink)
                Spacer(Modifier.width(fit.gap))
                Text(r.label, if (r.note == null || r.counts) Modifier.weight(1f) else Modifier.whole(), style = fit.name, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                r.on?.let { RowSwitch(it, ink, quiet, Modifier.padding(start = 10.dp), io.github.zahakj.tandem.Tx.s(if (it) io.github.zahakj.tandem.R.string.common_on else io.github.zahakj.tandem.R.string.common_off)) }
                r.note?.let { Text(it, if (r.counts) Modifier.padding(start = fit.before).whole() else Modifier.weight(1f).padding(start = fit.before), style = fit.note, color = quiet, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/** Up and back down once over [b], 0 to 1. */
private fun wave(b: Float): Float = if (b <= 0f || b >= 1f) 0f else kotlin.math.sin(b * kotlin.math.PI.toFloat())

/** A row's line picture, in a place [side] wide; it gives a little as the highlight comes to it. */
@Composable
private fun RowSign(r: PlayRow, side: Dp, beat: State<Float>?, color: Color, size: Dp = 20.dp) =
    GlyphIcon(r.glyph, color, Modifier.padding(horizontal = (side - size) / 2).size(size).graphicsLayer { val s = 1f + 0.12f * wave(beat?.value ?: 1f); scaleX = s; scaleY = s })

@Composable
private fun BarSign(r: PlayRow, slot: Dp, beat: State<Float>?, color: Color) = RowSign(r, 36.dp, beat, color, if (slot < 50.dp) 24.dp else 28.dp)

/** What the foot has room for beside the buttons: everything, the battery without its number, or nothing (the clock goes up to the hours). */
private enum class FootFit { Whole, Short, None }

@Composable
private fun footRoom(facts: SheetFacts, hints: List<SheetHint>, room: Dp): FootFit {
    val words = io.github.zahakj.tandem.data.Store.settings.look.hintStyle == "words"
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val label = MaterialTheme.typography.labelLarge
    val clock = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
    val d = LocalDensity.current
    return remember(facts.battery, facts.charging, facts.clock, hints.map { it.button to it.word }, room, words, label, d) {
        fun wide(t: String, s: androidx.compose.ui.text.TextStyle) = with(d) { measure.measure(t, s, maxLines = 1).size.width.toDp() }
        val buttons = hints.fold(10.dp) { w, h -> w + (if (h.button.length > 1) 42.dp else 23.dp) + (if (words) wide(h.word, label) else 16.dp) + 12.dp }
        val battery = if (facts.battery == null) 0.dp else 29.dp
        val number = if (facts.battery == null) 0.dp else 9.dp + wide(facts.battery, label) + if (facts.charging) 15.dp else 0.dp
        val least = buttons + battery + wide(facts.clock.orEmpty(), clock)
        if (least + number <= room) FootFit.Whole else if (least <= room) FootFit.Short else FootFit.None
    }
}

/** The buttons at the start; the battery and the clock at the end. */
@Composable
private fun Foot(facts: SheetFacts, ink: MenuInk, hints: List<SheetHint>, room: FootFit, modifier: Modifier, onHint: (String) -> Unit) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SheetHints(hints, ink.play, Modifier.weight(1f).clipToBounds(), onHint)
        if (room != FootFit.None) Times(facts, ink, number = room == FootFit.Whole)
    }
}

@Composable
private fun Times(facts: SheetFacts, ink: MenuInk, number: Boolean = true, battery: Boolean = true) {
    facts.battery?.takeIf { battery }?.let { b ->
        val part = b.filter(Char::isDigit).toIntOrNull()?.div(100f) ?: 1f
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Canvas(Modifier.size(21.dp, 11.dp)) {
            val u = 1.dp.toPx(); val w = size.width - 2.5f * u
            val x = if (rtl) 2.5f * u else 0f
            drawRoundRect(ink.quiet, Offset(x + 0.7f * u, 0.7f * u), Size(w - 1.4f * u, size.height - 1.4f * u), CornerRadius(3.2f * u), style = Stroke(1.3f * u))
            drawRoundRect(ink.quiet, Offset(if (rtl) 0f else size.width - 1.7f * u, size.height * 0.32f), Size(1.7f * u, size.height * 0.36f), CornerRadius(u))
            val full = (w - 5.2f * u) * part.coerceIn(0.08f, 1f)
            val c = if (facts.charging) Color(0xFF4FCF9B) else if (part <= 0.15f) Color(0xFFFF7F66) else ink.ink
            drawRoundRect(c, Offset(if (rtl) x + w - 2.6f * u - full else x + 2.6f * u, 2.6f * u), Size(full, size.height - 5.2f * u), CornerRadius(1.5f * u))
        }
        if (number) { Spacer(Modifier.width(5.dp)); SheetBattery(facts, ink.quiet) }
        Spacer(Modifier.width(if (number) 12.dp else 8.dp))
    }
    Text(facts.clock.orEmpty(), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = ink.ink, maxLines = 1)
}

/** A place of the game's colors, for a game without art: a sky, its sun, and hills one behind the other. */
private fun DrawScope.place(ink: MenuInk) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(ink.sky, lerp(ink.sky, Color.White, 0.42f))))
    drawCircle(Color.White.copy(alpha = 0.55f), h * 0.2f, Offset(w * 0.3f, h * 0.34f))
    drawCircle(Color.White.copy(alpha = 0.16f), h * 0.34f, Offset(w * 0.3f, h * 0.34f))
    fun hill(c: Color, x: Float, y: Float, r: Float) = drawOval(c, Offset(w * x - r * 1.9f, h * y), Size(r * 3.8f, r * 2))
    hill(lerp(ink.hill, ink.sky, 0.55f), 0.16f, 0.52f, h * 0.7f)
    hill(lerp(ink.hill, ink.sky, 0.28f), 0.72f, 0.58f, h * 0.7f)
    hill(ink.hill, 0.34f, 0.74f, h * 0.6f)
}

@Composable
private fun Place(facts: SheetFacts, ink: MenuInk, modifier: Modifier) {
    if (facts.art != null) Image(facts.art, null, modifier, contentScale = ContentScale.Crop, alignment = Alignment.Center)
    else Canvas(modifier) { clipRect { place(ink) } }
}

@Composable
private fun Hours(facts: SheetFacts, ink: MenuInk, modifier: Modifier = Modifier, clock: Boolean = false) {
    if (clock) BoxWithConstraints(modifier.fillMaxWidth().padding(end = 7.dp)) {
        val played = facts.now ?: facts.total.orEmpty()
        val small = MaterialTheme.typography.labelLarge; val bold = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        val measure = androidx.compose.ui.text.rememberTextMeasurer()
        // Nothing is cut: the battery stands between the two where there is room, and where not even they fit, the clock stands alone.
        val words = with(LocalDensity.current) { remember(played, facts.clock, small, bold, measure) { measure.measure(played, small, maxLines = 1).size.width + measure.measure(facts.clock.orEmpty(), bold, maxLines = 1).size.width }.toDp() }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (words + 8.dp > this@BoxWithConstraints.maxWidth) Spacer(Modifier.weight(1f))
            else Text(played, Modifier.weight(1f), style = small, color = ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Times(facts, ink, number = false, battery = words + 37.dp <= this@BoxWithConstraints.maxWidth)
        }
    } else Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        facts.now?.let { Text(it, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = ink.ink, maxLines = 1) }
        facts.total?.let { Text(if (facts.now == null) it else "  ·  $it", Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, color = ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun nameStyle() = MaterialTheme.typography.titleLarge.forNames().copy(fontWeight = FontWeight.ExtraBold)
private fun androidx.compose.ui.text.TextStyle.at(size: Float) = copy(fontSize = size.sp, lineHeight = (size + 3).sp)

/** [title] is wider than [room] on one line, even [size] small. */
@Composable
private fun rememberWide(title: String, size: Float, room: Dp): Boolean {
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val style = nameStyle().at(size)
    val px = with(LocalDensity.current) { room.roundToPx() }
    return remember(title, px, style) { measure.measure(title, style, maxLines = 1).size.width > px }
}

/** The game's name as large as it stands whole in [lines], a step smaller before it is cut. */
@Composable
private fun Name(title: String, ink: MenuInk, lines: Int, size: Float, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val base = nameStyle()
    val style = remember(title, constraints.maxWidth, lines, size, base) {
        val steps = listOfNotNull(size, size - 2, size - 4, (size - 6).takeIf { lines == 1 }).map { base.at(it) }
        steps.firstOrNull { !measure.measure(title, it, TextOverflow.Clip, maxLines = lines, constraints = androidx.compose.ui.unit.Constraints(maxWidth = constraints.maxWidth)).hasVisualOverflow } ?: steps.last()
    }
    Text(title, style = style, color = ink.ink, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/** The sheet at the side: the game's picture, a hill of the sheet's own ground in front of it with Pip behind, and the rows. */
@Composable
internal fun SideSheet(
    facts: SheetFacts, ink: MenuInk, rows: List<PlayRow>, at: Int, hints: List<SheetHint>, pip: PipSeen?, modifier: Modifier = Modifier,
    marquee: Boolean = true, shown: Float = 1f, still: Boolean = false, pressed: Boolean = false, room: Int = rows.size, rowsIn: () -> Float = { 1f },
    onRow: (Int) -> Unit = {}, onHint: (String) -> Unit = {},
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scale = Scale
    BoxWithConstraints(modifier.fillMaxHeight()) {
        val high = maxHeight
        val low = high < 440.dp
        val foot = 20.dp * scale + if (low) 18.dp else 24.dp
        val words = if (!marquee) 10.dp else 46.dp * scale + 17.dp
        val nameSize = if (low) 19f else 21f
        // A name too long for one line has two where the rows leave room for them.
        val long = marquee && rememberWide(facts.title, nameSize - 4, maxWidth - 42.dp)
        fun rowH(scene: Dp, text: Dp) = (high - foot - text - scene) / room.coerceAtLeast(1)
        val wanted = high * 0.21f
        val second = 24.dp * scale
        val tall = if (low) 38.dp else 42.dp
        val withTwo = rowH(high * 0.16f, words + second)
        val one = minOf(tall, maxOf(rowH(wanted, words), minOf(31.dp * scale, rowH(54.dp, words))))
        // Or where only the picture gives way, with the rows as tall as they are.
        val spare = high - foot - one * room - words - second >= 48.dp
        val two = long && (withTwo >= 33.dp * scale || spare)
        val rowH = when {
            !two -> one
            spare -> maxOf(one, minOf(tall, withTwo))
            else -> minOf(tall, withTwo)
        }
        val free = high - foot - rowH * room
        val text = if (two) words + second else words
        val scene = (free - text).coerceIn(40.dp, high * 0.34f)
        val pipSize = (scene * 0.9f).coerceIn(40.dp, 84.dp)
        val footed = footRoom(facts, hints, maxWidth - 36.dp)
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = shown
                if (!still) translationX = (1f - shown) * PlayMotion.travel.toPx() * (if (rtl) 1f else -1f)
            }.clip(GameSheetShape),
        ) {
            Place(facts, ink, Modifier.fillMaxWidth().height(scene + 14.dp))
            if (pip != null) Box(Modifier.align(Alignment.TopEnd).padding(end = 20.dp).offset(y = scene - pipSize * 0.88f)) {
                Canvas(Modifier.size(pipSize)) { drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.2f), Color.Transparent), center, size.width * 0.8f), size.width * 0.8f) }
                MenuPip(pip.item, if (rows.size < 2) 0f else at.coerceAtLeast(0) / (rows.size - 1f), pipSize, still, pip.playing, pip.leaving, spec = pip.spec, hour = pip.hour)
            }
            Column(
                Modifier.fillMaxSize().drawWithCache {
                    val y = scene.toPx(); val w = size.width; val u = 1.dp.toPx()
                    fun x(f: Float) = if (rtl) w * (1f - f) else w * f
                    val edge = Path().apply { moveTo(x(0f), y + 9 * u); cubicTo(x(0.3f), y + 13 * u, x(0.46f), y - 7 * u, x(0.76f), y - 7 * u); cubicTo(x(0.88f), y - 7 * u, x(0.95f), y - 3 * u, x(1f), y + 2 * u) }
                    // Only the hill is a path; the ground under it and the shade along the side are plain boxes, which cost next to nothing.
                    val foot = y + 15 * u
                    val hill = Path().apply { addPath(edge); lineTo(x(1f), foot); lineTo(x(0f), foot); close() }
                    val fill = Brush.verticalGradient(0f to ink.top, 1f to ink.low, startY = y, endY = size.height)
                    val side = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (ink.light) 0.05f else 0.14f)), if (rtl) 24 * u else w - 24 * u, if (rtl) 0f else w)
                    onDrawBehind {
                        drawPath(edge, Color.Black.copy(alpha = 0.18f), style = Stroke(9 * u))
                        drawPath(hill, fill)
                        drawRect(fill, Offset(0f, foot - 1), Size(w, size.height - foot + 1))
                        drawRect(side, Offset(if (rtl) 0f else w - 24 * u, y + 3 * u), Size(24 * u, size.height - y - 3 * u))
                        drawPath(edge, ink.line, style = Stroke(1.6f * u))
                    }
                }.padding(top = scene),
            ) {
                Column(Modifier.height(text).padding(start = 18.dp, end = 14.dp, top = 9.dp, bottom = 7.dp), verticalArrangement = Arrangement.Center) {
                    if (marquee) {
                        Name(facts.title, ink, if (two) 2 else 1, nameSize, Modifier.padding(end = if (two) 0.dp else 10.dp))
                        Hours(facts, ink, clock = footed == FootFit.None)
                    }
                }
                KeyRows(rows, at, ink, rowH, this@BoxWithConstraints.maxWidth - 18.dp, rowH >= 35.dp && this@BoxWithConstraints.maxWidth >= 238.dp * scale, still, pressed, Modifier.padding(horizontal = 9.dp).graphicsLayer { alpha = rowsIn() }, onRow)
                Spacer(Modifier.weight(1f))
                Foot(facts, ink, hints, footed, Modifier.padding(horizontal = 18.dp).padding(bottom = if (low) 10.dp else 14.dp), onHint)
            }
        }
    }
}

/** A card of its own beside the game, no larger than its rows, with Pip sitting on it. [body]: where it is, for touches beside it. */
@Composable
internal fun CardSheet(
    facts: SheetFacts, ink: MenuInk, rows: List<PlayRow>, at: Int, hints: List<SheetHint>, pip: PipSeen?, modifier: Modifier = Modifier,
    marquee: Boolean = true, shown: Float = 1f, still: Boolean = false, pressed: Boolean = false, room: Int = rows.size, rowsIn: () -> Float = { 1f },
    body: (Float, Float) -> Unit = { _, _ -> }, onRow: (Int) -> Unit = {}, onHint: (String) -> Unit = {},
) {
    val scale = Scale
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
        val foot = 20.dp * scale + 20.dp
        val one = if (marquee) 46.dp * scale + 20.dp else 10.dp
        val pipSize = if (pip == null) 0.dp else (maxHeight * 0.15f).coerceIn(46.dp, 70.dp)
        val perch = pipSize * 0.8f
        // A long name has two lines where the rows leave room for them.
        val taller = one + 14.dp * scale
        val long = marquee && rememberWide(facts.title, 13f, maxWidth - 91.dp)
        val two = long && (maxHeight - 12.dp - perch - taller - foot) / room.coerceAtLeast(1) >= 28.dp * scale
        val head = if (two) taller else one
        val rowH = minOf(37.dp, (maxHeight - 12.dp - perch - head - foot) / room.coerceAtLeast(1))
        val footed = footRoom(facts, hints, maxWidth - 42.dp)
        // Measured outside the layer it grows in: where the card will stand, from its first frame.
        Column(Modifier.padding(start = 10.dp).fillMaxWidth().onPlaced { val y = it.positionInRoot().y; body(y + with(density) { perch.roundToPx() }, y + it.size.height) }.graphicsLayer {
            alpha = shown
            if (!still) { val s = 0.94f + 0.06f * shown; scaleX = s; scaleY = s }
        }) {
            if (pip != null) Box(Modifier.fillMaxWidth().height(perch)) {
                MenuPip(pip.item, if (rows.size < 2) 0f else at.coerceAtLeast(0) / (rows.size - 1f), perch, still, pip.playing, pip.leaving, Modifier.align(Alignment.TopEnd).offset(x = (-24).dp), spec = pip.spec, hour = pip.hour)
            }
            Column(
                Modifier.fillMaxWidth().clip(CardShape)
                    .drawBehind {
                        drawRect(Brush.verticalGradient(listOf(ink.top, ink.low)))
                        drawRoundRect(ink.line, Offset(1.dp.toPx(), 1.dp.toPx()), Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), CornerRadius(25.dp.toPx()), style = Stroke(1.6.dp.toPx()))
                    },
            ) {
                if (marquee) Row(Modifier.fillMaxWidth().height(head).padding(start = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Place(facts, ink, Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)))
                    Column(Modifier.padding(start = 11.dp).weight(1f)) { Name(facts.title, ink, if (two) 2 else 1, 17f); Hours(facts, ink, clock = footed == FootFit.None) }
                } else Spacer(Modifier.height(head))
                KeyRows(rows, at, ink, rowH, this@BoxWithConstraints.maxWidth - 26.dp, rowH >= 35.dp && this@BoxWithConstraints.maxWidth >= 238.dp * scale, still, pressed, Modifier.padding(horizontal = 8.dp).graphicsLayer { alpha = rowsIn() }, onRow)
                Spacer(Modifier.height(8.dp))
                Foot(facts, ink, hints, footed, Modifier.height(foot - 8.dp).padding(horizontal = 16.dp).padding(bottom = 6.dp), onHint)
            }
        }
    }
}

/**
 * A bar along the foot of the screen: large things side by side, the chosen one's name under it, and Pip on its edge over the
 * one the highlight is on. [body]: where its edge is, for touches over it.
 */
@Composable
internal fun BarSheet(
    facts: SheetFacts, ink: MenuInk, rows: List<PlayRow>, at: Int, hints: List<SheetHint>, pip: PipSeen?, modifier: Modifier = Modifier,
    marquee: Boolean = true, shown: Float = 1f, still: Boolean = false, pressed: Boolean = false, rowsIn: () -> Float = { 1f },
    levels: Boolean = false, body: (Float, Float) -> Unit = { _, _ -> }, onRow: (Int) -> Unit = {}, onHint: (String) -> Unit = {}, instead: (@Composable () -> Unit)? = null,
) {
    val scale = Scale
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    BoxWithConstraints(modifier.fillMaxWidth().height(menuBarHeight(scale)).onPlaced { val y = it.positionInRoot().y; body(y + with(density) { BarPip.roundToPx() }, y + it.size.height) }.clipToBounds().graphicsLayer { alpha = shown; if (!still) translationY = (1f - shown) * PlayMotion.travel.toPx() }) {
        val wide = maxWidth
        val slot = ((wide - 20.dp) / rows.size.coerceAtLeast(1)).coerceIn(40.dp, 88.dp).whole()
        val first = (wide - slot * rows.size) / 2
        val lit = at in rows.indices
        val x = animateDpAsState(first + slot * at.coerceAtLeast(0), if (still) snap() else spring(0.74f, 1300f), label = "key")
        val beat = beatOf(rows.getOrNull(at)?.id, still)
        if (pip != null) {
            val size = BarPip
            // It hops along, a little behind the key.
            val stand = animateDpAsState(first + slot * (at.coerceAtLeast(0) + 0.5f), if (still) snap() else spring(0.7f, 420f), label = "pip")
            val goal = first + slot * (at.coerceAtLeast(0) + 0.5f)
            MenuPip(pip.item, 1f, size, still, pip.playing, pip.leaving, Modifier.offset {
                val away = (goal - stand.value).value / slot.value
                val arc = (1f - (1f - minOf(1f, kotlin.math.abs(away)) * 2).let { it * it }).coerceAtLeast(0f)
                IntOffset((stand.value - size / 2).roundToPx(), ((BarPip - size * 0.9f) + 9.dp * bend((stand.value / wide)) - 4.dp * arc).roundToPx())
            }, below = true, spec = pip.spec, hour = pip.hour)
        }
        Column(
            Modifier.fillMaxWidth().padding(top = BarPip).fillMaxHeight().drawWithCache {
                val u = 1.dp.toPx(); val w = size.width
                val edge = Path().apply { moveTo(0f, 20 * u); cubicTo(0f, 11 * u, 10 * u, 7.5f * u, 20 * u, 6.8f * u); quadraticTo(w / 2, -6.8f * u, w - 20 * u, 6.8f * u); cubicTo(w - 10 * u, 7.5f * u, w, 11 * u, w, 20 * u) }
                val ground = Path().apply { addPath(edge); lineTo(w, size.height); lineTo(0f, size.height); close() }
                val fill = Brush.verticalGradient(listOf(ink.top, ink.low))
                onDrawBehind { drawPath(ground, fill); drawPath(edge, ink.line, style = Stroke(1.6f * u)) }
            },
        ) {
            if (instead != null) Box(Modifier.fillMaxWidth().weight(1f).padding(top = 10.dp)) { instead() }
            else Box(Modifier.fillMaxWidth().weight(1f).padding(top = 10.dp).graphicsLayer { alpha = rowsIn() }) {
                // Where the key stands now, from the left.
                fun from(whole: Float, d: Density): Float = with(d) { val side = minOf(slot, 62.dp).toPx(); val a = (x.value - first).toPx() + (slot.toPx() - side) / 2; if (rtl) whole - a - side else a }
                Box(Modifier.padding(start = first).drawBehind {
                    if (lit) key(ink, Offset(from(size.width, this), 0f), Size(minOf(slot, 62.dp).toPx(), BarIcons.toPx()), pressed && !still)
                }) {
                    Row(Modifier.graphicsLayer { }) {
                        rows.forEachIndexed { n, r ->
                            Box(Modifier.size(slot, BarIcons).clip(RoundedCornerShape(KeyRound)).onlyTouched().clickable { onRow(n) }.semantics { contentDescription = r.label; selected = n == at }, contentAlignment = Alignment.Center) { BarSign(r, slot, if (n == at) beat.asState() else null, ink.ink) }
                        }
                    }
                    // The same in the key's ink, only as far as the key reaches: a picture is never left in the wrong one on the way.
                    if (lit) Row(Modifier.matchParentSize().graphicsLayer { }.drawWithContent {
                        val left = from(size.width, this)
                        clipRect(left = left, right = left + minOf(slot, 62.dp).toPx()) { this@drawWithContent.drawContent() }
                    }.graphicsLayer { }) {
                        rows.forEachIndexed { n, r -> Box(Modifier.size(slot, BarIcons), contentAlignment = Alignment.Center) { BarSign(r, slot, if (n == at) beat.asState() else null, ink.onKey) } }
                    }
                }
                rows.getOrNull(at)?.let { r ->
                    // Under its thing, and never over the screen's edge.
                    Under(Modifier.padding(top = BarIcons + 2.dp), { (x.value + slot / 2).roundToPx() }, {
                        Text(r.label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }) {
                        r.note?.let { Text("  $it", style = MaterialTheme.typography.titleSmall, color = ink.quiet, maxLines = 1) }
                        r.on?.let { RowSwitch(it, ink.ink, ink.quiet, Modifier.padding(start = 10.dp), io.github.zahakj.tandem.Tx.s(if (it) io.github.zahakj.tandem.R.string.common_on else io.github.zahakj.tandem.R.string.common_off)) }
                        // Up and Down set it here, as Left and Right go along the bar.
                        if (levels && r.note != null) Canvas(Modifier.padding(start = 7.dp).size(9.dp, 14.dp)) {
                            fun tip(y: Float, d: Float) = drawPath(Path().apply { moveTo(0f, y); lineTo(size.width, y); lineTo(size.width / 2, y + d); close() }, ink.quiet)
                            tip(size.height * 0.42f, -size.height * 0.36f); tip(size.height * 0.58f, size.height * 0.36f)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                SheetHints(hints, ink.play, Modifier, onHint)
                Row(Modifier.weight(1f).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    if (marquee) {
                        Text(facts.title, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        facts.now?.let { Text("  ·  $it", style = MaterialTheme.typography.labelLarge, color = ink.quiet, maxLines = 1) }
                    }
                }
                Times(facts, ink)
            }
        }
    }
}

/** How far the bar's edge is under its middle, 0 to 1, [x] of the way along. */
private fun bend(x: Float): Float = (2 * x - 1).let { it * it }

/** [name] with its own middle at [x] from the start, and [more] after it; moved in only where both would leave the screen. */
@Composable
private fun Under(modifier: Modifier, x: androidx.compose.ui.unit.Density.() -> Int, name: @Composable () -> Unit, more: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    androidx.compose.ui.layout.Layout({ Box { name() }; Row(verticalAlignment = Alignment.CenterVertically, content = more) }, modifier) { m, c ->
        val edge = 18.dp.roundToPx(); val room = (c.maxWidth - 2 * edge).coerceAtLeast(0)
        val after = m[1].measure(c.copy(minWidth = 0, minHeight = 0, maxWidth = room))
        val word = m[0].measure(c.copy(minWidth = 0, minHeight = 0, maxWidth = (room - after.width).coerceAtLeast(0)))
        val high = maxOf(word.height, after.height)
        layout(c.maxWidth, high) {
            val at = (x() - word.width / 2).coerceIn(edge, (c.maxWidth - edge - word.width - after.width).coerceAtLeast(edge))
            word.placeRelative(at, (high - word.height) / 2); after.placeRelative(at + word.width, (high - after.height) / 2)
        }
    }

/** The achievements along the bar: one card each, those still to get first. */
@Composable
internal fun BarAchievements(rows: List<RetroAchievements.Achievement>, at: Int, ink: MenuInk, still: Boolean) {
    val scroll = rememberLazyListState()
    LaunchedEffect(at, rows) { if (rows.isNotEmpty()) { val to = (at - 1).coerceAtLeast(0); if (still) scroll.scrollToItem(to) else scroll.animateScrollToItem(to) } }
    LazyRow(Modifier.fillMaxSize(), scroll, contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        itemsIndexed(rows, key = { _, a -> "${a.id}:${a.order}" }) { n, a ->
            val on = n == at
            Row(
                Modifier.width(236.dp).fillMaxHeight().padding(vertical = 2.dp).drawBehind { if (on) key(ink, Offset.Zero, size, false) else drawRoundRect(ink.ink.copy(alpha = 0.08f), cornerRadius = CornerRadius(KeyRound.toPx())) }
                    .semantics { selected = on }.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RaBadge(a, 38.dp)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(a.title, style = MaterialTheme.typography.titleSmall, color = if (on) ink.onKey else ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(a.description, style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp), color = if (on) ink.onKey else ink.quiet, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (a.earned) Box(Modifier.padding(start = 6.dp).size(20.dp).drawBehind { drawCircle(if (on) ink.onKey else ink.key) }.padding(4.dp)) { TickMark(if (on) ink.key else ink.onKey) }
            }
        }
    }
}

/** The order the achievements are gone through in. */
internal fun achievementLine(p: RetroAchievements.Progress) = RaList.filter(p.achievements, RaList.Filter.Locked) + RaList.filter(p.achievements, RaList.Filter.Unlocked)
