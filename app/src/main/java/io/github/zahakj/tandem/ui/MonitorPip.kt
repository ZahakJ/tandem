package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import io.github.zahakj.tandem.monitor.PipFace

/**
 * Pip on the monitor page (the same little two-screen handheld as Design.kt's Pip), with a face for how the game
 * feels (MoodHold, MonitorFace.kt): happy on pace, focused a little behind, worried well behind, shaky when it
 * hitches, warm and sweating when the handheld runs hot, sleepy with no game timed. The mood is held, so the face
 * changes seldom and only for a reason.
 *
 * It costs nothing while it sits there: no blink, no bob, no clock. It moves only when its face changes, one small hop,
 * and not at all with Reduce motion (or battery saver).
 */
@Composable
fun MonitorPip(face: PipFace, size: Dp, modifier: Modifier = Modifier) {
    val hop = remember { Animatable(0f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(face) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        if (Themes.still) return@LaunchedEffect
        hop.snapTo(0f); hop.animateTo(1f, tween(150)); hop.animateTo(0f, spring(0.4f, 320f))
    }
    Canvas(modifier.size(size).graphicsLayer { translationY = -hop.value * size.toPx() * 0.16f }) { drawPip(face) }
}

internal fun DrawScope.drawPip(face: PipFace) {
    val w = size.width
    val h = size.height
    val r = CornerRadius(w * 0.14f)
    val top = Size(w * 0.84f, h * 0.44f)
    val bottom = Size(w * 0.72f, h * 0.36f)
    val topAt = Offset((w - top.width) / 2, h * 0.04f)
    val bottomAt = Offset((w - bottom.width) / 2, h * 0.56f)
    val dark = Themes.live.dark
    val screen = if (dark) Palette.NightDeep else Palette.Text
    val screen2 = if (dark) Palette.Night else Palette.Text.copy(alpha = 0.85f)
    val ink = if (dark) Palette.Text else Palette.Night
    drawRoundRect(Palette.Lavender.copy(alpha = 0.7f), Offset(w * 0.3f, h * 0.47f), Size(w * 0.4f, h * 0.1f), CornerRadius(w * 0.05f))
    drawRoundRect(Palette.Mint, topAt, top, r)
    drawRoundRect(Palette.Sky, bottomAt, bottom, r)
    val inset = w * 0.07f
    drawRoundRect(screen, topAt + Offset(inset, inset), Size(top.width - 2 * inset, top.height - 2 * inset), CornerRadius(w * 0.08f))
    drawRoundRect(screen2, bottomAt + Offset(inset, inset * 0.8f), Size(bottom.width - 2 * inset, bottom.height - 1.6f * inset), CornerRadius(w * 0.07f))

    drawPipFace(face, topAt, top, inset, ink, screen)
    val padC = Offset(bottomAt.x + bottom.width * 0.27f, bottomAt.y + bottom.height * 0.52f)
    val arm = w * 0.045f
    drawRoundRect(Palette.Lavender, padC - Offset(arm * 1.5f, arm / 2), Size(arm * 3, arm), CornerRadius(arm / 3))
    drawRoundRect(Palette.Lavender, padC - Offset(arm / 2, arm * 1.5f), Size(arm, arm * 3), CornerRadius(arm / 3))
    drawCircle(Palette.Peach, w * 0.035f, Offset(bottomAt.x + bottom.width * 0.72f, padC.y - arm * 0.6f))
    drawCircle(Palette.Butter, w * 0.035f, Offset(bottomAt.x + bottom.width * 0.82f, padC.y + arm * 0.6f))
}

/**
 * Pip's face for [face] on its top screen ([topAt], [top], the screen's [inset]): the Monitor's Pip and the companion's
 * (CompanionScreen.kt) draw the same faces. [blink] (0..1) closes open eyes for a blink.
 */
internal fun DrawScope.drawPipFace(face: PipFace, topAt: Offset, top: Size, inset: Float, ink: androidx.compose.ui.graphics.Color, screen: androidx.compose.ui.graphics.Color, blink: Float = 0f) {
    val w = size.width
    val stroke = w * 0.032f
    val eyeY = topAt.y + top.height * 0.48f
    val eyeDx = top.width * 0.2f
    val cx = w / 2
    val eyeR = w * 0.068f
    val open = 1f - blink.coerceIn(0f, 1f) * 0.9f
    for (side in listOf(-1, 1)) {
        val c = Offset(cx + side * eyeDx, eyeY)
        when (face) {
            PipFace.Sleepy -> drawLine(ink, c - Offset(eyeR, 0f), c + Offset(eyeR, 0f), strokeWidth = stroke, cap = StrokeCap.Round)
            PipFace.Shaky -> {
                // Eyes squeezed shut, > <: bracing through the hitches.
                val tip = c + Offset(-side * eyeR * 0.6f, 0f)
                drawLine(ink, c + Offset(side * eyeR * 0.8f, -eyeR * 0.75f), tip, strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(ink, tip, c + Offset(side * eyeR * 0.8f, eyeR * 0.75f), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            PipFace.Focused -> {
                // Narrowed eyes under brows drawn down towards the middle: concentrating.
                drawOval(ink, c - Offset(eyeR, eyeR * 0.55f), Size(eyeR * 2, eyeR * 1.1f))
                drawCircle(screen, eyeR * 0.45f, c + Offset(0f, eyeR * 0.1f))
                val by = eyeY - eyeR * 1.35f
                drawLine(ink, Offset(c.x - side * eyeR * 0.9f, by + eyeR * 0.35f), Offset(c.x + side * eyeR * 1.1f, by - eyeR * 0.15f), strokeWidth = stroke * 0.9f, cap = StrokeCap.Round)
            }
            else -> if (open < 0.5f) {
                // Mid-blink: a closed lid.
                drawLine(ink, c - Offset(eyeR, 0f), c + Offset(eyeR, 0f), strokeWidth = stroke, cap = StrokeCap.Round)
            } else {
                drawOval(ink, c - Offset(eyeR, eyeR * open), Size(eyeR * 2, eyeR * 2 * open))
                drawCircle(screen, eyeR * 0.58f * open, c)
                drawCircle(ink, eyeR * 0.2f * open, c + Offset(eyeR * 0.22f, -eyeR * 0.24f * open))
            }
        }
    }
    // Cheeks: flushed when warm.
    val cheek = if (face == PipFace.Warm) Palette.Peach else Palette.Peach.copy(alpha = 0.75f)
    for (side in listOf(-1, 1)) drawCircle(cheek, w * (if (face == PipFace.Warm) 0.05f else 0.04f), Offset(cx + side * eyeDx * 1.55f, eyeY + w * 0.06f))
    val mouthTop = eyeY + w * 0.01f
    when (face) {
        PipFace.Happy -> drawArc(ink, 20f, 140f, false, Offset(cx - w * 0.07f, mouthTop), Size(w * 0.14f, w * 0.1f), style = Stroke(stroke, cap = StrokeCap.Round))
        PipFace.Focused -> drawLine(ink, Offset(cx - w * 0.045f, mouthTop + w * 0.075f), Offset(cx + w * 0.045f, mouthTop + w * 0.075f), strokeWidth = stroke, cap = StrokeCap.Round)
        PipFace.Warm -> {
            // A small open mouth, and a drop of sweat at the top screen's corner.
            drawOval(ink, Offset(cx - w * 0.035f, mouthTop + w * 0.04f), Size(w * 0.07f, w * 0.06f))
            val d = Offset(topAt.x + top.width - inset * 1.6f, topAt.y + inset * 1.7f)
            val drop = Path().apply {
                moveTo(d.x, d.y - w * 0.06f)
                cubicTo(d.x + w * 0.05f, d.y + w * 0.005f, d.x + w * 0.035f, d.y + w * 0.045f, d.x, d.y + w * 0.045f)
                cubicTo(d.x - w * 0.035f, d.y + w * 0.045f, d.x - w * 0.05f, d.y + w * 0.005f, d.x, d.y - w * 0.06f)
                close()
            }
            drawPath(drop, Palette.Sky)
        }
        PipFace.Worried -> {
            for (side in listOf(-1, 1)) {
                val bx = cx + side * eyeDx
                val by = eyeY - eyeR * 1.6f
                drawLine(ink, Offset(bx + side * eyeR * 1.1f, by + eyeR * 0.35f), Offset(bx - side * eyeR * 0.9f, by - eyeR * 0.35f), strokeWidth = stroke * 0.9f, cap = StrokeCap.Round)
            }
            drawArc(ink, 205f, 130f, false, Offset(cx - w * 0.055f, eyeY + w * 0.075f), Size(w * 0.11f, w * 0.07f), style = Stroke(stroke, cap = StrokeCap.Round))
        }
        PipFace.Shaky -> {
            // A wobbly mouth.
            val y = mouthTop + w * 0.075f
            val step = w * 0.03f
            val wob = Path().apply {
                moveTo(cx - step * 2, y)
                for (i in 0 until 4) lineTo(cx - step * 2 + step * (i + 1), y + if (i % 2 == 0) -w * 0.018f else w * 0.018f)
            }
            drawPath(wob, ink, style = Stroke(stroke * 0.9f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
        PipFace.Sleepy -> drawArc(ink, 20f, 140f, false, Offset(cx - w * 0.045f, mouthTop + w * 0.02f), Size(w * 0.09f, w * 0.06f), style = Stroke(stroke, cap = StrokeCap.Round))
    }
}
