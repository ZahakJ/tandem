package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.FeatGame
import kotlin.math.abs
import kotlin.math.floor
import kotlinx.coroutines.launch

/*
 * The wall, a layout of Achievements: every badge of one game, those earned first and in color. As large as all of them
 * fit, and never smaller than can be made out: from there on the wall scrolls and keeps the highlighted one in sight.
 * It is one drawing, so a game with some hundred badges costs a step from game to game no more than one with ten.
 */

/** How the badges stand: [across] of them side by side, each [size] big and [gap] apart. */
internal class WallPlan(val across: Int, val size: Float, val gap: Float, val count: Int) {
    val rows: Int get() = (count + across - 1) / across
    val step: Float get() = size + gap
    val high: Float get() = rows * step - gap

    companion object {
        /** As large as [count] badges go into [w] by [h], between [least] and [most]; [share]: the gap's part of a badge. */
        fun of(count: Int, w: Float, h: Float, least: Float, most: Float, share: Float = 0.2f): WallPlan {
            fun size(across: Int) = w / (across + (across - 1) * share)
            val low = minOf(least, w)
            var best: WallPlan? = null
            for (across in 1..count.coerceAtLeast(1)) {
                val s = minOf(size(across), most)
                if (s < low) break
                val p = WallPlan(across, s, s * share, count)
                if (p.high <= h && (best == null || s > best.size)) best = p
            }
            if (best != null) return best
            // Not all of them fit: as small as they may be, the row filled, and it scrolls.
            val across = floor((w + low * share) / (low * (1 + share))).toInt().coerceAtLeast(1)
            return WallPlan(across, size(across), size(across) * share, count)
        }
    }
}

/** The badges of [s] with the one at [at] marked: a thin edge beside a list, the highlight itself where the wall is the page ([page]). */
@Composable
internal fun BadgeWall(s: FeatGame, at: Int, modifier: Modifier = Modifier, page: Boolean = false, plate: Color = Color(0xFF2A2832), mark: Color = Color.White.copy(alpha = 0.7f), edge: Color = Color.White, most: Dp = 84.dp) = BoxWithConstraints(modifier) {
    val d = LocalDensity.current
    val rtl = isRtl
    val feats = s.feats
    // The edge around a badge at the rim, and the soft end of a wall that scrolls, need a little room.
    val rim = with(d) { 6.dp.toPx() }
    val wide = constraints.maxWidth.toFloat()
    val high = constraints.maxHeight.toFloat()
    val plan = remember(feats.size, wide, high, most, d) {
        WallPlan.of(feats.size, wide - rim * 2, high - rim * 2, least = with(d) { maxOf(LEAST_PX, 28.dp.toPx()) }, most = with(d) { most.toPx() })
    }
    if (page) SideEffect { AchievementsUi.wallAcross = plan.across }
    val secrets = AchievementChoices.secrets
    LaunchedEffect(s, secrets) { Badges.want(feats.filterNot { FeatText.secret(it) }.map { it.badge }) }
    val end = (plan.high + rim * 2 - high).coerceAtLeast(0f)
    val scroll = remember(s.key) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val still = Motion.still
    LaunchedEffect(s.key, at, plan) {
        if (at !in feats.indices) { if (scroll.value > end) scroll.snapTo(end); return@LaunchedEffect }
        val top = rim + at / plan.across * plan.step
        // A row above and below stays in sight.
        val clear = minOf(plan.step, ((high - plan.size) / 2).coerceAtLeast(0f))
        val to = scroll.targetValue.coerceIn(minOf(top + plan.size + clear - high, top - clear), top - clear).coerceIn(0f, end)
        if (to != scroll.value) if (still || abs(to - scroll.value) > high) scroll.snapTo(to) else scroll.animateTo(to, Motion.glide())
    }
    val shown = at in feats.indices
    val x by animateFloatAsState(if (shown) (at % plan.across).toFloat() else 0f, Motion.glide(), label = "wall-x")
    val y by animateFloatAsState(if (shown) (at / plan.across).toFloat() else 0f, Motion.glide(), label = "wall-y")
    val pick by rememberUpdatedState { p: Offset ->
        val across = if (rtl) wide - p.x else p.x
        val col = floor((across - rim + plan.gap / 2) / plan.step).toInt()
        val row = floor((p.y + scroll.value - rim + plan.gap / 2) / plan.step).toInt()
        if (col in 0 until plan.across && row >= 0) AchievementsUi.pickBadge(row * plan.across + col)
    }
    val said = FeatText.count(s)
    // The rows go soft where the wall runs on.
    val fade = with(d) { 26.dp.toPx() }
    Canvas(
        Modifier.fillMaxSize().testTag("achievements-wall").semantics { contentDescription = said }
            .pointerInput(end) { if (end > 0f) detectVerticalDragGestures { c, by -> c.consume(); scope.launch { scroll.snapTo((scroll.value - by).coerceIn(0f, end)) } } }
            .pointerInput(Unit) { detectTapGestures { pick(it) } }
            .edgeFade(false, 26.dp, { (scroll.value / fade).coerceIn(0f, 1f) }, { ((end - scroll.value) / fade).coerceIn(0f, 1f) }),
    ) {
        Badges.arrived
        val off = scroll.value
        for (i in feats.indices) {
            val top = rim + i / plan.across * plan.step - off
            if (top > size.height || top + plan.size < 0) continue
            val from = rim + i % plan.across * plan.step
            badge(feats[i], Offset(if (rtl) size.width - from - plan.size else from, top), plan.size, plate, mark)
        }
        if (shown) {
            val out = (if (page) 4.dp else 3.5.dp).toPx()
            val from = rim + x * plan.step
            val round = plan.size * ROUND + out
            drawRoundRect(
                edge, Offset((if (rtl) size.width - from - plan.size else from) - out, rim + y * plan.step - off - out), Size(plan.size + out * 2, plan.size + out * 2),
                CornerRadius(round), Stroke((if (page) 2.5.dp else 2.dp).toPx()),
            )
        }
    }
}

/** The smallest a badge gets, in the screen's own pixels: both services draw theirs at 64. */
private const val LEAST_PX = 56f
private const val ROUND = 0.24f

private fun DrawScope.badge(f: Feat, at: Offset, side: Float, plate: Color, mark: Color) {
    val secret = FeatText.secret(f)
    val b = if (secret) null else Badges.of(f.badge)
    drawRoundRect(plate, at, Size(side, side), CornerRadius(side * ROUND))
    if (b != null) {
        val s = side / minOf(b.w, b.h)
        withTransform({ translate(at.x, at.y); scale(s, s, Offset.Zero) }) {
            drawRoundRect(b.brush, size = Size(side / s, side / s), cornerRadius = CornerRadius(side / s * ROUND), alpha = if (f.earned) 1f else 0.55f, colorFilter = if (f.earned) null else GrayBadge)
        }
    } else {
        val pad = side * 0.27f
        inset(at.x + pad, at.y + pad, size.width - at.x - side + pad, size.height - at.y - side + pad) { drawGlyph(if (secret) Glyph.Lock else Glyph.Trophy, mark) }
    }
}
