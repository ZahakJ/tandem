package io.github.zahakj.tandem.ui

import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Command
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.LibraryRoots
import io.github.zahakj.tandem.PlayerChoices
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ControllerStore
import io.github.zahakj.tandem.data.ScrapeConfig
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs

/*
 * What the panel beside a Settings list shows between its header and its help: one of five kinds, by what the row is.
 * A row that changes something you can see has a picture (its own preview, or a scene here); a choice lists its
 * options; a row that opens a page says what is on it; a number has its track. Any other row has its help alone, right
 * under the header.
 */

/** The five kinds of [PanelBody]. */
internal enum class PanelKind { Picture, Options, Inside, Track, Words }

/** What the panel shows for row [r]. */
internal fun panelKind(r: SettingRow): PanelKind = when {
    r.preview != null || r.toggle != null && r.en in SwitchScenes -> PanelKind.Picture
    r.options != null -> PanelKind.Options
    r.inside != null || r.en in Insides -> PanelKind.Inside
    r.slider != null -> PanelKind.Track
    else -> PanelKind.Words
}

/** The most lines a panel lists: what fits it whole. */
private const val LINES = 5

/** The panel under its header, for row [r]: what it has to show, and its help. */
@Composable
internal fun ColumnScope.PanelBody(r: SettingRow) {
    val kind = panelKind(r)
    val inside = if (kind == PanelKind.Inside) (r.inside ?: Insides[r.en])?.invoke().orEmpty() else emptyList()
    // The help is always in the same place, right under the name. An empty page (no games yet) has nothing to list.
    if (kind == PanelKind.Words || kind == PanelKind.Inside && inside.isEmpty()) {
        if (!r.help.isNullOrBlank()) Box(Modifier.weight(1f)) { ShrinkText(r.help, MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 10) }
        return
    }
    PanelHelp(r.help)
    Spacer(Modifier.height(SettingsGrid.PanelGap))
    if (kind == PanelKind.Inside) Box(Modifier.fillMaxWidth().weight(1f)) { PanelLines(inside.take(LINES + 1), r.color) }
    else FitInside(Modifier.fillMaxWidth().weight(1f)) {
        when (kind) {
            PanelKind.Picture -> r.preview?.invoke() ?: ToggleShowcase(r.toggle == true, r.color) { on -> SwitchScenes[r.en]?.invoke(on) }
            PanelKind.Options -> PanelOptions(r)
            else -> PanelTrack(r)
        }
    }
}

/** The options to list when only [room] of [size] fit: a run of them with [at] near its middle. */
internal fun optionsShown(size: Int, at: Int, room: Int): IntRange {
    val n = minOf(size, room)
    val from = (at.coerceAtLeast(0) - n / 2).coerceIn(0, size - n)
    return from until from + n
}

/** A choice's options, one a line, the one in use lit and ticked. A long list fades where it goes on. */
@Composable
private fun PanelOptions(r: SettingRow) {
    val options = r.options.orEmpty()
    val at = options.indexOfFirst { it.first == r.selected }
    val shown = optionsShown(options.size, at, LINES)
    val before = if (shown.first > 0) 1f else 0f
    val after = if (shown.last < options.size - 1) 1f else 0f
    Column(Modifier.fillMaxWidth().edgeFade(horizontal = false, length = 30.dp, start = { before }, end = { after }), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in shown) {
            val on = i == at
            Row(
                Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(12.dp)).background(if (on) r.color.copy(alpha = 0.18f) else Color.Transparent).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { ShrinkText(options[i].second, MaterialTheme.typography.titleSmall, color = if (on) Palette.Text else Palette.Muted, maxLines = 1) }
                if (on) { Spacer(Modifier.width(8.dp)); TickBadge(true, r.color, size = 20.dp) }
            }
        }
    }
}

/**
 * Names with their values, one a line, the values at the end in [ink]. As many whole lines as the panel has room for
 * at this text size, never a cut or a shrunken one. A name and a value that don't fit side by side share the line, on
 * two lines if they must.
 */
@Composable
internal fun PanelLines(lines: List<Pair<String, String>>, ink: Color) {
    Layout({
        for ((name, value) in lines) {
            Box { ShrinkText(name, MaterialTheme.typography.labelLarge, maxLines = 2, minScale = 0.66f) }
            Box { ShrinkText(value, MaterialTheme.typography.labelLarge, color = ink, maxLines = 2, minScale = 0.66f, textAlign = TextAlign.End) }
        }
    }, Modifier.fillMaxWidth()) { parts, constraints ->
        val gap = 10.dp.roundToPx()
        val room = constraints.maxWidth
        val rows = parts.chunked(2).map { (name, value) ->
            val n = name.maxIntrinsicWidth(Constraints.Infinity)
            val v = value.maxIntrinsicWidth(Constraints.Infinity)
            val forValue = if (v == 0) 0 else if (n + gap + v <= room) v else minOf(v, maxOf(room * 45 / 100, room - gap - n))
            val at = value.measure(Constraints(maxWidth = forValue))
            name.measure(Constraints(maxWidth = (room - at.width - if (v == 0) 0 else gap).coerceAtLeast(0))) to at
        }
        var y = 0
        val tops = ArrayList<Int>()
        for ((name, value) in rows) {
            val h = maxOf(name.height, value.height)
            if (constraints.hasBoundedHeight && y + h > constraints.maxHeight) break
            tops += y
            y += h + gap
        }
        layout(room, (y - gap).coerceAtLeast(0)) {
            tops.forEachIndexed { i, top ->
                val (name, value) = rows[i]
                val h = maxOf(name.height, value.height)
                name.placeRelative(0, top + (h - name.height) / 2)
                value.placeRelative(room - value.width, top + (h - value.height) / 2)
            }
        }
    }
}

/** A number: its value, large, over its track. */
@Composable
private fun PanelTrack(r: SettingRow) {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ShrinkText(r.live?.invoke() ?: r.value, MaterialTheme.typography.displaySmall, color = r.color, maxLines = 1)
        Spacer(Modifier.height(12.dp))
        ValueTrack(r.slider ?: 0f, r.color, Modifier.fillMaxWidth(), themed = r.themed)
    }
}

// --- What is on the pages Settings opens ---------------------------------------------------------------------------------

/** What is on a page a row opens, by the row's English name: the pages the plan doesn't build (see [SettingRow.inside]). */
private val Insides: Map<String, () -> List<Pair<String, String>>> = mapOf(
    "Game folders" to {
        val roms = Library.romsDir.path
        val counts = Collections.visibleGames().groupingBy { it.root?.path ?: roms }.eachCount()
        (listOf(roms) + SystemPrefs.data.roots).map { path ->
            LibraryRoots.label(path, Environment.getExternalStorageDirectory().path) to Tx.p(R.plurals.settings_library_games, counts[path] ?: 0)
        }
    },
    "Systems and emulators" to {
        Libraries.all.orEmpty().filter { !it.platform.isApps && Collections.visible(it.games).isNotEmpty() }.take(LINES + 1).map { lib ->
            lib.platform.shortName to lib.platform.players.firstOrNull()?.let { SmartFolders.appName(PlayerChoices.label(it)) }.orEmpty()
        }
    },
    "Android apps" to {
        Libraries.all.orEmpty().firstOrNull { it.platform.isApps }?.let { Collections.visible(it.games) }.orEmpty().take(LINES + 1).map { it.title to "" }
    },
    "Bottom screen when idle" to {
        Widgets.list(WidgetArea.Bottom).mapNotNull { w -> Widgets.kind(w)?.label(w)?.let { it to "" } }
    },
    "Set up sources" to {
        val s = ScrapeConfig.settings
        val on = s.active
        s.sourceOrder.map { it.label to onOff(it in on) }
    },
    "Rebind buttons" to {
        val map = ControllerStore.live
        val style = Store.settings.look.prompts
        Command.entries.filter { it.rebindable }.take(LINES + 1).map { c ->
            c.label to (map[c]?.let { Prompts.bindingText(it, style) } ?: Tx.s(R.string.controls_binding_none_value))
        }
    },
)

// --- Pictures for switches ------------------------------------------------------------------------------------------------

/** Whether the switch with this English name has a picture of its own. */
internal fun hasSwitchScene(en: String): Boolean = en in SwitchScenes

/** A switch's picture, off and on, by the row's English name: only the ones whose effect can be seen. */
private val SwitchScenes: Map<String, @Composable (Boolean) -> Unit> = mapOf(
    "Frame rate while playing" to { on -> CompanionScene(on) },
    "Frame timing overlay" to { on -> OverGame { if (on) FpsPill(Modifier.align(Alignment.TopStart)) } },
    "Capture notice" to { on -> OverGame { if (on) Notice(Glyph.Image, Modifier.align(Alignment.TopCenter)) } },
    // Immersion keeps notices away: they show with it off.
    "Immersion mode" to { on -> OverGame { if (!on) Notice(Glyph.Bell, Modifier.align(Alignment.TopCenter)) } },
    "Ask before closing a game" to { on -> OverGame { if (on) Question() } },
    "Name card" to { on -> NameCardScene(on) },
    "Flip through recent games" to { on -> FlipScene(on) },
    "Favorites first" to { on -> TilesScene(List(8) { Tile(it, heart = if (on) it < 3 else it == 1 || it == 4 || it == 6) }) },
    "Show hidden games" to { on -> TilesScene(HiddenTiles.filter { on || !it.faint }) },
    "Private mode" to { on -> TilesScene(HiddenTiles.filter { !on || !it.faint }) },
    "Frame-time graph" to { on -> MonitorScene(0, on) },
    "GPU card" to { on -> MonitorScene(1, on) },
    "CPU card" to { on -> MonitorScene(2, on) },
    "Heat card" to { on -> MonitorScene(3, on) },
    "Power card" to { on -> MonitorScene(4, on) },
    "Memory card" to { on -> MonitorScene(5, on) },
    "Auto-rotate" to { on -> RotateScene(on) },
    "Shuffle my music" to { on -> ShuffleScene(on) },
    "Music for each place" to { on -> PlaceMusicScene(on) },
    "Ignore The and A" to { on -> ArticlesScene(on) },
    "Close previous game" to { on -> ClosePreviousScene(on) },
    "Weekly picks" to { on -> WeekScene(on) },
    "Key sounds" to { on -> KeyScene(on, sound = true) },
    "Key haptics" to { on -> KeyScene(on, sound = false) },
    "Show achievements" to { on -> AchievementsScene(on) },
    "Bump while playing" to { on -> OverGame { if (on) Notice(Glyph.Bump, Modifier.align(Alignment.TopCenter)) } },
    "Show DroidDeck games" to { on -> AddedGames(on) },
    "Show GameNative games" to { on -> AddedGames(on) },
    "Pictures from games" to { on -> TilesScene(List(8) { Tile(it, mark = Glyph.Image.takeIf { _ -> on && it % 3 == 1 }, bare = !on && it % 3 == 1) }) },
    "Show what's new" to { on -> TilesOr(on, Glyph.Gift) },
    "Watch game folders" to { on -> WatchScene(on) },
    "Emulators from ES-DE" to { on -> EsDeScene(on) },
    "Pictures from ES-DE" to { on -> TakenScene(pictures = on, details = true) },
    "Videos from ES-DE" to { on -> VideoSnapScene(if (on) 650 else null) },
    "Details from ES-DE" to { on -> TakenScene(pictures = true, details = on) },
    "Art from Cocoon" to { on -> TakenScene(pictures = on, details = true) },
    "Details from Cocoon" to { on -> TakenScene(pictures = true, details = on) },
    "Also when Tandem isn't Home" to { on -> MiddleAwayScene(on) },
    "Voice in clips" to { on -> ClipVoiceScene(on) },
    // A new version found: Tandem says so by itself.
    "Check automatically" to { on -> Box(Modifier.fillMaxSize()) { TilesScene(List(8) { Tile(it) }); if (on) Notice(Glyph.Download, Modifier.align(Alignment.TopCenter).padding(top = 12.dp)) } },
    "Monitor's own cost" to { on -> OwnCostScene(on) },
    "Switch off AYN's panel" to { on -> OverGame { if (!on) SidePanelSketch() } },
)

/** The library with another app's three games among its own, marked, or without them. */
@Composable
private fun AddedGames(on: Boolean) = TilesScene(List(8) { Tile(it, mark = Glyph.Plus.takeIf { _ -> it >= 5 }) }.filter { on || it.mark == null })

/** The home, with a card over it for [glyph] or not. */
@Composable
private fun TilesOr(card: Boolean, glyph: Glyph) = Box(Modifier.fillMaxSize()) {
    TilesScene(List(8) { Tile(it) })
    if (card) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        Column(
            Modifier.align(Alignment.Center).width(130.dp).clip(RoundedCornerShape(16.dp)).background(Palette.CardHigh).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp),
        ) { GlyphChip(glyph, Palette.Butter, 38.dp); Line(0.8f, Palette.Text); Line(0.55f, Palette.Muted) }
    }
}

/** The handheld's own panel, slid in over a game. */
@Composable
private fun BoxScope.SidePanelSketch() = Column(
    Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(84.dp).clip(RoundedCornerShape(14.dp)).background(Palette.CardHigh).padding(10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    for (i in 0 until 3) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (j in 0 until 2) Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(if ((i + j) % 2 == 0) Palette.Peach else Palette.Muted.copy(alpha = 0.35f)))
    }
}

/** A game filling the screen, with [over] on it. */
@Composable
private fun OverGame(over: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        MiniScreen { t, _ -> miniArt(t, 0f, 0f, size.width, size.height) }
        Box(Modifier.fillMaxSize().padding(12.dp), content = over)
    }
}

/** The bottom screen during a game: the companion's cards under its top line, which holds the frame rate. */
@Composable
internal fun CompanionScene(on: Boolean) {
    Box(Modifier.fillMaxSize()) {
        MiniScreen { t, u ->
            miniBar(8 * u, 11 * u, size.width * 0.34f, 6 * u, t.text)
            val gap = 5 * u
            val w = (size.width - 16 * u - 2 * gap) / 3
            for (i in 0 until 6) {
                val at = Offset(8 * u + (i % 3) * (w + gap), 28 * u + (i / 3) * (30 * u + gap))
                drawRoundRect(t.cardHigh, at, Size(w, 30 * u), CornerRadius(7 * u))
                drawCircle(t.accents[i % t.accents.size], 5.5f * u, Offset(at.x + w / 2, at.y + 15 * u))
            }
        }
        if (on) FpsPill(Modifier.align(Alignment.TopEnd).padding(8.dp))
    }
}

@Composable
private fun FpsPill(modifier: Modifier) {
    Box(modifier.clip(ButtonShape).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 12.dp, vertical = 5.dp)) {
        Text("60 fps", style = MaterialTheme.typography.labelLarge, color = Palette.Mint, maxLines = 1) // tx-ok: a reading, as the Monitor shows it
    }
}

/** A small notice: [glyph] and two lines. */
@Composable
private fun Notice(glyph: Glyph, modifier: Modifier) {
    Row(
        modifier.width(150.dp).clip(RoundedCornerShape(14.dp)).background(Palette.CardHigh).padding(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphChip(glyph, Palette.Sky, 26.dp)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) { Line(1f, Palette.Text); Line(0.6f, Palette.Muted) }
    }
}

/** A question over the game: two lines and two buttons. */
@Composable
private fun BoxScope.Question() {
    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.35f)))
    Column(
        Modifier.align(Alignment.Center).width(160.dp).clip(RoundedCornerShape(16.dp)).background(Palette.CardHigh).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Line(0.8f, Palette.Text)
        Line(0.55f, Palette.Muted)
        Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in listOf(Palette.Muted.copy(alpha = 0.3f), Palette.Mint)) Box(Modifier.weight(1f).height(20.dp).clip(RoundedCornerShape(50)).background(c))
        }
    }
}

/** A line of text, drawn as a bar [part] of the width. */
@Composable
private fun Line(part: Float, color: Color) = Box(Modifier.fillMaxWidth(part).height(5.dp).clip(RoundedCornerShape(50)).background(color))

/** A game in [TilesScene]: its colour, whether it is a favourite, whether it is a hidden one, a mark of its own, and whether it has no picture. */
private class Tile(val hue: Int, val heart: Boolean = false, val faint: Boolean = false, val mark: Glyph? = null, val bare: Boolean = false)

private val HiddenTiles = List(8) { Tile(it, faint = it == 2 || it == 5) }

/** Two rows of four games. */
@Composable
private fun TilesScene(tiles: List<Tile>) {
    val t = Themes.live
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(t.background, t.backgroundDeep))).padding(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (row in 0 until 2) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (col in 0 until 4) {
                    val tile = tiles.getOrNull(row * 4 + col)
                    if (tile == null) { Spacer(Modifier.weight(1f)); continue }
                    val c = if (tile.bare) t.cardHigh else t.accents[tile.hue % t.accents.size]
                    Box(
                        Modifier.weight(1f).fillMaxHeight().graphicsLayer { alpha = if (tile.faint) 0.4f else 1f }
                            .clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(c, lerp(c, t.background, 0.4f)))),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (tile.heart) GlyphChip(Glyph.Heart, Palette.Peach, 30.dp, Modifier.background(t.card, CircleShape), round = true)
                        if (tile.mark != null) GlyphIcon(tile.mark, t.onAccent, Modifier.size(24.dp))
                        if (tile.bare) Box(Modifier.padding(horizontal = 9.dp)) { Line(1f, t.muted) }
                        if (tile.faint) GlyphIcon(Glyph.EyeOff, t.onAccent, Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

/** A system's picture and logo on the other screen, its name and count under them or not. */
@Composable
private fun NameCardScene(on: Boolean) = MiniScreen { t, u ->
    miniArt(t, 0f, 0f, size.width, size.height)
    val y = if (on) 24 * u else 38 * u
    miniBar(size.width * 0.28f, y, size.width * 0.44f, 20 * u, t.text)
    if (on) {
        val w = size.width * 0.5f
        val x = (size.width - w) / 2
        drawRoundRect(t.cardHigh, Offset(x, 58 * u), Size(w, 24 * u), CornerRadius(8 * u))
        miniBar(x + w * 0.15f, 64 * u, w * 0.7f, 5 * u, t.text)
        miniBar(x + w * 0.3f, 73 * u, w * 0.4f, 4 * u, t.muted)
    }
}

/** The home's wide card: one game, or a stack of them with a dot each. */
@Composable
private fun FlipScene(on: Boolean) = MiniScreen { t, u ->
    val w = size.width * 0.62f
    val h = 58 * u
    val x = (size.width - w) / 2
    val y = 16 * u
    if (on) for (i in 2 downTo 1) {
        val inset = i * 5 * u
        miniTile(t, x + inset + i * 9 * u, y + inset, w - 2 * inset, h - 2 * inset, i, 6 * u, alpha = 0.75f - i * 0.2f)
    }
    miniTile(t, x, y, w, h, 0, 7 * u)
    miniRing(t, x, y, w, h, 7 * u, u)
    if (on) for (i in 0 until 3) drawCircle(if (i == 0) t.text else t.muted, 2 * u, Offset(size.width / 2 + (i - 1) * 8 * u, 86 * u), alpha = if (i == 0) 1f else 0.5f)
}

/** The Monitor's cards, and under them the line with what it uses itself. */
@Composable
private fun OwnCostScene(on: Boolean) = Column(Modifier.fillMaxSize().background(Palette.NightDeep)) {
    Box(Modifier.fillMaxWidth().weight(1f)) { MonitorScene(-1, true) }
    Row(Modifier.fillMaxWidth().fillMaxHeight(0.24f).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!on) return@Row
        GlyphIcon(Glyph.Bug, Palette.Sky, Modifier.size(20.dp))
        Spacer(Modifier.width(9.dp))
        ShrinkText("Tandem Monitor", MaterialTheme.typography.labelLarge, Modifier.weight(1f), maxLines = 1, color = Palette.Text) // tx-ok: a name
        Text(pct(0.01f), style = MaterialTheme.typography.labelLarge, color = Palette.Sky, maxLines = 1)
    }
}

/** Tandem Monitor's six cards in brief, card [card] lit, or only its place left with it off. */
@Composable
private fun MonitorScene(card: Int, on: Boolean) = MiniScreen { t, u ->
    val gap = 5 * u
    val left = 7 * u
    val w = (size.width - 2 * left - 2 * gap) / 3
    val h = (size.height - 2 * left - gap) / 2
    for (i in 0 until 6) {
        val x = left + (i % 3) * (w + gap)
        val y = left + (i / 3) * (h + gap)
        val mine = i == card
        if (mine && !on) { drawRoundRect(t.muted.copy(alpha = 0.14f), Offset(x, y), Size(w, h), CornerRadius(6 * u)); continue }
        val ink = if (mine) t.sky else t.muted.copy(alpha = 0.55f)
        drawRoundRect(if (mine) lerp(t.cardHigh, t.sky, 0.22f) else t.card, Offset(x, y), Size(w, h), CornerRadius(6 * u))
        miniBar(x + 5 * u, y + 6 * u, w * 0.45f, 4 * u, ink)
        if (i == 0) {
            // The graph: a frame a bar, one of them late.
            val bar = (w - 10 * u) / 9
            for (b in 0 until 9) {
                val tall = (if (b == 5) 0.8f else 0.42f + 0.06f * (b % 3)) * (h - 20 * u)
                drawRect(ink, Offset(x + 5 * u + b * bar, y + h - 5 * u - tall), Size(bar * 0.62f, tall))
            }
        } else {
            miniBar(x + 5 * u, y + 16 * u, w * 0.6f, 8 * u, if (mine) t.text else ink)
            miniBar(x + 5 * u, y + h - 9 * u, w - 10 * u, 4 * u, ink, 0.35f)
            miniBar(x + 5 * u, y + h - 9 * u, (w - 10 * u) * (0.3f + 0.1f * i), 4 * u, ink)
        }
    }
}
