package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.floor

/*
 * Surprise me as a slot machine: once Select has picked a game (the pick itself is the caller's), a reel of covers
 * spins past for about a second, slowing down, and lands on the pick with a little bounce. Each cover passing ticks
 * (the move sound, felt as Feel each move says); landing plays the confirm sound. The list underneath has already
 * gone to the game, so the reel fades away onto it. Reduce motion (or animations off) skips the reel:
 * the highlight has gone to the game, which says it all. The reel shows once its covers are read, a moment after the
 * page has gone dim; one that takes too long is left out, so no card is ever empty. Any button stops it early.
 * Pure timing lives in [SlotReel], unit tested.
 */
object SlotSpin {
    /** One spin: the covers in reel order, the pick last. */
    class Spin(val reel: List<Game>, val id: Long)

    var spin by mutableStateOf<Spin?>(null)
        private set

    /** Rolls onto [pick], with covers from [pool] flashing past first. */
    fun roll(pick: Game, pool: List<Game>) {
        val still = Store.settings.reduceMotion || Motion.style == AnimationStyle.Off
        val others = pool.filter { it.key != pick.key }.shuffled().take(SlotReel.COVERS - 1)
        if (still || others.isEmpty()) { Sounds.confirm(); return }
        spin = Spin(others + pick, System.nanoTime())
    }

    fun stop() { spin = null }
}

/** The reel's timing: where it stands at each moment, decelerating onto the last cover. Pure. */
object SlotReel {
    /** Covers on the reel, the pick included. */
    const val COVERS = 14
    const val SPIN_MS = 950
    /** How long the reel waits for its covers, and the fewest it rolls with. */
    const val WAIT_MS = 700L
    const val LEAST = 4
    /** How far past the pick the reel runs before springing back, in covers. */
    const val OVERSHOOT = 0.22f
    /** Fast at first, a long slow end: a reel losing speed. */
    val EASE = CubicBezierEasing(0.12f, 0.75f, 0.25f, 1f)

    /** The cover under the marker at reel position [p] (rounded to the nearest), within [size]. */
    fun under(p: Float, size: Int): Int = Math.round(p).coerceIn(0, size - 1)

    /** How many covers have passed the marker between [from] and [to]: one tick each. */
    fun passed(from: Float, to: Float): Int = abs(floor(to + 0.5f).toInt() - floor(from + 0.5f).toInt())
}

@Composable
fun SlotSpinOverlay() {
    val spin = SlotSpin.spin ?: return
    InterceptButtons(true) { SlotSpin.stop(); true }
    val pos = remember(spin.id) { Animatable(0f) }
    val fade = remember(spin.id) { Animatable(1f) }
    // The covers read so far, and the reel that rolls: null until they are.
    val read = remember(spin.id) { mutableStateMapOf<String, Boolean>() }
    var made by remember(spin.id) { mutableIntStateOf(0) }
    var reel by remember(spin.id) { mutableStateOf<List<Game>?>(null) }
    val here = remember(spin.id) { Animatable(0f) }
    LaunchedEffect(spin.id) {
        // A few at a time: all of them in one frame would be a long one.
        while (made < spin.reel.size) { withFrameNanos { }; made = (made + 3).coerceAtMost(spin.reel.size) }
        withTimeoutOrNull(SlotReel.WAIT_MS) { snapshotFlow { spin.reel.all { it.key in read } }.first { it } }
        val there = spin.reel.filter { it.key in read || it === spin.reel.last() }
        if (there.size < SlotReel.LEAST) { Sounds.confirm(); SlotSpin.stop(); return@LaunchedEffect }
        reel = there
        val last = (there.size - 1).toFloat()
        launch { here.animateTo(1f, Motion.timed(90)) }
        var at = 0f
        // A tick per cover passing (the move sound and Feel each move's tick).
        val ticks = launch {
            snapshotFlow { pos.value }.collect { p -> if (SlotReel.passed(at, p) > 0) { at = p; Sounds.move() } }
        }
        pos.animateTo(last + SlotReel.OVERSHOOT, tween(SlotReel.SPIN_MS, easing = SlotReel.EASE))
        pos.animateTo(last, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow))
        ticks.cancel()
        Sounds.confirm()
        Feel.thump()
        delay(380)
        fade.animateTo(0f, Motion.timed(220))
        SlotSpin.stop()
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val step = with(LocalDensity.current) { 196.dp.toPx() }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(Palette.NightDeep.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
        Box(Modifier.width(900.dp).height(300.dp), contentAlignment = Alignment.Center) {
            for (g in spin.reel.take(made)) key(g.key) {
                val i = reel?.indexOf(g) ?: -1
                Box(
                    Modifier.size(170.dp, 230.dp).graphicsLayer {
                        // Read while drawing: the reel moves without being composed again.
                        val d = i - pos.value
                        if (i < 0 || abs(d) > 2.6f) { alpha = 0f; return@graphicsLayer }
                        val near = 1f - (abs(d) / 2.6f).coerceIn(0f, 1f)
                        translationX = d * step * (if (rtl) -1 else 1)
                        val s = 0.78f + 0.22f * near
                        scaleX = s; scaleY = s
                        alpha = (0.25f + 0.75f * near) * here.value
                    }.clip(RoundedCornerShape(18.dp)),
                ) { GameArt(g, still = true, onShown = { read[g.key] = true }) }
            }
            // The marker the pick lands in.
            Box(Modifier.size(184.dp, 244.dp).graphicsLayer { alpha = here.value }.border(4.dp, Palette.Butter, RoundedCornerShape(22.dp)))
        }
    }
}
