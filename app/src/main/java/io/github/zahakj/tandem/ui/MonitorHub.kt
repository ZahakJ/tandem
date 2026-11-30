package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.monitor.Hub
import io.github.zahakj.tandem.monitor.HubItem
import io.github.zahakj.tandem.monitor.HubQuick
import io.github.zahakj.tandem.monitor.HubSection
import io.github.zahakj.tandem.monitor.HubSetting
import io.github.zahakj.tandem.monitor.MonitorSettings
import io.github.zahakj.tandem.monitor.NowPlaying
import io.github.zahakj.tandem.monitor.PipFace
import io.github.zahakj.tandem.monitor.Readout
import io.github.zahakj.tandem.monitor.Warmth
import androidx.compose.ui.graphics.asImageBitmap
import io.github.zahakj.tandem.monitor.Snapshot
import io.github.zahakj.tandem.monitor.VerdictKind
import io.github.zahakj.tandem.monitor.ZoneKind
import io.github.zahakj.tandem.ui.SystemControls.BRIGHT_STEPS
import kotlinx.coroutines.delay
import java.util.Date
import kotlin.math.roundToInt

/*
 * Tandem's panel (monitor/Hub.kt): what the Thor's middle button opens on the bottom screen, drawn in its own window by
 * the monitor's process. (The bottom screen during a game stays the companion; this is the other screen, one press
 * away.)
 *
 * Home is the monitor: the game (cover, title, a few chips) or, with none, the handheld; the real frame rate against
 * its target; the frame times; and eight quiet cards of numbers, each with a thin bar. Pip sits in the corner and pulls
 * a face for what the numbers say. Controls (the switches, performance, fan, brightness, volume), Screens and Apps
 * are one press away. The theme's colours and one accent; the highlight is the panel's own (the window may not have
 * Android's focus), a soft fill with a thin accent ring; touch does what the controller does.
 *
 * Laid out for the bottom screen (about 538 × 468 dp). It redraws when a sample or a switch changes, and only Pip moves,
 * once, when its face changes.
 */

private val RowH = 46.dp
private val RowShape = RoundedCornerShape(14.dp)
private val Gap = 8.dp

@Composable
fun MonitorHub(
    hub: Hub, snap: Snapshot, settings: MonitorSettings, lastPress: String?, modifier: Modifier = Modifier, playing: NowPlaying? = null,
    readout: Readout? = null,
) {
    Box(modifier.fillMaxSize().background(Palette.Night)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(horizontal = 20.dp, vertical = 14.dp)) {
            if (hub.section == HubSection.Home) Home(hub, snap, readout, playing, settings, lastPress)
            else {
                Header(hub)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) { Controls(hub) }
            }
        }
        Note(hub, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp))
    }
}

/** The highlight: a soft fill and a thin ring in the accent. */
private fun Modifier.lit(on: Boolean, shape: RoundedCornerShape = RowShape): Modifier =
    if (on) background(Palette.Text.copy(alpha = 0.07f), shape).border(1.5.dp, Palette.Accent.copy(alpha = 0.85f), shape) else this

// ---- home: the monitor ----

private fun hottest(s: Snapshot): Float? = listOfNotNull(s.temps[ZoneKind.Cpu], s.temps[ZoneKind.Gpu]).maxOrNull() ?: s.temps.values.maxOrNull()

private fun warmthColor(w: Warmth?): Color = when (w) { Warmth.Hot -> Palette.Peach; Warmth.Warm -> Palette.Butter; else -> Palette.Mint }

@Composable
private fun Home(hub: Hub, snap: Snapshot, readout: Readout?, playing: NowPlaying?, settings: MonitorSettings, lastPress: String?) {
    // A game is on while there is a reading, live or held over: the page never flips between a game and none.
    val timing = readout != null
    val game = playing?.takeIf { timing || (it.pkg != null && it.pkg == snap.pkg) }
    val warmth = Warmth.of(hottest(snap))
    val face = PipFace.of(timing && readout?.stale != true, snap.verdict.kind, warmth)
    LaunchedEffect(game?.pkg, game?.title) { hub.game = game?.pkg?.let { it to game.title.ifBlank { it } } }
    // Fixed heights; the room left is spread between them.
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Status(snap, timing)
        Top(snap, game, warmth, face)
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            if (readout != null) Rate(readout, snap.refreshHz) else Clock(snap)
            Spacer(Modifier.weight(1f))
            Chips(hub, snap.fanPct)
        }
        Graph(snap, timing, readout)
        Cards(snap, game, timing)
        Row(Modifier.fillMaxWidth().height(38.dp), horizontalArrangement = Arrangement.spacedBy(Gap)) {
            for (b in hub.bar()) BarButton(hub, b)
            CloseButton(hub)
        }
        if (settings.debug && lastPress != null) Text(lastPress, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * AYN's status bar, small: the time (in a game; out of one the big clock has it), the network's speed, and the
 * battery. The speed is the difference of Android's byte counters between two samples.
 */
@Composable
private fun Status(snap: Snapshot, timing: Boolean) {
    val last = remember { longArrayOf(-1L, 0L) }
    val speed = remember(snap.at) {
        val bytes = android.net.TrafficStats.getTotalRxBytes() + android.net.TrafficStats.getTotalTxBytes()
        val now = android.os.SystemClock.elapsedRealtime()
        val s = if (last[0] >= 0 && now > last[1] && bytes >= last[0]) (bytes - last[0]) * 1000f / (now - last[1]) else null
        last[0] = bytes; last[1] = now
        s
    }
    val at = if (snap.at > 0) snap.at else System.currentTimeMillis()
    val locale = io.github.zahakj.tandem.Lang.locale
    val parts = listOfNotNull(
        if (timing) java.text.SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(Tx.context)) "H:mm" else "h:mm a", locale).format(Date(at))
        else java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale).format(Date(at)),
        Tx.s(R.string.monitor_hub_net, String.format(java.util.Locale.ROOT, "%.1f", (speed ?: 0f) / 1024f)),
        snap.battery?.let { (if (snap.power?.charging == true) "⚡" else "") + Tx.s(R.string.common_percent, it) },
    )
    Row(Modifier.fillMaxWidth().height(16.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        Text(parts.joinToString("   ·   ") { "⁨$it⁩" }, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1)
    }
}

/** The frame rate and what it aims at (the game's beat, else the screen's refresh rate). */
@Composable
private fun Rate(r: Readout, refreshHz: Float) {
    val target = r.target ?: refreshHz.takeIf { it > 0f }
    // A reading held over shows quieter, with "last seen", instead of vanishing.
    Text(
        r.fps.roundToInt().toString(), style = MaterialTheme.typography.displayLarge.copy(fontSize = 48.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold),
        color = if (r.stale) Palette.Muted else Palette.Text, maxLines = 1,
    )
    Spacer(Modifier.width(10.dp))
    Column {
        Text(
            target?.let { Tx.s(R.string.monitor_target, it.roundToInt().toString()) } ?: Tx.s(R.string.monitor_mini_display),
            style = MaterialTheme.typography.titleSmall, color = Palette.Muted, maxLines = 1,
        )
        Text(
            if (r.stale) Tx.s(R.string.monitor_hub_stale) else Tx.s(if (r.game) R.string.monitor_game_fps else R.string.monitor_display_fps),
            style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1,
        )
    }
}

/** Out of a game: the time and the date where the frame rate would be. */
@Composable
private fun Clock(snap: Snapshot) {
    val at = if (snap.at > 0) snap.at else System.currentTimeMillis()
    val locale = io.github.zahakj.tandem.Lang.locale
    val h24 = android.text.format.DateFormat.is24HourFormat(Tx.context)
    Text(
        java.text.SimpleDateFormat(if (h24) "H:mm" else "h:mm", locale).format(Date(at)),
        style = MaterialTheme.typography.displayLarge.copy(fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold), maxLines = 1,
    )
    Spacer(Modifier.width(10.dp))
    if (!h24) Text(java.text.SimpleDateFormat("a", locale).format(Date(at)), style = MaterialTheme.typography.titleSmall, color = Palette.Muted, maxLines = 1)
}

/**
 * The refresh rate (AYN's "60 FPS mode"), the performance mode and the fan, each a labelled chip: A (or a tap) moves it
 * to the next.
 */
@Composable
private fun Chips(hub: Hub, fanPct: Int?) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (item in hub.chips()) {
            val label = Tx.s(when (item) { HubItem.Perf -> R.string.monitor_hub_perf; HubItem.Fan -> R.string.monitor_hub_fan; else -> R.string.monitor_hub_refresh })
            val (_, word) = when (item) {
                HubItem.Perf -> Glyph.Rocket to (hub.choices(item).firstOrNull { it.first == hub.value(item) }?.second ?: "–")
                // The mode, and how hard the fan runs now (AYN's FAN %).
                HubItem.Fan -> Glyph.Fan to ((hub.choices(item).firstOrNull { it.first == hub.value(item) }?.second ?: hub.value(item)?.let { io.github.zahakj.tandem.PerformancePlan.fanName(it) } ?: "–") +
                    (fanPct?.let { " · " + Tx.s(R.string.common_percent, it) } ?: ""))
                else -> Glyph.Hz to (hub.value(item)?.let { Tx.s(R.string.monitor_hz, it) } ?: "–")
            }
            val shape = RoundedCornerShape(50)
            // A control, plainly: an outline even unhighlighted, and the cycle mark A turns.
            Row(
                Modifier.height(44.dp).clip(shape).background(Palette.Text.copy(alpha = 0.06f))
                    .border(1.dp, Palette.Text.copy(alpha = 0.16f), shape).lit(hub.isAt(item), shape)
                    .clickable { hub.tap(item) }.padding(start = 14.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1)
                    Text("\u2068$word\u2069", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(14.dp)) { GlyphIcon(Glyph.Refresh, Palette.Accent) }
            }
        }
    }
}

@Composable
private fun Chip(text: String, dot: Color? = null) {
    Row(
        Modifier.height(24.dp).clip(CircleShape).background(Palette.Text.copy(alpha = 0.07f)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) { Box(Modifier.size(7.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(6.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = Palette.Text.copy(alpha = 0.85f), maxLines = 1)
    }
}

/** The cover (or Pip), the game's title (or the handheld's name) and a few chips; Pip in the corner. */
@Composable
private fun Top(snap: Snapshot, game: NowPlaying?, warmth: Warmth?, face: PipFace) {
    Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
        val cover = game?.box?.let { rememberCover(it) }
        if (cover != null) {
            androidx.compose.foundation.Image(
                cover, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)),
            )
        } else {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Palette.Card), contentAlignment = Alignment.Center) {
                MonitorPip(face, 44.dp)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                game?.title?.takeIf { it.isNotBlank() } ?: android.os.Build.MODEL,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (game != null) Chip(Tx.s(R.string.monitor_hub_live), Palette.Accent)
                else snap.battery?.let { Chip(Tx.s(R.string.monitor_battery, it)) }
                warmth?.let {
                    Chip(Tx.s(when (it) { Warmth.Cool -> R.string.monitor_hub_cool; Warmth.Warm -> R.string.monitor_hub_warm; Warmth.Hot -> R.string.monitor_hub_hot }), warmthColor(it))
                }
            }
        }
        // Pip keeps the corner while a cover has the avatar's place.
        if (cover != null) { Spacer(Modifier.width(10.dp)); MonitorPip(face, 48.dp) }
    }
}

/** A game's cover from Tandem's art, read off the main thread once per path. */
@Composable
private fun rememberCover(path: String): androidx.compose.ui.graphics.ImageBitmap? {
    val state = androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, path) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(path, o)
                var sample = 1
                while (o.outWidth / (sample * 2) >= 192 && o.outHeight / (sample * 2) >= 192) sample *= 2
                android.graphics.BitmapFactory.decodeFile(path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }
    }
    return state.value
}

/**
 * The last seconds' frame times, one bar a frame, off-beat ones in peach; the target dashed and the 1 % low's frame
 * time as a thin line. The verdict heads it. With no game, a quiet line says where the frames will be.
 */
@Composable
private fun Graph(snap: Snapshot, timing: Boolean, readout: Readout?) {
    val f = snap.frames
    // In a game the card keeps its size whether frames come or not: nothing below it jumps.
    Column(Modifier.fillMaxWidth().height(if (timing) 108.dp else 60.dp).clip(RoundedCornerShape(16.dp)).background(Palette.Card).padding(horizontal = 14.dp, vertical = 10.dp)) {
        if (!timing || f == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    Tx.s(if (!snap.access) R.string.monitor_v_no_access else if (timing) R.string.monitor_hub_no_frames else R.string.monitor_hub_no_game), style = MaterialTheme.typography.titleSmall,
                    color = Palette.Muted, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            return@Column
        }
        val (verdict, color) = verdictText(snap.verdict)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
            Text(verdict, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            val fps = readout?.fps ?: snap.headline ?: 0f
            val aim = readout?.target ?: snap.peanuts?.targetFps ?: f.target
            val onPace = snap.verdict.kind == VerdictKind.Smooth || (aim > 0f && fps >= aim * 0.95f)
            Spacer(Modifier.width(10.dp))
            Text(
                Tx.s(if (onPace) R.string.monitor_hub_on_pace else R.string.monitor_hub_behind), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Palette.readable(if (onPace) Palette.Mint else Palette.Peach), maxLines = 1,
            )
        }
        Spacer(Modifier.height(4.dp))
        val times = snap.graph
        val refreshMs = if (snap.refreshHz > 0f) 1000f / snap.refreshHz else 0f
        val bar = Palette.Accent
        val off = Palette.Peach
        val line = Palette.Muted
        val lowColor = Palette.Sky
        val low = snap.peanuts?.low1 ?: snap.low1
        Canvas(Modifier.weight(1f).fillMaxWidth().mirroredInRtl()) {
            if (times.isEmpty()) return@Canvas
            val target = if (f.target > 0f) 1000f / f.target else f.p50
            val top = maxOf(target * 2.2f, f.p99 * 1.15f).coerceAtMost(250f).coerceAtLeast(20f)
            val total = times.sum()
            var x = size.width
            val gap = 1.dp.toPx()
            for (i in times.indices.reversed()) {
                val ms = times[i]
                val w = size.width * ms / total
                val h = size.height * (ms / top).coerceAtMost(1f)
                val beat = io.github.zahakj.tandem.monitor.FrameMath.offBeat(ms, refreshMs, f.cadence)
                drawRect(if (beat) off else bar.copy(alpha = 0.75f), Offset(x - w + gap / 2, size.height - h), Size((w - gap).coerceAtLeast(gap), h))
                x -= w
                if (x <= 0f) break
            }
            val y = size.height * (1f - (target / top).coerceAtMost(1f))
            drawLine(line, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            if (low != null && low > 0f) {
                val ly = size.height * (1f - ((1000f / low) / top).coerceAtMost(1f))
                drawLine(lowColor, Offset(0f, ly), Offset(size.width, ly), strokeWidth = 1.2.dp.toPx())
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("- - " + Tx.s(R.string.monitor_hub_target), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1)
            Spacer(Modifier.width(14.dp))
            Box(Modifier.width(12.dp).height(2.dp).background(lowColor))
            Spacer(Modifier.width(6.dp))
            Text(Tx.s(R.string.monitor_hub_low), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text(
                Tx.s(R.string.monitor_judder, String.format(java.util.Locale.ROOT, "%.1f", f.stdev), (f.offCadence * 100).roundToInt()),
                style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1,
            )
        }
    }
}

/** One number: its value (and a smaller second one), an icon and a name, and a thin bar for how full it is. */
private class Stat(val value: String?, val extra: String?, val glyph: Glyph, val label: String, val fill: Float?, val color: Color? = null)

@Composable
private fun Cards(snap: Snapshot, game: NowPlaying?, timing: Boolean) {
    val ctx = Tx.context
    val f = snap.frames
    val target = snap.peanuts?.targetFps ?: f?.target
    val low = snap.peanuts?.low1 ?: snap.low1
    val hot = hottest(snap)
    val core = snap.cores.mapNotNull { it.khz }.maxOrNull()
    val coreMax = snap.cores.mapNotNull { it.maxKhz }.maxOrNull()
    fun ghz(khz: Long) = String.format(java.util.Locale.ROOT, "%.1f", khz / 1e6f)
    fun size(b: Long) = android.text.format.Formatter.formatShortFileSize(ctx, b)
    val m = snap.mem
    val now = if (snap.at > 0) snap.at else System.currentTimeMillis()
    val first = if (timing) listOf(
        Stat(f?.let { Tx.s(R.string.monitor_ms, String.format(java.util.Locale.ROOT, "%.1f", it.p50)) }, null, Glyph.Timer, Tx.s(R.string.monitor_hub_frame),
            if (f != null && target != null && target > 0f) ((1000f / target) / f.p50).coerceIn(0f, 1f) else null),
        Stat(low?.roundToInt()?.toString(), null, Glyph.Gauge, Tx.s(R.string.monitor_hub_low), if (low != null && target != null && target > 0f) (low / target).coerceIn(0f, 1f) else null),
    ) else {
        val (free, total) = SystemControls.storage()
        listOf(
            Stat(snap.battery?.let { Tx.s(R.string.common_percent, it) }, if (snap.power?.charging == true) "⚡" else null, Glyph.Battery, Tx.s(R.string.widgets_battery), snap.battery?.let { it / 100f }),
            Stat(if (total > 0) size(free) else null, null, Glyph.Drive, Tx.s(R.string.monitor_hub_storage), if (total > 0) (1f - free.toFloat() / total) else null),
        )
    }
    val rest = listOf(
        Stat(snap.gpuBusy?.let { Tx.s(R.string.common_percent, it) }, snap.gpuMhz?.let { Tx.s(R.string.monitor_mhz, it) }, Glyph.Monitor, Tx.s(R.string.monitor_gpu), snap.gpuBusy?.let { it / 100f }),
        Stat(core?.let { Tx.s(R.string.monitor_hub_ghz, ghz(it)) }, null, Glyph.Bolt, Tx.s(R.string.monitor_cpu), if (core != null && coreMax != null && coreMax > 0) core.toFloat() / coreMax else null),
        Stat(hot?.let { Tx.s(R.string.monitor_celsius, it.roundToInt().toString()) }, snap.fanPct?.let { Tx.s(R.string.monitor_hub_fan_pct, it) }, Glyph.Fan, Tx.s(R.string.monitor_heat), hot?.let { (it / 100f).coerceIn(0f, 1f) }, warmthColor(Warmth.of(hot))),
        Stat(snap.power?.let { Tx.s(R.string.monitor_watts, String.format(java.util.Locale.ROOT, "%.1f", it.watts)) }, snap.battery?.let { Tx.s(R.string.common_percent, it) }, Glyph.Battery, Tx.s(R.string.monitor_power), snap.battery?.let { it / 100f }),
        // As AYN shows it: what is free; the bar fills with what is used.
        Stat(m?.let { size(it.available) }, null, Glyph.Memory, Tx.s(R.string.monitor_hub_ram_free), m?.usedFraction),
        if (game != null) Stat(NowPlaying.clock(game.played(now)), null, Glyph.Clock, Tx.s(R.string.monitor_hub_run), null)
        else Stat(NowPlaying.clock(android.os.SystemClock.elapsedRealtime()), null, Glyph.Clock, Tx.s(R.string.monitor_hub_uptime), null),
    )
    val all = first + rest
    Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
        for (row in all.chunked(4)) {
            Row(Modifier.fillMaxWidth().height(62.dp), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                for (s in row) StatCard(s, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun StatCard(s: Stat, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Palette.Card).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("⁨${s.value ?: "–"}⁩", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = s.color ?: Palette.Text, maxLines = 1)
            s.extra?.let {
                Spacer(Modifier.width(5.dp))
                Text("⁨$it⁩", style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(13.dp)) { GlyphIcon(s.glyph, Palette.Muted) }
            Spacer(Modifier.width(6.dp))
            Text(s.label, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Palette.Text.copy(alpha = if (s.fill != null) 0.08f else 0f))) {
            s.fill?.let { Box(Modifier.fillMaxWidth(it.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(s.color ?: Palette.Accent)) }
        }
    }
}

// ---- controls ----

@Composable
private fun Controls(hub: Hub) {
    val d = hub.device
    fun pct(v: Int, max: Int) = Tx.s(R.string.common_percent, v * 100 / max.coerceAtLeast(1))
    // Fixed heights; the room left is spread between them.
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Toggles(hub, Modifier.height(92.dp))
        // AYN's Mode page: each screen's brightness and each screen's volume, two to a line.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Gap)) {
            Slider(hub, HubItem.Brightness, Glyph.Dim, d.brightness, BRIGHT_STEPS, pct(d.brightness, BRIGHT_STEPS), Modifier.weight(1f), Tx.s(R.string.monitor_hub_top))
            d.bottomBrightness?.let { Slider(hub, HubItem.BottomBrightness, Glyph.Dim, it, BRIGHT_STEPS, pct(it, BRIGHT_STEPS), Modifier.weight(1f), Tx.s(R.string.monitor_hub_bottom)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Gap)) {
            Slider(hub, HubItem.Volume, Glyph.Volume, d.volume, d.maxVolume, pct(d.volume, d.maxVolume), Modifier.weight(1f), Tx.s(R.string.monitor_hub_top))
            d.bottomVolume?.let { Slider(hub, HubItem.BottomVolume, Glyph.Volume, it, io.github.zahakj.tandem.monitor.DevicePlan.BOTTOM_VOLUME_MAX, pct(it, io.github.zahakj.tandem.monitor.DevicePlan.BOTTOM_VOLUME_MAX), Modifier.weight(1f), Tx.s(R.string.monitor_hub_bottom)) }
        }
        for (st in hub.settings()) SettingRow(hub, st)
    }
}

/** One switch on its own line: its name, and a switch for on and off or the value with arrows. */
@Composable
private fun SettingRow(hub: Hub, s: HubSetting) {
    val item = HubItem.Setting(s)
    Row(
        Modifier.fillMaxWidth().height(40.dp).clip(RowShape).lit(hub.isAt(item)).clickable { hub.tap(item) }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(hub.settingName(s), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (hub.isToggle(s)) Switch(hub.value(item) == 1)
        else {
            val word = hub.choices(item).firstOrNull { it.first == hub.value(item) }?.second ?: "–"
            Arrow("‹", hub.isAt(item))
            Text("\u2068$word\u2069", style = MaterialTheme.typography.labelLarge, color = Palette.Text, maxLines = 1, modifier = Modifier.padding(horizontal = 10.dp))
            Arrow("›", hub.isAt(item))
        }
    }
}

@Composable
private fun CloseButton(hub: Hub) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).background(Palette.Text.copy(alpha = 0.05f)).clickable { hub.onPad(io.github.zahakj.tandem.monitor.Pad.Start) },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(16.dp)) { GlyphIcon(Glyph.Close, Palette.Muted) } }
}

private fun glyphOf(q: HubQuick): Glyph = when (q) {
    HubQuick.Wifi -> Glyph.Wifi
    HubQuick.Bluetooth -> Glyph.Bluetooth
    HubQuick.Vibrate -> Glyph.Vibrate
    HubQuick.Bypass -> Glyph.Plug
    HubQuick.Led -> Glyph.Sparkle
    HubQuick.Clean -> Glyph.Broom
}

/** The switches people flip: round, the disc filled in the accent when on; Clean memory is an action (no fill). */
@Composable
private fun Toggles(hub: Hub, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (q in hub.quick()) {
            val item = HubItem.Quick(q)
            val s = hub.settingOf(q)
            val on = s != null && hub.value(HubItem.Setting(s)) == 1
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(shape).lit(hub.isAt(item), shape).clickable { hub.tap(item) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(if (on) Palette.Accent else Palette.Text.copy(alpha = 0.07f)),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(20.dp)) { GlyphIcon(glyphOf(q), if (on) Palette.OnAccent else Palette.Text) } }
                Spacer(Modifier.height(6.dp))
                Text(
                    hub.quickName(q), style = MaterialTheme.typography.labelMedium.copy(lineHeight = 14.sp), color = if (on) Palette.Text else Palette.Muted,
                    minLines = 2, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
        }
    }
}

/** A compact level: its icon, the track, the value. Left and Right step it; a tap on the track sets it there. */
@Composable
private fun Slider(hub: Hub, item: HubItem, glyph: Glyph, level: Int, max: Int, value: String, modifier: Modifier, label: String? = null) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(modifier.height(38.dp).clip(RowShape).lit(hub.isAt(item)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp)) { GlyphIcon(glyph, Palette.Muted) }
        Spacer(Modifier.width(8.dp))
        label?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, modifier = Modifier.padding(end = 10.dp)) }
        Box(
            Modifier.weight(1f).fillMaxHeight().pointerInput(max, rtl) {
                detectTapGestures { p ->
                    val f = (p.x / size.width).coerceIn(0f, 1f).let { if (rtl) 1f - it else it }
                    hub.tapChoice(item, (f * max).roundToInt())
                }
            },
            contentAlignment = Alignment.CenterStart,
        ) {
            val f = (level / max.toFloat()).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Palette.Text.copy(alpha = 0.1f)))
            Box(Modifier.fillMaxWidth(f).height(6.dp).clip(CircleShape).background(Palette.Accent))
        }
        Text(value, style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1, modifier = Modifier.width(52.dp).padding(start = 10.dp))
    }
}

/** One of the bar's buttons: Controls, the screens (its current state, a press steps it), Tandem, Close game. */
@Composable
private fun RowScope.BarButton(hub: Hub, item: HubItem) {
    val (glyph, word) = when (item) {
        HubItem.CycleScreens -> Glyph.Screens to hub.screensName(hub.device.screens ?: 0)
        HubItem.ToTandem -> Glyph.Home to Tx.s(R.string.monitor_hub_to_tandem)
        HubItem.CloseGame -> Glyph.CloseWindow to Tx.s(R.string.monitor_hub_close_game)
        else -> Glyph.Sliders to hub.sectionName(HubSection.Controls)
    }
    val armed = item == HubItem.CloseGame && hub.closing != null
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.weight(1f).fillMaxHeight().clip(shape).background(if (armed) Palette.Peach.copy(alpha = 0.18f) else Palette.Text.copy(alpha = 0.05f))
            .lit(hub.isAt(item), shape).clickable { hub.tap(item) }.padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(16.dp)) { GlyphIcon(glyph, if (armed) Palette.Peach else Palette.Muted) }
        Spacer(Modifier.width(7.dp))
        FitText(word, MaterialTheme.typography.labelLarge)
    }
}

// ---- sections ----

@Composable
private fun Header(hub: Hub) {
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(Palette.Text.copy(alpha = 0.06f)).clickable { hub.onPad(io.github.zahakj.tandem.monitor.Pad.B) },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(18.dp)) { GlyphIcon(Glyph.Back, Palette.Text) } }
        Spacer(Modifier.width(14.dp))
        Text(hub.sectionName(hub.section), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun Arrow(symbol: String, shown: Boolean) {
    // Arrows point where Left and Right step: mirrored with the text in right to left.
    val s = if (LocalLayoutDirection.current == LayoutDirection.Rtl) (if (symbol == "‹") "›" else "‹") else symbol
    Text(s, style = MaterialTheme.typography.titleMedium, color = if (shown) Palette.Muted else Color.Transparent, maxLines = 1)
}

@Composable
private fun Switch(on: Boolean) {
    Box(
        Modifier.width(44.dp).height(26.dp).clip(CircleShape).background(if (on) Palette.Accent else Palette.Text.copy(alpha = 0.14f)).padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(20.dp).clip(CircleShape).background(if (on) Palette.OnAccent else Palette.Text.copy(alpha = 0.75f))) }
}

/** What a switch just did, for a few seconds. */
@Composable
private fun Note(hub: Hub, modifier: Modifier) {
    val note = hub.note ?: return
    LaunchedEffect(note) { delay(3_500); if (hub.note == note) hub.note = null }
    Text(
        note, style = MaterialTheme.typography.labelLarge, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.offset(y = 0.dp).clip(CircleShape).background(Palette.CardHigh).padding(horizontal = 18.dp, vertical = 9.dp),
    )
}

/**
 * The small frame-rate pill while a game plays (Settings › Tandem Monitor): the rate and a dot for how it goes, see-through
 * over the companion, at the top of the bottom screen. A tap opens the whole monitor. Held readings show quieter.
 */
@Composable
fun FpsPill(readout: Readout?, onTap: () -> Unit) {
    Row(
        Modifier.padding(top = 8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = onTap)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val live = readout != null && !readout.stale
        val onPace = readout?.target?.let { readout.fps >= it * 0.95f } ?: true
        Box(Modifier.size(7.dp).clip(CircleShape).background(if (!live) Palette.Muted else if (onPace) Palette.Mint else Palette.Peach))
        Spacer(Modifier.width(7.dp))
        Text(readout?.fps?.roundToInt()?.toString() ?: "–", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Color.White.copy(alpha = if (live) 1f else 0.6f), maxLines = 1)
        Spacer(Modifier.width(4.dp))
        Text(Tx.s(R.string.monitor_mini_display), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
    }
}
