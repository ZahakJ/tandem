package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.CoverCandidate
import io.github.zahakj.tandem.data.CoverRule
import io.github.zahakj.tandem.data.CoverSource
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as Named
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * The Journal's calendar: a month as the covers of what was played. The month and the ones on either side of it are
 * made and their covers decoded ahead, so another month is there whole in its first frame; a step over the days only
 * moves the one lifted tile. Covers are chosen and cropped by the app's one rule (data/CoverRule.kt), decoded at the
 * tile's size through the shared picture cache.
 */

/**
 * A cover ready to draw into a tile: the picture, where its crop sits, and whether it is too small to fill one ([whole]).
 * A [box]'s crop is worked out for the shape it is drawn in: one decode serves tall days and square rows alike.
 */
internal class DayCover(val image: ImageBitmap, val align: BiasAlignment, val whole: Boolean, val box: Boolean = false) {
    val brush = ShaderBrush(ImageShader(image))
    val bytes: Long get() = image.width * 4L * image.height

    /** Where the crop sits up and down in a [w] x [h] place; the slack is for the whole pixels a decode is rounded to. */
    fun biasY(w: Float, h: Float): Float = if (box && !whole) CoverRule.boxBiasY(image.width, image.height, w.toInt(), h.toInt(), slack = 0.02f) else align.verticalBias
}

/** The covers of the calendar, held while it is open. Main thread only. */
internal object JournalCovers {
    /** A game that has no picture at all: its tile says its name. */
    val None = DayCover(ImageBitmap(1, 1), BiasAlignment(0f, 0f), false)

    /** Three months of days that all differ at 200 KB a tile, and a little more: let go when the Journal closes. */
    private const val BUDGET = 24L * 1024 * 1024
    private val kept = LinkedHashMap<String, MutableState<DayCover?>>(64, 0.75f, true)

    /** The ones asked for longest ago go first; a tile that still shows one has it from the shared cache or keeps its own. */
    private fun trim() = Snapshot.withoutReadObservation {
        var bytes = kept.values.sumOf { it.value?.bytes ?: 0L }
        val i = kept.entries.iterator()
        while (bytes > BUDGET && i.hasNext()) {
            val c = i.next().value.value
            bytes -= c?.bytes ?: 0L
            i.remove()
            if (c != null) last.values.remove(c)
        }
    }

    /** The last cover each game had, shown while another size of it is on its way: only ones in [kept], so the budget holds for both. */
    private val last = HashMap<String, DayCover>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun bucket(px: Int) = ((px + 31) / 32) * 32

    /** The calendar's tile, in px: the one size every small cover of the Journal is decoded at, whichever screen draws it. */
    var tile by mutableStateOf(IntSize.Zero)

    /** [k]'s cover for a tile of [px]; null while it is on its way (state: the tile is drawn again when it is there). */
    fun of(ctx: Context, k: String, px: IntSize = tile): DayCover? {
        if (px.width <= 0 || px.height <= 0) return null
        val game = JournalData.game(k)
        val w = bucket(px.width); val h = bucket(px.height)
        if (game == null) return slot("gone:$k:${w}x$h") { state -> scope.launch { take(k, "gone:$k:${w}x$h", state, gone(ctx, k, w, h)) } } ?: last[k]
        val arts = CoverArts.of(ctx, game) ?: return last[k]
        // A cover here is a box where the game has one: key art only stands in for a game without.
        val boxes = arts.filter { it.source.boxLike }.ifEmpty { arts }
        val fit = CoverRule.choose(boxes.map { CoverCandidate(it.source, it.width, it.height) }, px.width, px.height) ?: return None
        val art = boxes[fit.index]
        val file = art.file
        // A day is as wide as it comes: a tall box fills it from its top, where the title is. Whole only when it is too small.
        val whole = fit.whole && CoverRule.zoom(art.width, art.height, px.width, px.height) > CoverRule.MAX_FILL
        val box = art.source.boxLike
        // The key covers have everywhere (GameCover), so one decoded for a list is there for the calendar, and the other way.
        val id = "cover:${file.path}:${w}x$h#" + Images.stampOf(file.path)
        return slot(id) { state ->
            val here = coil.Coil.imageLoader(ctx).memoryCache?.get(coil.memory.MemoryCache.Key(id))?.bitmap
            if (here != null && !fit.detect) { state.value = DayCover(here.asImageBitmap(), BiasAlignment(fit.biasX, fit.biasY), whole, box).also { last[k] = it }; trim(); return@slot }
            scope.launch {
                val align = if (fit.detect) withContext(Dispatchers.IO) { ArtPick.cropAlignment(file, px.width.toFloat() / px.height) } as? BiasAlignment else null
                // A picture just being saved over can't be read for a moment: a game isn't without a cover for that.
                var image = picture(ctx, file, id, w, h)
                for (ms in AGAIN) { if (image != null || kept[id] !== state) break; withContext(Dispatchers.IO) { delay(ms) }; image = picture(ctx, file, id, w, h) }
                take(k, id, state, image?.let { DayCover(it, align ?: BiasAlignment(fit.biasX, fit.biasY), whole, box) })
            }
        } ?: last[k]
    }

    /** Waited before a picture that couldn't be read is read again; after the last it counts as none. */
    private val AGAIN = longArrayOf(150, 600, 2_000)

    private fun take(k: String, id: String, state: MutableState<DayCover?>, c: DayCover?) {
        state.value = c ?: None
        if (c != null && kept[id] === state) last[k] = c
        trim()
    }

    private inline fun slot(id: String, load: (MutableState<DayCover?>) -> Unit): DayCover? {
        kept[id]?.let { return it.value }
        val state = mutableStateOf<DayCover?>(null)
        kept[id] = state
        load(state)
        return state.value
    }

    private suspend fun picture(ctx: Context, file: File, id: String, w: Int, h: Int): ImageBitmap? {
        val r = coil.request.ImageRequest.Builder(ctx).data(file).size(w, h).scale(coil.size.Scale.FILL).precision(coil.size.Precision.INEXACT).memoryCacheKey(id).build()
        return ((coil.Coil.imageLoader(ctx).execute(r).drawable) as? android.graphics.drawable.BitmapDrawable)?.bitmap?.asImageBitmap()
    }

    /** A game no longer in the library: the art kept of it, if it is still there. */
    private suspend fun gone(ctx: Context, k: String, w: Int, h: Int): DayCover? {
        val m = Store.get(k)
        val file = withContext(Dispatchers.IO) { listOfNotNull(m.box, m.hero, m.screenshot).map { File(it) }.firstOrNull { it.isFile } } ?: return null
        val image = picture(ctx, file, "cover:${file.path}:${w}x$h#" + Images.stampOf(file.path), w, h) ?: return null
        return DayCover(image, BiasAlignment(0f, 0f), whole = false, box = true)
    }

    /** The Journal is closed: the pictures go back to the shared cache, which drops them when it needs the room. */
    fun rest() { kept.clear(); last.clear() }
}

/** [c] filling the tile, rounded: cropped, never stretched; a picture too small for the tile whole on [ground]. */
private fun DrawScope.drawCover(c: DayCover, corner: CornerRadius, ground: Brush) {
    val iw = c.image.width.toFloat(); val ih = c.image.height.toFloat()
    val s = if (c.whole) minOf(size.width / iw, size.height / ih, CoverRule.SOFT) else max(size.width / iw, size.height / ih)
    val dx = (size.width - iw * s) / 2f * (1f + c.align.horizontalBias)
    val dy = (size.height - ih * s) / 2f * (1f + c.biasY(size.width, size.height))
    if (c.whole) drawRoundRect(ground, cornerRadius = corner)
    val shader = c.brush.createShader(size)
    shader.setLocalMatrix(android.graphics.Matrix().apply { setScale(s, s); postTranslate(dx, dy) })
    if (c.whole) drawRect(c.brush, Offset(dx, dy), Size(iw * s, ih * s)) else drawRoundRect(c.brush, cornerRadius = corner)
}

/** The dark plate words stand on over a cover, the same in every look so a number reads on any picture. */
private val Plate = Color(0xD90B0914)
private val PlateInk = Color(0xFFF7F4FF)

/** How much of its colour a day still to come keeps: grey on paper fades sooner than grey on black. */
private fun laterInk() = if (Themes.live.dark) 0.5f else 0.75f

/** Words on [groundOf]: light on a dark look's deep colour, the look's own on a light look's pale one. */
internal val groundInk: Color get() = if (Themes.live.dark) PlateInk else Palette.Text

private fun DrawScope.plate(text: TextLayoutResult, end: Boolean, bottom: Boolean, edge: Float) {
    val padX = edge * 1.1f; val padY = edge * 0.25f
    val h = text.size.height + padY * 2
    val w = max(text.size.width + padX * 2, h)
    val right = end != rtl
    val at = Offset(if (right) size.width - w - edge else edge, if (bottom) size.height - h - edge else edge)
    drawRoundRect(Plate, at, Size(w, h), CornerRadius(h * 0.32f))
    drawText(text, PlateInk, Offset(at.x + (w - text.size.width) / 2, at.y + padY))
}

/** The words the tiles share, measured once for a month's size: the numbers of the days and of the further games. */
internal class DayWords(private val measurer: androidx.compose.ui.text.TextMeasurer, private val number: TextStyle, private val more: TextStyle) {
    private val numbers = HashMap<String, TextLayoutResult>()
    fun number(n: Int): TextLayoutResult = numbers.getOrPut("$n") { measurer.measure("$n", number, maxLines = 1, softWrap = false) }
    fun more(n: Int): TextLayoutResult = numbers.getOrPut("+$n") { measurer.measure(Tx.s(R.string.journal_trail_more, n), more, maxLines = 1, softWrap = false) }
}

/**
 * One day as a tile. Played: the cover of its main game (or with [every], the day split evenly among its games), its
 * number and how many more games there were. Not played: a faint tile and a soft number; still to come: both fainter.
 */
@Composable
internal fun DayFace(date: LocalDate, px: IntSize, words: DayWords, modifier: Modifier = Modifier, numbered: Boolean = true, every: Boolean = JournalUi.everyGame) {
    val ctx = LocalContext.current
    val d = JournalData.days[date]
    val shown = when { d == null -> emptyList(); every -> d.games.take(MAX_SPLIT); else -> d.games.take(1) }
    val covers = shown.map { JournalCovers.of(ctx, it) }
    val more = (d?.games?.size ?: 0) - shown.size
    val noted = JournalUi.noteMarks && JournalData.notes[date] != null
    val today = date == JournalData.today
    val later = date > JournalData.today
    val faint = Palette.Card.copy(alpha = 0.55f)
    val muted = Palette.Muted
    val butter = Palette.Butter
    val ink = Palette.OnAccent
    val night = Palette.Night
    val corner = Themes.live.corner
    Box(
        modifier.size(with(LocalDensity.current) { px.width.toDp() }, with(LocalDensity.current) { px.height.toDp() }).drawWithContent {
            val r = CornerRadius(min(corner.dp.toPx() * 0.6f, size.minDimension * 0.2f))
            val edge = (size.minDimension * 0.055f).coerceIn(2.dp.toPx(), 5.dp.toPx())
            if (shown.isEmpty()) {
                drawRoundRect(faint, cornerRadius = r, alpha = if (later) 0.38f else 1f)
            } else if (shown.size == 1) {
                val c = covers[0]
                val ground = groundOf(shown[0], night)
                if (c == null) drawRoundRect(ground, cornerRadius = r)
                else if (c !== JournalCovers.None) drawCover(c, r, ground)
            }
            drawContent()
            if (today) drawRoundRect(butter, Offset(1.dp.toPx(), 1.dp.toPx()), Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), r, Stroke(1.75.dp.toPx()))
            if (numbered) {
                val n = words.number(date.dayOfMonth)
                if (d != null) plate(n, end = false, bottom = false, edge)
                else drawText(n, muted.copy(alpha = if (later) laterInk() else 0.85f), Offset(if (rtl) size.width - n.size.width - edge * 2.1f else edge * 2.1f, edge * 1.25f))
            }
            if (more > 0) plate(words.more(more), end = true, bottom = true, edge)
            if (noted) {
                val s = (size.minDimension * 0.26f).coerceIn(13.dp.toPx(), 20.dp.toPx())
                val x = if (rtl) edge else size.width - s - edge
                drawCircle(butter, s / 2, Offset(x + s / 2, edge + s / 2))
                inset(x + s * 0.2f, edge + s * 0.2f, size.width - x - s * 0.8f, size.height - edge - s * 0.8f) { drawGlyph(Glyph.Pencil, ink) }
            }
        },
    ) {
        if (shown.size == 1 && covers[0] === JournalCovers.None) PlainDay(shown[0], px, more > 0, Modifier.fillMaxSize().clip(RoundedCornerShape((corner * 0.6f).coerceAtMost(12f).dp)))
        else if (shown.size > 1) Split(shown, covers, Modifier.fillMaxSize().clip(RoundedCornerShape((corner * 0.6f).coerceAtMost(12f).dp)))
    }
}

/** A day whose game has no picture: its name on its system's colour, clear of the number and of the count; too narrow for a name, the system's drawing. */
@Composable
private fun PlainDay(k: String, px: IntSize, counted: Boolean, modifier: Modifier) {
    val high = with(LocalDensity.current) { px.height.toDp() }
    if (with(LocalDensity.current) { px.width.toDp() } < 64.dp) { Plain(k, modifier.testTag("journal-plain")); return }
    if (high < 52.dp) {
        // Low and wide: small words in what the number and the count leave, or the colour alone.
        val foot = if (counted) 18.dp else 2.dp
        val lines = ((high - 20.dp - foot) / 12.dp).toInt().coerceAtMost(2)
        Box(modifier.testTag("journal-plain").background(groundOf(k, Palette.Night)).padding(start = 2.dp, end = 2.dp, top = 20.dp, bottom = foot), contentAlignment = Alignment.Center) { if (lines > 0) PlainName(JournalData.title(k), true, lines) }
        return
    }
    val name = JournalData.title(k)
    val small = name.split(' ').maxOf { it.length } > 9
    Box(modifier.testTag("journal-plain").background(groundOf(k, Palette.Night)).padding(start = 5.dp, end = 5.dp, top = 22.dp, bottom = if (counted) 20.dp else 5.dp), contentAlignment = Alignment.Center) {
        PlainName(name, small, 2)
    }
}

@Composable
private fun PlainName(name: String, small: Boolean, lines: Int) =
    if (lines == 1) FitText(name, LocalTextStyle.current.forNames().copy(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.ExtraBold), Modifier.testTag("journal-plain-name"), color = groundInk, minScale = 0.75f)
    else Text(name, Modifier.testTag("journal-plain-name"), color = groundInk, fontSize = if (small) 10.sp else 12.sp, lineHeight = if (small) 12.sp else 14.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = lines, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())

/** Past four the pieces say nothing: the count says the rest. */
private const val MAX_SPLIT = 4

/** The day split evenly among its games, the one played longest first. */
@Composable
private fun Split(games: List<String>, covers: List<DayCover?>, modifier: Modifier) {
    val night = Palette.Night
    Row(modifier) {
        for ((i, k) in games.withIndex()) {
            val c = covers[i]
            Box(Modifier.weight(1f).drawWithContent {
                val ground = groundOf(k, night)
                if (c == null || c === JournalCovers.None) drawRect(ground) else drawCover(c, CornerRadius.Zero, ground)
                drawContent()
            }.fillMaxSize())
        }
    }
}

/** What a game without a picture stands on: its system's colour, near enough the look's ground for [groundInk]. */
private fun groundOf(k: String, night: Color): Brush = Brush.linearGradient(groundColors(k.substringBefore('/'), night))

internal fun groundColors(system: String, night: Color): List<Color> {
    val c = SystemColors.of(system).copy(alpha = 1f)
    return listOf(lerp(c, night.copy(alpha = 1f), if (Themes.live.dark) 0.45f else 0.62f), lerp(c, night.copy(alpha = 1f), if (Themes.live.dark) 0.78f else 0.84f))
}

/** A game with no picture: as everywhere, its system's drawing and its name; one that is gone, its name on its system's colour. */
@Composable
internal fun Plain(k: String, modifier: Modifier) {
    val g = JournalData.game(k)
    if (g != null) { PlainGameArt(g, modifier); return }
    Box(modifier.background(groundOf(k, Palette.Night)).padding(6.dp), contentAlignment = Alignment.Center) {
        Text(JournalData.title(k), color = groundInk, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
    }
}

/** A game's cover alone, filling [modifier]'s place: the calendar's own picture, so it is there with the line it is in. */
@Composable
internal fun CoverTile(k: String, modifier: Modifier, size: IntSize = JournalCovers.tile) {
    val c = JournalCovers.of(LocalContext.current, k, size)
    val night = Palette.Night
    val corner = Themes.live.corner
    Box(modifier.drawWithContent {
        val r = CornerRadius(min(corner.dp.toPx() * 0.6f, this.size.minDimension * 0.2f))
        val ground = groundOf(k, night)
        if (c == null || c === JournalCovers.None) drawRoundRect(ground, cornerRadius = r) else drawCover(c, r, ground)
        drawContent()
    }) { if (c === JournalCovers.None) Plain(k, Modifier.fillMaxSize().clip(RoundedCornerShape((corner * 0.6f).coerceAtMost(9f).dp))) }
}

private val YearMonth.index: Int get() = year * 12 + monthValue - 1
private fun monthAt(i: Int): YearMonth = YearMonth.of(Math.floorDiv(i, 12), Math.floorMod(i, 12) + 1)

/** Room round the tiles for the lifted one and its ring. */
private val LiftRoom = 8.dp

/**
 * The calendar: the weekdays, and under them the month the day in view is in, its five or six weeks sharing the height.
 * Another month slides in from its side; the days of the week stay.
 */
@Composable
internal fun JournalCalendar(modifier: Modifier = Modifier, gap: Dp = 7.dp) {
    BoxWithConstraints(modifier.testTag("journal-calendar")) {
        val density = LocalDensity.current
        val ctx = LocalContext.current
        val g = with(density) { gap.roundToPx() }
        val room = with(density) { LiftRoom.roundToPx() }
        val head = with(density) { 18.sp.toDp() + 2.dp }
        val gridH = constraints.maxHeight - with(density) { head.roundToPx() }
        val cellW = (constraints.maxWidth - room * 2 - g * 6) / 7
        if (cellW <= 0 || gridH <= room * 2) return@BoxWithConstraints
        val first = JournalData.first
        val lang = Lang.revision.intValue
        val wide = with(density) { cellW.toDp() } >= 60.dp
        // On a tall, narrow place the tiles stop at a cover's own shape and the month stands in the middle.
        val fit = remember(cellW, gridH, g, room) { { weeks: Int -> IntSize(cellW, ((gridH - room * 2 - g * (weeks - 1)) / weeks).coerceIn(1, cellW * 2)) } }
        // Decoded for the largest a day gets, a month of four weeks.
        SideEffect { JournalCovers.tile = fit(4) }
        val measurer = rememberTextMeasurer(cacheSize = 0)
        val base = LocalTextStyle.current
        val words = remember(measurer, base, wide, lang) {
            DayWords(measurer, base.copy(fontSize = if (wide) 13.sp else 11.sp, lineHeight = if (wide) 16.sp else 13.sp, fontWeight = FontWeight.Black), base.copy(fontSize = if (wide) 12.sp else 10.sp, lineHeight = if (wide) 15.sp else 12.sp, fontWeight = FontWeight.Black))
        }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = LiftRoom), horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (i in 0 until 7) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { FitText(
                        first.plus(i.toLong()).getDisplayName(if (wide) Named.SHORT_STANDALONE else Named.NARROW_STANDALONE, Lang.regional),
                        TextStyle(fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center).let { base.merge(it) },
                        color = Palette.Muted, minScale = 0.6f,
                    ) }
                }
            }
            Months(fit, g, room, words, Modifier.fillMaxWidth().weight(1f))
        }
        // The other games of these months too, for the day's lines, and the months a step further once the page is quiet.
        val month = remember { derivedStateOf { YearMonth.from(JournalUi.day) } }
        LaunchedEffect(month.value, JournalData.days, cellW, gridH) {
            delay(350)
            val near = (-2..2).map { month.value.plusMonths(it.toLong()) }.sortedBy { abs(it.index - month.value.index) }
            for (m in near) for (n in 1..m.lengthOfMonth()) JournalData.days[m.atDay(n)]?.games?.take(4)?.forEach { JournalCovers.of(ctx, it) }
            // And the colours their lines wear, so none changes colour in front of the player.
            CoverColors.warm(ctx, near.flatMap { m -> (1..m.lengthOfMonth()).flatMap { n -> JournalData.days[m.atDay(n)]?.games.orEmpty() } }.distinct().mapNotNull { JournalData.game(it) })
        }
    }
}

@Composable
private fun Months(fit: (Int) -> IntSize, gap: Int, room: Int, words: DayWords, modifier: Modifier) {
    val target by remember { derivedStateOf { YearMonth.from(JournalUi.day).index } }
    val at = remember { Animatable(target.toFloat()) }
    // The months made: the one in view and one on either side; the next ones are made once the slide is over.
    var middle by remember { mutableIntStateOf(target) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(target) {
        if (at.value != target.toFloat()) {
            // Held L1 or R1: never more than a month behind.
            if (abs(at.value - target) > 1f) at.snapTo(at.value.coerceIn(target - 1f, target + 1f))
            if (Motion.still) at.snapTo(target.toFloat()) else at.animateTo(target.toFloat(), Motion.timed(SLIDE_MS, easing = Motion.Prompt))
        }
        middle = target
    }
    val dir = if (isRtl) -1 else 1
    // From a month to the next: its seven days and the gap after them.
    val step = (fit(5).width + gap) * 7
    // The first month alone first, the ones beside it a moment later: the page opens on one month's work.
    var beside by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(260); beside = true }
    // The one or two months the slide is over right now. Pressed faster than it goes, it passes months that are neither
    // the one it goes to nor beside the one it left; they stay until they are out of view.
    val over by remember { derivedStateOf { floor(at.value).toInt() to ceil(at.value).toInt() } }
    Box(modifier) { Box(
        Modifier.fillMaxSize().clipToBounds().pointerInput(dir) {
            var pulled = 0f
            detectHorizontalDragGestures(
                onDragStart = { pulled = 0f },
                onDragCancel = { scope.launch { at.animateTo(target.toFloat(), Motion.timed(SLIDE_MS)) } },
                onDragEnd = {
                    val by = if (abs(pulled) < size.width * 0.14f) 0 else if (pulled * dir < 0) 1 else -1
                    val was = target
                    if (by != 0) JournalUi.goMonth(by)
                    if (YearMonth.from(JournalUi.day).index == was) scope.launch { at.animateTo(was.toFloat(), Motion.timed(SLIDE_MS)) }
                },
            ) { change, x ->
                change.consume()
                pulled += x
                scope.launch { at.snapTo((at.value - x * dir / size.width).coerceIn(target - 1f, target + 1f)) }
            }
        },
    ) {
        val made = (if (beside) listOf(middle - 1, middle, middle + 1) else listOf(middle)) + target + over.first + over.second
        for (i in made.distinct().sorted()) key(i) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                val off = i - at.value
                // Drawn also while it is out of view, so the first frame of a slide has nothing left to draw but its place.
                // The place between two months is as wide as a gap between two days.
                // At rest the ones beside it stand clear of the room round the tiles.
                translationX = off * dir * (step + if (abs(off) < 0.999f) 0 else room * 2)
            }) { MonthGrid(monthAt(i), fit, gap, room, words) }
        }
    }
        // One lifted day for them all: another month moves it there instead of making it anew.
        Box(Modifier.fillMaxSize().clipToBounds()) { InView(fit, gap, room, words) { month -> ((month.index - at.value) * step).roundToInt() } }
    }
}

private const val SLIDE_MS = 230

/** A month's days in their places. */
@Composable
private fun MonthGrid(month: YearMonth, fit: (Int) -> IntSize, gap: Int, room: Int, words: DayWords) {
    val first = JournalData.first
    val cells = remember(month, first) { JournalDays.month(month, first) }
    val lead = cells.indexOfFirst { it != null }
    val weeks = (cells.size + 6) / 7
    val px = fit(weeks)
    fun here() = YearMonth.from(JournalUi.day) == month
    // A month out of view is made a week at a time, so the frames around a slide stay short; one in view is whole.
    var made by remember(month) { mutableIntStateOf(if (Snapshot.withoutReadObservation { here() }) cells.size else 0) }
    LaunchedEffect(month) { while (made < cells.size) { withFrameNanos { }; made += 7 } }
    val whole by remember(month, cells) { derivedStateOf { made >= cells.size || here() } }
    Box(Modifier.fillMaxSize()) {
        Layout(
            {
                for ((i, date) in cells.withIndex()) if (date != null && (whole || i < made)) key(date) {
                    val press = remember { MutableInteractionSource() }
                    DayFace(
                        date, px, words,
                        Modifier.clickable(press, null, enabled = date <= JournalData.today && date >= JournalData.earliest) { JournalUi.tapDay(date) }
                            .semantics { contentDescription = listOf(JournalText.date(date), JournalText.day(JournalData.days[date])).joinToString(", ") }.testTag("journal-day"),
                    )
                }
            },
            Modifier.fillMaxSize(),
        ) { days, c ->
            val placed = days.map { it.measure(Constraints.fixed(px.width, px.height)) }
            layout(c.maxWidth, c.maxHeight) {
                for ((i, p) in placed.withIndex()) spot(lead + i, px, gap, room).let { p.placeRelative(it.x, it.y) }
            }
        }
    }
}

private fun spot(cell: Int, px: IntSize, gap: Int, room: Int) = IntOffset(room + cell % 7 * (px.width + gap), room + cell / 7 * (px.height + gap))

/** The day in view, lifted over its place in its month; [slid]: how far that month is from the middle. */
@Composable
private fun InView(fit: (Int) -> IntSize, gap: Int, room: Int, words: DayWords, slid: (YearMonth) -> Int) {
    val first = JournalData.first
    val day = JournalUi.day
    val month = YearMonth.from(day)
    val cells = remember(month, first) { JournalDays.month(month, first) }
    val lead = cells.indexOfFirst { it != null }
    val px = fit((cells.size + 6) / 7)
    val density = LocalDensity.current
    Lifted({ day }, { d -> spot(lead + d.dayOfMonth - 1, px, gap, room) + IntOffset(slid(month), 0) }, px, words, with(density) { max(px.width, px.height).toDp() }, with(density) { gap.toDp() })
}

/** The day in view: its tile again, a little larger over its place, with a ring. It is there in the frame of the press. */
@Composable
private fun Lifted(day: () -> LocalDate, at: (LocalDate) -> IntOffset, px: IntSize, words: DayWords, side: Dp, gap: Dp) {
    val d = day()
    val lift = remember { Animatable(1f) }
    LaunchedEffect(d) {
        if (Motion.still) lift.snapTo(1f) else { lift.snapTo(0.4f); lift.animateTo(1f, Motion.focus()) }
    }
    val ring = chosenInk
    val deep = Palette.NightDeep
    val inDay = JournalUi.inDay
    val corner = Themes.live.corner
    // Ring and all it stays inside the gap to the days beside it.
    val grow = (gap - 5.dp).coerceAtLeast(0.dp) * 2 / side.coerceAtLeast(1.dp)
    Box(
        Modifier.offset { at(d) }.drawWithContent { scale(1f + grow * lift.value) {
            val r = min(corner.dp.toPx() * 0.6f, size.minDimension * 0.2f)
            // The ground's own colour under it, so its edge is clear of the days beside it.
            val out = 3.5.dp.toPx()
            drawRoundRect(deep, Offset(-out, -out), Size(size.width + out * 2, size.height + out * 2), CornerRadius(r + out))
            this@drawWithContent.drawContent()
            val w = 2.5.dp.toPx()
            val o = 1.dp.toPx() + w / 2
            drawRoundRect(ring.copy(alpha = if (inDay) 0.5f else 1f), Offset(-o, -o), Size(size.width + o * 2, size.height + o * 2), CornerRadius(r + o), Stroke(w))
        } }.testTag("journal-day-on"),
    ) { DayFace(d, px, words) }
}

/** The week of the day in view, over the day's lines: a touch away without leaving them. */
@Composable
internal fun WeekStrip(modifier: Modifier = Modifier) {
    val first = JournalData.first
    val now = aFrameLater { JournalUi.day }
    val start = key(first) { aFrameLater(3) { JournalDays.weekStart(JournalUi.day, first) } }
    // The ring stays where it was until its new week is there, so the strip is never without one.
    val held = remember { arrayOf(now) }
    if (JournalDays.weekStart(now, first) == start) held[0] = now
    val day = held[0]
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val base = LocalTextStyle.current
    val lang = Lang.revision.intValue
    val words = remember(measurer, base, lang) { DayWords(measurer, base.copy(fontSize = 11.sp, fontWeight = FontWeight.Black), base.copy(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Black)) }
    BoxWithConstraints(modifier.testTag("journal-week")) {
        val density = LocalDensity.current
        val gap = with(density) { 8.dp.roundToPx() }
        val w = (constraints.maxWidth - gap * 6) / 7
        val label = with(density) { 16.sp.toPx() }.roundToInt()
        val px = IntSize(w, constraints.maxHeight - label - with(density) { 4.dp.roundToPx() })
        if (w <= 0 || px.height <= 0) return@BoxWithConstraints
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (i in 0 until 7) WeekDay(start, i, start.plusDays(i.toLong()) == day, px, words, base, Modifier.weight(1f)) }
    }
}

/** A day of the week strip. Moving inside the week draws its ring and its name anew, never its cover. */
@Composable
private fun WeekDay(start: LocalDate, i: Int, on: Boolean, px: IntSize, words: DayWords, base: TextStyle, modifier: Modifier) {
    val date = remember(start, i) { start.plusDays(i.toLong()) }
    val press = remember { MutableInteractionSource() }
    val ring = chosenInk
    val corner = Themes.live.corner
    Column(modifier.clickable(press, null, enabled = date <= JournalData.today) { JournalUi.goDay(date) }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.drawWithContent {
            drawContent()
            val r = min(corner.dp.toPx() * 0.6f, size.minDimension * 0.2f)
            if (on) drawRoundRect(ring, Offset(-2.dp.toPx(), -2.dp.toPx()), Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()), CornerRadius(r + 2.dp.toPx()), Stroke(2.dp.toPx()))
        }) { DayFace(date, px, words, numbered = false) }
        FitText(
            remember(date, Lang.revision.intValue) { listOf(date.dayOfWeek.getDisplayName(Named.SHORT_STANDALONE, Lang.regional), date.dayOfMonth.toString()).joinToString(" ") },
            base.copy(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center), Modifier.padding(top = 4.dp),
            color = if (on) Palette.Text else Palette.Muted.copy(alpha = if (date > JournalData.today) laterInk() else 1f), minScale = 0.6f,
        )
    }
}
