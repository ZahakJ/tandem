package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.remote.Archiving
import io.github.zahakj.tandem.remote.Job
import io.github.zahakj.tandem.remote.PcCovers
import io.github.zahakj.tandem.remote.PcGames
import io.github.zahakj.tandem.remote.PcStore
import io.github.zahakj.tandem.remote.Reach
import io.github.zahakj.tandem.remote.Stage
import kotlinx.coroutines.delay

/**
 * The quiet mark of a game that is on the PC and not here: a small cloud in the tile's lower corner, a ring that fills
 * while it comes, and the picture dimmed under a struck cloud while the PC can't be reached. Drawn over a tile's own
 * art, wherever a game's tile is drawn; a game on this device has none, and costs nothing here.
 */
@Composable
fun BoxScope.PcGameMark(game: Game) {
    if (game.remote == null) {
        // Being compared with the PC's copy before it is archived: a ring that fills.
        val put = Archiving.jobOf(game) ?: return
        val accent = Palette.Butter
        Canvas(Modifier.fillMaxSize()) { drawArchiving(accent) { Archiving.progressOf(put) } }
        return
    }
    // Its cover, asked for only by tiles that rest on screen: one scrolled past is never looked for.
    LaunchedEffect(game, PcGames.games, PcStore.config.lookUp) { delay(RESTS_MS); PcCovers.want(game) }
    DisposableEffect(game) { onDispose { PcCovers.leave(game) } }
    val job = PcGames.jobOf(game)?.takeIf { it.stage != Stage.Done }
    val away = PcGames.reach == Reach.Away || PcGames.reach == Reach.Private || game.remote.away
    val accent = Palette.Accent
    // Only the Shop shows a game that is on both; the library shows the one here, without a mark.
    val here = job == null && PcGames.here(game) != null
    if (here) { Canvas(Modifier.fillMaxSize()) { drawHereMark() }; return }
    if (job == null && game.remote.archived != null) { Canvas(Modifier.fillMaxSize()) { drawArchived() }; return }
    Canvas(Modifier.fillMaxSize()) { drawPcMark(job, away, accent) { job?.let(PcGames::progressOf) ?: 0f } }
}

private const val RESTS_MS = 180L

/** [PcGameMark]'s drawing. [progress] is read while drawing, so a download moves only this layer. */
private fun DrawScope.drawPcMark(job: Job?, away: Boolean, accent: Color, progress: () -> Float) {
    if (away && job == null) drawRect(Color.Black.copy(alpha = 0.5f))
    atCorner { d ->
        drawCircle(Color.Black.copy(alpha = 0.62f), d / 2, Offset(d / 2, d / 2))
        if (job == null) {
            cloud(d, Color.White.copy(alpha = if (away) 0.7f else 0.95f), struck = away)
            return@atCorner
        }
        val w = d * 0.1f
        val box = Size(d - w * 1.6f, d - w * 1.6f)
        val at = Offset(w * 0.8f, w * 0.8f)
        drawArc(Color.White.copy(alpha = 0.25f), 0f, 360f, false, at, box, style = Stroke(w))
        val tint = if (job.stage == Stage.Failed) Color(0xFFFF8A80) else accent
        drawArc(tint, -90f, 360f * progress(), false, at, box, style = Stroke(w, cap = StrokeCap.Round))
        val c = d / 2
        when (job.stage) {
            Stage.Paused -> for (k in listOf(-1f, 1f)) drawRoundRect(Color.White, Offset(c + k * d * 0.1f - d * 0.04f, c - d * 0.14f), Size(d * 0.08f, d * 0.28f), CornerRadius(d * 0.03f))
            Stage.Failed -> { drawLine(Color.White, Offset(c, c - d * 0.17f), Offset(c, c + d * 0.04f), d * 0.08f, StrokeCap.Round); drawCircle(Color.White, d * 0.05f, Offset(c, c + d * 0.16f)) }
            Stage.Waiting -> for (k in -1..1) drawCircle(Color.White, d * 0.045f, Offset(c + k * d * 0.14f, c))
            else -> {
                drawLine(Color.White, Offset(c, c - d * 0.16f), Offset(c, c + d * 0.13f), d * 0.075f, StrokeCap.Round)
                drawLine(Color.White, Offset(c - d * 0.12f, c + d * 0.02f), Offset(c, c + d * 0.15f), d * 0.075f, StrokeCap.Round)
                drawLine(Color.White, Offset(c + d * 0.12f, c + d * 0.02f), Offset(c, c + d * 0.15f), d * 0.075f, StrokeCap.Round)
            }
        }
    }
}

/** Archived: its picture greyed, and a small box in the corner. */
private fun DrawScope.drawArchived() {
    drawRect(Color.Gray, blendMode = BlendMode.Saturation)
    drawRect(Color.Black.copy(alpha = 0.42f))
    atCorner { d ->
        drawCircle(Color.Black.copy(alpha = 0.62f), d / 2, Offset(d / 2, d / 2))
        box(d, Color.White.copy(alpha = 0.95f))
    }
}

private fun DrawScope.drawArchiving(accent: Color, progress: () -> Float) = atCorner { d ->
    drawCircle(Color.Black.copy(alpha = 0.62f), d / 2, Offset(d / 2, d / 2))
    val w = d * 0.1f
    val at = Offset(w * 0.8f, w * 0.8f)
    val size = Size(d - w * 1.6f, d - w * 1.6f)
    drawArc(Color.White.copy(alpha = 0.25f), 0f, 360f, false, at, size, style = Stroke(w))
    drawArc(accent, -90f, 360f * progress(), false, at, size, style = Stroke(w, cap = StrokeCap.Round))
    box(d, Color.White, 0.78f)
}

/** An archive box: a lid, and under it the box with its label. */
private fun DrawScope.box(d: Float, ink: Color, scale: Float = 1f) {
    fun at(x: Float, y: Float) = Offset(d * (0.5f + (x - 0.5f) * scale), d * (0.5f + (y - 0.5f) * scale))
    fun size(w: Float, h: Float) = Size(d * w * scale, d * h * scale)
    val r = CornerRadius(d * 0.03f * scale)
    drawRoundRect(ink, at(0.25f, 0.29f), size(0.5f, 0.13f), r)
    drawRoundRect(ink, at(0.29f, 0.45f), size(0.42f, 0.27f), r)
    drawRoundRect(Color.Black.copy(alpha = 0.75f), at(0.42f, 0.51f), size(0.16f, 0.055f), r)
}

/** On this device already: a tick. */
private fun DrawScope.drawHereMark() = atCorner { d ->
    drawCircle(Color.Black.copy(alpha = 0.62f), d / 2, Offset(d / 2, d / 2))
    drawLine(Color.White, Offset(d * 0.31f, d * 0.52f), Offset(d * 0.45f, d * 0.66f), d * 0.095f, StrokeCap.Round)
    drawLine(Color.White, Offset(d * 0.45f, d * 0.66f), Offset(d * 0.7f, d * 0.37f), d * 0.095f, StrokeCap.Round)
}

/** The mark's place: a small square of [draw]'s size in the tile's bottom corner, on the reading direction's far side. */
private inline fun DrawScope.atCorner(crossinline draw: DrawScope.(Float) -> Unit) {
    val d = minOf(24.dp.toPx(), size.minDimension * 0.34f)
    val edge = minOf(6.dp.toPx(), size.minDimension * 0.06f)
    translate(if (layoutDirection == LayoutDirection.Rtl) edge else size.width - d - edge, size.height - d - edge) { draw(d) }
}

private fun DrawScope.cloud(d: Float, ink: Color, struck: Boolean) {
    val base = d * 0.64f
    drawCircle(ink, d * 0.115f, Offset(d * 0.33f, base - d * 0.115f))
    drawCircle(ink, d * 0.165f, Offset(d * 0.49f, base - d * 0.19f))
    drawCircle(ink, d * 0.125f, Offset(d * 0.655f, base - d * 0.125f))
    drawRoundRect(ink, Offset(d * 0.3f, base - d * 0.17f), Size(d * 0.4f, d * 0.17f), CornerRadius(d * 0.08f))
    if (struck) {
        drawLine(Color.Black, Offset(d * 0.26f, d * 0.26f), Offset(d * 0.76f, d * 0.76f), d * 0.15f, StrokeCap.Round)
        drawLine(ink, Offset(d * 0.27f, d * 0.27f), Offset(d * 0.75f, d * 0.75f), d * 0.065f, StrokeCap.Round)
    }
}
