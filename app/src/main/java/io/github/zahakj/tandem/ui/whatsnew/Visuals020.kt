package io.github.zahakj.tandem.ui.whatsnew

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.TileFrame
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetPlace
import io.github.zahakj.tandem.data.WidgetSize
import io.github.zahakj.tandem.ui.EdgeBar
import io.github.zahakj.tandem.ui.FitText
import io.github.zahakj.tandem.ui.Gift
import io.github.zahakj.tandem.ui.GiftMotion
import io.github.zahakj.tandem.ui.GiftParts
import io.github.zahakj.tandem.ui.Glyph
import io.github.zahakj.tandem.ui.GlyphIcon
import io.github.zahakj.tandem.ui.Palette
import io.github.zahakj.tandem.ui.Themes
import io.github.zahakj.tandem.ui.TileFaces
import io.github.zahakj.tandem.ui.WidgetArea
import io.github.zahakj.tandem.ui.WidgetKinds
import io.github.zahakj.tandem.ui.WidgetPicture
import io.github.zahakj.tandem.ui.WidgetStyles
import io.github.zahakj.tandem.ui.isRtl
import io.github.zahakj.tandem.ui.showcaseStill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/*
 * The 0.20 deck's pictures: the new home, with made-up games drawn here. The screen's edge, the frames' colors, the clocks
 * and the presents are the real ones. Each is on a loop of its own; Reduce motion holds it on its most telling moment.
 */

private val Shell = Color(0xFF15131D)
private val OnArt = Color(0xFFF7F4FF)

private fun ease(t: Float, a: Float, b: Float): Float = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Which of [n] equal turns of the loop it is. */
@Composable
private fun turn(t: State<Float>, n: Int): Int {
    val at by remember(t, n) { derivedStateOf { (t.value * n).toInt().coerceIn(0, n - 1) } }
    return at
}

@Composable
private fun Label(text: String, color: Color, modifier: Modifier = Modifier, big: Boolean = false) = FitText(
    text, (if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium).copy(fontWeight = FontWeight.ExtraBold), modifier, color = color, minScale = 0.55f,
)

// --- The games --------------------------------------------------------------------------------------------------

/** A made-up game: its [name], the [color] its tile's frame takes, and its picture. */
private class Game020(val name: String, val color: Color, val art: Bitmap) {
    val image = art.asImageBitmap()
    private val shader = BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = this@Game020.shader }
    private val place = Matrix()

    /** The picture filling [r], cut to its middle and round at the corners. */
    fun draw(scope: DrawScope, r: Rect, corner: Float, alpha: Float) = scope.drawIntoCanvas { c ->
        val s = maxOf(r.width / art.width, r.height / art.height)
        place.setScale(s, s)
        place.postTranslate(r.center.x - art.width * s / 2, r.center.y - art.height * s / 2)
        shader.setLocalMatrix(place)
        paint.alpha = (alpha * 255).toInt()
        c.nativeCanvas.drawRoundRect(r.left, r.top, r.right, r.bottom, corner, corner, paint)
    }
}

private val Names020 = listOf("Comet Courier", "Star Drift", "Drift Island", "Lantern Bay", "Meadow Makers", "Night Bloom") // tx-ok: made-up games
private val Colors020 = listOf(Color(0xFFE8854F), Color(0xFF2FA38F), Color(0xFF4B8FDB), Color(0xFFD9A53C), Color(0xFF6FB84A), Color(0xFFC14E9B))

private fun drawGame(i: Int): Game020 {
    val w = 640f; val h = 360f
    val b = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(b)
    val own = Colors020[i]
    val night = i == 1 || i == 3 || i == 5
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val high = lerp(own, if (night) Color(0xFF120E2E) else Color.White, if (night) 0.72f else 0.1f)
    val low = lerp(own, Color(0xFFFFF0D0), if (night) 0.12f else 0.6f)
    p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h, high.toArgb(), low.toArgb(), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w, h, p); p.shader = null
    fun ink(color: Color) { p.color = color.toArgb() }
    fun shape(vararg at: Float) = c.drawPath(android.graphics.Path().apply { moveTo(at[0], at[1]); for (k in 2 until at.size step 2) lineTo(at[k], at[k + 1]); close() }, p)
    /** Ground that rises and falls, [deep] of the way down. */
    fun ground(deep: Float, sway: Float, step: Float, color: Color) {
        ink(color)
        c.drawPath(android.graphics.Path().apply {
            moveTo(0f, h); for (k in 0..64) lineTo(w * k / 64, h * deep + sway * sin(k / 64f * step + i)); lineTo(w, h); close()
        }, p)
    }
    val dark = lerp(own, Color(0xFF1B1030), 0.68f)
    if (night) { ink(Color.White.copy(alpha = 0.7f)); for (k in 0..40) c.drawCircle((k * 157 % 640).toFloat(), (k * 83 % 200).toFloat(), 1f + k % 3 * 0.6f, p) }
    when (i) {
        0 -> { // a low sun behind two rows of mountains
            ink(Color(0xFFFFEBD2)); c.drawCircle(345f, 138f, 62f, p)
            ink(lerp(own, dark, 0.4f)); shape(0f, 260f, 110f, 150f, 210f, 245f, 300f, 165f, 420f, 262f, 540f, 140f, 640f, 230f, 640f, 360f, 0f, 360f)
            ink(dark); shape(0f, 300f, 160f, 225f, 290f, 300f, 400f, 232f, 530f, 305f, 640f, 260f, 640f, 360f, 0f, 360f)
        }
        1 -> { // a planet and its ring
            ink(lerp(own, Color.White, 0.3f)); c.drawCircle(320f, 160f, 82f, p)
            ink(lerp(own, Color.White, 0.08f)); c.drawCircle(338f, 176f, 62f, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 11f; ink(Color(0xFFDFF8EE))
            c.save(); c.rotate(-17f, 320f, 160f); c.drawArc(182f, 128f, 458f, 192f, -28f, 236f, false, p); c.restore(); p.style = Paint.Style.FILL
            ground(0.86f, 12f, 9f, dark)
        }
        2 -> { // a boat on the sea
            ink(Color(0xFFFFF6DC)); c.drawCircle(262f, 92f, 42f, p)
            ground(0.58f, 0f, 1f, lerp(own, dark, 0.25f)); ground(0.72f, 7f, 22f, lerp(own, dark, 0.5f))
            ink(Color.White); shape(330f, 96f, 330f, 236f, 246f, 236f); ink(Color(0xFFFFC9A8)); shape(342f, 122f, 342f, 236f, 408f, 236f)
            ink(Color(0xFF7B3F3A)); shape(232f, 246f, 424f, 246f, 396f, 284f, 262f, 284f)
            ground(0.82f, 6f, 26f, dark)
        }
        3 -> { // lanterns over a harbor
            for ((x, y, r) in listOf(Triple(318f, 128f, 40f), Triple(212f, 82f, 24f), Triple(430f, 96f, 28f), Triple(262f, 218f, 18f), Triple(398f, 204f, 20f), Triple(90f, 140f, 22f), Triple(556f, 168f, 26f))) {
                ink(Color(0xFFFFD98A).copy(alpha = 0.22f)); c.drawCircle(x, y, r * 1.7f, p)
                ink(Color(0xFFFFC65C)); c.drawRoundRect(x - r * 0.72f, y - r, x + r * 0.72f, y + r, r * 0.4f, r * 0.4f, p)
                ink(Color(0xFFFFF2C4)); c.drawRoundRect(x - r * 0.34f, y - r * 0.55f, x + r * 0.34f, y + r * 0.7f, r * 0.3f, r * 0.3f, p)
            }
            ground(0.84f, 5f, 20f, dark)
        }
        4 -> { // two balloons over the fields
            for ((x, y, r) in listOf(Triple(290f, 120f, 62f), Triple(412f, 92f, 34f))) {
                ink(Color(0xFFF26D5B)); c.drawCircle(x, y, r, p); shape(x - r * 0.84f, y + r * 0.54f, x + r * 0.84f, y + r * 0.54f, x + r * 0.2f, y + r * 1.3f, x - r * 0.2f, y + r * 1.3f)
                ink(Color(0xFFFFE3A6)); c.drawOval(x - r * 0.36f, y - r, x + r * 0.36f, y + r * 1.1f, p)
                ink(Color(0xFF6B4630)); c.drawRoundRect(x - r * 0.22f, y + r * 1.42f, x + r * 0.22f, y + r * 1.75f, 4f, 4f, p)
            }
            ground(0.74f, 16f, 7f, lerp(own, dark, 0.15f)); ground(0.86f, 14f, 9f, lerp(own, dark, 0.5f))
        }
        else -> { // a moon over firs
            ink(Color(0xFFFFE1F2)); c.drawCircle(330f, 122f, 58f, p)
            for (k in 0..12) { val x = k * 54f; val y = 176f + (k * 37 % 50); ink(if (k % 2 == 0) lerp(own, dark, 0.55f) else dark); shape(x - 46f, 360f, x, y, x + 46f, 360f) }
        }
    }
    return Game020(Names020[i], own, b)
}

/** Each game in its plain color, for the moment before its picture is drawn: nothing stands empty. */
private val Plain020 by lazy { Names020.indices.map { i -> Game020(Names020[i], Colors020[i], Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(Colors020[i].toArgb()) }) } }

/** The pictures are drawn (the tests wait for them). */
internal val drawn020 get() = drawn != null

/** Drawn once off the main thread as the first slide opens, and let go with the last. */
@Volatile private var drawn: List<Game020>? = null
private var readers = 0

@Composable
private fun games(): List<Game020> {
    val g by produceState(drawn) { if (value == null) value = withContext(Dispatchers.Default) { List(Names020.size, ::drawGame) }.also { if (readers > 0) drawn = it } }
    DisposableEffect(Unit) { readers++; onDispose { if (--readers == 0) drawn = null } }
    return g ?: Plain020
}

/** A tile of the grid: [g] in a frame [edge] wide of its own color. [lit]: how far it has the highlight. */
private fun DrawScope.tile(g: Game020, r: Rect, corner: Float, edge: Float, dark: Boolean, ground: Color, lit: Float = 0f, alpha: Float = 1f) {
    if (edge > 0.2f) {
        drawRoundRect(TileFaces.tone(g.color, lit, dark, ground), r.topLeft, r.size, CornerRadius(corner), alpha = alpha)
        drawRoundRect(Color.White.copy(alpha = (if (dark) 0.14f else 0.6f) * alpha), r.topLeft, r.size, CornerRadius(corner), style = Stroke(1.dp.toPx()))
    }
    g.draw(this, r.deflate(edge), (corner - edge).coerceAtLeast(0f), alpha)
}

/** The highlight round [r]. */
private fun DrawScope.ring(r: Rect, corner: Float, color: Color) {
    val out = 3.dp.toPx()
    drawRoundRect(color, Offset(r.left - out, r.top - out), Size(r.width + out * 2, r.height + out * 2), CornerRadius(corner + out), style = Stroke(2.dp.toPx()))
}

/** A cut-out kite in [r], on nothing but its shadow. */
private fun DrawScope.kite(r: Rect, up: Float, alpha: Float = 1f) {
    val s = r.width
    scale(1f, 0.2f, Offset(r.center.x, r.bottom - s * 0.05f)) { drawCircle(Color.Black.copy(alpha = 0.26f * alpha), s * (0.27f - 0.04f * up), Offset(r.center.x, r.bottom - s * 0.05f)) }
    val y = r.top - up * s * 0.05f
    fun side(color: Color, vararg at: Float) = drawPath(Path().apply { moveTo(r.left + at[0] * s, y + at[1] * s); for (k in 2 until at.size step 2) lineTo(r.left + at[k] * s, y + at[k + 1] * s); close() }, color, alpha)
    side(Color(0xFF8E6BE8), 0.49f, 0.03f, 0.5f, 0.35f, 0.16f, 0.39f); side(Color(0xFFB49BF2), 0.49f, 0.03f, 0.83f, 0.35f, 0.5f, 0.35f)
    side(Color(0xFF5B3FB0), 0.16f, 0.39f, 0.5f, 0.35f, 0.5f, 0.83f); side(Color(0xFF7350CF), 0.83f, 0.35f, 0.5f, 0.35f, 0.5f, 0.83f)
}

/** The screen's edge, hanging from the top or standing at the [foot], come out of it by [k]. */
private fun DrawScope.edge(k: Float, foot: Boolean, tray: Float, out: Float, rest: Float, side: Float, color: Color, line: Color, bend: Float = 15.dp.toPx()) {
    if (k <= 0f) return
    val path = Path()
    val rail = (if (foot) 4.dp else 2.dp).toPx()
    EdgeBar.outline(path, size.width, rail + (rest - rail) * k, rail * k, tray, side, side, bend, rail + (out - rail) * k, past = 3.dp.toPx())
    scale(1f, if (foot) -1f else 1f) { drawPath(path, color, alpha = ease(k, 0f, 0.3f)); drawPath(path, line.copy(alpha = line.alpha * k), style = Stroke(1.dp.toPx())) }
}

@Composable
private fun Screen(modifier: Modifier, content: @Composable BoxScope.() -> Unit) =
    Box(modifier.clip(RoundedCornerShape(13.dp)).background(Shell).padding(4.dp).clip(RoundedCornerShape(9.dp)).background(Palette.Night), content = content)

/** A button's letter in its round; [down]: how far it is pressed. */
@Composable
private fun Key(letter: String, color: Color, size: Dp = 24.dp, down: () -> Float = { 0f }) = Box(
    Modifier.size(size).graphicsLayer { val s = 1f - 0.16f * down(); scaleX = s; scaleY = s }.clip(CircleShape).background(color), contentAlignment = Alignment.Center,
) { Label(letter, Palette.OnAccent) }

/** What the picture shows by turns, each with its name; the one on show is lit. */
@Composable
private fun Turns(names: List<String>, at: Int, color: Color) = Row(Modifier.fillMaxWidth().height(20.dp), Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
    names.forEachIndexed { i, name ->
        Row(Modifier.fillMaxHeight().arrive(1 + i), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (i == at) Palette.readable(color) else Palette.Muted.copy(alpha = 0.5f)))
            Spacer(Modifier.width(7.dp))
            Label(name, if (i == at) Palette.Text else Palette.Muted)
        }
    }
}

// --- 1. One big picture above -----------------------------------------------------------------------------------

/** The highlight goes along the games below, and each fills the screen above. */
@Composable
internal fun BigAboveVisual() {
    val t = rememberLoop(14_000, still = 0.05f)
    val games = games()
    val still = showcaseStill()
    val rtl = isRtl
    val way = listOf(0, 1, 2, 5, 4)
    val on = way[turn(t, way.size)]
    val lit = Palette.readable(Palette.Accent)
    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        Screen(Modifier.size(222.dp, 126.dp).arrive(0)) {
            // The next comes up over the last, which goes once it is covered; one name has gone before the other comes.
            AnimatedContent(on, Modifier.fillMaxSize(), { fadeIn(tween(if (still) 0 else 520)) togetherWith fadeOut(tween(1, if (still) 0 else 520)) }, label = "wn-above") { i ->
                Image(games[i].image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Shell.copy(alpha = 0.8f))))
            AnimatedContent(on, Modifier.align(Alignment.BottomStart).padding(horizontal = 11.dp, vertical = 8.dp), { fadeIn(tween(if (still) 0 else 200, if (still) 0 else 220)) togetherWith fadeOut(tween(if (still) 0 else 180)) using null }, label = "wn-above-name") { i ->
                Label(games[i].name, OnArt, big = true)
            }
        }
        Box(Modifier.size(96.dp, 4.dp).background(lerp(Shell, Color.White, 0.14f)))
        Screen(Modifier.size(136.dp, 100.dp).arrive(1)) {
            val col by animateFloatAsState((on % 3).toFloat(), tween(if (still) 0 else 260), label = "wn-col")
            val row by animateFloatAsState((on / 3).toFloat(), tween(if (still) 0 else 260), label = "wn-row")
            val dark = Themes.live.dark; val ground = Palette.Night.copy(alpha = 1f)
            Canvas(Modifier.fillMaxSize()) {
                val side = 33.dp.toPx(); val gap = 8.dp.toPx(); val corner = side * 0.28f
                val x0 = (size.width - side * 3 - gap * 2) / 2; val y0 = (size.height - side * 2 - gap) / 2
                fun at(c: Float, r: Float) = Rect(Offset(x0 + (if (rtl) 2 - c else c) * (side + gap), y0 + r * (side + gap)), Size(side, side))
                for (i in 0..5) tile(games[i], at((i % 3).toFloat(), (i / 3).toFloat()), corner, 0f, dark, ground)
                ring(at(col, row), corner, lit)
            }
        }
    }
}

// --- 2. The bar in the screen's edge ----------------------------------------------------------------------------

/** The bar and the dock go from floating over the home into the edges of the screen. */
@Composable
internal fun EdgeVisual() {
    val t = rememberLoop(11_000, still = 0.6f)
    val games = games()
    val rtl = isRtl
    fun k() = ease(t.value, 0.3f, 0.4f) * (1f - ease(t.value, 0.9f, 0.98f))
    val inEdge by remember { derivedStateOf { t.value in 0.34f..0.95f } }
    val card = Palette.Card.copy(alpha = 1f); val line = Palette.Text.copy(alpha = 0.18f)
    val lit = Palette.readable(Palette.Accent)
    val dark = Themes.live.dark; val ground = Palette.Night.copy(alpha = 1f)
    Column(Modifier.fillMaxSize()) {
        Screen(Modifier.fillMaxWidth().height(202.dp).arrive(0)) {
            Canvas(Modifier.fillMaxSize()) {
                val side = 72.dp.toPx(); val gap = 11.dp.toPx()
                val x0 = (size.width - side * 4 - gap * 3) / 2; val y0 = (size.height - side) / 2 - 4.dp.toPx()
                for (i in 0..3) {
                    val r = Rect(Offset(x0 + (if (rtl) 3 - i else i) * (side + gap), y0), Size(side, side))
                    tile(games[listOf(2, 0, 4, 5)[i]], r, side * 0.26f, 0f, dark, ground)
                    if (i == 1) ring(r, side * 0.26f, lit)
                }
                val q = k()
                // Floating, until they are in the edge.
                val bar = Size(150.dp.toPx(), 25.dp.toPx()); val dock = Size(170.dp.toPx(), 36.dp.toPx())
                fun pill(s: Size, y: Float) {
                    drawRoundRect(card, Offset((size.width - s.width) / 2, y), s, CornerRadius(s.height / 2), alpha = 1f - ease(q, 0.3f, 1f))
                    drawRoundRect(line.copy(alpha = line.alpha * (1f - q)), Offset((size.width - s.width) / 2, y), s, CornerRadius(s.height / 2), style = Stroke(1.dp.toPx()))
                }
                pill(bar, 5.dp.toPx()); pill(dock, size.height - dock.height - 5.dp.toPx())
                edge(q, false, bar.width, 33.dp.toPx(), 2.dp.toPx(), 0f, card, line)
                edge(q, true, dock.width, 45.dp.toPx(), 32.dp.toPx(), 44.dp.toPx(), card, line)
                // The dock's apps.
                val app = 26.dp.toPx(); val step = 32.dp.toPx()
                for (i in 0..4) {
                    val c = listOf(Color(0xFFF2A65A), Color(0xFF6FB8E8), Color(0xFF8FCB7A), Color(0xFFE88BAA), Color(0xFFA794EE))[i]
                    drawRoundRect(c, Offset(size.width / 2 + (i - 2) * step - app / 2, size.height - 10.dp.toPx() - app), Size(app, app), CornerRadius(app * 0.3f))
                }
            }
            Row(Modifier.align(Alignment.TopCenter).padding(top = 5.dp).height(25.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                listOf(Glyph.Home, Glyph.Trophy, Glyph.Journal, Glyph.Image, Glyph.Grid).forEachIndexed { i, g -> Box(Modifier.size(15.dp)) { GlyphIcon(g, if (i == 0) lit else Palette.Text) } }
            }
            Box(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 6.dp)) { Key("X", Palette.readable(Palette.Sky), 19.dp) }
            Box(Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 6.dp)) { Key("Y", Palette.readable(Palette.Butter), 19.dp) }
        }
        Spacer(Modifier.height(10.dp))
        Turns(listOf(Tx.s(R.string.home_dock_style_bar), Tx.s(R.string.look_bar_style_edge)), if (inEdge) 1 else 0, Palette.Lavender)
    }
}

// --- 3. Frames, and a picture without a tile --------------------------------------------------------------------

/** The same icons with no frame, a thin and a thick one; the kite among them stands free. */
@Composable
internal fun FramesVisual() {
    val t = rememberLoop(12_000, still = 0.8f)
    val games = games()
    val still = showcaseStill()
    val rtl = isRtl
    val at = turn(t, 3)
    val share by animateFloatAsState(TileFrame.share(TileFrame.ids[at]), tween(if (still) 0 else 320), label = "wn-frame")
    val dark = Themes.live.dark; val ground = Palette.Card.copy(alpha = 1f)
    Column(Modifier.fillMaxSize(), Arrangement.Center) {
        Box(Modifier.fillMaxWidth().height(174.dp).arrive(0)) {
            Canvas(Modifier.fillMaxSize()) {
                val side = 78.dp.toPx(); val gap = 12.dp.toPx(); val x0 = (size.width - side * 4 - gap * 3) / 2
                listOf(0, 1, 2, 3, 4, 5, -1, 1).forEachIndexed { i, g ->
                    val c = i % 4
                    val r = Rect(Offset(x0 + (if (rtl) 3 - c else c) * (side + gap), 1.dp.toPx() + (i / 4) * (side + gap)), Size(side, side))
                    if (g < 0) kite(r, 0.5f + 0.5f * sin(t.value * 6 * PI.toFloat()))
                    else tile(games[g], r, side * 0.28f, side * share, dark, ground)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Turns(listOf(Tx.s(R.string.look_tile_frame_none), Tx.s(R.string.look_tile_frame_thin), Tx.s(R.string.look_tile_frame_thick)), at, Palette.Peach)
    }
}

// --- 4. Pocket --------------------------------------------------------------------------------------------------

/** Where each icon stands on the plain grid and in Pocket: column, row, width and height in cells. The kite is game -1, the folder -2. */
private val Places020 = listOf(
    Triple(0, listOf(0, 0), listOf(0, 0, 2, 1)), Triple(-2, listOf(1, 0), listOf(2, 0, 1, 1)), Triple(4, listOf(2, 0), listOf(3, 0, 1, 1)),
    Triple(1, listOf(3, 0), listOf(0, 1, 1, 1)), Triple(5, listOf(0, 1), listOf(1, 1, 1, 2)), Triple(-1, listOf(1, 1), listOf(2, 1, 1, 1)),
    Triple(2, listOf(2, 1), listOf(3, 1, 1, 1)), Triple(3, listOf(3, 1), listOf(0, 2, 1, 1)), Triple(4, listOf(0, 2), listOf(2, 2, 1, 1)), Triple(1, listOf(1, 2), listOf(3, 2, 1, 1)),
)

/** A puts the whole setup on, Y takes it off again. The icons go small and come back in their new places, so none crosses another. */
@Composable
internal fun PocketVisual() {
    val t = rememberLoop(13_000, still = 0.5f)
    val games = games()
    val rtl = isRtl
    fun k() = ease(t.value, 0.14f, 0.23f) * (1f - ease(t.value, 0.78f, 0.87f))
    val dark = Themes.live.dark; val ground = Palette.Night.copy(alpha = 1f)
    val card = Palette.Card.copy(alpha = 1f); val line = Palette.Text.copy(alpha = 0.18f)
    val lit = Palette.readable(Palette.Accent); val folder = Palette.readable(Palette.Sky)
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Screen(Modifier.size(250.dp, 224.dp).arrive(0)) {
            Canvas(Modifier.fillMaxSize()) {
                val q = k()
                val side = 50.dp.toPx(); val gap = 7.dp.toPx(); val corner = side * 0.28f; val on = q >= 0.5f; val frame = if (on) side * TileFrame.share(TileFrame.THICK) else 0f
                val shown = kotlin.math.abs(q * 2 - 1); val less = (1f - shown) * side * 0.12f
                val x0 = (size.width - side * 4 - gap * 3) / 2; val y0 = 41.dp.toPx()
                fun place(c: Int, r: Int, w: Int, h: Int): Rect {
                    val wide = side * w + gap * (w - 1)
                    val x = x0 + c * (side + gap)
                    return Rect(Offset(if (rtl) size.width - x - wide else x, y0 + r * (side + gap)), Size(wide, side * h + gap * (h - 1)))
                }
                for ((g, a, b) in Places020) {
                    val r = (if (on) place(b[0], b[1], b[2], b[3]) else place(a[0], a[1], 1, 1)).deflate(less)
                    when (g) {
                        -1 -> if (on) kite(r, 0.4f, shown) else { drawRoundRect(Color(0xFFCFC3F5), r.topLeft, r.size, CornerRadius(corner), alpha = shown); kite(r.deflate(side * 0.1f), 0f, shown) }
                        -2 -> {
                            if (on) drawRoundRect(TileFaces.tone(folder, 0f, dark, ground), r.topLeft, r.size, CornerRadius(corner), alpha = shown)
                            drawRoundRect(folder, r.topLeft + Offset(frame, frame), Size(r.width - frame * 2, r.height - frame * 2), CornerRadius((corner - frame).coerceAtLeast(0f)), alpha = shown)
                            val s = side * 0.27f; val m = side * 0.07f
                            for (i in 0..3) games[listOf(2, 3, 0, 5)[i]].draw(this, Rect(Offset(r.center.x + (if (i % 2 == 0) -s - m / 2 else m / 2), r.center.y + (if (i < 2) -s - m / 2 else m / 2)), Size(s, s)), s * 0.28f, shown)
                        }
                        else -> tile(games[g], r, corner, frame, dark, ground, alpha = shown)
                    }
                    if (g == 0) {
                        // Dark at the foot of the wide one, for its words.
                        val i = r.deflate(frame)
                        if (on) drawRoundRect(Brush.verticalGradient(0.15f to Color.Transparent, 0.65f to Shell.copy(alpha = 0.72f), 1f to Shell.copy(alpha = 0.85f), startY = i.top, endY = i.bottom), i.topLeft, i.size, CornerRadius((corner - frame).coerceAtLeast(0f)), alpha = shown)
                        ring(r, corner, lit.copy(alpha = shown))
                    }
                }
                val bar = Size(128.dp.toPx(), 24.dp.toPx())
                drawRoundRect(card, Offset((size.width - bar.width) / 2, 6.dp.toPx()), bar, CornerRadius(bar.height / 2), alpha = 1f - ease(q, 0.3f, 1f))
                edge(q, false, bar.width, 32.dp.toPx(), 32.dp.toPx(), 30.dp.toPx(), card, line, bend = 8.dp.toPx())
            }
            Row(Modifier.align(Alignment.TopCenter).padding(top = 6.dp).height(24.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                listOf(Glyph.Gamepad, Glyph.Trophy, Glyph.Journal, Glyph.Image, Glyph.Grid).forEachIndexed { i, g -> Box(Modifier.size(14.dp)) { GlyphIcon(g, if (i == 0) lit else Palette.Text) } }
            }
            for ((g, side) in listOf(Glyph.Search to Alignment.TopStart, Glyph.Heart to Alignment.TopEnd)) Box(Modifier.align(side).padding(horizontal = 9.dp, vertical = 10.dp).size(14.dp).graphicsLayer { alpha = k() }) { GlyphIcon(g, Palette.Text) }
            // The words of the last played game, once its tile is wide.
            Column(Modifier.padding(start = 21.dp, top = 41.dp).size(86.dp, 44.dp).graphicsLayer { alpha = ease(k(), 0.7f, 1f) }, Arrangement.Bottom) {
                Label(Names020[0], OnArt, Modifier.fillMaxWidth().height(12.dp))
                Label(Tx.p(R.plurals.common_hours_ago, 2), OnArt.copy(alpha = 0.85f), Modifier.fillMaxWidth().height(12.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), Arrangement.spacedBy(18.dp)) {
            fun press(from: Float) = ease(t.value, from, from + 0.02f) * (1f - ease(t.value, from + 0.03f, from + 0.06f))
            val on by remember { derivedStateOf { t.value in 0.14f..0.78f } }
            Row(Modifier.fillMaxWidth().height(26.dp).arrive(1), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Key("A", Palette.readable(Palette.Mint)) { press(0.11f) }
                Label(Tx.s(R.string.whatsnew_0200_pocket_short), if (on) Palette.Muted else Palette.Text, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth().height(26.dp).arrive(2), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Key("Y", Palette.readable(Palette.Butter)) { press(0.75f) }
                Label(Tx.s(R.string.grid_undo), if (on) Palette.Text else Palette.Muted, Modifier.weight(1f))
            }
        }
    }
}

// --- 5. Widgets in styles ---------------------------------------------------------------------------------------

private val Clocks020 = listOf("numerals", "dots", "number", "blocks", "flip", "pixel")

/** Tandem's own clock, in one style after another. */
@Composable
internal fun ClocksVisual() {
    val t = rememberLoop(15_000, still = 0.05f)
    val at = turn(t, Clocks020.size)
    val still = showcaseStill()
    val kind = remember { WidgetKinds.byId("clock")!! }
    val styles = remember { Clocks020.map { id -> kind.styles.first { it.id == id } } }
    fun clock(i: Int, size: WidgetSize) = WidgetStyles.wear(Widget("wn-$i", "clock", size, WidgetPlace.Grid), kind, styles[i])
    val lit = Palette.readable(Palette.Accent)
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(190.dp).arrive(0), horizontalAlignment = Alignment.CenterHorizontally) {
            Crossfade(at, Modifier.size(190.dp), animationSpec = tween(if (still) 0 else 320), label = "wn-clock") { i ->
                WidgetPicture(remember(i) { clock(i, WidgetSize.Wide) }, WidgetArea.Top, DpSize(190.dp, 190.dp))
            }
            Spacer(Modifier.height(10.dp))
            Label(styles[at].name, Palette.Text, Modifier.height(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (r in 0..2) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (c in 0..1) {
                    val i = r * 2 + c
                    Box(Modifier.size(68.dp).arrive(1 + i).drawBehind { if (i == at) ring(Rect(Offset.Zero, size), 14.dp.toPx(), lit) }) {
                        WidgetPicture(remember(i) { clock(i, WidgetSize.Small) }, WidgetArea.Top, DpSize(68.dp, 68.dp))
                    }
                }
            }
        }
    }
}

// --- 6. Presents keep their secret ------------------------------------------------------------------------------

private const val SecretMs = 11_000

/** The same new game in a folder, a widget and Play next: paper everywhere, until it is opened. */
@Composable
internal fun SecretVisual() {
    val t = rememberLoop(SecretMs, still = 0.3f)
    val games = games()
    val look = Themes.live
    val gift = remember(look) { Gift.papers(look.lavender, look.accent, look.dark)[0] }
    val sizes = listOf(DpSize(42.dp, 56.dp), DpSize(92.dp, 64.dp), DpSize(82.dp, 108.dp))
    val density = LocalDensity.current
    val parts by produceState<List<GiftParts>?>(null, gift, density) {
        value = withContext(Dispatchers.Default) { sizes.map { s -> with(density) { GiftParts(s.width.roundToPx(), s.height.roundToPx(), gift) } } }
    }
    fun ms() = if (t.value > 0.95f) 0f else ((t.value - 0.45f) * SecretMs).coerceAtLeast(0f)
    @Composable fun Present(i: Int) {
        val motion = remember { GiftMotion() }
        val ready = parts
        Box(Modifier.size(sizes[i]).graphicsLayer {
            alpha = 1f - ease(t.value, 0.91f, 0.945f) + ease(t.value, 0.96f, 0.995f)
            val s = 1f + 0.05f * GiftMotion.rise(ms()); scaleX = s; scaleY = s
        }.clip(RoundedCornerShape(9.dp))) {
            if (ready == null) Box(Modifier.fillMaxSize().background(Palette.Lavender)) else {
                Image(games[4].image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Spacer(Modifier.fillMaxSize().clipToBounds().drawBehind { drawIntoCanvas { c -> motion.draw(c.nativeCanvas, ready[i], size.width, size.height, ms()) } })
            }
        }
    }
    @Composable fun Other(i: Int) = Box(Modifier.size(sizes[0]).clip(RoundedCornerShape(9.dp))) { Image(games[i].image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    /** A line of words, which says nothing of the game either. */
    @Composable fun Line(wide: Dp) = Box(Modifier.size(wide, 7.dp).clip(CircleShape).background(Palette.Muted.copy(alpha = 0.35f)))
    val places = listOf(
        Tx.s(R.string.home_spot_folder) to @Composable {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Other(0); Present(0) }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Other(2); Other(5) }
        },
        Tx.s(R.string.studio_part_widgets) to @Composable {
            Present(1)
            Spacer(Modifier.height(12.dp)); Line(92.dp)
            Spacer(Modifier.height(8.dp)); Line(56.dp)
        },
        Tx.s(R.string.playnext_title) to @Composable {
            Present(2)
            Spacer(Modifier.height(12.dp)); Line(64.dp)
        },
    )
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        places.forEachIndexed { i, (name, inside) ->
            Column(Modifier.width(110.dp).arrive(i), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.size(110.dp, 156.dp).clip(RoundedCornerShape(18.dp)).background(Palette.CardHigh), Arrangement.Center, Alignment.CenterHorizontally) { inside() }
                Spacer(Modifier.height(10.dp))
                Label(name, Palette.Text, Modifier.height(20.dp))
            }
        }
    }
}
