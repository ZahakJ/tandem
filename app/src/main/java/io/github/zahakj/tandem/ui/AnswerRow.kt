package io.github.zahakj.tandem.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** The room between two answers under each other. */
val AnswerGap: Dp = 5.dp

/** Their corners. */
val AnswerCorner: Dp = 7.dp

/** The colours answers are drawn in: the theme's own, or a page's with a look of its own (the first setup). */
class AnswerInk(val text: Color, val muted: Color, val high: Color, val mint: Color, val lead: Color) {
    /** The same with its light in [color]. */
    fun lit(color: Color) = AnswerInk(text, muted, high, color, lerp(color, lead, 0.6f))

    companion object {
        val theme: AnswerInk get() = AnswerInk(Palette.Text, Palette.Muted, lerp(Palette.Card, Palette.Text, 0.13f), Palette.Mint, Palette.Lavender)
    }
}

/**
 * One answer: [label], [value] at the end where there is one ([quiet] greys it), [note] past it (a size) and [detail]
 * under them while it is highlighted. [ticked] puts a tick, or its empty place, before the label; [icon] a picture; [end]
 * something of its own at the end (a track of options, a ring that fills).
 * With [arrows] left and right change the value where it stands. [open]: the [detail] shows without the highlight too.
 */
class Answer(
    val label: String, val value: String? = null, val note: String? = null, val detail: String? = null, val ticked: Boolean? = null,
    val arrows: Boolean = false, val quiet: Boolean = false, val icon: (@Composable (Dp) -> Unit)? = null,
    val end: (@Composable () -> Unit)? = null, val open: Boolean = false,
)

/**
 * Answers as rows the whole width of their place, as in a console's own settings. [at] is the highlighted one (-1:
 * none): one shape with a light on its leading edge slides from row to row, and the button that takes it follows.
 * [pressed] shows a button held on it; a finger shows the same by itself. The highlight is the caller's: nothing here
 * asks for the focus. [narrow] puts the value under the label. [still]: nothing moves. Without [touch] the rows take no
 * taps, and without [key] no button shows on the highlighted one, and without
 * [base] they stand on nothing of their own: for a row inside a control that has all that (RowButton.kt).
 */
@Composable
fun AnswerRows(
    answers: List<Answer>, at: Int, modifier: Modifier = Modifier, pressed: Boolean = false, scale: Float = 1f, high: Dp = 49.dp, narrow: Boolean = false,
    ink: AnswerInk = AnswerInk.theme, still: Boolean = false, touch: Boolean = true, key: Boolean = true, base: Boolean = true, onPick: (Int) -> Unit = {},
) {
    // Where each row stands, as it was placed: top and height.
    val places = remember { mutableStateMapOf<Int, Offset>() }
    val top = remember { Animatable(0f) }
    val tall = remember { Animatable(0f) }
    var touched by remember { mutableIntStateOf(-1) }
    val now by rememberUpdatedState(at)
    LaunchedEffect(still) {
        var placed = false
        snapshotFlow { places[now] }.collect { p ->
            if (p == null) return@collect
            if (!placed || still) { top.snapTo(p.x); tall.snapTo(p.y) } else { launch { top.animateTo(p.x, Slide) }; launch { tall.animateTo(p.y, Slide) } }
            placed = true
        }
    }
    val lit = animateFloatAsState(if (at >= 0) 1f else 0f, tween(if (still) 0 else 110), label = "answer-lit")
    val held = pressed && at >= 0 || touched >= 0 && touched == at
    val down = animateFloatAsState(if (held) 1f else 0f, tween(if (still) 0 else if (held) 70 else 110), label = "answer-down")
    val shape = remember { Path() }
    Column(
        modifier.drawBehind {
            val f = lit.value
            val w = size.width
            val h = tall.value
            if (f < 0.01f || h <= 0f) return@drawBehind
            translate(0f, top.value) { answerLight(ink, w, h, f, down.value, shape, scale) }
        },
        verticalArrangement = Arrangement.spacedBy(AnswerGap * scale),
    ) {
        answers.forEachIndexed { i, a ->
            OneAnswer(
                a, i == at, scale, high, narrow, ink, still, touch, key, base,
                Modifier.onPlaced { c -> val p = Offset(c.positionInParent().y, c.size.height.toFloat()); if (places[i] != p) places[i] = p }
                    .graphicsLayer { if (i == now) { val s = 1f - 0.015f * down.value; scaleX = s; scaleY = s } },
                { touched = if (it) i else -1 },
            ) { onPick(i) }
        }
    }
}

/** The highlight of a row [w] by [h] px, [f] of it there and [p] of it pressed; [shape] is a path to use again. */
fun DrawScope.answerLight(ink: AnswerInk, w: Float, h: Float, f: Float, p: Float, shape: Path, scale: Float = 1f) {
    val r = CornerRadius(AnswerCorner.toPx() * scale)
    withTransform({ val s = 1f - 0.015f * p; scale(s, s, Offset(w / 2, h / 2)) }) {
        // A quiet glow round it, a few soft edges rather than a blur.
        for (i in 1..4) {
            val o = i * 1.6f.dp.toPx() * scale
            drawRoundRect(ink.mint.copy(alpha = 0.05f * f), Offset(-o, -o), Size(w + 2 * o, h + 2 * o), CornerRadius(r.x + o))
        }
        drawRoundRect(ink.high.copy(alpha = f), size = Size(w, h), cornerRadius = r)
        if (p > 0.01f) drawRoundRect(ink.mint.copy(alpha = 0.36f * p * f), size = Size(w, h), cornerRadius = r)
        val line = 1.dp.toPx()
        drawRoundRect(ink.text.copy(alpha = 0.3f * f * (1f - p)), Offset(line / 2, line / 2), Size(w - line, h - line), r, Stroke(line))
        shape.rewind()
        shape.addRoundRect(RoundRect(0f, 0f, w, h, r))
        val bar = 4.5f.dp.toPx() * scale
        clipPath(shape) { drawRect(Brush.verticalGradient(listOf(ink.mint, ink.lead), 0f, h), Offset(if (layoutDirection == LayoutDirection.Rtl) w - bar else 0f, 0f), Size(bar, h), alpha = f) }
    }
}

private val Slide = spring<Float>(dampingRatio = 0.8f, stiffness = 1400f)

@Composable
private fun OneAnswer(
    a: Answer, focused: Boolean, scale: Float, high: Dp, narrow: Boolean, ink: AnswerInk, still: Boolean, touch: Boolean, key: Boolean, base: Boolean,
    modifier: Modifier, onTouch: (Boolean) -> Unit, onClick: () -> Unit,
) {
    val tap by rememberUpdatedState(onClick)
    val held by rememberUpdatedState(onTouch)
    val lit = animateFloatAsState(if (focused) 1f else 0f, tween(if (still) 0 else 80, if (focused && !still) 60 else 0), label = "answer-key")
    val shown = { lit.value }
    val style = MaterialTheme.typography.titleMedium.let { it.copy(fontSize = it.fontSize * 1.05f * scale, lineHeight = it.lineHeight * 1.05f * scale) }
    val small = style.copy(fontSize = style.fontSize * 0.82f, lineHeight = style.lineHeight * 0.86f)
    Column(
        modifier.fillMaxWidth()
            .drawBehind { if (base) drawRoundRect(ink.text.copy(alpha = 0.055f), cornerRadius = CornerRadius(AnswerCorner.toPx() * scale)) }
            .then(
                if (!touch) Modifier else Modifier.semantics(mergeDescendants = true) { role = Role.Button; selected = a.ticked ?: focused; onClick { tap(); true } }
                    .pointerInput(Unit) { detectTapGestures(onPress = { held(true); tryAwaitRelease(); held(false) }, onTap = { tap() }) },
            )
            .then(if (still || a.detail == null) Modifier else Modifier.animateContentSize(tween(140)))
            .padding(start = 17.dp * scale, end = 13.dp * scale),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = high * scale).padding(vertical = 3.dp * scale), verticalAlignment = Alignment.CenterVertically) {
            if (a.icon != null) { a.icon.invoke(high * 0.68f * scale); Spacer(Modifier.width(9.dp * scale)) }
            if (a.ticked != null) {
                Box(
                    Modifier.size(20.dp * scale).drawBehind {
                        val r = CornerRadius(6.dp.toPx() * scale)
                        if (a.ticked) drawRoundRect(ink.mint, cornerRadius = r) else drawRoundRect(ink.text.copy(alpha = 0.4f), cornerRadius = r, style = Stroke(1.6f.dp.toPx() * scale))
                    },
                    contentAlignment = Alignment.Center,
                ) { if (a.ticked) TickMark(badgeInk(ink.mint, Themes.live), Modifier.size(12.dp * scale)) }
                Spacer(Modifier.width(13.dp * scale))
            }
            if (narrow && a.value != null) Column(Modifier.weight(1f)) {
                // A line each, in every language and size: a little smaller before a name breaks or ends in "…".
                val line = with(androidx.compose.ui.platform.LocalDensity.current) { style.lineHeight.toDp() }
                FitText(a.label, style, Modifier.defaultMinSize(minHeight = line), color = ink.text, minScale = 0.7f)
                // The arrows stand round what they change; what it takes is never cut.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (a.arrows) { Turn(false, shown, ink.muted, scale); Spacer(Modifier.width(4.dp * scale)) }
                    FitText(a.value, small, Modifier.weight(1f, fill = false).defaultMinSize(minHeight = line * 0.86f), color = ink.muted, minScale = 0.7f)
                    if (a.arrows) { Spacer(Modifier.width(4.dp * scale)); Turn(true, shown, ink.muted, scale) }
                    if (a.note != null) Text(" · " + a.note, style = small, color = ink.muted, maxLines = 1, softWrap = false)
                }
            } else {
                // With a value beside it the label has its room first.
                // "›" takes no room from the name, which may then have two lines.
                val opens = a.value == "›" && !a.arrows
                Text(a.label, if (a.value == null || opens) Modifier.weight(1f) else Modifier, style = style, color = ink.text, maxLines = if (a.value == null || opens) 2 else 1, overflow = TextOverflow.Ellipsis)
                if (opens) Text(if (isRtl) "‹" else "›", Modifier.padding(start = 8.dp * scale, end = 4.dp * scale), style = style, color = ink.muted, maxLines = 1)
                else if (a.value != null) Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(8.dp * scale))
                    if (a.arrows) Turn(false, shown, ink.muted, scale)
                    Text(a.value, Modifier.weight(1f, fill = false).padding(horizontal = 4.dp * scale), style = style.copy(fontSize = style.fontSize * 0.92f, textAlign = TextAlign.End), color = if (a.quiet) ink.muted else ink.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (a.arrows) Turn(true, shown, ink.muted, scale)
                }
                if (a.note != null) Text(a.note, Modifier.defaultMinSize(minWidth = 54.dp * scale).padding(start = 6.dp * scale), style = small.copy(textAlign = TextAlign.End), color = ink.muted, maxLines = 1)
            }
            if (a.end != null) { Spacer(Modifier.width(8.dp * scale)); a.end.invoke() }
            if (key) Spacer(Modifier.width(9.dp * scale))
            // Its place is kept, so nothing in the row moves with the highlight.
            if (key) Box(Modifier.size(22.dp * scale).graphicsLayer { alpha = lit.value }, contentAlignment = Alignment.Center) {
                val b = Prompts.of("A")
                val badge = b.color ?: ink.mint
                Box(Modifier.fillMaxSize().drawBehind { drawCircle(badge) })
                Text(b.glyph, color = b.onColor ?: badgeInk(badge, Themes.live), style = MaterialTheme.typography.labelMedium.let { it.copy(fontSize = it.fontSize * 1.05f * scale, textAlign = TextAlign.Center) }, maxLines = 1, softWrap = false)
            }
        }
        if (a.detail != null && (focused || a.open)) Text(a.detail, Modifier.padding(bottom = 7.dp * scale), style = small, color = ink.muted, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

/** One of the two arrows beside a value that left and right change: seen on every such row, clearest on the highlighted one. */
@Composable
private fun Turn(next: Boolean, shown: () -> Float, color: Color, scale: Float) =
    GlyphIcon(Glyph.Chevron, color, Modifier.size(13.dp * scale).graphicsLayer { alpha = 0.85f + 0.15f * shown(); if (!next) rotationZ = 180f })
