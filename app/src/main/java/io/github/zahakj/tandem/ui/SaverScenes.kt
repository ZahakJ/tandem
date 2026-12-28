package io.github.zahakj.tandem.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** The run's time in this window, in steps of [fps] (0: it stands still); the main thread sleeps between them. Both screens read the same clock. */
@Composable
private fun SaverRun.time(fps: Int): State<Long> {
    val t = remember(this) { mutableLongStateOf(ms()) }
    val small = LocalSaverSample.current
    LaunchedEffect(this, small, fps) {
        if (fps <= 0) return@LaunchedEffect
        var last = 0L
        while (true) {
            // The small pictures rest with everything else on the page, and go on from where they stopped.
            if (small && smallRests()) { snapshotFlow { smallRests() }.first { !it }; last = 0L }
            withFrameNanos {
                if (!small) t.longValue = ms()
                else { val now = it / 1_000_000; if (last > 0) t.longValue += now - last; last = now }
            }
            delay(1000L / fps - 6)
        }
    }
    return t
}

/** Whether the small pictures hold still: nobody has pressed anything for a while, or the real one is over them. */
internal fun smallRests(): Boolean = Ambient.settled || io.github.zahakj.tandem.Screensaver.active

/** Reads from the side its words begin at, though the scene around them is never mirrored. */
internal fun TextStyle.asWritten(): TextStyle = copy(textDirection = TextDirection.Content)

/** Set in the small pictures in Settings: they show one evening, whatever the time is, and no veil. */
internal val LocalSaverSample = androidx.compose.runtime.staticCompositionLocalOf { false }

/** The minute the scenes show. */
@Composable
internal fun saverNow(): Date {
    if (LocalSaverSample.current) return SampleTime.date
    val now by rememberMinute()
    return now
}

/** 0..1, once around every [period] ms. */
private fun turn(ms: Long, period: Int, offset: Float = 0f): Float = ((ms % period).toFloat() / period + offset) % 1f

/** -1..1 and back every [period] ms. */
private fun sway(ms: Long, period: Int, offset: Float = 0f): Float = SaverCare.sway(ms, period, offset)

/** [run] on one screen: the top one, or the [bottom] one. With [alone] there is no other. */
@Composable
fun SaverStage(run: SaverRun, bottom: Boolean, alone: Boolean, modifier: Modifier = Modifier, fps: Int = run.saver.fps) = CompositionLocalProvider(
    // A picture of its own, the same way round in every language; its words are read as they are written.
    LocalLayoutDirection provides LayoutDirection.Ltr,
) {
    val t = run.time(fps)
    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black).clipToBounds()) {
        // Drawn for a screen of 832 x 468 dp (468 x 538 below it) and scaled whole to any other: a small handheld, a card in Settings.
        val u = if (bottom) minOf(maxWidth / 468.dp, maxHeight / 538.dp) else minOf(maxWidth / 832.dp, maxHeight / 468.dp)
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density * u.coerceAtLeast(0.02f), 1f)) { when (run.saver) {
            Saver.Covers -> if (bottom) PipScene(t) else CoversScene(run, t)
            Saver.Art -> if (bottom) ArtCompanion(run, t) else ArtScene(run, t, alone)
            Saver.Lake -> if (bottom) WaterScene(run, t) else LakeScene(run, t, alone)
            Saver.Wall -> WallScene(run, t, bottom)
            // All of it stands on the one screen; the other one is off.
            Saver.Clock -> if (!bottom) ClockScene(t)
        } }
        if (!LocalSaverSample.current) Box(Modifier.fillMaxSize().graphicsLayer { alpha = SaverCare.veil(t.value) }.background(Color.Black))
    }
}

// --- Art -------------------------------------------------------------------------------------------------------

/** How long a game's art stays, and how much of that it takes to turn into the next. */
private const val ART_MS = 26_000L
private const val ART_FADE_MS = 2_600L

/** The game's art fills the screen, moving slowly in or out and across; its name stands in another corner each time. With
 * [alone] its box and the time, which the bottom screen has otherwise, stand there with it. */
@Composable
private fun ArtScene(run: SaverRun, t: State<Long>, alone: Boolean) {
    val at by remember(run) { derivedStateOf { (t.value / ART_MS).toInt() } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth; val h = maxHeight
        val px = tilePx(w)
        // The one before stays under it until the new one has come in.
        for (n in listOf(at - 1, at)) if (n >= 0) androidx.compose.runtime.key(n) {
            val g = run.arts[n % run.arts.size]
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = ((t.value - n * ART_MS).toFloat() / ART_FADE_MS).coerceIn(0f, 1f) }) {
                AsyncImage(
                    rememberSizedRequest(g.art!!, px), null,
                    Modifier.fillMaxSize().graphicsLayer {
                        val p = ((t.value - n * ART_MS).toFloat() / (ART_MS + ART_FADE_MS)).coerceIn(0f, 1f)
                        val zoom = if (n % 2 == 0) 1.06f + 0.12f * p else 1.18f - 0.12f * p
                        scaleX = zoom; scaleY = zoom
                        translationX = size.width * 0.028f * (if (n % 4 < 2) 1 - 2 * p else 2 * p - 1)
                        translationY = size.height * 0.02f * (if (n % 3 == 0) 1 - 2 * p else 2 * p - 1)
                    },
                    contentScale = ContentScale.Crop,
                )
            }
        }
        val g = run.arts[at % run.arts.size]
        val start = at % 2 == 0
        val low = at % 4 < 2
        val now = saverNow()
        val words: @Composable (Modifier) -> Unit = { m -> Column(m, horizontalAlignment = if (start) Alignment.Start else Alignment.End) {
            val logo = g.logo
            // Without the clear edge many logo files have, so it stands on the same line as the words under it.
            if (logo != null) AsyncImage(
                LocalContext.current.let { c -> val px = tilePx(w * 0.36f); val stamp = Images.stampOf(logo.path); remember(logo, px, stamp) { prismLogoRequest(c, logo, px, stamp) } },
                null, Modifier.width(w * 0.3f).height(h * 0.2f), contentScale = ContentScale.Fit, alignment = if (start) Alignment.BottomStart else Alignment.BottomEnd,
            ) else Text(
                g.title, style = MaterialTheme.typography.displaySmall.onArt().asWritten(), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textAlign = if (start) TextAlign.Start else TextAlign.End,
            )
            Text(g.line, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium.onArt().asWritten(), color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (alone) Text(saverTime(now), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.headlineMedium.onArt().asWritten(), color = Color.White.copy(alpha = 0.9f), maxLines = 1, softWrap = false)
        } }
        Row(
            Modifier.align(if (low) (if (start) Alignment.BottomStart else Alignment.BottomEnd) else (if (start) Alignment.TopStart else Alignment.TopEnd))
                .padding(horizontal = w * 0.055f, vertical = h * 0.08f).widthIn(max = w * (if (alone) 0.62f else 0.46f))
                .graphicsLayer {
                    val into = t.value - at * ART_MS
                    alpha = ((into - 1_500f) / 1_600f).coerceIn(0f, 1f) * ((ART_MS - into) / 1_400f).coerceIn(0f, 1f)
                    translationX = 10.dp.toPx() * (into.toFloat() / ART_MS - 0.5f) * (if (start) 1 else -1)
                },
            horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            val box = g.cover?.takeIf { alone }
            if (box != null && start) ArtBox(box, g.tall, h * 0.34f)
            words(Modifier.weight(1f, fill = false))
            if (box != null && !start) ArtBox(box, g.tall, h * 0.34f)
        }
    }
}

/** A game's box, [tall] times as high as wide, as large as fits a square of [side]. */
@Composable
private fun ArtBox(file: java.io.File, tall: Float, side: Dp) = AsyncImage(
    rememberSizedRequest(file, tilePx(side)), null,
    Modifier.size(side / maxOf(tall, 1f), side * minOf(tall, 1f)).shadow(12.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop,
)

/** The bottom screen beside the art: the same game's box in its own glow, the time under it. */
@Composable
private fun ArtCompanion(run: SaverRun, t: State<Long>) {
    val at by remember(run) { derivedStateOf { (t.value / ART_MS).toInt() } }
    val g = run.arts[at % run.arts.size]
    val now = saverNow()
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer {
        val into = t.value - at * ART_MS
        alpha = (into / 1_800f).coerceIn(0f, 1f) * ((ART_MS - into) / 900f).coerceIn(0f, 1f)
    }) {
        // Decoded a few pixels wide, so the screen's own smoothing makes the glow and nothing is blurred each frame.
        val glow = (g.cover ?: g.art!!).let { f -> val c = LocalContext.current; remember(f) { coil.request.ImageRequest.Builder(c).data(f).size(12).memoryCacheKey("saver-glow:" + f.path).crossfade(false).build() } }
        AsyncImage(glow, null, Modifier.fillMaxSize().graphicsLayer { alpha = 0.34f; scaleX = 1.3f; scaleY = 1.3f }, contentScale = ContentScale.Crop)
        val side = minOf(maxWidth, maxHeight) * 0.56f
        Column(
            Modifier.align(Alignment.Center).graphicsLayer {
                translationX = size.width * 0.05f * sway(t.value, 47_000)
                translationY = size.height * 0.04f * sway(t.value, 31_000)
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AsyncImage(
                rememberSizedRequest(g.cover ?: g.art!!, tilePx(side)), null,
                Modifier.size(side).graphicsLayer { rotationZ = 1.6f * sway(t.value, 23_000) }, contentScale = ContentScale.Fit,
            )
            Text(saverTime(now), Modifier.padding(top = side * 0.08f), style = MaterialTheme.typography.headlineMedium.onArt().asWritten(), color = Color.White.copy(alpha = 0.8f))
        }
    }
}

// --- Lake ------------------------------------------------------------------------------------------------------

@Composable
private fun rememberSky(): SkyAt {
    val now = saverNow()
    return remember(now) {
        val c = Calendar.getInstance().apply { time = now }
        SkyAt.at(c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f)
    }
}

private class Star(val x: Float, val y: Float, val r: Float, val beat: Int, val phase: Float)

private val stars = Random(41).let { r -> List(110) { Star(r.nextFloat(), r.nextFloat(), 0.4f + 1.1f * r.nextFloat() * r.nextFloat(), 3_000 + r.nextInt(6_000), r.nextFloat()) } }

/** The far shore's line at [x] (0..1) of ridge [k], as a part of its height. */
private fun ridge(x: Float, k: Int): Float = 0.5f + 0.27f * sin(x * (5.1f + k * 2.3f) + k * 2.1f) + 0.16f * sin(x * (12.7f + k * 3.1f) + k) + 0.05f * sin(x * 41f + k * 5f)

/** Where the sun or the moon stands on its way [p] over the sky. */
private fun arc(p: Float, w: Float, h: Float, ms: Long) = Offset(w * SaverCare.lightX(p, ms), h * SaverCare.lightY(p, ms))

/** How plainly the moon shows: not at all by day. */
private fun moonlight(sky: SkyAt): Float = if (sky.moon < 0) 0f else ((sky.night - 0.4f) / 0.4f).coerceIn(0f, 1f)

/** A lake at the hour it is, a shore behind it, and covers going up from it: lanterns by night, balloons by day. */
@Composable
private fun LakeScene(run: SaverRun, t: State<Long>, alone: Boolean) {
    val sky = rememberSky()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // With a screen below, the water is there; this one keeps its far edge.
        val shore = if (alone) 0.74f else 0.9f
        // What keeps its shape is made once for this sky and size; only where it stands changes from step to step.
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val w = size.width; val h = size.height * shore
            val air = Brush.verticalGradient(0f to sky.top, 0.6f to sky.middle, 1f to sky.low, endY = h)
            val ridges = List(3) { Ridge(it, w, h, sky) }
            onDrawBehind {
                drawRect(air)
                drawStars(sky, t.value, h)
                if (sky.sun >= 0) drawLight(arc(sky.sun, w, h, t.value), h * 0.055f, lerp(Color(0xFFFFF3D0), Color(0xFFFFC27A), (sky.night * 2f).coerceAtMost(1f)))
                if (moonlight(sky) > 0f) drawMoon(arc(sky.moon, w, h, t.value), h * 0.05f, sky)
                for (r in ridges) drawRidge(r, sky, t.value)
            }
        })
        for (i in 0 until minOf(run.covers.size, LANTERNS)) Lantern(run, i, t, sky, maxWidth, maxHeight * shore)
        if (alone) {
            Water(run, sky, t, Modifier.align(Alignment.BottomCenter).size(maxWidth, maxHeight * (1 - shore)))
            Boat(t, sky, maxHeight * 0.13f, Modifier.align(Alignment.BottomCenter).offset(y = -maxHeight * 0.055f))
        } else Water(run, sky, t, Modifier.align(Alignment.BottomCenter).size(maxWidth, maxHeight * (1 - shore)), strip = true)
        LakeClock(Modifier.align(Alignment.TopStart).padding(horizontal = maxWidth * 0.05f, vertical = maxHeight * 0.07f).widthIn(max = maxWidth * 0.24f), t)
    }
}

/** The bottom screen: the water, what the sky puts on it, and Pip asleep in a boat. */
@Composable
private fun WaterScene(run: SaverRun, t: State<Long>) {
    val sky = rememberSky()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Water(run, sky, t, Modifier.fillMaxSize())
        Boat(t, sky, maxHeight * 0.24f, Modifier.align(Alignment.Center).offset(y = maxHeight * 0.1f))
    }
}

@Composable
private fun LakeClock(modifier: Modifier, t: State<Long>) {
    val now = saverNow()
    Column(modifier.graphicsLayer { translationX = SaverCare.lakeClockX(t.value).dp.toPx(); translationY = SaverCare.lakeClockY(t.value).dp.toPx() }) {
        Text(saverTime(now), style = MaterialTheme.typography.displaySmall.onArt().asWritten(), color = Color.White.copy(alpha = 0.9f), maxLines = 1, softWrap = false)
        Text(io.github.zahakj.tandem.Dates.text(now.time, io.github.zahakj.tandem.DateKind.Today), style = MaterialTheme.typography.titleSmall.onArt().asWritten(), color = Color.White.copy(alpha = 0.7f))
    }
}

private fun waterTop(sky: SkyAt) = lerp(sky.low, Color(0xFF0B1A33), 0.55f)

private fun DrawScope.drawStars(sky: SkyAt, ms: Long, h: Float) {
    if (sky.night < 0.25f) return
    val u = size.height / 468f
    for (s in stars) {
        val beat = 0.55f + 0.45f * sway(ms, s.beat, s.phase)
        // The sky turns: slowly enough not to be seen, never standing still.
        val x = ((s.x + ms / 2_400_000f) % 1f) * size.width
        drawCircle(Color.White.copy(alpha = (beat * (sky.night - 0.2f) * 1.1f * (1f - s.y * 0.7f)).coerceIn(0f, 1f)), s.r * u, Offset(x, s.y * h * 0.85f))
    }
}

/** A round light with its glow. */
private fun DrawScope.drawLight(at: Offset, r: Float, c: Color, glow: Float = 0.5f) {
    drawCircle(Brush.radialGradient(0f to c.copy(alpha = glow), 0.3f to c.copy(alpha = glow * 0.4f), 1f to c.copy(alpha = 0f), center = at, radius = r * 6), r * 6, at)
    drawCircle(c, r, at)
}

private fun DrawScope.drawMoon(at: Offset, r: Float, sky: SkyAt) {
    val shows = moonlight(sky)
    drawLight(at, r, Color(0xFFF4EED8).copy(alpha = shows), 0.32f * shows)
    for ((x, y, s) in listOf(Triple(-0.3f, -0.2f, 0.22f), Triple(0.35f, 0.15f, 0.16f), Triple(-0.05f, 0.45f, 0.13f), Triple(0.2f, -0.45f, 0.1f)))
        drawCircle(Color(0xFFD8CFB4).copy(alpha = 0.7f * shows), r * s, at + Offset(x * r, y * r))
}

/** The [k]th row of hills from the back, on a shore [h] down a screen [w] wide. Wider than the screen, for it slides. */
private class Ridge(val k: Int, val w: Float, val h: Float, sky: SkyAt) {
    val tall = h * (0.34f - k * 0.075f)
    private val near = 0.32f + k * 0.27f
    val path = Path().apply {
        moveTo(-w * 0.03f, h + 2)
        var x = -0.03f
        while (x <= 1.035f) { lineTo(w * x, h - tall * ridge(x, k)); x += 0.008f }
        lineTo(w * 1.03f, h + 2); close()
    }
    val brush = Brush.verticalGradient(0f to lerp(sky.middle, Color(0xFF0A1024), near), 1f to lerp(sky.low, Color(0xFF0A1024), near * 0.92f), startY = h - tall, endY = h)
}

private fun DrawScope.drawRidge(r: Ridge, sky: SkyAt, ms: Long) {
    val k = r.k; val w = r.w; val h = r.h; val tall = r.tall
    val slide = sway(ms, 240_000, k * 0.1f) * w * 0.006f * (k + 1)
    translate(slide) { drawPath(r.path, r.brush) }
    // The windows of a village on the near shore, by night.
    if (k == 2 && sky.night > 0.5f) for (i in 0 until 9) {
        val x = 0.62f + i * 0.021f + 0.006f * sin(i * 5f)
        val y = h - tall * ridge(x, k) * (0.25f + 0.09f * (i % 3))
        drawCircle(Color(0xFFFFC978).copy(alpha = 0.75f + 0.2f * sway(ms, 5_000 + i * 700, i / 9f)), size.height / 468f * 1.5f, Offset(w * x + slide, y))
    }
}

private const val LANTERNS = 7
/** One way up. The same for all of them, so two that are beside each other never come to the same height. */
private const val LANTERN_MS = 92_000

/** Lantern [i]'s own lane, right of the time. */
private fun lanternX(i: Int): Float = 0.335f + 0.1f * i

private fun lanternPhase(i: Int): Float = (i * 0.377f + 0.12f) % 1f

/** One cover on its way up, [i]th of its kind, another game each time around. It goes round the sun and the moon. */
@Composable
private fun Lantern(run: SaverRun, i: Int, t: State<Long>, sky: SkyAt, w: Dp, h: Dp) {
    val offset = lanternPhase(i)
    val round by remember(run, i) { derivedStateOf { ((t.value + (offset * LANTERN_MS).toLong()) / LANTERN_MS).toInt() } }
    val g = run.covers[(i + round * LANTERNS) % run.covers.size]
    val side = minOf(h * 0.17f, w * 0.082f) * (1f - 0.22f * ((i * 3 % LANTERNS) / (LANTERNS - 1f)))
    val root = kotlin.math.sqrt(g.tall)
    val wide = side / root
    val high = side * root
    val night = sky.night > 0.5f
    val warm = Color(0xFFFFB45C)
    // Room for the balloon over it, or for the glow round it.
    val box = side * 3.4f
    Box(
        Modifier.size(box).graphicsLayer {
            val p = turn(t.value, LANTERN_MS, offset)
            val s = side.toPx()
            val y = h.toPx() * (1.06f - 1.36f * p) + s * 0.4f
            var x = w.toPx() * (lanternX(i) + 0.006f * sway(t.value, 19_000 + i * 1_700, i * 0.2f % 1f))
            val light = if (sky.sun >= 0) sky.sun else if (moonlight(sky) > 0f) sky.moon else -1f
            if (light >= 0) {
                val c = arc(light, w.toPx(), h.toPx(), t.value)
                val need = h.toPx() * 0.055f + s * 0.75f
                // Aside while the light is beside it (its balloon counts too), back once it is past.
                val near = 1f - ((abs(y - s * 0.45f - c.y) - s * 1.5f) / (s * 2.4f)).coerceIn(0f, 1f)
                val ease = near * near * (3f - 2f * near)
                val to = if (w.toPx() * lanternX(i) >= c.x && c.x + need < w.toPx() * 0.96f) 1f else -1f
                x += to * (need - to * (w.toPx() * lanternX(i) - c.x)).coerceAtLeast(0f) * ease
            }
            translationX = x - size.width / 2
            translationY = y - size.height / 2
            rotationZ = 3f * sway(t.value, 11_000 + i * 900, i * 0.31f % 1f)
            transformOrigin = TransformOrigin(0.5f, 0.2f)
            // Out of the shore's haze, and into the height.
            alpha = ((p - 0.17f) / 0.1f).coerceIn(0f, 1f) * ((1f - p) / 0.14f).coerceIn(0f, 1f)
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val s = side.toPx()
            val top = c.y - high.toPx() / 2
            if (night) drawCircle(Brush.radialGradient(0f to warm.copy(alpha = 0.5f), 0.45f to warm.copy(alpha = 0.17f), 1f to warm.copy(alpha = 0f), center = c, radius = s * 1.4f), s * 1.4f, c)
            else {
                // A balloon, narrow at its mouth, and a string from there to each upper corner of the cover.
                val r = s * 0.36f
                val b = Offset(c.x, top - s * 0.3f - r * 1.1f)
                val mouth = Offset(b.x, b.y + r * 1.3f)
                for (k in listOf(-1, 1)) drawLine(Color.White.copy(alpha = 0.75f), mouth, Offset(c.x + k * (wide.toPx() / 2 - s * 0.05f), top + s * 0.03f), s * 0.014f, StrokeCap.Round)
                val skin = lerp(g.color, Color.White, 0.1f)
                val shape = Path().apply {
                    moveTo(b.x, b.y - r)
                    cubicTo(b.x + r * 1.25f, b.y - r, b.x + r * 1.15f, b.y + r * 0.45f, mouth.x, mouth.y)
                    cubicTo(b.x - r * 1.15f, b.y + r * 0.45f, b.x - r * 1.25f, b.y - r, b.x, b.y - r)
                    close()
                }
                drawPath(shape, Brush.radialGradient(0f to lerp(skin, Color.White, 0.55f), 0.45f to skin, 1f to lerp(skin, Color.Black, 0.32f), center = b - Offset(r * 0.35f, r * 0.45f), radius = r * 1.9f))
                drawPath(Path().apply { moveTo(mouth.x, mouth.y - r * 0.06f); lineTo(mouth.x - r * 0.12f, mouth.y + r * 0.1f); lineTo(mouth.x + r * 0.12f, mouth.y + r * 0.1f); close() }, lerp(skin, Color.Black, 0.3f))
                // The cover's own soft shade in the air behind it.
                drawRoundRect(Color(0xFF0A1024).copy(alpha = 0.16f), Offset(c.x - wide.toPx() / 2 + s * 0.03f, top + s * 0.06f), Size(wide.toPx(), high.toPx()), CornerRadius(s * 0.11f))
            }
        }
        val shape = RoundedCornerShape(side * 0.09f)
        Box(Modifier.size(wide, high).clip(shape)) {
            AsyncImage(rememberSizedRequest(g.cover!!, tilePx(side * 1.3f)), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            // The candle's light from below, or the balloon's shade from above.
            Box(Modifier.fillMaxSize().background(
                if (night) Brush.verticalGradient(0.35f to Color.Transparent, 1f to warm.copy(alpha = 0.5f))
                else Brush.verticalGradient(0f to Color(0xFF0A1024).copy(alpha = 0.34f), 0.4f to Color.Transparent),
            ))
        }
    }
}

/** The lake: the sky upside down in it, the light's path and the lanterns' glow as strokes that never lie still. As a
 * [strip] it is only the far water at the foot of the top screen, which goes on in the bottom one. */
@Composable
private fun Water(run: SaverRun, sky: SkyAt, t: State<Long>, modifier: Modifier, strip: Boolean = false) = Canvas(modifier) {
    val w = size.width; val h = size.height
    val ms = t.value
    if (strip) drawRect(Brush.verticalGradient(listOf(lerp(waterTop(sky), sky.low, 0.25f), waterTop(sky))))
    else drawRect(Brush.verticalGradient(0f to waterTop(sky), 0.5f to lerp(sky.middle, Color(0xFF071225), 0.62f), 1f to lerp(sky.top, Color(0xFF04070F), 0.7f)))
    fun strokes(x: Float, c: Color, wide: Float, strong: Float, deep: Float, seed: Int) {
        val n = if (strip) 9 else 26
        for (k in 0 until n) {
            val d = (k + turn(ms, 9_000)) / n
            if (d > deep) break
            val len = wide * (if (strip) 0.3f + 0.12f * d else 0.42f + d) * (0.55f + 0.45f * sin(k * 2.7f + seed + ms % 1_000_000 / 1_700f))
            if (len <= 0f) continue
            val y = if (strip) h * (0.06f + 0.9f * d) else h * d * d * 0.96f + h * 0.01f
            val cx = x + w * 0.012f * sin(k * 1.9f + seed + ms % 1_000_000 / 2_300f)
            drawLine(c.copy(alpha = (strong * (if (strip) 0.9f else 1f - d / deep) * (d / 0.05f).coerceIn(0f, 1f) * (if (strip) ((1f - d) / 0.1f).coerceIn(0f, 1f) else 1f)).coerceIn(0f, 1f)), Offset(cx - len / 2, y), Offset(cx + len / 2, y), if (strip) 1.6.dp.toPx() else h * (0.004f + 0.007f * d), StrokeCap.Round)
        }
    }
    val light = if (moonlight(sky) > 0.5f) sky.moon to Color(0xFFF4EED8) else if (sky.sun >= 0) sky.sun to Color(0xFFFFE2B0) else null
    light?.let { (p, c) -> strokes(w * SaverCare.lightX(p, ms), c, w * 0.16f, 0.6f, if (strip) 1f else 0.95f, 1) }
    if (sky.night > 0.5f) for (i in 0 until minOf(run.covers.size, LANTERNS)) {
        val p = turn(ms, LANTERN_MS, lanternPhase(i))
        strokes(w * lanternX(i), Color(0xFFFFB45C), w * 0.06f, 0.55f * (1f - p) * ((p - 0.17f) / 0.1f).coerceIn(0f, 1f), if (strip) 1f else 0.62f, 10 + i)
    }
    // Light ripples everywhere else.
    for (k in 0 until if (strip) 12 else 34) {
        val d = ((k * 0.618f) % 1f)
        val y = h * (0.04f + 0.94f * d)
        val x = ((k * 0.377f + ms / (90_000f + k * 2_000f)) % 1.2f - 0.1f) * w
        val len = w * (0.03f + 0.07f * d) * (0.6f + 0.4f * sway(ms, 7_000 + k * 230, k * 0.1f % 1f))
        drawLine(lerp(sky.low, Color.White, 0.3f).copy(alpha = 0.12f), Offset(x, y), Offset(x + len, y), if (strip) 1.2.dp.toPx() else h * 0.004f, StrokeCap.Round)
    }
}

/** Pip asleep in a rowing boat with a small lantern at its bow, [tall] with Pip in it. */
@Composable
private fun Boat(t: State<Long>, sky: SkyAt, tall: Dp, modifier: Modifier) {
    val long = tall * 1.9f
    Box(
        modifier.size(long, tall * 1.25f).graphicsLayer {
            translationX = long.toPx() * 0.55f * sway(t.value, 150_000)
            translationY = tall.toPx() * (0.035f * sway(t.value, 6_100) + 0.1f * sway(t.value, 310_000))
            rotationZ = 2.2f * sway(t.value, 7_300, 0.2f)
            transformOrigin = TransformOrigin(0.5f, 0.9f)
        },
    ) {
        Box(Modifier.align(Alignment.TopCenter).offset(x = -tall * 0.12f, y = tall * 0.06f)) { Pip(tall * 0.72f, mood = 2, bounce = false) }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val rim = h * 0.56f
            val hull = Path().apply {
                moveTo(w * 0.02f, rim - h * 0.05f)
                quadraticTo(w * 0.5f, rim + h * 0.1f, w * 0.98f, rim - h * 0.05f)
                quadraticTo(w * 0.9f, h * 0.86f, w * 0.72f, h * 0.87f)
                lineTo(w * 0.28f, h * 0.87f)
                quadraticTo(w * 0.1f, h * 0.86f, w * 0.02f, rim - h * 0.05f)
                close()
            }
            val wood = lerp(Color(0xFFA8683F), Color(0xFF3A2438), sky.night * 0.7f)
            // Its shadow on the water, then the boat.
            drawOval(Color.Black.copy(alpha = 0.28f), Offset(w * 0.12f, h * 0.81f), Size(w * 0.76f, h * 0.13f))
            drawPath(hull, Brush.verticalGradient(listOf(lerp(wood, Color.White, 0.14f), lerp(wood, Color.Black, 0.35f)), startY = rim, endY = h * 0.87f))
            for (k in 1..2) {
                val y = rim + h * 0.1f * k
                val line = Path().apply { moveTo(w * (0.045f + 0.035f * k), y - h * 0.05f); quadraticTo(w * 0.5f, y + h * 0.06f, w * (0.955f - 0.035f * k), y - h * 0.05f) }
                drawPath(line, Color.Black.copy(alpha = 0.22f), style = Stroke(h * 0.012f))
            }
            val edge = Path().apply { moveTo(w * 0.02f, rim - h * 0.05f); quadraticTo(w * 0.5f, rim + h * 0.1f, w * 0.98f, rim - h * 0.05f) }
            drawPath(edge, lerp(wood, Color.White, 0.32f), style = Stroke(h * 0.035f, cap = StrokeCap.Round))
            // The bow's lantern: lit by night.
            val pole = Offset(w * 0.86f, rim - h * 0.02f)
            val lamp = Offset(w * 0.9f, rim - h * 0.27f)
            drawLine(lerp(wood, Color.White, 0.2f), pole, Offset(w * 0.86f, rim - h * 0.38f), h * 0.016f, StrokeCap.Round)
            drawLine(lerp(wood, Color.White, 0.2f), Offset(w * 0.86f, rim - h * 0.38f), Offset(lamp.x, rim - h * 0.36f), h * 0.016f, StrokeCap.Round)
            if (sky.night > 0.3f) drawLight(lamp, h * 0.045f, Color(0xFFFFCE85), 0.5f * sky.night)
            drawRoundRect(if (sky.night > 0.3f) Color(0xFFFFD99A) else Color(0xFFE8E0CF), lamp - Offset(h * 0.045f, h * 0.06f), Size(h * 0.09f, h * 0.12f), CornerRadius(h * 0.03f))
        }
        for (k in 0 until 3) Text(
            "z", Modifier.align(Alignment.TopCenter).offset(x = tall * 0.18f, y = tall * 0.02f).graphicsLayer { // tx-ok: a sleeping z, a picture
                val p = turn(t.value, 4_200, k / 3f)
                translationX = tall.toPx() * (0.1f + 0.3f * p); translationY = -tall.toPx() * 0.5f * p
                alpha = (1f - p) * (p / 0.15f).coerceIn(0f, 1f); scaleX = 0.6f + 0.7f * p; scaleY = scaleX
            },
            style = MaterialTheme.typography.titleLarge, color = Color.White.copy(alpha = 0.85f),
        )
    }
}

// --- Wall ------------------------------------------------------------------------------------------------------

/** How far under the top screen's top edge the bottom screen begins, so a cover leaving one comes into the other. */
private val WallBelow = 500.dp

private val WallWide = 118.dp
private val WallGap = 12.dp
/** The columns the wall is made of; a wider screen starts over with the first. */
private const val WALL_COLUMNS = 8

/** One column's covers, each with where it starts, and how long they are together (dp). */
private class WallColumn(val games: List<SaverGame>, val starts: List<Float>, val long: Float)

/** Each game is in one column only, so none is beside itself; a small library's go round until the column is longer than both screens. */
private fun wallColumn(run: SaverRun, c: Int): WallColumn {
    val all = run.covers
    val columns = minOf(WALL_COLUMNS, (all.size / 3).coerceAtLeast(1))
    val own = all.filterIndexed { i, _ -> i % columns == Math.floorMod(c, columns) }
    val turned = own.drop(c / columns % own.size.coerceAtLeast(1)) + own.take(c / columns % own.size.coerceAtLeast(1))
    val games = ArrayList<SaverGame>(); val starts = ArrayList<Float>()
    var y = 0f
    while (y < 900f || games.size % turned.size != 0) { val g = turned[games.size % turned.size]; games += g; starts += y; y += WallWide.value * g.tall + WallGap.value }
    return WallColumn(games, starts, y)
}

/**
 * Covers in columns, whole and in their own shape, every other column going the other way, the same ones on both
 * screens. The wall lies in half light, and a soft light wanders over it.
 */
@Composable
private fun WallScene(run: SaverRun, t: State<Long>, bottom: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val step = WallWide + WallGap
        // Counted from the middle, so the columns of the two screens stand over each other.
        val half = ((maxWidth / 2 + SaverCare.WALL_X.dp) / step + 0.5f).toInt()
        val screen = maxHeight.value
        val below = if (bottom) WallBelow.value else 0f
        val req = tilePx(WallWide * 1.5f)
        for (c in -half..half) {
            val column = remember(run, c) { wallColumn(run, c + WALL_COLUMNS) }
            val speed = (if (c % 2 == 0) 1 else -1) * (9f + 2f * abs(c % 3))
            Box(Modifier.offset(x = maxWidth / 2 + step * c.toFloat() - WallWide / 2).graphicsLayer { translationX = SaverCare.wallX(t.value).dp.toPx() }) {
                column.games.forEachIndexed { k, g ->
                    val high = WallWide.value * g.tall
                    AsyncImage(
                        rememberSizedRequest(g.cover!!, req), null,
                        Modifier.size(WallWide, high.dp).graphicsLayer {
                            // Leaves at the top and comes back under the last one, far below both screens.
                            val gone = (t.value / 1000.0 * speed + abs(c * 137f)) % column.long
                            var y = (column.starts[k] - gone - below + high).toFloat() % column.long
                            if (y < 0) y += column.long
                            y -= high
                            translationY = y.dp.toPx()
                            alpha = if (y < screen) 1f else 0f
                        }.clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
        // One light over both screens: it goes down out of the top one and up out of the bottom one.
        Canvas(Modifier.fillMaxSize()) {
            val y = 484.dp.toPx() * (1f + 0.95f * sway(t.value, 83_000, 0.6f)) - (if (bottom) WallBelow.toPx() else 0f)
            val at = Offset(size.width * (0.5f + 0.36f * sway(t.value, 59_000)), y)
            drawRect(Brush.radialGradient(0f to Color.Black.copy(alpha = 0.04f), 0.35f to Color.Black.copy(alpha = 0.14f), 1f to Color.Black.copy(alpha = 0.42f), center = at, radius = 460.dp.toPx()))
        }
    }
}

// --- Clock -----------------------------------------------------------------------------------------------------

/** The time, thin and tall, the date centered under it, on a screen that is off everywhere else. It wanders as far as the room round it goes. */
@Composable
private fun ClockScene(t: State<Long>) {
    val now = saverNow()
    val accent = MaterialTheme.colorScheme.primary
    var own by remember { mutableStateOf(IntSize.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val high = minOf(maxHeight * 0.32f, maxWidth * 0.16f)
        val room = constraints
        Column(
            Modifier.align(Alignment.Center).onSizeChanged { own = it }.graphicsLayer {
                val edge = 36.dp.toPx()
                translationX = ((room.maxWidth - own.width) / 2 - edge).coerceAtLeast(0f) * sway(t.value, 420_000)
                translationY = ((room.maxHeight - own.height) / 2 - edge).coerceAtLeast(0f) * sway(t.value, 290_000, 0.15f)
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val density = LocalDensity.current
            Text(
                saverTime(now), style = TextStyle(fontSize = with(density) { high.toSp() }, lineHeight = with(density) { (high * 1.08f).toSp() }, fontWeight = FontWeight.Light, fontFamily = MaterialTheme.typography.displayLarge.fontFamily).asWritten(),
                color = lerp(Color.White, accent, 0.25f).copy(alpha = 0.82f), maxLines = 1, softWrap = false,
            )
            Text(
                io.github.zahakj.tandem.Dates.text(now.time, io.github.zahakj.tandem.DateKind.Today),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = with(density) { (high * 0.17f).toSp() }, lineHeight = with(density) { (high * 0.24f).toSp() }).asWritten(), color = accent.copy(alpha = 0.65f), maxLines = 1, softWrap = false,
            )
        }
    }
}

/** The time as Tandem's clocks write it. */
private fun saverTime(d: Date): String = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, io.github.zahakj.tandem.Lang.locale).format(d)
