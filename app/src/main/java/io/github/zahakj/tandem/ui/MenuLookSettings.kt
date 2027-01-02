package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.InGameMenu
import io.github.zahakj.tandem.MenuItem
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.OverGame
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.monitor.MonitorLink

/*
 * How the menu over a game looks, as settings: on the page where its button is set up and in Make it yours (StudioPlan.kt).
 * Every picture is the menu itself, drawn small over a game of our own.
 */

private fun put(change: (OverGame) -> OverGame) = updateLook { it.copy(overGame = change(it.overGame)) }

/** The menu can open here: on the one screen there is, or on a button of its own. */
@Composable
private fun menuHere(): Boolean = MonitorLink.settings.menu || InGameMenu.offered(androidx.compose.ui.platform.LocalContext.current) && MonitorLink.settings.oneMenu

@Composable
fun menuLookSettings(): SettingSection {
    val o = Store.settings.look.overGame
    val here = menuHere()
    return SettingSection(Tx.s(R.string.monitor_menu), en = "Menu look", rows = if (!here) emptyList() else listOfNotNull(
        choice(
            Tx.s(R.string.monitor_menu_look), Glyph.Views, Palette.Sky, Tx.s(R.string.monitor_menu_look_help),
            listOf(
                OverGame.PLAIN to Tx.s(R.string.monitor_menu_look_plain), OverGame.SIDE to Tx.s(R.string.monitor_menu_look_side),
                OverGame.CARD to Tx.s(R.string.monitor_menu_look_card), OverGame.BAR to Tx.s(R.string.monitor_menu_look_bar),
            ), o.worn,
            look = { v -> OverGameScene(o.copy(look = v)) }, en = "Menu look",
        ) { v -> put { it.copy(look = v) } }.copy(keywords = "in game menu overlay style side sheet card bar bottom icons plain"),
        choice(
            Tx.s(R.string.monitor_menu_colors), Glyph.Drop, Palette.Sky, Tx.s(R.string.monitor_menu_colors_help),
            listOf(
                OverGame.GAME to Tx.s(R.string.monitor_menu_colors_game), OverGame.THEME to Tx.s(R.string.monitor_menu_colors_theme),
                OverGame.DARK to Tx.s(R.string.monitor_menu_colors_dark), OverGame.LIGHT to Tx.s(R.string.monitor_menu_colors_light),
            ), o.colors,
            look = { v -> OverGameScene(o.copy(colors = v)) }, en = "Menu colors",
        ) { v -> put { it.copy(colors = v) } }.copy(keywords = "in game menu overlay colour theme dark light art"),
        // The plain look is as it always was, without Pip.
        toggle(
            Tx.s(R.string.monitor_menu_pip), Glyph.Pip, Palette.Sky, Tx.s(R.string.monitor_menu_pip_help), o.pip,
            look = { on -> OverGameScene(o.copy(pip = on), at = MenuItem.Screenshot) }, en = "Pip in the menu",
        ) { on -> put { it.copy(pip = on) } }.copy(keywords = "in game menu overlay mascot robot").takeIf { o.worn != OverGame.PLAIN },
        SettingRow(
            Tx.s(R.string.monitor_menu_rows), Tx.s(R.string.monitor_menu_rows_count, MenuItem.entries.count(o::shows), MenuItem.entries.size), Palette.Sky, Glyph.Checklist, Tx.s(R.string.monitor_menu_rows_help),
            opens = true, preview = { Box(Modifier.fillMaxWidth().aspectRatio(1.6f).clip(RoundedCornerShape(16.dp))) { OverGameScene(o) } }, keywords = "in game menu overlay order hide move screenshot clip achievements music monitor home close", en = "Menu rows",
        ) { MenuRowsPick.open() },
    ))
}

/** The menu as [o] has it, over a game of our own. The thing itself, so the picture can't say anything else. */
@Composable
internal fun OverGameScene(o: OverGame, at: MenuItem = MenuItem.Achievements, modifier: Modifier = Modifier.fillMaxSize()) {
    BoxWithConstraints(modifier.clipToBounds().clearAndSetSemantics { }) {
        val real = LocalDensity.current
        // As on a handheld: 427 dp high, whatever room there is here.
        val small = Density(real.density * (maxHeight.value / SCENE_H), 1f)
        Canvas(Modifier.fillMaxSize()) { sampleGame() }
        CompositionLocalProvider(LocalDensity provides small) {
            val items = remember(o) { o.arrange(MenuItem.entries - MenuItem.Progress) }
            val ink = remember(o.colors, Themes.live) { MenuInk.of(SCENE_TONE, o.colors) }
            val rows = items.map { i -> PlayRow(i, menuLabel(i), menuGlyph(i), if (i == MenuItem.Achievements) ltr("12 / 40") else null) }
            val n = items.indexOf(at).coerceAtLeast(0)
            val facts = SheetFacts(Tx.s(R.string.monitor_menu_sample), sheetTime(21 * 60_000L), clock = Clock.format(SampleTime.date), battery = batteryText(82, false))
            val hints = listOf(SheetHint("A", "", Glyph.Tick), SheetHint("B", "", Glyph.Close))
            val pip = if (o.pip) PipSeen(items.getOrElse(n) { MenuItem.Resume }, false, false, hour = 12, spec = remember { ownPip() }) else null
            val m = Modifier.width(GameSheetWidth(maxWidth * (SCENE_H / maxHeight.value)))
            SheetType {
                when (o.worn) {
                    OverGame.CARD -> CardSheet(facts, ink, rows, n, hints, pip, m, still = true)
                    OverGame.BAR -> BarSheet(facts, ink, rows, n, hints, pip, Modifier.align(Alignment.BottomStart), still = true)
                    OverGame.PLAIN -> GameSheet(facts, if (o.colors == OverGame.GAME) PlayInk.of(SCENE_TONE.hue, SCENE_TONE.strength) else ink.play, rows, n, hints, m, still = true)
                    else -> SideSheet(facts, ink, rows, n, hints, pip, m, still = true)
                }
            }
        }
    }
}

private const val SCENE_H = 427f
private val SCENE_TONE = PlayInk.Tone(206f, 0.9f)

/** A made-up game: an evening sea with a boat and its islands. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.sampleGame() {
    val u = size.height / 100f; val w = size.width
    drawRect(Brush.verticalGradient(listOf(Color(0xFF6EC3EE), Color(0xFFFFE3B8)), endY = 62 * u))
    drawCircle(Color(0xFFFFF1C4), 9 * u, Offset(w * 0.78f, 34 * u))
    for (n in 0..3) drawOval(if (n % 2 == 0) Color(0xFF77BFA0) else Color(0xFF5AA78C), Offset(w * (0.3f + n * 0.19f), (47 + n % 2 * 4) * u), Size(36 * u, 32 * u))
    drawRect(Brush.verticalGradient(listOf(Color(0xFF4BA8D8), Color(0xFF2A78B4)), 62 * u, 100 * u), Offset(0f, 62 * u), Size(w, 38 * u))
    val x = w * 0.66f
    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(x, 44 * u); lineTo(x + 17 * u, 66 * u); lineTo(x, 66 * u); close() }, Color(0xFFFFF8EC))
    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(x - 14 * u, 68 * u); lineTo(x + 20 * u, 68 * u); lineTo(x + 12 * u, 78 * u); lineTo(x - 8 * u, 78 * u); close() }, Color(0xFFE8705A))
    for (n in 0..4) drawRoundRect(Color.White.copy(alpha = 0.4f), Offset(w * (0.36f + n * 0.13f), (82 + n % 2 * 7) * u), Size(13 * u, 1.3f * u), androidx.compose.ui.geometry.CornerRadius(u))
}

/** Which rows the menu has, and their order: chosen beside the menu itself. */
object MenuRowsPick {
    internal const val ROUTE = "menurows"
    var showing by mutableStateOf(false)
        private set

    fun open() { FocusMemory.forget(ROUTE); showing = true }
    fun close() { showing = false; Nav.focusTick++ }
}

@Composable
fun MenuRowsPickOverlay() {
    val open = MenuRowsPick.showing
    var at by remember(open) { mutableStateOf(MenuItem.Resume) }
    fun move(by: Int) {
        val was = Store.settings.look.overGame
        val to = was.moved(at, by)
        if (to == was) { Sounds.error(); return }
        put { it.moved(at, by) }
        FocusMemory.remember(MenuRowsPick.ROUTE, OverGame.id(at)); Nav.focusTick++
        Sounds.move()
    }
    InterceptButtons(open) { b -> when (b) { Button.L1 -> { move(-1); true }; Button.R1 -> { move(1); true }; else -> false } }
    OverlayPanel(open, onClose = { MenuRowsPick.close() }) {
        BoxWithConstraints {
            val o = Store.settings.look.overGame
            val wide = maxWidth >= 620.dp
            PanelSurface(Modifier.width(if (wide) 760.dp.coerceAtMost(maxWidth) else maxWidth).heightIn(max = maxHeight), buttons = { RowsHints() }) {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Tx.s(R.string.monitor_menu_rows), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!ScreenRoles.alone) RowsHints()
                }
                Row(Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    val rows = o.all()
                    val keys = rows.map(OverGame::id)
                    val target = rememberFocusTarget(MenuRowsPick.ROUTE, keys)
                    val list = rememberLazyListState()
                    KeepInView(list, keys.indexOf(target))
                    LazyColumn(Modifier.weight(1f).fadingEdges(list), list, contentPadding = PaddingValues(horizontal = FocusRoomSide, vertical = FocusRoom), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(rows, key = { _, i -> OverGame.id(i) }) { _, i ->
                            val id = OverGame.id(i)
                            MenuRowCard(i, o.shows(i), Modifier.animateItem().takesFocus(MenuRowsPick.ROUTE, id, target == id), onFocus = { at = i }) {
                                if (i == MenuItem.Resume) Sounds.error() else { put { it.toggled(i) }; Sounds.toggle() }
                            }
                        }
                    }
                    if (wide) Box(Modifier.weight(1.15f).clip(RoundedCornerShape(18.dp)).aspectRatio(4f / 3f)) { OverGameScene(o, if (o.shows(at)) at else MenuItem.Resume) }
                }
            }
        }
    }
}

@Composable
private fun RowsHints() = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    ButtonHint("L1 R1", Tx.s(R.string.bottom_ingame_move), Palette.Lavender, glyph = Glyph.Move)
    ButtonHint("A", Tx.s(R.string.settings_a_switch), Palette.Mint, glyph = Glyph.Eye)
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Peach, glyph = Glyph.Back)
}

/** A row of the menu with its picture; Resume has no switch, as it always stays. */
@Composable
private fun MenuRowCard(i: MenuItem, on: Boolean, modifier: Modifier, onFocus: () -> Unit, onClick: () -> Unit) {
    FocusCard(modifier.fillMaxWidth(), glow = Palette.Sky, shape = RoundedCornerShape(16.dp), lifts = false, onFocus = onFocus, onClick = onClick) {
        Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(menuGlyph(i), if (on) Palette.Text else Palette.Muted, Modifier.padding(end = 14.dp).size(22.dp))
            Text(menuLabel(i), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = if (on) Palette.Text else Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (i != MenuItem.Resume) { Spacer(Modifier.width(10.dp)); Toggle(on, Palette.Sky) }
        }
    }
}
