package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.CoverShape
import io.github.zahakj.tandem.data.ScrapeConfig
import io.github.zahakj.tandem.data.SystemPrefs

/*
 * Cover shape: As the box, Square or Tall, each as a card with the same three games drawn in that shape. On the scrape
 * screen it is the choice for every system, or for the one system the screen is on; a system's own page has it too.
 */

/** The cards for every system (no [platformId]) or for one, which can also go like the rest. [focus] makes a card's modifier from its key. */
@Composable
internal fun CoverShapeCards(platformId: String?, focus: @Composable (String) -> Modifier) {
    val everywhere = ScrapeConfig.settings.coverShape
    val chosen: CoverShape? = if (platformId == null) everywhere else CoverShape.of(SystemPrefs.config(platformId).coverShape)
    fun pick(shape: CoverShape?) {
        if (shape == chosen) return
        if (platformId != null) SystemPrefs.updateSystem(platformId) { it.copy(coverShape = shape?.name) }
        else if (shape != null) ScrapeConfig.update { it.copy(coverShape = shape) }
        Sounds.confirm()
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val choices = coverShapeChoices(platformId)
        // Four side by side where their names have room, else two and two.
        val across = if (maxWidth / choices.size >= 100.dp) choices.size else 2
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            choices.chunked(across).forEach { row ->
                Row(Modifier.fillMaxWidth().shownWhole(row.size), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { shape ->
                        ShapeCard(shape?.label ?: Tx.s(R.string.scrape_shape_rest), shape ?: everywhere, shape == chosen, Modifier.weight(1f).then(focus(coverShapeKey(shape)))) { pick(shape) }
                    }
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** What there is to pick: null is a system that goes like the rest. */
internal fun coverShapeChoices(platformId: String?): List<CoverShape?> = (if (platformId == null) emptyList() else listOf(null)) + CoverShape.entries

internal fun coverShapeKey(shape: CoverShape?): String = "shape:${shape?.name ?: "rest"}"

@Composable
private fun ShapeCard(label: String, shape: CoverShape, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = Palette.Mint
    FocusCard(modifier.height(98.dp + 20.dp * textRoom), glow = color, shape = RoundedCornerShape(16.dp), lifts = false, onClick = onClick) {
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(color.copy(alpha = if (on) 0.24f else 0.06f), color.copy(alpha = if (on) 0.06f else 0.02f))))
                .padding(8.dp),
        ) {
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(11.dp)).background(Palette.NightDeep.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp)) { covers(shape) }
                // On the picture, so the name has the card's whole width.
                if (on) TickBadge(true, color, Modifier.align(Alignment.TopEnd).padding(4.dp), size = 18.dp)
            }
            Spacer(Modifier.height(6.dp))
            ShrinkToFit(Modifier.fillMaxWidth().height(20.dp * textRoom), alignment = Alignment.CenterStart) { Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1) }
        }
    }
}

private val Proportions = mapOf(
    // A keep case, a cartridge's wide box and a disc's square one.
    CoverShape.Box to listOf(0.7f, 1.38f, 1f),
    CoverShape.Square to listOf(1f, 1f, 1f),
    CoverShape.Tall to listOf(0.67f, 0.67f, 0.67f),
)

/** The same three covers standing side by side, each [shape]d. */
private fun DrawScope.covers(shape: CoverShape) {
    val ratios = Proportions.getValue(shape)
    val gap = 5.dp.toPx()
    // The same area for each cover, as big as fits: a wide box isn't a giant beside a tall one.
    fun widths(area: Float) = ratios.map { kotlin.math.sqrt(area * it) }
    var side = size.height
    while (side > 1f && (widths(side * side).sum() + gap * 2 > size.width || widths(side * side).zip(ratios).any { (w, r) -> w / r > size.height })) side -= 0.5f
    val w = widths(side * side)
    var x = (size.width - w.sum() - gap * 2) / 2f
    val floor = (size.height + w.zip(ratios).maxOf { (a, r) -> a / r }) / 2f
    ratios.forEachIndexed { i, r ->
        val h = w[i] / r
        cover(i, Offset(x, floor - h), Size(w[i], h))
        x += w[i] + gap
    }
}

private val Skies = listOf(
    Color(0xFFFFB38A) to Color(0xFFE0567A),
    Color(0xFF8FD8FF) to Color(0xFF4C6FE0),
    Color(0xFFC9B0FF) to Color(0xFF6A4BC4),
)
private val Hills = listOf(Color(0xFF7A2350), Color(0xFF1F7A5C), Color(0xFF2B1C66))

/** One made-up game's cover: a sun over a hill. */
private fun DrawScope.cover(i: Int, at: Offset, s: Size) {
    val (top, bottom) = Skies[i]
    val box = Path().apply { addRoundRect(RoundRect(Rect(at, s), CornerRadius(3.dp.toPx()))) }
    clipPath(box) {
        drawRect(Brush.verticalGradient(listOf(top, bottom), at.y, at.y + s.height), at, s)
        val unit = minOf(s.width, s.height)
        drawCircle(Color(0xFFFFF3C9), unit * 0.17f, Offset(at.x + s.width * (0.3f + 0.2f * i), at.y + s.height * 0.34f))
        drawOval(Hills[i], Offset(at.x - s.width * 0.25f, at.y + s.height * 0.68f), Size(s.width * 1.5f, s.height * 0.9f))
    }
}
