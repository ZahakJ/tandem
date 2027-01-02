package io.github.zahakj.tandem.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import coil.compose.AsyncImage
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.DeviceInfo
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.StorageInfo
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.AppWidgetRef
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.OneRow
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetSize
import io.github.zahakj.tandem.music.Album
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/*
 * One row's banner of what has no games of its own: a widget, one of Tandem's tools, an Android app. A widget about a game
 * has that game's banner; the rest stand on a calm stage in their own color, with what they know in large.
 */

/** The game [item] is about though it holds none, as it says itself: a widget's, or the next one of Up next. */
internal fun ownGame(item: GridItem): Game? = item.widgetId?.let(Widgets::byId)?.let(::widgetGame)
    ?: if (item.builtIn?.id == "upnext") UpNext.shown().let { l -> l.firstOrNull { (e, g) -> !UpNext.played(e, g) } ?: l.firstOrNull() }?.second else null

@Composable
internal fun OwnBanner(item: GridItem, r: OneRow, named: Boolean, w: Dp, h: Dp) {
    val game = fromLibrary(item.key, item.widgetId?.let(Widgets::byId), Libraries.all, Privacy.view) { ownGame(item) }
    KeyedContent(
        game, Modifier.size(w, h), contentKey = { it?.key },
        // Over the last one, which stays until this one is there: nothing of the wallpaper comes through between them.
        transitionSpec = { fadeIn(Motion.timed(170)) togetherWith fadeOut(Motion.timed(60, 170)) using null }, label = "own-banner",
    ) { g ->
        if (g != null) ArtCard { BannerCard(g, false, false, r, SystemColors.of(g.platform.id), w, h) } else Stage(item, named, w, h)
    }
}

@Composable
private fun Stage(item: GridItem, named: Boolean, w: Dp, h: Dp) {
    val widget = item.widgetId?.let(Widgets::byId)
    val s = StageRoom(w, h, if (named) null else item.title, item.open.takeIf { widget == null })
    val tool = item.builtIn
    val app = item.pkg?.takeIf { item.kind == TileKind.App }
    // A tool's line is still being read for a moment after the start: the banner before stays that long.
    val layer = LocalBannerLayer.current
    val ready = barSample != null || BarLines.now != null || !(tool != null && tool.id in SystemBar.ids || widget?.type == "achievements")
    if (layer != null && ready) SideEffect { layer.drawn = true }
    when {
        widget != null -> WidgetStage(widget, item.color, s)
        tool != null -> ToolStage(tool.id, s)
        app != null -> AppStage(app, item.color, s)
        else -> BareStage(item.color, s) { TileIn(it) { TileArtView(item.art, it) } }
    }
}

/** A stage's size, the [name] it has to say itself when it stands nowhere else, and what a tap does. */
private class StageRoom(val w: Dp, val h: Dp, val name: String?, val tap: (() -> Unit)?)

// --- What stands on it ---------------------------------------------------------------------------------------------

@Composable
private fun WidgetStage(w: Widget, color: Color, s: StageRoom) {
    val ctx = LocalContext.current
    when (w.type) {
        "clock", "greeting" -> {
            val clock = w.type == "clock"
            val ms = rememberNow(60_000)
            val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
            val is24 = when (if (clock) widgetOpt(w, "hours") else "") { "12" -> false; "24" -> true; else -> DateFormat.is24HourFormat(ctx) }
            val time = now.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a", Lang.locale))
            WordStage(color, s, time, Dates.lines(ms, DateKind.WidgetDay).first) { AnalogFace(now, false, Modifier.size(it)) }
        }
        "battery" -> {
            val b = rememberPolled(30_000) { DeviceInfo.battery(ctx) }?.takeIf { it.level >= 0 }
            val good = b == null || b.charging || b.full || b.level > 35
            val tint = if (good) Palette.Mint else if (b!!.level <= 15) Palette.Peach else Palette.Butter
            val left = b?.minutesLeft?.takeIf { widgetOpt(w, "estimate") == "on" }
            val state = when {
                b == null -> null
                b.full -> Tx.s(R.string.widgets_battery_full)
                left != null -> if (b.charging) Tx.s(R.string.widgets_battery_full_in, hm(left)) else Tx.s(R.string.widgets_battery_left, hm(left))
                b.charging -> Tx.s(R.string.widgets_battery_charging)
                b.plugged -> Tx.s(R.string.widgets_battery_plugged)
                b.level <= 15 -> Tx.s(R.string.widgets_battery_low)
                else -> Tx.s(R.string.widgets_battery_on)
            }
            WordStage(tint, s, b?.let { "${it.level}%" }, state) { RingOf((b?.level ?: 0) / 100f, tint, Glyph.Bolt, it) }
        }
        "storage" -> {
            val all = StorageInfo.volumes
            val v = all.firstOrNull { it.primary } ?: all.firstOrNull()
            val other = all.firstOrNull { it !== v }
            WordStage(
                color, s, v?.let { Tx.s(R.string.widgets_free, Tx.size(it.free)) } ?: Tx.s(R.string.widgets_storage_checking),
                if (other != null) Tx.s(R.string.widgets_volume_free, other.label, Tx.size(other.free)) else v?.label,
            ) { RingOf(v?.fraction ?: 0f, fullnessColor(v?.fraction ?: 0f, color), Glyph.Drive, it) }
        }
        "sysmon" -> {
            val m = rememberPolled(5_000) { DeviceInfo.memory(ctx) }
            val temp = rememberPolled(10_000) { DeviceInfo.cpuTempC() }
            val used = m?.usedFraction ?: 0f
            WordStage(
                color, s, m?.let { "${(used * 100).toInt()}%" },
                listOfNotNull(Tx.s(R.string.widgets_sys_ram), temp?.let { Tx.s(R.string.widgets_sys_cpu, "${"%.0f".format(Lang.locale, it)}°C") }).joinParts(),
            ) { RingOf(used, fullnessColor(used, color), Glyph.Memory, it) }
        }
        "stats" -> {
            val st = rememberMiniStats()
            WordStage(
                color, s, Tx.s(R.string.widgets_stats_week, shortPlay(st.week)),
                if (st.streak > 0) Tx.p(R.plurals.widgets_stats_streak, st.streak) else null,
            ) { WeekBars(st.days, Modifier.size(min(it * 2f, s.w * 0.34f), it), labels = false) }
        }
        "pip" -> {
            val st = rememberMiniStats()
            val hour = LocalDateTime.ofInstant(Instant.ofEpochMilli(rememberNow(60_000)), ZoneId.systemDefault()).hour
            BareStage(color, s) { Pip(it, mood = pipMood(widgetOpt(w, "mood"), hour, st)) }
        }
        "apps" -> {
            val resumes = (Host.activity as? io.github.zahakj.tandem.MainActivity)?.resumeCount?.intValue ?: 0
            val apps by produceState(emptyList<String>(), HomeStore.settings.dock, resumes) { value = withContext(Dispatchers.IO) { Dock.pinned(ctx) } }
            val up by animateFloatAsState(if (apps.isEmpty()) 0f else 1f, Motion.timed(160), label = "stage-apps")
            BareStage(color, s) {
                val one = it * 0.72f
                Row(Modifier.graphicsLayer { alpha = up }, horizontalArrangement = Arrangement.spacedBy(one * 0.24f)) {
                    for (p in apps.take((s.w * 0.84f / (one * 1.24f)).toInt().coerceAtLeast(1))) AppIcon(p, Modifier.size(one))
                }
            }
        }
        Stickers.ID -> BareStage(color, s) { WidgetView(w, WidgetSize.Small, Modifier.size(it * 1.16f), interactive = false, grid = true) }
        AppWidgetRef.TYPE -> AppWidgetRef.provider(w)?.let(AppWidgetRef::packageOf).let { pkg ->
            if (pkg != null) AppStage(pkg, color, s) else GlyphStage(Glyph.Widgets, color, s, null)
        }
        "music" -> ToolStage(MusicUi.ID, s)
        "achievements" -> ToolStage("achievements", s)
        // About games, with none to show.
        "upnext" -> GlyphStage(Glyph.UpNext, color, s, widgetUpNext(w)?.first?.note?.trim()?.ifEmpty { null } ?: Tx.s(R.string.widgets_upnext_empty))
        "continue" -> GlyphStage(Glyph.Resume, color, s, Tx.s(R.string.widgets_continue_empty))
        "favorites" -> GlyphStage(Glyph.Heart, color, s, Tx.s(R.string.widgets_favorites_empty))
        "nowplaying" -> GlyphStage(Glyph.NowPlaying, color, s, Tx.s(if (RunningGames.canSee) R.string.widgets_np_nothing else R.string.widgets_np_cant_see))
        "random" -> {
            // Its own pick comes with its tile; until then, and with the tile gone, here.
            androidx.compose.runtime.LaunchedEffect(w.id, Libraries.all) { Surprise.ensure(w.id, widgetOpt(w, "pool")) }
            GlyphStage(Glyph.Shuffle, color, s, Tx.s(if (widgetOpt(w, "pool") == "favorites") R.string.widgets_favorites_empty else R.string.widgets_no_games))
        }
        "recent" -> GlyphStage(Glyph.Sparkle, color, s, Tx.s(R.string.widgets_no_games))
        else -> GlyphStage(Glyph.Widgets, color, s, null)
    }
}

/** One of Tandem's tools: its color, what it says now, and its glyph, its newest picture or the song that is on. */
@Composable
private fun ToolStage(id: String, s: StageRoom) {
    val tone = SystemBar.tone(id)
    val lines = if (id in SystemBar.ids) barSample ?: BarLines.now else emptyMap()
    // For a moment after the start: its color alone, so that nothing moves aside for the line.
    if (lines == null) return BareStage(tone, s, FULL) { }
    val line = lines[id]?.line
    val song = if (id == MusicUi.ID) Album.now else null
    val shot = if (id == "gallery") BarGallery.shots.firstOrNull { !it.video }?.file else null
    when {
        song != null -> WordStage(tone, s, song.title, song.artist, FULL) { AlbumCover(song, Modifier.size(it)) }
        shot != null -> WordStage(tone, s, line, s.name, FULL) {
            AsyncImage(rememberSizedRequest(shot, tilePx(it * WIDE_SHOT)), null, Modifier.size(it * WIDE_SHOT, it).clip(rounded(it * 0.1f)), contentScale = ContentScale.Crop)
        }
        line != null -> WordStage(tone, s, line, s.name, FULL) { GlyphIcon(SystemBar.glyph(id), SystemBar.ink(id), Modifier.size(it)) }
        else -> BareStage(tone, s, FULL) { GlyphIcon(SystemBar.glyph(id), SystemBar.ink(id), Modifier.size(it)) }
    }
}

/** An Android app: its icon over a soft wash of the icon's own color. */
@Composable
private fun AppStage(pkg: String, color: Color, s: StageRoom) {
    val ctx = LocalContext.current.applicationContext
    val own by produceState(AppLooks.cached(pkg)?.color, pkg) { if (value == null) value = withContext(Dispatchers.IO) { AppLooks.load(ctx, pkg)?.color } }
    val wash by androidx.compose.animation.animateColorAsState(own ?: color, Motion.timed(200), label = "stage-app")
    BareStage(wash, s) { AppIcon(pkg, Modifier.size(it)) }
}

@Composable
private fun GlyphStage(glyph: Glyph, color: Color, s: StageRoom, says: String?) {
    val art: @Composable (Dp) -> Unit = { GlyphIcon(glyph, LocalLegible.current?.accent(color, Contrast.LARGE) ?: color, Modifier.size(it)) }
    if (says == null) BareStage(color, s, art = art) else WordStage(color, s, says, null, art = art)
}

@Composable
private fun RingOf(f: Float, color: Color, glyph: Glyph, size: Dp) =
    Ring(f, color, Modifier.size(size), stroke = size * 0.11f) { GlyphIcon(glyph, color, Modifier.size(size * 0.42f)) }

@Composable
private fun TileIn(size: Dp, art: @Composable () -> Unit) = Box(Modifier.size(size).clip(rounded(size * 0.2f))) { art() }

// --- The stage itself ----------------------------------------------------------------------------------------------

/** How much of its color a tool's stage has where it is strongest, and everything else's. */
private const val FULL = 0.94f
private const val SOFT = 0.34f
private const val WIDE_SHOT = 16f / 9f

/** The theme's card leaning to [color], deepest behind [art] at the end; the words at the start. */
@Composable
private fun WordStage(color: Color, s: StageRoom, big: String?, small: String?, most: Float = SOFT, art: @Composable (Dp) -> Unit) = Ground(color, s, most, 0.84f) { l ->
    // What is still being read comes in softly; the stage and its picture are there.
    val up by animateFloatAsState(if (big != null) 1f else 0f, Motion.timed(160), label = "stage-words")
    Box(Modifier.align(Alignment.CenterEnd).padding(end = s.h * 0.3f)) { art(s.h * 0.64f) }
    Column(
        Modifier.fillMaxHeight().width(s.w * 0.56f).padding(start = s.h * 0.2f).graphicsLayer { alpha = up },
        verticalArrangement = Arrangement.spacedBy(s.h * 0.03f, Alignment.CenterVertically), horizontalAlignment = Alignment.Start,
    ) {
        val d = LocalDensity.current
        // By the banner's height, and no smaller than a title where the text is large.
        fun line(k: Float): @Composable () -> Unit = {
            val size = with(d) { (min(s.h * k, 46.dp)).toSp() }
            Text(
                big.orEmpty(), style = MaterialTheme.typography.headlineSmall.copy(fontSize = size, lineHeight = size * 1.2f, fontWeight = FontWeight.Bold), color = l.text,
                maxLines = if (k < 0.2f) 2 else 1, overflow = TextOverflow.Ellipsis,
            )
        }
        FirstThatFits(Modifier, line(0.34f), line(0.25f), line(0.19f))
        if (small != null) {
            val style = MaterialTheme.typography.titleSmall
            fun under(k: Float): @Composable () -> Unit = { Text(small, style = style.copy(fontSize = style.fontSize * k), color = l.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            FirstThatFits(Modifier, under(1f), under(0.84f), under(0.7f))
        }
    }
}

/** [art] alone in the middle, or beside the name where that stands nowhere else. */
@Composable
private fun BareStage(color: Color, s: StageRoom, most: Float = SOFT, art: @Composable (Dp) -> Unit) {
    if (s.name != null) WordStage(color, s, s.name, null, most, art)
    else Ground(color, s, most, 0.5f, if (most == FULL) 0.6f else 0f) { Box(Modifier.align(Alignment.Center)) { art(s.h * 0.64f) } }
}

@Composable
private fun Ground(color: Color, s: StageRoom, most: Float, at: Float, rim: Float = 0f, content: @Composable androidx.compose.foundation.layout.BoxScope.(Legible) -> Unit) {
    val t = Themes.live
    val base = lerp(t.card.copy(alpha = 1f), color, 0.14f)
    val l = remember(t.text, t.muted, base) { Legible.of(t, base, floor = 1f) }
    val deep = lerp(base, color, most)
    // Eased at both ends, so that no edge shows where the color begins. [rim]: how much of it is left there.
    val stops = remember(base, deep, rim) { Array(9) { i -> val x = i / 8f; x to lerp(deep, base, x * x * (3 - 2 * x) * (1 - rim)) } }
    val rtl = startSign < 0f
    val tap = s.tap
    Box(
        Modifier.size(s.w, s.h).clip(rounded(s.h * 0.14f)).drawBehind {
            drawRect(Brush.radialGradient(*stops, center = Offset(size.width * (if (rtl) 1f - at else at), size.height / 2), radius = size.width * 0.56f))
        }.then(if (tap == null) Modifier else Modifier.pointerInput(tap) { detectTapGestures { Sounds.select(); tap() } }),
    ) { androidx.compose.runtime.CompositionLocalProvider(LocalLegible provides l) { content(l) } }
}
