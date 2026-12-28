package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.RowPart
import io.github.zahakj.tandem.data.TrophyTier

/*
 * A trophy as it stands on a shelf: its own picture in a frame, metal once it is earned, plain and gray before that.
 * The frame has the corner of the player's look. Where a service gave no picture a symbol is drawn on the metal, and a
 * trophy its game hides has a lock. A whole row is one drawing ([MedalStrip]), so a shelf costs the same however full.
 */

private val gray = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** What the look gives a medal: how round it is, and the colors of one still to earn. */
internal class MedalLook(val round: Float, val plate: Color, val edge: Color, val lock: Color, private val pale: Boolean) {
    /**
     * What a frame or a bar fills with: the metal's light. In a light look that would not show: its shade then, and for
     * the gray metals a blue, since gray on a gray track reads as nothing done.
     */
    fun fill(metal: Pair<Color, Color>): Color = if (!pale) metal.first else if (metal.second.blue > metal.second.red) STEEL else lerp(metal.second, Color.Black, 0.15f)

    /** The paint of an earned one, in a square of side 1: made once for a metal, whatever the size and the number. */
    internal class Metal(val frame: Brush, val halo: Brush)
    private val metals = HashMap<Pair<Color, Color>, Metal>()
    internal fun metal(m: Pair<Color, Color>): Metal = metals.getOrPut(m) {
        Metal(
            Brush.linearGradient(listOf(lerp(m.first, Color.White, 0.55f), m.first, m.second), Offset.Zero, Offset(1f, 1f)),
            Brush.radialGradient(0f to m.first.copy(alpha = if (pale) 0.5f else 0.42f), 0.55f to m.first.copy(alpha = 0.16f), 1f to m.first.copy(alpha = 0f), center = Offset(0.5f, 0.5f), radius = 0.86f),
        )
    }
    /** The light along the top of what is earned. */
    internal val gloss: Brush = Brush.linearGradient(0f to Color.White.copy(alpha = 0.34f), 0.42f to Color.White.copy(alpha = 0.06f), 0.43f to Color.Transparent, 1f to Color.Transparent, start = Offset.Zero, end = Offset(0.8f, 1f))
}

private val STEEL = Color(0xFF2F689E)

internal val medalLook: MedalLook
    @Composable get() {
        val t = Themes.live
        return remember(t.corner, t.card, t.cardHigh, t.text) {
            val pale = t.card.luminance() > 0.5f
            MedalLook((t.corner / 60f).coerceIn(0.05f, 0.5f), lerp(t.cardHigh, t.text, 0.05f).copy(alpha = 1f), t.text.copy(alpha = if (pale) 0.13f else 0.2f), t.text.copy(alpha = 0.42f), pale)
        }
    }

/** The symbols that stand in for a picture nobody gave, one of them for each trophy and always the same one. */
private val standIns = listOf("hundred-hours", "regular", "marathon", "thousand-hours", "credits", "devoted", "completionist", "travelled", "week", "sampler")

private fun Feat.standIn(): String = if (key.startsWith("t:")) key.substring(2) else standIns[(key.hashCode() and 0x7fffffff) % standIns.size]

/** A rounded square's outline from the middle of its top, the way a clock goes: what a frame fills along. */
private fun framePath(at: Offset, s: Float, r: Float): Path = Path().apply {
    val x = at.x; val y = at.y; val d = r * 2
    moveTo(x + s / 2, y); lineTo(x + s - r, y)
    arcTo(androidx.compose.ui.geometry.Rect(x + s - d, y, x + s, y + d), -90f, 90f, false)
    lineTo(x + s, y + s - r)
    arcTo(androidx.compose.ui.geometry.Rect(x + s - d, y + s - d, x + s, y + s), 0f, 90f, false)
    lineTo(x + r, y + s)
    arcTo(androidx.compose.ui.geometry.Rect(x, y + s - d, x + d, y + s), 90f, 90f, false)
    lineTo(x, y + r)
    arcTo(androidx.compose.ui.geometry.Rect(x, y, x + d, y + d), 180f, 90f, false)
    close()
}

private fun DrawScope.lock(ink: Color, c: Offset, s: Float) {
    val w = s * 0.34f
    drawRoundRect(ink, Offset(c.x - w / 2, c.y - s * 0.02f), Size(w, s * 0.25f), CornerRadius(s * 0.05f))
    val a = s * 0.2f
    drawArc(ink, 180f, 180f, false, Offset(c.x - a / 2, c.y - s * 0.17f), Size(a, s * 0.26f), style = Stroke(s * 0.055f))
}

/**
 * [f] at [at], [s] a side. [secret]: nothing of it is told, its picture least of all. [far] 0..1: the frame of one
 * still to earn is filled that much of the way round (how much of its game is done); below 0 it is plain.
 */
internal fun DrawScope.medal(f: Feat, secret: Boolean, look: MedalLook, at: Offset, s: Float, far: Float = -1f) {
    Badges.arrived
    val (light, shade) = TrophyText.metal(f)
    val r = look.round * s
    val edge = (s * (if (far >= 0f) 0.075f else 0.06f)).coerceAtLeast(1.5f * density)
    val badge = if (secret) null else Badges.of(f.badge)
    // Its picture still on its way: a quiet frame until it is in, never a bright blank one.
    val waits = badge == null && !secret && !Badges.missing(f.badge)
    if (f.earned && !waits) metal(look, light to shade, at, s)
    else {
        drawRoundRect(look.plate, at, Size(s, s), CornerRadius(r))
        val e = if (far >= 0f) edge else edge * 0.7f
        drawRoundRect(look.edge, at + Offset(e / 2, e / 2), Size(s - e, s - e), CornerRadius((r - e / 2).coerceAtLeast(0f)), style = Stroke(e))
        if (far > 0f) {
            val whole = framePath(at + Offset(e / 2, e / 2), s - e, (r - e / 2).coerceAtLeast(0.1f))
            val m = PathMeasure().apply { setPath(whole, false) }
            val part = Path()
            m.getSegment(0f, m.length * far.coerceAtMost(1f), part, true)
            drawPath(part, look.fill(light to shade), style = Stroke(e, cap = StrokeCap.Round))
        }
    }
    val c = at + Offset(s / 2, s / 2)
    when {
        badge != null -> {
            // The frame, a hair of the plate, then the picture whole: never cut to a circle.
            val inset = edge * (if (far >= 0f) 1.5f else 1f)
            val room = s - inset * 2
            val by = room / maxOf(badge.w, badge.h)
            val w = badge.w * by
            val h = badge.h * by
            withTransform({ translate(c.x - w / 2, c.y - h / 2); scale(by, by, Offset.Zero) }) {
                drawRoundRect(badge.brush, size = Size(badge.w.toFloat(), badge.h.toFloat()), cornerRadius = CornerRadius((r - inset).coerceAtLeast(0f) / by), alpha = if (f.earned) 1f else 0.76f, colorFilter = if (f.earned) null else gray)
            }
        }
        // On its way: the frame alone, for the moment it takes.
        waits -> Unit
        f.earned -> trophySymbol(f.standIn(), lerp(shade, Color.Black, 0.35f), at + Offset(s * 0.21f, s * 0.21f), s * 0.58f)
        !secret -> trophySymbol(f.standIn(), lerp(look.lock, light, 0.5f), at + Offset(s * 0.26f, s * 0.26f), s * 0.48f)
        else -> lock(look.lock, c, s)
    }
    if (f.earned && !waits) unit(at, s) { drawRoundRect(look.gloss, size = Size(1f, 1f), cornerRadius = CornerRadius(look.round)) }
}

/** Draws in a square of side 1 laid over [at], [s] a side. */
private inline fun DrawScope.unit(at: Offset, s: Float, draw: DrawScope.() -> Unit) = withTransform({ translate(at.x, at.y); scale(s, s, Offset.Zero) }) { draw() }

/** The frame of an earned one, and the light it gives off. */
private fun DrawScope.metal(look: MedalLook, m: Pair<Color, Color>, at: Offset, s: Float) {
    val paint = look.metal(m)
    unit(at, s) {
        drawCircle(paint.halo, 0.86f, Offset(0.5f, 0.5f))
        drawRoundRect(paint.frame, size = Size(1f, 1f), cornerRadius = CornerRadius(look.round))
    }
}

/** A trophy nobody has earned, to show what goes here: a metal and a symbol, no name to it. */
internal fun DrawScope.sampleMedal(tier: TrophyTier, symbol: String, look: MedalLook, at: Offset, s: Float) {
    val m = tier.metal()
    metal(look, m, at, s)
    trophySymbol(symbol, lerp(m.second, Color.Black, 0.35f), at + Offset(s * 0.21f, s * 0.21f), s * 0.58f)
    unit(at, s) { drawRoundRect(look.gloss, size = Size(1f, 1f), cornerRadius = CornerRadius(look.round)) }
}

/** One trophy by itself, [size] a side. [ring] thicker than nothing on one still to earn: its frame fills as its game does. */
@Composable
internal fun Medal(f: Feat, size: Dp, ring: Dp, modifier: Modifier = Modifier) {
    val look = medalLook
    val secret = TrophyText.secret(f)
    LaunchedEffect(f.badge, secret) { if (!secret) Badges.want(listOf(f.badge)) }
    Canvas(modifier.size(size)) { medal(f, secret, look, Offset.Zero, this.size.minDimension, if (ring > 0.dp && !f.earned) f.progress else -1f) }
}

/** Where the place [slot] begins in a strip of [cols], each [side] wide. */
private fun corner(slot: Int, cols: Int, side: Float, rtl: Boolean): Offset {
    val x = slot % cols
    return Offset((if (rtl) cols - 1 - x else x) * side, (slot / cols) * side)
}

/**
 * The trophies of a shelf that [part] says show, [cols] to a line, each in a place [cell] wide. The one at [picked]
 * stands larger in a ring. A place at either end says how many more there are that way, and a tap on it goes there.
 */
@Composable
internal fun MedalStrip(feats: List<Feat>, part: RowPart, cols: Int, cell: Dp, medal: Dp, picked: Int, modifier: Modifier = Modifier, tap: (Int) -> Unit) {
    val look = medalLook
    val rtl = isRtl
    val shown = remember(feats, part) { feats.subList(part.first, part.first + part.count) }
    val secrets = TrophyChoices.secrets
    LaunchedEffect(shown, secrets) { Badges.want(shown.filter { !TrophyText.secret(it) }.map { it.badge }) }
    val measure = rememberTextMeasurer(4)
    val ink = Palette.Text
    val style = TextStyle(color = ink, fontSize = (cell.value * 0.31f).coerceIn(10f, 13f).sp, fontWeight = FontWeight.ExtraBold, fontFamily = Nunito, textDirection = TextDirection.Ltr)
    val before = remember(part.before, style) { if (part.before > 0) measure.measure("+${part.before}", style) else null }
    val after = remember(part.after, style) { if (part.after > 0) measure.measure("+${part.after}", style) else null }
    val halo = chosenInk
    val grown = remember { Animatable(1f) }
    val key = feats.getOrNull(picked)?.key
    LaunchedEffect(key) { if (key != null && !Motion.still) { grown.snapTo(0.5f); grown.animateTo(1f, Motion.timed(150, 0, Motion.Prompt)) } else grown.snapTo(1f) }
    val lines = (part.slots + cols - 1) / cols.coerceAtLeast(1)
    val doTap by rememberUpdatedState(tap)
    Box(
        modifier.size(cell * cols, cell * lines.coerceAtLeast(1)).pointerInput(part, cols, rtl) {
            detectTapGestures { p ->
                val side = cell.toPx()
                val x = ((if (rtl) size.width - p.x else p.x) / side).toInt().coerceIn(0, cols - 1)
                val slot = (p.y / side).toInt() * cols + x
                when {
                    slot >= part.slots -> Unit
                    part.before > 0 && slot == 0 -> doTap(part.first - 1)
                    part.after > 0 && slot == part.slots - 1 -> doTap(part.first + part.count)
                    else -> doTap(part.first + slot - (if (part.before > 0) 1 else 0))
                }
            }
        },
    ) {
        // Those that stand still are a picture of their own; only the picked one is painted while it grows into its ring.
        Canvas(Modifier.requiredSize(cell * (cols + 1), cell * (lines.coerceAtLeast(1) + 1)).kept()) {
            fun place(slot: Int) = corner(slot, cols, cell.toPx(), rtl) + Offset(cell.toPx() / 2, cell.toPx() / 2)
            val side = cell.toPx()
            val s = medal.toPx()
            fun more(slot: Int, words: androidx.compose.ui.text.TextLayoutResult) {
                val at = place(slot)
                drawText(words, ink.copy(alpha = 0.8f), Offset(at.x + (side - words.size.width) / 2, at.y + (side - words.size.height) / 2))
            }
            before?.let { more(0, it) }
            after?.let { more(part.slots - 1, it) }
            val pad = (side - s) / 2
            for (i in 0 until part.count) {
                val n = part.first + i
                if (n == picked) continue
                medal(shown[i], TrophyText.secret(shown[i]), look, place(part.slot(n)) + Offset(pad, pad), s)
            }
        }
        Canvas(Modifier.matchParentSize()) {
            fun place(slot: Int) = corner(slot, cols, cell.toPx(), rtl)
            val side = cell.toPx()
            val s = medal.toPx()
            if (picked in part.first until part.first + part.count) {
                val f = shown[picked - part.first]
                val w = 2.dp.toPx()
                val gap = 1.5.dp.toPx() + w / 2
                // With its ring it stays in its own place, clear of the ones beside it.
                val big = (s + (side - s) * 0.42f * grown.value).coerceAtMost(side - (gap + w / 2) * 2)
                val at = place(part.slot(picked)) + Offset((side - big) / 2, (side - big) / 2)
                medal(f, TrophyText.secret(f), look, at, big)
                drawRoundRect(halo, at - Offset(gap, gap), Size(big + gap * 2, big + gap * 2), CornerRadius(look.round * big + gap), style = Stroke(w))
            }
        }
    }
}
