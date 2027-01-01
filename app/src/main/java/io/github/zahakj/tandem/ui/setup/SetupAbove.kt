package io.github.zahakj.tandem.ui.setup

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlin.math.min
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.ui.Ambient
import io.github.zahakj.tandem.ui.isRtl
import io.github.zahakj.tandem.ui.rememberAmbient

/*
 * What the home's screen shows of the question under it (or beside it): its light from the hinge over the home, or a
 * made-up game, where the question is about playing.
 */

/** The question's own colour, rising from the hinge over the home. [side]: the hinge is the seam beside it. */
@Composable
internal fun HomeGlow(modifier: Modifier, side: Boolean) {
    val hue = when (Setup.step) {
        Setup.Step.Cocoon -> Color(0xFFC08850)
        Setup.Step.Covers -> Color(0xFFE05A6E)
        Setup.Step.HomeScreen -> Color(0xFFE08AA0)
        else -> Color.Transparent
    }
    val now = animateColorAsState(hue, tween(if (Opening.still) 0 else 320, easing = Travel), label = "glow")
    val rtl = isRtl
    Canvas(modifier) {
        val c = now.value
        if (c.alpha < 0.01f) return@Canvas
        val at = if (side) Offset(if (rtl) 0f else size.width, size.height / 2) else Offset(size.width / 2, size.height)
        val r = if (side) size.height * 0.62f else size.width * 0.42f
        scale(if (side) 0.42f else 1f, if (side) 1f else 0.42f, at) {
            drawCircle(Brush.radialGradient(0f to c.copy(alpha = 0.62f * c.alpha), 0.45f to c.copy(alpha = 0.24f * c.alpha), 1f to Color.Transparent, center = at, radius = r), r, at, blendMode = BlendMode.Screen)
        }
    }
}

/** The covers of the games on the home develop one after another as a light passes over them, once. */
@Composable
internal fun CoversComing(modifier: Modifier) {
    val t = remember { mutableFloatStateOf(0f) }
    var games by remember { mutableStateOf<List<HomeTravel.Cover>>(emptyList()) }
    val size = remember { mutableStateOf(Size.Zero) }
    val rtl = isRtl
    LaunchedEffect(Unit) {
        // The home may have only just been put on with what was chosen before: once its games stand still.
        var last = emptyList<HomeTravel.Cover>()
        for (i in 0 until 90) {
            repeat(2) { withFrameNanos { } }
            val now = HomeTravel.covers(Rect(Offset.Zero, size.value), rtl)
            if (now.isNotEmpty() && now == last) break
            last = now
        }
        games = last
        val end = WAIT + games.size * EACH + DEVELOP
        var from = 0L
        while (games.isNotEmpty() && t.floatValue < end) withFrameNanos { now -> if (from == 0L) from = now; t.floatValue = (now - from) / 1_000_000f }
        games = emptyList()
    }
    Canvas(modifier) {
        size.value = this.size
        games.forEachIndexed { i, cover ->
            val r = cover.rect
            val k = ((t.floatValue - WAIT - i * EACH) / DEVELOP).coerceIn(0f, 1f)
            if (k >= 1f) return@forEachIndexed
            // Grey until the light has passed; the first of it comes in softly.
            val grey = (1f - Travel.transform(k)) * (t.floatValue / 180f).coerceIn(0f, 1f)
            val shape = Path().apply { addRoundRect(RoundRect(r, CornerRadius(min(r.width, r.height) * 0.08f))) }
            for (b in cover.before) shape.op(shape, Path().apply { addRect(b) }, androidx.compose.ui.graphics.PathOperation.Difference)
            clipPath(shape) {
                drawRect(Color.Gray, r.topLeft, r.size, alpha = grey, blendMode = BlendMode.Saturation)
                drawRect(Color(0xFF17152A), r.topLeft, r.size, alpha = 0.55f * grey)
                if (k > 0f) {
                    val x = r.left + r.width * (-0.4f + 1.8f * k)
                    val wide = r.width * 0.32f
                    drawRect(
                        Brush.linearGradient(0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.6f), 1f to Color.Transparent, start = Offset(x - wide, r.top), end = Offset(x + wide, r.top + r.height * 0.25f)),
                        r.topLeft, r.size, blendMode = BlendMode.Screen,
                    )
                }
            }
        }
    }
}

private const val WAIT = 520f
private const val EACH = 190f
private const val DEVELOP = 520f

/** A made-up game over the home, and the Home button that brings the player there: twice, then the home stays. */
@Composable
internal fun HomeKeyAbove(modifier: Modifier) {
    val t = remember { mutableFloatStateOf(0f) }
    // It goes on from where it was in the question before.
    val before = remember { played(Ambient.ms) }
    var on by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        var from = 0L
        while (t.floatValue < 2 * TURN) withFrameNanos { now -> if (from == 0L) from = now; t.floatValue = (now - from) / 1_000_000f }
        on = false
    }
    if (!on) return
    fun part(from: Float, to: Float): Float = ((t.floatValue % TURN - from) / (to - from)).coerceIn(0f, 1f)
    // 1: the game is over all of it. It is there from the start, and comes back once.
    fun game(): Float = if (t.floatValue >= TURN + PRESS + 420f) 0f else if (part(PRESS, PRESS + 420f) > 0f) (1f - Travel.transform(part(PRESS, PRESS + 420f))) + Travel.transform(part(BACK, TURN)) else 1f
    // The game stands still from the press on, and goes on from there when it comes back.
    fun hops(): Float = before + t.floatValue.let { if (it < BACK) min(it, PRESS) else min(PRESS + it - BACK, 2 * PRESS + TURN - BACK) } / HopGame.HOP_MS
    Box(modifier.clipToBounds()) {
        Box(Modifier.fillMaxSize().graphicsLayer { val g = game(); alpha = g; val z = 0.9f + 0.1f * g; scaleX = z; scaleY = z }) {
            PlayedGame(GameLook.Sea, Hops { hops() })
        }
        Canvas(Modifier.fillMaxSize()) {
            // It goes with the game, before the home's own words come up under it.
            val a = part(PRESS - 900f, PRESS - 640f) * (1f - part(PRESS + 60f, PRESS + 260f))
            if (a <= 0f) return@Canvas
            val down = part(PRESS - 170f, PRESS - 60f) * (1f - part(PRESS + 40f, PRESS + 200f))
            homeKey(Offset(size.width / 2, size.height * 0.8f), size.height * 0.085f, down, a)
        }
    }
}

private const val TURN = 4200f
private const val PRESS = 1700f
private const val BACK = TURN - 320f

internal const val ROUND = 5600L
internal const val HOLD = 2300f
internal const val ON = 3700f

/** The hops of a game that is played, at [ms] of the shared clock. */
internal fun played(ms: Long): Float = (ms % (HopGame.LOOP * HopGame.HOP_MS)).toFloat() / HopGame.HOP_MS

/** The hops of one held still for a while in every round, always at [HopGame.HELD] of a hop, and gone on with from there. */
internal fun paused(ms: Long): Float {
    val t = (ms % ROUND).toFloat()
    val each = (ROUND - (ON - HOLD)) / HopGame.HOP_MS
    return ms / ROUND % (HopGame.LOOP / each.toInt()) * each + HopGame.HELD + (if (t < HOLD) t - HOLD else (t - ON).coerceAtLeast(0f)) / HopGame.HOP_MS
}

/** A made-up game over all of this place: played, or ([paused]) held still again and again while it is, as the question asks. */
@Composable
internal fun GameAbove(paused: Boolean, modifier: Modifier) {
    val still = Opening.still
    // With something of Android's in front the clock itself stands still, and the picture with it.
    rememberAmbient(!still)
    fun ms(): Float = if (still) 3000f else (Ambient.ms % ROUND).toFloat()
    fun held(): Float = if (!paused) 0f else ms().let { t -> (((t - HOLD) / 160f).coerceIn(0f, 1f) - ((t - ON) / 160f).coerceIn(0f, 1f)) }
    fun hops(): Float = if (still) HopGame.HELD else if (paused) paused(Ambient.ms) else played(Ambient.ms)
    BoxWithConstraints(modifier.clipToBounds()) {
        val density = LocalDensity.current
        val h = with(density) { maxHeight.toPx() }
        PlayedGame(if (paused) GameLook.Wood else GameLook.Sea, Hops { hops() })
        if (paused) {
            Canvas(Modifier.fillMaxSize()) {
                val k = held()
                if (k <= 0f) return@Canvas
                drawRect(Color(0xFF04110E), alpha = 0.34f * k)
                val s = size.height * 0.2f * (0.86f + 0.14f * Arrive.transform(k))
                val u = size.height / 1080f
                pauseKey(Offset(HopGame.keyX(size.width / u), HopGame.KEY_Y) * u - Offset(s / 2, s / 2), s, k)
            }
        } else Text(
            Tx.s(R.string.start_in_game),
            Modifier.align(Alignment.TopCenter).padding(top = with(density) { (h * 0.045f).toDp() }).clip(RoundedCornerShape(with(density) { (h * 0.018f).toDp() })).drawBehind { drawRect(Color(0xE0191724)) }
                .padding(horizontal = with(density) { (h * 0.028f).toDp() }, vertical = with(density) { (h * 0.014f).toDp() }),
            style = words(h / 1080f, 36f, FontWeight.ExtraBold), color = SetupInk.text, maxLines = 1,
        )
    }
}

/** Tandem's own tools and dock, out of sight while the first setup asks; they come up as it ends. */
internal fun Modifier.quietInSetup(): Modifier = composed {
    val quiet = Setup.quiet
    val a = animateFloatAsState(if (quiet) 0f else 1f, tween(if (Opening.still) 0 else 260, easing = Arrive), label = "quiet")
    graphicsLayer { val v = a.value; alpha = v; compositingStrategy = if (v < 1f) CompositingStrategy.ModulateAlpha else CompositingStrategy.Auto }
}
