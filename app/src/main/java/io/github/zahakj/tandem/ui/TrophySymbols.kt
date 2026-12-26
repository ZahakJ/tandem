package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.data.Feat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * What a trophy looks like: a symbol of its own for each of Tandem's, drawn here from plain shapes, on a medal in
 * its metal; and the light a trophy stands in on its page. Everything is drawn, nothing is a picture file, and
 * nothing here moves: a medal or a light is drawn again only when what it shows changes.
 */

/** Draws in a square of side [s] at [o], in fractions of the side, so a symbol reads the same at any size. */
private class Stamp(val d: DrawScope, val o: Offset, val s: Float, val ink: Color) {
    fun p(x: Float, y: Float) = Offset(o.x + x * s, o.y + y * s)
    fun Path.m(x: Float, y: Float) = p(x, y).let { moveTo(it.x, it.y) }
    fun Path.l(x: Float, y: Float) = p(x, y).let { lineTo(it.x, it.y) }
    fun Path.c(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        val a = p(x1, y1); val b = p(x2, y2); val e = p(x3, y3)
        cubicTo(a.x, a.y, b.x, b.y, e.x, e.y)
    }

    /** A filled outline; its corners are a little round, as on a stamped medal. */
    fun fill(build: Path.() -> Unit) {
        val path = Path().apply(build)
        d.drawPath(path, ink)
        d.drawPath(path, ink, style = Stroke(s * 0.045f, join = StrokeJoin.Round))
    }

    fun poly(vararg v: Float) = fill { for (i in v.indices step 2) if (i == 0) m(v[0], v[1]) else l(v[i], v[i + 1]); close() }
    fun dot(x: Float, y: Float, r: Float) = d.drawCircle(ink, r * s, p(x, y))
    fun ring(x: Float, y: Float, r: Float, w: Float = 0.08f) = d.drawCircle(ink, r * s, p(x, y), style = Stroke(w * s))
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 0.08f) = d.drawLine(ink, p(x1, y1), p(x2, y2), w * s, StrokeCap.Round)
    fun box(x: Float, y: Float, w: Float, h: Float, r: Float = 0.04f, stroke: Float = 0f) =
        d.drawRoundRect(ink, p(x, y), Size(w * s, h * s), CornerRadius(r * s), style = if (stroke > 0f) Stroke(stroke * s) else Fill)

    /** A star of [n] points around ([cx], [cy]): [r] to the tips, [inner] to the hollows. */
    fun star(cx: Float, cy: Float, r: Float, inner: Float, n: Int) = fill {
        for (i in 0 until n * 2) {
            val a = -PI / 2 + i * PI / n
            val q = if (i % 2 == 0) r else inner
            val x = cx + (cos(a) * q).toFloat()
            val y = cy + (sin(a) * q).toFloat()
            if (i == 0) m(x, y) else l(x, y)
        }
        close()
    }

    fun cup() {
        fill { m(0.27f, 0.16f); l(0.73f, 0.16f); c(0.73f, 0.48f, 0.63f, 0.6f, 0.5f, 0.6f); c(0.37f, 0.6f, 0.27f, 0.48f, 0.27f, 0.16f); close() }
        d.drawArc(ink, 90f, 180f, false, p(0.13f, 0.2f), Size(0.24f * s, 0.24f * s), style = Stroke(0.07f * s))
        d.drawArc(ink, -90f, 180f, false, p(0.63f, 0.2f), Size(0.24f * s, 0.24f * s), style = Stroke(0.07f * s))
        line(0.5f, 0.6f, 0.5f, 0.76f, 0.09f)
        box(0.31f, 0.76f, 0.38f, 0.1f)
    }

    fun draw(id: String) {
        when (id) {
            "first-play" -> poly(0.32f, 0.2f, 0.8f, 0.5f, 0.32f, 0.8f)
            "hour" -> { ring(0.5f, 0.5f, 0.34f, 0.09f); line(0.5f, 0.5f, 0.5f, 0.3f); line(0.5f, 0.5f, 0.64f, 0.58f) }
            "ten-hours" -> {
                line(0.26f, 0.16f, 0.74f, 0.16f); line(0.26f, 0.84f, 0.74f, 0.84f)
                poly(0.3f, 0.2f, 0.7f, 0.2f, 0.5f, 0.5f); poly(0.5f, 0.5f, 0.7f, 0.8f, 0.3f, 0.8f)
            }
            "hundred-hours" -> star(0.5f, 0.53f, 0.42f, 0.18f, 5)
            "thousand-hours" -> {
                dot(0.5f, 0.5f, 0.19f)
                for (i in 0 until 8) {
                    val a = i * PI / 4
                    line(0.5f + (cos(a) * 0.3f).toFloat(), 0.5f + (sin(a) * 0.3f).toFloat(), 0.5f + (cos(a) * 0.42f).toFloat(), 0.5f + (sin(a) * 0.42f).toFloat(), 0.07f)
                }
            }
            "marathon" -> {
                val full = Path().apply { addOval(Rect(p(0.5f, 0.5f), 0.36f * s)) }
                val bite = Path().apply { addOval(Rect(p(0.66f, 0.4f), 0.3f * s)) }
                d.drawPath(Path.combine(PathOperation.Difference, full, bite), ink)
            }
            "devoted" -> fill {
                m(0.5f, 0.84f); c(0.08f, 0.56f, 0.1f, 0.2f, 0.33f, 0.2f); c(0.44f, 0.2f, 0.5f, 0.28f, 0.5f, 0.35f)
                c(0.5f, 0.28f, 0.56f, 0.2f, 0.67f, 0.2f); c(0.9f, 0.2f, 0.92f, 0.56f, 0.5f, 0.84f); close()
            }
            "second-home" -> { poly(0.5f, 0.14f, 0.9f, 0.5f, 0.1f, 0.5f); box(0.24f, 0.5f, 0.52f, 0.34f) }
            "week" -> fill {
                m(0.52f, 0.1f); c(0.92f, 0.44f, 0.82f, 0.9f, 0.5f, 0.9f); c(0.18f, 0.9f, 0.1f, 0.54f, 0.34f, 0.34f)
                c(0.38f, 0.5f, 0.5f, 0.46f, 0.52f, 0.1f); close()
            }
            "month" -> {
                box(0.18f, 0.24f, 0.64f, 0.58f, 0.08f, stroke = 0.08f); box(0.18f, 0.24f, 0.64f, 0.18f, 0.06f)
                line(0.34f, 0.14f, 0.34f, 0.28f); line(0.66f, 0.14f, 0.66f, 0.28f)
                dot(0.36f, 0.56f, 0.05f); dot(0.5f, 0.56f, 0.05f); dot(0.64f, 0.56f, 0.05f); dot(0.36f, 0.7f, 0.05f); dot(0.5f, 0.7f, 0.05f)
            }
            "regular" -> poly(0.58f, 0.08f, 0.22f, 0.56f, 0.46f, 0.56f, 0.4f, 0.92f, 0.78f, 0.42f, 0.54f, 0.42f)
            "night-owl" -> {
                ring(0.31f, 0.44f, 0.16f, 0.07f); ring(0.69f, 0.44f, 0.16f, 0.07f); dot(0.31f, 0.44f, 0.06f); dot(0.69f, 0.44f, 0.06f)
                poly(0.43f, 0.64f, 0.57f, 0.64f, 0.5f, 0.8f); line(0.16f, 0.2f, 0.3f, 0.26f, 0.07f); line(0.84f, 0.2f, 0.7f, 0.26f, 0.07f)
            }
            "early-bird" -> {
                d.drawArc(ink, 180f, 180f, true, p(0.28f, 0.42f), Size(0.44f * s, 0.44f * s))
                line(0.12f, 0.68f, 0.88f, 0.68f); line(0.5f, 0.16f, 0.5f, 0.28f, 0.07f); line(0.2f, 0.3f, 0.28f, 0.38f, 0.07f); line(0.8f, 0.3f, 0.72f, 0.38f, 0.07f)
                line(0.3f, 0.82f, 0.7f, 0.82f, 0.07f)
            }
            "travelled" -> { ring(0.5f, 0.5f, 0.38f, 0.07f); poly(0.62f, 0.3f, 0.56f, 0.56f, 0.38f, 0.7f, 0.44f, 0.44f) }
            "globetrotter" -> {
                ring(0.5f, 0.5f, 0.36f, 0.07f); line(0.14f, 0.5f, 0.86f, 0.5f, 0.06f)
                d.drawOval(ink, p(0.35f, 0.14f), Size(0.3f * s, 0.72f * s), style = Stroke(0.06f * s))
            }
            "sampler" -> { box(0.18f, 0.18f, 0.27f, 0.27f, 0.07f); box(0.55f, 0.18f, 0.27f, 0.27f, 0.07f); box(0.18f, 0.55f, 0.27f, 0.27f, 0.07f); box(0.55f, 0.55f, 0.27f, 0.27f, 0.07f) }
            "plans" -> for (y in listOf(0.28f, 0.5f, 0.72f)) { dot(0.22f, y, 0.06f); line(0.4f, y, 0.82f, y) }
            "credits" -> { line(0.27f, 0.12f, 0.27f, 0.9f); poly(0.3f, 0.16f, 0.8f, 0.16f, 0.66f, 0.34f, 0.8f, 0.52f, 0.3f, 0.52f) }
            "closer" -> poly(0.28f, 0.12f, 0.72f, 0.12f, 0.72f, 0.88f, 0.5f, 0.68f, 0.28f, 0.88f)
            "finisher" -> {
                poly(0.06f, 0.84f, 0.4f, 0.3f, 0.74f, 0.84f); poly(0.56f, 0.84f, 0.74f, 0.52f, 0.94f, 0.84f)
                line(0.4f, 0.3f, 0.4f, 0.1f, 0.06f); poly(0.42f, 0.1f, 0.6f, 0.16f, 0.42f, 0.22f)
            }
            "completionist" -> poly(0.3f, 0.2f, 0.7f, 0.2f, 0.9f, 0.42f, 0.5f, 0.88f, 0.1f, 0.42f)
            "perfectionist" -> poly(0.12f, 0.78f, 0.12f, 0.3f, 0.34f, 0.52f, 0.5f, 0.2f, 0.66f, 0.52f, 0.88f, 0.3f, 0.88f, 0.78f)
            "monthly" -> {
                dot(0.5f, 0.5f, 0.11f)
                for (i in 0 until 12) { val a = i * PI / 6; dot(0.5f + (cos(a) * 0.35f).toFloat(), 0.5f + (sin(a) * 0.35f).toFloat(), 0.05f) }
            }
            "collector" -> { box(0.18f, 0.22f, 0.17f, 0.6f); box(0.415f, 0.34f, 0.17f, 0.48f); box(0.65f, 0.14f, 0.17f, 0.68f); line(0.12f, 0.88f, 0.88f, 0.88f, 0.06f) }
            "archivist" -> { box(0.12f, 0.2f, 0.76f, 0.2f, 0.05f); box(0.2f, 0.44f, 0.6f, 0.4f, 0.05f, stroke = 0.08f); line(0.4f, 0.6f, 0.6f, 0.6f) }
            "master" -> { star(0.46f, 0.54f, 0.4f, 0.12f, 4); star(0.8f, 0.2f, 0.15f, 0.05f, 4) }
            else -> cup()
        }
    }
}

/** The symbol of the trophy with this [id] in a square of side [side] at [at]; a cup for anything that is not Tandem's. */
internal fun DrawScope.trophySymbol(id: String, ink: Color, at: Offset, side: Float) = Stamp(this, at, side, ink).draw(id)

/** Which symbol a feat has: its own for a trophy of Tandem's, the cup for a finished game or an achievement without a badge. */
internal fun Feat.symbol(): String = if (key.startsWith("t:")) key.substring(2) else "cup"

private val Disc = Color(0xFF2C2A38)

/**
 * A medal. Still to earn: a ring that is as full as the trophy is near, around its symbol in its metal. Earned: solid
 * metal. An achievement shows its own badge. [bright]: the big one on the page, whose symbol is lit.
 */
@Composable
internal fun Medal(f: Feat, size: Dp, ring: Dp, modifier: Modifier = Modifier, bright: Boolean = false) {
    val (light, shade) = TrophyText.metal(f)
    val earned = f.earned
    val progress = f.progress
    val symbol = if (f.badge.isBlank()) f.symbol() else null
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = ring.toPx()
            val r = this.size.minDimension / 2
            val side = r * 2 * (if (earned) 0.56f else 0.5f)
            val at = Offset(center.x - side / 2, center.y - side / 2)
            if (earned) {
                drawCircle(Brush.linearGradient(listOf(lerp(light, Color.White, 0.4f), light, shade), Offset.Zero, Offset(this.size.width, this.size.height)), r)
                drawCircle(lerp(light, Color.White, 0.6f).copy(alpha = 0.85f), r - sw * 0.9f, style = Stroke(sw * 0.3f))
                if (symbol != null) {
                    if (bright) trophySymbol(symbol, shade.copy(alpha = 0.55f), at + Offset(side * 0.025f, side * 0.04f), side)
                    trophySymbol(symbol, if (bright) lerp(light, Color.White, 0.82f) else lerp(shade, Color.Black, 0.3f), at, side)
                }
            } else {
                val edge = Offset(sw / 2, sw / 2)
                val room = Size(this.size.width - sw, this.size.height - sw)
                drawCircle(Disc.copy(alpha = 0.94f), r - sw / 2)
                drawArc(light.copy(alpha = 0.22f), 0f, 360f, false, edge, room, style = Stroke(sw))
                if (progress > 0f) drawArc(light, -90f, 360f * progress, false, edge, room, style = Stroke(sw, cap = StrokeCap.Round))
                if (symbol != null) trophySymbol(symbol, if (bright) lerp(light, Color.White, 0.25f) else light, at, side)
            }
        }
        if (symbol == null) AsyncImage(f.badge, null, Modifier.size(size * (if (earned) 0.8f else 0.7f)).clip(CircleShape), contentScale = ContentScale.Crop, alpha = if (earned) 1f else 0.7f)
    }
}

/** A place on the shelf nothing stands on yet: a dashed ring in a metal. */
@Composable
internal fun MedalPlace(metal: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val sw = this.size.minDimension * 0.055f
        drawCircle(metal.copy(alpha = 0.1f), this.size.minDimension / 2 - sw)
        drawCircle(metal.copy(alpha = 0.7f), this.size.minDimension / 2 - sw, style = Stroke(sw, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(sw * 1.6f, sw * 2.2f))))
    }
}

/** Where the medal stands on the page, as a bias from the middle; the light is centred on the same spot. */
internal const val MEDAL_BIAS_X = 0.6f
internal const val MEDAL_BIAS_Y = -0.42f

/**
 * The light a trophy stands in: a strong glow in [ink] behind the medal ([medal] wide), and for one of Tandem's
 * ([own]) a night of its own, with a few still stars and low hills. A game's achievement has its game's picture
 * under the same glow. The brushes, the stars and the hills are made once for a colour and a size and kept.
 */
internal fun Modifier.trophyLight(ink: Color, deep: Color, medal: Dp, own: Boolean, rtl: Boolean): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val m = medal.toPx()
    val c = Offset(w / 2 + (if (rtl) -1 else 1) * MEDAL_BIAS_X * (w - m) / 2, h / 2 + MEDAL_BIAS_Y * (h - m) / 2)
    val sky = Brush.verticalGradient(listOf(lerp(deep, ink, 0.1f), lerp(deep, ink, 0.2f), deep))
    val glow = Brush.radialGradient(
        0f to lerp(ink, Color.White, 0.5f).copy(alpha = if (own) 0.98f else 0.9f), 0.22f to ink.copy(alpha = if (own) 0.84f else 0.68f),
        0.55f to ink.copy(alpha = 0.28f), 1f to Color.Transparent, center = c, radius = w * 0.6f,
    )
    val dark = deep.copy(alpha = if (own) 0.86f else 0.93f)
    val side = Brush.horizontalGradient(if (rtl) listOf(Color.Transparent, dark.copy(alpha = 0.5f), dark) else listOf(dark, dark.copy(alpha = 0.5f), Color.Transparent), endX = w * 0.9f)
    val foot = Brush.verticalGradient(0.6f to Color.Transparent, 1f to deep.copy(alpha = 0.92f))
    // The same few stars every time: a count of steps, no chance in it.
    val stars = if (!own) emptyList() else (0 until 44).mapNotNull { i ->
        val x = ((i * 7919 + 13) % 1000) / 1000f * w
        val y = ((i * 5519 + 311) % 1000) / 1000f * h * 0.62f
        val at = Offset(x, y)
        if ((at - c).getDistance() < m * 0.95f) null else Triple(at, (1f + (i % 3) * 0.55f) * density, 0.28f + (i % 5) * 0.11f)
    }
    val far = Path()
    val near = Path()
    if (own) {
        far.moveTo(0f, h * 0.8f)
        far.cubicTo(w * 0.16f, h * 0.71f, w * 0.3f, h * 0.76f, w * 0.44f, h * 0.73f)
        far.cubicTo(w * 0.58f, h * 0.7f, w * 0.68f, h * 0.61f, w * 0.8f, h * 0.66f)
        far.cubicTo(w * 0.9f, h * 0.7f, w * 0.96f, h * 0.68f, w, h * 0.7f)
        far.lineTo(w, h); far.lineTo(0f, h); far.close()
        near.moveTo(0f, h * 0.9f)
        near.cubicTo(w * 0.2f, h * 0.84f, w * 0.34f, h * 0.9f, w * 0.52f, h * 0.87f)
        near.cubicTo(w * 0.7f, h * 0.84f, w * 0.84f, h * 0.9f, w, h * 0.85f)
        near.lineTo(w, h); near.lineTo(0f, h); near.close()
    }
    val farInk = lerp(deep, ink, 0.3f).copy(alpha = 0.72f)
    val nearInk = lerp(deep, ink, 0.07f)
    onDrawBehind {
        if (own) drawRect(sky)
        drawRect(glow)
        for ((at, r, a) in stars) drawCircle(Color.White.copy(alpha = a), r, at)
        if (own) { drawPath(far, farInk); drawPath(near, nearInk) }
        drawRect(side)
        drawRect(foot)
    }
}
