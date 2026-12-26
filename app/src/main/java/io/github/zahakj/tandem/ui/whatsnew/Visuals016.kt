package io.github.zahakj.tandem.ui.whatsnew

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ArtSets
import io.github.zahakj.tandem.ui.ArtSubject
import io.github.zahakj.tandem.ui.FitText
import io.github.zahakj.tandem.ui.Glyph
import io.github.zahakj.tandem.ui.GlyphChip
import io.github.zahakj.tandem.ui.GlyphIcon
import io.github.zahakj.tandem.ui.Palette
import io.github.zahakj.tandem.ui.SetIconPreview
import io.github.zahakj.tandem.ui.ThemeSpec
import io.github.zahakj.tandem.ui.Themes
import kotlin.math.PI
import kotlin.math.sin

/*
 * The 0.16 deck's pictures, made the way the earlier ones are (Visuals09.kt to Visuals015.kt): pieces of Tandem drawn
 * with sample data at the design size from the start side, arriving part by part and then playing on a loop; Reduce
 * motion holds each on its most telling moment. The games are made up; the words are Tandem's own strings, so every
 * language gets its own.
 */

/** A rounded card in the theme's card colour, with a soft shadow. */
private fun Modifier.panel(corner: Dp = 16.dp, shadow: Float = 8f): Modifier =
    graphicsLayer { shape = RoundedCornerShape(corner); clip = true; shadowElevation = shadow * density }.background(Palette.Card)

/** A small pill with a word in it. */
@Composable
private fun Pill(text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false, on: Color = Palette.OnAccent) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(if (filled) color else color.copy(alpha = 0.2f)).padding(horizontal = 9.dp, vertical = 2.dp),
    ) { FitText(text, MaterialTheme.typography.labelMedium, color = if (filled) on else color, minScale = 0.6f) }
}

/** A tick in a small round badge. */
@Composable
private fun Tick(color: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size).clip(CircleShape).background(color)) {
        val w = this.size.width
        val p = Path().apply { moveTo(w * 0.28f, w * 0.52f); lineTo(w * 0.44f, w * 0.68f); lineTo(w * 0.73f, w * 0.34f) }
        drawPath(p, Palette.OnAccent, style = Stroke(w * 0.13f, cap = StrokeCap.Round))
    }
}

// --- 1. Make it yours, beside your home -------------------------------------------------------------------------

private val Looks = listOf("coral", "paper", "pastel-night")

/** The ground of a home in [t]: Coral's lake after sunset, any other theme its own two colours. */
private fun DrawScope.ground(t: ThemeSpec) {
    val w = size.width
    val h = size.height
    if (t.id != "coral") {
        drawRect(Brush.verticalGradient(listOf(t.background, t.backgroundDeep)))
        drawCircle(Brush.radialGradient(listOf(t.accent.copy(alpha = 0.3f), Color.Transparent), Offset(w * 0.85f, h * 0.1f), h * 0.8f), h * 0.8f, Offset(w * 0.85f, h * 0.1f))
        return
    }
    val shore = h * 0.56f
    drawRect(Brush.verticalGradient(listOf(Color(0xFF14233F), Color(0xFF3B4F7C), Color(0xFFE9907C)), 0f, shore), size = Size(w, shore))
    // The ringed planet, low in the sky.
    val planet = Offset(w * 0.68f, h * 0.2f)
    drawCircle(Color(0xFFF3C9A8), h * 0.11f, planet)
    drawOval(Color(0xFFFFE3CC), Offset(planet.x - h * 0.2f, planet.y - h * 0.025f), Size(h * 0.4f, h * 0.05f), style = Stroke(h * 0.012f))
    // Peaks on both shores, and the same again in the water.
    fun peaks(up: Boolean, color: Color) {
        val p = Path()
        val d = if (up) -1f else 1f
        p.moveTo(0f, shore)
        listOf(0.0f to 0.26f, 0.14f to 0.36f, 0.3f to 0.08f, 0.5f to 0.02f, 0.7f to 0.1f, 0.84f to 0.3f, 1f to 0.2f).forEach { (x, y) -> p.lineTo(w * x, shore + d * h * y) }
        p.lineTo(w, shore); p.close()
        drawPath(p, color)
    }
    drawRect(Brush.verticalGradient(listOf(Color(0xFFD98A7E), Color(0xFF27456E), Color(0xFF0C1826)), shore, h), Offset(0f, shore), Size(w, h - shore))
    peaks(false, Color(0xFF1C3154).copy(alpha = 0.55f))
    peaks(true, Color(0xFF1B2A4A))
}

/** Your home on one side wearing the theme being tried, the choices on the other with that theme large. */
@Composable
internal fun BesideVisual() {
    val t = rememberLoop(9000, still = 0.1f)
    val pick by remember { derivedStateOf { (t.value * Looks.size).toInt().coerceAtMost(Looks.size - 1) } }
    val themes = remember { Looks.mapNotNull { Themes.byId(it) } }
    val theme = themes[pick % themes.size]
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // The home, as it will look.
        Box(Modifier.weight(1.2f).fillMaxHeight().arrive(0).panel(16.dp)) {
            Canvas(Modifier.fillMaxSize()) { ground(theme) }
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                for (row in 0..1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    for (k in 0..2) Box(Modifier.arrive(1 + k)) { SampleTile(row * 3 + k, 46.dp) }
                }
            }
            Pill(Tx.s(R.string.studio_trying_name, Tx.s(theme.nameRes)), theme.accent, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).arrive(4), filled = true, on = theme.onAccent)
        }
        // The choices: tabs, the one being chosen shown large, and the others under it.
        Column(Modifier.weight(1f).fillMaxHeight().arrive(2).panel(16.dp).padding(9.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Pill(Tx.s(R.string.studio_tab_discover), Palette.Mint, Modifier.weight(1f, fill = false), filled = true)
                listOf(Glyph.Grid, Glyph.Home, Glyph.Sliders, Glyph.Share).forEach { GlyphChip(it, Palette.Muted, size = 20.dp, round = true) }
            }
            Box(Modifier.fillMaxWidth().weight(1f).arrive(3).clip(RoundedCornerShape(12.dp))) {
                Canvas(Modifier.fillMaxSize()) { ground(theme) }
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, theme.backgroundDeep.copy(alpha = 0.9f)))).padding(horizontal = 9.dp, vertical = 6.dp)) {
                    FitText(Tx.s(theme.nameRes), MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = theme.text, minScale = 0.6f)
                    FitText(Tx.s(theme.taglineRes), MaterialTheme.typography.labelSmall, color = theme.muted, minScale = 0.6f)
                }
            }
            Row(Modifier.fillMaxWidth().height(34.dp).arrive(5), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                themes.forEachIndexed { i, spec ->
                    Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp)).then(if (i == pick) Modifier.border(2.5.dp, spec.accent, RoundedCornerShape(9.dp)) else Modifier)) {
                        Canvas(Modifier.fillMaxSize()) { ground(spec) }
                    }
                }
            }
        }
    }
}

// --- 2. Art for every console -----------------------------------------------------------------------------------

/** The same systems drawn three ways, turn by turn: each one's console, its games, its controller. */
@Composable
internal fun ConsoleArtVisual() {
    val t = rememberLoop(9000, still = 0.1f)
    val subjects = remember { listOf(ArtSubject.Machine, ArtSubject.Games, ArtSubject.Controller) }
    val at by remember { derivedStateOf { (t.value * subjects.size).toInt().coerceAtMost(subjects.size - 1) } }
    Column(Modifier.fillMaxSize().arrive(0).panel(18.dp).padding(horizontal = 14.dp, vertical = 12.dp)) {
        for (row in 0..1) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (k in 0..3) {
                    val (id, short) = Samples[row * 4 + k]
                    Box(Modifier.size(70.dp).arrive(1 + row * 4 + k).clip(RoundedCornerShape(18.dp))) {
                        Turning(at, Modifier.fillMaxSize()) { s -> SetIconPreview(ArtSets.PASTEL, id, short, subject = subjects[s]) }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().arrive(9), horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
            subjects.forEachIndexed { i, s -> Pill(s.label, Palette.Lavender, filled = i == at) }
        }
    }
}

// --- 3. Get your emulators --------------------------------------------------------------------------------------

/** Three systems, an emulator coming for each: its ring fills, then it is ready. */
@Composable
internal fun EmulatorsVisual() {
    val t = rememberLoop(8400, still = 0.95f)
    val tints = listOf(Palette.Peach, Palette.Sky, Palette.Lavender)
    Column(Modifier.fillMaxSize().arrive(0).panel(18.dp).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphChip(Glyph.Download, Palette.Mint, size = 28.dp, round = true)
            Spacer(Modifier.width(9.dp))
            Column {
                FitText(Tx.s(R.string.getemu_title), MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Text, minScale = 0.7f)
                FitText(Tx.s(R.string.getemu_detail), MaterialTheme.typography.labelMedium, color = Palette.Muted, minScale = 0.5f)
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            for (i in 0..2) {
                val from = 0.08f + i * 0.26f
                val done by remember(i) { derivedStateOf { t.value >= from + 0.24f } }
                Row(
                    Modifier.fillMaxWidth().weight(1f).arrive(1 + i).clip(RoundedCornerShape(14.dp)).background(Palette.CardHigh).padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SampleTile(listOf(0, 1, 5)[i], 34.dp, corner = 10.dp)
                    Spacer(Modifier.width(10.dp))
                    // The emulator's name, as a line: no app is named here.
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.fillMaxWidth(0.5f + 0.12f * i).height(7.dp).clip(RoundedCornerShape(50)).background(Palette.Text.copy(alpha = 0.85f)))
                        Pill("★ " + Tx.s(R.string.getemu_suggested), Palette.Butter)
                    }
                    Spacer(Modifier.width(8.dp))
                    Turning(done, Modifier.size(28.dp)) { ready ->
                        if (ready) Tick(Palette.Mint, 28.dp) else Canvas(Modifier.fillMaxSize()) {
                            val w = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
                            drawCircle(tints[i].copy(alpha = 0.25f), size.minDimension / 2 - w.width / 2, style = w)
                            drawArc(tints[i], -90f, 360f * seg(t.value, from, from + 0.24f), false, Offset(w.width / 2, w.width / 2), Size(size.width - w.width, size.height - w.width), style = w)
                        }
                    }
                }
            }
        }
    }
}

// --- 4. Archive a game, and saves on your own PC ----------------------------------------------------------------

/** A game put away: its cover greys with a small box and the space comes back. Beside it, its saves kept on a PC. */
@Composable
internal fun ArchiveSavesVisual() {
    val t = rememberLoop(9000, still = 0.6f)
    val away by remember { derivedStateOf { t.value in 0.3f..0.92f } }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight().arrive(0).panel(16.dp).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).aspectRatio(0.74f).arrive(1)) {
                SampleCover(3, Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)))
                // Put away: grey, with the small box in its corner, as its tile is drawn.
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.72f * seg(t.value, 0.3f, 0.42f) * (1f - seg(t.value, 0.92f, 0.98f)) }.clip(RoundedCornerShape(12.dp)).background(Color(0xFF50525C)))
                Box(Modifier.align(Alignment.BottomEnd).padding(7.dp).size(26.dp).graphicsLayer { alpha = if (away) 1f else 0f }.clip(CircleShape).background(Color.Black.copy(alpha = 0.62f)).padding(6.dp)) { GlyphIcon(Glyph.Box, Color.White) }
            }
            Spacer(Modifier.height(9.dp))
            Turning(away, Modifier.height(22.dp)) { a ->
                if (a) Pill(Tx.s(R.string.archive_state), Palette.Butter, filled = true) else Pill("1.2 GB", Palette.Muted) // tx-ok: a made-up size
            }
        }
        Column(Modifier.weight(1.15f).fillMaxHeight().arrive(2).panel(16.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphChip(Glyph.Monitor, Palette.Sky, size = 28.dp, round = true)
                Spacer(Modifier.width(8.dp))
                Column {
                    FitText(Tx.s(R.string.saves_title), MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Text, minScale = 0.6f)
                    FitText(Tx.s(R.string.shop_library_pc), MaterialTheme.typography.labelMedium, color = Palette.Sky, minScale = 0.6f)
                }
            }
            // The save, and the earlier ones under it: a new one comes in on top each turn.
            for (i in 0..2) {
                val newest = i == 0
                Row(
                    Modifier.fillMaxWidth().weight(1f).arrive(3 + i)
                        .graphicsLayer { if (newest) { val p = seg(t.value, 0.5f, 0.62f); alpha = 0.35f + 0.65f * p; translationY = -6.dp.toPx() * (1f - p) } else alpha = 0.75f - 0.2f * i }
                        .clip(RoundedCornerShape(11.dp)).background(if (newest) Palette.Sky.copy(alpha = 0.2f) else Palette.CardHigh).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(18.dp)) { GlyphIcon(Glyph.Save, if (newest) Palette.Sky else Palette.Muted) }
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50)).background(Palette.Text.copy(alpha = if (newest) 0.85f else 0.4f)))
                    Spacer(Modifier.width(18.dp - 5.dp * i))
                }
            }
        }
    }
}

// --- 5. Trophies, Journal, Stats and Play next ------------------------------------------------------------------

/** One of the four places: its glyph and name over a small drawing of what it shows. */
@Composable
private fun Place(glyph: Glyph, name: String, color: Color, modifier: Modifier, picture: @Composable () -> Unit) {
    Column(modifier.panel(14.dp, shadow = 5f).padding(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphChip(glyph, color, size = 22.dp, round = true)
            Spacer(Modifier.width(7.dp))
            FitText(name, MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Text, minScale = 0.55f)
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(9.dp))) { picture() }
    }
}

/** Trophies' ring closing, a day's page in the Journal, a week as hills in Stats, and Play next's idea with its reason. */
@Composable
internal fun PlacesVisual() {
    val t = rememberLoop(8000, still = 0.8f)
    val mint = Palette.Mint; val peach = Palette.Peach; val lav = Palette.Lavender; val sky = Palette.Sky; val butter = Palette.Butter
    val text = Palette.Text; val high = Palette.CardHigh; val deep = Palette.NightDeep
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Place(Glyph.Trophy, Tx.s(R.string.apps_achievements_title), butter, Modifier.weight(1f).fillMaxHeight().arrive(0)) {
                Canvas(Modifier.fillMaxSize()) {
                    // The closest one: its ring nearly round, and its bar.
                    val r = size.height * 0.36f
                    val c = Offset(r + 6.dp.toPx(), size.height / 2)
                    val w = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(butter.copy(alpha = 0.25f), r, c, style = w)
                    drawArc(butter, -90f, 360f * (0.55f + 0.31f * seg(t.value, 0.1f, 0.6f)), false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = w)
                    drawCircle(butter, r * 0.42f, c)
                    val x = c.x + r + 12.dp.toPx()
                    drawRoundRect(text.copy(alpha = 0.85f), Offset(x, c.y - 10.dp.toPx()), Size((size.width - x) * 0.8f, 6.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(9f))
                    drawRoundRect(high, Offset(x, c.y + 3.dp.toPx()), Size(size.width - x - 4.dp.toPx(), 5.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(9f))
                    drawRoundRect(butter, Offset(x, c.y + 3.dp.toPx()), Size((size.width - x - 4.dp.toPx()) * (0.55f + 0.31f * seg(t.value, 0.1f, 0.6f)), 5.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(9f))
                }
            }
            Place(Glyph.Journal, Tx.s(R.string.apps_journal_title), peach, Modifier.weight(1f).fillMaxHeight().arrive(1)) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    // A day's page, with its games.
                    for (k in 0..2) Box(Modifier.weight(1f).aspectRatio(1.25f).graphicsLayer { alpha = 0.35f + 0.65f * seg(t.value, 0.15f + 0.14f * k, 0.3f + 0.14f * k) }) {
                        SampleCover(k + 2, Modifier.fillMaxSize().clip(RoundedCornerShape(7.dp)))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Place(Glyph.Chart, Tx.s(R.string.apps_stats_title), mint, Modifier.weight(1f).fillMaxHeight().arrive(2)) {
                Canvas(Modifier.fillMaxSize()) {
                    // The week as hills, the tallest for the game played most.
                    drawRect(Brush.verticalGradient(listOf(lerp(mint, deep, 0.7f), deep)))
                    val up = seg(t.value, 0.2f, 0.7f)
                    listOf(Triple(0.2f, 0.5f, peach), Triple(0.47f, 0.92f, mint), Triple(0.7f, 0.62f, lav), Triple(0.9f, 0.4f, butter)).forEach { (x, tall, c) ->
                        val p = Path()
                        val top = size.height * (1f - tall * up)
                        p.moveTo(size.width * (x - 0.2f), size.height); p.lineTo(size.width * x, top); p.lineTo(size.width * (x + 0.2f), size.height); p.close()
                        drawPath(p, c.copy(alpha = 0.9f))
                    }
                }
            }
            Place(Glyph.UpNext, Tx.s(R.string.playnext_title), sky, Modifier.weight(1f).fillMaxHeight().arrive(3)) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    SampleCover(5, Modifier.fillMaxHeight().aspectRatio(0.8f).clip(RoundedCornerShape(7.dp)))
                    Spacer(Modifier.width(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Pill(Tx.s(R.string.playnext_kind_carry), sky)
                        // Its reason, as two lines.
                        Box(Modifier.fillMaxWidth(0.95f).height(5.dp).clip(RoundedCornerShape(50)).background(text.copy(alpha = 0.7f)))
                        Box(Modifier.fillMaxWidth(0.6f).height(5.dp).clip(RoundedCornerShape(50)).background(text.copy(alpha = 0.4f)))
                    }
                }
            }
        }
    }
}

// --- 6. Quiet in sleep, and the new songs -----------------------------------------------------------------------

/** A handheld falling asleep: its music's bars sink flat and a moon comes up. Beside it, the three new songs. */
@Composable
internal fun QuietVisual() {
    val t = rememberLoop(9000, still = 0.7f)
    val asleep by remember { derivedStateOf { t.value in 0.5f..0.94f } }
    val lav = Palette.Lavender; val mint = Palette.Mint; val deep = Palette.NightDeep; val butter = Palette.Butter
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f).fillMaxHeight().arrive(0).panel(16.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val sleep = seg(t.value, 0.5f, 0.62f) * (1f - seg(t.value, 0.94f, 1f))
                drawRect(Brush.verticalGradient(listOf(lerp(lav, deep, 0.45f + 0.45f * sleep), deep)))
                // The music: bars that move while awake, and lie flat in sleep.
                val n = 7
                val bw = size.width / (n * 2 + 1)
                for (k in 0 until n) {
                    val beat = 0.35f + 0.65f * (0.5f + 0.5f * sin(t.value * 2f * PI.toFloat() * 6f + k * 1.3f))
                    val tall = size.height * 0.42f * (beat * (1f - sleep) + 0.04f * sleep)
                    drawRoundRect(lerp(mint, lav, k / (n - 1f)).copy(alpha = 1f - 0.55f * sleep), Offset(bw * (1 + k * 2), size.height * 0.78f - tall), Size(bw, tall), androidx.compose.ui.geometry.CornerRadius(bw / 2))
                }
                // The moon, up while it sleeps.
                val moon = Offset(size.width * 0.72f, size.height * (0.5f - 0.26f * sleep))
                drawCircle(butter.copy(alpha = sleep), size.height * 0.1f, moon)
                drawCircle(lerp(lav, deep, 0.9f).copy(alpha = sleep), size.height * 0.085f, Offset(moon.x + size.height * 0.045f, moon.y - size.height * 0.02f))
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).arrive(1)) {
                Turning(asleep, Modifier.height(22.dp)) { a -> GlyphChip(if (a) Glyph.Moon else Glyph.Music, if (a) butter else mint, size = 22.dp, round = true) }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // The songs' own names: they are the same in every language.
            listOf("Cloud" to Palette.Sky, "Lamp" to butter, "Shore" to mint).forEachIndexed { i, (name, c) -> // tx-ok: song names
                Row(Modifier.fillMaxWidth().weight(1f).arrive(2 + i).panel(14.dp, shadow = 5f).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlyphChip(Glyph.Music, c, size = 28.dp, round = true)
                    Spacer(Modifier.width(9.dp))
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Palette.Text, maxLines = 1)
                    // A slow wave, each song its own.
                    Canvas(Modifier.size(46.dp, 22.dp)) {
                        val p = Path()
                        for (x in 0..23) {
                            val u = x / 23f
                            val y = size.height / 2 + size.height * 0.32f * sin(u * 2f * PI.toFloat() * (1.2f + 0.4f * i) + t.value * 2f * PI.toFloat() * 2f)
                            if (x == 0) p.moveTo(0f, y) else p.lineTo(size.width * u, y)
                        }
                        drawPath(p, c, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                    }
                }
            }
        }
    }
}
