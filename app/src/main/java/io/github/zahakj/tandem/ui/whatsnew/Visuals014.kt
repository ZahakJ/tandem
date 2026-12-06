package io.github.zahakj.tandem.ui.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.ui.ButtonHint
import io.github.zahakj.tandem.ui.FitText
import io.github.zahakj.tandem.ui.Glyph
import io.github.zahakj.tandem.ui.GlyphChip
import io.github.zahakj.tandem.ui.GlyphIcon
import io.github.zahakj.tandem.ui.LeftToRight
import io.github.zahakj.tandem.ui.LiveDot
import io.github.zahakj.tandem.ui.Palette
import io.github.zahakj.tandem.ui.Pip
import io.github.zahakj.tandem.ui.fadeMask
import io.github.zahakj.tandem.ui.formatPlayTime
import io.github.zahakj.tandem.ui.onArt

/*
 * The 0.14 deck's pictures, made the way the earlier ones are (Visuals09.kt to Visuals013.kt): pieces of Tandem drawn
 * with sample data at the design size from the start side, arriving part by part and then playing on a loop; Reduce
 * motion holds each on its most telling moment. They are simplified stand-ins for the screens, not the screens. The
 * games are made up; the words are Tandem's own strings, so every language gets its own.
 */

private const val MIN14 = 60L

/** A rounded card in the theme's card colour, with a soft shadow. */
private fun Modifier.panel(corner: Dp = 16.dp, shadow: Float = 8f): Modifier =
    graphicsLayer { shape = RoundedCornerShape(corner); clip = true; shadowElevation = shadow * density }.background(Palette.Card)

/** A small tinted pill with a word in it. */
@Composable
private fun Pill(text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(if (filled) color else color.copy(alpha = 0.2f)).padding(horizontal = 7.dp, vertical = 1.dp),
    ) { FitText(text, MaterialTheme.typography.labelSmall, color = if (filled) Palette.OnAccent else color, minScale = 0.6f) }
}

/** Lines of a made-up text, drawn as soft bars. */
@Composable
private fun Lines(lines: List<Float>, modifier: Modifier = Modifier, color: Color = Palette.Text.copy(alpha = 0.42f), gap: Dp = 5.dp) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        lines.forEach { w -> Box(Modifier.fillMaxWidth(w).height(5.dp).clip(RoundedCornerShape(50)).background(color)) }
    }
}

/** A button hint on a small card, so it reads on any art. */
@Composable
private fun Hint(button: String, label: String, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(50)).background(Palette.Card.copy(alpha = 0.88f)).padding(horizontal = 6.dp, vertical = 3.dp)) {
        ButtonHint(button, label, tappable = false)
    }
}

/** A tab pill: filled in [tint] while it is the one you are on. */
@Composable
private fun TabPill(label: String, on: Boolean, tint: Color, modifier: Modifier = Modifier, live: Boolean = false) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(if (on) tint else Palette.NightDeep.copy(alpha = 0.35f)).padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (live) { LiveDot(size = 7.dp); Spacer(Modifier.width(5.dp)) }
        FitText(
            label, MaterialTheme.typography.labelMedium.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Normal),
            color = if (on) Palette.OnAccent else Palette.Text, minScale = 0.6f,
        )
    }
}

/** A tool tile of the companion: a glyph over its name, ringed while the highlight is on it. */
@Composable
private fun Tile(glyph: Glyph, label: String?, color: Color, lit: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier.height(40.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.16f))
            .then(if (lit) Modifier.border(2.dp, Palette.Text, RoundedCornerShape(12.dp)) else Modifier).padding(3.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(if (label == null) 20.dp else 15.dp)) { GlyphIcon(glyph, color) }
        if (label != null) FitText(label, MaterialTheme.typography.labelSmall, color = Palette.Text, minScale = 0.55f)
    }
}

// --- 1. The companion -------------------------------------------------------------------------------------------

/**
 * The bottom screen while a game plays: Game and Companion tabs at the top, L1 / R1 either side. Game is the game's art;
 * the Companion is the game's header (Pip, the name, the time, Close game), This game (the Monitor, captures, notes)
 * and the row of your few apps. The highlight walks a few tiles.
 */
@Composable
internal fun CompanionVisual() {
    val t = rememberLoop(7600, still = 0.6f)
    val onCompanion by remember { derivedStateOf { t.value in 0.28f..0.97f } }
    val lit by remember { derivedStateOf { when { t.value < 0.5f -> 0; t.value < 0.64f -> 1; t.value < 0.8f -> 4; else -> 8 } } }
    Box(Modifier.fillMaxSize().arrive(0).panel(18.dp)) {
        Turning(onCompanion, Modifier.fillMaxSize()) { comp ->
            if (comp) CompanionPage(lit)
            else Box(Modifier.fillMaxSize()) {
                SampleCover(4, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Palette.NightDeep.copy(alpha = 0.6f)))))
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                    Text("Moss Garden", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold).onArt(), color = Palette.Text, maxLines = 1) // tx-ok: a made-up game
                    Spacer(Modifier.height(4.dp))
                    Pill(Tx.s(R.string.screens_comp_playing, formatPlayTime(42 * MIN14)), Palette.Mint, filled = true)
                }
            }
        }
        Row(
            Modifier.align(Alignment.TopCenter).padding(top = 8.dp).arrive(1),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ButtonHint("L1", "", Palette.Peach, tappable = false)
            TabPill(Tx.s(R.string.screens_panel_game), !onCompanion, Palette.Peach)
            TabPill(Tx.s(R.string.screens_tab_companion), onCompanion, Palette.Peach)
            ButtonHint("R1", "", Palette.Peach, tappable = false)
        }
    }
}

@Composable
private fun CompanionPage(lit: Int) {
    Column(Modifier.fillMaxSize().background(Palette.Card).padding(start = 12.dp, end = 12.dp, top = 38.dp)) {
        // The game's header: Pip playing along, the name and time, Close game.
        Row(Modifier.fillMaxWidth().height(38.dp).arrive(2), verticalAlignment = Alignment.CenterVertically) {
            Pip(32.dp, mood = 1)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                FitText("Moss Garden", MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Palette.Text, minScale = 0.6f) // tx-ok: a made-up game
                FitText(Tx.s(R.string.screens_comp_playing, formatPlayTime(42 * MIN14)), MaterialTheme.typography.labelSmall, color = Palette.Muted, minScale = 0.6f)
            }
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Palette.Peach.copy(alpha = 0.18f))
                    .then(if (lit == 8) Modifier.border(2.dp, Palette.Text, RoundedCornerShape(50)) else Modifier)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(13.dp)) { GlyphIcon(Glyph.CloseWindow, Palette.Peach) }
                Spacer(Modifier.width(4.dp))
                FitText(Tx.s(R.string.screens_comp_close_game), MaterialTheme.typography.labelMedium, color = Palette.Text, minScale = 0.6f)
            }
        }
        Spacer(Modifier.height(5.dp))
        FitText(Tx.s(R.string.screens_comp_tools), MaterialTheme.typography.labelSmall, Modifier.arrive(3), color = Palette.Muted)
        Spacer(Modifier.height(3.dp))
        Row(Modifier.fillMaxWidth().arrive(3), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tile(Glyph.Gauge, "60 ${Tx.s(R.string.monitor_mini_display)}", Palette.Mint, lit == 0, Modifier.weight(1.3f)) // tx-ok: a number and its unit
            Tile(Glyph.Image, Tx.s(R.string.screens_comp_screenshot), Palette.Sky, lit == 1, Modifier.weight(1f))
            Tile(Glyph.Video, Tx.s(R.string.screens_comp_clip), Palette.Peach, lit == 2, Modifier.weight(1f))
            Tile(Glyph.Pencil, Tx.s(R.string.screens_comp_notes), Palette.Butter, lit == 3, Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        FitText(Tx.s(R.string.screens_comp_apps), MaterialTheme.typography.labelSmall, Modifier.arrive(4), color = Palette.Muted)
        Spacer(Modifier.height(3.dp))
        Row(Modifier.fillMaxWidth().arrive(4), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tile(Glyph.Globe, null, Palette.Sky, lit == 4, Modifier.weight(1f))
            Tile(Glyph.Bubble, null, Palette.Lavender, lit == 5, Modifier.weight(1f))
            Tile(Glyph.Music, null, Palette.Mint, lit == 6, Modifier.weight(1f))
            Tile(Glyph.Plus, Tx.s(R.string.screens_comp_choose), Palette.Butter, lit == 7, Modifier.weight(1.3f))
        }
    }
}

// --- 2. The middle button ---------------------------------------------------------------------------------------

/**
 * A Thor's bottom half: a press of the middle button swaps the game's bottom screen and the companion, a hold turns
 * the screen dark, a press brings it back. Beside it the Monitor: an emulator showing each picture twice presents 60,
 * the game makes 30, and 30 is what it reads, for every emulator.
 */
@Composable
internal fun MiddleVisual() {
    val t = rememberLoop(8400, still = 0.3f)
    // 0: the game's screen, 1: the companion, 2: dark.
    val view by remember { derivedStateOf { when { t.value < 0.18f -> 0; t.value < 0.42f -> 1; t.value < 0.66f -> 0; t.value < 0.92f -> 2; else -> 0 } } }
    val down by remember { derivedStateOf { t.value in 0.17f..0.19f || t.value in 0.41f..0.43f || t.value in 0.58f..0.66f || t.value in 0.91f..0.93f } }
    val held by remember { derivedStateOf { t.value in 0.58f..0.92f } }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.offset(10.dp, 10.dp).size(196.dp, 212.dp).arrive(0).panel(22.dp, shadow = 10f).background(Palette.CardHigh)) {
            // A physical thing: the same way round in every language.
            LeftToRight {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.offset(14.dp, 14.dp).size(168.dp, 126.dp).clip(RoundedCornerShape(8.dp)).background(Palette.NightDeep)) {
                        Turning(view == 1, Modifier.fillMaxSize()) { comp ->
                            if (comp) {
                                Column(Modifier.fillMaxSize().background(Palette.Card).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Pip(22.dp, mood = 1, bounce = false)
                                        Spacer(Modifier.width(6.dp))
                                        FitText(Tx.s(R.string.screens_tab_companion), MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Palette.Text, minScale = 0.6f)
                                    }
                                    for (row in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        for (k in 0..3) Box(Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(8.dp)).background(Palette.accents[(row * 4 + k) % Palette.accents.size].copy(alpha = 0.25f)))
                                    }
                                }
                            } else SampleCover(6, Modifier.fillMaxSize())
                        }
                        // Dark: a hold covers the screen.
                        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (view == 2) 0.94f else 0f }.background(Color.Black))
                    }
                    // The middle button, under the screen, ringed while it is down.
                    Box(
                        Modifier.offset(80.dp, 156.dp).size(36.dp, 12.dp).clip(RoundedCornerShape(50))
                            .background(if (down) Palette.Mint else Palette.Muted)
                            .then(if (down) Modifier.border(2.dp, Palette.Text, RoundedCornerShape(50)) else Modifier),
                    )
                    Box(Modifier.offset(26.dp, 150.dp).size(24.dp).clip(CircleShape).background(Palette.Muted.copy(alpha = 0.5f)))
                    Box(Modifier.offset(146.dp, 150.dp).size(24.dp).clip(CircleShape).background(Palette.Muted.copy(alpha = 0.5f)))
                }
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).arrive(1)) {
                Pill(Tx.s(if (held) R.string.monitor_gesture_hold else R.string.monitor_gesture_press), Palette.Mint)
            }
        }
        // The Monitor: the game's real frames.
        Column(Modifier.offset(216.dp, 10.dp).size(134.dp, 212.dp).arrive(2).panel(16.dp).padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphChip(Glyph.Gauge, Palette.Mint, size = 20.dp, round = true)
                Spacer(Modifier.width(5.dp))
                FitText(Tx.s(R.string.monitor_game_fps), MaterialTheme.typography.labelMedium, color = Palette.Text, minScale = 0.6f)
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text("30", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Text, maxLines = 1) // tx-ok: a number
                Spacer(Modifier.width(5.dp))
                Column(Modifier.padding(bottom = 6.dp)) {
                    FitText(Tx.s(R.string.monitor_target, "30"), MaterialTheme.typography.labelSmall, color = Palette.Muted, minScale = 0.6f)
                    Text(
                        "60 ${Tx.s(R.string.monitor_mini_display)}", style = MaterialTheme.typography.labelSmall.copy(textDecoration = TextDecoration.LineThrough), // tx-ok: a number and its unit
                        color = Palette.Muted, maxLines = 1,
                    )
                }
            }
            // The frames on screen: each picture twice, the repeat caught and faded.
            Row(Modifier.fillMaxWidth().arrive(3), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (f in 0 until 8) {
                    Box(Modifier.weight(1f).height(18.dp).graphicsLayer { alpha = if (f % 2 == 1) 0.3f else 1f }.clip(RoundedCornerShape(3.dp))) {
                        SampleCover(f / 2 + 2, Modifier.fillMaxSize())
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            // Every emulator is timed now.
            Column(Modifier.arrive(4), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Peanuts+", "Bachata", "GameNative", "RetroArch").forEach { emu -> // tx-ok: emulators' names
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(Palette.Mint))
                        Spacer(Modifier.width(6.dp))
                        FitText(emu, MaterialTheme.typography.labelMedium, color = Palette.Text, minScale = 0.6f)
                    }
                }
            }
        }
    }
}

// --- 3. The Handbook --------------------------------------------------------------------------------------------

/**
 * Settings › Controls with Swap A and B highlighted, and Y for Learn more; then the Handbook open on that row of Every
 * setting, lit for a moment, its contents at the side.
 */
@Composable
internal fun HandbookVisual() {
    val t = rememberLoop(8000, still = 0.72f)
    val reading by remember { derivedStateOf { t.value in 0.42f..0.98f } }
    val rows = listOf(
        Glyph.SwapAB to R.string.look_controls_swap_ab, Glyph.SwapXY to R.string.look_controls_swap_xy, Glyph.Rebind to R.string.look_controls_rebind,
    )
    Box(Modifier.fillMaxSize().arrive(0).panel(18.dp)) {
        Turning(reading, Modifier.fillMaxSize()) { book ->
            if (!book) {
                Column(Modifier.fillMaxSize().background(Palette.Card).padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(Tx.s(R.string.settings_page_controls), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Text, maxLines = 1)
                    Spacer(Modifier.height(8.dp))
                    rows.forEachIndexed { i, (g, s) ->
                        Row(
                            Modifier.fillMaxWidth().height(36.dp).arrive(1 + i)
                                .then(if (i == 0) Modifier.clip(RoundedCornerShape(50)).background(Palette.Lavender.copy(alpha = 0.2f)).border(2.dp, Palette.Lavender, RoundedCornerShape(50)) else Modifier)
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlyphChip(g, Palette.Lavender, size = 24.dp, round = true)
                            Spacer(Modifier.width(8.dp))
                            FitText(Tx.s(s), MaterialTheme.typography.titleSmall, Modifier.weight(1f), color = Palette.Text, minScale = 0.6f)
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxSize().background(Palette.Card)) {
                    // The side: the Handbook's name and the page's contents, the part you're in lit.
                    Column(Modifier.width(104.dp).fillMaxHeight().background(Palette.CardHigh).padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlyphChip(Glyph.Handbook, Palette.Lavender, size = 22.dp, round = true)
                            Spacer(Modifier.width(5.dp))
                            FitText(Tx.s(R.string.handbook_title), MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Palette.Text, minScale = 0.6f)
                        }
                        listOf(0.8f, 0.6f, 0.9f, 0.7f, 0.5f).forEachIndexed { i, w ->
                            Box(Modifier.fillMaxWidth(w).height(6.dp).clip(RoundedCornerShape(50)).background(if (i == 2) Palette.Lavender else Palette.Muted.copy(alpha = 0.4f)))
                        }
                    }
                    // The page, on the setting's own row, lit for a moment.
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(Tx.s(R.string.settings_page_controls), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Text, maxLines = 1)
                        Spacer(Modifier.height(4.dp))
                        Lines(listOf(1f, 0.7f), gap = 4.dp)
                        Spacer(Modifier.height(8.dp))
                        rows.forEachIndexed { i, (_, s) ->
                            Row(
                                Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(6.dp))
                                    .background(if (i == 0) Palette.Lavender.copy(alpha = 0.28f * (1f - seg(t.value, 0.88f, 0.98f))) else Color.Transparent)
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FitText(Tx.s(s), MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), Modifier.width(88.dp), color = Palette.Text, minScale = 0.55f)
                                Spacer(Modifier.width(8.dp))
                                Lines(listOf(1f, 0.6f), Modifier.weight(1f), gap = 3.dp)
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Muted.copy(alpha = 0.25f)))
                        }
                    }
                }
            }
        }
        Hint(
            if (reading) "B" else "Y", Tx.s(if (reading) R.string.common_back else R.string.handbook_learn_more), // tx-ok: buttons' names
            Modifier.align(Alignment.BottomEnd).padding(10.dp).arrive(4),
        )
    }
}

// --- 4. A game still running on Console --------------------------------------------------------------------------

/**
 * Console coming back to a game left running: its card first on Continue with a live dot, the hero saying Playing now
 * with the time counting, and A Resume and Y Close game in it. Y once turns Close into Again to close, a line running
 * out under it; nothing more, and it goes back.
 */
@Composable
internal fun ConsoleRunningVisual() {
    val t = rememberLoop(8000, still = 0.3f)
    val secs by remember { derivedStateOf { 42 * 60 + 7 + (t.value * 8).toInt() } }
    val armed by remember { derivedStateOf { t.value in 0.58f..0.84f } }
    Box(Modifier.fillMaxSize().arrive(0).panel(18.dp)) {
        SampleCover(5, Modifier.fillMaxSize().fadeMask(0f to 0.9f, 0.65f to 0.45f, 1f to 0.1f))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.NightDeep.copy(alpha = 0.2f), Palette.NightDeep.copy(alpha = 0.6f)))))
        Row(Modifier.offset(12.dp, 10.dp).arrive(1), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TabPill(Tx.s(R.string.look_home_rows_continue), true, Palette.Sky, live = true)
            TabPill(Tx.s(R.string.look_home_rows_systems), false, Palette.Sky)
            TabPill(Tx.s(R.string.look_home_rows_collections), false, Palette.Sky)
        }
        Row(Modifier.offset(16.dp, 44.dp).width(328.dp).arrive(2)) {
            Box(Modifier.size(70.dp, 98.dp).graphicsLayer { shadowElevation = 8f * density; clip = true; shape = RoundedCornerShape(10.dp) }) {
                SampleCover(5, Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                FitText("Moss Garden", MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold).onArt(), color = Palette.Text, minScale = 0.6f) // tx-ok: a made-up game
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiveDot()
                    Spacer(Modifier.width(6.dp))
                    Text(Tx.s(R.string.home_live_now), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold).onArt(), color = Palette.Text, maxLines = 1)
                    Spacer(Modifier.width(6.dp))
                    // The time open, counting; digits read left to right in every language.
                    LeftToRight {
                        Text(
                            "0:${(secs / 60 % 60).toString().padStart(2, '0')}:${(secs % 60).toString().padStart(2, '0')}", // tx-ok: a time
                            style = MaterialTheme.typography.labelLarge.onArt(), color = Palette.Mint, maxLines = 1,
                        )
                    }
                }
                FitText("RetroArch", MaterialTheme.typography.labelMedium.onArt(), color = Palette.Text.copy(alpha = 0.8f), minScale = 0.6f) // tx-ok: an emulator's name
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Hint("A", Tx.s(R.string.home_running_hint_resume), Modifier.arrive(3)) // tx-ok: a button's name
                    Column(Modifier.arrive(4), horizontalAlignment = Alignment.CenterHorizontally) {
                        Hint("Y", Tx.s(if (armed) R.string.home_live_close_armed else R.string.menus_game_close)) // tx-ok: a button's name
                        // The line that runs out while it asks.
                        Box(Modifier.padding(top = 3.dp).width(60.dp).height(3.dp)) {
                            if (armed) Box(Modifier.fillMaxWidth(1f - seg(t.value, 0.58f, 0.84f)).height(3.dp).clip(RoundedCornerShape(50)).background(Palette.Peach))
                        }
                    }
                }
            }
        }
        Row(Modifier.offset(16.dp, 160.dp).arrive(5), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            for (j in 0 until 5) {
                Box(
                    Modifier.size(42.dp, 56.dp)
                        .then(if (j == 0) Modifier.graphicsLayer { scaleX = 1.1f; scaleY = 1.1f }.border(2.dp, Palette.Text, RoundedCornerShape(8.dp)) else Modifier)
                        .clip(RoundedCornerShape(8.dp)),
                ) {
                    SampleCover(5 + j * 3, Modifier.fillMaxSize())
                    if (j == 0) LiveDot(Modifier.align(Alignment.TopEnd).padding(4.dp))
                }
            }
        }
    }
}

// --- 5. Long stories --------------------------------------------------------------------------------------------

/**
 * A game's story longer than its box: resting on it, the story slides slowly to its end, waits and comes back; Read
 * more sits at the end of the box, and R3 opens the whole story in a reader.
 */
@Composable
internal fun StoryVisual() {
    val t = rememberLoop(9000, still = 0.4f)
    val reading by remember { derivedStateOf { t.value in 0.62f..0.96f } }
    val story = listOf(1f, 0.92f, 0.97f, 0.85f, 0.95f, 0.9f, 0.7f, 0.96f, 0.88f, 0.55f)
    Box(Modifier.fillMaxSize().arrive(0).panel(18.dp)) {
        SampleCover(2, Modifier.fillMaxSize().fadeMask(0f to 0.85f, 0.7f to 0.4f, 1f to 0.1f))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.NightDeep.copy(alpha = 0.25f), Palette.NightDeep.copy(alpha = 0.65f)))))
        Column(Modifier.offset(16.dp, 16.dp).width(232.dp)) {
            Text("Lantern Isle", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold).onArt(), color = Palette.Text, maxLines = 1, modifier = Modifier.arrive(1)) // tx-ok: a made-up game
            Spacer(Modifier.height(4.dp))
            Row(Modifier.arrive(2), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Pill("1998", Palette.Butter, filled = true) // tx-ok: a year
                Pill(Tx.s(R.string.home_carousel_players, "2"), Palette.Mint, filled = true)
            }
            Spacer(Modifier.height(10.dp))
            // The story's box: the lines slide up to their end, wait, and come back to the top.
            Box(Modifier.fillMaxWidth().height(62.dp).arrive(3).clipToBounds()) {
                Lines(
                    story, Modifier.fillMaxWidth().graphicsLayer {
                        val v = t.value
                        val p = if (v < 0.55f) seg(v, 0.12f, 0.45f) else 1f - seg(v, 0.55f, 0.6f)
                        translationY = -p * 36.dp.toPx()
                    },
                    Palette.Text.copy(alpha = 0.75f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Hint("R3", Tx.s(R.string.home_story_read), Modifier.arrive(4)) // tx-ok: a button's name
        }
        Box(
            Modifier.offset(264.dp, 22.dp).size(80.dp, 110.dp).arrive(2)
                .graphicsLayer { shadowElevation = 8f * density; clip = true; shape = RoundedCornerShape(10.dp) },
        ) { SampleCover(2, Modifier.fillMaxSize()) }
        Row(Modifier.offset(16.dp, 172.dp).arrive(5), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            for (j in 0 until 6) {
                Box(
                    Modifier.size(38.dp, 48.dp)
                        .then(if (j == 0) Modifier.border(2.dp, Palette.Text, RoundedCornerShape(8.dp)) else Modifier)
                        .clip(RoundedCornerShape(8.dp)),
                ) { SampleCover(2 + j * 3, Modifier.fillMaxSize()) }
            }
        }
        // The reader: the whole story, over everything.
        Column(
            Modifier.align(Alignment.Center).size(260.dp, 196.dp)
                .graphicsLayer {
                    val p = if (reading) seg(t.value, 0.62f, 0.68f) else 0f
                    alpha = p; translationY = (1f - p) * 10.dp.toPx()
                    shadowElevation = 14f * density; shape = RoundedCornerShape(16.dp); clip = true
                }
                .background(Palette.Card).padding(14.dp),
        ) {
            Text("Lantern Isle", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Text, maxLines = 1) // tx-ok: a made-up game
            Spacer(Modifier.height(8.dp))
            Lines(story + listOf(0.9f, 0.8f, 0.4f), Modifier.weight(1f), gap = 5.dp)
            Hint("B", Tx.s(R.string.common_back), Modifier.align(Alignment.End)) // tx-ok: a button's name
        }
    }
}

// --- 6. Art, one place ------------------------------------------------------------------------------------------

/**
 * Edit game › Art: On the screens, the top screen and the bottom screen as they look, each with who chose its
 * picture; beside it All art. The highlight walks the pictures, A shows one on the bottom screen, and it is yours.
 */
@Composable
internal fun ScreenArtVisual() {
    val t = rememberLoop(8000, still = 0.85f)
    val at by remember { derivedStateOf { when { t.value < 0.2f -> 0; t.value < 0.35f -> 1; t.value < 0.5f -> 4; else -> 5 } } }
    val picked by remember { derivedStateOf { t.value in 0.62f..0.98f } }
    val pics = listOf(3, 7, 9, 11, 2, 6)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.offset(10.dp, 10.dp).size(150.dp, 212.dp).arrive(0).panel(16.dp).padding(horizontal = 10.dp, vertical = 8.dp)) {
            FitText(
                "⁨${Tx.s(R.string.library_gedit_heading)}⁩ › ⁨${Tx.s(R.string.library_gedit_art)}⁩", // tx-ok: a crumb of two names
                MaterialTheme.typography.labelSmall, color = Palette.Muted, minScale = 0.6f,
            )
            FitText(Tx.s(R.string.library_gedit_on_screens), MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Palette.Text, minScale = 0.6f)
            Spacer(Modifier.height(6.dp))
            @Composable
            fun Screen(label: Int, k: Int, w: Dp, h: Dp, yours: Boolean, editing: Boolean, i: Int) {
                Column(Modifier.arrive(1 + i)) {
                    Box(
                        Modifier.size(w, h).clip(RoundedCornerShape(6.dp))
                            .then(if (editing) Modifier.border(2.dp, Palette.Peach, RoundedCornerShape(6.dp)) else Modifier),
                    ) {
                        Turning(k, Modifier.fillMaxSize()) { SampleCover(it, Modifier.fillMaxSize()) }
                        Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(16.dp).clip(CircleShape).background(Palette.Card.copy(alpha = 0.92f)).padding(2.dp)) {
                            GlyphIcon(if (yours) Glyph.Pin else Glyph.Pip, if (yours) Palette.Peach else Palette.Mint)
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    FitText(
                        "⁨${Tx.s(label)}⁩ · ⁨${Tx.s(if (yours) R.string.library_screenart_yours else R.string.library_screenart_tandem)}⁩", // tx-ok: two names
                        MaterialTheme.typography.labelSmall, color = Palette.Text, minScale = 0.55f,
                    )
                }
            }
            Screen(R.string.library_screenart_top, 3, 116.dp, 52.dp, yours = false, editing = false, i = 0)
            Spacer(Modifier.height(6.dp))
            Screen(R.string.library_screenart_bottom, if (picked) pics[5] else 3, 80.dp, 60.dp, yours = picked, editing = true, i = 1)
        }
        Column(Modifier.offset(170.dp, 10.dp).size(180.dp, 212.dp).arrive(3).panel(16.dp).padding(horizontal = 10.dp, vertical = 8.dp)) {
            FitText(Tx.s(R.string.library_screenart_all, pics.size), MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Palette.Text, minScale = 0.6f)
            Spacer(Modifier.height(6.dp))
            for (r in 0..1) {
                Row(Modifier.arrive(4 + r), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (c in 0..2) {
                        val i = r * 3 + c
                        val on = i == at
                        Box(
                            Modifier.weight(1f).height(58.dp)
                                .graphicsLayer { val s = if (on) 1.06f else 1f; scaleX = s; scaleY = s }
                                .then(if (on) Modifier.border(2.dp, Palette.Text, RoundedCornerShape(8.dp)) else Modifier)
                                .clip(RoundedCornerShape(8.dp)),
                        ) {
                            SampleCover(pics[i], Modifier.fillMaxSize())
                            if (i == 0 && !picked) Box(Modifier.align(Alignment.TopEnd).padding(2.dp).size(14.dp).clip(CircleShape).background(Palette.Card.copy(alpha = 0.92f)).padding(2.dp)) {
                                GlyphIcon(Glyph.Pip, Palette.Mint)
                            }
                            if (i == 5 && picked) Box(Modifier.align(Alignment.TopEnd).padding(2.dp).size(14.dp).clip(CircleShape).background(Palette.Card.copy(alpha = 0.92f)).padding(2.dp)) {
                                GlyphIcon(Glyph.Pin, Palette.Peach)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.arrive(6)) { ButtonHint("A", Tx.s(R.string.library_screenart_use_here), tappable = false) }
        }
    }
}

// --- 7. PS4 -----------------------------------------------------------------------------------------------------

/**
 * The PS4 system: a game is a one-line shortcut file holding its title ID, its kind picking the app (Bachata S4, or a
 * port that plays its one game). The file turns into the game, with its details found on ScreenScraper.
 */
@Composable
internal fun Ps4Visual() {
    val t = rememberLoop(7600, still = 0.8f)
    val found by remember { derivedStateOf { t.value in 0.38f..0.98f } }
    val color = Palette.forName("ps4")
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.offset(10.dp, 10.dp).size(150.dp, 212.dp).arrive(0).panel(16.dp).padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(color), contentAlignment = Alignment.Center) {
                    Text("PS4", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black), color = Palette.OnAccent, maxLines = 1) // tx-ok: a system's name
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    FitText("PlayStation 4", MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Palette.Text, minScale = 0.55f) // tx-ok: a system's name
                    FitText(Tx.p(R.plurals.home_games_count, 3), MaterialTheme.typography.labelSmall, color = Palette.Muted, minScale = 0.6f)
                }
            }
            Spacer(Modifier.height(12.dp))
            // Each kind of file and the app it opens in; file names and apps read left to right.
            LeftToRight {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(".ps4" to "Bachata S4", ".gr2port" to "GR2port", ".bbport" to "Bloodborne port").forEachIndexed { i, (ext, app) -> // tx-ok: file kinds and apps' names
                        Column(Modifier.arrive(1 + i)) {
                            Pill(ext, color, filled = i == 0)
                            Spacer(Modifier.height(2.dp))
                            FitText(app, MaterialTheme.typography.labelMedium, color = Palette.Text, minScale = 0.6f)
                        }
                    }
                }
            }
        }
        Box(Modifier.offset(170.dp, 10.dp).size(180.dp, 212.dp).arrive(4).panel(16.dp)) {
            Turning(found, Modifier.fillMaxSize()) { yes ->
                if (!yes) {
                    // The shortcut file: one line, the title ID.
                    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.Center) {
                        GlyphChip(Glyph.Disc, color, size = 30.dp, round = true)
                        Spacer(Modifier.height(8.dp))
                        LeftToRight {
                            Column {
                                Text("Moon Hop.ps4", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Palette.Text, maxLines = 1) // tx-ok: a made-up file
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "[ps4_title_id] CUSA12345", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), // tx-ok: a file's line
                                    color = Palette.Muted, maxLines = 1,
                                )
                            }
                        }
                    }
                } else {
                    // The game, with its details from ScreenScraper.
                    Column(Modifier.fillMaxSize()) {
                        SampleCover(8, Modifier.fillMaxWidth().height(78.dp).clipToBounds().fadeMask(0f to 1f, 0.7f to 1f, 1f to 0.3f))
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            FitText("Moon Hop", MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Text, minScale = 0.6f) // tx-ok: a made-up game
                            Spacer(Modifier.height(3.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Pill("PS4", color, filled = true) // tx-ok: a system's name
                                Pill("2017", Palette.Butter) // tx-ok: a year
                                Pill(Tx.s(R.string.home_carousel_players, "2"), Palette.Mint)
                            }
                            Spacer(Modifier.height(7.dp))
                            Lines(listOf(1f, 0.9f, 0.6f), gap = 4.dp)
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(14.dp)) { GlyphIcon(Glyph.FetchArt, Palette.Sky) }
                                Spacer(Modifier.width(4.dp))
                                FitText("ScreenScraper", MaterialTheme.typography.labelSmall, color = Palette.Sky, minScale = 0.6f) // tx-ok: a source's name
                            }
                        }
                    }
                }
            }
        }
    }
}
