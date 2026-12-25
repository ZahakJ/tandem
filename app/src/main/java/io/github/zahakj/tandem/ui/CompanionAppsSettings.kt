package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.CompanionShelf
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HomeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Settings › Two screens › While playing › Companion apps: the same choice as Y on the companion's app row
 * (CompanionShelf.kt), from Tandem's own screens. A grid of every app, the row's first; A adds or takes one off.
 */

object CompanionAppsPick {
    var showing by mutableStateOf(false)
        private set

    fun open() { showing = true }

    fun close() { showing = false; Nav.focusTick++ }
}

/** The Companion apps row for Settings: the row's apps by name, and A to choose. */
@Composable
fun companionAppsRow(): SettingRow {
    val ctx = LocalContext.current
    val names by produceState(emptyList<String>(), HomeStore.settings.companionApps) {
        value = withContext(Dispatchers.IO) { CompanionShelf.apps(ctx).map { RunningGames.appLabel(ctx, it) } }
    }
    return SettingRow(
        Tx.s(R.string.screens_comp_apps_setting), names.joinParts(", ").ifEmpty { Tx.s(R.string.screens_comp_apps_none) }, Palette.Lavender, Glyph.Grid,
        Tx.s(R.string.screens_comp_apps_setting_help, CompanionShelf.MAX), opens = true,
        keywords = "companion apps row browser discord bottom screen while playing shortcuts", en = "Companion apps",
        inside = { names.map { it to "" } },
    ) { CompanionAppsPick.open() }
}

@Composable
fun CompanionAppsPickOverlay() {
    val open = CompanionAppsPick.showing
    OverlayPanel(open, onClose = { CompanionAppsPick.close() }) {
        val ctx = LocalContext.current
        val all by produceState<List<AppEntry>?>(null) { value = withContext(Dispatchers.IO) { Dock.allApps(ctx) } }
        val row by produceState<List<String>?>(null, HomeStore.settings.companionApps) { value = withContext(Dispatchers.IO) { CompanionShelf.apps(ctx) } }
        var note by androidx.compose.runtime.remember { mutableStateOf<String?>(null) }
        PanelSurface(Modifier.width(760.dp)) {
            Text(Tx.s(R.string.screens_comp_apps_setting), style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text(
                note ?: Tx.s(R.string.screens_comp_apps_edit_line, CompanionShelf.MAX), style = MaterialTheme.typography.bodyMedium,
                color = if (note != null) Palette.Peach else Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )
            val list = all
            val now = row
            if (list == null || now == null) {
                Text(Tx.s(R.string.library_extras_reading_apps), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, modifier = Modifier.padding(vertical = 12.dp))
                return@PanelSurface
            }
            // The order it opened with (the row's apps first), kept while it is open: an app taken off stays put.
            val order = androidx.compose.runtime.remember(list) { now + list.map { it.pkg }.filter { it !in now } }
            val byPkg = list.associateBy { it.pkg }
            val shown = order.mapNotNull { byPkg[it] }
            val key = "companion-apps"
            val state = rememberLazyGridState()
            LazyVerticalGrid(
                GridCells.Adaptive(112.dp), Modifier.fillMaxWidth().heightIn(max = 340.dp).fadingEdges(state), state = state,
                contentPadding = PaddingValues(vertical = FocusRoom), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shown.size, key = { shown[it].pkg }) { i ->
                    val app = shown[i]
                    val on = app.pkg in now
                    FocusCard(
                        Modifier.height(100.dp).takesFocus(key, app.pkg, i == 0), glow = Palette.Mint, shape = RoundedCornerShape(16.dp),
                        onClick = {
                            if (CompanionShelf.toggle(ctx, app.pkg)) { note = null; Sounds.toggle(!on) }
                            else { note = Tx.s(R.string.screens_comp_apps_full, CompanionShelf.MAX); Sounds.error() }
                        },
                    ) {
                        Column(
                            Modifier.matchParentSize().background(Palette.Mint.copy(alpha = if (on) 0.2f else 0.04f)).padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            AppIcon(app.pkg, Modifier.size(44.dp))
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                ShrinkText(app.label, MaterialTheme.typography.labelLarge, maxLines = 2, minScale = 0.75f, textAlign = TextAlign.Center)
                            }
                        }
                        if (on) TickBadge(true, Palette.Mint, Modifier.align(Alignment.TopEnd).padding(6.dp), size = 20.dp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) {
                Box { ButtonHint("B", Tx.s(R.string.screens_comp_apps_done), Palette.Muted, onClick = { CompanionAppsPick.close() }) }
            }
        }
    }
}
