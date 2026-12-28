package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import io.github.zahakj.tandem.audio.Sfx
import io.github.zahakj.tandem.bottom.BottomIds
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.MoveSpec
import io.github.zahakj.tandem.bottom.Moves

/**
 * Moves drawn (bottom/Moves.kt): two layers of pages that are already drawn, the one that leaves and the one that
 * arrives, each slid, folded, scaled, clipped or faded by the move's clock. Nothing is laid out again, nothing is
 * blurred, and no move takes a press: a new change during a move starts from where the pages are now.
 */

/** The arriving page's pieces, when they come one by one: read by each piece as it is drawn (BottomSquares.kt). */
internal class MoveArrival(val spec: MoveSpec, val progress: () -> Float)

internal val LocalArrival = compositionLocalOf<MoveArrival?> { null }

/**
 * How many of a page's pieces are put in: all of them, but for a page being got ready out of sight, which takes a few
 * more each frame so that no frame carries a whole page.
 */
internal val LocalWarm = compositionLocalOf { Int.MAX_VALUE }

/** How many of a page's pieces draw from the readings of now; the others keep those they had. All of them, on a page at rest in view. */
internal val LocalLive = compositionLocalOf { Int.MAX_VALUE }

/**
 * A view that has just come (the companion after the game's face, the Monitor): its pieces are put in a few a frame,
 * so that a full page costs no long frame. Today's fade shows nothing of it: the coming view waits unseen that long.
 */
@Composable
internal fun Staged(content: @Composable () -> Unit) {
    val outer = LocalWarm.current
    var n by remember { androidx.compose.runtime.mutableIntStateOf(LIVE_STEP) }
    LaunchedEffect(Unit) {
        while (n < WARM_ALL) { withFrameNanos { }; n += LIVE_STEP }
        n = Int.MAX_VALUE
    }
    CompositionLocalProvider(LocalWarm provides minOf(outer, n), content = content)
}

/** In a game a page's pieces take a new second's readings a few a frame, not all in one. */
internal val LocalSpread = compositionLocalOf { false }

/**
 * Which of a page's pieces have the readings of now: all of them (Int.MAX_VALUE) at rest, a growing few after a new
 * second or after the page was turned to, so that no one frame works every piece out.
 */
internal class Spread(private var at: Long) {
    /** Every piece has the readings of now: the ones kept for the others can be let go. */
    var settled = true
        private set

    /** How many pieces have the readings of [now], given how many had ([took]) and how many the turn allows ([live]). */
    fun next(live: Int, took: Int, spread: Boolean, now: Long): Int {
        if (live != Int.MAX_VALUE) {
            // Out of sight, leaving or just turned to: the turn decides. Left in the middle of a second, it settles.
            settled = took != Int.MAX_VALUE
            at = now
            return Int.MAX_VALUE
        }
        settled = false
        if (took != Int.MAX_VALUE) return took
        if (spread && now != at) { at = now; return LIVE_STEP }
        settled = true
        return took
    }
}

/** The companion waking by a move that brings the pieces one by one: there is one companion, and it wakes as a whole. */
internal object WakeArrival { var now by mutableStateOf<MoveArrival?>(null) }

/** Today's short fade, as a move: used where a setup with moves of its own keeps the classic one at a moment. */
internal val ClassicMove = MoveSpec("fade", "fade", "together", "middle", "snap", "soft", "none")

internal fun moveEasing(feel: String): Easing = when (feel) {
    "springy" -> CubicBezierEasing(0.34f, 1.45f, 0.64f, 1f)
    "crisp" -> CubicBezierEasing(0.2f, 0f, 0f, 1f)
    else -> FastOutSlowInEasing
}

/**
 * The move for [id] as it will be drawn here: null when pages should just change (None, or Android's animations
 * turned off); a short fade with Reduce motion; today's fade for the classic move.
 */
internal fun moveToDraw(id: String, animations: Boolean, reduce: Boolean): MoveSpec? = when {
    !animations || id == Moves.NONE -> null
    reduce -> ClassicMove
    id == BottomIds.MOVE_CLASSIC -> ClassicMove
    else -> Moves.spec(id) { BottomStore.move(it) } ?: ClassicMove
}

/** Whether Android draws animations at all (Settings, Accessibility, Remove animations). */
internal fun androidAnimates(ctx: android.content.Context): Boolean =
    runCatching { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f }.getOrDefault(true)

/** A move's sound, from the sounds Tandem has. */
internal fun moveSound(spec: MoveSpec) {
    when (spec.sound) {
        "tick" -> Sounds.play(Sfx.Key); "click" -> Sounds.play(Sfx.Select); "swish" -> Sounds.play(Sfx.Swap)
        "chime" -> Sounds.play(Sfx.Confirm); "hum" -> Sounds.play(Sfx.SaverOut)
    }
}

/** Which way a page goes: across and down, each -1, 0 or 1. */
private fun way(spec: MoveSpec, back: Boolean): Pair<Float, Float> {
    val (x, y) = when (spec.direction) { "right" -> 1f to 0f; "up" -> 0f to -1f; "down" -> 0f to 1f; else -> -1f to 0f }
    return if (back) -x to -y else x to y
}

private fun origin(spec: MoveSpec, tile: TransformOrigin?): TransformOrigin = when (spec.direction) {
    "left" -> TransformOrigin(0f, 0.5f); "right" -> TransformOrigin(1f, 0.5f); "up" -> TransformOrigin(0.5f, 0f); "down" -> TransformOrigin(0.5f, 1f)
    "tile" -> tile ?: TransformOrigin.Center
    else -> TransformOrigin.Center
}

/** Six blinds: the part of each that shows, [share] of its depth; across for a move to the side, else down. */
private fun Modifier.blinds(spec: MoveSpec, share: () -> Float): Modifier = drawWithContent {
    val f = share()
    if (f >= 0.999f) { drawContent(); return@drawWithContent }
    if (f <= 0.001f) return@drawWithContent
    val across = spec.direction == "left" || spec.direction == "right"
    val n = 6
    val path = Path()
    for (i in 0 until n) {
        if (across) { val w = size.width / n; path.addRect(Rect(i * w, 0f, i * w + w * f, size.height)) }
        else { val h = size.height / n; path.addRect(Rect(0f, i * h, size.width, i * h + h * f)) }
    }
    clipPath(path) { this@drawWithContent.drawContent() }
}

/**
 * Between two views that each cover the screen, blinds and a fold never show the ground between them: the new page's
 * blinds open over the old page, and the old page folds away over the new one lying beneath.
 */
internal fun movesOver(spec: MoveSpec, under: Boolean): Boolean = under && spec.leaves == spec.arrives && (spec.leaves == "blinds" || spec.leaves == "fold")

/**
 * The page that leaves, at [t] of the move. [under]: the arriving page covers the whole screen, so a page that fades
 * stays as it is beneath it until it is covered; the screen never dips towards the ground between two pages.
 */
internal fun Modifier.moveLeaves(spec: MoveSpec, back: Boolean, under: Boolean = false, t: () -> Float): Modifier {
    // A page that goes before the next comes gathers speed as it goes; two pages moving together share one curve.
    val ease = if (Moves.inTurn(spec)) CubicBezierEasing(if (spec.feel == "crisp") 0.2f else 0.45f, 0f, 1f, 1f) else moveEasing(spec.feel)
    val over = movesOver(spec, under)
    fun gone() = (if (over) moveEasing(spec.feel).transform(t()) else ease.transform(Moves.left(spec, t()))).coerceIn(0f, 1f)
    return (if (spec.leaves == "blinds" && !over) blinds(spec) { 1f - gone() } else this).graphicsLayer {
        val l = gone()
        when (spec.leaves) {
            "slide" -> { val (x, y) = way(spec, back); translationX = x * size.width * l; translationY = y * size.height * l }
            // Shut like a lid: turned away round its edge (round its middle line, when the move has no side).
            "fold" -> {
                // Turned as one picture: its pieces are drawn flat once, not each cut to shape at an angle.
                transformOrigin = origin(spec, null); cameraDistance = 14f; compositingStrategy = CompositingStrategy.Offscreen
                when (spec.direction) { "left" -> rotationY = 90f * l; "right" -> rotationY = -90f * l; "up" -> rotationX = -90f * l; else -> rotationX = 90f * l }
                alpha = if (l >= 0.999f) 0f else 1f
            }
            // To a line, then the line to a spark.
            "shrink" -> {
                scaleY = 1f - 0.994f * (l / 0.6f).coerceAtMost(1f)
                scaleX = if (l > 0.6f) 1f - (l - 0.6f) / 0.4f else 1f
                alpha = if (l >= 0.999f) 0f else 1f
            }
            // Whole beneath the new page's blinds until they have closed over it.
            "blinds" -> alpha = if ((if (over) t() else l) >= 0.999f) 0f else 1f
            else -> alpha = if (under) (if (Moves.arrived(spec, t()) >= 0.999f) 0f else 1f) else 1f - l
        }
    }
}

/** The page that arrives, at [t] of the move; [tile]: where it grows from, when the move says "from the tile". */
internal fun Modifier.moveArrives(spec: MoveSpec, back: Boolean, tile: TransformOrigin?, under: Boolean = false, t: () -> Float): Modifier {
    val ease = moveEasing(spec.feel)
    val each = spec.pieces != "together"
    val over = movesOver(spec, under)
    // Lying whole beneath the page that folds away.
    if (over && spec.arrives == "fold") return this
    fun came() = if (over) t() else Moves.arrived(spec, t())
    return (if (spec.arrives == "blinds") blinds(spec) { came() } else this).graphicsLayer {
        val raw = came()
        val a = ease.transform(raw)
        when (spec.arrives) {
            "slide" -> { val (x, y) = way(spec, back); translationX = -x * size.width * (1f - a); translationY = -y * size.height * (1f - a) }
            // Opened from the other side; a springy one swings a little past flat.
            "fold" -> {
                transformOrigin = origin(spec, null); cameraDistance = 14f
                if (raw < 0.999f) compositingStrategy = CompositingStrategy.Offscreen
                val turn = 90f * (1f - a)
                when (spec.direction) { "left" -> rotationY = -turn; "right" -> rotationY = turn; "up" -> rotationX = turn; else -> rotationX = -turn }
                alpha = if (raw <= 0.001f) 0f else 1f
            }
            "grow" -> {
                // Its pieces grow each for itself, or the page as one from where the move says.
                if (!each) { transformOrigin = origin(spec, tile); val s = 0.3f + 0.7f * a; scaleX = s; scaleY = s }
                alpha = (raw * 3f).coerceIn(0f, 1f)
            }
            "rise" -> {
                if (!each) { val (x, y) = way(spec, back); translationX = -x * size.width * 0.1f * (1f - a); translationY = -y * size.height * 0.1f * (1f - a) }
                alpha = (raw * (if (each) 4f else 1.5f)).coerceIn(0f, 1f)
            }
            "blinds" -> alpha = if (raw <= 0.001f) 0f else 1f
            else -> alpha = raw
        }
    }
}

/** One piece of the arriving page, [index] of [count], [far] from the page's middle (0 to 1): its own turn of the arrival. */
internal fun Modifier.pieceArrives(arrival: MoveArrival?, index: Int, count: Int, far: Float): Modifier {
    val spec = arrival?.spec ?: return this
    if (spec.pieces == "together") return this
    val ease = moveEasing(spec.feel)
    val (start, len) = Moves.turn(spec, index, count, far)
    return graphicsLayer {
        val raw = ((arrival.progress() - start) / len).coerceIn(0f, 1f)
        if (raw >= 0.999f) return@graphicsLayer
        val q = ease.transform(raw)
        alpha = (raw * 2f).coerceIn(0f, 1f)
        when (spec.arrives) {
            "grow" -> { val s = 0.6f + 0.4f * q; scaleX = s; scaleY = s }
            "fold" -> scaleY = q.coerceAtLeast(0f)
            "fade", "blinds" -> Unit
            else -> { val (x, y) = way(spec, false); translationX = -x * size.width * 0.35f * (1f - q); translationY = -y * size.height * 0.35f * (1f - q) }
        }
    }
}

/** A move stopped at [t], or played by whoever moves [t]: [leaving] under the move's leave, [arriving] under its arrival. */
@Composable
internal fun MoveStage(spec: MoveSpec, t: () -> Float, modifier: Modifier = Modifier, back: Boolean = false, tile: TransformOrigin? = null, leaving: @Composable () -> Unit, arriving: @Composable () -> Unit) {
    Box(modifier.clipToBounds()) {
        Box(Modifier.fillMaxSize().then(if (movesOver(spec, true) && spec.leaves == "fold") Modifier.zIndex(1f) else Modifier).moveLeaves(spec, back, under = true, t = t)) { leaving() }
        Box(Modifier.fillMaxSize().moveArrives(spec, back, tile, under = true, t = t)) {
            CompositionLocalProvider(LocalArrival provides if (spec.pieces != "together") MoveArrival(spec) { Moves.arrived(spec, t()) } else null) { arriving() }
        }
    }
}

/** More pieces than a page holds. */
private const val WARM_ALL = 64

/** Pieces that take the readings of now in one frame, on a page just turned to. */
internal const val LIVE_STEP = 6

private class HostState<T>(first: T) {
    var shown by mutableStateOf(first)
    var leaving by mutableStateOf<T?>(null)
    var spec by mutableStateOf<MoveSpec?>(null)
    var back = false
    var under = false
    var at = 0L
    /** The move's clock. Set back in the same frame as the change, so the new page is never seen whole before its move. */
    var t by androidx.compose.runtime.mutableFloatStateOf(1f)
    var run by mutableIntStateOf(0)
    /** Pages kept ready out of sight, each with how many of its pieces are in. */
    val warm = androidx.compose.runtime.mutableStateMapOf<T, Int>()
    /** A page just turned to that was kept ready: how many of its pieces have taken the readings of now. */
    val live = androidx.compose.runtime.mutableStateMapOf<T, Int>()
}

/**
 * [content] for [target]; when the target changes, the old one leaves and the new one arrives by the move [spec]
 * gives for that change (null: it just changes). The new content is there and takes presses from the first frame; a
 * change during a move starts the next one at once.
 *
 * [keep]: the pages a press away. They are put together out of sight while this one rests, a few pieces a frame, so
 * that turning to one costs no long frame; a page that is no longer a neighbour is let go the same way. Never more
 * than these are kept. Kept pages are drawn into their layers and not shown, and work nothing out while they wait.
 */
@Composable
internal fun <T : Any> MoveHost(
    target: T, modifier: Modifier = Modifier, keep: List<T> = emptyList(), spec: (from: T, to: T) -> MoveSpec?, back: (from: T, to: T) -> Boolean = { _, _ -> false },
    tile: () -> TransformOrigin? = { null }, onStart: (MoveSpec) -> Unit = {},
    /** The arriving view covers the whole screen (it has a ground of its own): the leaving one stays beneath it. */
    covers: (to: T) -> Boolean = { false },
    content: @Composable (T) -> Unit,
) {
    val s = remember { HostState(target) }
    if (s.shown != target) {
        val next = spec(s.shown, target)
        s.back = back(s.shown, target)
        s.under = covers(target)
        // The page that was in view is whole: as a neighbour it stays as it is.
        if (s.shown in keep) s.warm[s.shown] = Int.MAX_VALUE
        s.live.remove(s.shown)
        if (s.warm.containsKey(target)) s.live[target] = LIVE_STEP
        s.leaving = if (next != null) s.shown else null
        s.spec = next
        s.shown = target
        s.at = System.nanoTime()
        s.t = if (next != null) 0f else 1f
        s.run++
    }
    LaunchedEffect(s.run) {
        val now = s.spec
        if (s.run == 0 || now == null) { s.t = 1f; return@LaunchedEffect }
        onStart(now)
        // The new page is laid out and drawn once before anything moves, so the move is whole; what that took comes
        // off the move, and the change as a whole stays within the limit.
        val spent = ((withFrameNanos { it } - s.at) / 1_000_000L).coerceIn(0L, 300L).toInt()
        androidx.compose.animation.core.animate(0f, 1f, animationSpec = tween((Moves.ms(now).coerceAtMost(Moves.MAX_MS) - spent).coerceAtLeast(120), easing = LinearEasing)) { v, _ -> s.t = v }
        s.t = 1f; s.leaving = null; s.spec = null
    }
    LaunchedEffect(target) {
        var n = s.live[target] ?: return@LaunchedEffect
        while (n < WARM_ALL) { withFrameNanos { }; n += LIVE_STEP; s.live[target] = n }
        s.live.remove(target)
    }
    LaunchedEffect(target, keep) {
        // Once the change is over and the page rests.
        kotlinx.coroutines.delay(450)
        s.warm.remove(target)
        for (item in s.warm.keys.toList()) if (item !in keep) {
            var n = minOf(s.warm[item] ?: 0, WARM_ALL)
            while (n > 0) { withFrameNanos { }; n -= 4; s.warm[item] = maxOf(n, 0) }
            s.warm.remove(item)
        }
        for (item in keep) if (item != target && (s.warm[item] ?: 0) < WARM_ALL) {
            var n = s.warm[item] ?: 0
            while (n < WARM_ALL) { withFrameNanos { }; n += 2; s.warm[item] = n }
            s.warm[item] = Int.MAX_VALUE
        }
    }
    Box(modifier.clipToBounds()) {
        val now = s.spec
        val leaving = s.leaving
        val seen = listOfNotNull(leaving, s.shown).distinct()
        val outer = LocalWarm.current
        for (item in s.warm.keys.filter { it !in seen } + seen) key(item) {
            val leaves = item != s.shown
            val ready = item !in seen
            Box(Modifier.fillMaxSize().then(if (ready) Modifier.graphicsLayer { alpha = 0f } else if (now == null) Modifier else if (leaves) (if (movesOver(now, s.under) && now.leaves == "fold") Modifier.zIndex(1f) else Modifier).moveLeaves(now, s.back, s.under) { s.t } else Modifier.moveArrives(now, s.back, tile(), s.under) { s.t })) {
                CompositionLocalProvider(
                    LocalArrival provides if (now != null && !leaves && now.pieces != "together") MoveArrival(now) { Moves.arrived(now, s.t) } else null,
                    LocalWarm provides if (ready) minOf(outer, s.warm[item] ?: 0) else outer,
                    LocalLive provides if (ready || leaves) 0 else s.live[item] ?: Int.MAX_VALUE,
                    LocalSpread provides true,
                ) { content(item) }
                // The page that leaves takes no finger: a press during a move belongs to the page that arrives.
                if (leaves) Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } })
            }
        }
    }
}
