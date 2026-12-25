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
internal fun ShopPanel(l: Legible, ctx: Context, wide: Boolean) {
    val games = PcGames.games
    val n = if (wide) 5 else 4
    val fresh by produceState(emptyList<Game>(), games, Privacy.view) {
        value = withContext(Dispatchers.Default) { games.values.flatten().filter { Privacy.canShow(it) }.sortedByDescending { it.remote?.modified ?: 0L }.take(5) }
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
            // As big as the room allows, and never wider than its share of the row.
            val w = minOf((maxWidth - 8.dp * (n - 1)) / n, maxHeight * 0.72f)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (g in fresh.take(n)) Box(
                Modifier.width(w).aspectRatio(0.72f).clip(RoundedCornerShape(12.dp))
                    .pointerInput(g.key) { detectTapGestures { Sounds.select(); ShopUi.at(g); SystemBar.open(ctx, ShopUi.ID) } },
            ) { GameArt(g, fill = true) } }
        }
    }
}
