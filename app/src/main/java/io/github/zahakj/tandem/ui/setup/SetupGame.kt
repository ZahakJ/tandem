package io.github.zahakj.tandem.ui.setup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import io.github.zahakj.tandem.monitor.PipFace
import io.github.zahakj.tandem.ui.drawPip
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The made-up game of the questions about playing: Pip hops from ledge to ledge over the hills and takes the sparkle
 * over each gap. Everything is measured in 1080ths of the screen's height and goes by one number, the hops so far: the
 * same number is the same picture, so a game held still goes on from exactly there.
 */

internal object HopGame {
    /** One hop, from landing to landing. */
    const val HOP_MS = 840L
    /** All of it, hills too, is back where it began after this many hops. */
    const val LOOP = 120
    /** Mid-hop on the way up, the next sparkle just ahead: where the game is held still, and its picture without motion. */
    const val HELD = 3.44f

    /** From one ledge to the next. */
    const val STEP = 340f
    /** The tops of the ledges, over and over. */
    val TOPS = floatArrayOf(724f, 650f, 748f, 612f, 690f)
    /** Pip's size. */
    const val PIP = 200f
    /** Pip's feet stand this far down its picture (MonitorPip.kt). */
    const val FEET = 0.92f
    /** The sparkle hangs over this part of the way to the next ledge. */
    const val SPARK = 0.65f
    private const val STANDS = 0.26f
    private const val HIGH = 190f

    fun wrap(a: Float, n: Float): Float = a - n * floor(a / n)
    private fun top(i: Int) = TOPS[Math.floorMod(i, TOPS.size)]
    private fun phase(q: Float) = q - floor(q)

    /** How far over the gap Pip is, 0 while it stands. */
    fun over(q: Float): Float = ((phase(q) - STANDS) / (1f - STANDS)).coerceAtLeast(0f)
    private fun height(i: Int, p: Float) = top(i) + (top(i + 1) - top(i)) * p - HIGH * 4f * p * (1f - p)

    /** Pip's feet, [q] hops into the game: from the left of the first ledge's middle, and from the top of the screen. */
    fun pipX(q: Float): Float = STEP * (floor(q) + over(q))
    fun pipY(q: Float): Float = height(floor(q).toInt(), over(q))
    fun sparkY(i: Int): Float = height(i, SPARK) - PIP * 0.44f

    /** The ledges pass at one pace; Pip stays near its place on the screen, a little behind as it stands, ahead as it lands. */
    fun camera(q: Float): Float = STEP * (q - STANDS / 2f)

    /** It sinks as it lands and is a little longer at its fastest. */
    fun tall(q: Float): Float {
        val s = phase(q)
        return if (s < STANDS) 1.05f - 0.19f * sin(PI.toFloat() * s / STANDS) else 1f + 0.05f * abs(1f - 2f * over(q))
    }
    fun lean(q: Float): Float = -7f * sin(2f * PI.toFloat() * over(q))

    /** Over one gap of each round there is none: where the pause key stands when the game is held still. */
    fun sparkles(i: Int): Boolean = Math.floorMod(i, TOPS.size) != 4

    /** Where Pip stays on a screen this [wide]. */
    fun stand(wide: Float): Float = wide * 0.3f
    /** The middle of the pause key, between the sparkles and the ledges: of the screen's width too, unless that is too near Pip. */
    const val KEY_Y = 551f
    fun keyX(wide: Float): Float = maxOf(wide / 2, stand(wide) + 205f)

    /** How far the light of a sparkle just taken has spread, 0 to 1. */
    fun taken(q: Float): Float = if (!sparkles(floor(q).toInt())) 0f else ((over(q) - SPARK + 0.1f) / (1.1f - SPARK)).coerceIn(0f, 1f)
}

/** The colours of one of its places. */
internal class GameLook(val sky: List<Color>, val moon: Color, val hills: List<Color>, val grass: List<Color>, val under: Color, val earth: List<Color>) {
    val slopes = hills.mapIndexed { i, c -> Brush.verticalGradient(listOf(c, hills[min(2, i + 1)]), 1080f * (0.45f + i * 0.13f), 1080f * (0.85f + i * 0.1f)) }
    val top = Brush.verticalGradient(grass, 0f, 58f)
    val body = Brush.verticalGradient(earth, 30f, 138f)

    companion object {
        val Sea by lazy { GameLook(SEA, Color(0xFFA9F2E6), SEA_HILLS, listOf(Color(0xFFC6FBEC), Color(0xFF5FC9B8)), Color(0xFF2A7F86), listOf(Color(0xFF2B7387), Color(0xFF123A52))) }
        val Wood by lazy { GameLook(WOOD, Color(0xFFD9FFE6), listOf(Color(0xFF2C6A4E), Color(0xFF1B4A37), Color(0xFF0B271E)), listOf(Color(0xFFDCFCD3), Color(0xFF7FD694)), Color(0xFF357F5A), listOf(Color(0xFF2F7657), Color(0xFF123B2C))) }
    }
}

private const val TILE = 1920f
/** How many of its tiles each range of hills passes in a whole loop: the nearer, the faster. */
private val PACE = intArrayOf(1, 2, 4)

/** A range of hills, one tile and a hair: round tops, and its end meets its beginning. */
private val HILLS: List<Path> by lazy {
    List(3) { i ->
        val n = if (i == 0) 6 else 8
        fun y(k: Int): Float { val j = k % n; return 1080f * (0.64f + i * 0.13f - if (j % 2 == i % 2) 0.17f - i * 0.035f + (j * 5 % 3 - 1) * 0.018f else 0.02f + j * 31 % 7 * 0.008f) }
        val s = TILE / n
        Path().apply {
            moveTo(0f, 1090f); lineTo(0f, y(0))
            for (k in 0 until n) cubicTo(s * (k + 0.45f), y(k), s * (k + 0.55f), y(k + 1), s * (k + 1f), y(k + 1))
            lineTo(TILE + 1f, y(n)); lineTo(TILE + 1f, 1090f); close()
        }
    }
}
private val EARTH: Path by lazy { parsed("M-91 0H91Q111 0 111 20Q111 40 95 46C77 84 40 92 14 128Q0 144 -14 128C-44 96 -77 84 -95 46Q-111 40 -111 20Q-111 0 -91 0Z") }
private val GRASS: Path by lazy { parsed("M-91 0H91Q111 0 111 20Q111 40 92 42C78 43 74 54 58 54C42 54 40 42 24 42C8 42 4 58 -14 58C-32 58 -34 43 -50 43C-64 43 -66 50 -78 50C-90 50 -111 42 -111 20Q-111 0 -91 0Z") }
private val SPARKLE: Path by lazy { parsed("M0 -30C3 -9 9 -3 30 0C9 3 3 9 0 30C-3 9 -9 3 -30 0C-9 -3 -3 -9 0 -30Z") }

private fun DrawScope.sky(look: GameLook, r: Rect, moon: Float) {
    drawRect(Brush.verticalGradient(look.sky, r.top, r.bottom), r.topLeft, r.size)
    val at = Offset(r.left + r.width * moon, r.top + r.height * 0.36f)
    val k = min(r.width, r.height)
    drawCircle(Brush.radialGradient(0.48f to look.moon.copy(alpha = 0.46f), 0.7f to look.moon.copy(alpha = 0.17f), 1f to look.moon.copy(alpha = 0f), center = at, radius = k * 0.36f), k * 0.36f, at)
    drawCircle(look.moon, k * 0.17f, at)
}

/** Range [i] from the left edge on, over [wide]. */
private fun DrawScope.hills(look: GameLook, i: Int, wide: Float) {
    for (k in 0 until ceil(wide / TILE).toInt()) translate(k * TILE, 0f) { drawPath(HILLS[i], look.slopes[i]) }
}

private fun DrawScope.ledge(look: GameLook, i: Int) = translate(HopGame.STEP * i, HopGame.TOPS[Math.floorMod(i, HopGame.TOPS.size)]) {
    drawPath(EARTH, look.body)
    translate(0f, 7f) { drawPath(GRASS, look.under) }
    drawPath(GRASS, look.top)
    drawLine(Color.White.copy(alpha = 0.8f), Offset(-88f, 3f), Offset(88f, 3f), 4f, StrokeCap.Round)
}

private fun DrawScope.sparkle(at: Offset, s: Float = 1f) = withTransform({ translate(at.x, at.y); scale(s, s, Offset.Zero) }) {
    withTransform({ translate(0f, 4f); scale(1.16f, 1.16f, Offset.Zero) }) { drawPath(SPARKLE, Color(0xFF0B2438), alpha = 0.34f) }
    drawPath(SPARKLE, Color(0xFFFFE49A))
    withTransform({ scale(0.5f, 0.5f, Offset.Zero) }) { drawPath(SPARKLE, Color.White) }
}

private fun DrawScope.sparkleOver(i: Int) { if (HopGame.sparkles(i)) sparkle(Offset(HopGame.STEP * (i + HopGame.SPARK), HopGame.sparkY(i))) }

private inline fun DrawScope.scaled(k: Float, draw: DrawScope.() -> Unit) = withTransform({ scale(k, k, Offset.Zero) }, draw)

/** The hops so far, asked for on every frame: no boxed number each time. */
internal fun interface Hops { fun now(): Float }

/** The game over all of this place, [q] hops into it. All of it is drawn once; as it goes on, only the layers move. */
@Composable
internal fun PlayedGame(look: GameLook, q: Hops) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        if (constraints.maxHeight == 0) return@BoxWithConstraints
        val u = constraints.maxHeight / 1080f
        val wide = constraints.maxWidth / u
        val stand = HopGame.stand(wide)
        val all = Modifier.fillMaxSize()
        // The ledges repeat, so they only ever go as far as one round of them.
        val round = HopGame.STEP * HopGame.TOPS.size
        fun ledges() = (stand - HopGame.wrap(HopGame.camera(q.now()), round)) * u
        fun pip() = (stand + HopGame.pipX(q.now()) - HopGame.camera(q.now())) * u
        val from = -ceil(stand / HopGame.STEP).toInt() - 1
        val to = ceil((wide - stand) / HopGame.STEP).toInt() + HopGame.TOPS.size + 1
        Canvas(all.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { sky(look, Rect(Offset.Zero, size), 0.62f) }
        for (i in 0..2) Canvas(all.graphicsLayer { translationX = -HopGame.wrap(q.now() * PACE[i] * TILE / HopGame.LOOP, TILE) * u }) { scaled(u) { hills(look, i, wide + TILE) } }
        Canvas(all.graphicsLayer { translationX = ledges() }) { scaled(u) { for (i in from..to) ledge(look, i) } }
        // Pip takes them with its front: none goes on behind it, where its neck lets things through.
        fun front() = pip() + 74f * u
        Box(all.graphicsLayer { translationX = front(); clip = true }) {
            Canvas(all.graphicsLayer { translationX = ledges() - front() }) { scaled(u) { for (i in from..to) sparkleOver(i) } }
        }
        val pip = with(LocalDensity.current) { (HopGame.PIP * u).toDp() }
        // The light of the one just taken.
        Canvas(Modifier.size(pip).graphicsLayer {
            val t = HopGame.taken(q.now())
            val i = floor(q.now())
            translationX = (stand + HopGame.STEP * (i + HopGame.SPARK) - HopGame.camera(q.now()) - HopGame.PIP / 2) * u
            translationY = (HopGame.sparkY(i.toInt()) - HopGame.PIP / 2) * u
            val s = 0.7f + 0.75f * Arrive.transform(t)
            scaleX = s; scaleY = s; alpha = if (t <= 0f) 0f else (1f - t) * (1f - t)
        }) { scaled(u) { for (k in TAKEN) sparkle(k + Offset(HopGame.PIP / 2, HopGame.PIP / 2), 0.42f) } }
        Canvas(Modifier.size(pip).graphicsLayer {
            val tall = HopGame.tall(q.now())
            translationX = pip() - size.width / 2
            translationY = HopGame.pipY(q.now()) * u - size.height * HopGame.FEET
            transformOrigin = TransformOrigin(0.5f, HopGame.FEET)
            scaleY = tall; scaleX = 1f / sqrt(tall)
            rotationZ = HopGame.lean(q.now())
        }) { drawPip(PipFace.Happy) }
    }
}

private val TAKEN = listOf(Offset(-62f, -50f), Offset(64f, -44f), Offset(-70f, 30f), Offset(70f, 36f))

/** Only its place, far away in [r]: what the little drawn screens show. */
internal fun DrawScope.gamePlace(look: GameLook, r: Rect) {
    val k = r.height / 1080f
    sky(look, r, 0.62f)
    withTransform({ translate(r.left, r.top); scale(k, k, Offset.Zero) }) { for (i in 0..2) hills(look, i, r.width / k) }
}

/** The game held still in [r], nearer than on a whole screen: Pip at [stand] of its width. */
internal fun DrawScope.heldGame(look: GameLook, r: Rect, stand: Float, moon: Float) {
    val q = HopGame.HELD
    val k = r.height / 640f
    val wide = r.width / k
    sky(look, r, moon)
    clipRect(r.left, r.top, r.right, r.bottom) {
        withTransform({ translate(r.left, r.top - 250f * k); scale(k, k, Offset.Zero) }) {
            for (i in 0..2) hills(look, i, wide)
            translate(wide * stand - HopGame.pipX(q), 0f) {
                // From the one Pip comes from on: those before it would lie under the pause key.
                for (i in floor(q).toInt()..8) { ledge(look, i); if (HopGame.STEP * (i + HopGame.SPARK) > HopGame.pipX(q)) sparkleOver(i) }
                withTransform({
                    translate(HopGame.pipX(q) - HopGame.PIP / 2, HopGame.pipY(q) - HopGame.PIP * HopGame.FEET)
                    rotate(HopGame.lean(q), Offset(HopGame.PIP / 2, HopGame.PIP * HopGame.FEET))
                }) { inset(0f, 0f, size.width - HopGame.PIP, size.height - HopGame.PIP) { drawPip(PipFace.Happy) } }
            }
        }
    }
}
