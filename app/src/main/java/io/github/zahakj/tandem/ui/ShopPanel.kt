package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.remote.PcGames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The Shop's card in the system bar (ToolPanels.kt): what is on its way, then the newest games on the PC. */
@Composable
internal fun ShopPanel(l: Legible, ctx: Context) {
    val games = PcGames.games
    val fresh by produceState(emptyList<Game>(), games, Privacy.view) {
        value = withContext(Dispatchers.Default) { games.values.flatten().filter { Privacy.canShow(it) }.sortedByDescending { it.remote?.modified ?: 0L }.take(12) }
    }
    val open = PcGames.jobs.filter { it.open }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (j in open.take(2)) Column(Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures { Sounds.select(); ShopUi.downloads() } }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(j.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.forNames(), color = l.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(ShopWords.stage(j), style = MaterialTheme.typography.labelLarge, color = l.muted, maxLines = 1)
            }
            Canvas(Modifier.fillMaxWidth().height(5.dp)) {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(l.text.copy(alpha = 0.14f), cornerRadius = r)
                drawRoundRect(Palette.Accent, size = Size(size.width * PcGames.progressOf(j), size.height), cornerRadius = r)
            }
        }
        Text(if (fresh.isEmpty()) Tx.s(R.string.shop_blurb) else Tx.s(R.string.shop_row_new), style = MaterialTheme.typography.titleSmall, color = l.muted, maxLines = 1)
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopStart) {
            val wall = ShopWall.of(maxWidth.value, maxHeight.value, fresh.size)
            Column(verticalArrangement = Arrangement.spacedBy(ShopWall.GAP.dp)) { for (line in fresh.take(wall.columns * wall.rows).chunked(wall.columns)) Row(horizontalArrangement = Arrangement.spacedBy(ShopWall.GAP.dp)) { for (g in line) Box(
                Modifier.width(wall.width.dp).aspectRatio(wall.shape).clip(RoundedCornerShape(12.dp))
                    .pointerInput(g.key) { detectTapGestures { Sounds.select(); ShopUi.at(g); SystemBar.open(ctx, ShopUi.ID) } },
            ) { GameArt(g, fill = true, least = WHOLE, told = true) } } }
        }
    }
}

/** How the newest covers stand in the room the card has: one line or two, of as many as make the most of it. */
internal class ShopWall(val columns: Int, val rows: Int, val width: Float, val shape: Float = SHAPE) {
    companion object {
        const val SHAPE = 0.72f
        const val GAP = 8f

        /** As wide as a cover may get to use up the room beside the last one. */
        const val WIDEST = 0.86f

        fun of(room: Float, tall: Float, games: Int): ShopWall = (3..7).flatMap { c -> (1..2).map { r -> c to r } }.map { (c, r) ->
            ShopWall(c, r, minOf((room - GAP * (c - 1)) / c, (tall - GAP * (r - 1)) / r * SHAPE).coerceAtLeast(1f))
        }.maxBy { w -> // A line of the last few with a hole at its end counts for less than a full one.
            val shown = minOf(games, w.columns * w.rows)
            shown * w.width * w.width * (if (games > w.columns && shown < w.columns * w.rows) 0.8f else 1f)
        }.let { w ->
            val tallest = w.width / SHAPE
            val width = minOf((room - GAP * (w.columns - 1)) / w.columns, tallest * WIDEST).coerceAtLeast(w.width)
            ShopWall(w.columns, w.rows, width, width / tallest)
        }
    }
}
