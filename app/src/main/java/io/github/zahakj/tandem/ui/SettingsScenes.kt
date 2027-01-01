package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.SortOrder
import io.github.zahakj.tandem.monitor.Gesture
import io.github.zahakj.tandem.monitor.PanelChoice
import io.github.zahakj.tandem.monitor.ShortcutSource
import kotlin.math.PI
import kotlin.math.roundToInt

/*
 * Pictures for the choices and dials of Settings whose feature draws none: one per value, each telling its value apart
 * from the others at a glance, whatever the time, the battery or the library. Their samples are fixed (the same few
 * made-up games, the same minutes), and they show the screen where the change happens.
 */

/** A choice's picture of one option (by id), by the row's English name. */
private val ChoiceScenes: Map<String, @Composable (String) -> Unit> = mapOf(
    "Hold Back to move" to { v -> MoveScene(apps = v != "off", games = v == "games") },
    "Off after" to { v -> WaitScene(v.toIntOrNull() ?: 0, 10, saver = false) },
    "Clip length" to { v -> ClipLengthScene(v.toIntOrNull() ?: 15) },
    "Screensaver starts" to { v -> WaitScene(v.toIntOrNull() ?: 0, 30, saver = true) },
    "Screensaver goes dark" to { v -> WaitScene(v.toIntOrNull() ?: 0, 60, saver = false) },
    "X button" to { v -> XButtonScene(v) },
    "Button prompts" to { v -> PromptsScene(v) },
    "Feel each move" to { v -> FeelScene(when (v) { Feel.LIGHT -> 1; Feel.FIRM -> 3; else -> 0 }) },
    "Sort games by" to { v -> SortScene(SortOrder.entries.firstOrNull { it.name == v } ?: SortOrder.Name) },
    "Game soundbites" to { v -> SoundbiteScene(v.toIntOrNull()) },
    "Performance mode" to { v -> LevelScene(Glyph.Bolt, v.toIntOrNull()?.plus(1), 3) },
    "Fan mode" to { v -> LevelScene(Glyph.Fan, when (v) { "0" -> 0; "1" -> 1; "4" -> 2; "5" -> 3; else -> null }, 3) },
    "Refresh rate" to { v -> RefreshScene(v.toIntOrNull()) },
    "Offline for hidden games" to { v -> OfflineScene(playing = v != "off", behind = v == "closes") },
    "Monitor panel" to { v -> PanelScene(PanelChoice.of(v) ?: PanelChoice.Tandem) },
    "Monitor screen" to { v -> MiniScreen(mirror = false) { t, _ ->
        val top = v == io.github.zahakj.tandem.monitor.MonitorSettings.SCREEN_TOP
        device(t, if (top) Shows.Companion else Shows.Art, if (top) Shows.Off else Shows.Companion, 1f)
    } },
    "Open the Monitor with" to { v ->
        ButtonScene(when (v) { ShortcutSource.Device.id -> Pressed.Middle; ShortcutSource.Off.id -> Pressed.None; ShortcutSource.Key.id -> Pressed.Face; else -> Pressed.Corner })
    },
    "Screen brightness" to { v -> BrightnessScene(together = v == "both") },
    "Brightness step" to { v -> StepScene(v.toIntOrNull() ?: 5) },
    "Monitor gesture" to { v -> GestureScene(Gesture.of(v)) },
    "Menu gesture" to { v -> GestureScene(Gesture.of(v)) },
    "Middle button opens" to { v -> if (v == io.github.zahakj.tandem.monitor.MonitorSettings.OPENS_MONITOR) MonitorFaceScene() else if (ScreenRoles.gamesHaveSecond) CompanionScene(false) else MenuScene() },
    "Hold the Home button" to { v -> HoldHomeScene(tandem = v != "recents") },
)

/** Rows whose own picture doesn't fit the panel's frame at every text size: the one here takes its place. */
private val Redrawn = setOf("Button prompts")

/** A dial's picture at a place on its track (0 to 1), by the row's English name. */
private val DialScenes: Map<String, @Composable (Float) -> Unit> = mapOf(
    "Sound volume" to { v -> VolumeScene(v) },
    "Music volume" to { v -> VolumeScene(v) },
    "Soundbite volume" to { v -> VolumeScene(v) },
    "Trackpad sensitivity" to { v -> PointerScene(v) },
)

/** Whether [en] has a picture here for each of its values. */
internal fun hasScenes(en: String): Boolean = en in ChoiceScenes || en in DialScenes

/** This row with the picture it has here: a choice's on its panel and its picker's cards, a dial's on its panel. */
internal fun SettingRow.pictured(): SettingRow {
    val scene = ChoiceScenes[en]
    val list = options
    if (scene != null && list != null && (optionLook == null || en in Redrawn)) {
        val press = onClick
        lateinit var row: SettingRow
        row = copy(
            optionLook = scene,
            preview = { ChoiceShowcase(list, selected.orEmpty(), color) { scene(it) } },
            // The picker takes the row it is opened with: this one, so its cards have the pictures too.
            onClick = { if (row.picker) ChoicePicker.open(row) else press() },
        )
        return row
    }
    val dial = DialScenes[en]
    val at = slider
    if (dial != null && at != null) {
        return copy(preview = { Box(Modifier.fillMaxWidth().aspectRatio(1.6f).clip(RoundedCornerShape(16.dp))) { dial(at) } })
    }
    return this
}

// --- Screens ----------------------------------------------------------------------------------------------------------

/** A small screen at [at]: its glass, with [fill] in it. */
internal fun DrawScope.glass(t: ThemeSpec, at: Offset, sz: Size, u: Float, fill: DrawScope.() -> Unit = {}) {
    drawRoundRect(t.backgroundDeep, at, sz, CornerRadius(4 * u))
    fill()
    drawRoundRect(t.muted.copy(alpha = 0.6f), at, sz, CornerRadius(4 * u), style = Stroke(0.9f * u))
}

/** A face button as prompt [style] draws it, its letter sized from the button. */
@Composable
private fun FaceButton(button: String, style: String, tint: Color, size: Dp) {
    val p = Prompts.physical(button, style)
    Box(Modifier.size(size).clip(if (p.square) rounded(size / 4) else CircleShape).background(p.color ?: tint), contentAlignment = Alignment.Center) {
        val letter = with(LocalDensity.current) { (size * 0.56f).toSp() }
        Text(p.glyph, style = MaterialTheme.typography.titleSmall.copy(fontSize = letter, lineHeight = letter), color = p.onColor ?: Palette.OnAccent, maxLines = 1)
    }
}

/** The four face buttons in a prompt [style] with what they do, two by two, the buttons sized from the frame. */
@Composable
internal fun PromptsScene(style: String) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.NightDeep)) {
        val key = maxHeight * 0.22f
        val side = maxWidth * 0.05f
        Column(Modifier.fillMaxSize().padding(horizontal = side, vertical = maxHeight * 0.14f)) {
            listOf(
                Triple("A", R.string.look_hints_play, Palette.Mint) to Triple("B", R.string.common_back, Palette.Lavender),
                Triple("X", R.string.look_hints_search, Palette.Sky) to Triple("Y", R.string.look_hints_options, Palette.Butter),
            ).forEach { pair ->
                Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    for ((button, what, tint) in pair.toList()) Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        FaceButton(button, style, tint, key)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f).padding(end = 4.dp)) { ShrinkText(Tx.s(what), MaterialTheme.typography.titleSmall, maxLines = 1, minScale = 0.6f, color = Palette.Text) }
                    }
                }
            }
        }
    }
}

/** Two apps on the top screen, an app and a game, and which of them hold Back takes down to the other one. */
@Composable
private fun MoveScene(apps: Boolean, games: Boolean) = MiniScreen(mirror = false) { t, u ->
    for ((i, moves) in listOf(apps, games).withIndex()) {
        val big = Size(58 * u, 34 * u)
        val small = Size(40 * u, 34 * u)
        val top = Offset(size.width * (if (i == 0) 0.27f else 0.73f) - big.width / 2, 8 * u)
        val bottom = Offset(top.x + 9 * u, 57 * u)
        glass(t, top, big, u)
        glass(t, bottom, small, u)
        val pad = 4 * u
        val inner = CornerRadius(3 * u)
        // What was there before it moved, as an outline.
        if (moves) drawRoundRect(t.muted, top + Offset(pad, pad), Size(big.width - 2 * pad, big.height - 2 * pad), inner, style = Stroke(u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * u, 2.4f * u))))
        val at = (if (moves) bottom else top) + Offset(pad, pad)
        val sz = (if (moves) small else big).let { Size(it.width - 2 * pad, it.height - 2 * pad) }
        drawRoundRect(if (i == 0) t.sky else t.peach, at, sz, inner)
        glyph(if (i == 0) Glyph.Grid else Glyph.Gamepad, t.onAccent, at + Offset(sz.width / 2, sz.height / 2), 18 * u)
        if (moves) arrowDown(t.text, Offset(top.x + big.width / 2, 44 * u), 10 * u, u)
    }
}

/** [g] centred on [at], [side] across. */
internal fun DrawScope.glyph(g: Glyph, c: Color, at: Offset, side: Float) =
    inset(at.x - side / 2, at.y - side / 2, size.width - at.x - side / 2, size.height - at.y - side / 2) { drawGlyph(g, c) }

private fun DrawScope.arrowDown(c: Color, from: Offset, long: Float, u: Float) {
    val end = from + Offset(0f, long)
    drawLine(c, from, end, 2 * u, StrokeCap.Round)
    drawLine(c, end, end + Offset(-4 * u, -4 * u), 2 * u, StrokeCap.Round)
    drawLine(c, end, end + Offset(4 * u, -4 * u), 2 * u, StrokeCap.Round)
}

/** The screen now, the minutes on a dial of [max], and the screen after them: dark, or the screensaver. For 0 it stays. */
@Composable
private fun WaitScene(minutes: Int, max: Int, saver: Boolean) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    MiniScreen { t, u ->
        val sz = Size(42 * u, 34 * u)
        val y = 33 * u
        for (i in 0..1) {
            val at = Offset(if (i == 0) 8 * u else size.width - 8 * u - sz.width, y)
            val dark = i == 1 && minutes > 0
            glass(t, at, sz, u) {
                if (dark) {
                    drawRoundRect(Color.Black, at, sz, CornerRadius(4 * u))
                    if (saver) for ((sx, sy, r) in listOf(Triple(0.25f, 0.3f, 1.3f), Triple(0.7f, 0.25f, 1.8f), Triple(0.5f, 0.6f, 4.5f), Triple(0.15f, 0.75f, 1.6f), Triple(0.85f, 0.7f, 1.2f)))
                        drawCircle(t.butter, r * u, at + Offset(sz.width * sx, sz.height * sy))
                } else {
                    drawRoundRect(Brush.linearGradient(listOf(t.sky, t.lavender), at, at + Offset(sz.width, sz.height)), at, sz, CornerRadius(4 * u))
                    for (k in 0 until 3) drawRoundRect(Color.White.copy(alpha = 0.7f), at + Offset((6 + k * 11) * u, 12 * u), Size(8 * u, 10 * u), CornerRadius(2 * u))
                }
            }
        }
        val c = Offset(size.width / 2, 50 * u)
        val r = 19 * u
        if (minutes > 0) {
            drawCircle(t.muted.copy(alpha = 0.3f), r, c, style = Stroke(4 * u))
            drawArc(t.butter, -90f, 360f * minutes / max, false, c - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(4 * u, cap = StrokeCap.Round))
        } else {
            drawLine(t.muted, c - Offset(12 * u, 0f), c + Offset(12 * u, 0f), 2 * u, StrokeCap.Round)
            drawLine(t.muted, c + Offset(12 * u, 0f), c + Offset(7 * u, -5 * u), 2 * u, StrokeCap.Round)
            drawLine(t.muted, c + Offset(12 * u, 0f), c + Offset(7 * u, 5 * u), 2 * u, StrokeCap.Round)
        }
    }
    if (minutes > 0) FitText("$minutes", 0.2f)
}

/** A clip as the Gallery plays it, with its seconds, on a line that is a minute long. */
@Composable
private fun ClipLengthScene(seconds: Int) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    MiniScreen { t, u ->
        val w = size.width - 28 * u
        miniArt(t, 14 * u, 8 * u, w, 60 * u)
        drawRoundRect(Color.Black.copy(alpha = 0.55f), Offset(size.width / 2 - 24 * u, 23 * u), Size(48 * u, 30 * u), CornerRadius(8 * u))
        miniBar(14 * u, 80 * u, w, 6 * u, t.muted, 0.3f)
        miniBar(14 * u, 80 * u, w * seconds / 60, 6 * u, t.peach)
    }
    // On the picture's middle, a little over the screen's.
    Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.BiasAlignment(0f, -0.24f)) { FitText("$seconds", 0.2f) }
}

/** [text] alone in the middle, [part] of the picture tall. */
@Composable
private fun FitText(text: String, part: Float) = Box(Modifier.fillMaxHeight(part).aspectRatio(1.4f), contentAlignment = Alignment.Center) {
    ShrinkText(text, MaterialTheme.typography.titleLarge, color = Palette.Text, maxLines = 1, minScale = 0.4f)
}

/** The icon grid and a list home side by side, and what X does on each: the screens trade places, or a search. */
@Composable
private fun XButtonScene(id: String) = Row(
    Modifier.fillMaxSize().background(Palette.Night).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    val style = io.github.zahakj.tandem.data.Store.settings.look.prompts
    for (grid in listOf(true, false)) Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp))) {
            MiniScreen { t, u ->
                drawRect(t.card)
                if (grid) for (r in 0 until 2) for (c in 0 until 3) {
                    val s = minOf(size.width / 4.2f, 36 * u)
                    miniTile(t, size.width / 2 + (c - 1.5f) * (s * 1.2f) + s * 0.1f, (14 + r * 42) * u, s, s, r * 3 + c, s * 0.25f)
                } else for (r in 0 until 4) miniBar(size.width * 0.1f, (14 + r * 21) * u, size.width * (0.8f - 0.12f * (r % 3)), 11 * u, if (r == 0) t.mint else t.muted, if (r == 0) 1f else 0.4f)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FaceButton("X", style, Palette.Sky, 24.dp)
            val swaps = id == "swap" || grid && id != "search"
            GlyphIcon(if (swaps) Glyph.SwapScreens else Glyph.Search, if (swaps) Palette.Butter else Palette.Text, Modifier.size(24.dp))
        }
    }
}

/** The highlight arriving on a tile, with [waves] of vibration at its sides. */
@Composable
private fun FeelScene(waves: Int) = MiniScreen { t, u ->
    val w = 34 * u
    val y = (size.height - w) / 2
    val x = (size.width - w) / 2
    for (i in listOf(0, 2)) miniTile(t, x + (i - 1) * size.width * 0.4f, y, w, w, i, 7 * u, 0.35f)
    miniTile(t, x, y, w, w, 1, 7 * u)
    miniRing(t, x, y, w, w, 7 * u, 1.6f * u)
    for (k in 0 until waves) {
        val r = w * 0.72f + k * 6 * u
        val c = Offset(size.width / 2, size.height / 2)
        for (start in listOf(-32f, 148f)) drawArc(t.butter, start, 64f, false, c - Offset(r, r), Size(2 * r, 2 * r), style = Stroke((1.4f + waves * 0.5f) * u, cap = StrokeCap.Round))
    }
}

// --- Lists ------------------------------------------------------------------------------------------------------------

/** A made-up game: always the same few, so a list's order is the only thing that changes. */
private class Sample(val name: String, val hue: Int, val year: Int, val stars: Float, val hours: Int, val played: Int, val added: Int, val system: String, val mine: Int, val length: Int, val way: Int)

private val Samples = listOf(
    Sample("Comet Run", 0, 1998, 4.2f, 12, 3, 1, "SNES", 10, 10, 95),
    Sample("Island Days", 1, 2020, 4.6f, 85, 2, 4, "Switch", 7, 60, 40),
    Sample("Night Garden", 2, 2005, 4.9f, 4, 1, 2, "GBA", 8, 6, 65),
    Sample("Paper Kingdom", 3, 2012, 3.8f, 30, 4, 3, "3DS", 9, 25, 80),
)

/** The same four games in [order], each with the value it is ordered by. */
@Composable
private fun SortScene(order: SortOrder) {
    val games = when (order) {
        SortOrder.Name -> Samples
        SortOrder.Recent -> Samples.sortedBy { it.played }
        SortOrder.MostPlayed -> Samples.sortedByDescending { it.hours }
        SortOrder.Year -> Samples.sortedByDescending { it.year }
        SortOrder.Rating -> Samples.sortedByDescending { it.stars }
        SortOrder.MyRating -> Samples.sortedByDescending { it.mine }
        SortOrder.Added -> Samples.sortedByDescending { it.added }
        SortOrder.System -> Samples.sortedBy { it.system }
        SortOrder.Length -> Samples.sortedBy { it.length }
        SortOrder.Progress -> Samples.sortedByDescending { it.way }
    }
    LinesScene(games.mapIndexed { i, g ->
        Line(g.name, g.hue, when (order) {
            SortOrder.Name -> g.name.take(1)
            SortOrder.MostPlayed -> formatPlayLong(g.hours * 3600L)
            SortOrder.Year -> "${g.year}"
            SortOrder.Rating -> "★ ${g.stars}"
            SortOrder.MyRating -> "★ ${RatingUi.stars(g.mine)}"
            SortOrder.System -> g.system
            SortOrder.Length -> io.github.zahakj.tandem.data.HowFar.about(g.length * 3600L)
            SortOrder.Progress -> "${g.way}%"
            SortOrder.Recent, SortOrder.Added -> ""
        }, when (order) { SortOrder.Recent -> Glyph.History; SortOrder.Added -> Glyph.Plus; else -> null }.takeIf { i == 0 })
    })
}

private class Line(val name: String, val hue: Int, val value: String = "", val glyph: Glyph? = null)

@Composable
private fun LinesScene(lines: List<Line>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    // Names as tall as their line has room for: whole, whatever the size of the picture and of the text.
    val full = MaterialTheme.typography.labelLarge
    val room = (maxHeight - 18.dp - 5.dp * (lines.size - 1)) / lines.size * 0.62f
    val fits = with(LocalDensity.current) { minOf(full.fontSize.toPx(), room.toPx()).toSp() }
    val style = full.copy(fontSize = fits, lineHeight = fits * 1.4f)
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.Night, Palette.NightDeep))).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        val accents = Themes.live.accents
        for (l in lines) Row(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(9.dp)).background(Palette.Card).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.fillMaxHeight(0.66f).aspectRatio(1f).clip(RoundedCornerShape(6.dp)).background(accents[l.hue % accents.size]))
            Spacer(Modifier.width(8.dp))
            // Every name at one size: one too long for its line ends in "…", never against its value.
            Text(l.name, Modifier.weight(1f), style = style, color = Palette.Text, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (l.glyph != null || l.value.isNotEmpty()) Spacer(Modifier.width(8.dp))
            if (l.glyph != null) GlyphIcon(l.glyph, Palette.Butter, Modifier.size(18.dp))
            else if (l.value.isNotEmpty()) Text(l.value, style = style, color = Palette.Butter, maxLines = 1)
        }
    }
}

/** Sorting by name with "The" counted ("The Dunes" at T) or passed over (at D). */
@Composable
internal fun ArticlesScene(skipped: Boolean) {
    val dunes = Line("The Dunes", 2, if (skipped) "D" else "T")
    val rest = listOf(Line("Comet Run", 0, "C"), Line("Night Garden", 1, "N"))
    LinesScene(if (skipped) listOf(rest[0], dunes, rest[1]) else rest + dunes)
}

/** Five songs, in their order or mixed. */
@Composable
internal fun ShuffleScene(on: Boolean) = Row(
    Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.Night, Palette.NightDeep))).padding(12.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    val accents = Themes.live.accents
    for (n in if (on) listOf(3, 1, 5, 2, 4) else listOf(1, 2, 3, 4, 5)) Box(
        Modifier.weight(1f).aspectRatio(0.62f).clip(RoundedCornerShape(10.dp)).background(accents[n % accents.size]), contentAlignment = Alignment.Center,
    ) { ShrinkText("$n", MaterialTheme.typography.titleLarge, color = Palette.OnAccent, maxLines = 1) }
}

// --- Sound ------------------------------------------------------------------------------------------------------------

/** Twenty bars rising, as many lit as it is loud. */
@Composable
private fun VolumeScene(v: Float) = Row(
    Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.Night, Palette.NightDeep))).padding(horizontal = 22.dp, vertical = 24.dp),
    horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom,
) {
    val n = 20
    // The first step of the track is quiet, not silent.
    val lit = 1f + v * (n - 1)
    for (i in 0 until n) Box(
        Modifier.weight(1f).fillMaxHeight(0.16f + 0.84f * i / (n - 1)).clip(RoundedCornerShape(50))
            .background(if (i < lit.roundToInt()) lerp(Palette.Mint, Palette.Peach, i / (n - 1f)) else Palette.Muted.copy(alpha = 0.22f)),
    )
}

/** Resting on a game: the wait, then its clip plays. Silent for null. The track under it is to scale. */
@Composable
private fun SoundbiteScene(waitMs: Int?) {
    val span = 2400f
    val clock = loopClock(span.toInt())
    MiniScreen { t, u ->
        val now = clock.value * span
        val playing = waitMs != null && now >= waitMs
        val s = 48 * u
        val c = Offset(size.width / 2, 40 * u)
        for (i in listOf(0, 2)) miniTile(t, c.x - s / 2 + (i - 1) * 62 * u, c.y - s / 2, s, s, i, 7 * u, 0.3f)
        miniTile(t, c.x - s / 2, c.y - s / 2, s, s, 1, 7 * u)
        miniRing(t, c.x - s / 2, c.y - s / 2, s, s, 7 * u, 1.4f * u)
        if (waitMs != null) for (k in 0 until 5) {
            val beat = if (playing) 0.45f + 0.55f * kotlin.math.abs(kotlin.math.sin((now / 260f + k * 0.9f) * PI)).toFloat() else 0.12f
            val h = 26 * u * beat
            miniBar(c.x + (k - 2) * 7 * u - 2 * u, c.y - h / 2, 4 * u, h, t.onAccent, if (playing) 1f else 0.6f)
        }
        val x = size.width * 0.14f
        val w = size.width * 0.72f
        miniBar(x, 80 * u, w, 6 * u, t.muted, 0.3f)
        if (waitMs != null) miniBar(x + w * waitMs / span, 80 * u, w * (1 - waitMs / span), 6 * u, t.peach)
        drawCircle(t.text, 4 * u, Offset(x + w * now / span, 83 * u))
    }
}

/** One swipe on the trackpad, and how far the pointer goes for it. */
@Composable
private fun PointerScene(v: Float) = MiniScreen(mirror = false) { t, u ->
    val pad = Offset(8 * u, 58 * u)
    glass(t, pad, Size(52 * u, 34 * u), u)
    drawLine(t.butter, pad + Offset(14 * u, 17 * u), pad + Offset(34 * u, 17 * u), 5 * u, StrokeCap.Round)
    drawCircle(t.butter, 5 * u, pad + Offset(34 * u, 17 * u))
    val at = Offset(8 * u, 8 * u)
    val sz = Size(size.width - 16 * u, 42 * u)
    glass(t, at, sz, u)
    val from = at + Offset(10 * u, 24 * u)
    val to = from + Offset((sz.width - 26 * u) * (0.12f + 0.88f * v), 0f)
    drawLine(t.sky.copy(alpha = 0.5f), from, to, 3 * u, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(0.1f, 6 * u)))
    pointer(t, to, u)
}

/** The mouse pointer, its tip at [at]. */
private fun DrawScope.pointer(t: ThemeSpec, at: Offset, u: Float) {
    val p = androidx.compose.ui.graphics.Path().apply {
        moveTo(at.x, at.y - 9 * u); lineTo(at.x + 13 * u, at.y + 4 * u); lineTo(at.x + 6 * u, at.y + 5 * u); lineTo(at.x + 1 * u, at.y + 11 * u); close()
    }
    drawPath(p, t.text)
}

// --- Speed ------------------------------------------------------------------------------------------------------------

/** [glyph] with [of] steps beside it, the first [level] lit; for null, all outlined: it stays as it is. */
@Composable
private fun LevelScene(glyph: Glyph, level: Int?, of: Int) = Row(
    Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.Night, Palette.NightDeep))).padding(horizontal = 26.dp, vertical = 20.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom,
) {
    GlyphIcon(glyph, if (level == null || level == 0) Palette.Muted else Palette.Peach, Modifier.weight(1.4f).aspectRatio(1f))
    for (i in 1..of) {
        val shape = RoundedCornerShape(10.dp)
        val tall = Modifier.weight(1f).fillMaxHeight(0.35f + 0.65f * i / of)
        Box(
            if (level == null) tall.dashed(Palette.Muted)
            else tall.clip(shape).background(if (i <= level) lerp(Palette.Mint, Palette.Peach, (i - 1f) / (of - 1)) else Palette.Muted.copy(alpha = 0.2f)),
        )
    }
}

/** A dashed outline in [c]. */
private fun Modifier.dashed(c: Color): Modifier = drawBehind {
    drawRoundRect(c, cornerRadius = CornerRadius(10.dp.toPx()), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
}

/** A ball crossing the screen, drawn once for each time the screen redraws; outlined for null. */
@Composable
private fun RefreshScene(hz: Int?) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
    MiniScreen { t, u ->
        val n = ((hz ?: 60) / 12).coerceIn(3, 14)
        val left = 16 * u
        val w = size.width - 2 * left
        for (i in 0 until n) {
            val f = i / (n - 1f)
            val c = Offset(left + w * f, 52 * u - 26 * u * kotlin.math.sin(f * PI).toFloat())
            if (hz == null) drawCircle(t.muted, 6 * u, c, style = Stroke(1.2f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * u, 2.4f * u))))
            else drawCircle(t.peach, 6 * u, c, alpha = 0.25f + 0.75f * f)
        }
    }
    if (hz != null) Text("$hz", Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleMedium, color = Palette.Text, maxLines = 1)
}

// --- Buttons ----------------------------------------------------------------------------------------------------------

/** One press, two quick ones, or a long one, on a line of time under the button. */
@Composable
private fun GestureScene(g: Gesture) = MiniScreen { t, u ->
    val c = Offset(size.width / 2, 34 * u)
    drawCircle(t.card, 22 * u, c)
    drawCircle(t.sky, 14 * u, c)
    val rings = when (g) { Gesture.Press -> 1; Gesture.Double -> 2; Gesture.Hold -> 0 }
    for (k in 0 until rings) drawCircle(t.sky, (19 + 6 * k) * u, c, style = Stroke(2 * u))
    if (g == Gesture.Hold) drawArc(t.butter, -90f, 270f, false, c - Offset(20 * u, 20 * u), Size(40 * u, 40 * u), style = Stroke(4 * u, cap = StrokeCap.Round))
    val x = size.width * 0.18f
    val w = size.width * 0.64f
    val y = 74 * u
    miniBar(x, y + 4 * u, w, 2 * u, t.muted, 0.5f)
    for ((at, long) in when (g) { Gesture.Press -> listOf(0.1f to 0.12f); Gesture.Double -> listOf(0.1f to 0.12f, 0.3f to 0.12f); Gesture.Hold -> listOf(0.1f to 0.75f) })
        miniBar(x + w * at, y, w * long, 10 * u, if (g == Gesture.Hold) t.butter else t.sky)
}

/**
 * Whose panel opens: Tandem's with Pip and its reading, the maker's with its name, or both beside each other. None: an empty screen.
 */
@Composable
internal fun PanelScene(choice: PanelChoice, maker: String = panelMaker()) = Row(
    Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.Night, Palette.NightDeep))).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    if (choice == PanelChoice.Tandem || choice == PanelChoice.Both) PanelCard(true, "Tandem") // tx-ok: a name
    if (choice == PanelChoice.Maker || choice == PanelChoice.Both) PanelCard(false, maker)
    if (choice == PanelChoice.Off) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.EyeOff, Palette.Muted, Modifier.size(36.dp)) }
}

@Composable
private fun panelMaker(): String = (MonitorKeyPick.maker ?: io.github.zahakj.tandem.monitor.MonitorDevice.known?.let { k ->
    if (k == io.github.zahakj.tandem.monitor.DeviceKind.Retroid) io.github.zahakj.tandem.monitor.Maker.Retroid else null
} ?: io.github.zahakj.tandem.monitor.Maker.Ayn).label

@Composable
private fun androidx.compose.foundation.layout.RowScope.PanelCard(tandem: Boolean, name: String) {
    val color = if (tandem) Palette.Sky else Palette.Butter
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.22f)).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        GlyphIcon(if (tandem) Glyph.Pip else Glyph.Gauge, color, Modifier.size(30.dp))
        ShrinkText(name, MaterialTheme.typography.titleSmall, color = Palette.Text, maxLines = 1)
    }
}

/** Tandem Monitor as it opens over a game: the frame rate, large, over its graph. */
@Composable
private fun MonitorFaceScene() = Box(Modifier.fillMaxSize()) {
    MiniScreen { t, u ->
        val n = 22
        val w = (size.width - 24 * u) / n
        for (i in 0 until n) {
            val h = (if (i == 14) 34f else 17f + 3f * (i % 3)) * u
            drawRoundRect(if (i == 14) t.peach else t.sky, Offset(12 * u + i * w, size.height - 10 * u - h), Size(w * 0.6f, h), CornerRadius(1.5f * u))
        }
    }
    Text("60 fps", Modifier.align(Alignment.TopStart).padding(14.dp), style = MaterialTheme.typography.headlineSmall, color = Palette.Mint, maxLines = 1) // tx-ok: a reading, as the Monitor shows it
}

/** The menu over the game: a sheet along the starting edge, its rows under one another, the first one lit. */
@Composable
private fun MenuScene() = MiniScreen { t, u ->
    val w = size.width * 0.36f
    drawRect(t.cardHigh.copy(alpha = 1f), Offset.Zero, Size(w, size.height))
    val step = (size.height - 34 * u) / 5
    for (i in 0 until 5) {
        val y = 26 * u + i * step
        if (i == 0) drawRoundRect(t.mint, Offset(5 * u, y), Size(w - 10 * u, step - 3 * u), CornerRadius(4 * u))
        miniBar(11 * u, y + (step - 3 * u) / 2 - 2 * u, w * (0.5f - 0.06f * (i % 3)), 4 * u, if (i == 0) t.backgroundDeep else t.text, if (i == 0) 0.8f else 0.4f)
    }
}

/** Holding Home: Tandem's covers to switch between, or Android's tall app cards. */
@Composable
private fun HoldHomeScene(tandem: Boolean) = MiniScreen { t, u ->
    if (tandem) {
        for (i in 0 until 4) miniTile(t, size.width / 2 + (i - 2) * 36 * u + 3 * u, 32 * u, 30 * u, 36 * u, i, 6 * u, if (i == 1) 1f else 0.6f)
        miniRing(t, size.width / 2 - 33 * u, 32 * u, 30 * u, 36 * u, 6 * u, 1.4f * u)
    } else {
        drawRect(Color.Black.copy(alpha = 0.5f))
        for (i in listOf(0, 2, 1)) {
            val big = i == 1
            val h = (if (big) 74 else 62) * u
            val w = h * 0.62f
            val at = Offset(size.width / 2 + (i - 1) * 52 * u - w / 2, (size.height - h) / 2)
            drawRoundRect(lerp(t.cardHigh, Color.White, 0.75f), at, Size(w, h), CornerRadius(5 * u))
            drawRoundRect(listOf(t.peach, t.sky, t.mint)[i], at, Size(w, 11 * u), CornerRadius(5 * u))
            for (k in 0 until 3) miniBar(at.x + 5 * u, at.y + (20 + k * 11) * u, w * 0.7f, 4 * u, Color.Black, 0.22f)
        }
    }
}

// --- Private games ----------------------------------------------------------------------------------------------------

/** The network while a hidden game is in front, open behind Tandem, and closed. */
@Composable
private fun OfflineScene(playing: Boolean, behind: Boolean) = Row(
    Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.Night, Palette.NightDeep))).padding(horizontal = 12.dp, vertical = 14.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    for ((i, off) in listOf(playing, behind, false).withIndex()) Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(9.dp))) {
            MiniScreen { t, u ->
                if (i == 0) miniArt(t, 0f, 0f, size.width, size.height)
                else {
                    drawRect(t.card)
                    val s = size.width * 0.24f
                    for (r in 0 until 3) for (c in 0 until 3) miniTile(t, size.width * (0.09f + 0.29f * c), 8 * u + r * s * 1.2f, s, s, r * 3 + c, s * 0.25f, 0.5f)
                    // The game, small, still open.
                    if (i == 1) {
                        val w = size.width * 0.6f
                        miniArt(t, size.width - w - 6 * u, size.height - 34 * u, w, 28 * u)
                        drawRoundRect(t.text, Offset(size.width - w - 6 * u, size.height - 34 * u), Size(w, 28 * u), CornerRadius(3 * u), style = Stroke(2 * u))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        GlyphIcon(if (off) Glyph.WifiOff else Glyph.Wifi, if (off) Palette.Peach else Palette.Mint, Modifier.size(26.dp))
    }
}

// --- Switches ---------------------------------------------------------------------------------------------------------

/** The handheld held on its side: the picture turns with it, or stays put. */
@Composable
internal fun RotateScene(on: Boolean) = MiniScreen(mirror = false) { t, u ->
    val w = 46 * u
    val h = 82 * u
    val at = Offset((size.width - w) / 2, 9 * u)
    drawRoundRect(Color.Black, at - Offset(2 * u, 2 * u), Size(w + 4 * u, h + 4 * u), CornerRadius(7 * u))
    drawRoundRect(t.cardHigh, at, Size(w, h), CornerRadius(5 * u))
    fun page(o: Offset, pw: Float, ph: Float) {
        drawCircle(t.butter, minOf(pw, ph) * 0.13f, o + Offset(pw * 0.78f, ph * 0.2f))
        for (i in 0 until 3) miniBar(o.x + pw * 0.1f, o.y + ph * (0.42f + 0.18f * i), pw * (0.8f - 0.15f * i), minOf(pw, ph) * 0.1f, if (i == 0) t.text else t.muted)
    }
    if (on) page(at, w, h)
    else {
        val c = at + Offset(w / 2, h / 2)
        rotate(90f, c) { page(c - Offset(h / 2, w / 2), h, w) }
    }
    for (side in listOf(-1f, 1f)) {
        val r = 14 * u
        val c = Offset(size.width / 2 + side * 50 * u, size.height / 2)
        drawArc(t.muted, if (side < 0) 110f else -70f, 140f, false, c - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(2 * u, cap = StrokeCap.Round))
    }
}

/** A new game in front, and the last one closed or still open beside it. */
@Composable
internal fun ClosePreviousScene(on: Boolean) = MiniScreen { t, u ->
    val back = Offset(size.width * 0.07f, 26 * u)
    val sz = Size(size.width * 0.36f, 48 * u)
    if (on) {
        drawRoundRect(t.muted, back, sz, CornerRadius(6 * u), alpha = 0.7f, style = Stroke(1.4f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5 * u, 4 * u))))
        glyph(Glyph.Close, t.muted, back + Offset(sz.width / 2, sz.height / 2), 22 * u)
    } else {
        miniTile(t, back.x, back.y, sz.width, sz.height, 3, 6 * u)
        drawCircle(t.mint, 4 * u, back + Offset(9 * u, 9 * u))
    }
    val x = size.width * 0.5f
    miniTile(t, x, 18 * u, size.width * 0.43f, 64 * u, 1, 7 * u)
    miniRing(t, x, 18 * u, size.width * 0.43f, 64 * u, 7 * u, 1.3f * u)
    drawCircle(t.mint, 4 * u, Offset(x + 10 * u, 28 * u))
}

/** The home with this week's picks across its top, or without. */
@Composable
internal fun WeekScene(on: Boolean) = MiniScreen { t, u ->
    if (on) {
        drawRoundRect(t.cardHigh, Offset(8 * u, 8 * u), Size(size.width - 16 * u, 50 * u), CornerRadius(7 * u))
        for (i in 0 until 3) {
            val w = (size.width - 40 * u) / 3
            val x = 14 * u + i * (w + 6 * u)
            miniTile(t, x, 14 * u, w, 38 * u, i, 5 * u)
            star(t.butter, Offset(x + w - 9 * u, 23 * u), 6 * u)
        }
        miniTiles(t, u, 66 * u, 26 * u, focus = -1)
    } else for (r in 0 until 3) miniTiles(t, u, (8 + r * 30) * u, 24 * u, focus = -1)
}

private fun DrawScope.star(c: Color, at: Offset, r: Float) {
    val p = androidx.compose.ui.graphics.Path()
    for (i in 0 until 10) {
        val a = -PI / 2 + i * PI / 5
        val d = if (i % 2 == 0) r else r * 0.45f
        val o = at + Offset((d * kotlin.math.cos(a)).toFloat(), (d * kotlin.math.sin(a)).toFloat())
        if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y)
    }
    p.close()
    drawPath(p, c)
}

/** A key going down on the Deck: with [sound] it clicks, else it buzzes; off, it only goes down. */
@Composable
internal fun KeyScene(on: Boolean, sound: Boolean) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    MiniScreen(mirror = false) { t, u ->
        val k = 36 * u
        for (i in -1..1) drawRoundRect(if (i == 0) t.lavender else t.card, Offset(size.width / 2 + i * 42 * u - k / 2, 36 * u), Size(k, k), CornerRadius(7 * u))
        if (on) for (j in 0 until 3) {
            if (sound) {
                val r = (24 + j * 8) * u
                drawArc(t.butter, -125f, 70f, false, Offset(size.width / 2 - r, 46 * u - r), Size(2 * r, 2 * r), style = Stroke(2.4f * u, cap = StrokeCap.Round))
            } else for (side in listOf(-1f, 1f)) {
                val x = size.width / 2 + side * (22 + j * 5) * u
                drawLine(t.butter, Offset(x, (44 - j * 4) * u), Offset(x, (64 + j * 4) * u), 2.4f * u, StrokeCap.Round)
            }
        }
    }
}

/** A game's details with its achievements, or without. */
@Composable
internal fun AchievementsScene(on: Boolean) = Box(Modifier.fillMaxSize()) {
    MiniScreen { t, u ->
        miniArt(t, 0f, 0f, size.width, 44 * u)
        miniBar(10 * u, 52 * u, size.width * 0.42f, 7 * u, t.text)
        if (on) { miniBar(10 * u, 88 * u, size.width - 20 * u, 4 * u, t.muted, 0.3f); miniBar(10 * u, 88 * u, (size.width - 20 * u) * 0.6f, 4 * u, t.butter) }
        else for (i in 0 until 2) miniBar(10 * u, (68 + i * 10) * u, size.width * (0.8f - 0.2f * i), 4 * u, t.muted)
    }
    if (on) Row(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 26.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in 0 until 5) GlyphChip(Glyph.Trophy, if (i < 3) Palette.Butter else Palette.Muted, 24.dp, Modifier.graphicsLayer { alpha = if (i < 3) 1f else 0.5f }, round = true)
    }
}
