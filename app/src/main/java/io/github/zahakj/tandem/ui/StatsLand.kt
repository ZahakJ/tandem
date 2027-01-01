package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.WeakHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * The place Stats shows: a quiet sky in the color of the game played most, the ground, and the shape every mountain
 * and hill has. The range and The hills draw what they say into it.
 */

/** How far the ground reaches past the picture: to the page's [start] and [end], and [below] it. [deep] of it lies in the picture, under the feet. [lead] lights it. */
internal class Land(val start: Dp, val end: Dp, val below: Dp, val deep: Dp, val lead: Color = Color.Unspecified) {
    fun lit(c: Color) = Land(start, end, below, deep, c)
}

/** The sky behind the whole page, lighter toward the ground and where the picture stands. By night it has stars, but none where words stand: [bare] says where, 0 to 1 from the leading edge and the top. */
@Composable
internal fun StatsSky(lead: Color, modifier: Modifier = Modifier, side: Boolean = true, bare: (Float, Float) -> Boolean = { _, _ -> false }) {
    // Two still pictures, one fading over the other: the sky changes color without being painted again in every frame.
    var under by remember { mutableStateOf(lead) }
    var over by remember { mutableStateOf(lead) }
    val a = remember { Animatable(1f) }
    LaunchedEffect(lead) {
        if (lead == over) return@LaunchedEffect
        under = lerp(under, over, a.value); over = lead
        if (Motion.still) a.snapTo(1f) else { a.snapTo(0f); a.animateTo(1f, tween(420)) }
    }
    Box(modifier) {
        SkyPicture(under, side, bare) { if (a.value < 1f) 1f else 0f }
        SkyPicture(over, side, bare) { a.value }
    }
}

@Composable
private fun SkyPicture(c: Color, side: Boolean, bare: (Float, Float) -> Boolean, seen: () -> Float) {
    val deep = Palette.NightDeep.copy(alpha = 1f)
    val dark = Themes.live.dark
    val rtl = isRtl
    Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = seen() }.drawBehind {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(0f to deep, 0.45f to lerp(deep, c, if (dark) 0.27f else 0.06f), 1f to lerp(deep, c, if (dark) 0.6f else 0.18f)))
        val light = Offset(w * if (rtl) 0.36f else 0.64f, h * 0.36f)
        // On paper the light is nearly white, with only a breath of the color: more of it turns the paper to mud.
        val near = if (dark) lerp(c, Color.White, 0.4f).copy(alpha = 0.4f) else lerp(c, Color.White, 0.9f).copy(alpha = 0.62f)
        val out = if (dark) c else lerp(c, Color.White, 0.8f)
        drawCircle(Brush.radialGradient(0f to near, 0.45f to out.copy(alpha = if (dark) 0.17f else 0.34f), 0.75f to out.copy(alpha = if (dark) 0.035f else 0.08f), 1f to out.copy(alpha = 0f), center = light, radius = w * 0.44f), w * 0.44f, light)
        // The words stand on the quieter side.
        if (side) drawRect(Brush.horizontalGradient(listOf(deep.copy(alpha = 0.5f), deep.copy(alpha = 0f)), if (rtl) w else 0f, if (rtl) w * 0.58f else w * 0.42f))
        // The same few stars every time: a count of steps, no chance in it.
        if (dark) for (i in 0 until 60) {
            val x = (i * 7919 + 13) % 1000 / 1000f
            val y = (i * 5519 + 311) % 1000 / 1000f * 0.58f
            if (!bare(if (rtl) 1f - x else x, y)) drawCircle(Color.White, (0.7f + i % 3 * 0.45f) * density, Offset(x * w, y * h), alpha = 0.16f + i % 5 * 0.1f)
        }
    })
}

/** [groundColor], going over to another as slowly as the sky does. Read it while drawing. */
@Composable
internal fun groundLight(lead: Color): State<Color> = animateColorAsState(groundColor(lead), if (Motion.still) snap() else tween(420), label = "stats-ground")

/** [t] at [a] of its strength, its shadow too: words that come and go leave no smudge. */
internal fun DrawScope.fading(t: TextLayoutResult, color: Color, at: Offset, a: Float) {
    val s = t.layoutInput.style.shadow
    drawText(t, color, at, alpha = color.alpha * a, shadow = if (a >= 1f) s else s?.copy(color = s.color.copy(alpha = s.color.alpha * a)))
}

/** The sky at its brightest behind words over the mountains. */
@Composable
internal fun skyColor(lead: Color): Color = skyColor(lead, Themes.live.dark)
internal fun skyColor(lead: Color, dark: Boolean): Color = lerp(Palette.NightDeep.copy(alpha = 1f), if (lead == Color.Unspecified) Palette.Sky else lead, if (dark) 0.45f else 0.18f)

/** The ground's color at its line, touched by the light over it. */
@Composable
internal fun groundColor(lead: Color): Color {
    val deep = Palette.NightDeep.copy(alpha = 1f)
    val c = if (lead == Color.Unspecified) Palette.Sky else lead
    return if (Themes.live.dark) lerp(lerp(deep, c, 0.17f), Color.Black, 0.3f) else lerp(lerp(deep, c, 0.1f), Color.White, 0.55f)
}

/** How much lower than its line the ground lies at [x] of the picture: a long, low swell. */
private fun DrawScope.swell(x: Float): Float = (3.5f * sin(x / size.width * 5.2f + 0.7f)).dp.toPx()

/** The ground, over the feet of what stands on it. Its line swells about [base]; everything stands a little way into it. */
internal fun DrawScope.ground(land: Land, base: Float, c: Color, deep: Color, path: Path, rtl: Boolean) {
    val from = -(if (rtl) land.end else land.start).toPx()
    val to = size.width + (if (rtl) land.start else land.end).toPx()
    path.reset()
    val n = 28
    path.moveTo(from, size.height + land.below.toPx())
    for (i in 0..n) { val x = from + (to - from) * i / n; path.lineTo(x, base + swell(x)) }
    path.lineTo(to, size.height + land.below.toPx())
    path.close()
    drawPath(path, Brush.verticalGradient(listOf(c, lerp(c, deep, 0.65f)), base, size.height + land.below.toPx()))
}

/** Still, dark hills far off, [tall] of their height: what stands behind where little or nothing was played. */
internal fun DrawScope.farHills(land: Land, base: Float, lead: Color, deep: Color, path: Path, rtl: Boolean, tall: Float, alpha: Float) {
    if (alpha <= 0f) return
    val from = -(if (rtl) land.end else land.start).toPx()
    val w = size.width + (land.start + land.end).toPx()
    val high = base * 0.42f * tall
    val far = lerp(deep, lead, 0.24f)
    val near = lerp(deep, lead, 0.36f)
    fun hill(at: Float, wide: Float, k: Float, c: Color, seed: Int) {
        path.reset(); path.crag(from + w * (if (rtl) 1f - at else at), base, high * k, min(w, size.width * 1.6f) * wide, 10.dp.toPx(), seed)
        drawPath(path, Brush.verticalGradient(listOf(c, lerp(c, deep, 0.7f)), base - high, base), alpha = alpha)
    }
    hill(0.5f, 0.3f, 0.72f, far, 2); hill(0.86f, 0.34f, 1f, far, 5); hill(0.12f, 0.3f, 0.5f, far, 3)
    hill(0.68f, 0.26f, 0.5f, near, 1); hill(0.32f, 0.24f, 0.34f, near, 4)
}

/** A light on the ground, where a day was played. */
internal fun DrawScope.lamp(cx: Float, w: Float, base: Float, c: Color, alpha: Float) {
    val h = 2.5.dp.toPx()
    drawRoundRect(c, Offset(cx - w / 2, base + swell(cx) - h / 2), Size(w, h), CornerRadius(h / 2), alpha = alpha)
}

// Down each side of a mountain, from under its top: how far out, and how high still. Broad at the foot, never twice the same.
private val slopes = arrayOf(
    floatArrayOf(0.22f, 0.70f, 0.40f, 0.59f, 0.73f, 0.25f), floatArrayOf(0.26f, 0.65f, 0.48f, 0.55f, 0.79f, 0.20f),
    floatArrayOf(0.24f, 0.69f, 0.40f, 0.61f, 0.64f, 0.31f), floatArrayOf(0.30f, 0.66f, 0.45f, 0.45f, 0.62f, 0.37f, 0.84f, 0.13f),
)

/** How far from a bend its rounding begins, and from the top: just enough that neither is a point. */
private const val BEND = 0.12f
private const val TIP = 0.12f

/** A mountain's outline: its top at [cx], [high] over [base], reaching [half] to either side at the foot, and [into] the ground. */
internal fun Path.crag(cx: Float, base: Float, high: Float, half: Float, into: Float, seed: Int) {
    val l = slopes[Math.floorMod(seed, 4)]
    val r = slopes[Math.floorMod(seed / 4 + seed + 1, 4)]
    // Into the ground it goes on outward, so no edge stands upright where the ground lies lower.
    moveTo(cx - half - into * 1.6f, base + into)
    lineTo(cx - half, base)
    var px = cx - half; var py = base
    /** To the corner at [x], [y] and round it toward [nx], [ny]. */
    fun corner(x: Float, y: Float, nx: Float, ny: Float, k: Float) {
        lineTo(x + (px - x) * k, y + (py - y) * k)
        quadraticBezierTo(x, y, x + (nx - x) * k, y + (ny - y) * k)
        px = x; py = y
    }
    for (i in l.size - 2 downTo 0 step 2) {
        val nx = if (i == 0) cx else cx - half * l[i - 2]
        val ny = if (i == 0) base - high else base - high * l[i - 1]
        corner(cx - half * l[i], base - high * l[i + 1], nx, ny, BEND)
    }
    corner(cx, base - high, cx + half * r[0], base - high * r[1], TIP)
    for (i in 0 until r.size step 2) {
        val nx = if (i + 2 < r.size) cx + half * r[i + 2] else cx + half
        val ny = if (i + 2 < r.size) base - high * r[i + 3] else base
        corner(cx + half * r[i], base - high * r[i + 1], nx, ny, BEND)
    }
    lineTo(cx + half, base)
    lineTo(cx + half + into * 1.6f, base + into)
    close()
}

/** Half of how wide a mountain is at [up] of its height, of [half]. */
private fun girth(up: Float): Float = if (up < 0.55f) 1f - up / 0.55f * 0.55f else 0.45f * (1f - up) / 0.45f

/** The side of [crag] away from the light: its right one, from an uneven line down the middle. */
private fun Path.face(cx: Float, base: Float, high: Float, half: Float, into: Float, seed: Int) {
    val r = slopes[Math.floorMod(seed / 4 + seed + 1, 4)]
    moveTo(cx, base - high * 0.93f)
    lineTo(cx + half * 0.05f, base - high * 0.72f); lineTo(cx - half * 0.04f, base - high * 0.52f)
    lineTo(cx + half * 0.14f, base - high * 0.27f); lineTo(cx + half * 0.06f, base + into)
    lineTo(cx + half, base + into); lineTo(cx + half, base)
    for (i in r.size - 2 downTo 0 step 2) {
        val x = cx + half * r[i]; val y = base - high * r[i + 1]
        val ox = if (i + 2 < r.size) cx + half * r[i + 2] else cx + half
        val oy = if (i + 2 < r.size) base - high * r[i + 3] else base
        val ix = if (i > 0) cx + half * r[i - 2] else cx
        val iy = if (i > 0) base - high * r[i - 1] else base - high
        lineTo(x + (ox - x) * BEND, y + (oy - y) * BEND)
        quadraticBezierTo(x, y, x + (ix - x) * BEND, y + (iy - y) * BEND)
    }
    lineTo(cx + half * r[0] * TIP, base - high * (1f - (1f - r[1]) * TIP))
    close()
}

/**
 * A mountain as it stands at rest. [layers] from the foot up; with none it is only an outline in [edge], filled with
 * [deep]. [whole] is how high the tallest is and [snow] how much of its own height lies under snow.
 */
internal data class Peak(val seed: Int, val high: Float, val half: Float, val whole: Float, val layers: List<Stretch>, val deep: Color, val edge: Color, val snow: Float)

/**
 * The mountains as pictures, painted once and off the main thread: moving one is then only moving a picture. The ones
 * a press can lead to are painted while the page rests. One that is not there yet is drawn as it is.
 */
internal object Peaks {
    private const val KB = 48 * 1024
    /** While they move, and for the pages a press can lead to: a third of the memory, and nobody sees it. At rest each is painted whole. */
    const val MOVING = 0.6f

    /** [b] is the mountain at [scale] of its size: its middle is at [middle] and its foot at [foot], in the mountain's own size. */
    class Picture(val b: Bitmap, val scale: Float, val middle: Float, val foot: Float)

    private val main = Handler(Looper.getMainLooper())
    private val kept = object : LruCache<Peak, Picture>(KB) {
        override fun sizeOf(key: Peak, value: Picture) = value.b.allocationByteCount / 1024 + 1
        // Its memory goes now, not whenever the next clean-up comes. Only the main thread draws, and only what is kept.
        override fun entryRemoved(evicted: Boolean, key: Peak, old: Picture, new: Picture?) { main.post { old.b.recycle() } }
    }
    fun now(p: Peak): Picture? = kept.get(p)

    /** Counts the pages painted whole: what stands still is drawn again with them. */
    var whole by mutableIntStateOf(0)
    /** Only [these] stay. */
    fun keep(these: Set<Peak>) { for (p in kept.snapshot().keys) if (p !in these) kept.remove(p) }
    fun clear() = kept.evictAll()

    /** How far the picture reaches past the foot to either side, and over the top. */
    fun beside(d: Density) = with(d) { (10.dp.toPx() * 1.6f + 3.dp.toPx()) }

    /** Paints [all] at [scale] or better; with [exact] a better one gives way, for its memory. */
    suspend fun make(all: Collection<Peak>, d: Density, scale: Float = 1f, exact: Boolean = false) = withContext(Dispatchers.Default) {
        val paints = LandPaints()
        for (p in all) {
            ensureActive()
            if (p.high < 1f || kept.get(p).let { it != null && if (exact) it.scale == scale else it.scale >= scale }) continue
            val into = with(d) { 10.dp.toPx() }
            val w = ceil((p.half + beside(d)) * 2).toInt()
            val h = ceil(p.high + into + beside(d)).toInt()
            if (w > 4096 || h > 4096) continue
            val b = Bitmap.createBitmap(ceil(w * scale).toInt(), ceil(h * scale).toInt(), Bitmap.Config.ARGB_8888)
            CanvasDrawScope().draw(d, LayoutDirection.Ltr, Canvas(b.asImageBitmap()), Size(w.toFloat(), h.toFloat())) { scale(scale, Offset.Zero) { rise(paints, p, w / 2f, h - into, p.high, p.half, 1f) } }
            // In the graphics chip's memory alone, and there before the press that shows it.
            val done = b.onGpu()
            if (done !== b) b.recycle()
            ensureActive()
            kept.put(p, Picture(done, scale, w / 2f, h - into))
        }
    }
}

/** [m] with its middle at [cx], [high] high and [half] to either side for now. */
internal fun DrawScope.peak(p: LandPaints, m: Peak, cx: Float, base: Float, high: Float, half: Float, alpha: Float = 1f) {
    val b = Peaks.now(m) ?: return rise(p, m, cx, base, high, half, alpha)
    val kx = half / m.half
    val ky = high / m.high
    val left = cx - b.middle * kx
    val top = base - b.foot * ky
    // Its foot goes as far into the ground at any height.
    p.dst.set(left, top, left + b.b.width / b.scale * kx, base + b.b.height / b.scale - b.foot)
    p.picture.alpha = (255 * alpha).toInt()
    drawContext.canvas.nativeCanvas.drawBitmap(b.b, null, p.dst, p.picture)
}

/** How much of a mountain's height is under snow. */
internal const val SNOW = 0.21f

/** The snow on [crag]: down [part] of its height on both sides, with an uneven edge. Above the first bend, so its sides are straight. */
private fun Path.snow(cx: Float, base: Float, high: Float, half: Float, part: Float, seed: Int) {
    val l = slopes[Math.floorMod(seed, 4)]
    val r = slopes[Math.floorMod(seed / 4 + seed + 1, 4)]
    val wl = half * l[0] * part / (1f - l[1])
    val wr = half * r[0] * part / (1f - r[1])
    fun y(k: Float) = base - high * (1f - part * k)
    moveTo(cx - wl, y(1f))
    lineTo(cx - half * l[0] * TIP, base - high * (1f - (1f - l[1]) * TIP))
    quadraticBezierTo(cx, base - high, cx + half * r[0] * TIP, base - high * (1f - (1f - r[1]) * TIP))
    lineTo(cx + wr, y(1f)); lineTo(cx + wr * 0.52f, y(0.82f)); lineTo(cx + wr * 0.2f, y(1.05f))
    lineTo(cx - wl * 0.16f, y(0.66f)); lineTo(cx - wl * 0.48f, y(0.96f))
    close()
}

/** What the mountains are painted with, kept between frames. */
internal class LandPaints {
    val body = Path()
    val other = Path()
    val picture = Paint(Paint.FILTER_BITMAP_FLAG)
    val dst = RectF()
    private val art = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val place = Matrix()
    private val shaders = WeakHashMap<Bitmap, BitmapShader>()

    /** [b] as a paint, [k] times its size with its corner at [x], [y]. */
    fun art(b: Bitmap, k: Float, x: Float, y: Float, alpha: Float): Paint {
        val s = shaders.getOrPut(b) { BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        place.setScale(k, k); place.postTranslate(x, y)
        s.setLocalMatrix(place)
        art.shader = s
        art.alpha = (255 * alpha).toInt()
        return art
    }
}

/** One stretch of a mountain, up [to] a part of its height. [dim] is how far it steps back, 0 to 1. */
internal data class Stretch(val to: Float, val color: Color, val art: Bitmap?, val dim: Float = 0f)

/** The light on [c] at [down] from the top of the tallest (0) to the ground (1): lighter up there, darker at the foot. */
private fun lit(c: Color, down: Float, deep: Color): Color = when {
    down < 0.4f -> lerp(c, Color.White, 0.14f * (1f - down / 0.4f))
    down < 0.55f -> lerp(c, deep, 0.06f * (down - 0.4f) / 0.15f)
    else -> lerp(c, deep, 0.06f + 0.3f * ((down - 0.55f) / 0.45f).coerceAtMost(1f))
}

/**
 * A mountain of [layers], from the foot up. Nothing is cut out of a larger picture: each color and each game's art
 * fills the outline itself, which is what keeps a page full of them quick. [whole] is how high the tallest is.
 * It is [high] high and reaches [half] to either side of [cx], which on its way up is not yet what [m] says.
 */
private fun DrawScope.rise(p: LandPaints, m: Peak, cx: Float, base: Float, high: Float, half: Float, alpha: Float) {
    val layers = m.layers
    val seed = m.seed
    val whole = m.whole
    val deep = m.deep
    val into = 10.dp.toPx()
    val body = p.body
    body.reset(); body.crag(cx, base, high, half, into, seed)
    if (layers.isEmpty()) {
        drawPath(body, m.deep, alpha = 0.6f * alpha)
        drawPath(body, m.edge, alpha = alpha, style = Stroke(1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))))
        return
    }
    val stops = ArrayList<Pair<Float, Color>>(layers.size * 2 + 4)
    fun down(up: Float) = 1f - up * high / whole
    for (i in layers.indices.reversed()) {
        val l = layers[i]
        val from = if (i == 0) 0f else layers[i - 1].to
        val c = lerp(lerp(l.color, deep, 0.07f), deep, 0.6f * l.dim)
        stops += 1f - l.to to lit(c, down(l.to), deep)
        for (d in LIGHT) { val up = (1f - d) * whole / high; if (up > from && up < l.to) stops += 1f - up to lit(c, d, deep) }
        stops += 1f - from to lit(c, down(from), deep)
    }
    drawPath(body, Brush.verticalGradient(*stops.toTypedArray(), startY = base - high, endY = base), alpha = alpha)
    // The game's own picture where there is room to know it by, whole and as wide as the mountain is there.
    for ((i, l) in layers.withIndex()) {
        val b = l.art ?: continue
        val from = if (i == 0) 0f else layers[i - 1].to
        val h = high * (l.to - from)
        val roomy = ((min(h, half) - 16.dp.toPx()) / 14.dp.toPx()).coerceIn(0f, 1f)
        if (roomy <= 0f) continue
        val top = base - high * l.to
        val wide = half * 2 * girth(from) * 1.06f
        val k = max(wide / b.width, h / b.height)
        val c = lit(Color.White, down((from + l.to) / 2), deep)
        val paint = p.art(b, k, cx - b.width * k / 2, top + (h - b.height * k) / 2, 0.7f * roomy * (1f - 0.6f * l.dim) * alpha)
        // The light of the page on the picture too.
        paint.colorFilter = PorterDuffColorFilter(c.toArgb(), PorterDuff.Mode.MULTIPLY)
        clipRect(cx - half, top, cx + half, if (i == 0) base + into else base - high * from) { drawContext.canvas.nativeCanvas.drawPath(body.asAndroidPath(), paint) }
    }
    p.other.reset(); p.other.face(cx, base, high, half, into, seed)
    drawPath(p.other, deep, alpha = 0.2f * alpha)
    // Where one game ends and the next begins.
    for ((i, l) in layers.withIndex()) {
        if (l.to > 0.999f || high * (l.to - if (i == 0) 0f else layers[i - 1].to) <= 3.dp.toPx()) continue
        val y = base - high * l.to
        clipRect(cx - half, y, cx + half, y + 1.6.dp.toPx()) { drawPath(body, lerp(l.color, Color.White, 0.25f), alpha = (1f - 0.6f * l.dim) * alpha) }
    }
    if (high > 40.dp.toPx()) { p.other.reset(); p.other.snow(cx, base, high, half, m.snow, seed); drawPath(p.other, Color.White, alpha = 0.92f * (1f - 0.6f * layers.last().dim) * alpha) }
    drawPath(body, m.edge, alpha = 0.5f * alpha, style = Stroke(1.4.dp.toPx()))
}

private val LIGHT = floatArrayOf(0.4f, 0.55f)
