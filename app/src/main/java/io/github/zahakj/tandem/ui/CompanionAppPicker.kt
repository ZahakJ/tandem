package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.CompanionActivity
import io.github.zahakj.tandem.CompanionShelf
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.monitor.Pad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * The companion's apps (CompanionShelf.kt), in two ways, one picker:
 *
 * - **All apps** (the app row's last tile): every app with a launcher icon, A opens it on the bottom screen beside the
 *   game; Y puts it on the app row or takes it off (a tick says which are on it).
 * - **Choose apps** (Y on the app row, or its Choose button): the row's apps first, in order, then the rest; A (or Y)
 *   adds or takes off. B is done; the row shows the change at once.
 *
 * The tiles of All apps (AppsPlace.kt) on the companion's ground, five across.
 */

/** An app's tile here. */
private val PickTile = 64.dp

class CompanionPicker {
    enum class Mode { Open, Edit }

    var mode by mutableStateOf<Mode?>(null)
        private set
    /** The highlighted app, by its place in [shown]. */
    var at by mutableIntStateOf(0)
        private set
    /** Every app, by name (loaded when the picker opens), and the app row now. */
    private var allState by mutableStateOf<List<AppEntry>?>(null)
    var all: List<AppEntry>?
        get() = allState
        internal set(value) { allState = value; order = null }
    var row by mutableStateOf<List<String>>(emptyList())
        internal set
    /** A short line (the row is full), for a few seconds. */
    var note by mutableStateOf<String?>(null)

    /**
     * Choosing: the order the picker opened with (the row's apps first), kept while it is open, so an app taken off
     * stays where it is under the highlight instead of jumping away (and the next app sliding under A).
     */
    private var order: List<String>? = null

    /** The apps in the order shown: alphabetical to open; the row's first (in its order) when choosing. */
    val shown: List<AppEntry>
        get() {
            val a = all ?: return emptyList()
            if (mode != Mode.Edit) return a
            val o = order ?: (row + a.map { it.pkg }.filter { it !in row }).also { order = it }
            val byPkg = a.associateBy { it.pkg }
            return o.mapNotNull { byPkg[it] } + a.filter { it.pkg !in o }
        }

    /** All apps has a pencil to choose the row's by touch: on the game's page, whose list has no place of its own for that. */
    var pencil by mutableStateOf(false)
        private set

    fun open(m: Mode, pencil: Boolean = false) { mode = m; at = 0; note = null; order = null; this.pencil = pencil }

    fun close() { mode = null; note = null }

    fun move(p: Pad, rtl: Boolean) {
        val n = shown.size
        if (n == 0) return
        at = when (p) {
            Pad.Left, Pad.Right -> {
                val forward = (p == Pad.Right) != rtl
                val col = at % COLUMNS
                if (forward) (if (col < COLUMNS - 1) at + 1 else at) else (if (col > 0) at - 1 else at)
            }
            Pad.Up -> if (at >= COLUMNS) at - COLUMNS else at
            Pad.Down -> if (at + COLUMNS < n) at + COLUMNS else if (at / COLUMNS < (n - 1) / COLUMNS) n - 1 else at
            else -> at
        }.coerceIn(0, n - 1)
    }

    fun put(i: Int) { at = i }

    /** Adds [pkg] to the app row or takes it off; says so when the row is full. */
    fun toggle(a: CompanionActivity, pkg: String) {
        if (!CompanionShelf.toggle(a, pkg)) { note = Tx.s(R.string.screens_comp_apps_full, CompanionShelf.MAX); Sounds.error(); return }
        row = CompanionShelf.apps(a)
        Sounds.select()
    }

    /** A on [pkg]: opens it on the bottom screen (All apps) or puts it on the row or off (Choose apps). */
    fun press(a: CompanionActivity, pkg: String) {
        if (mode == Mode.Edit) { toggle(a, pkg); return }
        close()
        a.openOnBottom(pkg)
    }

    /** A controller button while the picker shows. */
    fun onPad(a: CompanionActivity, p: Pad, rtl: Boolean) {
        when (p) {
            Pad.Up, Pad.Down, Pad.Left, Pad.Right -> move(p, rtl)
            Pad.A -> shown.getOrNull(at)?.let { press(a, it.pkg) }
            Pad.Y -> shown.getOrNull(at)?.let { toggle(a, it.pkg) }
            Pad.B, Pad.Start -> close()
            else -> Unit
        }
    }

    companion object {
        const val COLUMNS = 5
    }
}

@Composable
internal fun CompanionAppPicker(activity: CompanionActivity) {
    val p = activity.picker
    val mode = p.mode ?: return
    LaunchedEffect(Unit) {
        val (all, row) = withContext(Dispatchers.IO) { Dock.allApps(activity) to CompanionShelf.apps(activity) }
        p.all = all
        p.row = row
    }
    // A change made in Settings meanwhile.
    LaunchedEffect(HomeStore.settings.companionApps) { p.row = withContext(Dispatchers.IO) { CompanionShelf.apps(activity) } }
    val note = p.note
    LaunchedEffect(note) { if (note != null) { delay(3_000); if (p.note == note) p.note = null } }
    val keys = activity.panel.keys
    val edit = mode == CompanionPicker.Mode.Edit
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).clip(ButtonShape).background(Palette.Text.copy(alpha = 0.06f)).clickable { p.close() },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(18.dp)) { GlyphIcon(Glyph.Back, Palette.Text) } }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    Tx.s(if (edit) R.string.screens_comp_choose_apps else R.string.home_apps_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (p.pencil && !edit && !keys) {
                val choose = Tx.s(R.string.screens_comp_choose_apps)
                Box(
                    Modifier.size(36.dp).clip(ButtonShape).background(Palette.Text.copy(alpha = 0.06f)).clickable(onClickLabel = choose) { Sounds.select(); p.open(CompanionPicker.Mode.Edit) }
                        .semantics { contentDescription = choose },
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(18.dp)) { GlyphIcon(Glyph.Pencil, Palette.Text) } }
            }
            if (keys) {
                ButtonHint("A", Tx.s(if (edit) R.string.screens_comp_apps_add else R.string.screens_comp_apps_open_below), Palette.Muted)
                Spacer(Modifier.width(12.dp))
                if (!edit) { ButtonHint("Y", Tx.s(R.string.screens_comp_apps_pin), Palette.Muted); Spacer(Modifier.width(12.dp)) }
                ButtonHint("B", Tx.s(if (edit) R.string.screens_comp_apps_done else R.string.common_back), Palette.Muted, onClick = { p.close() })
            }
        }
        Text(
            note ?: if (edit) Tx.s(R.string.screens_comp_apps_edit_line, CompanionShelf.MAX) else Tx.s(R.string.screens_comp_apps_open_line),
            style = MaterialTheme.typography.labelLarge, color = if (note != null) Palette.Peach else Palette.Muted,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 48.dp, bottom = 8.dp),
        )
        val shown = p.shown
        if (p.all == null) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(Tx.s(R.string.library_extras_reading_apps), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
            }
            return@Column
        }
        val state = rememberLazyGridState()
        LaunchedEffect(p.at, keys) { if (keys && shown.isNotEmpty()) state.animateScrollToItem((p.at - CompanionPicker.COLUMNS).coerceAtLeast(0)) }
        LazyVerticalGrid(
            GridCells.Fixed(CompanionPicker.COLUMNS), Modifier.fillMaxWidth().weight(1f).fadingEdges(state), state = state,
            contentPadding = PaddingValues(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(shown.size, key = { shown[it].pkg }) { i ->
                val app = shown[i]
                val on = app.pkg in p.row
                val lit = keys && i == p.at
                val shape = rounded(PickTile * Store.settings.look.gridRoundness.coerceIn(0f, 0.5f))
                val grown by animateFloatAsState(if (lit) 1.06f else 1f, Motion.focus(), label = "pick")
                Column(
                    Modifier.clickable(remember { MutableInteractionSource() }, null) { p.put(i); p.press(activity, app.pkg) }.padding(top = 6.dp, bottom = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // The tile of All apps on the big screen, its ring a little outside it.
                    Box(
                        Modifier.graphicsLayer { scaleX = grown; scaleY = grown }
                            .then(if (lit) Modifier.border(2.5.dp, Palette.Accent, rounded(PickTile * Store.settings.look.gridRoundness.coerceIn(0f, 0.5f) + 5.dp)) else Modifier)
                            .padding(5.dp),
                    ) {
                        Box(Modifier.size(PickTile).clip(shape)) { AppTileIcon(app.pkg, PickTile) }
                        if (on) TickBadge(true, Palette.Mint, Modifier.align(Alignment.TopEnd).padding(4.dp), size = 18.dp)
                    }
                    Box(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp), contentAlignment = Alignment.Center) {
                        ShrinkText(app.label, MaterialTheme.typography.labelMedium, maxLines = 1, minScale = 0.8f, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
