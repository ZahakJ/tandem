package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.data.CoverStyle
import io.github.zahakj.tandem.data.ScrapeConfig
import io.github.zahakj.tandem.data.ScrapeSource

/*
 * Cover style: Any, or one of the styles SteamGridDB sorts its covers by, each as a card with the same three made-up
 * games in that style. Any shows them as they come: each in another one.
 */

internal fun coverStyleKey(style: CoverStyle): String = "style:${style.name}"

/** True when the source that knows styles is there to be asked. */
internal fun stylesReady(): Boolean = ScrapeSource.SteamGridDb in ScrapeConfig.settings.active

/** The cards. [focus] makes a card's modifier from its key. Without SteamGridDB they are dim and open its card. */
@Composable
internal fun CoverStyleCards(focus: @Composable (String) -> Modifier) {
    val ready = stylesReady()
    val chosen = if (ready) ScrapeConfig.settings.coverStyle else CoverStyle.Any
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CoverStyle.entries.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { style ->
                    StyleCard(style, style == chosen, ready, Modifier.weight(1f).then(focus(coverStyleKey(style)))) {
                        when {
                            !ready -> ArtSetup.open(ScrapeSource.SteamGridDb)
                            style != chosen -> { ScrapeConfig.update { it.copy(coverStyle = style) }; Sounds.confirm() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleCard(style: CoverStyle, on: Boolean, ready: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = Palette.Mint
    val measurer = rememberTextMeasurer()
    FocusCard(modifier.height(98.dp + 20.dp * textRoom), glow = color, shape = RoundedCornerShape(16.dp), lifts = false, onClick = onClick) {
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(color.copy(alpha = if (on) 0.24f else 0.06f), color.copy(alpha = if (on) 0.06f else 0.02f))))
                .padding(8.dp)
                // Dimmed inside the card: a layer round it would cut the highlight off.
                .graphicsLayer { alpha = if (ready) 1f else 0.55f },
        ) {
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(11.dp)).background(Palette.NightDeep.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                    val gap = 5.dp.toPx()
                    // Three games, or two bigger ones on a narrow card.
                    val n = if ((size.width - gap * 2) / 3f < size.height * 0.72f * 0.7f) 2 else 3
                    val w = minOf((size.width - gap * (n - 1)) / n, size.height * 0.72f)
                    val h = w / 0.72f
                    val left = (size.width - w * n - gap * (n - 1)) / 2f
                    for (i in 0 until n) styled(MIXED[i].takeIf { style == CoverStyle.Any } ?: style, i, Offset(left + (w + gap) * i, (size.height - h) / 2f), Size(w, h), measurer)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.height(20.dp * textRoom), verticalAlignment = Alignment.CenterVertically) {
                ShrinkToFit(Modifier.weight(1f), alignment = Alignment.CenterStart) { Text(style.label, style = MaterialTheme.typography.titleSmall, maxLines = 1) }
                if (on) Spacer(Modifier.width(5.dp))
                if (on) TickBadge(true, color, size = 18.dp)
            }
        }
    }
}

private val MIXED = listOf(CoverStyle.Alternate, CoverStyle.Material, CoverStyle.NoLogo)

/** A made-up game: its sky, its hill, its light, and the two words of its logo with their colour. */
private class Made(val top: Color, val bottom: Color, val hill: Color, val light: Color, val words: String, val logo: Color)

private val Games = listOf(
    Made(Color(0xFFFFB38A), Color(0xFFE0567A), Color(0xFF7A2350), Color(0xFFFFF3C9), "MOON\nHOP", Color(0xFFFFE066)),
    Made(Color(0xFF8FD8FF), Color(0xFF4C6FE0), Color(0xFF1F7A5C), Color(0xFFFFFFFF), "KITE\nBAY", Color(0xFFFF8A5C)),
    Made(Color(0xFFC9B0FF), Color(0xFF6A4BC4), Color(0xFF2B1C66), Color(0xFFFFD9F2), "STAR\nFERN", Color(0xFF8CF5C6)),
)

/** Made-up game [i]'s cover in [style]. */
private fun DrawScope.styled(style: CoverStyle, i: Int, at: Offset, s: Size, measurer: TextMeasurer) {
    val g = Games[i]
    val sun = Offset(at.x + s.width * (0.3f + 0.2f * i), at.y + s.height * 0.3f)
    clipPath(Path().apply { addRoundRect(RoundRect(Rect(at, s), CornerRadius(3.dp.toPx()))) }) {
        when (style) {
            // One flat colour and the game's sign in white, its long shadow behind it.
            CoverStyle.Material -> {
                drawRect(g.bottom, at, s)
                val c = Offset(at.x + s.width / 2f, at.y + s.height * 0.46f)
                val r = s.width * 0.25f
                val d = r * 0.707f
                val far = s.height
                drawPath(Path().apply {
                    moveTo(c.x + d, c.y - d); lineTo(c.x + d + far, c.y - d + far); lineTo(c.x - d + far, c.y + d + far); lineTo(c.x - d, c.y + d); close()
                }, lerp(g.bottom, Color.Black, 0.22f))
                drawCircle(Color.White, r, c)
                drawCircle(g.bottom, r * 0.72f, Offset(c.x + r * (0.42f - 0.42f * i), c.y - r * (0.12f + 0.2f * i)))
            }
            // The same picture, out of focus: only its colours are left.
            CoverStyle.Blurred -> {
                drawRect(Brush.verticalGradient(0f to g.top, 0.6f to g.bottom, 1f to g.hill, startY = at.y, endY = at.y + s.height), at, s)
                drawRect(Brush.radialGradient(listOf(g.light.copy(alpha = 0.85f), g.light.copy(alpha = 0f)), sun, s.width * 0.55f), at, s)
            }
            else -> {
                drawRect(Brush.verticalGradient(listOf(g.top, g.bottom), at.y, at.y + s.height), at, s)
                // Under a white logo the sky is darker and its light higher, so the words stand out.
                if (style == CoverStyle.WhiteLogo) drawRect(lerp(g.hill, Color.Black, 0.3f).copy(alpha = 0.35f), at, s)
                drawCircle(g.light, s.width * 0.17f, if (style == CoverStyle.WhiteLogo) sun.copy(y = at.y + s.height * 0.16f) else sun)
                drawOval(lerp(g.hill, g.bottom, 0.45f), Offset(at.x + s.width * 0.15f, at.y + s.height * 0.6f), Size(s.width * 1.3f, s.height * 0.9f))
                drawOval(g.hill, Offset(at.x - s.width * 0.45f, at.y + s.height * 0.72f), Size(s.width * 1.5f, s.height * 0.9f))
            }
        }
        if (style != CoverStyle.Material && style != CoverStyle.NoLogo) logo(g, style == CoverStyle.WhiteLogo, at, s, measurer)
    }
}

private fun DrawScope.logo(g: Made, white: Boolean, at: Offset, s: Size, measurer: TextMeasurer) {
    // As wide as the cover has room for, whatever the screen's text size.
    val px = s.width * 0.33f
    val style = TextStyle(fontSize = (px / (density * fontScale)).sp, lineHeight = (px * 0.95f / (density * fontScale)).sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
    val text = measurer.measure(g.words, style)
    val where = Offset(at.x + (s.width - text.size.width) / 2f, at.y + (s.height - text.size.height) * 0.52f)
    if (!white) drawText(text, lerp(g.hill, Color.Black, 0.35f), where, drawStyle = Stroke(px * 0.3f, join = StrokeJoin.Round))
    drawText(text, if (white) Color.White else g.logo, where, drawStyle = Fill)
}
