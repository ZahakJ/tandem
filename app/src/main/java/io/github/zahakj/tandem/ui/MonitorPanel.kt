package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.monitor.MonitorSettings
import io.github.zahakj.tandem.monitor.Snapshot
import io.github.zahakj.tandem.monitor.Verdict
import io.github.zahakj.tandem.monitor.VerdictKind
import io.github.zahakj.tandem.monitor.ZoneKind
import java.util.Locale
import kotlin.math.roundToInt

/*
 * Tandem Monitor's panel: the bottom screen's overlay (monitor/MonitorService.kt, its own process), System's Monitor
 * tab (SystemMonitor.kt) and the companion's fallback face all draw this from one [Snapshot].
 *
 * It costs the game nothing it could see. It recomposes when a new snapshot arrives (one a second at most, one every
 * two in the mini readout); the one thing that moves is the frame-time graph (LiveGraph.kt), which redraws its Canvas
 * alone 30 times a second while frames come and stops when they do. A screen that stays the same for hours is an OLED's enemy, so the whole panel
 * moves by a pixel or two once every 40 s, carried by the snapshot's clock (no timer of its own).
 */

/** The theme for the monitor's own window: Tandem's built-in colours and type, without its stores. */
@Composable
fun MonitorTheme(content: @Composable () -> Unit) {
    val t = Themes.live
    val locale = Lang.locale
    val direction = Lang.layoutDirection
    val typography = remember(locale, direction) {
        tandemTypography(androidx.compose.ui.text.intl.LocaleList(locale.toLanguageTag()), direction == androidx.compose.ui.unit.LayoutDirection.Rtl)
    }
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        MaterialTheme(
            colorScheme = darkColorScheme(primary = t.accent, background = t.background, surface = t.background, onBackground = t.text, onSurface = t.text),
            typography = typography,
        ) { CompositionLocalProvider(LocalContentColor provides t.text) { content() } }
    }
}

private fun one(v: Float): String = String.format(Locale.ROOT, "%.1f", v)
private fun whole(v: Float): String = v.roundToInt().toString()

/** The verdict's line and colour. */
internal fun verdictText(v: Verdict): Pair<String, Color> = when (v.kind) {
    VerdictKind.NoAccess -> Tx.s(R.string.monitor_v_no_access) to Palette.Muted
    VerdictKind.Waiting -> Tx.s(R.string.monitor_v_waiting) to Palette.Muted
    VerdictKind.Paused -> Tx.s(R.string.monitor_v_paused) to Palette.Muted
    VerdictKind.Thermal -> (v.mhz?.let { Tx.s(R.string.monitor_v_thermal_at, it) } ?: Tx.s(R.string.monitor_v_thermal)) to Palette.Peach
    VerdictKind.Memory -> Tx.s(R.string.monitor_v_memory) to Palette.Peach
    VerdictKind.Compiling -> Tx.s(R.string.monitor_v_compiling) to Palette.Butter
    VerdictKind.GpuBound -> (v.mhz?.let { Tx.s(R.string.monitor_v_gpu_at, it) } ?: Tx.s(R.string.monitor_v_gpu)) to Palette.Peach
    VerdictKind.GpuHeldLow -> Tx.s(R.string.monitor_v_gpu_low, v.mhz ?: 0) to Palette.Peach
    VerdictKind.CpuSingle -> Tx.s(R.string.monitor_v_cpu_single, v.core ?: 0) to Palette.Peach
    VerdictKind.CpuAll -> Tx.s(R.string.monitor_v_cpu_all) to Palette.Peach
    VerdictKind.Waits -> Tx.s(R.string.monitor_v_waits) to Palette.Butter
    VerdictKind.Uneven -> Tx.s(R.string.monitor_v_uneven) to Palette.Butter
    VerdictKind.Smooth -> Tx.s(R.string.monitor_v_smooth) to Palette.Mint
}

/**
 * The verdict as it stands over the bars of its graph: not smooth with more than one late frame among them ([graphVerdict]).
 * Shown frames with made-up ones among them say nothing about the game's pace.
 */
internal fun verdictSeen(snap: Snapshot): Verdict {
    if (snap.verdict.kind != VerdictKind.Smooth) return snap.verdict
    val w = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { snap.live?.window }?.takeIf { it.size > 0 }
        ?: io.github.zahakj.tandem.monitor.FrameWindow.of(snap.graph)
    if (snap.fg && !w.game) return snap.verdict
    val aim = (if (w.game) snap.target else null) ?: snap.frames?.target ?: snap.target
    val beat = 1000f / (aim?.takeIf { it > 0f } ?: return snap.verdict)
    return graphVerdict(snap.verdict, w.ms.indices.count { !w.gap[it] && w.ms[it] > beat * 1.5f })
}

/** Burn-in care: where the panel sits now, from the snapshot's time. */
private val Drift = listOf(0 to 0, 1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1)

/**
 * The monitor. [mini]: the small readout (a tap opens the whole panel). [onMini], [onClose]: its buttons, where it has
 * them (its own window, the companion). [lastPress]: the middle button's last broadcast, in the debug line.
 */
@Composable
fun MonitorPanel(
    snap: Snapshot, settings: MonitorSettings, modifier: Modifier = Modifier, mini: Boolean = false,
    lastPress: String? = null, onMini: (() -> Unit)? = null, onClose: (() -> Unit)? = null, wideLayout: Boolean? = null,
    /** The rate and the verdict on top; off where they already show (the middle button's panel). */
    headline: Boolean = true,
) {
    if (mini) { MiniReadout(snap, modifier, onMini ?: {}); return }
    val (dx, dy) = Drift[((snap.at / 40_000) % Drift.size).toInt()]
    BoxWithConstraints(modifier.fillMaxSize().background(Palette.Night)) {
        val wide = wideLayout ?: (maxWidth > maxHeight * 1.2f)
        Column(
            Modifier.fillMaxSize().offset(dx.dp * 0.5f, dy.dp * 0.5f).padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (wide) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1.05f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Headline(snap)
                        VerdictLine(verdictSeen(snap))
                        if (settings.graph) FrameGraph(snap, Modifier.weight(1f).fillMaxWidth())
                    }
                    Cards(snap, settings, Modifier.weight(1f).fillMaxHeight(), columns = 2)
                }
            } else {
                if (headline) {
                    Headline(snap)
                    VerdictLine(verdictSeen(snap))
                }
                if (settings.graph) FrameGraph(snap, Modifier.fillMaxWidth().height(if (headline) 100.dp else 130.dp))
                Cards(snap, settings, Modifier.weight(1f).fillMaxWidth(), columns = 3)
            }
            Footer(snap, settings, lastPress, onMini, onClose)
        }
    }
}

/**
 * The mark that frame generation is on, beside a real frame rate: the number next to it never counts made-up frames,
 * and the generated ones show apart, labelled.
 */
@Composable
internal fun FgChip(modifier: Modifier = Modifier, small: Boolean = false) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier.clip(shape).background(Palette.Butter.copy(alpha = 0.2f)).border(1.dp, Palette.Butter.copy(alpha = 0.7f), shape)
            .padding(horizontal = if (small) 4.dp else 6.dp, vertical = if (small) 0.dp else 1.dp),
    ) {
        Text(
            Tx.s(R.string.monitor_fg), style = (if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium).copy(fontWeight = FontWeight.Bold),
            color = Palette.readable(Palette.Butter), maxLines = 1,
        )
    }
}

@Composable
private fun Headline(snap: Snapshot) {
    // Real frames only: with frame generation on, the made-up ones show apart (the pills), never in the big number.
    val fps = snap.headline
    val game = snap.gameCounted
    val f = snap.frames
    val fg = snap.fg
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Tx.s(if (game) R.string.monitor_game_fps else R.string.monitor_display_fps).uppercase(Lang.locale),
                    style = MaterialTheme.typography.labelLarge, color = if (game) Palette.Mint else Palette.Sky, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (fg) { Spacer(Modifier.width(8.dp)); FgChip() }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (fps == null || snap.stale) "–" else whole(fps),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 56.sp, lineHeight = 58.sp, fontWeight = FontWeight.Black), maxLines = 1,
                )
                val target = snap.target
                if (target != null && target > 0f && fps != null && !snap.stale) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        Tx.s(R.string.monitor_target, whole(target)), style = MaterialTheme.typography.titleMedium, color = Palette.Muted,
                        maxLines = 1, modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
            }
            Text(
                Tx.s(if (fg) R.string.monitor_counted_fg else if (game) R.string.monitor_counted_game else R.string.monitor_counted_display),
                style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            val low = snap.lowFps
            if (low != null) Pill(Tx.s(R.string.monitor_low, whole(low)), Palette.Lavender)
            // The display's slowest frames: with frame generation on they are shown frames, not the game's.
            if (f != null && !fg) Pill(Tx.s(R.string.monitor_worst, whole(f.p99)), Palette.Lavender)
            val shown = snap.shown
            val gen = snap.generated
            if (gen != null) {
                // Frame generation: its frames apart, and what showed with them.
                Pill(Tx.s(R.string.monitor_fg_generated, whole(gen)), Palette.Butter)
                if (shown != null) Pill(Tx.s(R.string.monitor_fg_shown, whole(shown)), Palette.Sky)
            } else if (game && shown != null) {
                // Beside the game's own count, what the display really showed: repeats make the two differ.
                Pill(Tx.s(R.string.monitor_display_small, whole(shown)), Palette.Sky)
            }
            if (snap.refreshHz > 0f) Pill(Tx.s(R.string.monitor_hz, snap.refreshHz.roundToInt()), Palette.Muted)
        }
    }
}

@Composable
private fun VerdictLine(v: Verdict) {
    val (text, color) = verdictText(v)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, color = Palette.readable(color), maxLines = linesOf(1), overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The last few seconds' frame times as bars, each as wide as its frame was long, so the time axis is true. Frames
 * that stayed a different number of refreshes than the rest (judder) are peach; the dashed line is the cadence's
 * frame time.
 */
@Composable
private fun FrameGraph(snap: Snapshot, modifier: Modifier) {
    val f = snap.frames
    val ok = Palette.Accent
    val off = Palette.Peach
    val line = Palette.Muted
    val track = Palette.Card
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(track).padding(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(Tx.s(R.string.monitor_frame_times), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
            judder(snap)?.let { (text, uneven) ->
                Text(text, style = MaterialTheme.typography.labelMedium, color = if (uneven) Palette.Butter else Palette.Muted, maxLines = 1)
            }
        }
        if (snap.fg && !graphIsGame(snap)) Small(Tx.s(R.string.monitor_fg_graph), Palette.Butter)
        Spacer(Modifier.height(6.dp))
        // The same live graph as the middle button's panel (LiveGraph.kt): scrolling in real time, newest on the right.
        LiveFrameGraph(snap, Modifier.weight(1f).fillMaxWidth(), bar = ok, off = if (verdictSeen(snap).kind == VerdictKind.Smooth) ok else off, line = line, lowFps = snap.lowFps, lowColor = Palette.Sky)
    }
}

/**
 * The judder line and whether it is uneven: the display's frame times, or, with frame generation on, Peanuts+' own
 * (the display's rhythm interleaves made-up frames). Null: nothing to say.
 */
internal fun judder(snap: Snapshot): Pair<String, Boolean>? {
    if (snap.fg) {
        val p = snap.peanuts ?: return null
        val ms = p.judderMs ?: return null
        val off = p.offCadence ?: 0f
        return Tx.s(R.string.monitor_judder, one(ms), (off * 100).roundToInt()) to (off >= 0.15f)
    }
    val f = snap.frames ?: return null
    return Tx.s(R.string.monitor_judder, one(f.stdev), (f.offCadence * 100).roundToInt()) to (f.offCadence >= 0.15f)
}

/**
 * The graph's bars are the game's own frames (Peanuts+' ring): with frame generation on, those are the real ones, while
 * the display's are shown frames, made-up ones among them. Read through derivedStateOf: only a change of source recomposes.
 */
@Composable
internal fun graphIsGame(snap: Snapshot): Boolean {
    val live = snap.live ?: return false
    val game by remember(live) { derivedStateOf { live.window.game } }
    return game
}

/** The real frame time (ms) to show: the display's median, or with frame generation on, the real rate's frame time. */
internal fun frameMs(snap: Snapshot): Float? =
    if (snap.fg) snap.headline?.takeIf { it > 0f }?.let { 1000f / it } else snap.frames?.p50

@Composable
private fun Cards(snap: Snapshot, s: MonitorSettings, modifier: Modifier, columns: Int) {
    val cards = buildList {
        if (s.gpu) add(gpuCard(snap))
        if (s.cpu) add(cpuCard(snap))
        add(pacingCard(snap))
        if (s.temps) add(heatCard(snap))
        if (s.power) powerCard(snap)?.let(::add)
        if (s.memory) add(memoryCard(snap))
    }
    if (cards.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in cards.chunked(columns)) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (c in row) Card(c, Modifier.weight(1f).fillMaxHeight())
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** One card: its title, the big value (null: nothing read), and its smaller lines, most telling first. */
private class CardData(val title: String, val color: Color, val big: String?, val bigColor: Color = Palette.Text, val lines: List<Pair<String, Color>> = emptyList())

/** A card shows as many of its lines as its height has room for, the first ones first: never a line cut in half. */
@Composable
private fun Card(c: CardData, modifier: Modifier) {
    BoxWithConstraints(modifier.clip(RoundedCornerShape(18.dp)).background(Palette.Card).background(c.color.copy(alpha = 0.07f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
        val room = ((maxHeight - 18.dp - 30.dp) / 17.dp).toInt().coerceAtLeast(0)
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(c.title, style = MaterialTheme.typography.labelMedium, color = Palette.readable(c.color), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                c.big ?: "–", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = if (c.big == null) Palette.Muted else c.bigColor, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            for ((text, color) in c.lines.take(room)) Small(text, color)
        }
    }
}

@Composable
private fun Small(text: String, color: Color = Palette.Muted, lines: Int = 1) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

private fun gpuCard(snap: Snapshot): CardData {
    val busy = snap.gpuBusy
    val lines = buildList {
        if ((snap.gpuThermal ?: 0) > 0) add(Tx.s(R.string.monitor_gpu_capped) to Palette.Peach)
        snap.gpuMhz?.let { mhz -> add((snap.gpuMaxMhz?.let { Tx.s(R.string.monitor_mhz_of, mhz, it) } ?: Tx.s(R.string.monitor_mhz, mhz)) to Palette.Muted) }
    }
    return CardData(Tx.s(R.string.monitor_gpu), Palette.Lavender, busy?.let { Tx.s(R.string.common_percent, it) } ?: snap.peanuts?.gpuMs?.let { Tx.s(R.string.monitor_ms, String.format(Locale.ROOT, "%.1f", it)) }, fullness((busy ?: 0) / 100f, Palette.Text), lines)
}

private fun cpuCard(snap: Snapshot): CardData {
    val top = snap.cores.sortedByDescending { it.load }.take(3)
    val first = top.firstOrNull()
    val lines = top.map { c ->
        val ghz = c.khz?.let { String.format(Locale.ROOT, "%.2f", it / 1e6f) }
        val pct = (c.load * 100).roundToInt()
        (if (ghz != null) Tx.s(R.string.monitor_core_line, c.id, pct, ghz) else Tx.s(R.string.monitor_core_short, c.id, pct)) to (if (c.capped) Palette.Butter else Palette.Muted)
    }
    return CardData(Tx.s(R.string.monitor_cpu), Palette.Sky, first?.let { Tx.s(R.string.common_percent, (it.load * 100).roundToInt()) }, fullness(first?.load ?: 0f, Palette.Text), lines)
}

private fun pacingCard(snap: Snapshot): CardData {
    val f = snap.frames ?: return CardData(Tx.s(R.string.monitor_pacing), Palette.Mint, null)
    val stutters = Tx.s(R.string.monitor_stutters, f.stutters) to (if (f.stutters > 0) Palette.Peach else Palette.Muted)
    return CardData(
        Tx.s(R.string.monitor_pacing), Palette.Mint, frameMs(snap)?.let { Tx.s(R.string.monitor_ms, one(it)) }, Palette.Text,
        // Held frames are counted on the display's beat, which frame generation fills with made-up frames: left out then.
        if (snap.fg) listOf(stutters) else listOf(Tx.s(R.string.monitor_held, f.held) to (if (f.held > 0) Palette.Butter else Palette.Muted), stutters),
    )
}

private fun heatCard(snap: Snapshot): CardData {
    val t = snap.temps
    val hottest = listOfNotNull(t[ZoneKind.Cpu], t[ZoneKind.Gpu]).maxOrNull() ?: t.values.maxOrNull()
    val parts = listOf(ZoneKind.Gpu to R.string.monitor_heat_gpu, ZoneKind.Cpu to R.string.monitor_heat_cpu, ZoneKind.Skin to R.string.monitor_heat_skin, ZoneKind.Battery to R.string.monitor_heat_battery)
    val lines = parts.mapNotNull { (k, label) -> t[k]?.let { Tx.s(label, whole(it)) to heat(it, Palette.Muted) } }
    return CardData(Tx.s(R.string.monitor_heat), Palette.Peach, hottest?.let { Tx.s(R.string.monitor_celsius, whole(it)) }, hottest?.let { heat(it, Palette.Text) } ?: Palette.Text, lines)
}

/** Warm from 70 °C, hot from 85 °C; [calm] below. */
private fun heat(c: Float, calm: Color): Color = when {
    c >= 85f -> Palette.Peach
    c >= 70f -> Palette.Butter
    else -> calm
}

/** The battery's draw; with no source for it, the battery's level (and no card at all when neither is known). */
private fun powerCard(snap: Snapshot): CardData? {
    if (snap.noPower) {
        val fan = listOfNotNull(snap.fan?.let { Tx.s(R.string.monitor_fan, it) to Palette.Muted })
        val level = snap.battery ?: return if (fan.isEmpty()) null else CardData(Tx.s(R.string.monitor_power), Palette.Butter, null, lines = fan)
        return CardData(Tx.s(R.string.widgets_battery), Palette.Butter, Tx.s(R.string.common_percent, level), Palette.Text, fan)
    }
    val p = snap.power
    val lines = buildList {
        snap.battery?.let { add(Tx.s(if (p?.charging == true) R.string.monitor_charging else R.string.monitor_battery, it) to Palette.Muted) }
        snap.fan?.let { add(Tx.s(R.string.monitor_fan, it) to Palette.Muted) }
    }
    return CardData(Tx.s(R.string.monitor_power), Palette.Butter, p?.let { Tx.s(R.string.monitor_watts, one(it.watts)) }, Palette.Text, lines)
}

private fun memoryCard(snap: Snapshot): CardData {
    val m = snap.mem ?: return CardData(Tx.s(R.string.monitor_memory), Palette.Lavender, null)
    val lines = buildList {
        add(Tx.s(R.string.monitor_free, size(m.available)) to Palette.Muted)
        snap.pressure?.let { add(Tx.s(R.string.monitor_pressure, it.some10.roundToInt()) to (if (it.full10 >= 5f || it.some10 >= 25f) Palette.Peach else Palette.Muted)) }
        if (m.swapTotal > 0) add(Tx.s(R.string.monitor_swap, size(m.swapTotal - m.swapFree)) to Palette.Muted)
    }
    return CardData(Tx.s(R.string.monitor_memory), Palette.Lavender, Tx.s(R.string.common_percent, (m.usedFraction * 100).roundToInt()), fullness(m.usedFraction, Palette.Text), lines)
}

@Composable
private fun Footer(snap: Snapshot, s: MonitorSettings, lastPress: String?, onMini: (() -> Unit)?, onClose: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            val who = snap.pkg
            if (who != null) Small(Tx.s(R.string.monitor_timing, who))
            if (!snap.access) Small(Tx.s(if (snap.peanuts != null) R.string.monitor_no_shell_game else R.string.monitor_no_shizuku), Palette.Butter, lines = 2)
            if (s.debug) {
                fun pct(v: Float?) = v?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "…"
                // In System's Monitor tab Tandem's own process does the sampling, so its figure is all of Tandem, this screen's
                // drawing included: the sampling is shown on its own.
                Small(Tx.s(if (snap.inApp) R.string.monitor_cost_in_app else R.string.monitor_cost, pct(snap.samplerPct), pct(snap.selfPct), pct(snap.shellPct)), lines = 2)
                lastPress?.let { Small(Tx.s(R.string.monitor_last_press, it)) }
            }
        }
        onMini?.let { TapButton(Tx.s(R.string.monitor_mini), onTap = it) }
        onClose?.let { TapButton(Tx.s(R.string.monitor_close), onTap = it) }
    }
}

/** The mini readout: the rate, its kind, the 1 % low and the verdict's dot, in one small pill. A tap opens the panel. */
@Composable
private fun MiniReadout(snap: Snapshot, modifier: Modifier, onTap: () -> Unit) {
    val (text, color) = verdictText(verdictSeen(snap))
    val fps = snap.headline
    Row(
        modifier.padding(10.dp).clip(BarShape).background(lerp(Palette.Night, Color.Black, 0.4f).copy(alpha = 0.92f))
            .clickable(onClick = onTap).padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(if (fps == null || snap.stale) "–" else whole(fps), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), maxLines = 1)
        Spacer(Modifier.width(4.dp))
        Text(Tx.s(if (snap.gameCounted) R.string.monitor_mini_game else R.string.monitor_mini_display), style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1)
        if (snap.fg) { Spacer(Modifier.width(6.dp)); FgChip(small = true) }
        snap.lowFps?.let {
            Spacer(Modifier.width(8.dp))
            Text(Tx.s(R.string.monitor_low, whole(it)), style = MaterialTheme.typography.labelMedium, color = Palette.Lavender, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = Palette.readable(color), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 190.dp))
    }
}
