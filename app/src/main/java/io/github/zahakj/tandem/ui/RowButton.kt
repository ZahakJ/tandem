package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Tandem's one button: a row as the first setup has it (AnswerRow.kt), here as a control that takes the focus by itself
 * like any FocusCard. Tabs, chips and tracks of options keep their own size and take its corners ([ButtonShape]).
 */

/** The corners of what is pressed. */
val ButtonShape = RoundedCornerShape(AnswerCorner)

/** The corners of what lies round a few of those, 3 dp from them: a track of tabs, a strip of button hints. */
val BarCorner: Dp = AnswerCorner + 3.dp
val BarShape = RoundedCornerShape(BarCorner)

/** How tall a button is. */
val ButtonHeight: Dp = 44.dp

/** Whether buttons take the whole width: under each other in [RowButtons]. */
private val LocalWide = staticCompositionLocalOf { false }

/** The inks of a button in [color]: the light on its leading edge and the glow round it. */
@Composable
internal fun answerInk(color: Color): AnswerInk = AnswerInk.theme.lit(Palette.highlightFor(color))

/** A row with content of its own that is highlighted and pressed as every button is. */
@Composable
fun RowCard(modifier: Modifier, color: Color = Palette.Mint, onFocus: () -> Unit = {}, onClick: () -> Unit, content: @Composable BoxScope.(focused: Boolean) -> Unit) {
    val held = remember { mutableStateOf(false) }
    val ink = answerInk(color)
    val down = animateFloatAsState(if (held.value) 1f else 0f, tween(if (Motion.still) 0 else if (held.value) 70 else 110), label = "row-down")
    val path = remember { Path() }
    FocusCard(modifier, glow = color, shape = ButtonShape, lifts = false, held = held, onFocus = onFocus, onClick = onClick) { focused ->
        // The highlight is there in the frame it arrives and gone in the one it leaves: fading, it would ride along with a list that scrolls.
        Spacer(Modifier.matchParentSize().drawBehind {
            drawRoundRect(ink.text.copy(alpha = 0.055f), cornerRadius = CornerRadius(AnswerCorner.toPx()))
            if (focused) answerLight(ink, size.width, size.height, 1f, down.value, path)
        })
        content(focused)
    }
}

/** The button: [answer] as a row. [wide]: the whole width it is given, else as wide as its words. */
@Composable
fun RowButton(answer: Answer, modifier: Modifier = Modifier, color: Color = Palette.Mint, wide: Boolean = LocalWide.current, high: Dp = ButtonHeight, narrow: Boolean = false, onFocus: () -> Unit = {}, onClick: () -> Unit) {
    RowCard(modifier.then(if (wide) Modifier.fillMaxWidth() else Modifier), color, onFocus, onClick) {
        AnswerRows(listOf(answer), -1, if (wide) Modifier else Modifier.width(IntrinsicSize.Max), high = high, narrow = narrow, ink = answerInk(color), still = true, touch = false, key = false, base = false)
    }
}

/** The button where a finger is all there is (a game's companion, a panel over it): [on] while it is the one chosen. */
@Composable
fun TapButton(text: String, modifier: Modifier = Modifier, on: Boolean = false, onTap: () -> Unit) {
    Box(
        modifier.heightIn(min = 40.dp).clip(ButtonShape).background(if (on) Palette.Mint.copy(alpha = 0.32f) else Palette.Text.copy(alpha = 0.1f)).clickable(onClick = onTap).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = Palette.Text, maxLines = 1) }
}

/** The answers to a question, under each other. */
@Composable
fun RowButtons(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalWide provides true) { Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AnswerGap)) { content() } }
}

/** The answers beside each other, sharing the width: where what is asked about needs the height. */
@Composable
fun SideButtons(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    CompositionLocalProvider(LocalWide provides true) { Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AnswerGap)) { content() } }
}
