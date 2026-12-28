package io.github.zahakj.tandem.ui.setup

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.ui.Ambient
import io.github.zahakj.tandem.ui.Nunito
import io.github.zahakj.tandem.ui.PlainSystemIcon
import io.github.zahakj.tandem.ui.SystemIcon
import io.github.zahakj.tandem.ui.rememberAmbient
import kotlin.math.hypot
import kotlin.math.min

/*
 * The pictures over the questions, all drawn in code at 1240 by 340: lit enamel with a bright top edge and a thick
 * lower lip, one light (the hinge, above) and a dark floor that mirrors each.
 */

internal const val SCENE_W = 1240f
internal const val SCENE_H = 340f

private fun down(from: Float, to: Float, a: Color, b: Color) = Brush.verticalGradient(listOf(a, b), from, to)

/** [body], [w] by [h], standing at [x], [y] of the scene, [s] times as large; its mirror image and a shadow on the floor under it. */
@Composable
private fun OnFloor(u: Float, x: Float, y: Float, w: Float, h: Float, s: Float = 1f, body: DrawScope.() -> Unit) {
    fun DrawScope.scaled(draw: DrawScope.() -> Unit) = withTransform({ translate(x * u, y * u); scale(s * u, s * u, Offset.Zero) }, draw)
    Canvas(
        Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = 0.36f }.drawWithContent {
            drawContent()
            val floor = (y + (h + 6) * s) * u
            drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), floor, floor + h * 0.32f * s * u), blendMode = BlendMode.DstIn)
            drawRect(Color.Black, size = Size(size.width, floor), blendMode = BlendMode.Clear)
        },
    ) { scaled { withTransform({ translate(0f, 2 * h + 6); scale(1f, -1f, Offset.Zero) }) { body() } } }
    Canvas(Modifier.fillMaxSize()) {
        scaled {
            withTransform({ translate(w / 2, h + 4); scale(1f, 0.07f, Offset.Zero) }) {
                drawCircle(Brush.radialGradient(0f to Color.Black.copy(alpha = 0.6f), 0.7f to Color.Black.copy(alpha = 0.35f), 1f to Color.Transparent, center = Offset.Zero, radius = w * 0.54f), w * 0.54f, Offset.Zero)
            }
            body()
        }
    }
}

/** A four-cornered shape with corners rounded by [r], from the top left on. */
private fun quad(p: List<Offset>, r: Float) = Path().apply {
    for (i in 0..3) {
        val c = p[i]
        fun near(t: Offset): Offset { val d = t - c; val l = hypot(d.x, d.y); return c + d * (min(r, l / 2) / l) }
        val n = near(p[(i + 3) % 4]); val m = near(p[(i + 1) % 4])
        if (i == 0) moveTo(n.x, n.y) else lineTo(n.x, n.y)
        quadraticTo(c.x, c.y, m.x, m.y)
    }
    close()
}

private fun parsed(d: String): Path = PathParser().parsePathString(d).toPath()
private val FOLDER_BACK: Path by lazy { parsed("M30 78a24 24 0 0 1 24-24h118a24 24 0 0 1 18 8l24 28h232a24 24 0 0 1 24 24v188a24 24 0 0 1-24 24H54a24 24 0 0 1-24-24z") }
private val PLANE_A: Path by lazy { parsed("M-44 14L46 -20L8 26L-2 8Z") }
private val PLANE_B: Path by lazy { parsed("M46 -20L-2 8L2 30Z") }

/** The folder: [o] 0 shut and locked, 1 open with light in it. */
private fun DrawScope.folder(o: Float) {
    fun mix(a: Float, b: Float) = a + (b - a) * o
    translate(12f, 8f) { drawPath(FOLDER_BACK, Color(0xFF5E370A)) }
    drawPath(FOLDER_BACK, down(54f, 326f, Color(0xFFD9A040), Color(0xFF8A5516)))
    drawLine(Color(0xCCFFE7A8), Offset(56f, 56f), Offset(174f, 56f), 3f, StrokeCap.Round)
    drawLine(Color(0x80FFE7A8), Offset(216f, 91.5f), Offset(446f, 91.5f), 2.5f, StrokeCap.Round)
    val shut = 1f - o
    if (o < 1f) {
        val dip = o * 40f
        rotate(-1.5f, Offset(250f, 160f)) { drawRoundRect(down(100f, 220f, Color.White, Color(0xFFBDB6DA)), Offset(64f, 100f + dip), Size(372f, 120f), CornerRadius(10f), alpha = shut) }
        drawRoundRect(down(110f, 230f, Color.White, Color(0xFFBDB6DA)), Offset(58f, 110f + dip), Size(384f, 120f), CornerRadius(10f), alpha = shut)
    }
    if (o > 0f) {
        drawRect(Color(0xFF3A2206), Offset(44f, 100f), Size(412f, 80f), alpha = 0.5f * o)
        withTransform({ translate(250f, 150f); scale(1f, 0.22f, Offset.Zero) }) {
            drawCircle(Brush.radialGradient(0f to Color.White, 0.5f to Color(0xCCC9FFEC), 1f to Color(0x008EECC8), center = Offset.Zero, radius = 210f), 210f, Offset.Zero, alpha = o)
        }
    }
    drawRect(down(120f, 180f, Color(0x663A2206), Color.Transparent), Offset(34f, 122f), Size(432f, 60f))
    val top = mix(130f, 150f); val foot = mix(324f, 340f)
    val shape = quad(listOf(Offset(mix(24f, 2f), top), Offset(mix(476f, 498f), top), Offset(mix(476f, 470f), foot), Offset(mix(24f, 30f), foot)), 26f)
    translate(0f, mix(16f, 14f)) { drawPath(shape, down(top, foot, Color(0xFFB8741C), Color(0xFF6E400C))) }
    drawPath(shape, Brush.verticalGradient(0f to Color(0xFFFFF1BF), 0.22f to Color(0xFFFFD873), 1f to Color(0xFFE29A2C), startY = top, endY = foot))
    clipPath(shape) {
        drawRect(Brush.linearGradient(0f to Color.White.copy(alpha = 0.26f), 0.45f to Color.Transparent, start = Offset(24f, top), end = Offset(400f, foot + 120f)), Offset(0f, top), Size(500f, foot - top))
        drawRect(down(foot - 44f, foot, Color.Transparent, Color(0x408A5516)), Offset(0f, foot - 44f), Size(500f, 44f))
    }
    drawLine(Color.White.copy(alpha = 0.95f), Offset(mix(50f, 28f), top + 2f), Offset(mix(450f, 472f), top + 2f), 3.5f, StrokeCap.Round)
    // The lock turns a quarter and sinks as the folder opens.
    if (o < 1f) withTransform({ translate(250f, 228f + 30f * o); rotate(90f * o, Offset.Zero) }) {
        drawCircle(Color(0xFF6E400C), 48f, Offset(0f, 7f), alpha = 0.4f * shut)
        drawCircle(Brush.verticalGradient(listOf(Color.White, Color(0xFFC9C3E6), Color(0xFF7C76A0)), -44f, 44f), 44f, Offset.Zero, alpha = shut)
        drawCircle(Color.White, 43f, Offset.Zero, alpha = 0.85f * shut, style = Stroke(2.5f))
        drawCircle(Color(0xFF2A2440), 33f, Offset.Zero, alpha = shut)
        drawCircle(Color.Black, 32f, Offset.Zero, alpha = 0.4f * shut, style = Stroke(3f))
        drawCircle(Color(0xFFFFE49A), 10f, Offset(0f, -7f), alpha = shut)
        drawPath(Path().apply { moveTo(-6f, -2f); lineTo(6f, -2f); lineTo(10f, 20f); lineTo(-10f, 20f); close() }, Color(0xFFFFE49A), alpha = shut)
    }
}

/** The games folder; [open], light comes out of it, and the systems [found] fly up in it while the games are being [reading]. */
@Composable
internal fun FolderPicture(u: Float, open: Boolean, reading: Boolean, found: List<Platform>) {
    val still = Opening.still
    val o = animateFloatAsState(if (open) 1f else 0f, tween(if (still) 0 else 320, easing = Arrive), label = "folder")
    val beam = animateFloatAsState(if (open) 0.8f else 0f, tween(if (still) 0 else 260, if (still) 0 else 120, Arrive), label = "beam")
    Canvas(Modifier.fillMaxSize()) {
        val a = beam.value
        if (a < 0.01f) return@Canvas
        withTransform({ scale(u, u, Offset.Zero) }) {
            // Soft at its sides: a few beams inside each other.
            for (i in 0..5) {
                val g = i * 13f
                drawPath(
                    Path().apply { moveTo(440f + g, 150f); lineTo(800f - g, 150f); lineTo(940f - g * 1.5f, -10f); lineTo(300f + g * 1.5f, -10f); close() },
                    Brush.verticalGradient(0f to Color(0x10B8A8FF), 0.5f to Color(0x24B8FFE6), 1f to Color(0x5CFFFBEA), startY = 0f, endY = 150f), alpha = a, blendMode = BlendMode.Screen,
                )
            }
        }
    }
    OnFloor(u, 385f, 4f, 500f, 340f, 0.94f) { folder(o.value) }
    if (open && reading && !still && found.isNotEmpty()) {
        val alive = rememberAmbient(true)
        val density = LocalDensity.current
        repeat(min(6, found.size)) { i ->
            val s = 62f + (i * 37 % 5) * 7f
            val side = with(density) { (s * u).toDp() }
            Box(
                Modifier.size(side).graphicsLayer {
                    val t = if (alive) ((Ambient.ms + i * 420L) % 2520L) / 700f else 2f
                    if (t > 1f) { alpha = 0f; return@graphicsLayer }
                    val e = Travel.transform(t)
                    alpha = (min(t, 1f - t) * 6f).coerceIn(0f, 1f)
                    translationX = (620f + ((i * 83) % 200 - 100) * (1f + e) - s / 2) * u
                    translationY = (140f - e * 190f) * u
                    rotationZ = ((i * 53) % 24 - 12).toFloat()
                    val k = 0.7f + 0.3f * e
                    scaleX = k; scaleY = k
                },
            ) { SystemIcon(found[i], side) }
        }
    }
}

/** A made-up game's scenery in [r]: a sky, a moon and hills. */
private fun DrawScope.scenery(r: Rect, sky: List<Color>, moon: Color, hills: List<Color>, seed: Int) {
    drawRect(Brush.verticalGradient(sky, r.top, r.bottom), r.topLeft, r.size)
    val m = Offset(r.left + r.width * (0.62f + seed % 3 * 0.07f), r.top + r.height * 0.36f)
    val k = min(r.width, r.height)
    drawCircle(moon.copy(alpha = 0.22f), k * 0.3f, m)
    drawCircle(moon, k * 0.18f, m)
    hills.forEachIndexed { i, c ->
        val base = 0.62f + i * 0.13f
        val n = 6 + i
        drawPath(
            Path().apply {
                moveTo(r.left, r.bottom)
                for (j in 0..n) {
                    val up = if ((j + i + seed) % 2 == 0) 0.17f - i * 0.035f else 0.02f + ((j * 31 + seed * 17) % 7) * 0.008f
                    lineTo(r.left + r.width * j / n, r.top + r.height * (base - up))
                }
                lineTo(r.right, r.bottom); close()
            },
            c,
        )
    }
}

private val DUSK = listOf(Color(0xFF2B1B4E), Color(0xFF9A5A78), Color(0xFFFFB98A))
private val SEA = listOf(Color(0xFF0F3A5A), Color(0xFF2C6C86), Color(0xFF7FC6C4))
private val WOOD = listOf(Color(0xFF12402F), Color(0xFF2E7455), Color(0xFF9AD9A6))
private val SEA_HILLS = listOf(Color(0xFF1F5870), Color(0xFF143E55), Color(0xFF0A2438))

/** A plate: [draw] clipped to a rounded rectangle, with a lip under it and light on its top edge. */
private fun DrawScope.slab(x: Float, y: Float, w: Float, h: Float, r: Float, lip: Color, draw: DrawScope.() -> Unit) {
    val c = CornerRadius(r)
    drawRoundRect(lip, Offset(x, y + 10f), Size(w, h), c)
    clipPath(Path().apply { addRoundRect(RoundRect(Rect(Offset(x, y), Size(w, h)), c)) }) {
        draw()
        drawRect(Brush.linearGradient(0f to Color.White.copy(alpha = 0.32f), 0.42f to Color.Transparent, 1f to Color.Transparent, start = Offset(x, y), end = Offset(x + w, y + h)), Offset(x, y), Size(w, h))
    }
    drawRoundRect(
        Brush.verticalGradient(0f to Color.White.copy(alpha = 0.75f), 0.12f to Color.White.copy(alpha = 0.1f), 0.9f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.3f), startY = y, endY = y + h),
        Offset(x + 1.5f, y + 1.5f), Size(w - 3f, h - 3f), c, style = Stroke(3f),
    )
}

/** Covers: one that is there, one coming in and one still missing. */
@Composable
internal fun CoversPicture(u: Float) {
    val alive = rememberAmbient(!Opening.still)
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    val letters = remember(density) { listOf("N", "P").map { measure.measure(it, TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Black, fontSize = (92f / density.density / density.fontScale).sp)) } }
    OnFloor(u, 300f, 12f, 640f, 290f) {
        for ((x, turn, i) in listOf(Triple(30f, -7f, 0), Triple(226f, 0f, 1), Triple(424f, 7f, 2))) {
            val y = if (i == 1) 14f else 34f
            rotate(turn, Offset(x + 95f, y + 240f)) {
                slab(x, y, 190f, 240f, 18f, Color(0xFF1B1626)) {
                    val r = Rect(Offset(x, y), Size(190f, 240f))
                    if (i == 0) scenery(r, DUSK, Color(0xFFFFD9A0), listOf(Color(0xFF6E4468), Color(0xFF4A2D58), Color(0xFF241540)), 1)
                    else {
                        drawRect(Color(0xFF242130), r.topLeft, r.size)
                        val p = if (i == 2) 0f else if (alive) ((Ambient.ms % 2600L) / 2600f * 1.5f) else 0.6f
                        val l = letters[i - 1]
                        drawText(l, Color(0xFFAEA9C9), Offset(x + 95f - l.size.width / 2f, y + 120f - l.size.height / 2f))
                        if (i == 1) clipPath(Path().apply { addRect(Rect(x, y, x + 190f * p.coerceAtMost(1f), y + 240f)) }) { scenery(r, SEA, Color(0xFFE8FFF4), SEA_HILLS, 2) }
                        if (i == 1 && p < 1.2f) {
                            val at = x + 190f * p
                            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xD0E1FFF6), Color.Transparent), at - 50f, at + 50f), Offset(at - 50f, y), Size(100f, 240f), blendMode = BlendMode.Screen)
                        }
                    }
                }
            }
        }
    }
}

/** Consoles with nothing to play them, asleep on the floor. */
@Composable
internal fun SleepersPicture(u: Float, systems: List<Platform>) {
    val density = LocalDensity.current
    val s = 200f
    systems.forEachIndexed { i, p ->
        val side = with(density) { (s * u).toDp() }
        val x = with(density) { ((SCENE_W / 2 + (i - (systems.size - 1) / 2f) * s * 1.3f - s / 2) * u).toDp() }
        val y = with(density) { (46f * u).toDp() }
        Box(
            Modifier.offset(x, y + side * 1.04f).size(side).graphicsLayer { scaleY = -1f; alpha = 0.28f; compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black), blendMode = BlendMode.DstIn)
            },
        ) { Box(Modifier.asleep { 0f }) { PlainSystemIcon(p, side) } }
        Box(Modifier.offset(x, y).size(side).asleep { 0f }) { PlainSystemIcon(p, side) }
        Canvas(Modifier.offset(x, y).size(side)) {
            drawRoundRect(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color(0xFFBFF5E2).copy(alpha = 0.6f)), cornerRadius = CornerRadius(size.width * 0.215f), style = Stroke(size.width * 0.012f))
        }
    }
}

/** The made-up game of [GameAbove] over all of [r]. */
internal fun DrawScope.gameScenery(r: Rect, wood: Boolean) =
    if (wood) scenery(r, WOOD, Color(0xFFD9FFE6), listOf(Color(0xFF2C6A4E), Color(0xFF1B4A37), Color(0xFF0B271E)), 0) else scenery(r, SEA, Color(0xFFA9F2E6), SEA_HILLS, 0)

/** The paper plane at [p] of its way over [r], the way it came dotted behind it. */
internal fun DrawScope.plane(p: Float, r: Rect) {
    fun at(q: Float) = Offset(r.left + r.width * q, r.top + r.height * (0.74f - 1.9f * q * (1f - q)))
    val u = r.height / 1080f
    var q = p - 0.035f
    while (q > p - 0.45f && q > -0.05f) { drawCircle(Color.White, 5f * u, at(q), alpha = 0.75f * (1f - (p - q) / 0.45f)); q -= 0.022f }
    val a = at(p); val b = at(p + 0.01f)
    val turn = kotlin.math.atan2(b.y - a.y, b.x - a.x) * 57.2958f + 20f
    withTransform({ translate(a.x, a.y); rotate(turn, Offset.Zero); scale(2.6f * u, 2.6f * u, Offset.Zero) }) { drawPath(PLANE_A, Color(0xFFF6F3FF)); drawPath(PLANE_B, Color(0xFFC9C3E6)) }
}

/** The handheld's Home button, [r] its radius; [down] 1: pressed, lit mint from under it. */
internal fun DrawScope.homeKey(at: Offset, r: Float, down: Float, a: Float) {
    drawCircle(Brush.radialGradient(listOf(Color(0xFF8EECC8).copy(alpha = 0.25f + 0.55f * down), Color.Transparent), at, r * (1.7f + 0.5f * down)), r * (1.7f + 0.5f * down), at, alpha = a, blendMode = BlendMode.Screen)
    val c = at + Offset(0f, r * 0.08f * down)
    drawCircle(Color(0xFF0B0A14), r, at + Offset(0f, r * 0.12f), alpha = 0.8f * a)
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF4A4560), Color(0xFF242032)), c.y - r, c.y + r), r, c, alpha = a)
    drawCircle(Color.White, r * 0.98f, c, alpha = 0.22f * a, style = Stroke(r * 0.03f))
    val k = r * 0.5f
    val house = Path().apply { moveTo(c.x, c.y - k); lineTo(c.x + k, c.y - k * 0.1f); lineTo(c.x + k * 0.72f, c.y - k * 0.1f); lineTo(c.x + k * 0.72f, c.y + k * 0.8f); lineTo(c.x - k * 0.72f, c.y + k * 0.8f); lineTo(c.x - k * 0.72f, c.y - k * 0.1f); lineTo(c.x - k, c.y - k * 0.1f); close() }
    drawPath(house, androidx.compose.ui.graphics.lerp(Color(0xFFF6F3FF), Color(0xFF8EECC8), down), alpha = a)
}

/** The mint pause key, [s] wide. */
internal fun DrawScope.pauseKey(at: Offset, s: Float, a: Float) {
    val r = CornerRadius(s * 0.26f)
    for (i in 1..5) drawRoundRect(Color.Black.copy(alpha = 0.08f * a), at + Offset(-i * s * 0.03f, s * 0.07f - i * s * 0.015f), Size(s * (1 + i * 0.06f), s * (1 + i * 0.06f)), CornerRadius(s * (0.26f + i * 0.03f)))
    drawRoundRect(Color(0xFF2A8A68), at + Offset(0f, s * 0.07f), Size(s, s), r, alpha = a)
    drawRoundRect(Brush.verticalGradient(0f to Color(0xFFD6FFEF), 0.35f to Color(0xFF8EECC8), 1f to Color(0xFF46B98C), startY = at.y, endY = at.y + s), at, Size(s, s), r, alpha = a)
    for (i in 0..1) drawRoundRect(Color(0xFF17132A), at + Offset(s * (0.23f + i * 0.35f), s * 0.24f), Size(s * 0.19f, s * 0.52f), CornerRadius(s * 0.066f), alpha = a)
}

/** A game held still under glass, with a pause key. */
@Composable
internal fun ResumePicture(u: Float) {
    val alive = rememberAmbient(!Opening.still)
    val way = remember { Path().apply { moveTo(90f, 240f); quadraticTo(290f, -20f, 500f, 240f) } }
    OnFloor(u, 320f, 12f, 600f, 290f) {
        slab(20f, 10f, 560f, 270f, 30f, Color(0xFF06201C)) {
            scenery(Rect(20f, 10f, 580f, 280f), WOOD, Color(0xFFD9FFE6), listOf(Color(0xFF2C6A4E), Color(0xFF1B4A37), Color(0xFF0B271E)), 0)
            drawPath(way, Color.White.copy(alpha = 0.85f), style = Stroke(5f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 16f))))
            // The plane stays where it was: a breath of movement, as of something paused.
            val bob = if (alive) Ambient.pingPong(2400) * 5f else 0f
            withTransform({ translate(330f, 92f + bob); rotate(4f, Offset.Zero); scale(1.15f, 1.15f, Offset.Zero) }) { drawPath(PLANE_A, Color(0xFFF6F3FF)); drawPath(PLANE_B, Color(0xFFC9C3E6)) }
            drawRect(Color(0x38061412), Offset(20f, 10f), Size(560f, 270f))
        }
        val at = Offset(70f, 76f)
        val key = Size(136f, 136f)
        for (i in 1..5) drawRoundRect(Color.Black.copy(alpha = 0.09f), at + Offset(-i * 4f, 10f - i * 2f), Size(136f + i * 8f, 136f + i * 8f), CornerRadius(36f + i * 4f))
        drawRoundRect(Color(0xFF2A8A68), at + Offset(0f, 10f), key, CornerRadius(36f))
        drawRoundRect(Brush.verticalGradient(0f to Color(0xFFD6FFEF), 0.35f to Color(0xFF8EECC8), 1f to Color(0xFF46B98C), startY = at.y, endY = at.y + 136f), at, key, CornerRadius(36f))
        drawLine(Color.White.copy(alpha = 0.9f), at + Offset(34f, 2f), at + Offset(102f, 2f), 3f, StrokeCap.Round)
        for (i in 0..1) drawRoundRect(down(at.y + 33f, at.y + 103f, Color(0xFF2A2440), Color(0xFF0B0A12)), at + Offset(31f + i * 48f, 33f), Size(26f, 70f), CornerRadius(9f))
    }
}

private val ICONS = listOf(Color(0xFFE8544C), Color(0xFF3B7CE0), Color(0xFF9A78DC), Color(0xFF35A862), Color(0xFF6A55D8), Color(0xFF9CC04A))

private fun DrawScope.shell(x: Float, y: Float, w: Float, h: Float, r: Float) {
    drawRoundRect(Color(0xFF5B4AA6), Offset(x, y + 9f), Size(w, h), CornerRadius(r))
    drawRoundRect(Brush.verticalGradient(0f to Color(0xFFF1ECFF), 0.3f to Color(0xFFC7BBF7), 1f to Color(0xFF8E7CD8), startY = y, endY = y + h), Offset(x, y), Size(w, h), CornerRadius(r))
    drawLine(Color.White.copy(alpha = 0.9f), Offset(x + r, y + 1.5f), Offset(x + w - r, y + 1.5f), 3f, StrokeCap.Round)
}

private fun DrawScope.screen(x: Float, y: Float, w: Float, h: Float, home: Boolean) {
    for (i in 1..4) drawRoundRect(Color(0x16BEFFEB), Offset(x - i * 4f, y - i * 4f), Size(w + i * 8f, h + i * 8f), CornerRadius(8f + i * 4f))
    drawRoundRect(Color(0xFF1A1730), Offset(x - 3f, y - 3f), Size(w + 6f, h + 6f), CornerRadius(11f))
    clipPath(Path().apply { addRoundRect(RoundRect(x, y, x + w, y + h, CornerRadius(8f))) }) {
        drawRect(Brush.radialGradient(listOf(Color(0xFF2E2A52), Color(0xFF13121C)), Offset(x + w * 0.7f, y), w * 0.7f), Offset(x, y), Size(w, h))
        if (!home) scenery(Rect(x, y, x + w, y + h), SEA, Color(0xFFA9F2E6), SEA_HILLS, 0)
        else {
            val card = Rect(x + w * 0.05f, y + h * 0.14f, x + w * 0.55f, y + h * 0.86f)
            val c = Path().apply { addRoundRect(RoundRect(card, CornerRadius(h * 0.07f))) }
            clipPath(c) { scenery(card, SEA, Color(0xFFA9F2E6), SEA_HILLS, 0) }
            drawPath(c, Color.White, style = Stroke(2.4f))
            ICONS.forEachIndexed { i, k ->
                val s = w * 0.105f
                val o = Offset(x + w * (0.6f + i % 3 * 0.125f), y + h * (0.17f + i / 3 * 0.36f))
                drawRoundRect(Brush.linearGradient(listOf(lerp(k, Color.White, 0.3f), lerp(k, Color.Black, 0.2f)), o, o + Offset(s, s)), o, Size(s, s), CornerRadius(s * 0.21f))
                drawRoundRect(Color.White.copy(alpha = 0.85f), o + Offset(s * 0.24f, s * 0.26f), Size(s * 0.52f, s * 0.34f), CornerRadius(s * 0.08f))
                drawRoundRect(Color.White.copy(alpha = 0.6f), o + Offset(s * 0.3f, s * 0.7f), Size(s * 0.4f, s * 0.09f), CornerRadius(s * 0.04f))
            }
        }
        drawRect(Brush.linearGradient(0f to Color.White.copy(alpha = 0.18f), 0.4f to Color.Transparent, start = Offset(x, y), end = Offset(x + w, y + h)), Offset(x, y), Size(w, h))
    }
}

/** The handheld showing Tandem, a ring round the button that opens it. [two]: with two screens. */
@Composable
internal fun HandheldPicture(u: Float, two: Boolean) {
    val alive = rememberAmbient(!Opening.still)
    OnFloor(u, 340f, 16f, 560f, 290f) {
        fun stick(x: Float, y: Float) {
            drawCircle(Color(0x59FFFFFF), 17f, Offset(x, y + 2f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFF6E5FC0), Color(0xFF3A2F78)), Offset(x - 3f, y - 5f), 20f), 17f, Offset(x, y))
        }
        fun dots(x: Float, y: Float) { for ((a, b) in listOf(0f to -13f, 13f to 0f, 0f to 13f, -13f to 0f)) drawCircle(Color(0xFF4A3D8F), 6f, Offset(x + a, y + b)) }
        fun home(x: Float, y: Float) {
            val k = if (alive) (Ambient.ms % 1800L) / 1800f else 0.5f
            drawCircle(Color(0xFF8EECC8), 16f + 24f * k, Offset(x, y), alpha = (1f - k) * 0.9f, style = Stroke(3f))
            drawCircle(Color(0xFF8EECC8), 22f, Offset(x, y), alpha = 0.7f, style = Stroke(3f))
            drawCircle(Color(0xFF2A8A68), 13f, Offset(x, y + 2f))
            drawCircle(down(y - 13f, y + 13f, Color(0xFFD6FFEF), Color(0xFF6FD9AE)), 13f, Offset(x, y))
        }
        if (two) {
            shell(120f, 0f, 320f, 152f, 20f)
            screen(136f, 14f, 288f, 124f, true)
            drawRect(down(152f, 166f, Color(0xFF5B4AA6), Color(0xFF3A2F78)), Offset(150f, 153f), Size(260f, 13f))
            shell(120f, 164f, 320f, 116f, 20f)
            screen(218f, 176f, 124f, 92f, false)
            stick(170f, 208f); dots(390f, 202f); home(390f, 248f)
        } else {
            shell(40f, 44f, 480f, 226f, 44f)
            screen(136f, 66f, 288f, 180f, true)
            stick(90f, 122f); stick(90f, 204f); dots(470f, 116f); home(470f, 208f)
        }
    }
}

/** A home as a slab of glass: what comes over from Cocoon. */
@Composable
internal fun HomePicture(u: Float) = OnFloor(u, 410f, 14f, 420f, 236f) {
    drawRoundRect(Color(0xFF0B0A12), Offset(0f, 7f), Size(420f, 236f), CornerRadius(26f))
    drawRoundRect(down(0f, 236f, Color(0xFF3A3650), Color(0xFF17151F)), size = Size(420f, 236f), cornerRadius = CornerRadius(26f))
    screen(12f, 12f, 396f, 212f, true)
    drawLine(Color.White.copy(alpha = 0.4f), Offset(26f, 1.5f), Offset(394f, 1.5f), 2f, StrokeCap.Round)
}
