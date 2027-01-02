package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/*
 * The one list of achievements: calm rows on the page's own ground, a picture, a name, a quiet line and one note at the
 * end, under one filled highlight. The page of all games, one game's page and the accounts are made of it, the game's
 * page on the lower screen and the menu over a game take its rows.
 *
 * The highlight is one drawing behind the rows ([Glide]), and the list follows it: how far the list is scrolled comes
 * from where the highlight is in that very frame, so the two never run apart. The words change their color exactly at the
 * highlight's edge ([underMark]), so they can be read in every frame of a move; nothing is composed again as it moves.
 */

/** The colors of the rows on [ground]: [mark] is the highlight, [onMark] and [onMarkQuiet] the words on it. */
@Immutable
internal class RowInk(val ground: Color, val ink: Color, val quiet: Color, val mark: Color, val onMark: Color, val onMarkQuiet: Color, val line: Color, val part: Color, val warm: Color, val chip: Color) {
    companion object {
        /** From the look in use. The highlight is the accent made pale on a dark look, and nearly black on a light one: never a mid tone, whose words would be hard to read. */
        fun of(t: ThemeSpec, ground: Color = t.backgroundDeep): RowInk {
            val g = ground.copy(alpha = 1f)
            val light = g.luminance() > 0.5f
            val mark = if (light) lerp(t.text.copy(alpha = 1f), Color.Black, 0.12f) else lerp(t.accent.copy(alpha = 1f), Color.White, 0.5f)
            val on = if (mark.luminance() > 0.4f) Color(0xFF1C1A22) else Color.White
            return RowInk(
                g, t.text, Contrast.readable(t.muted, g, t.text), mark, on, Contrast.readable(lerp(on, mark, 0.28f), mark, on), t.text.copy(alpha = 0.13f),
                Contrast.readable(t.accent, g, t.text, Contrast.LARGE), Contrast.readable(t.peach, g, t.text), lerp(g, t.text, 0.1f),
            )
        }
    }
}

internal val rowInk: RowInk
    @Composable get() { val t = Themes.live; return remember(t) { RowInk.of(t) } }

/** A tap without a ripple: what is tapped answers by the highlight coming to it. */
@Composable
internal fun Modifier.plainTap(tap: () -> Unit): Modifier = clickable(remember { MutableInteractionSource() }, indication = null, onClick = tap)

/** How much of the highlighted row's neighbors stays in sight above and below it, and clear of the list's soft edges. */
private val ClearOfEdge = 40.dp

/**
 * Where the rows of a list stand, in px: all of one height, or as high as [highs] says, with room for a heading before row
 * [headAt] (-1: none), or for a line over every row [overs] gives one, which goes with its row.
 */
internal class RowPlaces(val pitch: Float, val headAt: Int, val headH: Float, val count: Int, highs: FloatArray? = null, private val overs: FloatArray? = null) {
    /** Where each row begins when they differ, and where the last ends. */
    private val tops = if (highs == null && overs == null) null else FloatArray(count + 1).also { for (i in 0 until count) it[i + 1] = it[i] + (highs?.get(i) ?: pitch) + over(i) }
    private fun over(i: Int): Float = overs?.getOrNull(i) ?: 0f
    private fun at(i: Int): Float = tops?.let { it[i.coerceIn(0, count)] } ?: (i * pitch)
    fun high(i: Int): Float = if (tops != null && i in 0 until count) at(i + 1) - at(i) - over(i) else pitch
    /** How high the highlight is with its top at [y]: from one row's height to the next one's on the way. */
    fun highAt(y: Float): Float {
        if (tops == null || count == 0) return pitch
        var i = 0
        while (i < count - 1 && top(i + 1) <= y) i++
        val part = ((y - top(i)) / high(i)).coerceIn(0f, 1f)
        return high(i) + (high((i + 1).coerceAtMost(count - 1)) - high(i)) * part
    }
    fun top(i: Int): Float = at(i) + over(i) + if (headAt in 0..i) headH else 0f
    /** The place of row [i] among the list's items, the heading being one of them. */
    fun item(i: Int): Int = if (headAt in 0..i) i + 1 else i
    /** Where item [n] begins. */
    fun begins(n: Int): Float = if (headAt < 0 || n <= headAt) at(n) else at(n - 1) + headH
    val whole: Float get() = at(count) + if (headAt in 0..count) headH else 0f
    /** How far a list [view] high is scrolled, from [now], for a row whose top is [y] to stand clear of both ends. */
    fun scrollFor(y: Float, now: Float, view: Float, clear: Float): Float {
        val h = highAt(y)
        val c = minOf(clear, ((view - h) / 2f).coerceAtLeast(0f))
        return now.coerceIn(minOf(y + h + c - view, y - c), y - c).coerceIn(0f, (whole - view).coerceAtLeast(0f))
    }
}

/**
 * [count] rows of one height under one highlight on row [at] (-1: on none). [id]: another list: it stands in its place at once.
 * [highs]: how high each row is, where they are not all [rowH]. [overs]: how high the line over a row is ([over] draws it), 0 for none. [row] draws row i; `on` is true while what lies on the highlight is drawn, and is read only while drawing, never in a layer's own block.
 */
@Composable
internal fun QuietList(
    id: Any, count: Int, at: Int, rowH: Dp, ink: RowInk, modifier: Modifier = Modifier, gap: Dp = 4.dp, inset: Dp = 14.dp, pressed: Boolean = false,
    highs: List<Dp>? = null, overs: List<Dp>? = null, over: @Composable (Int) -> Unit = {}, headAt: Int = -1, headH: Dp = 0.dp, head: @Composable () -> Unit = {}, tag: String = "row", onTap: (Int) -> Unit, row: @Composable (Int, State<Boolean>) -> Unit,
) {
    val d = LocalDensity.current
    val gapPx = with(d) { gap.toPx() }
    // Whole pixels: the list places its items on them, and the highlight has to land where they do.
    val highPx = with(d) { rowH.roundToPx() }
    val pitchPx = with(d) { (rowH + gap).roundToPx() }
    val headPx = with(d) { headH.roundToPx() }
    val clear = with(d) { ClearOfEdge.toPx() }
    val places = remember(pitchPx, headAt, headPx, count, highs, overs, d) {
        RowPlaces(pitchPx.toFloat(), headAt, headPx.toFloat(), count, highs?.let { h -> FloatArray(count) { i -> with(d) { (h[i] + gap).roundToPx() }.toFloat() } },
            overs?.let { o -> FloatArray(count) { i -> with(d) { o[i].roundToPx() }.toFloat() } })
    }
    val state = remember(id) { LazyListState((places.item(at.coerceAtLeast(0)) - 2).coerceAtLeast(0)) }
    val glide = remember(id) { Glide() }
    var view by remember { mutableIntStateOf(0) }
    val still = Motion.still
    fun scrolled() = places.begins(state.firstVisibleItemIndex) + state.firstVisibleItemScrollOffset
    LaunchedEffect(id, at, places, view) {
        if (at !in 0 until count || view == 0) return@LaunchedEffect
        val y = places.top(at)
        val s = scrolled()
        val far = !glide.shown || abs(y - glide.top) > view || y + pitchPx < s - view || y > s + view * 2
        if (far) {
            // Another list, or a long way: there at once, not past everything between.
            val to = places.scrollFor(y, if (glide.shown) s else 0f, view.toFloat(), clear)
            val n = (0 until count).let { r -> var lo = 0; var hi = r.last + 1; while (lo < hi) { val m = (lo + hi + 1) / 2; if (places.begins(m) <= to) lo = m else hi = m - 1 }; lo }
            state.scrollToItem(n, (to - places.begins(n)).toInt())
            glide.moveTo(y, still = true); glide.open(still = true)
            return@LaunchedEffect
        }
        val end = places.scrollFor(y, s, view.toFloat(), clear)
        val (low, high) = minOf(s, end) to maxOf(s, end)
        glide.moveTo(y, still, Motion.focus(), lead = LEAD) { now ->
            val to = places.scrollFor(now, scrolled(), view.toFloat(), clear).coerceIn(low, high)
            val by = to - scrolled()
            if (by != 0f) state.dispatchRawDelta(by)
        }
        // A spring that ended a pixel short, or a list that moved meanwhile.
        (places.scrollFor(y, scrolled(), view.toFloat(), clear) - scrolled()).let { if (abs(it) >= 1f) state.dispatchRawDelta(it) }
    }
    var touched by remember(id) { mutableIntStateOf(-1) }
    val sink = animateFloatAsState(if (pressed || touched >= 0 && touched == at) 1f else 0f, Motion.timed(if (pressed || touched >= 0) 50 else 140), label = "row-press")
    fun markHigh() = if (highs == null) highPx.toFloat() else places.highAt(glide.top) - gapPx
    val tap by rememberUpdatedState(onTap)
    val lit by rememberUpdatedState(at in 0 until count)
    Box(modifier.onSizeChanged { view = it.height }) {
        LazyColumn(
            Modifier.fillMaxSize().fadingEdges(state).clipToBounds().drawBehind {
                if (!lit || !glide.shown) return@drawBehind
                val y = glide.top - scrolled() + gapPx / 2f
                val m = markAt(size.width, y, markHigh(), sink.value)
                drawRoundRect(ink.mark, Offset(m.left, m.top), Size(m.width, m.height), m.topLeftCornerRadius)
            }.testTag("$tag-list"),
            state,
        ) {
            items(count + if (headAt in 0..count) 1 else 0, contentType = { it == headAt }) { n ->
                if (n == headAt) { Box(Modifier.fillMaxWidth().height(headH).padding(horizontal = inset), contentAlignment = Alignment.BottomStart) { head() }; return@items }
                val i = if (headAt in 0 until n) n - 1 else n
                val above = overs?.getOrNull(i) ?: 0.dp
                val on = remember(glide, places, i) { UnderMark() }
                val lies = remember(glide, places, i) {
                    derivedStateOf {
                        val by = glide.top - places.top(i)
                        if (!glide.shown || !lit || by >= places.high(i) || by + markHigh() + gapPx <= 0f) MarkUnder.Off else if (abs(by) < 0.5f) MarkUnder.On else MarkUnder.Partly
                    }
                }
                val line: @Composable () -> Unit = { Box(
                    Modifier.fillMaxWidth().height((highs?.getOrNull(i) ?: rowH) + gap).semantics { selected = i == at; onClick { tap(i); true } }
                        .pointerInput(i, id) { detectTapGestures(onPress = { touched = i; tryAwaitRelease(); touched = -1 }, onTap = { tap(i) }) }
                        .underMark(on, lies, ink.mark) { markAt(size.width, glide.top - places.top(i) + gapPx / 2f, markHigh(), sink.value) }
                        .padding(horizontal = inset, vertical = gap / 2).testTag(if (i == at) "$tag-on" else tag),
                    contentAlignment = Alignment.CenterStart,
                ) { row(i, on) } }
                if (above > 0.dp) Column(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(above).padding(horizontal = inset), contentAlignment = Alignment.BottomStart) { over(i) }
                    line()
                } else line()
            }
        }
    }
}

/** Whether the highlight is under a row: not at all, under a part of it on its way, or at rest under the whole of it. */
private enum class MarkUnder { Off, Partly, On }

/** What a row asks while it draws: is this pass the one on the highlight? Set just before each pass, so no state of the page. */
private class UnderMark : State<Boolean> { override var value = false }

/** The highlight's shape, its top at [y], a little smaller by [sink] while pressed. */
private fun Density.markAt(wide: Float, y: Float, high: Float, sink: Float): RoundRect {
    val by = 0.009f * sink
    return RoundRect(Rect(wide * by, y + high * by, wide * (1f - by), y + high * (1f - by)), CornerRadius(minOf(20.dp.toPx(), high * 0.3f) * (1f - 2f * by)))
}

/**
 * Draws a row in its own colors, and over that, inside the highlight ([mark]) only, the highlight and the row in the
 * colors for it. While the highlight passes, each letter is split at its edge and both halves can be read.
 */
private fun Modifier.underMark(on: UnderMark, lies: State<MarkUnder>, color: Color, mark: ContentDrawScope.() -> RoundRect): Modifier = drawWithContent {
    val now = lies.value
    on.value = now == MarkUnder.On
    drawContent()
    if (now == MarkUnder.Partly) {
        clipPath(Path().apply { addRoundRect(mark()) }) {
            drawRect(color)
            on.value = true
            this@drawWithContent.drawContent()
        }
        on.value = false
    }
}

/** How much of the way to the next row the highlight has gone in the very frame of the press. */
private const val LEAD = 0.35f

/** One row's words: a picture ([lead]), a name, a quiet line under it, and at the end a note or a thin line of progress. */
@Composable
internal fun QuietRow(
    title: String, line: String, ink: RowInk, on: State<Boolean>, rowH: Dp, modifier: Modifier = Modifier, end: String? = null, warm: Boolean = false, tick: Boolean = false,
    part: Float? = null, partW: Dp = 72.dp, sign: String? = null, names: Boolean = false, lines: Int = 1, lead: @Composable (Dp) -> Unit,
) {
    val style = LocalTextStyle.current
    val name = remember(style, names) { (if (names) style.forNames() else style).copy(fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold) }
    val quiet = remember(style, names) { (if (names) style.forNames() else style).copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold) }
    Row(modifier.fillMaxWidth().height(rowH), verticalAlignment = Alignment.CenterVertically) {
        lead(rowH * 0.7f)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Say(title, name) { if (on.value) ink.onMark else ink.ink }
            if (line.isNotBlank()) Say(line, quiet, lines = lines) { if (on.value) ink.onMarkQuiet else ink.quiet }
        }
        if (part != null) {
            Spacer(Modifier.width(18.dp))
            PartLine(part, Modifier.width(partW).height(3.dp), { if (on.value) ink.onMark.copy(alpha = 0.22f) else ink.line }) { if (on.value) ink.onMark else ink.part }
        }
        if (end != null && end.isNotBlank()) {
            Spacer(Modifier.width(14.dp))
            Say(end, quiet.copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.End), Modifier.widthIn(max = 124.dp)) { if (on.value) ink.onMarkQuiet else if (warm) ink.warm else ink.quiet }
        }
        if (sign != null) {
            Spacer(Modifier.width(14.dp))
            Mind(Modifier.size(18.dp).semantics { contentDescription = sign }) { if (on.value) ink.onMark else ink.warm }
        }
        if (tick) {
            Spacer(Modifier.width(12.dp))
            Tick(Modifier.size(16.dp)) { if (on.value) ink.onMark else ink.part }
        }
    }
}

/**
 * Words whose color is looked up while drawing. Drawn right into the row and not by BasicText: that one keeps its words in
 * a layer of its own, drawn once, so a row drawn a second time on the highlight ([underMark]) would show the first color.
 */
@Composable
internal fun Say(text: String, style: TextStyle, modifier: Modifier = Modifier, lines: Int = 1, color: ColorProducer) {
    val measurer = rememberTextMeasurer(2)
    var laid by remember { mutableStateOf<TextLayoutResult?>(null) }
    Spacer(
        modifier.semantics { this.text = AnnotatedString(text) }
            .drawBehind { laid?.let { drawText(it, color()) } }
            .layout { inner, room ->
                val l = measurer.measure(text, style, TextOverflow.Ellipsis, maxLines = lines, constraints = room.copy(minHeight = 0))
                laid = l
                // Placed although it is empty: what has nothing placed in it is not drawn.
                val p = inner.measure(Constraints.fixed(l.size.width, l.size.height))
                layout(l.size.width, l.size.height) { p.place(0, 0) }
            },
    )
}

/** A thin line of progress, filling from the reading side. */
@Composable
internal fun PartLine(part: Float, modifier: Modifier, track: () -> Color, fill: () -> Color) = Canvas(modifier.mirroredInRtl()) {
    val r = CornerRadius(size.height / 2f)
    drawRoundRect(track(), cornerRadius = r)
    if (part > 0f) drawRoundRect(fill(), size = Size((size.width * part.coerceAtMost(1f)).coerceAtLeast(size.height), size.height), cornerRadius = r)
}

@Composable
internal fun Tick(modifier: Modifier, color: () -> Color) = Canvas(modifier) {
    val w = size.minDimension * 0.15f
    val a = Offset(size.width * 0.12f, size.height * 0.54f)
    val b = Offset(size.width * 0.4f, size.height * 0.8f)
    val c = Offset(size.width * 0.9f, size.height * 0.22f)
    drawLine(color(), a, b, w, StrokeCap.Round)
    drawLine(color(), b, c, w, StrokeCap.Round)
}

/** A small sign to take care, where its words would push the row's own aside. */
@Composable
internal fun Mind(modifier: Modifier, color: () -> Color) = Canvas(modifier) {
    val u = size.minDimension / 24f
    val round = Stroke(2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(Path().apply { moveTo(12f * u, 3.5f * u); lineTo(21.5f * u, 20f * u); lineTo(2.5f * u, 20f * u); close() }, color(), style = round)
    drawLine(color(), Offset(12f * u, 9.5f * u), Offset(12f * u, 13.6f * u), 2.2f * u, StrokeCap.Round)
    drawCircle(color(), 1.35f * u, Offset(12f * u, 16.9f * u))
}

/** A badge not earned yet has no color. */
internal val GrayBadge = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * An achievement's picture as its service gave it, in its own colors once [earned] and pale gray before that. Without a
 * picture a cup, and for one its game hides ([secret]) a lock: its picture would give it away.
 */
@Composable
internal fun FeatBadge(url: String, earned: Boolean, size: Dp, modifier: Modifier = Modifier, secret: Boolean = false, plate: Color = rowInk.chip, mark: Color = rowInk.quiet) {
    val from = if (secret) "" else url
    if (from.isNotBlank()) LaunchedEffect(from) { Badges.want(listOf(from)) }
    Badges.arrived
    // Its own from then on: the store may let go of it while it is still looked at (MemoryRest).
    val own = remember(from) { arrayOfNulls<Badges.Badge>(1) }
    val b = Badges.of(from)?.also { own[0] = it } ?: own[0]
    Box(modifier.size(size).clip(rounded(size * 0.24f)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(plate)
            if (b != null) {
                val s = this.size.minDimension / minOf(b.w, b.h)
                scale(s, Offset.Zero) { drawRect(b.brush, size = Size(this@Canvas.size.width / s, this@Canvas.size.height / s), alpha = if (earned) 1f else 0.62f, colorFilter = if (earned) null else GrayBadge) }
            }
        }
        if (b == null) GlyphIcon(if (secret) Glyph.Lock else Glyph.Trophy, mark, Modifier.size(size * 0.46f))
    }
}
