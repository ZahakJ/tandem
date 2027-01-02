package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.Page
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.monitor.Hub
import io.github.zahakj.tandem.monitor.HubItem
import io.github.zahakj.tandem.monitor.HubQuick
import io.github.zahakj.tandem.monitor.HubSection
import io.github.zahakj.tandem.monitor.HubSetting
import io.github.zahakj.tandem.monitor.MonitorSettings
import io.github.zahakj.tandem.monitor.MoodHold
import io.github.zahakj.tandem.monitor.NowPlaying
import io.github.zahakj.tandem.monitor.PipFace
import io.github.zahakj.tandem.monitor.Readout
import io.github.zahakj.tandem.monitor.Snapshot
import io.github.zahakj.tandem.monitor.VerdictKind
import io.github.zahakj.tandem.monitor.Warmth
import io.github.zahakj.tandem.monitor.ZoneKind
import io.github.zahakj.tandem.ui.SystemControls.BRIGHT_STEPS
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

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
private val RowShape = ButtonShape
private val Gap = 8.dp
/** The least room between the monitor's rows. */
private val MinGap = 6.dp

/** Spread like SpaceBetween, but never closer than [min]. */
private class SpreadAtLeast(private val min: androidx.compose.ui.unit.Dp) : Arrangement.Vertical {
    override val spacing = min
    override fun androidx.compose.ui.unit.Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        val n = sizes.size
        if (n == 0) return
        val gap = if (n > 1) maxOf(min.roundToPx(), (totalSize - sizes.sum()) / (n - 1)) else 0
        var y = 0
        for (i in 0 until n) { outPositions[i] = y; y += sizes[i] + gap }
    }
}

@Composable
fun MonitorHub(
    hub: Hub, snap: Snapshot, settings: MonitorSettings, lastPress: String?, modifier: Modifier = Modifier, playing: NowPlaying? = null,
    readout: Readout? = null, ground: Boolean = true, page: Page = BuiltIn.monitor,
) {
    // In the companion it lies on the companion's own ground, under its tabs, as the companion's other views do.
    Box(modifier.fillMaxSize().then(if (ground) Modifier.background(Palette.Night) else Modifier)) {
        // In the companion its edges line up with the companion's tabs above (14 dp in from the screen's).
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(horizontal = if (ground) 20.dp else 14.dp, vertical = 14.dp)) {
            if (hub.section == HubSection.Home) Home(hub, snap, readout, playing, settings, lastPress, status = ground, page = page)
            else {
                // The companion's tabs already have B Back: no second back button here.
                Header(hub, back = ground)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) { Controls(hub) }
            }
        }
        Note(hub, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp))
    }
}

/** The highlight: a soft fill and a thin ring in the accent. */
private fun Modifier.lit(on: Boolean, shape: RoundedCornerShape = RowShape): Modifier =
    if (on) border(2.5.dp, Palette.Accent, shape).background(Palette.Text.copy(alpha = 0.10f), shape) else this

// ---- home: the monitor ----

private fun hottest(s: Snapshot): Float? = listOfNotNull(s.temps[ZoneKind.Cpu], s.temps[ZoneKind.Gpu]).maxOrNull() ?: s.temps.values.maxOrNull()

private fun warmthColor(w: Warmth?): Color = when (w) { Warmth.Hot -> Palette.Peach; Warmth.Warm -> Palette.Butter; else -> Palette.Mint }

@Composable
private fun Home(hub: Hub, snap: Snapshot, readout: Readout?, playing: NowPlaying?, settings: MonitorSettings, lastPress: String?, status: Boolean = true, page: Page = BuiltIn.monitor) {
    // A game is on while there is a reading, live or held over: the page never flips between a game and none.
    val timing = readout != null
    // Before the first sample (snap.at 0) the game being played is trusted: never a flash of "no game".
    val game = playing?.takeIf { timing || (it.pkg != null && (it.pkg == snap.pkg || snap.at == 0L)) }
    // Sticky (Warmth.held): a zone hovering at a line doesn't flip the chip back and forth.
    val warmthWas = remember { arrayOfNulls<Warmth>(1) }
    val warmth = remember(snap) { Warmth.held(hottest(snap), warmthWas[0]).also { warmthWas[0] = it } }
    // Pip's face is held by the sampler (MoodHold: a smoothed mood that changes only on a sustained shift); a
    // snapshot without one (the screenshots) gets this sample's.
    val face = snap.face ?: PipFace.of(
        timing && readout?.stale != true,
        MoodHold.instant(readout?.fps ?: snap.headline, readout?.target ?: snap.target, snap.verdict.kind == VerdictKind.Uneven || (snap.frames?.stutters ?: 0) >= 2),
        warmth, snap.verdict.kind == VerdictKind.Thermal,
    )
    LaunchedEffect(game?.pkg, game?.title) { hub.game = game?.pkg?.let { it to game.title.ifBlank { it } } }
    // Fixed heights; the room left is spread between them, never less than a small gap. Where the screen is short
    // (a bar above, a smaller window) the graph gives up height first, so no card ever touches the next.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        // The page's rows, top to bottom (bottom/Bottom.kt): each as tall as it has always been. The built-in page is
        // the title, the rate beside the chips, the graph, the readings and the bar.
        val rows = page.rows()
        fun set(p: Piece) = p.dial("set").takeIf { p.kind == Kinds.BUTTONS }
        fun tall(row: List<Piece>) = when {
            row.any { it.kind == Kinds.GRAPH } -> 0.dp
            row.any { it.kind == Kinds.TITLE } -> 58.dp
            row.any { it.kind == Kinds.FRAMES || set(it) == "chips" } -> 52.dp
            row.any { it.kind == Kinds.READINGS } -> 132.dp
            row.any { set(it) == "bar" } -> 38.dp
            else -> RowH
        }
        val sets = rows.flatten().mapNotNull(::set).toSet()
        androidx.compose.runtime.SideEffect { if (hub.shows != sets) hub.shows = sets }
        val extra = (if (status) 1 else 0) + rows.size - 1
        var fixed = (if (status) 16.dp else 0.dp) + (if (settings.debug && lastPress != null) 16.dp else 0.dp)
        for (r in rows) fixed += tall(r)
        val graphH = (maxHeight - fixed - MinGap * extra).coerceIn(56.dp, if (timing) 108.dp else 60.dp)
        Column(Modifier.fillMaxSize(), verticalArrangement = SpreadAtLeast(MinGap)) {
            // In the companion its tabs are the top line: no status line of its own (it gives the graph the room).
            if (status) Status(snap, timing)
            for (row in rows) when {
                row.any { it.kind == Kinds.TITLE } -> Top(snap, game, warmth, face)
                row.any { it.kind == Kinds.FRAMES || set(it) == "chips" } -> Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                    // A steady room for the rate, whatever its figures and words: the chips beside it never move.
                    if (row.any { it.kind == Kinds.FRAMES }) Row(Modifier.widthIn(min = 150.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (readout != null) Rate(readout, snap.refreshHz) else Clock(snap)
                    }
                    Spacer(Modifier.weight(1f))
                    if (row.any { set(it) == "chips" }) Chips(hub, snap.fanPct)
                }
                row.any { it.kind == Kinds.GRAPH } -> Graph(snap, timing, readout, graphH)
                row.any { it.kind == Kinds.READINGS } -> Cards(snap, game, timing)
                row.any { set(it) == "bar" } -> Row(Modifier.fillMaxWidth().height(38.dp), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    for (b in hub.bar()) BarButton(hub, b)
                }
                else -> EmptyPlace(Modifier.fillMaxWidth().height(RowH))
            }
            if (settings.debug && lastPress != null) Text(lastPress, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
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
        snap.battery?.let { Tx.s(R.string.common_percent, it) },
    )
    Row(Modifier.fillMaxWidth().height(16.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        val charging = snap.battery != null && snap.power?.charging == true
        val style = MaterialTheme.typography.labelMedium
        Text((if (charging) parts.dropLast(1) else parts).joinToString("   ·   ") { "⁨$it⁩" }, style = style, color = Palette.Muted, maxLines = 1)
        // The bolt is a drawing of its own, not part of the words: in Arabic it would land away from its number.
        if (charging) {
            Text("·", Modifier.padding(horizontal = 9.dp), style = style, color = Palette.Muted, maxLines = 1)
            ChargeBolt(style, Palette.Muted)
            Spacer(Modifier.width(2.dp))
            Text("⁨${parts.last()}⁩", style = style, color = Palette.Muted, maxLines = 1)
        }
    }
}

/** The frame rate and what it aims at (the game's beat, else the screen's refresh rate). */
@Composable
private fun Rate(r: Readout, refreshHz: Float) {
    val target = r.target ?: refreshHz.takeIf { it > 0f }
    // A reading held over shows quieter, with "last seen", instead of vanishing.
    Text(
        r.fps.roundToInt().toString(), style = MaterialTheme.typography.displayLarge.copy(fontSize = 48.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
        color = if (r.stale) Palette.Muted else Palette.Text, maxLines = 1, modifier = Modifier.widthIn(min = 56.dp),
    )
    Spacer(Modifier.width(10.dp))
    // Frame generation on: the big number is real frames only; the chip says so and the made-up ones show beneath.
    if (r.fg) { FgChip(); Spacer(Modifier.width(8.dp)) }
    Column {
        Text(
            target?.let { Tx.s(R.string.monitor_target, it.roundToInt().toString()) } ?: Tx.s(R.string.monitor_mini_display),
            style = MaterialTheme.typography.titleSmall, color = Palette.Muted, maxLines = 1,
        )
        val gen = r.generated
        Text(
            when {
                r.stale -> Tx.s(R.string.monitor_hub_stale)
                // Beside the FG chip the number says it; the whole sentence pushed the fan off the row.
                gen != null -> "\u2068+${gen.roundToInt()}\u2069"
                // The game capped itself under the screen's rate (a cutscene at 30): "of 30", the game's own cap.
                r.cap -> Tx.s(R.string.monitor_game_cap)
                else -> Tx.s(if (r.game) R.string.monitor_game_fps else R.string.monitor_display_fps)
            },
            style = MaterialTheme.typography.labelMedium, color = if (gen != null && !r.stale) Palette.readable(Palette.Butter) else Palette.Muted, maxLines = 1,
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
            val shape = ButtonShape
            // A control, plainly: an outline even unhighlighted, and the cycle mark A turns.
            Row(
                Modifier.height(44.dp).clip(shape).background(Palette.Text.copy(alpha = 0.06f))
                    .border(1.dp, Palette.Text.copy(alpha = 0.16f), shape).lit(hub.isAt(item), shape)
                    .clickable { hub.tap(item) }.padding(start = 14.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1)
                    Text("\u2068$word\u2069", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), maxLines = 1)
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
        Modifier.height(24.dp).clip(MarkShape).background(Palette.Text.copy(alpha = 0.07f)).padding(horizontal = 9.dp),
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
                android.graphics.BitmapFactory.decodeFile(path, android.graphics.BitmapFactory.Options().apply { inSampleSize = io.github.zahakj.tandem.data.Shrink.held(o.outWidth, o.outHeight, sample) })?.asImageBitmap()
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
private fun Graph(snap: Snapshot, timing: Boolean, readout: Readout?, height: androidx.compose.ui.unit.Dp = if (timing) 108.dp else 60.dp) {
    val f = snap.frames
    // In a game the card keeps its size whether frames come or not: nothing below it jumps.
    Column(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(16.dp)).background(Palette.Card).padding(horizontal = 14.dp, vertical = 10.dp)) {
        // Nothing read yet: an empty card, never the Shizuku hint before a read has failed.
        if (snap.at == 0L) return@Column
        if (!timing || f == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    Tx.s(if (!snap.timed) R.string.monitor_v_no_access else if (timing) R.string.monitor_hub_no_frames else R.string.monitor_hub_no_game), style = MaterialTheme.typography.titleSmall,
                    color = Palette.Muted, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            return@Column
        }
        // The word says what the bars show, and where it is smooth a single late one raises no alarm.
        val seen = verdictSeen(snap)
        val (verdict, color) = verdictText(seen)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
            Text(verdict, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            // Real frames against what real frames aim at: frame generation's made-up ones never make a game look on pace.
            val fps = readout?.fps ?: snap.headline ?: 0f
            val aim = readout?.target ?: snap.target ?: 0f
            val onPace = seen.kind == VerdictKind.Smooth || (aim > 0f && fps >= aim * 0.95f)
            Spacer(Modifier.width(10.dp))
            Text(
                Tx.s(if (onPace) R.string.monitor_hub_on_pace else R.string.monitor_hub_behind), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Palette.readable(if (onPace) Palette.Mint else Palette.Peach), maxLines = 1,
            )
        }
        Spacer(Modifier.height(4.dp))
        val lowColor = Palette.Sky
        // The same live graph as the full panel (LiveGraph.kt): scrolling in real time, newest on the right.
        LiveFrameGraph(snap, Modifier.weight(1f).fillMaxWidth(), bar = Palette.Accent, off = if (seen.kind == VerdictKind.Smooth) Palette.Accent else Palette.Peach, line = Palette.Muted, lowFps = snap.lowFps, lowColor = lowColor)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("- - " + Tx.s(R.string.monitor_hub_target), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1)
            Spacer(Modifier.width(14.dp))
            Box(Modifier.width(12.dp).height(2.dp).background(lowColor))
            Spacer(Modifier.width(6.dp))
            Text(Tx.s(R.string.monitor_hub_low), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1)
            Spacer(Modifier.weight(1f))
            // Bars of shown frames (no game ring) with frame generation on: said plainly, made-up ones among them.
            val note = if (snap.fg && !graphIsGame(snap)) Tx.s(R.string.monitor_fg_graph) else judder(snap)?.first
            if (note != null) {
                Text(
                    note, style = MaterialTheme.typography.labelSmall, color = if (snap.fg) Palette.readable(Palette.Butter) else Palette.Muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
    }
}

/** One number: its value (and a smaller second one), an icon and a name, and a thin bar for how full it is. */
internal class Stat(val value: String?, val extra: String?, val glyph: Glyph, val label: String, val fill: Float?, val color: Color? = null, val charging: Boolean = false)

/**
 * One reading as the Monitor says it, by its name (Kinds.READS, Kinds.MORE_READS). [timing]: a game's frames are being
 * counted; without that the battery and the storage have the place of the frame time and the 1 % low. [run]: how long this
 * run has been, null with no game (then how long the device has been on).
 */
internal fun statOf(what: String, snap: Snapshot, run: String?, timing: Boolean): Stat {
    fun one(v: Float) = String.format(java.util.Locale.ROOT, "%.1f", v)
    val target = snap.target?.takeIf { it > 0f }
    return when (what) {
        // Real frames only (frame generation's made-up ones left out): their target, 1 % low and frame time.
        "frame" -> if (timing) frameMs(snap).let { frame -> Stat(frame?.let { Tx.s(R.string.monitor_ms, one(it)) }, null, Glyph.Timer, Tx.s(R.string.monitor_hub_frame), if (frame != null && frame > 0f && target != null) ((1000f / target) / frame).coerceIn(0f, 1f) else null) }
            else Stat(snap.battery?.let { Tx.s(R.string.common_percent, it) }, null, Glyph.Battery, Tx.s(R.string.widgets_battery), snap.battery?.let { it / 100f }, charging = snap.power?.charging == true)
        "low" -> if (timing) snap.lowFps.let { low -> Stat(low?.roundToInt()?.toString(), null, Glyph.Gauge, Tx.s(R.string.monitor_hub_low), if (low != null && target != null) (low / target).coerceIn(0f, 1f) else null) }
            else SystemControls.storage().let { (free, total) -> Stat(if (total > 0) io.github.zahakj.tandem.Tx.size(free) else null, null, Glyph.Drive, Tx.s(R.string.monitor_hub_storage), if (total > 0) (1f - free.toFloat() / total) else null) }
        // Without a shell to read the GPU, the game's own GPU time a frame (Peanuts+ says it).
        "gpu" -> Stat(
            snap.gpuBusy?.let { Tx.s(R.string.common_percent, it) } ?: snap.peanuts?.gpuMs?.let { Tx.s(R.string.monitor_ms, one(it)) },
            snap.gpuMhz?.let { Tx.s(R.string.monitor_mhz, it) }, Glyph.Monitor, Tx.s(R.string.monitor_gpu),
            snap.gpuBusy?.let { it / 100f } ?: snap.peanuts?.gpuMs?.let { ms -> target?.let { (ms * it / 1000f).coerceIn(0f, 1f) } },
        )
        "cpu" -> {
            val core = snap.cores.mapNotNull { it.khz }.maxOrNull(); val most = snap.cores.mapNotNull { it.maxKhz }.maxOrNull()
            Stat(core?.let { Tx.s(R.string.monitor_hub_ghz, one(it / 1e6f)) }, null, Glyph.Bolt, Tx.s(R.string.monitor_cpu), if (core != null && most != null && most > 0) core.toFloat() / most else null)
        }
        "heat" -> hottest(snap).let { hot -> Stat(hot?.let { Tx.s(R.string.monitor_celsius, it.roundToInt().toString()) }, snap.fanPct?.let { Tx.s(R.string.monitor_hub_fan_pct, it) }, Glyph.Fan, Tx.s(R.string.monitor_heat), hot?.let { (it / 100f).coerceIn(0f, 1f) }, warmthColor(Warmth.of(hot))) }
        "fan" -> Stat(snap.fanPct?.let { Tx.s(R.string.common_percent, it) }, null, Glyph.Fan, Tx.s(R.string.monitor_hub_fan), snap.fanPct?.let { (it / 100f).coerceIn(0f, 1f) })
        "power" -> Stat(snap.power?.let { Tx.s(R.string.monitor_watts, one(it.watts)) }, snap.battery?.let { Tx.s(R.string.common_percent, it) }, Glyph.Battery, Tx.s(R.string.monitor_power), snap.battery?.let { it / 100f })
        // As AYN shows it: what is free; the bar fills with what is used.
        "memory" -> Stat(snap.mem?.let { io.github.zahakj.tandem.Tx.size(it.available) }, null, Glyph.Memory, Tx.s(R.string.monitor_hub_ram_free), snap.mem?.usedFraction)
        else -> if (run != null) Stat(run, null, Glyph.Clock, Tx.s(R.string.monitor_hub_run), null)
            else Stat(NowPlaying.clock(android.os.SystemClock.elapsedRealtime()), null, Glyph.Clock, Tx.s(R.string.monitor_hub_uptime), null)
    }
}

@Composable
private fun Cards(snap: Snapshot, game: NowPlaying?, timing: Boolean) {
    val now = if (snap.at > 0) snap.at else System.currentTimeMillis()
    val run = game?.let { NowPlaying.clock(it.played(now)) }
    val all = listOf("frame", "low", "gpu", "cpu", "heat", "power", "memory", "run").map { statOf(it, snap, run, timing) }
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
    // With large text the card keeps its height, so its two lines take the air around them.
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.1f
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Palette.Card).padding(horizontal = 12.dp, vertical = if (large) 4.dp else 8.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("⁨${s.value ?: "–"}⁩", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = s.color ?: Palette.Text, maxLines = 1)
            if (s.charging) { Spacer(Modifier.width(4.dp)); ChargeBolt(MaterialTheme.typography.labelMedium, s.color ?: Palette.Text, Modifier.align(Alignment.CenterVertically)) }
            s.extra?.let {
                Spacer(Modifier.width(5.dp))
                Text("⁨$it⁩", style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(13.dp)) { GlyphIcon(s.glyph, Palette.Muted) }
            Spacer(Modifier.width(6.dp))
            FitText(s.label, MaterialTheme.typography.labelSmall, color = Palette.Muted)
        }
        Spacer(Modifier.height(if (large) 2.dp else 5.dp))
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
        val both = io.github.zahakj.tandem.monitor.Brightness.Of.Both in hub.brights()
        // AYN's Mode page: each screen's brightness and each screen's volume, two to a line.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Gap)) {
            Slider(hub, HubItem.Brightness, Glyph.Dim, d.brightness, BRIGHT_STEPS, pct(d.brightness, BRIGHT_STEPS), Modifier.weight(1f), Tx.s(if (both) R.string.monitor_hub_screens_both else R.string.monitor_hub_top))
            // Half a line each wherever there is a bottom screen, so nothing moves when its level comes late. Where it can't be
            // set, words stand in its place.
            if (!both) {
                val says = hub.lowerSays()
                val lower = d.bottomBrightness?.takeIf { !d.lowerStuck }
                if (lower != null) Slider(hub, HubItem.BottomBrightness, Glyph.Dim, lower, BRIGHT_STEPS, pct(lower, BRIGHT_STEPS), Modifier.weight(1f), Tx.s(R.string.monitor_hub_bottom))
                else if (says != null) NoSlider(Glyph.Dim, Tx.s(R.string.monitor_hub_bottom), says, Modifier.weight(1f))
                else if (d.lowerThere || d.bottomVolume != null) Spacer(Modifier.weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Gap)) {
            Slider(hub, HubItem.Volume, Glyph.Volume, d.volume, d.maxVolume, pct(d.volume, d.maxVolume), Modifier.weight(1f), Tx.s(R.string.monitor_hub_top))
            d.bottomVolume?.let { Slider(hub, HubItem.BottomVolume, Glyph.Volume, it, io.github.zahakj.tandem.monitor.DevicePlan.BOTTOM_VOLUME_MAX, pct(it, io.github.zahakj.tandem.monitor.DevicePlan.BOTTOM_VOLUME_MAX), Modifier.weight(1f), Tx.s(R.string.monitor_hub_bottom)) }
                ?: if (d.bottomBrightness != null || d.lowerThere) Spacer(Modifier.weight(1f)) else Unit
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
            val shape = ButtonShape
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(shape).lit(hub.isAt(item), shape).clickable { hub.tap(item) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(if (on) Palette.Accent else Palette.Text.copy(alpha = 0.07f)),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(20.dp)) { GlyphIcon(glyphOf(q), if (on) Palette.OnAccent else Palette.Text) } }
                Spacer(Modifier.height(6.dp))
                // One line each ("Clean memory" never wraps), a long name a little smaller.
                FitText(hub.quickName(q), MaterialTheme.typography.labelMedium, Modifier.padding(horizontal = 2.dp), color = if (on) Palette.Text else Palette.Muted, minScale = 0.7f)
            }
        }
    }
}

/**
 * A level: − and + at its ends, and between them its icon, whose it is, the value, and the track under them. Left and
 * Right step it as − and + do; a tap on the track, or a finger along it, sets it there.
 */
@Composable
private fun Slider(hub: Hub, item: HubItem, glyph: Glyph, level: Int, max: Int, value: String, modifier: Modifier, label: String? = null) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val most = androidx.compose.runtime.rememberUpdatedState(max)
    Row(modifier.height(48.dp).clip(RowShape).lit(hub.isAt(item)).padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        StepEnd("−") { hub.tapStep(item, -1) }
        Column(
            Modifier.weight(1f).padding(horizontal = 7.dp).fillMaxHeight().slides(rtl) { f -> hub.tapChoice(item, (f * most.value).roundToInt()) },
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(15.dp)) { GlyphIcon(glyph, Palette.Muted) }
                Spacer(Modifier.width(6.dp))
                FitText(label.orEmpty(), MaterialTheme.typography.labelMedium, Modifier.weight(1f), color = Palette.Muted)
                Text(value, style = MaterialTheme.typography.labelLarge, color = Palette.Text, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
            }
            Spacer(Modifier.height(4.dp))
            Box(contentAlignment = Alignment.CenterStart) {
                val f = (level / max.toFloat()).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Palette.Text.copy(alpha = 0.1f)))
                Box(Modifier.fillMaxWidth(f).height(6.dp).clip(CircleShape).background(Palette.Accent))
            }
        }
        StepEnd("+") { hub.tapStep(item, 1) }
    }
}

/** Where a level can't be set: whose it is and why, as high as the level would be. Nothing to press. */
@Composable
private fun NoSlider(glyph: Glyph, label: String, says: String, modifier: Modifier) {
    Column(modifier.height(48.dp).padding(horizontal = 12.dp), verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(15.dp)) { GlyphIcon(glyph, Palette.Muted) }
            Spacer(Modifier.width(6.dp))
            FitText(label, MaterialTheme.typography.labelMedium, Modifier.weight(1f), color = Palette.Muted)
        }
        FitText(says, MaterialTheme.typography.labelMedium, color = Palette.Text, minScale = 0.7f)
    }
}

/** One end of a level: a press of a finger is one step. As high as the line, so it is easily met. */
@Composable
private fun StepEnd(sign: String, onTap: () -> Unit) {
    Box(Modifier.width(38.dp).fillMaxHeight().clickable(onClick = onTap), contentAlignment = Alignment.Center) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(Palette.Text.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            Text(sign, style = MaterialTheme.typography.titleMedium, color = Palette.Text, maxLines = 1)
        }
    }
}

/** One of the bar's buttons: Companion (in the companion), the screens (its current state, a press steps it), Controls. */
@Composable
private fun RowScope.BarButton(hub: Hub, item: HubItem) {
    val (glyph, word) = when (item) {
        HubItem.CycleScreens -> Glyph.Screens to hub.screensName(hub.device.screens ?: 0)
        HubItem.ToCompanion -> Glyph.Pip to Tx.s(R.string.screens_tab_companion)
        else -> Glyph.Sliders to hub.sectionName(HubSection.Controls)
    }
    val shape = ButtonShape
    Row(
        Modifier.weight(1f).fillMaxHeight().clip(shape).background(Palette.Text.copy(alpha = 0.05f))
            .lit(hub.isAt(item), shape).clickable { hub.tap(item) }.padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(16.dp)) { GlyphIcon(glyph, Palette.Muted) }
        Spacer(Modifier.width(7.dp))
        FitText(word, MaterialTheme.typography.labelLarge)
    }
}

// ---- sections ----

@Composable
private fun Header(hub: Hub, back: Boolean = true) {
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back) {
            Box(
                Modifier.size(36.dp).clip(ButtonShape).background(Palette.Text.copy(alpha = 0.06f)).clickable { hub.onPad(io.github.zahakj.tandem.monitor.Pad.B) },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(18.dp)) { GlyphIcon(Glyph.Back, Palette.Text) } }
            Spacer(Modifier.width(14.dp))
        }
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
        modifier = modifier.offset(y = 0.dp).clip(BarShape).background(Palette.CardHigh).padding(horizontal = 18.dp, vertical = 9.dp),
    )
}

