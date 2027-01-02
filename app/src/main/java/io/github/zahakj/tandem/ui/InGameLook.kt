package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * What a player sees of Tandem while a game runs, as one family (design/ingame-look):
 *  - GameSheet: the menu over the game, a solid sheet fixed to the screen's starting edge. It is solid so that the game
 *    needs no dimming and no blur: nothing is drawn over the rest of the picture, bright or dark.
 *  - GamePage: the companion on the lower screen (InGamePage.kt).
 * Both are made of the same parts (the marquee, the rows, the foot) in the game's own colours (PlayInk), and both only
 * draw what they are given: no stores, no focus, no clocks of their own. Whoever holds the window turns the buttons
 * into "which row" and passes the words in.
 */

/** The colours of one game: a dark ground and a light mark taken from its art, so every game has its own sheet. */
class PlayInk(val ground: Color, val raised: Color, val ink: Color, val quiet: Color, val mark: Color, val onMark: Color) {
    /** What a picture gives a page: its hue, and how much colour it has at all. */
    class Tone(val hue: Float, val strength: Float)

    companion object {
        /** Our own hues for a game without art: steady for a title, never grey. */
        private val spare = floatArrayOf(168f, 262f, 206f, 22f, 44f, 330f)

        fun of(hue: Float, strength: Float = 1f): PlayInk {
            val s = strength.coerceIn(0f, 1f)
            return PlayInk(
                ground = Color.hsv(hue, 0.42f * s, 0.115f),
                raised = Color.hsv(hue, 0.36f * s, 0.2f),
                ink = Color(0xFFF6F4F8),
                quiet = Color(0xFFF6F4F8).copy(alpha = 0.66f),
                mark = Color.hsv(hue, 0.34f * s + 0.04f, 0.96f),
                onMark = Color.hsv(hue, 0.5f * s, 0.10f),
            )
        }

        fun of(title: String): PlayInk = of(tone(title).hue)

        /** The tone of a game without art: one of our own hues, steady for its name. */
        fun tone(title: String): Tone = Tone(spare[(title.hashCode() and 0x7fffffff) % spare.size], 1f)

        /**
         * The lower screen's page: the player's own theme and highlight colour, with the ground leaning to the game's [tone], so
         * the art above it ends in a colour of its own and the page is still the player's Tandem, light or dark.
         */
        fun themed(tone: Tone): PlayInk {
            val t = Themes.live
            val dark = t.background.luminance() < 0.4f
            val s = tone.strength.coerceIn(0f, 1f)
            val toned = if (dark) Color.hsv(tone.hue, 0.5f * s, 0.16f) else Color.hsv(tone.hue, 0.14f * s, 0.97f)
            val ground = lerp(t.background.copy(alpha = 1f), toned, 0.62f)
            return PlayInk(ground, lerp(ground, t.text, 0.1f), t.text, lerp(ground, t.text, 0.66f), Palette.readable(Palette.highlightFor(Palette.Mint)), t.onAccent)
        }

        /**
         * From the art: the hue that carries most colour in a small copy of it. A picture with hardly any colour (a
         * black-and-white cover) gives a ground that is nearly neutral instead of a made-up hue.
         */
        fun of(art: Bitmap): PlayInk = tone(art).let { of(it.hue, it.strength) }

        fun tone(art: Bitmap): Tone {
            val small = Bitmap.createScaledBitmap(art, 24, 24, true)
            val weight = FloatArray(24)
            var colour = 0f
            val hsv = FloatArray(3)
            for (y in 0 until 24) for (x in 0 until 24) {
                android.graphics.Color.colorToHSV(small.getPixel(x, y), hsv)
                val w = hsv[1] * hsv[2]
                weight[(hsv[0] / 15f).toInt().coerceIn(0, 23)] += w
                colour += w
            }
            if (small !== art) small.recycle()
            var best = 0
            for (i in 1 until 24) if (weight[i] + weight[(i + 1) % 24] > weight[best] + weight[(best + 1) % 24]) best = i
            return Tone(best * 15f + 11f, (colour / 576f * 3.2f).coerceIn(0.12f, 1f))
        }
    }
}

/** What is said about the game. Words come ready, in the player's language; nothing here is looked up. */
class SheetFacts(
    val title: String,
    /** "21 min", this sitting. */
    val now: String?,
    /** "14 h in all". */
    val total: String? = null,
    val art: ImageBitmap? = null,
    val logo: ImageBitmap? = null,
    /** Earned and all, when the game has a set. */
    val trophies: Pair<Int, Int>? = null,
    /** The player's own latest pictures of this game, newest first. */
    val shots: List<ImageBitmap> = emptyList(),
    val clock: String? = null,
    val battery: String? = null,
    /** "52 fps", when the Monitor measures; on the page it stands by the time and opens the Monitor. */
    val pace: String? = null,
    val charging: Boolean = false,
)

/** One row. [note] stands at its end in few characters ("12 / 30", "52"). */
/**
 * [icons]: a few small pictures at its end instead (the player's own apps), each one to tap.
 * [on]: it is on or off, and a small switch at its end says so: the words for it are too long beside a label in half the languages.
 */
class PlayRow(val id: Any, val label: String, val glyph: Glyph, val note: String? = null, val icons: List<ImageBitmap> = emptyList(), val on: Boolean? = null)

/** How the family moves, in one place (ms). The curves: out fast and settle; leave without lingering. */
object PlayMotion {
    const val OPEN_MS = 140
    const val CLOSE_MS = 110
    const val STEP_MS = 90
    const val PRESS_IN_MS = 50
    const val PRESS_OUT_MS = 120
    const val ART_MS = 120
    /** From one page of the sheet to another, which may be wider. */
    const val PAGE_MS = 150
    /**
     * How dark the rest of the game's picture gets while the sheet is open, 0 to 1. 0 draws nothing there at all, and
     * the window can then be only as large as the sheet. One number, to be measured on a device before it is anything else.
     */
    const val DIM = 0f
    /** How far the sheet travels in from its edge. */
    val travel = 28.dp
    val arrive = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val leave = CubicBezierEasing(0.4f, 0f, 1f, 1f)
}

internal val SheetRowHeight = 40.dp
/** The least of the art: the clock and the name in two small lines. */
private val LeastArt = 74.dp
/** Round on the side of the game. */
internal val GameSheetShape = RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp)
internal val SheetLit = RoundedCornerShape(12.dp)

/**
 * The menu over the game. It fills the height at the starting edge and is as wide as [GameSheetWidth] says; the window
 * can be exactly this size, so the rest of the game's picture stays untouched. [shown] runs 0 to 1 while it opens.
 * [room]: laid out for so many rows, so the head stays where it is while other rows, fading in with [rowsIn], take their place.
 * With [marquee] off (the companion below already shows the game) it starts at the rows: nothing is said twice.
 */
@Composable
internal fun GameSheet(
    facts: SheetFacts, ink: PlayInk, rows: List<PlayRow>, at: Int, hints: List<SheetHint>,
    modifier: Modifier = Modifier, marquee: Boolean = true, shown: Float = 1f, still: Boolean = false, pressed: Boolean = false,
    room: Int = rows.size, rowsIn: () -> Float = { 1f },
    onRow: (Int) -> Unit = {}, onHint: (String) -> Unit = {},
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    BoxWithConstraints(modifier.fillMaxHeight()) {
        val low = maxHeight < 440.dp
        val big = LocalDensity.current.fontScale > 1.15f
        Column(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    alpha = shown
                    if (!still) translationX = (1f - shown) * PlayMotion.travel.toPx() * (if (rtl) 1f else -1f)
                }
                .clip(GameSheetShape).background(ink.ground),
        ) {
            val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.3f)
            // The art takes what the rows, the time and the foot leave: every row and the foot are always whole.
            val least = LeastArt * scale
            // The time, the foot, and clear air between the last row and the foot; only the words grow with the text.
            val rest = (if (low) 42.dp else 58.dp) + 26.dp * scale
            val rowH = minOf(if (big) 42.dp else SheetRowHeight, (this@BoxWithConstraints.maxHeight - rest - least) / room.coerceAtLeast(1))
            val artH = (this@BoxWithConstraints.maxHeight - rowH * room - rest).coerceIn(least, 170.dp)
            if (marquee) Box {
                Marquee(facts, ink, artH, Modifier.fillMaxWidth())
                Status(facts, ink, Modifier)
            } else Status(facts, ink, Modifier.padding(bottom = if (low) 6.dp else 14.dp))
            if (marquee) TimeLine(facts, ink, Modifier.padding(horizontal = 18.dp).padding(top = 2.dp, bottom = if (low) 6.dp else 12.dp))
            SheetRows(rows, at, ink, Modifier.padding(horizontal = 6.dp).graphicsLayer { alpha = rowsIn() }, still, pressed, rowH, onRow)
            Spacer(Modifier.weight(1f))
            SheetHints(hints, ink, Modifier.padding(horizontal = 18.dp).padding(bottom = if (low) 10.dp else 14.dp), onHint)
        }
    }
}

/** A little over a third of the screen, never narrower than its words need nor wider than it looks light. */
fun GameSheetWidth(screen: Dp, fontScale: Float = 1f): Dp = (screen * 0.34f).coerceIn(216.dp * fontScale.coerceIn(1f, 1.3f), 304.dp)

/**
 * The game's own face: its art fading into the sheet's ground, its logo (or its name, set large) at the foot. Without
 * art the ground itself carries it: two soft rounds of the game's mark and the name, so no game looks empty.
 */
@Composable
private fun Marquee(facts: SheetFacts, ink: PlayInk, height: Dp, modifier: Modifier) {
    val shade = remember(facts.art) { facts.art?.let(::shadeOver) ?: 0f }
    Box(modifier.height(height)) {
        if (facts.art != null) {
            Image(
                facts.art, null, Modifier.fillMaxSize().drawWithContent {
                    drawContent()
                    // The sheet has its clock at the top: one shade from the edge to the rows, only ever darker, so no art shows a band.
                    drawRect(Brush.verticalGradient(0f to ink.ground.copy(alpha = shade), 0.45f to ink.ground.copy(alpha = shade + (1f - shade) * 0.3f), 1f to ink.ground))
                },
                contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
            )
        } else {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(listOf(ink.raised, ink.ground)))
                val r = size.height * 0.9f
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width * 0.14f else size.width * 0.86f
                drawCircle(ink.mark.copy(alpha = 0.16f), r, Offset(x, size.height * 0.1f))
                drawCircle(ink.mark.copy(alpha = 0.22f), r * 0.56f, Offset(x, size.height * 0.1f))
            }
        }
        Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 18.dp).padding(bottom = 4.dp)) {
            if (facts.logo != null) Image(facts.logo, facts.title, Modifier.height(height * 0.42f).widthIn(max = 190.dp), contentScale = ContentScale.Fit, alignment = Alignment.BottomStart)
            else SheetName(facts.title, ink, height)
        }
    }
}

/** As much shade as white words need on this picture: much on a pale one, little on a dark one, which keeps its colours. */
private fun shadeOver(art: ImageBitmap): Float = runCatching {
    val b = art.asAndroidBitmap()
    val small = android.graphics.Bitmap.createScaledBitmap(b, 12, 8, true)
    val light = (0 until 12 * 5).maxOf { Color(small.getPixel(it % 12, it / 12)).luminance() }
    if (small !== b) small.recycle()
    0.2f + 0.45f * ((light - 0.12f) / 0.4f).coerceIn(0f, 1f)
}.getOrDefault(0.6f)

/** The name as large as it stands whole under the clock: a smaller step, then two lines, before it is ever cut. */
@Composable
private fun SheetName(title: String, ink: PlayInk, height: Dp) = BoxWithConstraints {
    val measure = rememberTextMeasurer()
    val name = MaterialTheme.typography.titleLarge.forNames().copy(fontWeight = FontWeight.Bold)
    val d = LocalDensity.current
    val (style, lines) = remember(title, maxWidth, height, d, name) {
        val room = with(d) { (height - 18.dp).toPx() - 19.sp.toPx() }
        val steps = listOf(20 to 1, 20 to 2, 17 to 1, 17 to 2, 15 to 2).map { (size, n) -> name.copy(fontSize = size.sp, lineHeight = (size + 3).sp) to n }
        steps.firstOrNull { (s, n) ->
            val t = measure.measure(title, s, TextOverflow.Clip, maxLines = n, constraints = Constraints(maxWidth = constraints.maxWidth))
            !t.hasVisualOverflow && (n == 1 || t.size.height <= room)
        } ?: steps.last().takeIf { (s, n) -> with(d) { s.lineHeight.toPx() } * n <= room } ?: (steps[2].first to 1)
    }
    Text(title, style = style, color = ink.ink, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/** One line of time. */
@Composable
private fun TimeLine(facts: SheetFacts, ink: PlayInk, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        facts.now?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = ink.mark, maxLines = 1) }
        facts.total?.let {
            Text("  ·  ", style = MaterialTheme.typography.labelLarge, color = ink.quiet)
            Text(it, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, color = ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * The rows: words on the ground, no boxes. Only the chosen one has a shape, the game's mark, and that one shape slides
 * from row to row (one layer moving, nothing else redrawn).
 */
@Composable
internal fun SheetRows(rows: List<PlayRow>, at: Int, ink: PlayInk, modifier: Modifier, still: Boolean, pressed: Boolean, rowH: Dp, onRow: (Int) -> Unit) {
    val y = animateDpAsState(rowH * at.coerceAtLeast(0), if (still) snap() else tween(PlayMotion.STEP_MS, easing = PlayMotion.arrive), label = "row")
    val lit = at in rows.indices
    Box(
        // The shape is drawn, not laid out: while it slides only this drawing runs again.
        modifier.drawBehind {
            if (!lit) return@drawBehind
            val gap = 1.dp.toPx()
            val h = rowH.toPx() - gap * 2
            val s = if (pressed && !still) 0.97f else 1f
            val w = size.width * s
            drawRoundRect(ink.mark, Offset((size.width - w) / 2, y.value.toPx() + gap + h * (1 - s) / 2), Size(w, h * s), CornerRadius(12.dp.toPx()))
        },
    ) {
        SheetRowWords(rows, ink.ink, ink.quiet, rowH, Modifier) { n -> Modifier.clip(SheetLit).onlyTouched().clickable { onRow(n) }.semantics { selected = n == at } }
        // The same words in the mark's dark ink, cut to the shape: under it they are always readable, also halfway between two rows.
        if (lit) SheetRowWords(rows, ink.onMark, ink.onMark, rowH, Modifier.matchParentSize().drawWithContent {
            val top = y.value.toPx()
            clipRect(top = top, bottom = top + rowH.toPx()) { this@drawWithContent.drawContent() }
        }) { Modifier }
    }
}

/** As wide as its words and a hair more: given their exact width, an Arabic word can count as too long, and nothing of it is drawn. */
internal fun Modifier.whole() = layout { m, c ->
    val w = (m.maxIntrinsicWidth(c.maxHeight) + 2.dp.roundToPx()).coerceAtMost(c.maxWidth)
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(p.width, p.height) { p.place(0, 0) }
}

@Composable
internal fun SheetRowWords(rows: List<PlayRow>, ink: Color, quiet: Color, rowH: Dp, modifier: Modifier, each: (Int) -> Modifier) {
    Column(modifier) {
        rows.forEachIndexed { n, r ->
            Row(Modifier.fillMaxWidth().height(rowH).then(each(n)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(r.glyph, quiet, Modifier.size(18.dp))
                Spacer(Modifier.width(12.dp))
                // The row's own word stays whole; what stands beside it gives way.
                Text(r.label, if (r.note == null) Modifier.weight(1f) else Modifier.whole(), style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                for (i in r.icons.take(3)) Image(i, null, Modifier.padding(start = 6.dp).size(24.dp).clip(RoundedCornerShape(7.dp)))
                r.on?.let { RowSwitch(it, ink, quiet, Modifier.padding(start = 10.dp), Tx.s(if (it) R.string.common_on else R.string.common_off)) }
                r.note?.let { Text(it, Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.labelLarge, color = quiet, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/**
 * On: a full track with its knob at the end. Off: only the outline, its knob at the start. In one colour, so it also reads on the
 * mark. [said]: for a screen reader, where the row doesn't tell it itself.
 */
@Composable
internal fun RowSwitch(on: Boolean, ink: Color, quiet: Color, modifier: Modifier = Modifier, said: String? = null) {
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    Spacer(modifier.size(28.dp, 16.dp).then(if (said != null) Modifier.semantics { contentDescription = said } else Modifier).drawBehind {
        val r = size.height / 2
        val line = 1.5.dp.toPx()
        if (on) drawRoundRect(ink.copy(alpha = ink.alpha * 0.4f), cornerRadius = CornerRadius(r))
        else drawRoundRect(quiet, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(r), androidx.compose.ui.graphics.drawscope.Stroke(line))
        drawCircle(if (on) ink else quiet, if (on) r else r - 4.dp.toPx(), Offset(if (on != rtl) size.width - r else r, r))
    })
}

/** The clock and the battery along the top, where they are looked for. */
@Composable
private fun Status(facts: SheetFacts, ink: PlayInk, modifier: Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(facts.clock.orEmpty(), style = MaterialTheme.typography.labelLarge, color = ink.ink, maxLines = 1)
        SheetBattery(facts, ink.ink)
    }
}

/** "82%", with Tandem's own bolt before it while charging, in the words' color. */
@Composable
internal fun SheetBattery(facts: SheetFacts, color: Color, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.labelLarge) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (facts.charging && facts.battery != null) GlyphIcon(Glyph.Bolt, color, Modifier.size(15.dp))
        Text(facts.battery.orEmpty(), style = style, color = color, maxLines = 1)
    }
}

/** The menu lights its own row: Compose's focus would draw a second box round another. */
internal fun Modifier.onlyTouched() = focusProperties { canFocus = false }

/** What [button] does: a small picture, or [word] for whoever chose words (Button hints); a screen reader hears the word. */
internal class SheetHint(val button: String, val word: String, val glyph: Glyph)

/** What the buttons do; a tap on one does it too. */
@Composable
internal fun SheetHints(hints: List<SheetHint>, ink: PlayInk, modifier: Modifier = Modifier, onHint: (String) -> Unit) {
    val look = io.github.zahakj.tandem.data.Store.settings.look
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (h in hints) Row(Modifier.clip(RoundedCornerShape(9.dp)).onlyTouched().clickable(onClickLabel = h.word) { onHint(h.button) }.semantics(mergeDescendants = true) { contentDescription = h.word }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.height(18.dp).widthIn(min = 18.dp).background(ink.raised, RoundedCornerShape(9.dp)).padding(horizontal = if (h.button.length > 1) 5.dp else 0.dp), contentAlignment = Alignment.Center) {
                Text(Prompts.physical(h.button, look.prompts).glyph, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp, lineHeight = 12.sp), color = ink.ink, maxLines = 1)
            }
            Spacer(Modifier.width(5.dp))
            if (look.hintStyle == "words") Text(h.word, style = MaterialTheme.typography.labelLarge, color = ink.quiet, maxLines = 1)
            else GlyphIcon(h.glyph, ink.quiet, Modifier.size(16.dp))
        }
    }
}

@Composable
internal fun SheetLine(part: Float, ink: PlayInk, modifier: Modifier) {
    Canvas(modifier.height(4.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(ink.raised, size = size, cornerRadius = r)
        val w = size.width * part.coerceIn(0f, 1f)
        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f
        if (w > 0f) drawRoundRect(ink.mark, Offset(x, 0f), Size(w, size.height), r)
    }
}

/**
 * Arabic falls back to Android's own Arabic letters, smaller and thinner than Nunito's at the same size: a step larger and
 * bold, they read as strong as the rest.
 */
@Composable
internal fun SheetType(content: @Composable () -> Unit) {
    if (io.github.zahakj.tandem.Lang.locale.language != "ar") { content(); return }
    val t = MaterialTheme.typography
    fun androidx.compose.ui.text.TextStyle.up() = copy(fontSize = fontSize * 1.12f, fontWeight = FontWeight.Bold)
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        typography = t.copy(titleMedium = t.titleMedium.up(), titleSmall = t.titleSmall.up(), labelLarge = t.labelLarge.up(), labelMedium = t.labelMedium.up()),
        content = content,
    )
}

/** The sheet itself without its rows, for another page in the same place (the achievements). */
@Composable
internal fun SheetFrame(ink: PlayInk, shown: Float, shape: androidx.compose.ui.graphics.Shape = GameSheetShape, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize().graphicsLayer { alpha = shown }.clip(shape).background(ink.ground)) { content() }
}
