package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Backdrop
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ArtScreen
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.PlayLand
import io.github.zahakj.tandem.data.PlayMark
import io.github.zahakj.tandem.data.PlayMarkPlace
import io.github.zahakj.tandem.data.PlayMarks
import io.github.zahakj.tandem.data.PlayStory
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.TextStyle as MonthStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * One game's play, drawn: its picture fills the screen and the time played is the land under it, rising from the first
 * day to today. The days played are lights on the ridge; achievements and the player's own pictures stand where they came.
 * On two screens the figures, the achievements, the note and the pictures are on the other one; on one they follow below.
 */

/** The colours: the theme's own ground and words, and the game's colour where it reads on them. */
internal class PlayInks(val ground: Color, val text: Color, val quiet: Color, val mark: Color, val name: Color, val line: Color, val dark: Boolean)

@Composable
internal fun playInks(game: Game): PlayInks {
    val t = Themes.live
    val raw = CoverColors.of(LocalContext.current, game) ?: Palette.forName(game.platform.id)
    return remember(t, raw) {
        val ground = t.background.copy(alpha = 1f)
        val dark = Contrast.luminance(ground) < 0.25f
        val text = Contrast.readable(t.text, ground, t.text)
        val mark = Contrast.readable(raw, ground, text, Contrast.LARGE)
        PlayInks(ground, text, Contrast.readable(t.muted, ground, t.text), mark, Contrast.readable(if (dark) lerp(mark, Color.White, 0.4f) else mark, ground, text), lerp(ground, text, 0.12f), dark)
    }
}

/** Where the land lies on a screen: its start and its top as parts of the height, where it is solid, and how wide the pictures on it are. */
private class LandLie(val base: Float, val top: Float, val solid: Float, val picture: Dp, val way: WayLie, val flag: Float = 1f)

/** Where the peak of the way ahead lies: how far across and how far down. */
internal class WayLie(val across: Float, val peak: Float)

private val LieTop = LandLie(0.73f, 0.46f, 0.8f, 104.dp, WayLie(0.885f, 0.27f))
private val LieOne = LandLie(0.86f, 0.42f, 0.98f, 78.dp, WayLie(0.8f, 0.3f), 0.66f)
/** Land narrower than this would say nothing of its days, however little of the way is played. */
private const val LEAST_LAND = 0.16f

private const val STEPS = 160
private const val RISE_MS = 700
private val PoleT = 32.dp
private val PoleP = 24.dp
private val MarkR = 12.dp
private const val PIC = 16f / 9f

/** How far the opening is, 0..1: once for each time the page opens, and done at once with motion off. */
@Composable
private fun rememberRise(): () -> Float {
    val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
    val showing = PlayPageUi.showing
    val turn = PlayPageUi.opened
    val rise = remember(turn) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(turn, showing) {
        if (still) rise.snapTo(1f)
        else if (showing && rise.value < 1f) rise.animateTo(1f, tween(RISE_MS, if (rise.value == 0f) Motion.turnOutMs + 40 else 0, LinearEasing))
    }
    return remember(rise) { rise::value }
}

/** The land as heights over its base, 0..1, at [STEPS] + 1 places from the first day on. */
private fun heights(story: PlayStory, land: PlayLand): FloatArray = FloatArray(STEPS + 1) { i ->
    val w = i / STEPS.toFloat()
    // Nothing played yet: level land with a little life in it.
    if (story.seconds <= 0) 0.06f * sin(w * 7f)
    // Time without a day to it: land that says there was play, not when.
    else if (land.lights.isEmpty()) 0.3f + 0.05f * sin(w * 7f)
    else land.height(w)
}

private fun FloatArray.at(way: Float): Float {
    val p = way.coerceIn(0f, 1f) * STEPS
    val i = p.toInt().coerceAtMost(STEPS - 1)
    return this[i] + (this[i + 1] - this[i]) * (p - i)
}

/** How much of its height the land at [way] has reached when the opening is at [k]: from the first day on. */
private fun risen(way: Float, k: Float): Float { val e = (k * 1.9f - way * 0.9f).coerceIn(0f, 1f); return 1f - (1f - e) * (1f - e) * (1f - e) }

/** Where a place [way] along the land is while it comes up from [low] to [ridge], the opening at [k]. */
private fun upTo(ridge: Float, low: Float, way: Float, k: Float): Float = low - (low - ridge) * risen(way, k)

/** The land, its line and its lights. [base], [top] and [solid] are in px; [scale] is the size of the lights. */
private fun DrawScope.land(
    ys: FloatArray, story: PlayStory, land: PlayLand, inks: PlayInks, path: Path, k: Float, base: Float, top: Float, solid: Float,
    scale: Float, right: Boolean, fill: Brush, ridge: Brush = SolidColor(inks.mark), part: Float = 1f, down: Boolean = false,
) {
    val full = size.width
    val w = full * part
    fun x(way: Float) = if (right) full - way * w else way * w
    val low = base + size.height * 0.02f
    fun y(way: Float) = low - (low - (base - ys.at(way) * (base - top))) * risen(way, k)
    path.rewind()
    for (i in 0..STEPS) { val a = i / STEPS.toFloat(); if (i == 0) path.moveTo(x(0f), y(0f)) else path.lineTo(x(a), y(a)) }
    val line = Stroke(3.dp.toPx() * scale.coerceIn(0.7f, 1f), cap = StrokeCap.Butt, join = StrokeJoin.Round)
    val closed = Path().apply {
        addPath(path)
        if (part < 1f) {
            // Its own hillside, down to level ground: what is still ahead stays the picture's.
            val end = if (right) 0f else full
            val far = minOf(full * 0.17f, full - w).coerceAtLeast(1f) * if (right) -1 else 1
            val x0 = x(1f); val y0 = y(1f); val foot = maxOf(base, y0)
            if (!down) { cubicTo(x0 + far * 0.34f, y0 + (foot - y0) * 0.05f, x0 + far * 0.42f, foot, x0 + far, foot); lineTo(end, foot) }
            else for (i in 1..20) { val a = i / 20f; lineTo(x0 + (end - x0) * a, y0 + farSide(a, 0.05f, size.height)) }
            lineTo(end, size.height)
        } else lineTo(x(1f), size.height)
        lineTo(x(0f), size.height); close()
    }
    drawPath(closed, fill)
    // The line comes with the land: none lies on the ground ahead of it.
    if (k < 1f) { path.rewind(); for (i in 0..STEPS) { val a = i / STEPS.toFloat(); if (i == 0) path.moveTo(x(0f), y(0f)) else if (risen(a, k) > 0f) path.lineTo(x(a), y(a)) } }
    drawPath(path, ridge, style = line)
    val most = land.lights.maxOfOrNull { it.seconds }?.coerceAtLeast(1) ?: 1
    for (l in land.lights) {
        val a = land.at(l)
        val r = (if (land.lights.size == 1) 6f + minOf(6f, l.seconds / 5400f) else 2.2f + 3.4f * sqrt(l.seconds.toFloat() / most)) * scale * risen(a, k)
        val at = Offset(x(a), y(a))
        drawCircle(inks.mark, r.dp.toPx(), at)
        drawCircle(LampLight, r.dp.toPx() * 0.42f, at)
    }
}

private val TopShade = Brush.verticalGradient(0f to Color(0xB8080A12), 0.6f to Color(0x66080A12), 1f to Color(0x00080A12))
private val LampLight = Color(0xFFFFF8E6)

/** The far side of the peak, [a] of the way to the edge. */
private fun farSide(a: Float, deep: Float, high: Float) = deep * high * a * sqrt(a) * (0.9f + 0.1f * kotlin.math.cos(a * 6f))

/**
 * The way still ahead, from today at [from] to the [peak] and over it: dots with a dark edge, so the picture stays whole
 * behind them and they are seen on any. Rings are steps to come, without a name; a flag stands only where the end is known.
 */
private fun DrawScope.wayAhead(way: GameWay, inks: PlayInks, from: Offset, peak: Offset, right: Boolean, scale: Float, shown: Float, edge: Boolean, flag: Float = scale) {
    if (shown <= 0f) return
    val done = way.end == GameWay.End.Reached
    val end = Offset(if (right) -4f else size.width + 4f, 0f)
    val up = List(61) { i -> val a = i / 60f; val e = a.pow(1.25f) + sin(a * 10f) * 0.045f * (1 - a) * minOf(1f, a * 4f); Offset(from.x + (peak.x - from.x) * a, from.y + (peak.y - from.y) * e) }
    val path = Path().apply {
        moveTo(peak.x, peak.y)
        if (!done) { rewind(); up.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        for (i in 1..20) { val a = i / 20f; lineTo(peak.x + (end.x - peak.x) * a, peak.y + farSide(a, if (done) 0.05f else 0.13f, size.height)) }
    }
    if (done) drawPath(path, inks.mark, shown, Stroke(3.dp.toPx() * scale.coerceIn(0.7f, 1f), join = StrokeJoin.Round))
    else {
        val s = sqrt(scale)
        // Light dots on a dark line, or dark ones on a light line: one of the two stands out on any picture.
        val dot = if (inks.dark) lerp(inks.mark, LampLight, 0.75f) else inks.mark
        if (edge) {
            drawPath(path, inks.ground, 0.3f * shown, Stroke(13.dp.toPx() * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, inks.ground, 0.85f * shown, Stroke(8.dp.toPx() * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawPath(path, dot, shown, Stroke((if (edge) 4.2.dp else 3.4.dp).toPx() * s, cap = StrokeCap.Round, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(0.1f, 8.dp.toPx() * scale))))
        // As many rings as stand clear of each other; more would only be a chain.
        if (way.ahead > 0 && abs(peak.x - from.x) / (way.ahead + 1) >= 20.dp.toPx() * scale) for (i in 1..way.ahead) {
            val p = up[(i * 60f / (way.ahead + 1)).toInt()]
            drawCircle(inks.ground, 6.dp.toPx() * scale, p, shown); drawCircle(dot, 6.dp.toPx() * scale, p, shown, Stroke(2.2.dp.toPx() * scale))
        }
        drawCircle(inks.mark, 8.5.dp.toPx() * scale, from, shown); drawCircle(LampLight, 4.dp.toPx() * scale, from, shown)
    }
    if (way.end != GameWay.End.None) flag(inks, peak, right, flag, shown, done)
}

/** The flag on the peak: its outline while it waits, filled when it was reached. */
private fun DrawScope.flag(inks: PlayInks, at: Offset, right: Boolean, scale: Float, shown: Float, reached: Boolean) {
    val u = 1.dp.toPx() * scale
    val dir = if (right) -1f else 1f
    fun p(x: Float, y: Float) = Offset(at.x + x * u * dir, at.y + y * u)
    val pole = if (reached || inks.dark) Color.White else inks.mark
    drawLine(inks.ground, at, p(0f, -46f), 6 * u, StrokeCap.Round, alpha = 0.55f * shown)
    drawLine(pole, at, p(0f, -46f), 3 * u, StrokeCap.Round, alpha = shown)
    val cloth = Path().apply {
        fun to(x1: Float, y1: Float, x2: Float, y2: Float) { val a = p(x1, y1); val b = p(x2, y2); quadraticTo(a.x, a.y, b.x, b.y) }
        p(1.5f, -45f).let { moveTo(it.x, it.y) }
        to(11.5f, -50f, 19.5f, -45f); to(29.5f, -40f, 37.5f, -45f)
        p(37.5f, -24f).let { lineTo(it.x, it.y) }
        to(27.5f, -19f, 19.5f, -24f); to(9.5f, -29f, 1.5f, -24f); close()
    }
    drawPath(cloth, if (reached) inks.mark else inks.ground, if (reached) shown else 0.85f * shown)
    drawPath(cloth, pole, shown, Stroke(2.8f * u, join = StrokeJoin.Round))
}

/** The steps of the story done, larger lights where each came; those of one day are one. */
private fun DrawScope.stepLamps(days: List<Float>, part: Float, inks: PlayInks, scale: Float, right: Boolean, shown: Float, ridge: (Float) -> Float) {
    if (shown <= 0f) return
    var last = -1e9f
    for (way in days) {
        val x = way * size.width * part
        if (x - last < 15.dp.toPx() * scale) continue
        last = x
        val at = Offset(if (right) size.width - x else x, ridge(way))
        drawCircle(inks.mark, 6.5.dp.toPx() * scale, at, shown); drawCircle(LampLight, 3.6.dp.toPx() * scale, at, shown)
    }
}

/** How much of the width the land of what is played takes, and its top, with [way] to go. */
private fun wayPart(way: GameWay, lie: WayLie): Float = (lie.across * (way.part ?: 1f)).coerceAtLeast(LEAST_LAND)
private fun wayTop(way: GameWay, lie: WayLie, base: Float, high: Float): Float = base - (base - high * lie.peak) * (way.part ?: 1f).coerceAtLeast(0.2f) * if (way.end == GameWay.End.Reached) 1f else 0.86f

/** The days of [way]'s steps as places along the land. */
private fun stepDays(way: GameWay, story: PlayStory, land: PlayLand): List<Float> = way.steps.mapNotNull { ms ->
    val day = ChronoUnit.DAYS.between(story.first ?: return@mapNotNull null, io.github.zahakj.tandem.data.JournalDays.dayOf(ms, JournalData.zone))
    if (day < 0 || day > story.span) null else land.at(day.toFloat())
}

/** A star in a ring, on its pole from the ridge at [at]. */
private fun DrawScope.cupMark(inks: PlayInks, at: Offset) {
    drawLine(inks.mark, at, at.copy(y = at.y - PoleT.toPx()), 2.dp.toPx())
    val c = at.copy(y = at.y - PoleT.toPx() - MarkR.toPx() + 1.dp.toPx())
    drawCircle(inks.ground, MarkR.toPx() + 1.5.dp.toPx(), c)
    drawCircle(inks.mark, MarkR.toPx() - 1.dp.toPx(), c, style = Stroke(2.dp.toPx()))
    val star = Path()
    for (i in 0 until 10) {
        val a = Math.toRadians(-90.0 + 36.0 * i)
        val r = (if (i % 2 == 0) 6.6.dp else 3.dp).toPx()
        val x = c.x + r * kotlin.math.cos(a).toFloat()
        val y = c.y + r * kotlin.math.sin(a).toFloat()
        if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
    }
    star.close()
    drawPath(star, inks.mark)
}

/** The months or, over longer times, the years, as places along the way. */
internal fun landLabels(story: PlayStory): List<Pair<Float, String>> {
    val first = story.first ?: return emptyList()
    val until = story.until ?: return emptyList()
    if (story.span < 20) return emptyList()
    fun way(d: LocalDate) = ChronoUnit.DAYS.between(first, d) / story.span.toFloat()
    val years = generateSequence(first.withDayOfYear(1).plusYears(1)) { it.plusYears(1) }.takeWhile { it <= until }.toList()
    if (story.span > 400) { val step = (years.size + 5) / 6; return years.filterIndexed { i, _ -> i % step.coerceAtLeast(1) == 0 }.map { way(it) to Dates.main(it, DateKind.JournalYear) } }
    val months = generateSequence(first.withDayOfMonth(1).plusMonths(1)) { it.plusMonths(1) }.takeWhile { it <= until }.toList()
    val step = ((months.size + 3) / 4).coerceAtLeast(1)
    return months.filterIndexed { i, _ -> i % step == 0 }.map { way(it) to it.month.getDisplayName(MonthStyle.FULL_STANDALONE, Lang.regional).replaceFirstChar { c -> c.titlecase(Lang.locale) } }
}

/** What fills the screen over the land: the art without a name in it where there is a choice, else the cover, else only colour. */
private class PlayScene(val art: List<Backdrop>, val cover: java.io.File?)

@Composable
private fun rememberScene(game: Game): PlayScene {
    val all = rememberBackdrops(game, bottom = false, told = true)
    return remember(all, io.github.zahakj.tandem.inside.GamePictures.revision) {
        val wide = all.filter { it.kind != Backdrop.Kind.Box }
        // Key art, then a picture of the game being played; a title screen always has the name in it.
        val art = listOf(Backdrop.Kind.Key, Backdrop.Kind.Play, Backdrop.Kind.Title).firstNotNullOfOrNull { k -> wide.filter { it.kind == k }.ifEmpty { null } }.orEmpty()
        PlayScene(art, if (art.isEmpty()) all.firstOrNull { it.kind == Backdrop.Kind.Box }?.file ?: Libraries.of(game)?.box(game) else null)
    }
}

/** The picture over the land, the land and what stands on it. [labelsFree] says where a label may stand. */
@Composable
private fun Climb(d: PlayPageData, inks: PlayInks, lie: LandLie, rise: () -> Float, modifier: Modifier = Modifier, labelsFree: (left: Float, right: Float, bottom: Float) -> Boolean = { _, _, _ -> true }) {
    val scene = rememberScene(d.game)
    val story = d.story
    val ys = remember(d.land) { heights(story, d.land) }
    val right = isRtl
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val small = LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
    val labels = remember(story, Lang.revision.intValue, Dates.choice) { landLabels(story) }
    BoxWithConstraints(modifier.clipToBounds(), contentAlignment = AbsoluteAlignment.TopLeft) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        // The sky: under the picture until it is in, and all there is without one.
        val sky = remember(inks) {
            if (inks.dark) listOf(lerp(inks.ground, inks.mark, 0.24f), lerp(inks.ground, inks.mark, 0.58f)) else listOf(lerp(inks.ground, inks.mark, 0.36f), lerp(inks.ground, inks.mark, 0.06f))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(sky)))
        var stands: ClosedFloatingPointRange<Float>? = null
        if (scene.art.isNotEmpty()) {
            PlayArt(scene.art, w.toInt(), h.toInt(), lie.base + 0.02f)
            // The soft shade every page over art has at its top: the clock is read on pale places too.
            Box(Modifier.fillMaxWidth().height(if (lie === LieOne) 60.dp else 76.dp).background(TopShade))
        }
        else if (scene.cover != null) {
            val aspect = (rememberImageAspect(scene.cover) ?: 0.72f).coerceIn(0.4f, 2f)
            val ch = h * 0.62f
            val cw = minOf(ch * aspect, w * 0.4f)
            val tall = cw / aspect
            val mid = w * 0.3f
            stands = (mid - cw / 2)..(mid + cw / 2)
            val left = if (right) w - mid - cw / 2 else mid - cw / 2
            with(density) {
                AsyncImage(
                    rememberSizedRequest(scene.cover, maxOf(cw, tall).toInt().coerceAtLeast(64)), null,
                    Modifier.absoluteOffset(left.toDp(), (h * (lie.base + 0.01f) - tall).toDp()).size(cw.toDp(), tall.toDp())
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        val base = h * lie.base
        val far = d.far
        // On a small single screen whatever stands on the land stands over a face: the achievements are right under it there,
        // and the pictures one press down.
        val roomless = lie === LieOne && maxWidth < 800.dp
        val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
        // Moving the mark, or a step more: the land goes along instead of jumping there.
        val part = if (far == null) 1f else animateFloatAsState(wayPart(far, lie.way), if (still) tween(0) else tween(160), label = "way-part").value
        val top = if (far == null) h * lie.top else animateFloatAsState(wayTop(far, lie.way, base, h), if (still) tween(0) else tween(160), label = "way-top").value
        // The land's own width; places along it are parts of this.
        val ww = w * part
        fun ridge(way: Float) = base - ys.at(way) * (base - top)
        val steps = remember(far, d.land) { far?.let { stepDays(it, story, d.land) }.orEmpty() }
        val marks = remember(d, ww, top, h, stands, roomless) {
            with(density) {
                val snap = 16.dp.toPx()
                fun half(m: PlayMark) = if (m.picture) lie.picture.toPx() / 2 + 2.dp.toPx() else MarkR.toPx() + 2.dp.toPx()
                fun x(m: PlayMark): Float {
                    val near = d.land.lights.minByOrNull { abs(it.day - m.day) }
                    val own = d.land.at(m.day) * ww
                    return near?.let { d.land.at(it) * ww }?.takeIf { abs(it - own) < snap } ?: own
                }
                PlayMarks.choose(d.marks, ww, 30.dp.toPx(), 18.dp.toPx(), ::half, ::x, if (roomless) 0 else if (far == null) PlayMarks.PICTURES else 1, if (roomless) 0 else if (far == null) PlayMarks.TROPHIES else 1) { m, at ->
                    val up = ridge(at / ww) - (if (m.picture) PoleP + lie.picture / PIC else PoleT + MarkR * 2).toPx()
                    val clear = stands?.let { at + half(m) + 12.dp.toPx() < it.start || at - half(m) - 12.dp.toPx() > it.endInclusive } ?: true
                    // Not into the clock's corner, nor over the top.
                    clear && (far == null || at + half(m) + 26.dp.toPx() < ww) && up > 6.dp.toPx() && (up > 46.dp.toPx() || at + half(m) < w - 96.dp.toPx())
                }
            }
        }
        val path = remember { Path() }
        val fill = remember(inks, h, lie) { Brush.verticalGradient(0f to inks.ground.copy(alpha = 0.93f), 1f to inks.ground, startY = top, endY = h * lie.solid) }
        val said = remember(labels, small) { labels.map { (way, t) -> way to measurer.measure(t, small, maxLines = 1, softWrap = false) } }
        Canvas(Modifier.fillMaxSize().testTag("play-land")) {
            val k = rise()
            land(ys, story, d.land, inks, path, k, base, top, h * lie.solid, 1f, right, fill, part = part, down = far?.end == GameWay.End.Reached)
            val shown = ((k - 0.62f) * 5f).coerceIn(0f, 1f)
            // What stands on the land comes up with it.
            fun now(way: Float) = upTo(ridge(way), base + h * 0.02f, way, k)
            if (far != null) {
                val from = Offset(if (right) w - ww else ww, now(1f))
                val peak = if (far.end == GameWay.End.Reached) from else Offset((w * lie.way.across).let { if (right) w - it else it }, h * lie.way.peak)
                wayAhead(far, inks, from, peak, right, 1f, ((k - 0.6f) * 2.5f).coerceIn(0f, 1f), edge = true, flag = lie.flag)
                stepLamps(steps, part, inks, 1f, right, shown, ::now)
            }
            if (shown > 0f) {
                // On the last part of the opening, together: nothing pops in after it.
                var last = -1e9f
                for ((way, t) in said) {
                    val half = t.size.width / 2f
                    val x = (way * ww).let { if (it + half > ww - 18.dp.toPx() || it - half < 18.dp.toPx()) return@let null else it } ?: continue
                    val y = ridge(way) + 16.dp.toPx()
                    val l = (if (right) w - x else x) - half
                    if (x - half < last + 34.dp.toPx() || !labelsFree(x - half, x + half, y + t.size.height)) continue
                    // Steep land under a label: it goes down as far as its own ends need.
                    val clear = maxOf(y, ridge((x - half) / ww) + 12.dp.toPx(), ridge((x + half) / ww) + 12.dp.toPx())
                    last = x + half
                    drawText(t, inks.quiet, Offset(l, clear), alpha = shown)
                }
            }
            for (m in marks) {
                val on = shown
                if (on <= 0f) break
                val at = Offset(if (right) w - m.x else m.x, now(m.x / ww))
                if (m.mark.picture) drawLine(Color.White.copy(alpha = on), at, at.copy(y = at.y - PoleP.toPx()), 2.5.dp.toPx())
                else if (on >= 1f) cupMark(inks, at) else drawContext.canvas.run { saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), androidx.compose.ui.graphics.Paint().apply { alpha = on }); cupMark(inks, at); restore() }
            }
        }
        for (m in marks) if (m.mark.picture) MarkPicture(d, m, lie.picture, w, right, ridge(m.x / ww), rise) { k -> upTo(ridge(m.x / ww), base + h * 0.02f, m.x / ww, k) - ridge(m.x / ww) }
    }
}

@Composable
private fun MarkPicture(d: PlayPageData, m: PlayMarkPlace, wide: Dp, w: Float, right: Boolean, ridge: Float, rise: () -> Float, below: (Float) -> Float) {
    val shot = d.picture(m.mark.id) ?: return
    with(LocalDensity.current) {
        val x = (if (right) w - m.x else m.x).toDp() - wide / 2
        AsyncImage(
            rememberSizedRequest(shot.file, wide.roundToPx() * 2), null,
            Modifier.absoluteOffset(x, ridge.toDp() - PoleP - wide / PIC).size(wide, wide / PIC).testTag("play-mark").graphicsLayer { val k = rise(); alpha = ((k - 0.62f) * 5f).coerceIn(0f, 1f); translationY = below(k) }
                .background(Color.White, RoundedCornerShape(8.dp)).padding(2.5.dp).clip(RoundedCornerShape(6.dp)),
            contentScale = ContentScale.Crop,
        )
    }
}

/**
 * The game's picture, sharp and still. It lies a tenth higher than it would, so faces come up into the free part: what
 * it loses below is under the land. Placed by the player it stays where it was put.
 */
@Composable
private fun PlayArt(art: List<Backdrop>, w: Int, h: Int, seen: Float) {
    val choice = rememberArtChoice(art, w, h) ?: return
    val frame = rememberArtFrame(choice.file, ArtScreen.Top)
    if (frame != null) AsyncImage(
        rememberFramedRequest(choice.file, w, h, frame), null, Modifier.fillMaxSize().then(rememberArtReport(choice.file, remember(frame) { FrameAlign(frame) })),
        alignment = remember(frame) { FrameAlign(frame) }, contentScale = remember(frame) { FrameScale(frame) },
    ) else if (choice.width * h < choice.height * w * 0.97f) {
        // Taller than the place: cut to the part over the land, and never from the heads down.
        val part = rememberArtChoice(art, w, (h * seen).toInt()) ?: return
        val at = (part.align as? BiasAlignment)?.let { BiasAlignment(it.horizontalBias, it.verticalBias.coerceAtMost(-0.3f)) } ?: part.align
        AsyncImage(rememberSizedRequest(part.file, maxOf(w, h)), null, Modifier.fillMaxWidth().fillMaxHeight(seen).then(rememberArtReport(part.file, at)), alignment = at, contentScale = ContentScale.Crop)
    } else AsyncImage(
        rememberSizedRequest(choice.file, maxOf(w, h)), null, Modifier.fillMaxSize().graphicsLayer { translationY = -size.height * 0.1f }.then(rememberArtReport(choice.file, choice.align)),
        alignment = choice.align, contentScale = ContentScale.Crop,
    )
}

/** The logo where it can be seen on the ground, else the name in the game's colour. */
@Composable
private fun PlayName(game: Game, inks: PlayInks, most: Dp, tall: Dp, modifier: Modifier = Modifier) {
    val logo = remember(game.key, Store.meta, io.github.zahakj.tandem.inside.GamePictures.revision) { Libraries.of(game)?.logo(game) }
    val aspect = rememberLogoAspect(logo)
    val stamp = logo?.let { Images.stampOf(it.path) } ?: 0
    var light by remember(logo, stamp) { mutableStateOf<Float?>(null) }
    LaunchedEffect(logo, stamp) { if (logo != null) light = withContext(Dispatchers.IO) { logoLight(logo) ?: 0.5f } }
    val seen = light
    if (logo != null && (aspect == null || seen == null)) { Spacer(modifier.height(tall * 0.7f)); return }
    if (logo != null && aspect != null && seen != null && (if (inks.dark) seen > 0.22f else seen < 0.62f)) {
        val s = logoSize(aspect, most, tall)
        AsyncImage(rememberSizedRequest(logo, with(LocalDensity.current) { (s.width.roundToPx() * 1.25f).toInt().coerceIn(256, 1400) }), game.title, modifier.size(s), contentScale = ContentScale.Fit)
    } else ShrinkText(
        game.title, LocalTextStyle.current.forNames().copy(fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black), modifier.widthIn(max = most), maxLines = 2, minScale = 0.55f, color = inks.name,
    )
}

@Composable
private fun PlayClock(d: PlayPageData, inks: PlayInks, modifier: Modifier) {
    val now by rememberMinute()
    val art = rememberScene(d.game).art.isNotEmpty()
    val style = LocalTextStyle.current.copy(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
    // Over the sky alone it is written in the page's own words' colour.
    ArtWords(modifier, on = art) { Text(Tx.time(now), color = if (art) Color.White else inks.text, style = if (art) style.artText() else style, maxLines = 1) }
}

private fun big(size: Int) = TextStyle(fontSize = size.sp, lineHeight = (size * 1.1f).sp, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum")

@Composable
private fun Quiet(text: String, inks: PlayInks, size: Int = 14, modifier: Modifier = Modifier) = FitText(text, LocalTextStyle.current.copy(fontSize = size.sp, lineHeight = (size + 5).sp, fontWeight = FontWeight.SemiBold), modifier, inks.quiet)

@Composable
private fun headline(d: PlayPageData): String = if (d.story.seconds > 0) PlayPageText.time(d.story.seconds) else Tx.s(R.string.home_spotlight_not_played)

/** The number of a share in its sentence, wherever the language puts it. */
private val ShareNumber = Regex("""\p{Nd}+[\s\u00A0\u202F]*[%٪]""")

/** "64% of the story" with the number large, as wide as [most] at the most. */
@Composable
private fun ShareText(text: String, inks: PlayInks, size: Int, most: Dp, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val base = LocalTextStyle.current
    val room = with(LocalDensity.current) { most.toPx() }
    val density = LocalDensity.current
    val (shown, style) = remember(text, size, room, base, density) {
        fun at(k: Float): Pair<androidx.compose.ui.text.AnnotatedString, TextStyle> {
            val style = base.merge(big(size)).copy(fontSize = (size * k).sp, lineHeight = (size * 1.1f * k).sp)
            val rest = androidx.compose.ui.text.SpanStyle(fontSize = (size * k * 0.42f).coerceAtLeast(12f).sp, fontWeight = FontWeight.Bold)
            val number = ShareNumber.find(text)?.range
            return androidx.compose.ui.text.buildAnnotatedString {
                append(text)
                if (number != null) { if (number.first > 0) addStyle(rest, 0, number.first); if (number.last + 1 < text.length) addStyle(rest, number.last + 1, text.length) }
            } to style
        }
        val whole = at(1f)
        val wide = measurer.measure(whole.first, whole.second, maxLines = 1, softWrap = false).size.width
        if (wide <= room) whole else at((room / wide).coerceAtLeast(0.6f))
    }
    Text(shown, modifier, color = inks.text, style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
}

/** What stands large: the share of the story where it is known, else the time played. */
@Composable
private fun Headline(d: PlayPageData, inks: PlayInks, share: Int, time: Int, most: Dp) {
    val way = d.way?.takeIf { it.share }
    if (way != null) ShareText(way.lead, inks, share, most, Modifier.testTag("play-time"))
    else FitText(headline(d), LocalTextStyle.current.merge(big(time)), Modifier.widthIn(max = most).testTag("play-time"), inks.text, minScale = 0.5f)
}

/** How far along: what is known best, and one quieter line. With the share large over them, the time and that line. */
@Composable
private fun WayWords(d: PlayPageData, way: GameWay, inks: PlayInks, size: Int, small: Int, modifier: Modifier) = Column(modifier.testTag("play-way"), horizontalAlignment = Alignment.End) {
    if (way.share) Quiet(Tx.s(R.string.howfar_played, PlayPageText.time(d.story.seconds)), inks, small)
    else FitText(way.lead, LocalTextStyle.current.copy(fontSize = size.sp, lineHeight = (size + 5).sp, fontWeight = FontWeight.Bold), color = inks.text)
    way.quiet?.let { Quiet(it, inks, small) }
}

/** The big screen, or the only one. */
@Composable
internal fun PlayPage() {
    val d = PlayPageUi.data ?: return
    val inks = playInks(d.game)
    val rise = rememberRise()
    Box(Modifier.fillMaxSize().background(inks.ground).pointerInput(Unit) { detectTapGestures { } }.testTag("playpage")) {
        if (ScreenRoles.alone) OneScreen(d, inks, rise) else TopScreen(d, inks, rise)
        ToolMenuCard(PlayPageUi.MENU, page = true)
    }
}

@Composable
private fun TopScreen(d: PlayPageData, inks: PlayInks, rise: () -> Float) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val high = constraints.maxHeight
        val wide = maxWidth
        val tall = maxHeight
        val edge = with(LocalDensity.current) { 22.dp.toPx() }
        var name by remember(d.game.key) { mutableStateOf(IntSize.Zero) }
        Climb(d, inks, LieTop, rise, Modifier.fillMaxSize()) { left, _, bottom -> left > edge + name.width + edge * 0.7f || bottom < high - edge - name.height - edge * 0.3f }
        PlayClock(d, inks, Modifier.align(Alignment.TopEnd).padding(horizontal = 22.dp, vertical = 16.dp))
        val time = headline(d)
        val under = PlayPageText.under(d.story, d.today)
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 20.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f, fill = false).onSizeChanged { name = it }, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                PlayName(d.game, inks, wide * 0.46f, tall * 0.15f)
                if (under != null) Quiet(under, inks, 15, Modifier.testTag("play-under"))
            }
            Spacer(Modifier.width(24.dp))
            Column(horizontalAlignment = Alignment.End) {
                Headline(d, inks, timeOverWay(""), if (d.story.seconds <= 0) 36 else if (d.way != null) timeOverWay(time) else 58, wide * 0.48f)
                d.way?.let { WayWords(d, it, inks, 17, 15, Modifier.widthIn(max = wide * 0.48f)) }
            }
        }
    }
}

/** The time's size with the way's words under it: Japanese and Chinese letters stand taller, and larger text takes the room it has, so it stays clear of the picture. */
@Composable
private fun timeOverWay(time: String): Int = ((if (time.any { Character.isIdeographic(it.code) }) 40 else 48) / LocalDensity.current.fontScale.coerceAtLeast(1f).let { it * it }).toInt()

@Composable
private fun largeLetters() = LocalDensity.current.fontScale > 1.12f

/** The one ring round what is chosen, reaching a little out of it. */
private fun Modifier.chosenRing(on: Boolean, inks: PlayInks, out: Dp = 12.dp, up: Dp = 10.dp, corner: Dp = Radius.M): Modifier = if (!on) this else drawBehind {
    val x = out.toPx(); val y = up.toPx(); val s = 2.5.dp.toPx()
    drawRoundRect(inks.mark, Offset(-x + s / 2, -y + s / 2), Size(size.width + 2 * x - s, size.height + 2 * y - s), CornerRadius(corner.toPx()), style = Stroke(s))
}

private fun Modifier.row(r: PlayPageUi.Row, inks: PlayInks, up: Dp = 10.dp): Modifier =
    pointerInput(r) { detectTapGestures { PlayPageUi.tap(r) } }.chosenRing(PlayPageUi.row == r, inks, up = up).testTag("play-row-${r.name}")

/** The other screen. */
@Composable
fun PlayPageDeck(modifier: Modifier = Modifier) {
    val d = PlayPageUi.data ?: return
    val inks = playInks(d.game)
    val few = d.story.days.size <= 1
    val bare = d.shelf == null && d.pictures.isEmpty()
    // Large letters take their room from the pictures and the edges, so a ring never reaches the next row's words.
    val large = largeLetters()
    val times = !large && d.game.said.timeToBeat?.any == true
    val tight = large || times || d.seen != null
    Box(modifier.background(inks.ground).pointerInput(Unit) { detectTapGestures { } }.testTag("playpage-deck")) {
        Column(Modifier.fillMaxSize().padding(start = 30.dp, end = 30.dp, top = if (tight) 20.dp else 28.dp, bottom = 12.dp)) {
            Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.SpaceBetween) {
                if (few) First(d, inks) else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                    Weeks(d, inks, if (bare) 20.dp else 14.dp, if (bare) 5.dp else 3.5.dp)
                    Facts(d, inks, Modifier.weight(1f), if (bare) 1 else 2)
                }
                if (!large) Times(d, inks)
                if (d.shelf != null) { if (few) LargeFeats(d, inks) else FeatRow(d, inks) }
                NoteAndSeen(d, inks, if (few) 20 else 17, 2)
                if (d.pictures.isNotEmpty()) Pictures(d, inks, if (large) (if (d.seen != null) 48.dp else 62.dp) else if (few) 104.dp else if (d.seen != null) 58.dp else if (times) 64.dp else 86.dp)
            }
            Spacer(Modifier.height(if (tight) 12.dp else 20.dp))
            Hints(Modifier.align(Alignment.CenterHorizontally))
        }
        ToolMenuCard(PlayPageUi.MENU, page = false)
    }
}

@Composable
private fun Hints(modifier: Modifier) = KeyHintBar(modifier.underGameMenu()) {
    if (PlayPageUi.placing != null) {
        ButtonHint("◀▶", Tx.s(R.string.common_choose), Palette.Mint, tappable = false)
        ButtonHint("A", Tx.s(R.string.grid_edit_done), Palette.Mint, onClick = { PlayPageUi.act() })
        ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { PlayPageUi.back() })
    } else if (!toolMenuHints(PlayPageUi.MENU)) {
        if (PlayPageUi.row != PlayPageUi.Row.Top) ButtonHint("A", Tx.s(R.string.journal_hint_open), Palette.Mint, onClick = { PlayPageUi.act() })
        ButtonHint("Y", Tx.s(R.string.screens_hint_options), Palette.Butter, onClick = { PlayPageUi.menu() }, glyph = Glyph.Menu)
        ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { PlayPageUi.back() })
    }
}

/** Played once, or never: when it was, large, with the whole date. */
@Composable
private fun First(d: PlayPageData, inks: PlayInks) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (d.lastAt > 0) {
            FitText(PlayPageText.ago(io.github.zahakj.tandem.data.JournalDays.dayOf(d.lastAt, JournalData.zone), d.today), LocalTextStyle.current.merge(big(44)), color = inks.text, minScale = 0.5f)
            Quiet(PlayPageText.moment(d.lastAt, d.today), inks, 16)
        } else ShrinkText(Tx.s(R.string.playstory_none), LocalTextStyle.current.merge(big(28)), color = inks.text)
    }
}

/** The last twelve weeks played, a column each; the more of a day, the fuller its square. */
@Composable
private fun Weeks(d: PlayPageData, inks: PlayInks, cell: Dp, gap: Dp) {
    val weeks = remember(d) {
        // Left long ago: the weeks it was played in, not twelve empty ones.
        val last = d.story.last
        val until = if (last != null && ChronoUnit.DAYS.between(last, d.today) > 77) last else d.today
        d.story.weeks(until, JournalData.first)
    }
    val most = remember(weeks) { weeks.maxOf { w -> w.maxOf { it ?: 0L } }.coerceAtLeast(1) }
    val right = isRtl
    Canvas(Modifier.size((cell + gap) * weeks.size - gap, (cell + gap) * 7 - gap).testTag("play-weeks")) {
        val c = cell.toPx(); val step = c + gap.toPx()
        weeks.forEachIndexed { i, w -> w.forEachIndexed { j, s ->
            if (s == null) return@forEachIndexed
            val x = if (right) size.width - c - i * step else i * step
            drawRoundRect(if (s == 0L) inks.line else lerp(inks.line, inks.mark, 0.45f + 0.55f * sqrt(s.toFloat() / most)), Offset(x, j * step), Size(c, c), CornerRadius(4.dp.toPx()))
        } }
    }
}

@Composable
private fun Fact(f: Pair<String, String>, inks: PlayInks, modifier: Modifier, size: Int = 22) = Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    // A long word is made smaller, not its line: the words under the figures stay level.
    Box(Modifier.heightIn(min = with(LocalDensity.current) { (size * 1.1f).sp.toDp() }), contentAlignment = Alignment.BottomStart) {
        FitText(f.first, LocalTextStyle.current.merge(big(size)), color = inks.text, minScale = 0.6f)
    }
    Quiet(f.second, inks, 13)
}

/** The figures, [across] to a line. */
@Composable
private fun Facts(d: PlayPageData, inks: PlayInks, modifier: Modifier, across: Int) = Column(modifier.testTag("play-facts"), verticalArrangement = Arrangement.spacedBy(if (largeLetters()) 10.dp else 16.dp)) {
    for (two in PlayPageText.facts(d).chunked(across)) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        two.forEach { Fact(it, inks, Modifier.weight(1f)) }
        if (two.size < across) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun FeatRow(d: PlayPageData, inks: PlayInks) {
    val s = d.shelf ?: return
    Column(Modifier.fillMaxWidth().row(PlayPageUi.Row.Achievements, inks), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Strong(Tx.s(R.string.playstory_achievements), inks, 15, Modifier.weight(1f))
            Quiet(FeatText.count(s), inks, 15)
        }
        val part = s.earned / s.total.coerceAtLeast(1).toFloat()
        Canvas(Modifier.fillMaxWidth().height(6.dp)) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(inks.line, cornerRadius = r)
            if (part > 0f) { val w = maxOf(size.height, size.width * part); drawRoundRect(inks.mark, Offset(if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) size.width - w else 0f, 0f), Size(w, size.height), r) }
        }
        val next = d.next
        if (next != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Quiet(Tx.s(R.string.playstory_closest), inks, 14)
            Strong(PlayPageText.next(next), inks, 14, Modifier.weight(1f, fill = false))
        } else if (s.done) Quiet(Tx.s(R.string.playstory_all_earned), inks, 14)
    }
}

/** With little else to say the achievements have the room: the nearest one with its own picture. */
@Composable
private fun LargeFeats(d: PlayPageData, inks: PlayInks) {
    val s = d.shelf ?: return
    val f = d.next ?: s.feats.getOrNull(s.earned - 1)
    Row(Modifier.fillMaxWidth().row(PlayPageUi.Row.Achievements, inks, up = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        if (f != null) FeatBadge(f.badge, f.earned, 64.dp, secret = FeatText.secret(f), mark = inks.quiet)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Quiet(if (s.done) Tx.s(R.string.playstory_all_earned) else if (s.earned == 0) Tx.p(R.plurals.playstory_to_earn, s.left) else if (d.next == null) FeatText.count(s) else listOf(FeatText.count(s), Tx.s(R.string.playstory_closest)).joinParts(), inks, 14)
            Strong(if (f != null && (d.next != null || s.done)) PlayPageText.next(f) else Tx.s(R.string.playstory_achievements), inks, 21, lines = 2)
        }
    }
}

@Composable
private fun Strong(text: String, inks: PlayInks, size: Int, modifier: Modifier = Modifier, lines: Int = 1) =
    Text(text, modifier, color = inks.text, fontSize = size.sp, lineHeight = (size * 1.3f).sp, fontWeight = FontWeight.Bold, maxLines = lines, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())

@Composable
private fun Note(d: PlayPageData, inks: PlayInks, size: Int, lines: Int, modifier: Modifier = Modifier) {
    val n = d.note
    Column(modifier.fillMaxWidth().row(PlayPageUi.Row.Note, inks), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (n == null) {
            Strong(Tx.s(R.string.playstory_note_first), inks, size)
            Quiet(Tx.s(R.string.playstory_note_first_sub), inks, 14)
        } else {
            Quiet(if (n.at > 0) Tx.s(R.string.playstory_note, PlayPageText.date(io.github.zahakj.tandem.data.JournalDays.dayOf(n.at, JournalData.zone), d.today)) else Tx.s(R.string.apps_journal_note), inks, 13)
            Strong(n.text, inks, 16, lines = lines)
        }
    }
}

/** The note, and beside it where RetroAchievements last saw the player in this game. */
@Composable
private fun NoteAndSeen(d: PlayPageData, inks: PlayInks, size: Int, lines: Int) {
    val seen = d.seen
    if (seen == null) Note(d, inks, size, lines)
    else Row(horizontalArrangement = Arrangement.spacedBy(30.dp)) {
        Note(d, inks, size, lines, Modifier.weight(1f))
        Seen(d, seen, inks, lines, Modifier.weight(1.45f))
    }
}

@Composable
private fun Seen(d: PlayPageData, seen: io.github.zahakj.tandem.RaSeen.Line, inks: PlayInks, lines: Int, modifier: Modifier = Modifier) = Column(modifier.testTag("play-seen"), verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Quiet(if (seen.at > 0) Tx.s(R.string.howfar_seen, PlayPageText.date(io.github.zahakj.tandem.data.JournalDays.dayOf(seen.at, JournalData.zone), d.today)) else Tx.s(R.string.howfar_seen_some_time), inks, 13)
    Strong(seen.text, inks, 16, lines = lines)
}

/** How long the game usually is, for the story and for more of it: one quiet line, where that is known. */
@Composable
private fun Times(d: PlayPageData, inks: PlayInks) {
    val t = d.game.said.timeToBeat ?: return
    val all = listOf(R.string.howfar_main to t.main, R.string.howfar_extra to t.extra, R.string.howfar_everything to t.complete).filter { it.second > 0 }
    if (all.isEmpty()) return
    Row(Modifier.fillMaxWidth().testTag("play-times"), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        for ((name, s) in all) Row(Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Quiet(Tx.s(name), inks, 14, Modifier.weight(1f, fill = false)); Text(io.github.zahakj.tandem.data.TimeToBeat.hours(s), color = inks.text, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** The player's own pictures, the newest first, on past the end. */
@Composable
private fun Pictures(d: PlayPageData, inks: PlayInks, tall: Dp) {
    val on = PlayPageUi.row == PlayPageUi.Row.Pictures
    val wide = tall * 16 / 9
    val step = wide + 12.dp
    BoxWithConstraints(Modifier.fillMaxWidth().height(tall).testTag("play-pictures")) {
        val n = d.pictures.size
        val room = maxWidth
        // Only as far as brings the chosen one whole into view.
        val far = (step * PlayPageUi.picture + wide - room + (if (PlayPageUi.picture < n - 1) 40.dp else 0.dp)).coerceIn(0.dp, (step * n - 12.dp - room).coerceAtLeast(0.dp))
        val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
        val move = animateFloatAsState(far.value, if (still) tween(0) else tween(180), label = "play-pictures")
        val way = if (isRtl) 1f else -1f
        Row(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).graphicsLayer { translationX = way * move.value * density }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            d.pictures.forEachIndexed { i, s ->
                val key = rememberUpdatedState(i)
                AsyncImage(
                    rememberSizedRequest(s.file, with(LocalDensity.current) { wide.roundToPx() }), null,
                    Modifier.size(wide, tall).pointerInput(Unit) { detectTapGestures { PlayPageUi.tap(PlayPageUi.Row.Pictures, key.value) } }
                        .chosenRing(on && i == PlayPageUi.picture, inks, 5.dp, 5.dp, 15.dp).clip(RoundedCornerShape(Radius.S)).background(inks.line),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

/**
 * On one screen: the climb, the name, the time, the figures and the achievements; one press down the weeks, the note and
 * the pictures. The two halves are one page that moves, and the buttons stay where they are. With little to say there
 * is only the first, the note on it.
 */
@Composable
private fun OneScreen(d: PlayPageData, inks: PlayInks, rise: () -> Float) {
    val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
    val down = animateFloatAsState(if (PlayPageUi.below) 1f else 0f, if (still) tween(0) else tween(260), label = "play-below")
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val h = maxHeight
        val wide = maxWidth
        val foot = 52.dp
        val side = 24.dp
        Column(Modifier.fillMaxSize().graphicsLayer { translationY = -down.value * size.height; alpha = 1f - down.value * 0.999f }) {
            Box(Modifier.fillMaxWidth().height(h * (if (!d.little) (if (d.way?.quiet != null) 0.445f else 0.47f) else if (largeLetters()) 0.38f else 0.45f) - (if (!d.little && largeLetters()) 18.dp else 0.dp))) {
                Climb(d, inks, LieOne, rise, Modifier.fillMaxSize())
                PlayClock(d, inks, Modifier.align(Alignment.TopEnd).padding(horizontal = side, vertical = 12.dp))
            }
            Column(Modifier.fillMaxWidth().weight(1f).padding(start = side, end = side, top = 4.dp, bottom = foot + 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column(Modifier.weight(1f)) {
                        PlayName(d.game, inks, wide * 0.42f, 40.dp)
                        PlayPageText.under(d.story, d.today)?.let { Quiet(it, inks, 13) }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Headline(d, inks, 36, if (d.story.seconds > 0) 36 else 26, wide * 0.5f)
                        d.way?.let { WayWords(d, it, inks, 14, 13, Modifier.widthIn(max = wide * 0.5f)) }
                    }
                }
                val facts = if (d.little) emptyList() else PlayPageText.facts(d)
                if (facts.isNotEmpty()) Row(Modifier.testTag("play-facts-one"), horizontalArrangement = Arrangement.spacedBy(12.dp)) { facts.forEach { Fact(it, inks, Modifier.weight(1f), 19) } }
                if (d.shelf != null) SlimFeats(d, inks)
                if (d.little) Note(d, inks, 17, 1)
            }
        }
        if (!d.little) Column(
            Modifier.fillMaxSize().graphicsLayer { translationY = (1f - down.value) * size.height; alpha = down.value }.padding(start = side, end = side, top = 24.dp, bottom = foot + 20.dp),
            verticalArrangement = if (d.pictures.isEmpty()) Arrangement.spacedBy(44.dp, Alignment.CenterVertically) else Arrangement.SpaceBetween,
        ) {
            if (d.story.days.size > 1) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Weeks(d, inks, 15.dp, 4.dp)
                Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                    Note(d, inks, 18, if (d.seen == null) 4 else 2)
                    d.seen?.let { Seen(d, it, inks, 2) }
                }
            } else { First(d, inks); Note(d, inks, 20, 3) }
            if (!largeLetters()) Times(d, inks)
            if (d.pictures.isNotEmpty()) Pictures(d, inks, minOf(210.dp, h * 0.42f))
        }
        Hints(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
    }
}

/** The achievements on two lines, where the room is short. */
@Composable
private fun SlimFeats(d: PlayPageData, inks: PlayInks) {
    val s = d.shelf ?: return
    Row(Modifier.fillMaxWidth().row(PlayPageUi.Row.Achievements, inks, up = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Strong(Tx.s(R.string.playstory_achievements), inks, 14)
        Quiet(FeatText.count(s), inks, 14)
        Spacer(Modifier.weight(0.05f))
        val next = d.next
        if (next != null) {
            Quiet(Tx.s(R.string.playstory_closest), inks, 14)
            Strong(PlayPageText.next(next), inks, 14, Modifier.weight(1f, fill = false))
        } else if (s.done) Quiet(Tx.s(R.string.playstory_all_earned), inks, 14)
    }
}

/**
 * A game's play on its details: the time, how often and since when, and the land it made, beside the words where it is
 * wide and under them where it is not. A tap opens the page.
 * [inks] is given where the colours are somebody else's (a panel made from the game's art). It takes no focus and has
 * no motion or ring of its own, and fits from about 200 x 90 dp.
 */
@Composable
internal fun PlayStrip(game: Game, modifier: Modifier = Modifier, inks: PlayInks = playInks(game), onTap: (() -> Unit)? = null) {
    val meta = game.said
    val sessions = HomeStore.sessions
    val today = PlayPageData.today()
    val story = remember(game.key, meta.playSeconds, meta.playCount, sessions, today) { PlayPageData.story(game, meta, sessions) }
    if (story.seconds < 60) return
    val land = remember(story) { PlayLand(story) }
    val ys = remember(land) { heights(story, land) }
    val right = isRtl
    val path = remember { Path() }
    val stories = GameFeats.stories; val own = io.github.zahakj.tandem.data.OwnStore.data.marks; val pace = GamePace.now
    val way = remember(game.key, meta, pace, stories[game.key], own[game.key], today, Lang.revision.intValue) { GameWay.of(game.key, meta, today) }
    val far = way?.takeIf { it.part != null && story.days.size > 1 }
    var words by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier.clip(RoundedCornerShape(Radius.M)).then(if (onTap != null) Modifier.pointerInput(game.key) { detectTapGestures { onTap() } } else Modifier).background(lerp(inks.ground, inks.text, 0.05f).copy(alpha = 0.9f))
            .drawBehind {
                if (words == IntSize.Zero) return@drawBehind
                if (size.width > StripBeside.toPx()) {
                    // The land comes up out of nothing right after the words.
                    val from = words.width + 6.dp.toPx()
                    fun out(alpha: Float): Brush {
                        val c = inks.mark.copy(alpha = alpha); val none = inks.mark.copy(alpha = 0f)
                        return if (right) Brush.horizontalGradient(0f to c, 0.86f to c, 1f to none) else Brush.horizontalGradient(0f to none, 0.14f to c, 1f to c)
                    }
                    inset(if (right) 0f else from, 0f, if (right) from else 0f, 0f) {
                        val base = size.height * 0.82f
                        if (far == null) land(ys, story, land, inks, path, 1f, base, size.height * 0.24f, size.height, 0.72f, right, out(0.24f), out(1f))
                        else {
                            val part = wayPart(far, WayStrip); val top = wayTop(far, WayStrip, base, size.height)
                            land(ys, story, land, inks, path, 1f, base, top, size.height, 0.72f, right, out(0.24f), out(1f), part, far.end == GameWay.End.Reached)
                            val from = Offset(size.width * (if (right) 1 - part else part), base - ys.at(1f) * (base - top))
                            wayAhead(far, inks, from, if (far.end == GameWay.End.Reached) from else Offset(size.width * (if (right) 1 - WayStrip.across else WayStrip.across), size.height * WayStrip.peak), right, 0.55f, 1f, edge = false)
                        }
                    }
                } else {
                    val fill = Brush.verticalGradient(listOf(inks.mark.copy(alpha = 0.26f), inks.mark.copy(alpha = 0.18f)))
                    val low = size.height * 0.92f
                    land(ys, story, land, inks, path, 1f, low, minOf(words.height + 6.dp.toPx(), low), size.height, 0.72f, right, fill)
                }
            }.testTag("play-strip"),
    ) {
        Column(Modifier.onSizeChanged { words = it }.testTag("play-strip-words").padding(horizontal = 14.dp, vertical = 8.dp)) {
            if (way?.share == true) ShareText(way.lead, inks, 22, 300.dp)
            else FitText(if (way != null) PlayPageText.time(story.seconds) else playProgress(meta) ?: PlayPageText.time(story.seconds), LocalTextStyle.current.merge(big(22)), color = inks.text, minScale = 0.6f)
            (if (way?.share == true) Tx.s(R.string.howfar_played, PlayPageText.time(story.seconds)) else way?.lead ?: PlayPageText.under(story, today))?.let { Quiet(it, inks, 13) }
        }
    }
}

private val WayStrip = WayLie(0.86f, 0.5f)

/** Wider than this, the land of a [PlayStrip] stands beside its words. */
private val StripBeside = 360.dp

/** The height of [PlayStrip] on a game's details. */
internal val PlayStripHeight = 70.dp

/** What the strip takes of a game's details, the gap over it too. */
internal fun playStripRoom(game: Game): Dp = if (hasPlayStrip(game)) PlayStripHeight + 13.dp else 0.dp

/** Whether [game]'s details have a strip: a minute of play at least. */
internal fun hasPlayStrip(game: Game): Boolean = game.meta.playSeconds >= 60
