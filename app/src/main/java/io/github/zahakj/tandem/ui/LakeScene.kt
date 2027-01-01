package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * Lantern lake: a lake among hills at the hour it is, paper lanterns with the player's covers going up from its shore,
 * and their light on the water, which goes on in the bottom screen. What is painted is in LakeArt, where each lantern
 * goes in LakeWays; here everything is put in its place, twenty times a second.
 */

/** Where the shore is on the top screen: with a screen below only the far water is on it. */
private const val SHORE = 0.9f
private const val SHORE_ALONE = 0.72f
/** The top screen's sky, as the bottom screen knows it (dp), and how much larger things are there. */
private const val SKY_W = 832f
private const val SKY_H = 468f * SHORE
private const val NEARER = 1.1f
/** How deep the lake is, in heights of its sky. */
private const val DEEP = 1.3f

@Composable
private fun rememberSky(): SkyAt {
    val now = saverNow()
    return remember(now) {
        val c = Calendar.getInstance().apply { time = now }
        SkyAt.at(c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f)
    }
}

private fun moonlight(sky: SkyAt): Float = if (sky.moon < 0) 0f else ((sky.night - SkyAt.DARK) / 0.4f).coerceIn(0f, 1f)

/** The run's lanterns for a sky of [w] x [h] dp, the same ones for both screens. */
@Composable
private fun rememberWays(run: SaverRun, w: Float, h: Float): LakeWays {
    val pace = if (Store.settings.reduceMotion) 0.5f else 1f
    val sample = LocalSaverSample.current
    return remember(run, w, h, pace) {
        run.lake("$w $h $pace") {
            val at = run.ms()
            val hour = Calendar.getInstance().apply { timeInMillis = if (sample) SampleTime.date.time else WallClock.now() }.let { it.get(Calendar.HOUR_OF_DAY) + it.get(Calendar.MINUTE) / 60f + it.get(Calendar.SECOND) / 3_600f }
            LakeWays(w, h, run.covers.map { it.tall }, run.covers.map { it.title.ifEmpty { it.cover!!.path } }, pace) { ms ->
                // What stands in the sky by then, also when the sun rises or sets on the way.
                LakeWays.light(hour + (ms - at) / 3_600_000f, ms, w, h)
            }
        }
    }
}

/** The lanterns up now or in the next seconds. Their ways are found beside the frames, which only read what is there. */
@Composable
private fun up(ways: LakeWays, t: State<Long>): State<List<Floating>> = key(ways) {
    produceState(emptyList()) {
        snapshotFlow { t.value / 1_000 }.conflate().collect { s -> value = withContext(saverPlans) { ways.shown(s * 1_000) } }
    }
}

/** How much of the first lanterns is there, 0..1: they come up together, softly, whenever their ways are ready. */
@Composable
private fun coming(ways: LakeWays, ready: Boolean): State<Float> = key(ways) {
    val come = remember { Animatable(0f) }
    LaunchedEffect(ready) { if (ready) come.animateTo(1f, tween(900)) }
    come.asState()
}

/** A picture painted on another thread; the one before stays until it is there. */
@Composable
private fun painted(vararg keys: Any?, paint: () -> Bitmap): State<Bitmap?> =
    produceState<Bitmap?>(null, *keys) { value = withContext(Dispatchers.Default) { paint() } }

/** The top screen, or the only one with [alone]. */
@Composable
internal fun LakeScene(run: SaverRun, t: State<Long>, alone: Boolean) {
    val sky = rememberSky()
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val u = LocalDensity.current.density
        val shore = if (alone) SHORE_ALONE else SHORE
        val wide = constraints.maxWidth.toFloat()
        val high = constraints.maxHeight * shore
        val ways = if (alone) rememberWays(run, maxWidth.value, maxHeight.value * shore) else rememberWays(run, SKY_W, SKY_H)
        val floating by up(ways, t)
        val come by coming(ways, floating.isNotEmpty())
        // On two screens the ways are for a sky of a set size; this one may be a little wider or higher.
        val kx = if (alone) u else wide / SKY_W
        val ky = if (alone) u else high / SKY_H
        // The hills and the clouds take the new light every few minutes; the sky behind them every minute.
        val step = remember(sky) { sky.colors.map { it.toArgb() shr 2 and 0x3F3F3F } }
        val land by painted(wide, high, step) { LakeArt.land(sky, wide, high, u) }
        val haze by painted(wide, high, step) { LakeArt.haze(sky, wide, high) }
        val lake = rememberLake(constraints.maxWidth, (constraints.maxHeight - high).toInt() + 1, 0f, if (alone) constraints.maxHeight - high else high * DEEP)
        val lit = LakeArt.lit(sky)
        val small = remember(lit) { LakeArt.lantern(48, null, lit) }
        val brush = remember { LakeArt.Brush() }
        val stars = remember(wide, high) { Stars(wide, high, u) }

        Spacer(Modifier.fillMaxSize().drawWithCache {
            val s = sky.colors
            val air = Brush.verticalGradient(0f to s[0], 0.32f to s[1], 0.58f to s[2], 0.82f to s[3], 1f to s[4], endY = high)
            onDrawBehind { drawRect(air) }
        })
        Canvas(Modifier.fillMaxSize()) {
            val ms = t.value
            drawIntoCanvas { on ->
                val c = on.nativeCanvas
                haze?.let { brush.picture(c, it, wide / 2, high / 2, wide) }
                // None behind the clock, where they would be dots between its letters.
                c.save()
                val left = wide * 0.05f + SaverCare.lakeClockX(ms) * u; val top = size.height * 0.07f + SaverCare.lakeClockY(ms) * u
                c.clipOutRect(left - 4 * u, top, left + wide * 0.24f, top + 68 * u)
                stars.draw(c, sky, ms, brush)
                c.restore()
                drawLight(c, brush, sky, ms, wide, high, u)
                land?.let { brush.picture(c, it, wide / 2 + wide * LakeArt.SPARE * 0.9f * SaverCare.sway(ms, 240_000), high - it.height / 2f, it.width.toFloat()) }
                // Mist going by in front of the hills.
                for (k in 0..2) {
                    val x = ((k * 0.43f + ms / (900_000f + k * 200_000f)) % 1.6f - 0.3f) * wide
                    brush.dab(c, x, high * (0.93f + 0.02f * k), wide * 0.3f, high * 0.035f, lerp(sky.colors[4], Color.White, 0.1f), 0.2f, BlendMode.SRC_OVER)
                }
                c.save()
                c.translate(0f, high)
                val k = if (alone) (size.height - high) / high else 1f
                lake.draw(c, brush, sky, ms, floating, come, { it * kx }, { it * ky * k }, u, light(sky, ms, wide, high)?.let { it.x to (high - it.y) * k }, wide)
                c.restore()
                for (d in floating) {
                    val seen = d.seen(ms) * come
                    if (seen <= 0f) continue
                    val x = d.x(ms) * kx; val y = high - d.y(ms) * ky; val s = d.wide(ms) * u
                    val f = d.flicker(ms) * lit * seen
                    if (d.near) {
                        brush.dab(c, x, y + s * 0.1f, s * 1.9f, s * 1.9f, Color(0xFFFF7A28), 0.28f * f)
                        brush.dab(c, x, y + s * 0.35f, s * 1.05f, s * 1.05f, Color(0xFFFFA048), 0.3f * f)
                    } else {
                        brush.dab(c, x, y, s * 2.4f, s * 2.4f, Color(0xFFFF8A30), 0.42f * f)
                        brush.picture(c, small, x, y, s * (1f + 2 * LakeArt.MARGIN), seen * (0.75f + 0.25f * lit))
                        brush.dab(c, x, y + s * 0.3f, s * 0.55f, s * 0.5f, Color(0xFFFFF0BC), 0.9f * f)
                    }
                }
            }
        }
        val near = remember(floating) { floating.filter { it.near } }
        for (d in near) key(ways, d.id) { Lantern(run, d, t, lit, kx, ky, high) { come } }
        if (lit > 0.05f) Canvas(Modifier.fillMaxSize()) {
            val ms = t.value
            drawIntoCanvas { on ->
                val c = on.nativeCanvas
                for (d in floating) if (d.near) {
                    val s = d.wide(ms) * u
                    val a = d.tilt(ms) * PI.toFloat() / 180f
                    val reach = s * d.tall / 2
                    val x = d.x(ms) * kx - sin(a) * reach; val y = high - d.y(ms) * ky + cos(a) * reach
                    val f = d.flicker(ms)
                    brush.dab(c, x, y, s * 0.24f, s * 0.24f, Color(0xFFFFC060), 0.75f * lit * f * d.seen(ms) * come)
                    brush.picture(c, LakeArt.flame, x, y - s * 0.055f * f, s * 0.12f * (2f - f), lit * d.seen(ms) * come)
                }
            }
        }
        if (alone) Boat(t, sky, maxHeight * 0.17f, Modifier.align(Alignment.BottomCenter).offset(x = maxWidth * 0.08f, y = -maxHeight * 0.025f))
        LakeClock(Modifier.align(Alignment.TopStart).padding(horizontal = maxWidth * 0.05f, vertical = maxHeight * 0.07f).widthIn(max = maxWidth * 0.24f), t)
    }
}

/** The bottom screen: the near water, with the light of everything over it, and Pip asleep in a boat. */
@Composable
internal fun WaterScene(run: SaverRun, t: State<Long>) {
    val sky = rememberSky()
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val u = LocalDensity.current.density * NEARER
        val ways = rememberWays(run, SKY_W, SKY_H)
        val floating by up(ways, t)
        val come by coming(ways, floating.isNotEmpty())
        val wide = constraints.maxWidth.toFloat()
        // What the top screen shows of it, and the frame between the two.
        val from = (468f - SKY_H + 8f) * u
        val lake = rememberLake(constraints.maxWidth, constraints.maxHeight, from, SKY_H * DEEP * u)
        val brush = remember { LakeArt.Brush() }
        Canvas(Modifier.fillMaxSize()) {
            val ms = t.value
            val light = light(sky, ms, SKY_W, SKY_H)?.let { wide / 2 + (it.x - SKY_W / 2) * u to (SKY_H - it.y) * u }
            drawIntoCanvas { lake.draw(it.nativeCanvas, brush, sky, ms, floating, come, { x -> wide / 2 + (x - SKY_W / 2) * u }, { y -> y * u }, u, light, SKY_W * u) }
        }
        Boat(t, sky, maxHeight * 0.24f, Modifier.align(Alignment.Center).offset(y = maxHeight * 0.19f))
    }
}

/** A lantern with its game's cover. It is painted for the light there is when it goes up. */
@Composable
private fun Lantern(run: SaverRun, d: Floating, t: State<Long>, lit: Float, kx: Float, ky: Float, shore: Float, come: () -> Float) {
    val step = remember(d) { (lit * 4 + 0.5f).toInt() / 4f }
    val px = tilePx(d.size.dp).coerceAtMost(320)
    val wide = d.size * (1 + 2 * LakeArt.MARGIN)
    val high = d.size * (d.tall + 0.065f + 2 * LakeArt.MARGIN)
    val middle = d.size * (LakeArt.MARGIN + d.tall / 2)
    val at = Modifier.size(wide.dp, high.dp).graphicsLayer {
        val ms = t.value
        translationX = d.x(ms) * kx - size.width / 2
        translationY = shore - d.y(ms) * ky - middle.dp.toPx()
        transformOrigin = TransformOrigin(0.5f, middle / high)
        rotationZ = d.tilt(ms)
        scaleX = d.wide(ms) / d.size; scaleY = scaleX
        alpha = d.seen(ms) * come()
    }
    val cover = run.covers.getOrNull(d.game)?.cover
    if (cover == null) Image(remember(px, step) { LakeArt.lantern(px, null, step).asImageBitmap() }, null, at, contentScale = ContentScale.Fit, alignment = Alignment.TopCenter)
    else {
        val context = LocalContext.current
        val stamp = Images.stampOf(cover.path)
        val request = remember(cover, px, step, stamp) {
            ImageRequest.Builder(context).data(cover).size(px).allowHardware(false).transformations(LakeArt.Print(px, step, stamp)).crossfade(false).build()
        }
        AsyncImage(request, null, at, contentScale = ContentScale.Fit, alignment = Alignment.TopCenter)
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

// --- the sky ---------------------------------------------------------------------------------------------------

/** Where the sun or the moon is, on a sky of [w] x [h]; null while neither is seen. */
private fun light(sky: SkyAt, ms: Long, w: Float, h: Float): Offset? = when {
    sky.sun >= 0 -> Offset(w * SaverCare.lightX(sky.sun, ms), h * SaverCare.lightY(sky.sun, ms))
    moonlight(sky) > 0f -> Offset(w * SaverCare.lightX(sky.moon, ms), h * SaverCare.lightY(sky.moon, ms))
    else -> null
}

private fun sunColor(sky: SkyAt) = lerp(Color(0xFFFFF6DC), Color(0xFFFFB060), (sky.night * 2.4f).coerceAtMost(1f))

private fun drawLight(c: android.graphics.Canvas, brush: LakeArt.Brush, sky: SkyAt, ms: Long, w: Float, h: Float, u: Float) {
    val at = light(sky, ms, w, h) ?: return
    if (sky.sun >= 0) {
        val color = sunColor(sky)
        brush.dab(c, at.x, at.y, 230 * u, 230 * u, color, 0.5f, BlendMode.SCREEN)
        brush.dab(c, at.x, at.y, 80 * u, 80 * u, color, 0.75f, BlendMode.SCREEN)
        sun.color = lerp(color, Color.White, 0.55f).toArgb()
        c.drawCircle(at.x, at.y, 19 * u, sun)
    } else {
        val shows = moonlight(sky)
        brush.dab(c, at.x, at.y, 190 * u, 190 * u, Color(0xFF9FB4E0), 0.3f * shows, BlendMode.SCREEN)
        brush.dab(c, at.x, at.y, 58 * u, 58 * u, Color(0xFFFFF2D0), 0.55f * shows, BlendMode.SCREEN)
        brush.picture(c, LakeArt.moon, at.x, at.y, 40 * u, shows)
    }
}

private val sun = Paint(Paint.ANTI_ALIAS_FLAG)

/** The stars of a sky of [w] x [h], in a few groups that each twinkle together, and some bright ones with a glow. */
private class Stars(private val w: Float, private val h: Float, private val u: Float) {
    private class Group(val at: FloatArray, val wide: Float, val beat: Int, val color: Int)
    private val r = Random(41)
    private fun place(n: Int) = FloatArray(n * 2).also { for (i in 0 until n) { it[2 * i] = r.nextFloat() * w; val y = r.nextFloat(); it[2 * i + 1] = y * (0.6f + 0.4f * y) * h * 0.86f } }
    private val groups = listOf(
        Group(place(70), 0.8f, 5_300, -0x1), Group(place(60), 0.9f, 7_100, 0xFFCFE0FF.toInt()), Group(place(50), 1.2f, 6_100, 0xFFFFE6C8.toInt()),
        Group(place(40), 1.5f, 8_300, -0x1), Group(place(24), 2f, 4_700, 0xFFDCE8FF.toInt()),
    )
    private val bright = place(9)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    fun draw(c: android.graphics.Canvas, sky: SkyAt, ms: Long, brush: LakeArt.Brush) {
        val a = ((sky.night - 0.25f) * 1.3f).coerceIn(0f, 1f)
        if (a <= 0f) return
        // The sky turns: slowly enough not to be seen, never standing still. What leaves on one side comes in on the other.
        val turned = ms / 2_400_000f % 1f * w
        for (side in 0..1) {
            c.save()
            c.translate(turned - side * w, 0f)
            c.clipRect(0f, 0f, w, h)
            for ((i, g) in groups.withIndex()) {
                paint.color = g.color
                paint.alpha = (255 * a * (0.5f + 0.09f * i + 0.13f * SaverCare.sway(ms, g.beat, i * 0.2f))).toInt()
                paint.strokeWidth = g.wide * u
                c.drawPoints(g.at, paint)
            }
            for (i in 0 until bright.size / 2) {
                val beat = 0.75f + 0.25f * SaverCare.sway(ms, 3_900 + i * 700, i * 0.13f)
                brush.dab(c, bright[2 * i], bright[2 * i + 1], 6 * u, 6 * u, Color(0xFFBFD4FF), 0.5f * a * beat)
                brush.dab(c, bright[2 * i], bright[2 * i + 1], 1.9f * u, 1.9f * u, Color.White, a * beat)
            }
            c.restore()
        }
    }
}

// --- the water -------------------------------------------------------------------------------------------------

@Composable
private fun rememberLake(w: Int, h: Int, from: Float, all: Float): Lake {
    // Painted half as large: ripples are soft. The ways of light are made with them, beside the frames.
    val one by painted(w, h, from, all) { LakeArt.lanternWay; LakeArt.lightWay; LakeArt.ripples((w / 2).coerceAtLeast(1), (h / 2).coerceAtLeast(1), from / 2, all / 2, 1) }
    val two by painted(w, h, from, all) { LakeArt.ripples((w / 2).coerceAtLeast(1), (h / 2).coerceAtLeast(1), from / 2, all / 2, 2) }
    return remember(w, h, from, all) { Lake(w.toFloat(), h.toFloat(), from, all, { one }, { two }) }
}

/** A piece of the lake [w] x [h] px, [from] below the shore, on a lake [all] deep. */
private class Lake(private val w: Float, private val h: Float, private val from: Float, private val all: Float, private val one: () -> Bitmap?, private val two: () -> Bitmap?) {
    private val water = Paint()
    private val hills = Paint()
    private val edge = Paint()
    private val ripple = Paint(Paint.FILTER_BITMAP_FLAG)
    private val screen = Paint().apply { blendMode = BlendMode.SCREEN }
    private val cut = Paint().apply { blendMode = BlendMode.DST_IN }
    private val to = RectF()
    private var painted: SkyAt? = null

    private fun paint(sky: SkyAt, u: Float) {
        if (painted === sky) return
        painted = sky
        val s = sky.colors
        val deep = lerp(Color(0xFF0E3550), Color(0xFF02060F), (sky.night * 1.1f).coerceAtMost(1f))
        fun shade(vararg stops: Pair<Float, Color>, until: Float) = LinearGradient(0f, -from, 0f, until - from, IntArray(stops.size) { stops[it].second.toArgb() }, FloatArray(stops.size) { stops[it].first }, Shader.TileMode.CLAMP)
        water.shader = shade(0f to lerp(lerp(s[4], s[3], 0.6f), deep, 0.2f), 0.1f to lerp(s[3], deep, 0.26f), 0.32f to lerp(s[2], deep, 0.4f), 0.65f to lerp(s[1], deep, 0.5f), 1f to lerp(s[0], deep, 0.62f), until = all)
        val dark = lerp(lerp(s[3], s[2], 0.5f), deep, 0.55f)
        hills.shader = shade(0f to dark.copy(alpha = 0.7f), 0.35f to dark.copy(alpha = 0.34f), 1f to dark.copy(alpha = 0f), until = all * 0.2f)
        // Mist on the far edge.
        edge.shader = shade(0f to lerp(s[4], Color.White, 0.15f).copy(alpha = 0.5f), 1f to s[4].copy(alpha = 0f), until = 9 * u)
    }

    /** The ripples, two pictures of them taking turns while they run on, so the water lives and never jumps. */
    private fun ripples(c: android.graphics.Canvas, ms: Long, u: Float, color: Int, strong: Float) {
        for (k in 0..1) {
            val b = (if (k == 0) one() else two()) ?: continue
            val p = ((ms % RUN).toFloat() / RUN + k * 0.5f) % 1f
            val way = sin(p * PI.toFloat())
            ripple.color = color
            ripple.alpha = (strong * way * way * 255).toInt()
            ripple.blendMode = BlendMode.PLUS
            val x = 9 * u * SaverCare.sway(ms, 23_000, k * 0.37f); val y = 5 * u * (p - 0.5f)
            // A little larger than the piece, for it moves.
            to.set(x - 12 * u, y - 3 * u, x + w + 12 * u, y + h + 3 * u)
            c.drawBitmap(b, null, to, ripple)
        }
    }

    fun draw(c: android.graphics.Canvas, brush: LakeArt.Brush, sky: SkyAt, ms: Long, lanterns: List<Floating>, come: Float, x: (Float) -> Float, deep: (Float) -> Float, u: Float, light: Pair<Float, Float>?, shoreWide: Float) {
        paint(sky, u)
        val lit = LakeArt.lit(sky)
        c.save()
        c.clipRect(0f, 0f, w, h)
        c.drawRect(0f, 0f, w, h, water)
        if (from < all * 0.2f) c.drawRect(0f, 0f, w, h, hills)
        ripples(c, ms, u, lerp(lerp(sky.colors[3], sky.colors[2], 0.4f), Color.White, 0.12f).toArgb(), if (from == 0f) 0.24f else 0.15f)
        fun lights(wide: Float, strong: Float, blend: BlendMode) {
            fun dab(px: Float, py: Float, rx: Float, ry: Float, color: Color, a: Float) { val y = py - from; if (y + ry > 0f && y - ry < h && px + rx > 0f && px - rx < w) brush.dab(c, px, y, rx, ry, color, a, blend) }
            fun way(way: LakeArt.Way, px: Float, y0: Float, y1: Float, rx: Float, color: Color, a: Float) { if (y1 > from && y0 - from < h && px + rx > 0f && px - rx < w) brush.way(c, way, px, y0 - from, y1 - from, rx, color, a, blend) }
            light?.let { (lx, d) ->
                val color = if (sky.sun >= 0) lerp(Color(0xFFFFF0CC), Color(0xFFFFA95C), (sky.night * 2.4f).coerceAtMost(1f)) else Color(0xFFF4EED8)
                val shows = if (sky.sun >= 0) 1f else moonlight(sky)
                way(LakeArt.lightWay, lx, -d * 0.169f, d * 1.519f, 50 * wide * u, color, strong * shows)
            }
            for (l in lanterns) {
                val seen = l.shine(ms) * come
                if (seen <= 0f) continue
                val px = x(l.x(ms)); val d = deep(l.y(ms)); val s = l.wide(ms) * u
                if (l.near) {
                    if (lit > 0.05f) {
                        val f = lit * strong * seen * l.flicker(ms)
                        val over = (d * 0.75f + 2 * (d * 0.11f + s * 0.25f)) / 2
                        way(LakeArt.lanternWay, px, d * 0.825f - over, d * 0.825f + over, s * 0.74f * wide, Color(1f, 0.61f, 0.2f), f)
                        dab(px, d, s * 0.62f * wide, s * 0.95f, Color(0xFFFFB860), 0.75f * f)
                    }
                    // By day their paper lies on the water.
                    if (lit < 1f) dab(px, d, s * 0.55f, s * 0.75f, Color.White, 0.3f * (1f - lit) * strong * seen)
                } else if (lit > 0.05f) dab(px, d, s * 0.8f * wide, s * 1.9f, Color(0xFFFF9A40), 0.6f * lit * strong * seen * l.flicker(ms))
            }
            if (lit > 0.05f && from < 40 * u) for ((at, _) in LakeArt.houses) dab((w - shoreWide) / 2 + (at + 0.005f) * shoreWide, 8 * u, 4 * u, 20 * u, Color(0xFFFFB050), 0.5f * lit * strong)
        }
        if (one() == null) { c.restore(); return }
        // Their light softly, and again broken up by the ripples.
        lights(1.25f, 0.22f, BlendMode.PLUS)
        val all = c.saveLayer(0f, 0f, w, h, screen)
        // One over the other and not added up: warm light stays warm where it is brightest.
        lights(1.5f, 1.25f, BlendMode.SRC_OVER)
        val mask = c.saveLayer(0f, 0f, w, h, cut)
        ripples(c, ms, u, -0x1000000, 1f)
        c.restoreToCount(mask)
        c.restoreToCount(all)
        if (from == 0f) c.drawRect(0f, 0f, w, h, edge)
        c.restore()
    }

    private companion object { const val RUN = 9_000L }
}

// --- the boat --------------------------------------------------------------------------------------------------

/** Pip asleep in a rowing boat, in the light of the paper lantern at its bow, [tall] with Pip in it. */
@Composable
private fun Boat(t: State<Long>, sky: SkyAt, tall: Dp, modifier: Modifier) {
    val lit = LakeArt.lit(sky)
    val wood = lerp(Color(0xFF9A5E3A), Color(0xFF2C1A26), sky.night * 0.62f)
    val lamp = remember(lit) { LakeArt.lantern(64, null, lit) }
    val brush = remember { LakeArt.Brush() }
    Box(
        modifier.size(tall * 2f, tall * 1.25f).graphicsLayer {
            translationX = tall.toPx() * 0.9f * SaverCare.sway(t.value, 150_000)
            translationY = tall.toPx() * (0.02f * SaverCare.sway(t.value, 6_100) + 0.08f * SaverCare.sway(t.value, 310_000))
            rotationZ = 1.6f * SaverCare.sway(t.value, 7_300, 0.2f)
            transformOrigin = TransformOrigin(0.5f, 0.9f)
        },
    ) {
        Canvas(Modifier.fillMaxSize()) { boatBehind(tall.toPx(), wood, brush) }
        // The real Pip, with the night on it and the lamp's light on the side to the bow.
        Box(
            Modifier.align(Alignment.TopCenter).offset(x = -tall * 0.12f, y = tall * 0.2f)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(Color(0xFF0A1230).copy(alpha = 0.34f * sky.night), blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop)
                    drawRect(Brush.horizontalGradient(0.25f to Color(0xFFFFA04A).copy(alpha = 0f), 1f to Color(0xFFFFA04A).copy(alpha = 0.42f * lit)), blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop)
                },
        ) { Pip(tall * 0.72f, mood = 2, bounce = false) }
        Canvas(Modifier.fillMaxSize()) { boatBefore(tall.toPx(), wood, lit, lamp, brush, t.value) }
        for (k in 0 until 3) Text(
            "z", Modifier.align(Alignment.TopCenter).offset(x = tall * 0.18f, y = tall * 0.16f).graphicsLayer { // tx-ok: a sleeping z, a picture
                val p = ((t.value % 4_200) / 4_200f + k / 3f) % 1f
                translationX = tall.toPx() * (0.1f + 0.24f * p); translationY = -tall.toPx() * 0.5f * p
                alpha = (1f - p) * (p / 0.15f).coerceIn(0f, 1f); scaleX = 0.6f + 0.7f * p; scaleY = scaleX
            },
            style = MaterialTheme.typography.titleLarge, color = Color.White.copy(alpha = 0.85f),
        )
    }
}

/** The rim nearer to us, from the stern to the bow. The boat's keel is at 1.1 [t] down, its middle in the middle. */
private fun rim(w: Float, t: Float, x: Float, y: Float) = Path().apply {
    moveTo(x - w * 0.5f, y - t * 0.36f); quadraticTo(x - w * 0.2f, y - t * 0.2f, x, y - t * 0.2f); quadraticTo(x + w * 0.2f, y - t * 0.2f, x + w * 0.5f, y - t * 0.4f)
}

private fun DrawScope.boatBehind(t: Float, wood: Color, brush: LakeArt.Brush) {
    val w = t * 1.9f; val x = center.x; val y = t * 1.1f
    // Its own dark on the water.
    drawIntoCanvas { brush.dab(it.nativeCanvas, x, y + t * 0.04f, w * 0.56f, t * 0.2f, lerp(wood, Color.Black, 0.75f), 0.85f, BlendMode.SRC_OVER) }
    drawPath(Path().apply {
        moveTo(x - w * 0.5f, y - t * 0.36f); quadraticTo(x, y - t * 0.36f, x + w * 0.5f, y - t * 0.4f); quadraticTo(x, y - t * 0.08f, x - w * 0.5f, y - t * 0.36f); close()
    }, lerp(wood, Color.Black, 0.55f))
}

private fun DrawScope.boatBefore(t: Float, wood: Color, lit: Float, lamp: Bitmap, brush: LakeArt.Brush, ms: Long) {
    val w = t * 1.9f; val x = center.x; val y = t * 1.1f
    val hull = rim(w, t, x, y).apply {
        quadraticTo(x + w * 0.42f, y - t * 0.02f, x + w * 0.24f, y + t * 0.04f); quadraticTo(x, y + t * 0.09f, x - w * 0.24f, y + t * 0.04f); quadraticTo(x - w * 0.42f, y - t * 0.02f, x - w * 0.5f, y - t * 0.36f); close()
    }
    drawPath(hull, Brush.verticalGradient(listOf(lerp(wood, Color.White, 0.12f), lerp(wood, Color.Black, 0.5f)), startY = y - t * 0.3f, endY = y + t * 0.08f))
    val flicker = 1f + 0.05f * SaverCare.sway(ms, 1_700) + 0.04f * SaverCare.sway(ms, 3_100, 0.3f)
    clipPath(hull) {
        for (k in 1..3) drawPath(Path().apply { moveTo(x - w * 0.5f, y - t * (0.36f - 0.085f * k)); quadraticTo(x, y - t * (0.06f - 0.05f * k), x + w * 0.5f, y - t * (0.4f - 0.085f * k)) }, Color.Black.copy(alpha = 0.32f), style = Stroke(t * 0.012f))
        drawIntoCanvas { brush.dab(it.nativeCanvas, x + w * 0.42f, y - t * 0.42f, t * 0.62f, t * 0.5f, Color(0xFFFF9A40), 0.6f * lit * flicker, BlendMode.SCREEN) }
    }
    drawPath(rim(w, t, x, y), lerp(wood, Color.White, 0.34f), style = Stroke(t * 0.035f, cap = StrokeCap.Round))
    // The bow's lantern on its bent pole.
    drawPath(Path().apply { moveTo(x + w * 0.43f, y - t * 0.33f); quadraticTo(x + w * 0.45f, y - t * 0.8f, x + w * 0.4f, y - t * 0.82f); quadraticTo(x + w * 0.36f, y - t * 0.83f, x + w * 0.35f, y - t * 0.76f) }, lerp(wood, Color.White, 0.15f), style = Stroke(t * 0.02f, cap = StrokeCap.Round))
    drawIntoCanvas {
        val c = it.nativeCanvas
        brush.dab(c, x + w * 0.35f, y - t * 0.64f, t * 0.55f, t * 0.55f, Color(0xFFFF8A30), 0.45f * lit * flicker)
        c.save()
        c.rotate(3f * SaverCare.sway(ms, 5_300), x + w * 0.35f, y - t * 0.76f)
        brush.picture(c, lamp, x + w * 0.35f, y - t * 0.76f + t * 0.1f * lamp.height / lamp.width, t * 0.2f)
        c.restore()
    }
}
