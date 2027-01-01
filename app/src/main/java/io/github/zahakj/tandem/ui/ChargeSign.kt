package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

/*
 * The charging sign beside a battery's number: Tandem's own bolt in the words' color. The character for it is drawn by
 * Android as a yellow emoji, whatever color is asked for.
 */

/** The bolt, as large as [style]'s letters. */
@Composable
internal fun ChargeBolt(style: TextStyle, color: Color, modifier: Modifier = Modifier) =
    GlyphIcon(Glyph.Bolt, color, modifier.size(with(LocalDensity.current) { (style.fontSize * 1.1f).toDp() }))

/** "82%" on a small tag ([Pill]), the bolt before it while charging; nothing while the level is unknown. */
@Composable
internal fun BatteryPill(level: Int, charging: Boolean) {
    if (level !in 0..100) return
    val color = if (level <= 20 && !charging) Palette.Peach else Palette.Mint
    val style = MaterialTheme.typography.labelMedium
    Row(Modifier.clip(MarkShape).background(color.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        if (charging) { ChargeBolt(style, color); Spacer(Modifier.width(3.dp)) }
        FitText(batteryText(level), style, color = color)
    }
}

/** A widget kind's sign: the battery's is the drawn bolt, the others are characters. */
@Composable
internal fun KindSign(icon: String, style: TextStyle, color: Color) =
    if (icon == BATTERY_SIGN) ChargeBolt(style, color) else Text(icon, style = style, color = color, maxLines = 1)

/** Stands for the bolt where a widget kind's sign is kept as a character; never shown as one. */
internal const val BATTERY_SIGN = "⚡"

/** [word] with the bolt before it, in one piece, for a line that [SignText] draws. */
internal fun withBolt(word: String): String = "$BATTERY_SIGN\u00A0$word"

/** A line of facts, Tandem's own bolt in the words' color wherever [withBolt] put one. */
@Composable
internal fun SignText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, maxLines: Int = 1) {
    if (BATTERY_SIGN !in text) return Text(text, modifier, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    Text(
        signed(text), modifier, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        inlineContent = mapOf(BATTERY_SIGN to InlineTextContent(BoltRoom) { GlyphIcon(Glyph.Bolt, color, Modifier.fillMaxSize()) }),
    )
}

private val BoltRoom = Placeholder(1.05.em, 1.05.em, PlaceholderVerticalAlign.TextCenter)

private fun signed(text: String): AnnotatedString = buildAnnotatedString {
    text.split(BATTERY_SIGN).forEachIndexed { i, part ->
        if (i > 0) appendInlineContent(BATTERY_SIGN, "\u200B") // read out as nothing
        append(part)
    }
}

/** Whether [text] as [SignText] draws it stays on one line of [width]. */
internal fun TextMeasurer.signFits(text: String, style: TextStyle, width: Int): Boolean {
    val at = text.indices.filter { text.startsWith(BATTERY_SIGN, it) }
    return !measure(
        AnnotatedString(text), style, maxLines = 1, constraints = Constraints(maxWidth = width),
        placeholders = at.map { AnnotatedString.Range(BoltRoom, it, it + BATTERY_SIGN.length) },
    ).hasVisualOverflow
}
