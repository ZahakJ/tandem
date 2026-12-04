package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate

/**
 * A stand-in for a theme pack's bright, busy wallpaper (the kind that made help text vanish): broad diagonal stripes
 * of white, yellow, cyan, pink and a mid grey, with small dark flecks. For the readability screenshots.
 */
@Composable
fun BusyWall(modifier: Modifier = Modifier.fillMaxSize()) {
    val colors = listOf(Color.White, Color(0xFFFFE14D), Color(0xFF7FE3FF), Color(0xFFFF8FB3), Color(0xFF9A9A9A), Color(0xFFFFFFFF), Color(0xFFB8FF8F))
    Canvas(modifier) {
        val band = size.minDimension / 9f
        rotate(-28f, Offset(size.width / 2, size.height / 2)) {
            var i = 0
            var x = -size.maxDimension
            while (x < size.maxDimension * 2) {
                drawRect(colors[i % colors.size], Offset(x, -size.maxDimension), androidx.compose.ui.geometry.Size(band, size.maxDimension * 3))
                x += band; i++
            }
        }
        var s = 7
        repeat(140) {
            s = (s * 1103515245 + 12345) and 0x7fffffff
            val cx = (s % 1000) / 1000f * size.width
            s = (s * 1103515245 + 12345) and 0x7fffffff
            val cy = (s % 1000) / 1000f * size.height
            val p = Path().apply { moveTo(cx, cy); lineTo(cx + 18f, cy + 6f); lineTo(cx + 4f, cy + 20f); close() }
            drawPath(p, Color(0xFF1C1A2A).copy(alpha = 0.55f))
        }
    }
}
