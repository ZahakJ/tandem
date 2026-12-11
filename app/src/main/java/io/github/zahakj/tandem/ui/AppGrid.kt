package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.AndroidApps
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The installed apps as a grid of icons, [current] ticked and highlighted first; A on one hands it to [onPick]. Used
 * wherever a game or a system takes an app of the user's: the companion app, and "Other app…" to play in.
 */
@Composable
fun ColumnScope.AppGrid(focusKey: String, current: String?, color: Color, side: Dp, maxHeight: Dp, onPick: (AndroidApps.App) -> Unit) {
    val ctx = LocalContext.current
    val apps by produceState<List<AndroidApps.App>?>(null) { value = withContext(Dispatchers.IO) { AndroidApps.list(ctx) } }
    val list = apps
    if (list == null) {
        Text(Tx.s(R.string.library_extras_reading_apps), Modifier.padding(horizontal = side, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        return
    }
    val state = rememberLazyGridState()
    val target = current?.takeIf { c -> list.any { it.packageName == c } } ?: list.firstOrNull()?.packageName
    KeepInView(state, list.indexOfFirst { it.packageName == target }.coerceAtLeast(0))
    LazyVerticalGrid(
        GridCells.Adaptive(116.dp),
        Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = maxHeight).fadingEdges(state), state = state,
        contentPadding = PaddingValues(horizontal = side, vertical = FocusRoom),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(list.size, key = { list[it].packageName }) { i ->
            val app = list[i]
            val on = app.packageName == current
            FocusCard(
                Modifier.height(104.dp).takesFocus(focusKey, app.packageName, app.packageName == target),
                glow = color, shape = RoundedCornerShape(16.dp),
                onClick = { onPick(app) },
            ) {
                Column(
                    Modifier.matchParentSize().background(color.copy(alpha = if (on) 0.2f else 0.04f)).padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    AppIcon(app.packageName, Modifier.size(48.dp))
                    Spacer(Modifier.height(6.dp))
                    ShrinkText(app.label, MaterialTheme.typography.labelLarge, Modifier.fillMaxWidth().height(34.dp), maxLines = 2, minScale = 0.75f, textAlign = TextAlign.Center)
                }
                if (on) TickBadge(true, color, Modifier.align(Alignment.TopEnd).padding(6.dp), size = 20.dp)
            }
        }
    }
}
