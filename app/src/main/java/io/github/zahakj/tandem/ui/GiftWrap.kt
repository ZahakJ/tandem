package io.github.zahakj.tandem.ui

import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The papers of those of [games] that are new, drawn ahead for covers of [w] x [h] px while presents stand on the page: four to a system, small ones. */
internal suspend fun warmPapers(games: List<Game>, w: Int, h: Int) {
    if (w <= 0 || h <= 0) return
    for (g in games.filter(NewWrap::has).map(Gift::of).distinct()) if (GiftPictures.whole(g, w, h) == null) onTable { GiftPictures.makeWhole(g, w, h) }
}

/** Presents are drawn here, away from the frames, never more than two at a time. */
@OptIn(ExperimentalCoroutinesApi::class)
private val Table = Dispatchers.Default.limitedParallelism(2)

/** [draw] at the table. One that is ready only after the last present left is given back at once. */
private suspend fun <T> onTable(draw: () -> T): T = try { withContext(Table) { draw() } } finally { NewWrap.tidy() }

internal val calmOnly: Boolean get() = Themes.still || Store.settings.reduceMotion

/** The cover rises a touch as its paper comes off. Nothing at all, no layer either, on a cover that isn't being opened. */
@Composable
internal fun Modifier.risesOpen(game: Game): Modifier {
    val o by remember(game.key) { derivedStateOf { NewWrap.openingOf(game.key) } }
    val now = o ?: return this
    return graphicsLayer { val k = if (calmOnly) 1f else 1f + 0.055f * GiftMotion.rise(now.ms); scaleX = k; scaleY = k }
}

/**
 * The paper over [game]'s cover while it is wrapped, and its coming off once it is opened ([NewWrap.press]); it fills the cover.
 * Not where it [stands] for the game (a widget, a folder's icon): a press opens nothing there, and it only fades as the
 * game is opened elsewhere. [small]: a present would be a smudge, so the paper alone.
 */
@Composable
internal fun WrapOver(game: Game, stands: Boolean = true, small: Boolean = false) {
    // By this game alone: opening one leaves every other cover as it is.
    val on by remember(game.key) { derivedStateOf { NewWrap.hides(game) } }
    if (!on) return
    val face = remember(game.key) { NewWrap.Face(game.key) }
    DisposableEffect(face, stands) {
        if (stands) NewWrap.stands(face) else NewWrap.quiet++
        onDispose { if (stands) NewWrap.gone(face) else { NewWrap.quiet--; NewWrap.tidy() } }
    }
    val opening by remember(game.key) { derivedStateOf { NewWrap.openingOf(game.key) } }
    val lit by remember(game.key) { derivedStateOf { (Selection.current as? Selected.GameItem)?.game?.key == game.key } }
    val gift = Gift.of(game)
    var size by remember { mutableStateOf(IntSize.Zero) }
    var whole by remember(gift) { mutableStateOf(if (size == IntSize.Zero) null else GiftPictures.whole(gift, size.width, size.height)) }
    var parts by remember(gift) { mutableStateOf<GiftParts?>(null) }
    val still = calmOnly
    LaunchedEffect(gift, size, small) {
        if (small || size.width <= 0 || size.height <= 0) return@LaunchedEffect
        GiftPictures.whole(gift, size.width, size.height)?.let { whole = it; return@LaunchedEffect }
        // While a tile grows or shrinks the one there is stretched with it.
        if (whole != null) delay(140)
        whole = onTable { GiftPictures.makeWhole(gift, size.width, size.height) }
    }
    // Its parts are laid ready as the highlight comes, so the press finds them.
    val ready = stands && (lit || opening != null) && !still
    LaunchedEffect(gift, size, ready, opening != null) {
        if (!ready) { parts = null; return@LaunchedEffect }
        // The ones it began to open with go on to the end, stretched if need be.
        if (size.width <= 0 || size.height <= 0 || opening != null && parts != null) return@LaunchedEffect
        GiftPictures.parts(gift, size.width, size.height)?.let { parts = it; return@LaunchedEffect }
        // Not for every size of a tile that grows with the highlight; pressed, they are needed now.
        if (opening == null) delay(140)
        parts = onTable { GiftPictures.makeParts(gift, size.width, size.height) }
    }
    if (stands) opening?.let { Opens(game.key, it) }
    val motion = remember { GiftMotion() }
    val paper = Color(gift.paper)
    Spacer(
        Modifier.fillMaxSize().onSizeChanged { size = it }.onPlaced { face.place = it }.clipToBounds().drawBehind {
            val o = opening
            // Just opened, drawn once more before it is taken away: nothing, never the closed present again.
            if (o == null && !NewWrap.has(game)) return@drawBehind
            val ms = o?.ms ?: 0f
            val w = this.size.width; val h = this.size.height
            val p = parts
            // Made anew (a rail stepping on), it has its paper from its very first frame: the picture is there, only not yet given to it.
            val there = whole ?: if (small) null else GiftPictures.near(gift, w.toInt(), h.toInt())
            drawIntoCanvas { c ->
                val n = c.nativeCanvas
                when {
                    o != null && ms > 0f && p != null && !still -> motion.draw(n, p, w, h, ms)
                    there != null -> motion.closed(n, there, w, h, if (o == null) 1f else if (still) 1f - ms / Opening.STILL else 1f - GiftMotion.ease(400f, 700f, ms))
                    o == null || ms < 300f -> drawRect(paper)
                    else -> Unit
                }
            }
        },
    )
}

/**
 * What lies under the paper of [game]'s present: not drawn while it is closed, and there from the moment it opens. A tile that is dimmed
 * piece by piece (Spotlight's rail, one row, Orbit) let it show through the paper. Null: no present can be over it here.
 */
@Composable
internal fun Modifier.underPaper(game: Game?): Modifier {
    if (game == null) return this
    val on by remember(game.key) { derivedStateOf { NewWrap.hides(game) } }
    return if (!on) this else drawWithContent { if (!NewWrap.has(game) || NewWrap.openingOf(game.key) != null) drawContent() }
}

/** Its time goes on for as long as something shows it. */
@Composable
private fun Opens(key: String, o: Opening) {
    val end = if (calmOnly) Opening.STILL else Opening.LENGTH
    LaunchedEffect(o) {
        while (o.ms < end) withFrameNanos { o.tick(it) }
        NewWrap.done(key, o)
    }
}

/**
 * The paper round the spine of [game]'s case, while it is wrapped, and its coming off. It stands like a cover does: the presents' pictures stay
 * for the whole shelf, and "Unwrap all" goes along it.
 */
@Composable
internal fun WrapSpine(game: Game) {
    val on by remember(game.key) { derivedStateOf { NewWrap.hides(game) } }
    if (!on) return
    val face = remember(game.key) { NewWrap.Face(game.key) }
    DisposableEffect(face) { NewWrap.stands(face); onDispose { NewWrap.gone(face) } }
    val gift = Gift.of(game)
    val opening by remember(game.key) { derivedStateOf { NewWrap.openingOf(game.key) } }
    opening?.let { Opens(game.key, it) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var picture by remember(gift) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(gift, size) {
        if (size.width > 0 && size.height > 0) picture = GiftPictures.spine(gift, size.width, size.height) ?: onTable { GiftPictures.makeSpine(gift, size.width, size.height) }
    }
    val motion = remember { GiftMotion() }
    Spacer(Modifier.fillMaxSize().onSizeChanged { size = it }.onPlaced { face.place = it }.clipToBounds().drawBehind {
        if (opening == null && !NewWrap.has(game)) return@drawBehind
        val ms = opening?.ms ?: 0f
        // It comes off with the cover's: gone when that lies open.
        val a = if (opening == null) 1f else if (calmOnly) 1f - ms / Opening.STILL else 1f - GiftMotion.ease(380f, 720f, ms)
        val b = picture
        if (b != null) drawIntoCanvas { motion.closed(it.nativeCanvas, b, this.size.width, this.size.height, a) } else drawRect(Color(gift.paper), alpha = a.coerceIn(0f, 1f))
    })
}

/**
 * A present taken apart: the bow is pulled undone, the ribbon drops off under its own weight, and the paper folds back from
 * the top, light on its inside, off a cover that rises a touch and settles. Only ready pictures and plain shapes, so many
 * can go at once.
 */
internal class GiftMotion {
    private val plain = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xA6FFFFFF.toInt() }
    private val glow = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
    private val paper = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val turn = Matrix()
    private val to = RectF()
    private var of: GiftParts? = null
    private var sheet: BitmapShader? = null
    private var light: RadialGradient? = null

    fun closed(c: Canvas, b: android.graphics.Bitmap, w: Float, h: Float, alpha: Float) {
        if (alpha <= 0f) return
        plain.alpha = (alpha.coerceAtMost(1f) * 255).toInt(); to.set(0f, 0f, w, h)
        c.drawBitmap(b, null, to, plain); plain.alpha = 255
    }

    fun draw(c: Canvas, p: GiftParts, width: Float, height: Float, t: Float) {
        val w = p.w.toFloat(); val h = p.h.toFloat(); val s = p.s; val u = p.u; val b = p.b
        val cx = w / 2; val cy = h * GiftPaper.CROSS
        if (of !== p) {
            of = p
            sheet = BitmapShader(p.sheet, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            light = RadialGradient(cx, h * 0.45f, hypot(w, h) * 0.6f, intArrayOf(0xE6FFF2D1.toInt(), 0x80FFD699.toInt(), 0), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        }
        c.save(); c.scale(width / w, height / h)
        val open = part(400f, 850f, t)
        if (t > 390f) {
            val g = ease(390f, 470f, t) * (1f - ease(620f, 1000f, t))
            if (g > 0f) { glow.shader = light; glow.alpha = (g * 255).toInt(); c.drawRect(0f, 0f, w, h, glow) }
        }
        if (open < 1f) for (side in 0..1) leaf(c, p, w, h, open, side == 1)
        val undone = part(30f, 300f, t); val pull = smooth(undone)
        val f1 = part(255f, 560f, t); val f2 = part(300f, 590f, t)
        if (f2 < 1f) c.drawBitmap(p.down, cx - b, f2 * f2 * h * 1.02f, plain)
        if (f1 < 1f) {
            c.save(); c.translate(cx, cy + f1 * f1 * (h - cy + u * 1.1f))
            c.save(); c.rotate(7f * f1); c.scale(1f + 0.1f * f1, 1f); c.drawBitmap(p.across, -cx, -b, plain); c.restore()
            val dip = 1f - sin(Math.PI.toFloat() * part(0f, 130f, t)) * 0.06f
            c.scale(dip, dip); c.rotate(4f * f1)
            for (d in WAYS) { c.save(); c.scale(d, 1f); c.rotate(-5f * pull + 10f * f1); c.scale(1f - 0.1f * pull, 1f + 0.45f * pull); c.drawBitmap(p.tail, -u * 0.14f, -u * 0.1f, plain); c.restore() }
            if (pull < 0.97f) for (d in WAYS) {
                val q = 1f - pull * 0.94f
                c.save(); c.scale(d, 1f); c.rotate(22f * pull); c.scale(q, 0.35f * q + 0.65f * sqrt(q)); c.drawBitmap(p.loop, -u * 0.14f, -u * 0.7f, plain); c.restore()
            }
            val k = (1f + 0.12f * sin(Math.PI.toFloat() * undone)) * (1f - 0.3f * f1)
            c.scale(k, k); c.drawBitmap(p.knot, -u * 0.3f, -u * 0.3f, plain)
            c.restore()
        }
        c.restore()
    }

    /** One half of the paper, folded back along a slanting line that runs from the middle to its side. */
    private fun leaf(c: Canvas, p: GiftParts, w: Float, h: Float, open: Float, right: Boolean) {
        val s = p.s; val half = w / 2
        val e = smooth(open)
        val lean = s * 0.3f * sin(Math.PI.toFloat() * open.pow(0.8f))
        val top = half * (1f - e) - lean * 0.55f
        val foot = half * (1f - e) + lean * 0.6f
        // Where the fold meets the middle: below it the halves still touch.
        val yEnd = if (foot > half) h * (half - top) / (foot - top) else h
        val xEnd = min(half, foot)
        c.save()
        turn.reset()
        if (right) { c.scale(-1f, 1f, w / 2, 0f); turn.setScale(-1f, 1f, w / 2, 0f) }
        sheet!!.setLocalMatrix(turn); paper.shader = sheet
        path.rewind(); path.moveTo(-1f, 0f); path.lineTo(top, 0f); path.lineTo(xEnd, yEnd)
        // A hair past the middle, so no line shows between the halves while they touch.
        if (yEnd < h) path.lineTo(half + 0.5f, yEnd)
        path.lineTo(if (yEnd < h) half + 0.5f else xEnd, h); path.lineTo(-1f, h); path.close()
        if (top > -1f || xEnd > -1f) c.drawPath(path, paper)
        if (open > 0f) {
            val a = atan2(foot - top, h); val nx = cos(a); val ny = -sin(a)
            fun off(x: Float, y: Float) = max(0f, (x - top) * nx + y * ny)
            val k0 = off(half, 0f) * 2; val k1 = off(half, yEnd) * 2
            val ax = half - nx * k0; val ay = -ny * k0
            val zx = half - nx * k1; val zy = yEnd - ny * k1
            val mx = (top + xEnd) / 2; val my = yEnd / 2
            val wide = max(1f, off(half, 0f) * 1.05f)
            // Its shadow on the paper below, past the free edge.
            val dark = s * 0.07f
            val ex = (ax + zx) / 2; val ey = (ay + zy) / 2
            val el = hypot(zx - ax, zy - ay).coerceAtLeast(1f); val sx = -(zy - ay) / el; val sy = (zx - ax) / el
            shape.shader = LinearGradient(ex, ey, ex + sx * dark, ey + sy * dark, intArrayOf(shade(0.34f * (1f - open * 0.6f)), shade(0.1f * (1f - open * 0.6f)), 0), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            path.rewind(); path.moveTo(ax, ay); path.lineTo(ax + sx * dark, ay + sy * dark); path.lineTo(zx + sx * dark * 0.2f, zy + sy * dark * 0.2f); path.lineTo(zx, zy); path.close()
            c.drawPath(path, shape)
            val l = p.lining
            shape.shader = LinearGradient(mx, my, mx - nx * wide, my - ny * wide, intArrayOf(blend(l, BLACK, 0.1f), blend(l, WHITE, 0.6f), l, blend(l, BLACK, 0.14f)), floatArrayOf(0f, 0.14f, 0.5f, 1f), Shader.TileMode.CLAMP)
            path.rewind(); path.moveTo(top, 0f); path.lineTo(ax, ay); path.lineTo(zx, zy); path.lineTo(xEnd, yEnd); path.close()
            c.drawPath(path, shape)
            line.strokeWidth = max(0.8f, s * 0.007f); c.drawLine(top, 0f, xEnd, yEnd, line)
        }
        c.restore()
    }

    companion object {
        private val WAYS = floatArrayOf(-1f, 1f)
        private const val WHITE = -1
        private const val BLACK = 0xFF000000.toInt()
        private fun blend(a: Int, b: Int, t: Float) = androidx.core.graphics.ColorUtils.blendARGB(a, b, t)
        private fun shade(a: Float) = (a * 255).toInt() shl 24
        private fun part(a: Float, b: Float, t: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
        private fun smooth(x: Float) = x * x * (3f - 2f * x)
        fun ease(a: Float, b: Float, t: Float) = smooth(part(a, b, t))

        /** How much there is at [t] of a wide picture behind a large present: it comes as the paper folds back. */
        fun behind(t: Float): Float = if (calmOnly) part(0f, Opening.STILL, t) else ease(300f, 620f, t)

        /** How far the cover has come up at [t], 0 to 1 and back. */
        fun rise(t: Float): Float { val q = part(560f, 1000f, t); return if (q <= 0f) 0f else sin(Math.PI.toFloat() * q.pow(0.62f)) * (1f - q * 0.35f) }
    }
}

/** A present that just stands there. */
@Composable
internal fun GiftPicture(gift: Gift, modifier: Modifier) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var b by remember(gift) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(gift, size) { if (size.width > 0) b = onTable { GiftPictures.makeWhole(gift, size.width, size.height) } }
    val m = remember { GiftMotion() }
    val paper = Color(gift.paper)
    Spacer(modifier.onSizeChanged { size = it }.drawBehind { b.let { p -> if (p == null) drawRect(paper) else drawIntoCanvas { m.closed(it.nativeCanvas, p, this.size.width, this.size.height, 1f) } } })
}

/**
 * The other screen while the highlight is on a present: the present itself in quiet light, and nothing of what is in it.
 * It gives way to the game's own page once the paper is off. [hints]: the buttons at its foot. [words]: how far what it says is in.
 */
@Composable
internal fun PresentPage(game: Game, words: () -> Float = { 1f }, hints: @Composable () -> Unit) {
    val gift = Gift.of(game)
    val night = Palette.Night
    // In the light of its system, whichever its paper.
    val tone = lerp(Color(Gift.papers(SystemColors.of(game.platform.id), Themes.live.accent, Themes.live.dark)[0].paper), night, if (Themes.live.dark) 0.45f else 0.62f)
    Layout({
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            val box = maxWidth / GROUND
            // It stands on soft ground.
            Spacer(Modifier.fillMaxSize().drawBehind {
                val at = Offset(size.width / 2, size.height * 0.89f)
                drawIntoCanvas { c ->
                    val n = c.nativeCanvas; n.save(); n.scale(1f, 0.14f, at.x, at.y)
                    drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent), at, size.width * 0.46f), size.width * 0.46f, at); n.restore()
                }
            })
            GiftPicture(gift, Modifier.size(box).clip(rounded(box * 0.06f)))
        }
        Column(Modifier.testTag("present-words").graphicsLayer { alpha = words() }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Tx.s(R.string.tune_wrap_waits), style = MaterialTheme.typography.titleLarge, color = Palette.Text, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(3.dp))
            Text(game.platform.name, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
        }
        Box(Modifier.graphicsLayer { alpha = words() }) { hints() }
    }, Modifier.fillMaxSize().background(night).drawBehind {
        drawRect(Brush.radialGradient(listOf(tone, lerp(tone, night, 0.55f), night), Offset(size.width / 2, size.height * 0.37f), hypot(size.width, size.height) * 0.56f))
    }) { (present, words, foot), room ->
        val loose = room.copy(minWidth = 0, minHeight = 0); val w = room.maxWidth; val h = room.maxHeight
        val below = foot.measure(loose); val said = words.measure(loose)
        // A little above the middle; higher, and smaller if it must be, where the hints take two lines or the letters are large.
        val free = h - below.height - 8.dp.roundToPx()
        val side = min((min(w, h) * 0.42f * GROUND).toInt(), free - said.height).coerceAtLeast(0)
        val gifted = present.measure(Constraints.fixed(side, side))
        val top = min((h - 58.dp.roundToPx() - side - said.height) / 2, free - side - said.height).coerceAtLeast(0)
        layout(w, h) {
            gifted.place((w - side) / 2, top); said.place((w - said.width) / 2, top + side); below.place((w - below.width) / 2, h - below.height)
        }
    }
}

/** The ground a present stands on, to its own size. */
private const val GROUND = 1.3f

/** A row of games with a new one in it, wrapped, or as it always was: what the setting changes. */
@Composable
internal fun WrapScene(on: Boolean) {
    val t = Themes.live
    DisposableEffect(Unit) { onDispose { NewWrap.tidy() } }
    val gift = remember(t) { Gift.papers(t.lavender, t.accent, t.dark)[0] }
    Box(Modifier.fillMaxSize()) {
        MiniScreen { look, u ->
            val w = (size.width - u * 44f) / 3; val h = min(w * 1.3f, size.height * 0.8f); val top = (size.height - h) / 2
            for (i in 0..2) if (i != 1 || !on) miniTile(look, u * 14f + i * (w + u * 8f), top, w, h, i + 1, u * 5f)
        }
        if (on) Spacer(Modifier.fillMaxSize().drawWithCache {
            val u = size.height / 100f
            val w = (size.width - u * 44f) / 3; val h = min(w * 1.3f, size.height * 0.8f)
            val b = GiftPictures.makeWhole(gift, w.toInt(), h.toInt()); val m = GiftMotion()
            val at = Offset(u * 14f + w + u * 8f, (size.height - h) / 2)
            val corner = androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(androidx.compose.ui.geometry.Rect(Offset.Zero, Size(w, h)), CornerRadius(u * 5f))) }
            onDrawBehind {
                translate(at.x, at.y) { clipPath(corner) { drawIntoCanvas { m.closed(it.nativeCanvas, b, w, h, 1f) } } }
            }
        })
    }
}
