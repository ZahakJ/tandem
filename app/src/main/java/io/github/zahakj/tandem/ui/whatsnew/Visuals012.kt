package io.github.zahakj.tandem.ui.whatsnew

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.monitor.PipFace
import io.github.zahakj.tandem.ui.FitText
import io.github.zahakj.tandem.ui.Glyph
import io.github.zahakj.tandem.ui.GlyphChip
import io.github.zahakj.tandem.ui.ChargeBolt
import io.github.zahakj.tandem.ui.GlyphIcon
import io.github.zahakj.tandem.ui.MonitorPip
import io.github.zahakj.tandem.ui.Palette
import io.github.zahakj.tandem.ui.Pip
import io.github.zahakj.tandem.ui.WifiFan
import io.github.zahakj.tandem.ui.mirroredInRtl
import io.github.zahakj.tandem.ui.size
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/*
 * The 0.12 deck's pictures, made the way the earlier ones are (Visuals09.kt to Visuals011.kt): live pieces of Tandem
 * with sample data, laid out at the design size from the start side, arriving part by part and then playing on a
 * loop; Reduce motion holds each on its most telling moment. The numbers, networks, files and games are made up; the
 * words are Tandem's own strings, so every language gets its own.
 */

private const val GB = 1024L * 1024 * 1024
private const val MB = 1024L * 1024

/** A rounded card in the theme's card colour, with a soft shadow. */
private fun Modifier.card(corner: Dp = 16.dp, shadow: Float = 8f): Modifier =
    graphicsLayer { shape = RoundedCornerShape(corner); clip = true; shadowElevation = shadow * density }.background(Palette.Card)

/** A small tinted pill with a word in it, as the rows' state chips. */
@Composable
private fun Chip(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.2f)).padding(horizontal = 7.dp, vertical = 1.dp)) {
        FitText(text, MaterialTheme.typography.labelSmall, color = color, minScale = 0.7f)
    }
}

// --- 1. Tandem Monitor ------------------------------------------------------------------------------------------

/**
 * The middle button's monitor page, as on the bottom screen: the game's cover and title with its live and warmth chips,
 * Pip in the corner, the frame rate against its target, the frame times, the refresh, performance and fan chips, and
 * the bar (Controls, Screens, Tandem, Close game). The handheld warms up mid-loop: the fan climbs, the rate slips
 * behind and Pip starts to sweat, then it all settles again.
 */
@Composable
internal fun MonitorVisual() {
    val t = rememberLoop(6400, still = 0.3f)
    val warm by remember { derivedStateOf { t.value in 0.55f..0.9f } }
    // Most frames 33 ms (30 fps on 60 Hz), a few held a refresh longer.
    val frames = remember { val r = Random(7); FloatArray(48) { if (r.nextFloat() < 0.12f) 50f else 33.3f } }
    Column(Modifier.offset(12.dp, 10.dp).size(336.dp, 212.dp).arrive(0).card(18.dp).padding(horizontal = 10.dp, vertical = 9.dp)) {
        // The game, its chips, and Pip in the corner.
        Row(Modifier.fillMaxWidth().height(40.dp).arrive(1), verticalAlignment = Alignment.CenterVertically) {
            SampleCover(3, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                FitText("Lantern Isle", MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Palette.Text) // tx-ok: a made-up game
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Chip(Tx.s(R.string.monitor_hub_live), Palette.Mint)
                    Chip(Tx.s(if (warm) R.string.monitor_hub_warm else R.string.monitor_hub_cool), if (warm) Palette.Butter else Palette.Sky)
                }
            }
            MonitorPip(if (warm) PipFace.Warm else PipFace.Happy, 40.dp)
        }
        Spacer(Modifier.height(4.dp))
        // The frame rate against its target, and whether it keeps pace.
        Row(Modifier.fillMaxWidth().height(42.dp).arrive(2), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (warm) "27" else "30", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold), // tx-ok: a number
                color = Palette.Text, maxLines = 1,
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                FitText(Tx.s(R.string.monitor_target, "30"), MaterialTheme.typography.labelLarge, color = Palette.Muted)
                FitText(Tx.s(R.string.monitor_display_fps), MaterialTheme.typography.labelSmall, color = Palette.Muted, minScale = 0.6f)
            }
            Chip(Tx.s(if (warm) R.string.monitor_hub_behind else R.string.monitor_hub_on_pace), if (warm) Palette.Butter else Palette.Mint)
        }
        // Frame times coming in from the end side, the target dashed.
        Canvas(Modifier.fillMaxWidth().height(28.dp).arrive(3).clipToBounds().mirroredInRtl()) {
            val n = 36
            val w = size.width / n
            val shift = t.value * frames.size * 2
            val base = shift.toInt()
            val frac = shift - base
            val gap = 1.5.dp.toPx()
            for (k in 0..n) {
                val ms = frames[(base + k) % frames.size]
                val h = size.height * (ms / 60f).coerceAtMost(1f)
                val x = (k - frac) * w
                drawRoundRect(
                    if (ms > 40f) Palette.Peach else Palette.Mint.copy(alpha = 0.8f),
                    Offset(x + gap / 2, size.height - h), Size(w - gap, h), CornerRadius(2.dp.toPx()),
                )
            }
            val y = size.height * (1f - 33.3f / 60f)
            drawLine(Palette.Text.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        }
        Spacer(Modifier.height(6.dp))
        // Refresh rate, performance and fan: outlined chips with the cycle mark A turns. The fan reads its live %.
        val fanPct = if (warm) 38 + (18 * seg(t.value, 0.55f, 0.7f)).toInt() else 38
        val chips = listOf(
            Tx.s(R.string.monitor_hub_refresh) to Tx.s(R.string.monitor_hz, 60),
            Tx.s(R.string.monitor_hub_perf) to Tx.s(R.string.monitor_hub_perf_high),
            Tx.s(R.string.monitor_hub_fan) to "⁨${Tx.s(R.string.play_perf_fan_smart)} · ${Tx.s(R.string.common_percent, fanPct)}⁩", // tx-ok: a joiner
        )
        Row(Modifier.fillMaxWidth().height(34.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            chips.forEachIndexed { i, (label, value) ->
                val shape = RoundedCornerShape(50)
                Row(
                    Modifier.weight(1f).fillMaxHeight().arrive(4 + i).clip(shape).background(Palette.Text.copy(alpha = 0.06f))
                        .border(1.dp, if (i == 2 && warm) Palette.Accent else Palette.Text.copy(alpha = 0.16f), shape)
                        .padding(start = 10.dp, end = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        FitText(label, MaterialTheme.typography.labelSmall, color = Palette.Muted, minScale = 0.6f)
                        FitText(value, MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = Palette.Text, minScale = 0.6f)
                    }
                    Box(Modifier.size(11.dp)) { GlyphIcon(Glyph.Refresh, Palette.Accent) }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        // The bar.
        val bar = listOf(
            Glyph.Sliders to R.string.monitor_hub_controls, Glyph.Screens to R.string.monitor_hub_screens,
            Glyph.Home to R.string.monitor_hub_to_tandem, Glyph.CloseWindow to R.string.monitor_hub_close_game,
        )
        Row(Modifier.fillMaxWidth().height(26.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            bar.forEachIndexed { i, (g, label) ->
                Row(
                    Modifier.weight(1f).fillMaxHeight().arrive(7 + i).clip(RoundedCornerShape(50)).background(Palette.Text.copy(alpha = 0.05f))
                        .padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.size(12.dp)) { GlyphIcon(g, Palette.Muted) }
                    Spacer(Modifier.width(4.dp))
                    FitText(Tx.s(label), MaterialTheme.typography.labelSmall, color = Palette.Text, minScale = 0.55f)
                }
            }
        }
    }
}

// --- 2. The System app ------------------------------------------------------------------------------------------

/** Memory as a ring that fills to what is in use, with the apps that hold it; storage as one bar split by kind. */
@Composable
internal fun SystemVisual() {
    val t = rememberLoop(5600, still = 0.7f)
    Box(Modifier.fillMaxSize()) {
        // Memory.
        Column(Modifier.offset(12.dp, 12.dp).size(164.dp, 208.dp).arrive(0).card(18.dp).padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphChip(Glyph.Memory, Palette.Lavender, size = 24.dp, round = true)
                Spacer(Modifier.width(6.dp))
                FitText(Tx.s(R.string.system_tab_memory), MaterialTheme.typography.titleSmall, color = Palette.Text)
            }
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(72.dp)) {
                    val stroke = 9.dp.toPx()
                    val inset = stroke / 2
                    val box = Size(size.width - stroke, size.height - stroke)
                    drawArc(Palette.Muted.copy(alpha = 0.2f), 0f, 360f, false, Offset(inset, inset), box, style = Stroke(stroke))
                    // In use: rises, then eases back as a background app is closed.
                    val used = 0.68f * seg(t.value, 0.05f, 0.3f) - 0.14f * seg(t.value, 0.55f, 0.7f) * (1f - seg(t.value, 0.95f, 1f))
                    drawArc(Palette.Lavender, -90f, 360f * used, false, Offset(inset, inset), box, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FitText(size(42L * GB / 10), MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), Modifier.width(60.dp), color = Palette.Text)
                    FitText(Tx.s(R.string.system_disk_free_short), MaterialTheme.typography.labelSmall, color = Palette.Muted)
                }
            }
            Spacer(Modifier.height(6.dp))
            val apps = listOf(
                Triple(Glyph.Gamepad, Tx.s(R.string.system_mem_kind_game), size(19L * GB / 10)),
                Triple(Glyph.Cartridge, Tx.s(R.string.system_mem_kind_emulator), size(820L * MB)),
                Triple(Glyph.Robot, Tx.s(R.string.system_mem_android), size(31L * GB / 10)),
            )
            apps.forEachIndexed { i, (g, name, mb) ->
                Row(Modifier.height(24.dp).arrive(3 + i), verticalAlignment = Alignment.CenterVertically) {
                    GlyphChip(g, Palette.Lavender, size = 20.dp, round = true)
                    Spacer(Modifier.width(6.dp))
                    FitText(name, MaterialTheme.typography.labelMedium, Modifier.weight(1f), color = Palette.Text, minScale = 0.65f)
                    Spacer(Modifier.width(4.dp))
                    FitText(mb, MaterialTheme.typography.labelSmall, color = Palette.Muted)
                }
            }
        }
        // Storage.
        val parts = listOf(
            Triple(R.string.system_disk_kind_games, 0.46f, Palette.Mint) to 104L * GB,
            Triple(R.string.system_disk_kind_media, 0.12f, Palette.Peach) to 27L * GB,
            Triple(R.string.system_disk_kind_emulators, 0.1f, Palette.Sky) to 22L * GB,
            Triple(R.string.system_disk_kind_apps, 0.08f, Palette.Butter) to 18L * GB,
        )
        Column(Modifier.offset(184.dp, 12.dp).size(164.dp, 208.dp).arrive(1).card(18.dp).padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphChip(Glyph.Drive, Palette.Mint, size = 24.dp, round = true)
                Spacer(Modifier.width(6.dp))
                FitText(Tx.s(R.string.system_tab_storage), MaterialTheme.typography.titleSmall, color = Palette.Text)
            }
            Spacer(Modifier.height(12.dp))
            Canvas(Modifier.fillMaxWidth().height(16.dp).mirroredInRtl()) {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(Palette.Muted.copy(alpha = 0.2f), cornerRadius = r)
                val grow = seg(t.value, 0.08f, 0.4f)
                var x = 0f
                parts.forEach { (p, _) ->
                    val w = size.width * p.second * grow
                    drawRoundRect(p.third, Offset(x, 0f), Size((w - 2.dp.toPx()).coerceAtLeast(0f), size.height), r)
                    x += w
                }
            }
            Spacer(Modifier.height(10.dp))
            parts.forEachIndexed { i, (p, bytes) ->
                Row(Modifier.height(22.dp).arrive(3 + i), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(p.third))
                    Spacer(Modifier.width(7.dp))
                    FitText(Tx.s(p.first), MaterialTheme.typography.labelMedium, Modifier.weight(1f), color = Palette.Text, minScale = 0.65f)
                    Spacer(Modifier.width(4.dp))
                    FitText(size(bytes), MaterialTheme.typography.labelSmall, color = Palette.Muted)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.arrive(8), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Palette.Muted.copy(alpha = 0.4f)))
                Spacer(Modifier.width(7.dp))
                FitText(Tx.s(R.string.system_disk_free_part), MaterialTheme.typography.labelMedium, Modifier.weight(1f), color = Palette.Muted)
                FitText(size(53L * GB), MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Palette.Text)
            }
        }
    }
}

// --- 3. Wi-Fi and Bluetooth at a glance --------------------------------------------------------------------------

/**
 * The quick panel's tiles and the status pill: Wi-Fi green, connected; Bluetooth grey until a controller connects,
 * then green with its battery. Beside them the Wi-Fi list with its search and Sort & filter, strongest first.
 */
@Composable
internal fun RadiosVisual() {
    val t = rememberLoop(5600, still = 0.45f)
    val linked by remember { derivedStateOf { t.value in 0.38f..0.97f } }
    val on = Palette.Mint
    val idle = Palette.Muted
    Box(Modifier.fillMaxSize()) {
        // The two tiles.
        @Composable
        fun Tile(y: Int, i: Int, lit: Boolean, label: String, sub: String, icon: @Composable (Color) -> Unit) {
            Row(
                Modifier.offset(12.dp, y.dp).size(156.dp, 58.dp).arrive(i).card(16.dp)
                    .background(if (lit) on.copy(alpha = 0.22f) else Color.Transparent)
                    .then(if (lit) Modifier.border(1.5.dp, on.copy(alpha = 0.7f), RoundedCornerShape(16.dp)) else Modifier)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(24.dp)) { icon(if (lit) on else idle) }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    FitText(label, MaterialTheme.typography.titleSmall, color = Palette.Text)
                    FitText(sub, MaterialTheme.typography.labelSmall, color = if (lit) on else idle, minScale = 0.65f)
                }
            }
        }
        Tile(12, 0, true, Tx.s(R.string.panels_quick_wifi), "Treehouse") { WifiFan(4, it, Modifier.fillMaxSize()) } // tx-ok: a made-up network
        Tile(
            78, 1, linked, Tx.s(R.string.panels_quick_bluetooth),
            Tx.s(if (linked) R.string.radios_connected else R.string.radios_wifi_not_connected),
        ) { GlyphIcon(Glyph.Bluetooth, it) }
        // The status pill, as at the top of both screens.
        Row(
            Modifier.offset(12.dp, 150.dp).arrive(2).clip(RoundedCornerShape(50)).background(Palette.CardHigh).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WifiFan(4, on, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(18.dp)) {
                GlyphIcon(Glyph.Bluetooth, if (linked) on else idle.copy(alpha = 0.75f))
                if (linked) Box(Modifier.align(Alignment.TopEnd).offset(2.dp, (-1).dp).size(7.dp).background(on, CircleShape).border(1.5.dp, Palette.CardHigh, CircleShape))
            }
            if (linked) {
                Spacer(Modifier.width(6.dp))
                Box(Modifier.size(15.dp)) { GlyphIcon(Glyph.Gamepad, on) }
                Text(Tx.s(R.string.common_percent, 80), Modifier.padding(start = 2.dp), style = MaterialTheme.typography.labelMedium, color = on, maxLines = 1)
            }
        }
        Pip(34.dp, Modifier.offset(128.dp, 188.dp).arrive(3), mood = if (linked) 1 else 0, bounce = false)
        // The Wi-Fi list: a search and Sort & filter over it, one row per network, strongest first. Mid-loop a search
        // is typed and the list narrows to what matches.
        val query by remember { derivedStateOf { "Pebble".take((seg(t.value, 0.55f, 0.75f) * 6).toInt()).takeIf { t.value < 0.95f } ?: "" } } // tx-ok: a made-up search
        Column(Modifier.offset(180.dp, 12.dp).size(168.dp, 208.dp).arrive(4).card(18.dp).padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                    // The radar: rings that ripple out while it looks.
                    Canvas(Modifier.size(26.dp)) {
                        for (k in 0..1) {
                            val p = (t.value * 2f + k * 0.5f) % 1f
                            drawCircle(Palette.Sky.copy(alpha = 0.5f * (1f - p)), size.minDimension / 2 * (0.4f + 0.6f * p), style = Stroke(1.5.dp.toPx()))
                        }
                    }
                    Box(Modifier.size(14.dp)) { GlyphIcon(Glyph.Wifi, Palette.Sky) }
                }
                Spacer(Modifier.width(6.dp))
                FitText(Tx.s(R.string.panels_quick_wifi), MaterialTheme.typography.titleSmall, Modifier.weight(1f), color = Palette.Text)
            }
            Spacer(Modifier.height(2.dp))
            // The search field and Sort & filter beside it.
            Row(Modifier.fillMaxWidth().height(26.dp).arrive(5), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50)).background(Palette.Text.copy(alpha = 0.07f)).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(12.dp)) { GlyphIcon(Glyph.Search, Palette.Sky) }
                    Spacer(Modifier.width(5.dp))
                    if (query.isEmpty()) FitText(Tx.s(R.string.radios_search), MaterialTheme.typography.labelMedium, color = Palette.Muted)
                    else Text(query, style = MaterialTheme.typography.labelMedium, color = Palette.Text, maxLines = 1)
                }
                Spacer(Modifier.width(5.dp))
                Box(Modifier.size(26.dp).clip(CircleShape).background(Palette.Lavender.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(13.dp)) { GlyphIcon(Glyph.Sort, Palette.Lavender) }
                }
            }
            Spacer(Modifier.height(6.dp))
            data class Net(val name: String, val bars: Int, val state: Int, val color: Color)
            val nets = listOf(
                Net("Lemon Tree", 4, R.string.radios_wifi_saved, Palette.Sky), // tx-ok: made-up networks
                Net("Harbour", 3, R.string.radios_band_5, Palette.Muted), // tx-ok: made-up networks
                Net("Pebble Café", 2, R.string.radios_wifi_open, Palette.Muted), // tx-ok: made-up networks
                Net("Juniper", 1, R.string.radios_wifi_secured, Palette.Muted), // tx-ok: made-up networks
            )
            nets.filter { query.isEmpty() || it.name.startsWith(query, ignoreCase = true) }.forEachIndexed { i, n ->
                Row(
                    Modifier.fillMaxWidth().height(32.dp).arrive(6 + i)
                        .then(if (i == 0) Modifier.clip(RoundedCornerShape(12.dp)).background(Palette.Sky.copy(alpha = 0.12f)) else Modifier)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WifiFan(n.bars, Palette.Text, Modifier.size(16.dp))
                    Spacer(Modifier.width(7.dp))
                    Column(Modifier.weight(1f)) {
                        FitText(n.name, MaterialTheme.typography.labelLarge, color = Palette.Text, minScale = 0.7f)
                        FitText(Tx.s(n.state), MaterialTheme.typography.labelSmall, color = n.color)
                    }
                }
            }
        }
    }
}

// --- 4. Find art ------------------------------------------------------------------------------------------------

/**
 * A game's edit screen: Find art asks a source, a bar running along its foot, and the box art, hero and logo that
 * were missing land in their tiles one after another, the hero marked Sharper.
 */
@Composable
internal fun FindArtVisual() {
    val t = rememberLoop(6000, still = 0.85f)
    val phase by remember { derivedStateOf { when { t.value < 0.14f || t.value > 0.98f -> 0; t.value < 0.52f -> 1; else -> 2 } } }
    val kinds = listOf(Tx.s(R.string.scrape_kind_box), Tx.s(R.string.grid_design_hero), Tx.s(R.string.scrape_kind_logo))
    Box(Modifier.fillMaxSize()) {
        // The Find art card.
        Box(Modifier.offset(12.dp, 12.dp).size(336.dp, 70.dp).arrive(0).card(18.dp).background(Palette.Peach.copy(alpha = 0.1f))) {
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphChip(Glyph.FetchArt, Palette.Peach, size = 36.dp, round = true)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    FitText(Tx.s(R.string.library_gedit_find), MaterialTheme.typography.titleMedium, color = Palette.Text)
                    val line = when (phase) {
                        0 -> Tx.s(R.string.library_gedit_find_missing, Tx.list(kinds))
                        1 -> Tx.s(R.string.library_gedit_find_asking, "SteamGridDB") // tx-ok: a source's name
                        else -> Tx.s(R.string.library_gedit_find_got, Tx.list(kinds))
                    }
                    Text(line, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                when (phase) {
                    0 -> Chip(Tx.p(R.plurals.library_gedit_missing, 3), Palette.Peach)
                    1 -> Chip(Tx.s(R.string.library_gedit_find_busy_pill), Palette.Sky)
                    else -> Chip(Tx.s(R.string.library_gedit_find_all_pill), Palette.Mint)
                }
            }
            // The bar along its foot while it asks.
            Canvas(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).mirroredInRtl()) {
                val p = seg(t.value, 0.14f, 0.52f)
                val a = 1f - seg(t.value, 0.52f, 0.6f)
                if (p > 0f && a > 0f) drawRect(Palette.Sky.copy(alpha = a), size = Size(size.width * p, size.height))
            }
        }
        // The three tiles, filling in turn.
        val tiles = listOf(Triple(12, 70, 0.56f), Triple(92, 168, 0.66f), Triple(270, 78, 0.76f))
        tiles.forEachIndexed { i, (x, w, at) ->
            val shape = RoundedCornerShape(12.dp)
            Box(
                Modifier.offset(x.dp, 96.dp).size(w.dp, 98.dp).arrive(1 + i).clip(shape)
                    .border(1.5.dp, Palette.Muted.copy(alpha = 0.45f), shape).background(Palette.CardHigh.copy(alpha = 0.6f)),
            ) {
                Box(Modifier.fillMaxSize().graphicsLayer { val p = seg(t.value, at, at + 0.06f) * (1f - seg(t.value, 0.98f, 1f)); alpha = p; scaleX = 0.9f + 0.1f * p; scaleY = 0.9f + 0.1f * p }) {
                    when (i) {
                        2 -> Box(Modifier.fillMaxSize().background(Palette.Night), contentAlignment = Alignment.Center) {
                            // A logo: a word-shaped bar with a star, in the game's colours.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(12.dp)) { GlyphIcon(Glyph.Star, Palette.Butter) }
                                Spacer(Modifier.width(3.dp))
                                Box(Modifier.size(40.dp, 12.dp).clip(RoundedCornerShape(50)).background(Palette.Peach))
                            }
                        }
                        else -> SampleCover(if (i == 0) 3 else 8, Modifier.fillMaxSize())
                    }
                }
                // Missing, until it lands.
                Box(Modifier.align(Alignment.Center).graphicsLayer { alpha = 1f - seg(t.value, at - 0.04f, at) * (1f - seg(t.value, 0.98f, 1f)) }) {
                    Chip(Tx.s(R.string.library_gedit_slot_missing), Palette.Muted)
                }
                if (i == 1) {
                    Box(Modifier.align(Alignment.TopEnd).padding(6.dp).graphicsLayer { alpha = seg(t.value, 0.72f, 0.8f) * (1f - seg(t.value, 0.98f, 1f)) }) {
                        Row(
                            Modifier.clip(RoundedCornerShape(50)).background(Palette.Card.copy(alpha = 0.92f)).padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(11.dp)) { GlyphIcon(Glyph.Sparkle, Palette.Mint) }
                            Spacer(Modifier.width(3.dp))
                            FitText(Tx.s(R.string.library_gedit_find_sharper_pill), MaterialTheme.typography.labelSmall, color = Palette.Mint)
                        }
                    }
                }
            }
            FitText(kinds[i], MaterialTheme.typography.labelMedium, Modifier.offset(x.dp, 200.dp).width(w.dp).arrive(4 + i), color = Palette.Muted, minScale = 0.6f)
        }
    }
}

// --- 5. Art keys in one press -----------------------------------------------------------------------------------

/**
 * SteamGridDB's source card: Get a key opens its page in the browser, a key is copied there and comes back to the
 * card, Use the copied key puts it in, and it is tried at once.
 */
@Composable
internal fun KeysVisual() {
    val t = rememberLoop(6400, still = 0.92f)
    val copied by remember { derivedStateOf { t.value in 0.5f..0.985f } }
    val saved by remember { derivedStateOf { t.value in 0.66f..0.985f } }
    val tried by remember { derivedStateOf { t.value in 0.82f..0.985f } }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.offset(12.dp, 12.dp).size(212.dp, 208.dp).arrive(0).card(18.dp).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphChip(Glyph.Key, Palette.Butter, size = 28.dp, round = true)
                Spacer(Modifier.width(8.dp))
                FitText("SteamGridDB", MaterialTheme.typography.titleMedium, color = Palette.Text) // tx-ok: a source's name
            }
            Spacer(Modifier.height(10.dp))
            FitText(Tx.s(R.string.scrape_key_api), MaterialTheme.typography.labelMedium, color = Palette.Muted)
            Spacer(Modifier.height(3.dp))
            Box(
                Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(10.dp)).background(Palette.CardHigh)
                    .then(if (saved) Modifier.border(1.5.dp, Palette.Butter, RoundedCornerShape(10.dp)) else Modifier)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (saved) FitText("\u2066b63 ••••••••••\u2069", MaterialTheme.typography.labelLarge, color = Palette.Text) // tx-ok: a hidden key
            }
            Spacer(Modifier.height(10.dp))
            // Get a key, then Use the copied key once there is one.
            val press = if (copied) seg(t.value, 0.6f, 0.63f) - seg(t.value, 0.63f, 0.67f) else seg(t.value, 0.08f, 0.11f) - seg(t.value, 0.11f, 0.15f)
            Box(
                Modifier.fillMaxWidth().height(32.dp).graphicsLayer { val s = 1f - 0.06f * press; scaleX = s; scaleY = s }
                    .clip(RoundedCornerShape(50)).background(if (copied) Palette.Butter else Palette.Butter.copy(alpha = 0.22f)).padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                FitText(
                    if (copied) Tx.s(R.string.scrape_card_use_copied, "b63…") else Tx.s(R.string.scrape_card_get_key), // tx-ok: a key's start
                    MaterialTheme.typography.labelLarge, color = if (copied) Palette.OnAccent else Palette.Butter, minScale = 0.6f,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.graphicsLayer { alpha = if (saved) 1f else 0f }, verticalAlignment = Alignment.CenterVertically) {
                if (tried) GlyphChip(Glyph.Key, Palette.Mint, size = 20.dp, round = true) else Pip(20.dp, mood = 0, bounce = false)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (tried) Tx.s(R.string.scrape_status_works) else Tx.s(R.string.scrape_card_testing_now),
                    style = MaterialTheme.typography.labelMedium, color = if (tried) Palette.Mint else Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // The browser on the top screen, with the key ready to copy.
        Column(
            Modifier.offset(232.dp, 24.dp).size(118.dp, 150.dp).arrive(1)
                .graphicsLayer {
                    val inn = seg(t.value, 0.13f, 0.22f) * (1f - seg(t.value, 0.48f, 0.56f))
                    alpha = 0.25f + 0.75f * inn
                    translationY = (1f - inn) * 10.dp.toPx()
                }
                .card(14.dp).background(Palette.Sky.copy(alpha = 0.08f)),
        ) {
            Row(Modifier.fillMaxWidth().background(Palette.CardHigh).padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp)) { GlyphIcon(Glyph.Globe, Palette.Sky) }
                Spacer(Modifier.width(4.dp))
                FitText("steamgriddb.com", MaterialTheme.typography.labelSmall, color = Palette.Muted, minScale = 0.6f) // tx-ok: a web address
            }
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0.9f, 0.6f, 0.75f).forEach { w -> Box(Modifier.fillMaxWidth(w).height(6.dp).clip(RoundedCornerShape(50)).background(Palette.Muted.copy(alpha = 0.3f))) }
                Spacer(Modifier.height(4.dp))
                // The key, selected for copying.
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                        .background(Palette.Butter.copy(alpha = if (t.value in 0.3f..0.56f) 0.35f else 0.1f)).padding(horizontal = 6.dp, vertical = 4.dp),
                ) { FitText("\u2066b63f 9c2e 71a0…\u2069", MaterialTheme.typography.labelSmall, color = Palette.Text, minScale = 0.6f) } // tx-ok: a made-up key
            }
        }
        // The key coming back to Tandem.
        Canvas(Modifier.fillMaxSize().mirroredInRtl()) {
            val p = seg(t.value, 0.4f, 0.52f)
            val on = seg(t.value, 0.38f, 0.42f) * (1f - seg(t.value, 0.52f, 0.56f))
            if (on <= 0f) return@Canvas
            val from = Offset(290.dp.toPx(), 140.dp.toPx())
            val to = Offset(150.dp.toPx(), 132.dp.toPx())
            val c = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p - sin(p * PI.toFloat()) * 40.dp.toPx())
            drawCircle(Palette.Butter.copy(alpha = on), 11.dp.toPx(), c)
            drawCircle(Palette.Card.copy(alpha = on), 8.dp.toPx(), c)
            drawCircle(Palette.Butter.copy(alpha = on), 3.dp.toPx(), Offset(c.x - 2.dp.toPx(), c.y))
            drawLine(Palette.Butter.copy(alpha = on), Offset(c.x, c.y), Offset(c.x + 4.dp.toPx(), c.y), 2.dp.toPx())
        }
    }
}

// --- 6. Switch packages -----------------------------------------------------------------------------------------

/**
 * The switch folder: a dump and its package (in capitals) are paired up, a package alone becomes a game of its own,
 * and the build folder stays out. In the library: one tile each, the package's marked Native with its title ID.
 */
@Composable
internal fun SwitchPackagesVisual() {
    val t = rememberLoop(5600, still = 0.8f)
    val sorted by remember { derivedStateOf { t.value in 0.3f..0.97f } }
    Box(Modifier.fillMaxSize()) {
        // The folder.
        Column(Modifier.offset(12.dp, 12.dp).size(176.dp, 208.dp).arrive(0).card(18.dp).padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphChip(Glyph.FolderOpen, Palette.Sky, size = 24.dp, round = true)
                Spacer(Modifier.width(6.dp))
                FitText("switch", MaterialTheme.typography.titleSmall, color = Palette.Text) // tx-ok: the folder's name
            }
            Spacer(Modifier.height(8.dp))
            val files = listOf(
                "Lantern Isle.xci" to Palette.Mint, // tx-ok: made-up files
                "LANTERN ISLE.nup" to Palette.Mint, // tx-ok: made-up files
                "Moss Garden.nup" to Palette.Peach, // tx-ok: made-up files
                "0100A1B2C3D4E000-work" to Palette.Muted, // tx-ok: made-up files
            )
            files.forEachIndexed { i, (name, color) ->
                val work = i == 3
                Row(
                    Modifier.fillMaxWidth().height(36.dp).arrive(1 + i)
                        .graphicsLayer { alpha = if (work) 1f - 0.6f * seg(t.value, 0.3f, 0.4f) * (1f - seg(t.value, 0.95f, 1f)) else 1f }
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sorted && !work) color.copy(alpha = 0.14f) else Color.Transparent)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(16.dp)) { GlyphIcon(if (work) Glyph.Folder else Glyph.Cartridge, if (sorted && !work) color else Palette.Muted) }
                    Spacer(Modifier.width(6.dp))
                    FitText(name, MaterialTheme.typography.labelMedium, color = Palette.Text, minScale = 0.6f)
                }
            }
            // The twins, bracketed as one game.
            Canvas(Modifier.fillMaxWidth().height(1.dp).graphicsLayer { alpha = if (sorted) 1f else 0f }.mirroredInRtl()) {
                val x = size.width - 3.dp.toPx()
                val top = -(36 * 4 - 18).dp.toPx()
                val bottom = -(36 * 2 + 18).dp.toPx()
                drawLine(Palette.Mint, Offset(x - 6.dp.toPx(), top), Offset(x, top), 2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Palette.Mint, Offset(x, top), Offset(x, bottom), 2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Palette.Mint, Offset(x - 6.dp.toPx(), bottom), Offset(x, bottom), 2.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        // The library: one tile each.
        val games = listOf(Triple("Lantern Isle", 4, false), Triple("Moss Garden", 6, true)) // tx-ok: made-up games
        games.forEachIndexed { i, (name, k, native) ->
            val at = 0.36f + i * 0.1f
            Column(
                Modifier.offset((200 + i * 76).dp, 22.dp).width(70.dp).arrive(5 + i)
                    .graphicsLayer {
                        val p = seg(t.value, at, at + 0.08f) * (1f - seg(t.value, 0.95f, 1f))
                        alpha = 0.3f + 0.7f * p
                        translationY = (1f - p) * 8.dp.toPx()
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(70.dp, 98.dp).clip(RoundedCornerShape(12.dp))) {
                    SampleCover(k, Modifier.fillMaxSize())
                    if (native) {
                        Box(
                            Modifier.align(Alignment.TopStart).padding(4.dp).clip(RoundedCornerShape(50)).background(Palette.Card.copy(alpha = 0.92f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ChargeBolt(MaterialTheme.typography.labelSmall, Palette.Butter)
                                FitText(Tx.s(R.string.library_extras_native_badge), MaterialTheme.typography.labelSmall, color = Palette.Butter, minScale = 0.6f)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
                FitText(name, MaterialTheme.typography.labelMedium, color = Palette.Text, minScale = 0.6f)
                if (native) FitText("\u20660100A1B2…\u2069", MaterialTheme.typography.labelSmall, color = Palette.Muted, minScale = 0.6f) // tx-ok: a title ID
            }
        }
        Row(
            Modifier.offset(192.dp, 178.dp).width(156.dp).arrive(7)
                .graphicsLayer { alpha = seg(t.value, 0.52f, 0.6f) * (1f - seg(t.value, 0.95f, 1f)) }
                .clip(RoundedCornerShape(50)).background(Palette.CardHigh).padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Pip(28.dp, mood = 1, bounce = false)
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(14.dp)) { GlyphIcon(Glyph.Play, Palette.Mint) }
            Spacer(Modifier.width(4.dp))
            FitText("Peanuts Native", MaterialTheme.typography.labelLarge, Modifier.weight(1f), color = Palette.Text, minScale = 0.6f) // tx-ok: an app's name
        }
    }
}

// --- 7. Pip up close --------------------------------------------------------------------------------------------

/**
 * The new launcher icon, drawn from its own adaptive layers in the masks launchers cut it to (round, squircle, rounded
 * square); the middle one turns into the themed icon (the monochrome layer in the theme's tint) and back.
 */
@Composable
internal fun IconVisual() {
    val t = rememberLoop(5200, still = 0.7f)
    val shapes = listOf(CircleShape, RoundedCornerShape(34.dp), RoundedCornerShape(22.dp))
    Box(Modifier.fillMaxSize()) {
        shapes.forEachIndexed { i, s ->
            val themed = i == 1
            Box(
                Modifier.offset((22 + i * 112).dp, 36.dp).size(92.dp).arrive(i)
                    .graphicsLayer {
                        translationY = sin((t.value + i * 0.33f) * 2f * PI.toFloat()) * 4.dp.toPx()
                        shadowElevation = 10f * density
                        shape = s
                        clip = true
                    },
                contentAlignment = Alignment.Center,
            ) {
                // A launcher shows the middle 72 of the layers' 108: draw them half as big again, centred.
                val zoom = Modifier.requiredSize(138.dp)
                val turn = if (themed) seg(t.value, 0.4f, 0.5f) * (1f - seg(t.value, 0.9f, 1f)) else 0f
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - turn }, contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_launcher_background), null, zoom)
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, zoom)
                }
                if (themed) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = turn }.background(Palette.CardHigh), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.ic_launcher_monochrome), null, zoom, colorFilter = ColorFilter.tint(Palette.Lavender))
                    }
                }
            }
        }
        // The real Pip below, pleased with the likeness.
        Pip(44.dp, Modifier.offset(158.dp, 170.dp).arrive(3), mood = 1, bounce = false)
    }
}
