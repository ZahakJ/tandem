package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import io.github.zahakj.tandem.MenuItem
import io.github.zahakj.tandem.data.PlazaStore
import io.github.zahakj.tandem.pass.AvatarSpec
import io.github.zahakj.tandem.pass.PassBook
import io.github.zahakj.tandem.pass.PlazaData
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/*
 * Pip in the menu over a game: company, never a talker. It climbs up behind the menu's edge, looks at the row the
 * highlight is on. Every movement is one short burst; between them nothing draws.
 */

/** What Pip does at a row. */
internal enum class PipDoes {
    Hop, Cheer, Flag, Nod, Photo, Film, Peer, Wave, Worry;

    companion object {
        fun at(i: MenuItem): PipDoes = when (i) {
            MenuItem.Resume -> Hop
            MenuItem.Achievements -> Cheer
            MenuItem.Progress -> Flag
            MenuItem.Music -> Nod
            MenuItem.Screenshot -> Photo
            MenuItem.Clip -> Film
            MenuItem.Monitor -> Peer
            MenuItem.Home -> Wave
            MenuItem.Close -> Worry
        }
    }
}

/** Which way Pip does something this time: never the way it did it last. A few numbers are all that stays of a menu that is gone. */
internal object PipTurns {
    const val WAYS = 3
    /** The place after [PipDoes]'s: how it comes up. */
    val COMES = PipDoes.entries.size
    private val last = IntArray(COMES + 1) { -1 }

    fun next(what: Int, roll: (Int) -> Int = { kotlin.random.Random.nextInt(it) }): Int {
        val was = last[what]
        val n = if (was < 0) roll(WAYS) else (was + 1 + roll(WAYS - 1)) % WAYS
        last[what] = n
        return n
    }
}

/** Late enough for half-closed eyes. */
internal fun sleepyAt(hour: Int): Boolean = hour >= 23 || hour < 6

/** The character the player made on Me, when there is one: it keeps them company in Pip's place. */
internal fun ownPip(): AvatarSpec? = PlazaStore.data.me.avatar.takeIf { it != fresh }
private val fresh by lazy { PassBook.migrate(PlazaData()).me.avatar }

private fun up(t: Float, n: Float = 1f) = if (t <= 0f || t >= 1f) 0f else abs(sin(t * PI.toFloat() * n))
private fun sway(t: Float, n: Float) = if (t <= 0f || t >= 1f) 0f else sin(t * PI.toFloat() * 2 * n) * (1f - t * 0.5f)

/**
 * [down]: how far along the rows the highlight is, 0 to 1, for where Pip looks. [below]: the rows are right under it (the
 * bar) and not down at the side. [leaving]: the menu goes; Pip ducks. [playing]: music is on, and it nods along now and then.
 */
@Composable
internal fun MenuPip(
    item: MenuItem, down: Float, size: Dp, still: Boolean, playing: Boolean, leaving: Boolean, modifier: Modifier = Modifier,
    below: Boolean = false, spec: AvatarSpec? = ownPip(), hour: Int = menuHour(),
) {
    val mirror = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val sleepy = sleepyAt(hour)
    val rise = remember { Animatable(if (still) 1f else 0f) }
    val turn = remember { Animatable(1f) }
    val nod = remember { Animatable(0f) }
    val shut = remember { Animatable(0f) }
    val toX = if (below) 0f else -0.75f * mirror
    val toY = if (below) 0.9f else 0.15f + 0.85f * down
    val x = remember { Animatable(toX) }
    val y = remember { Animatable(toY) }
    var does by remember { mutableStateOf(PipDoes.at(item)) }
    val way = remember { intArrayOf(0) }
    // In the bar its head is what is seen first of it, and comes at once.
    val come = remember { if (still || below) 0 else PipTurns.next(PipTurns.COMES) }
    val lean = remember { Animatable(0f) }

    LaunchedEffect(leaving) {
        if (still) return@LaunchedEffect
        if (leaving) rise.animateTo(0f, tween(PlayMotion.CLOSE_MS, easing = FastOutSlowInEasing))
        else when (come) {
            // Straight up with a bounce; first only the eyes, then the rest; or quickly and a little late.
            0 -> rise.animateTo(1f, spring(0.5f, 260f))
            1 -> { rise.animateTo(0.45f, tween(150)); delay(190); rise.animateTo(1f, spring(0.58f, 300f)) }
            else -> { delay(110); rise.animateTo(1f, spring(0.62f, 420f)) }
        }
    }
    LaunchedEffect(toX, toY) {
        if (still) { x.snapTo(toX); y.snapTo(toY); return@LaunchedEffect }
        launch { x.animateTo(toX, spring(0.7f, 500f)) }
        y.animateTo(toY, spring(0.7f, 500f))
    }
    LaunchedEffect(item, still) {
        val next = PipDoes.at(item)
        if (still) { does = next; return@LaunchedEffect }
        // Held down through the rows, Pip only looks along; it moves where the highlight stays.
        delay(if (rise.value < 0.5f) 300 else 90)
        does = next
        way[0] = PipTurns.next(next.ordinal)
        turn.snapTo(0f)
        turn.animateTo(1f, tween(if (sleepy) 1100 else 760, easing = LinearEasing))
    }
    // At Monitor it leans over for as long as it is there, and straightens up again as it leaves.
    LaunchedEffect(does, still) {
        val to = if (does == PipDoes.Peer) (if (way[0] == 0) -11f else -7f) else 0f
        if (still) lean.snapTo(to) else if (to != 0f) lean.animateTo(to, tween(760, easing = { sin(it * PI.toFloat() / 2) })) else lean.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
    }
    // Alive for as long as somebody is likely to look: half a minute after the last move it sits still.
    LaunchedEffect(item, still, playing, sleepy) {
        if (still) { shut.snapTo(0f); nod.snapTo(0f); return@LaunchedEffect }
        val rnd = kotlin.random.Random
        launch {
            var t = 0
            while (t < LIVELY_MS) {
                val wait = (if (sleepy) 1500 else 2100) + rnd.nextInt(2300); delay(wait.toLong()); t += wait
                repeat(if (rnd.nextInt(5) == 0) 2 else 1) { shut.animateTo(1f, tween(if (sleepy) 190 else 65)); shut.animateTo(0f, tween(if (sleepy) 260 else 95)) }
            }
        }
        if (playing) launch {
            delay(1000); var t = 1000
            while (t < LIVELY_MS) {
                repeat(2 + rnd.nextInt(2)) { nod.animateTo(1f, tween(170)); nod.animateTo(0f, tween(230)) }
                val wait = 1300 + rnd.nextInt(1500); delay(wait.toLong()); t += wait + 1000
            }
        }
    }

    Canvas(
        modifier.size(size).graphicsLayer {
            val t = turn.value
            val h = this.size.height
            val hop = when (does) {
                PipDoes.Hop -> up(t, if (way[0] == 0) 1f else 2f) * (1f - t) * 0.2f
                PipDoes.Cheer -> if (way[0] == 1) up(t, 2f) * 0.1f else 0f
                PipDoes.Photo, PipDoes.Flag -> up(t) * 0.06f
                else -> 0f
            }
            translationY = (1f - rise.value) * h * 1.06f - hop * h + nod.value * h * 0.035f
            transformOrigin = TransformOrigin(0.5f, 1f)
            rotationZ = when (does) {
                PipDoes.Hop -> sway(t, 1f) * 5f
                PipDoes.Cheer -> sway(t, 1.5f) * (if (way[0] == 2) 8f else 3f)
                PipDoes.Wave, PipDoes.Film, PipDoes.Nod -> sway(t, 1f) * 4f
                PipDoes.Worry -> sway(t, 3f) * 2.5f
                else -> 0f
            } + lean.value * mirror + nod.value * (if (way[0] == 1) -4f else 4f) + (1f - rise.value) * (if (come == 2) -16f else 0f) * mirror
        },
    ) { drawMenuPip(does, turn.value, x.value, y.value, shut.value, sleepy, spec) }
}

private const val LIVELY_MS = 30_000

/** The everyday Pip (Design.kt), or the player's own character. */
internal fun DrawScope.drawMenuPip(does: PipDoes, t: Float, lookX: Float, lookY: Float, shut: Float, sleepy: Boolean, own: AvatarSpec?) {
    val w = size.width
    val h = size.height
    if (own != null) {
        val waving = if (does == PipDoes.Wave) up(t * 0.999f + 0.0005f) else 0f
        drawDuoAt(own, w / 2, h * 0.99f, h / 292f, AvatarPose(blink = maxOf(shut, if (sleepy) 0.5f else 0f), lookX = lookX, lookY = lookY, wave = waving, waveSwing = sway(t, 2f), cheer = if (does == PipDoes.Cheer) up(t) else 0f))
    } else {
        // Its feet on the edge it stands on: the drawing leaves a little room below them.
        translate(0f, h * 0.06f) { drawPip(lookX, lookY, 1f - maxOf(shut, if (sleepy) 0.45f else 0f), if (does == PipDoes.Worry) 3 else 0) }
    }
}

internal fun menuHour(): Int = java.util.Calendar.getInstance().apply { timeInMillis = WallClock.now() }.get(java.util.Calendar.HOUR_OF_DAY)
