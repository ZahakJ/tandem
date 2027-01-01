package io.github.zahakj.tandem.ui.whatsnew

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.Moves
import io.github.zahakj.tandem.data.PlayKind
import io.github.zahakj.tandem.data.PlaySpan
import io.github.zahakj.tandem.ui.FitText
import io.github.zahakj.tandem.ui.Glyph
import io.github.zahakj.tandem.ui.GlyphChip
import io.github.zahakj.tandem.ui.GlyphIcon
import io.github.zahakj.tandem.ui.Hill
import io.github.zahakj.tandem.ui.HillsView
import io.github.zahakj.tandem.ui.InGameStudio
import io.github.zahakj.tandem.ui.KindTag
import io.github.zahakj.tandem.ui.Land
import io.github.zahakj.tandem.ui.LocalSaverSample
import io.github.zahakj.tandem.ui.MoveHost
import io.github.zahakj.tandem.ui.Palette
import io.github.zahakj.tandem.ui.Saver
import io.github.zahakj.tandem.ui.SaverGame
import io.github.zahakj.tandem.ui.SaverRun
import io.github.zahakj.tandem.ui.SaverStage
import io.github.zahakj.tandem.ui.SetupDrawing
import io.github.zahakj.tandem.ui.SpanRing
import io.github.zahakj.tandem.ui.StandIn
import io.github.zahakj.tandem.ui.StatsSky
import io.github.zahakj.tandem.ui.isRtl
import io.github.zahakj.tandem.ui.setup.CoversPicture
import io.github.zahakj.tandem.ui.setup.FolderPicture
import io.github.zahakj.tandem.ui.setup.HomePicture
import io.github.zahakj.tandem.ui.setup.LightPainter
import io.github.zahakj.tandem.ui.setup.LightPlace
import io.github.zahakj.tandem.ui.setup.OpeningName
import io.github.zahakj.tandem.ui.setup.Spark
import io.github.zahakj.tandem.ui.setup.SparkPlace
import io.github.zahakj.tandem.ui.setup.spark
import io.github.zahakj.tandem.ui.showcaseStill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

/*
 * The 0.17 deck's pictures. As far as it goes they are the real thing at a small size: the opening's own light, the
 * setup's own drawings, real pages of the bottom screen, the screensavers' own scenes, all with a made-up game
 * (StandIn.kt) or made-up covers, nothing of the player's. Laid out at the design size from the start side, arriving
 * part by part, then on a loop; Reduce motion holds each on its most telling moment, and nothing runs once the slide
 * has left, as each clock belongs to its picture.
 */

private fun Modifier.panel(corner: Dp = 16.dp, shadow: Float = 8f): Modifier =
    graphicsLayer { shape = RoundedCornerShape(corner); clip = true; shadowElevation = shadow * density }.background(Palette.Card)

/** A word in a pill, in [color]'s wash, or filled with it when [lit]. */
@Composable
private fun Word(text: String, color: Color, lit: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.clip(CircleShape).background(if (lit) color else color.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 3.dp), contentAlignment = Alignment.Center) {
        FitText(text, MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold), color = if (lit) Palette.OnAccent else Palette.Text, minScale = 0.6f)
    }
}

@Composable
private fun Done(color: Color, size: Dp, modifier: Modifier = Modifier) = Canvas(modifier.size(size).clip(CircleShape).background(color)) {
    val w = this.size.width
    drawPath(Path().apply { moveTo(w * 0.28f, w * 0.52f); lineTo(w * 0.44f, w * 0.68f); lineTo(w * 0.73f, w * 0.34f) }, Palette.OnAccent, style = Stroke(w * 0.13f, cap = StrokeCap.Round))
}

/** Which of [n] equal turns of the loop it is. */
@Composable
private fun turnOf(t: State<Float>, n: Int): Int {
    val at by remember(t, n) { derivedStateOf { (t.value * n).toInt().coerceIn(0, n - 1) } }
    return at
}

/** How far through its turn it is, 0 to 1. */
private fun within(t: Float, n: Int): Float = t * n - (t * n).toInt().coerceAtMost(n - 1)

/** Slowly off, slowly there. */
private fun smooth(t: Float, a: Float, b: Float): Float = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

// --- 1. A new setup ---------------------------------------------------------------------------------------------

private const val SETUP_MS = 13_000
/** Where the light's course has ended and its questions begin; and where the last of them leaves again. */
private const val ASKS = 0.31f
private const val OVER = 0.96f

/** The opening as it is, small: the point of light, the horizon, the name; then what the setup asks, over that night. */
@Composable
internal fun NewSetupVisual() {
    val t = rememberLoop(SETUP_MS, still = 0.24f)
    val light = remember { derivedStateOf { (t.value * SETUP_MS).coerceAtMost(Spark.END) } }
    val part by remember { derivedStateOf { val v = t.value; if (v < ASKS || v > OVER) 0 else 1 + ((v - ASKS) / (OVER - ASKS) * 3).toInt().coerceAtMost(2) } }
    BoxWithConstraints(Modifier.fillMaxSize().arrive(0).clip(RoundedCornerShape(18.dp)).background(Color.Black)) {
        val density = LocalDensity.current
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val place = remember(h) { LightPlace(h * 0.62f, 0.7f, 1.25f) }
        val point = remember(h) { SparkPlace.one(h, place.hinge) }
        val painter = remember { LightPainter.make() }
        val still = showcaseStill()
        LaunchedEffect(w, h) { if (!still) painter.prepare(w.toInt(), h.toInt(), place) }
        // Once the light has settled its time stands, and this isn't drawn again.
        Canvas(Modifier.fillMaxSize()) {
            with(painter) { light(light.value, place) }
            spark(light.value, point)
        }
        Turning(part, Modifier.fillMaxSize()) { p ->
            if (p == 0) Box(Modifier.fillMaxSize()) {
                val u = h / 1080f
                OpeningName(u, with(density) { place.hinge.toDp() }, 240f * u, clock = { if (t.value > OVER) 0f else light.value }) { 0f }
            } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                // From the very top, so the folder's light goes on past the edge.
                val u = w / 790f
                Box(with(density) { Modifier.requiredSize((1240 * u).toDp(), (340 * u).toDp()) }) {
                    when (p) { 1 -> FolderPicture(u, open = true, reading = false, found = emptyList()); 2 -> CoversPicture(u); else -> HomePicture(u) }
                }
                Spacer(Modifier.height(8.dp))
                FitText(
                    Tx.s(when (p) { 1 -> R.string.start_folder_none; 2 -> R.string.start_covers; else -> R.string.start_home }),
                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), Modifier.padding(horizontal = 16.dp), color = Color(0xFFF6F3FF), minScale = 0.6f,
                )
            }
        }
        // Dark again before it begins again.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = smooth(t.value, OVER, 0.995f) }.background(Color.Black))
    }
}

// --- 2. Bottom screens of your own ------------------------------------------------------------------------------

/** A handheld with two screens: a game above, and below it page after page, each coming in by a move of its own. */
@Composable
internal fun LowerScreensVisual() {
    val setups = remember { listOf(BuiltIn.night, BuiltIn.tuner, BuiltIn.trophies, BuiltIn.cosy) }
    val moves = remember { listOf(Moves.BLOOM, Moves.SHUTTER, Moves.GLIDE, Moves.DEAL).map { Moves.builtIn[it] } }
    val at = turnOf(rememberLoop(13_000, still = 0.1f), setups.size)
    val still = showcaseStill()
    val ctx = LocalContext.current
    val hero by produceState<String?>(null) { value = withContext(Dispatchers.IO) { StandIn.info(ctx).hero } }
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(222.dp).fillMaxHeight().arrive(0)) {
            // The foot of the top screen, with the game on it.
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 11.dp, bottomEnd = 11.dp)).background(Bezel).padding(start = 5.dp, end = 5.dp, bottom = 5.dp)) {
                hero?.let { AsyncImage(it, null, Modifier.fillMaxSize().clip(RoundedCornerShape(bottomStart = 7.dp, bottomEnd = 7.dp)), contentScale = ContentScale.Crop) }
            }
            Box(Modifier.align(Alignment.CenterHorizontally).width(150.dp).height(5.dp).background(lerp(Bezel, Color.White, 0.12f)))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Bezel).padding(5.dp)) {
                MoveHost(at, Modifier.fillMaxWidth().aspectRatio(1240f / 1080f).clip(RoundedCornerShape(10.dp)), keep = if (still) emptyList() else listOf((at + 1) % setups.size), spec = { _, to -> if (still) null else moves[to] }, covers = { true }) { i ->
                    SetupDrawing(setups[i], Modifier.fillMaxSize(), stranger = true)
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            val tints = listOf(Palette.Peach, Palette.Mint, Palette.Butter, Palette.Lavender)
            setups.forEachIndexed { i, s -> Word(InGameStudio.name(s), tints[i], i == at, Modifier.fillMaxWidth().arrive(1 + i)) }
        }
    }
}

private val Bezel = Color(0xFF15131D)

// --- 3. Emulators from their makers -----------------------------------------------------------------------------

/** Three makers' own pages; from each its file comes down to the system it is for, Android asks, and it is there. */
@Composable
internal fun MakersVisual() {
    val t = rememberLoop(9_000, still = 0.56f)
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(Palette.Sky, Palette.Peach, Palette.Mint).forEachIndexed { i, tint ->
            val from = 0.08f + i * 0.17f
            val state by remember { derivedStateOf { val v = t.value; if (v < from + 0.17f) 0 else if (v < from + 0.32f) 1 else 2 } }
            Column(Modifier.weight(1f).fillMaxHeight().arrive(i * 2), horizontalAlignment = Alignment.CenterHorizontally) {
                MakerPage(i, tint)
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawLine(tint.copy(alpha = 0.45f), Offset(center.x, 6.dp.toPx()), Offset(center.x, size.height - 6.dp.toPx()), 2.5.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 7.dp.toPx())))
                    }
                    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        val far = constraints.maxHeight.toFloat()
                        Box(
                            Modifier.size(28.dp).graphicsLayer {
                                val p = smooth(t.value, from, from + 0.17f)
                                translationY = -18.dp.toPx() + (far + 4.dp.toPx()) * p
                                alpha = smooth(p, 0f, 0.16f) * (1f - smooth(p, 0.86f, 1f))
                                val s = 1f - 0.25f * smooth(p, 0.7f, 1f)
                                scaleX = s; scaleY = s
                            }.clip(RoundedCornerShape(8.dp)).background(tint).padding(5.dp),
                        ) { GlyphIcon(Glyph.Download, Palette.OnAccent) }
                    }
                }
                Box(Modifier.size(66.dp).arrive(i * 2 + 1), contentAlignment = Alignment.Center) {
                    SampleTile(listOf(5, 3, 1)[i], 66.dp, corner = 16.dp)
                    // Dim until there is something to play it.
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f * (1f - smooth(t.value, from + 0.32f, from + 0.36f)) }.clip(RoundedCornerShape(16.dp)).background(Palette.NightDeep))
                    Done(
                        Palette.Mint, 24.dp,
                        Modifier.align(Alignment.BottomEnd).offset(7.dp, 5.dp).graphicsLayer {
                            val p = seg(t.value, from + 0.32f, from + 0.37f)
                            alpha = p
                            val s = 0.4f + 0.6f * p + 0.22f * sin(p * PI.toFloat())
                            scaleX = s; scaleY = s
                        },
                    )
                }
                Spacer(Modifier.height(9.dp))
                // One label that stays where it is: its color and its words turn over inside it, its round ends never leave.
                val fill by animateColorAsState(when (state) { 0 -> tint.copy(alpha = 0.16f); 1 -> tint; else -> Palette.Mint }, tween(240), label = "label")
                Box(Modifier.fillMaxWidth().height(24.dp).clip(CircleShape).background(fill).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
                    Crossfade(state, animationSpec = tween(240), label = "words") { s ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            FitText(
                                Tx.s(when (s) { 0 -> R.string.getemu_st_waiting; 1 -> R.string.getemu_st_asking; else -> R.string.getemu_st_done }),
                                MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold), color = if (s > 0) Palette.OnAccent else Palette.Text, minScale = 0.6f,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A maker's page on the web: an address, a mark of its own, a few lines. Nobody's real one. */
@Composable
private fun MakerPage(i: Int, tint: Color) {
    Column(Modifier.fillMaxWidth().height(76.dp).panel(12.dp, shadow = 5f)) {
        Row(Modifier.fillMaxWidth().height(20.dp).background(Palette.CardHigh).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(11.dp)) { GlyphIcon(Glyph.Globe, tint) }
            Spacer(Modifier.width(5.dp))
            Box(Modifier.fillMaxWidth(listOf(0.8f, 0.6f, 0.72f)[i]).height(6.dp).clip(CircleShape).background(Palette.Text.copy(alpha = 0.3f)))
        }
        Row(Modifier.fillMaxSize().padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(34.dp)) {
                val r = size.minDimension / 2
                val fill = Brush.linearGradient(listOf(lerp(tint, Color.White, 0.3f), lerp(tint, Color.Black, 0.18f)))
                when (i) {
                    0 -> { drawCircle(fill, r); drawCircle(Palette.Card, r * 0.42f, Offset(center.x + r * 0.2f, center.y - r * 0.2f)) }
                    1 -> { drawRoundRect(fill, cornerRadius = CornerRadius(r * 0.55f)); drawPath(Path().apply { moveTo(r * 0.72f, r * 0.5f); lineTo(r * 1.5f, r); lineTo(r * 0.72f, r * 1.5f); close() }, Palette.Card) }
                    else -> { drawPath(Path().apply { moveTo(r, 0f); lineTo(2 * r, r); lineTo(r, 2 * r); lineTo(0f, r); close() }, fill); drawCircle(Palette.Card, r * 0.3f) }
                }
            }
            Spacer(Modifier.width(9.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in 0..2) Box(Modifier.fillMaxWidth(listOf(0.95f, 0.75f, 0.5f)[(k + i) % 3]).height(5.dp).clip(CircleShape).background(Palette.Text.copy(alpha = if (k == 0) 0.8f else 0.32f)))
            }
        }
    }
}

// --- 4. The four tools ------------------------------------------------------------------------------------------

/** Achievements' lines, a month of the Journal, Stats' hills and Play next's windows, one large at a time. */
@Composable
internal fun ToolsVisual() {
    val t = rememberLoop(16_000, still = 0.17f)
    val at = turnOf(t, 4)
    val tools = listOf(
        Triple(Glyph.Trophy, R.string.apps_achievements_title, Palette.Butter), Triple(Glyph.Journal, R.string.apps_journal_title, Palette.Peach),
        Triple(Glyph.Chart, R.string.apps_stats_title, Palette.Mint), Triple(Glyph.UpNext, R.string.playnext_title, Palette.Sky),
    )
    Column(Modifier.fillMaxSize()) {
        Turning(at, Modifier.fillMaxWidth().weight(1f).arrive(0).panel(18.dp)) { k ->
            // Each keeps its own last moment while it slides out.
            val q = remember(k) { derivedStateOf { val v = t.value * 4 - k; if (v < -0.5f) 1f else v.coerceIn(0f, 1f) } }
            when (k) { 0 -> Shelves(q); 1 -> Month(q); 2 -> Hills(q); else -> Windows(q) }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            tools.forEachIndexed { i, (glyph, name, color) ->
                Row(
                    Modifier.weight(1f).height(30.dp).arrive(1 + i).clip(CircleShape).background(if (i == at) color.copy(alpha = 0.3f) else Palette.Card).padding(start = 4.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlyphChip(glyph, color, size = 22.dp, round = true)
                    Spacer(Modifier.width(5.dp))
                    FitText(Tx.s(name), MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold), color = if (i == at) Palette.Text else Palette.Muted, minScale = 0.55f)
                }
            }
        }
    }
}

@Composable
private fun Shelves(q: State<Float>) {
    val gold = Palette.Butter
    val deep = Palette.NightDeep
    val far = listOf(0.82f, 0.55f, 0.34f)
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(deep, gold, 0.22f), deep))).padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // A few games and how far each is, the lines filling one after the other.
        for ((i, part) in far.withIndex()) Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GlyphChip(Glyph.Trophy, if (i == 0) gold else Palette.Muted, size = 40.dp, round = true)
            Canvas(Modifier.weight(1f).height(8.dp)) {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(Palette.Text.copy(alpha = 0.14f), cornerRadius = r)
                val w = size.width * part * smooth(q.value, 0.05f + i * 0.05f, 0.24f + i * 0.05f)
                if (w > size.height) drawRoundRect(gold, size = Size(w, size.height), cornerRadius = r)
            }
        }
    }
}

/** The days something was played on, of a month of five weeks. */
private val Played = listOf(1, 2, 5, 6, 8, 11, 12, 13, 15, 18, 19, 20, 22, 25, 26, 27, 30)

@Composable
private fun Month(q: State<Float>) {
    Column(Modifier.fillMaxSize().padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (row in 0..4) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (col in 0..6) {
                val day = row * 7 + col
                val n = Played.indexOf(day)
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(Palette.CardHigh)) {
                    if (day < 31) DayNumber(day + 1, Palette.Muted, Color.Transparent)
                    if (n >= 0) Box(Modifier.fillMaxSize().graphicsLayer {
                        val p = seg(q.value, 0.04f + n * 0.022f, 0.12f + n * 0.022f)
                        alpha = p
                        val s = 0.7f + 0.3f * p
                        scaleX = s; scaleY = s
                    }.clip(RoundedCornerShape(7.dp))) {
                        SampleCover(n * 3 + row, Modifier.fillMaxSize())
                        DayNumber(day + 1, Color.White, Color.Black.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayNumber(n: Int, ink: Color, plate: Color) = Text(
    "$n", Modifier.padding(3.dp).clip(RoundedCornerShape(4.dp)).background(plate).padding(horizontal = 3.dp), style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1, // tx-ok: a day's number
)

@Composable
private fun Hills(q: State<Float>) {
    val colors = listOf(Palette.Mint, Palette.Peach, Palette.Lavender, Palette.Butter)
    val names = listOf(StandIn.TITLE, "Moss & Moon", "Tiny Harbor", "Star Post") // tx-ok: made-up games
    val hours = listOf(14, 9, 6, 4)
    val hills = remember(colors) { names.mapIndexed { i, n -> Hill("wn$i", n, hours[i] * 3600L, "", "", color = colors[i], short = "") } }
    val inks = remember(colors) { hills.mapIndexed { i, h -> h.key to colors[i] }.toMap() }
    val lit by remember { derivedStateOf { (q.value * 4).toInt().coerceAtMost(3) } }
    StatsSky(colors[lit], Modifier.fillMaxSize(), side = false, bare = { _, y -> y > 0.4f })
    HillsView(hills, inks, emptyMap(), hills[lit].key, small = true, Land(0.dp, 0.dp, 0.dp, 20.dp, colors[lit]), Modifier.fillMaxSize().padding(top = 8.dp), still = true)
}

@Composable
private fun Windows(q: State<Float>) {
    val spans = listOf(PlaySpan.Short, PlaySpan.Hours, PlaySpan.Evening)
    val kinds = listOf(PlayKind.Near, PlayKind.Carry, PlayKind.Fresh)
    val open by remember { derivedStateOf { (q.value * 3).toInt().coerceAtMost(2) } }
    val parts = List(3) { i -> androidx.compose.animation.core.animateFloatAsState(if (open == i) 1f else 0f, tween(if (showcaseStill()) 0 else 420), label = "wn-window") }
    Layout(
        {
            spans.forEachIndexed { i, s ->
                Column(Modifier.clip(RoundedCornerShape(13.dp)).background(if (i == open) Palette.CardHigh else lerp(Palette.Card, Palette.CardHigh, 0.45f)).padding(9.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(Modifier.height(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SpanRing(s, if (i == open) Palette.Mint else Palette.Muted, 14.dp)
                        FitText(io.github.zahakj.tandem.ui.PlayText.span(s), MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold), color = if (i == open) Palette.Text else Palette.Muted, minScale = 0.55f)
                    }
                    SampleCover(i * 2 + 1, Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp)))
                    Box(Modifier.fillMaxWidth(0.85f).height(6.dp).clip(CircleShape).background(Palette.Text.copy(alpha = 0.75f)))
                    Box(Modifier.height(17.dp)) { KindTag(kinds[i]) }
                }
            }
        },
        Modifier.fillMaxSize().padding(10.dp),
    ) { all, c ->
        // Only the windows' edges move, as in Play next itself.
        val gap = 8.dp.roundToPx()
        val shares = parts.map { 1f + 0.7f * it.value }
        val each = (c.maxWidth - gap * 2) / shares.sum()
        var x = 0f
        val placed = all.mapIndexed { i, m ->
            val from = x.toInt()
            x += shares[i] * each
            (from + gap * i) to m.measure(Constraints.fixed((x.toInt() - from).coerceAtLeast(0), c.maxHeight))
        }
        layout(c.maxWidth, c.maxHeight) { for ((at, p) in placed) p.placeRelative(at, 0) }
    }
}

// --- 5. Screensavers --------------------------------------------------------------------------------------------

/** Nine covers and a picture of made-up games, drawn once and kept with Tandem's other temporary files. */
internal fun sampleGames(ctx: Context): List<SaverGame> {
    val dir = File(ctx.cacheDir, "whats-new").apply { mkdirs() }
    fun drawn(name: String, w: Int, h: Int, i: Int): File {
        val f = File(dir, "$name-1.webp")
        if (f.isFile) return f
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val (sky, low, hill) = Scenes[i % Scenes.size]
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h * 0.8f, sky.toArgb(), low.toArgb(), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        val u = minOf(w, h).toFloat()
        p.color = 0xFFFFF1C9.toInt()
        c.drawCircle(w * (0.28f + 0.11f * (i * 5 % 5)), h * 0.27f, u * 0.13f, p)
        for (k in 0..2) {
            p.color = lerp(lerp(hill, low, 0.45f - k * 0.2f), Color.Black, k * 0.16f).toArgb()
            c.drawPath(android.graphics.Path().apply {
                moveTo(0f, h.toFloat())
                for (x in 0..40) lineTo(w * x / 40f, h * (0.6f + k * 0.13f - 0.09f * sin(x / 40f * (4f + (i + k) % 3 * 1.7f) * (w / u) + i * 1.9f + k * 2.3f)))
                lineTo(w.toFloat(), h.toFloat()); close()
            }, p)
        }
        val part = File(dir, "$name.part")
        part.outputStream().use { @Suppress("DEPRECATION") bmp.compress(Bitmap.CompressFormat.WEBP, 92, it) }
        part.renameTo(f)
        bmp.recycle()
        return f
    }
    return runCatching { List(9) { i -> SaverGame(if (i == 0) StandIn.TITLE else "", "", drawn("cover$i", 300, 400, i), if (i == 0) drawn("art", 960, 540, 3) else null, null, Scenes[i % Scenes.size].third) } }.getOrDefault(emptyList())
}

private val Scenes = listOf(
    Triple(Color(0xFF2B1B4E), Color(0xFFFFB98A), Color(0xFF8A4A72)), Triple(Color(0xFF1B5E86), Color(0xFF9FE3DA), Color(0xFF1F6C78)),
    Triple(Color(0xFF7A3B6E), Color(0xFFFFC9C0), Color(0xFFC2567A)), Triple(Color(0xFF25306E), Color(0xFFF2A0B5), Color(0xFF5A4A9C)),
    Triple(Color(0xFF1D5A45), Color(0xFFD6EFA6), Color(0xFF3E8A5B)), Triple(Color(0xFFB5542F), Color(0xFFFFE0A0), Color(0xFFD9803C)),
    Triple(Color(0xFF3A4FA3), Color(0xFFBBD7FF), Color(0xFF5B78D1)), Triple(Color(0xFF4A2C7A), Color(0xFFE0B8FF), Color(0xFF7E55B8)),
    Triple(Color(0xFF6B2338), Color(0xFFFF9F7C), Color(0xFFA83E48)),
)

/** The five screensavers themselves, one after another on a small screen, each named. */
@Composable
internal fun SaversVisual() {
    val savers = remember { listOf(Saver.Lake to R.string.home_saver_lake, Saver.Wall to R.string.home_saver_wall, Saver.Art to R.string.home_saver_art, Saver.Covers to R.string.home_saver_covers, Saver.Clock to R.string.home_saver_clock) }
    val at = turnOf(rememberLoop(20_000, still = 0.1f), savers.size)
    val still = showcaseStill()
    val ctx = LocalContext.current
    val games by produceState<List<SaverGame>?>(null) { value = withContext(Dispatchers.IO) { sampleGames(ctx) } }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).aspectRatio(16f / 9f).arrive(0).clip(RoundedCornerShape(16.dp)).background(Bezel).padding(5.dp).clip(RoundedCornerShape(11.dp)).background(Color.Black)) {
            games?.let { g ->
                Crossfade(at, animationSpec = tween(if (still) 0 else 900), label = "wn-saver") { i ->
                    val run = remember(i, g) { SaverRun(if (g.isEmpty()) Saver.Lake else savers[i].first, g, head = 14_000L) }
                    CompositionLocalProvider(LocalSaverSample provides true) { SaverStage(run, bottom = false, alone = true, fps = if (still) 0 else 30) }
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Row(Modifier.fillMaxWidth().arrive(2), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            savers.forEachIndexed { i, (_, name) ->
                if (i == at) Word(Tx.s(name), Palette.Lavender, true) else Box(Modifier.size(8.dp).clip(CircleShape).background(Palette.Muted.copy(alpha = 0.5f)))
            }
        }
    }
}

// --- 6. Sharing a setup -----------------------------------------------------------------------------------------

/** A page goes into a file, over to another handheld; what is inside is told first, and then it opens there. */
@Composable
internal fun SendVisual() {
    val t = rememberLoop(9_000, still = 0.9f)
    val rtl = isRtl
    val gone = 0.97f
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SmallHandheld(Modifier.arrive(0).graphicsLayer { val s = 1f - 0.05f * sin(PI.toFloat() * smooth(t.value, 0.1f, 0.24f)); scaleX = s; scaleY = s }) { SetupDrawing(BuiltIn.night, Modifier.fillMaxSize(), stranger = true) }
                SmallHandheld(Modifier.arrive(1)) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            val p = seg(t.value, 0.72f, 0.8f)
                            alpha = p * (1f - smooth(t.value, gone, 1f))
                            val s = 0.55f + 0.45f * p
                            scaleX = s; scaleY = s
                            transformOrigin = TransformOrigin.Center
                        },
                    ) { SetupDrawing(BuiltIn.night, Modifier.fillMaxSize(), stranger = true) }
                }
            }
            FileCard(
                Modifier.align(Alignment.Center).graphicsLayer {
                    val way = smooth(t.value, 0.2f, 0.42f)
                    val far = 100.dp.toPx() * (if (rtl) -1f else 1f)
                    translationX = far * (2 * way - 1f)
                    translationY = -34.dp.toPx() * sin(PI.toFloat() * way)
                    rotationZ = 8f * sin(2 * PI.toFloat() * way) * (if (rtl) -1f else 1f)
                    val s = 0.5f + 0.5f * seg(t.value, 0.14f, 0.21f)
                    scaleX = s; scaleY = s
                    alpha = smooth(t.value, 0.13f, 0.18f) * (1f - smooth(t.value, 0.7f, 0.75f))
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().height(38.dp).arrive(2).panel(19.dp, shadow = 5f).padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GlyphChip(Glyph.Eye, Palette.Lavender, size = 22.dp, round = true)
            FitText(Tx.s(R.string.bottom_get_inside), MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold), Modifier.weight(1.2f), color = Palette.Text, minScale = 0.55f)
            listOf(R.string.bottom_share_kind_setup, R.string.bottom_share_kind_look, R.string.bottom_share_kind_move).forEachIndexed { i, name ->
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Done(Palette.Mint, 16.dp, Modifier.graphicsLayer {
                        val p = seg(t.value, 0.46f + 0.07f * i, 0.51f + 0.07f * i)
                        alpha = 0.25f + 0.75f * p * (1f - smooth(t.value, gone, 1f))
                        val s = 0.75f + 0.25f * p
                        scaleX = s; scaleY = s
                    })
                    Spacer(Modifier.width(5.dp))
                    FitText(Tx.s(name), MaterialTheme.typography.labelMedium, color = Palette.Text, minScale = 0.55f)
                }
            }
        }
    }
}

@Composable
private fun SmallHandheld(modifier: Modifier, screen: @Composable () -> Unit) {
    Column(modifier.width(158.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp, bottomStart = 9.dp, bottomEnd = 9.dp)).background(Bezel).padding(start = 4.dp, end = 4.dp, bottom = 4.dp)) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp)).background(Brush.verticalGradient(listOf(Palette.Card, Palette.CardHigh))))
        }
        Box(Modifier.width(104.dp).height(4.dp).background(lerp(Bezel, Color.White, 0.12f)))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Bezel).padding(4.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1240f / 1080f).clip(RoundedCornerShape(9.dp)).background(Palette.NightDeep)) { screen() }
        }
    }
}

@Composable
private fun FileCard(modifier: Modifier) {
    Box(modifier.size(66.dp, 80.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = 9.dp.toPx(); val fold = 20.dp.toPx(); val w = size.width; val h = size.height
            val sheet = Path().apply {
                moveTo(r, 0f); lineTo(w - fold, 0f); lineTo(w, fold); lineTo(w, h - r); quadraticTo(w, h, w - r, h); lineTo(r, h); quadraticTo(0f, h, 0f, h - r); lineTo(0f, r); quadraticTo(0f, 0f, r, 0f); close()
            }
            drawPath(sheet, Brush.verticalGradient(listOf(Color(0xFFFDF9FF), Color(0xFFDCD3F4))))
            drawPath(Path().apply { moveTo(w - fold, 0f); lineTo(w - fold, fold); lineTo(w, fold); close() }, Color(0xFFB7A8E0))
        }
        Column(Modifier.fillMaxSize().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(28.dp)) { GlyphIcon(Glyph.BottomScreen, Color(0xFF5B4A9C)) }
            FitText(".tandem", MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black, textDirection = TextDirection.Ltr), color = Color(0xFF3C2F6E), minScale = 0.6f) // tx-ok: a file's ending
        }
    }
}

// --- 7. Art where you want it -----------------------------------------------------------------------------------

/** A game's pictures dropping into the place that is chosen: the SD card, the games' own folder, or any other. */
@Composable
internal fun ArtPlacesVisual() {
    val t = rememberLoop(10_500, still = 0.16f)
    val at = turnOf(t, 3)
    val rtl = isRtl
    val tints = listOf(Palette.Lavender, Palette.Peach, Palette.Sky)
    val names = listOf(R.string.widgets_volume_sd, R.string.artplace_games, R.string.artplace_pick)
    Box(Modifier.fillMaxSize()) {
        // Behind the pictures: the places' backs.
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 32.dp)) {
            for (i in 0..2) Box(Modifier.weight(1f).height(84.dp).arrive(1 + i), contentAlignment = Alignment.Center) { Place(i, tints[i], front = false, lifted = i == at) }
        }
        for (k in 0..2) Box(
            Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(56.dp, 74.dp).arrive(k).graphicsLayer {
                val q = within(t.value, 3)
                val turn = (t.value * 3).toInt().coerceAtMost(2)
                val p = smooth(q, 0.3f + k * 0.09f, 0.52f + k * 0.09f)
                // The next ones come in where the last ones lay.
                val back = smooth(q, 0.74f, 0.88f)
                val fan = (k - 1) * 62.dp.toPx()
                val to = (turn - 1) * (if (rtl) -1 else 1) * 120.dp.toPx()
                val inside = p >= 1f && back > 0f
                if (inside) { translationX = fan; rotationZ = (k - 1) * 7f; alpha = back; val s = 0.85f + 0.15f * back; scaleX = s; scaleY = s; return@graphicsLayer }
                translationX = fan + (to - fan) * p
                translationY = 100.dp.toPx() * p * p - 12.dp.toPx() * sin(PI.toFloat() * p)
                rotationZ = (k - 1) * 7f * (1f - p)
                val s = 1f - 0.5f * p
                scaleX = s; scaleY = s
                alpha = 1f - smooth(p, 0.9f, 1f)
            }.clip(RoundedCornerShape(9.dp)),
        ) { SampleCover(k * 2 + 1, Modifier.fillMaxSize()) }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            for (i in 0..2) Column(Modifier.weight(1f).arrive(1 + i).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(84.dp).fillMaxWidth(), contentAlignment = Alignment.Center) { Place(i, tints[i], front = true, lifted = i == at) }
                Spacer(Modifier.height(8.dp))
                Word(Tx.s(names[i]), tints[i], i == at, Modifier.height(24.dp))
            }
        }
    }
}

/** An SD card (0), the folder the games are in (1) or another folder (2): its [front], or what the pictures drop in front of. */
@Composable
private fun Place(i: Int, tint: Color, front: Boolean, lifted: Boolean) {
    val up by androidx.compose.animation.core.animateFloatAsState(if (lifted) 1f else 0f, tween(if (showcaseStill()) 0 else 320), label = "wn-place")
    Box(Modifier.size(92.dp, 76.dp).graphicsLayer { val s = 0.9f + 0.1f * up; scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0.5f, 1f) }, contentAlignment = Alignment.Center) {
        // The others stand back in the ground's own colour: see-through, their backs would show in their fronts.
        val ground = Palette.NightDeep
        Canvas(Modifier.fillMaxSize()) { val c = lerp(ground, tint, 0.5f + 0.5f * up); if (i == 0) card(c, front) else folder(c, front) }
        if (front) Box(Modifier.padding(top = if (i == 0) 26.dp else 22.dp).size(28.dp)) { GlyphIcon(when (i) { 0 -> Glyph.Image; 1 -> Glyph.Gamepad; else -> Glyph.Image }, Palette.OnAccent.copy(alpha = 0.8f)) }
    }
}

private fun DrawScope.folder(tint: Color, front: Boolean) {
    val w = size.width; val h = size.height; val r = CornerRadius(9.dp.toPx())
    if (!front) {
        val back = lerp(tint, Color.Black, 0.34f)
        drawRoundRect(back, Offset(0f, 0f), Size(w * 0.46f, h * 0.4f), r)
        drawRoundRect(back, Offset(0f, h * 0.12f), Size(w, h * 0.8f), r)
        return
    }
    drawRoundRect(Brush.verticalGradient(listOf(lerp(tint, Color.White, 0.22f), lerp(tint, Color.Black, 0.1f)), h * 0.3f, h), Offset(0f, h * 0.3f), Size(w, h * 0.7f), r)
}

private fun DrawScope.card(tint: Color, front: Boolean) {
    if (!front) return
    val h = size.height; val w = h * 0.8f; val x = (size.width - w) / 2; val r = 8.dp.toPx(); val cut = w * 0.24f
    val shape = Path().apply {
        moveTo(x + r, 0f); lineTo(x + w - cut, 0f); lineTo(x + w, cut); lineTo(x + w, h - r); quadraticTo(x + w, h, x + w - r, h); lineTo(x + r, h); quadraticTo(x, h, x, h - r); lineTo(x, r); quadraticTo(x, 0f, x + r, 0f); close()
    }
    drawPath(shape, Brush.verticalGradient(listOf(lerp(tint, Color.White, 0.22f), lerp(tint, Color.Black, 0.14f))))
    // Its contacts.
    for (k in 0..3) drawRoundRect(Color(0xFFFFE7A8), Offset(x + w * (0.13f + k * 0.16f), h * 0.09f), Size(w * 0.09f, h * 0.2f), CornerRadius(2.dp.toPx()))
}
