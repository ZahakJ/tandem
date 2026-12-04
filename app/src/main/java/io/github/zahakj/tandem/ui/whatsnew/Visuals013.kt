package io.github.zahakj.tandem.ui.whatsnew

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.SortOrder
import io.github.zahakj.tandem.monitor.PipFace
import io.github.zahakj.tandem.ui.BatteryIcon
import io.github.zahakj.tandem.ui.ButtonHint
import io.github.zahakj.tandem.ui.FitText
import io.github.zahakj.tandem.ui.Glyph
import io.github.zahakj.tandem.ui.GlyphChip
import io.github.zahakj.tandem.ui.GlyphIcon
import io.github.zahakj.tandem.ui.GroupStrip
import io.github.zahakj.tandem.ui.LeftToRight
import io.github.zahakj.tandem.ui.MonitorPip
import io.github.zahakj.tandem.ui.Palette
import io.github.zahakj.tandem.ui.Pip
import io.github.zahakj.tandem.ui.SetHeroPreview
import io.github.zahakj.tandem.ui.StripGroup
import io.github.zahakj.tandem.ui.fadeMask
import io.github.zahakj.tandem.ui.formatPlayTime
import io.github.zahakj.tandem.ui.mirroredInRtl
import io.github.zahakj.tandem.ui.onArt
import kotlin.math.sin

/*
 * The 0.13 deck's pictures, made the way the earlier ones are (Visuals09.kt to Visuals012.kt): pieces of Tandem drawn
 * with sample data at the design size from the start side, arriving part by part and then playing on a loop; Reduce
 * motion holds each on its most telling moment. The home layouts are simplified stand-ins, not the layouts themselves.
 * The games are made up; the words are Tandem's own strings, so every language gets its own.
 */

private const val HOUR = 3600L

/** A rounded card in the theme's card colour, with a soft shadow. */
private fun Modifier.sheet(corner: Dp = 16.dp, shadow: Float = 8f): Modifier =
    graphicsLayer { shape = RoundedCornerShape(corner); clip = true; shadowElevation = shadow * density }.background(Palette.Card)

/** A small tinted pill with a word in it. */
@Composable
private fun Tag(text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(if (filled) color else color.copy(alpha = 0.2f)).padding(horizontal = 7.dp, vertical = 1.dp),
    ) { FitText(text, MaterialTheme.typography.labelSmall, color = if (filled) Palette.OnAccent else color, minScale = 0.6f) }
}

/** Lines of a story, drawn as soft bars: the words would be a made-up game's. */
@Composable
private fun StoryBars(lines: List<Float>, modifier: Modifier = Modifier, color: Color = Palette.Text.copy(alpha = 0.42f), gap: Dp = 5.dp) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        lines.forEach { w -> Box(Modifier.fillMaxWidth(w).height(5.dp).clip(RoundedCornerShape(50)).background(color)) }
    }
}

/** A play stat: the value big, what it is small under it. */
@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier, onArt: Boolean = false) {
    Column(modifier) {
        val big = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
        FitText(value, if (onArt) big.onArt() else big, color = Palette.Text, minScale = 0.6f)
        FitText(label, if (onArt) MaterialTheme.typography.labelSmall.onArt() else MaterialTheme.typography.labelSmall, color = if (onArt) Palette.Text.copy(alpha = 0.85f) else Palette.Muted, minScale = 0.6f)
    }
}

// --- 1. One rule for every cover --------------------------------------------------------------------------------

/**
 * One game in four spots, each a different shape: the grid's square, the carousel's wide frame, Spotlight's tall card,
 * the shelf's case. Each shows the game's own picture cropped to fill it; the grid's is a small cover, so it shows
 * whole over a blur of itself. The highlight walks from spot to spot.
 */
@Composable
internal fun CoversVisual() {
    val t = rememberLoop(6400, still = 0.1f)
    val lit by remember { derivedStateOf { (t.value * 4).toInt().coerceIn(0, 3) } }
    data class Spot(val x: Int, val w: Int, val h: Int, val label: Int)
    val spots = listOf(
        Spot(8, 78, 78, R.string.home_view_grid), Spot(96, 120, 80, R.string.home_view_carousel),
        Spot(226, 70, 104, R.string.home_layout_spotlight), Spot(306, 46, 66, R.string.home_view_shelf),
    )
    val base = 176
    Box(Modifier.fillMaxSize()) {
        Caption(Glyph.Covers, "Lantern Isle", Palette.Peach, Modifier.offset(8.dp, 14.dp).arrive(0)) // tx-ok: a made-up game
        Pip(32.dp, Modifier.offset(316.dp, 10.dp).arrive(0), mood = 1, bounce = false)
        spots.forEachIndexed { i, s ->
            val on = lit == i
            val shape = RoundedCornerShape(if (i == 3) 6.dp else 12.dp)
            Box(
                Modifier.offset(s.x.dp, (base - s.h).dp).size(s.w.dp, s.h.dp).arrive(1 + i)
                    .graphicsLayer {
                        val p = if (on) 1f else 0f
                        scaleX = 1f + 0.06f * p; scaleY = 1f + 0.06f * p
                        translationY = -4.dp.toPx() * p
                        shadowElevation = (4f + 8f * p) * density
                        this.shape = shape
                        clip = true
                    }
                    .then(if (on) Modifier.border(2.dp, Palette.Text, shape) else Modifier),
            ) {
                when (i) {
                    // A small cover in a square: whole, over a blur of itself.
                    0 -> {
                        SampleCover(3, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f }.blur(10.dp))
                        Box(Modifier.fillMaxSize().background(Palette.NightDeep.copy(alpha = 0.3f)))
                        Box(Modifier.align(Alignment.Center).size(48.dp, 66.dp).graphicsLayer { shadowElevation = 6f * density; clip = true; this.shape = RoundedCornerShape(4.dp) }) {
                            SampleCover(3, Modifier.fillMaxSize())
                        }
                    }
                    // The carousel's wide frame: the game's key art, cropped to fill.
                    1 -> SampleCover(3, Modifier.fillMaxSize())
                    // Spotlight's tall card and the shelf's case: the cover, filling them.
                    else -> SampleCover(3, Modifier.fillMaxSize())
                }
                // A soft sheen across the highlighted one.
                if (on) {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent))))
                    // Sharp: drawn from a picture big enough for the spot.
                    Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp).clip(CircleShape).background(Palette.Card.copy(alpha = 0.92f)).padding(3.dp)) {
                        GlyphIcon(Glyph.Sparkle, Palette.Peach)
                    }
                }
            }
            val cw = maxOf(s.w, 64)
            Text(
                Tx.s(s.label), Modifier.offset((s.x + s.w / 2 - cw / 2).dp, (base + 8).dp).width(cw.dp).arrive(5 + i),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Normal),
                color = if (on) Palette.Peach else Palette.Muted, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        // The shelf's neighbours, standing beside it.
        Box(Modifier.offset(300.dp, (base + 1).dp).size(56.dp, 3.dp).arrive(4).clip(RoundedCornerShape(50)).background(Palette.Muted.copy(alpha = 0.5f)))
    }
}

// --- 2. Console, redrawn ----------------------------------------------------------------------------------------

/** The tabs along the top, between L1 and R1, the one you are on filled. */
@Composable
private fun Tabs(labels: List<String>, on: Int, tint: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ButtonHint("L1", "", Palette.Lavender, tappable = false)
        labels.forEachIndexed { i, label ->
            Box(
                Modifier.weight(1f, fill = false).clip(RoundedCornerShape(50))
                    .background(if (i == on) tint else Palette.NightDeep.copy(alpha = 0.35f)).padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                FitText(
                    label, MaterialTheme.typography.labelMedium.copy(fontWeight = if (i == on) FontWeight.Bold else FontWeight.Normal),
                    color = if (i == on) Palette.OnAccent else Palette.Text, minScale = 0.6f,
                )
            }
        }
        ButtonHint("R1", "", Palette.Lavender, tappable = false)
    }
}

/**
 * Console's home: Continue, Systems and Collections along the top, the highlighted game big over its key art with its
 * facts and story, a row of games under it. L1 / R1 step to Systems; A on a system turns Console into that system's
 * world (its colour, its art, its own tabs: Recent, Most played, All games, More), and B goes back.
 */
@Composable
internal fun ConsoleVisual() {
    val t = rememberLoop(7600, still = 0.7f)
    // 0: Continue, 1: Systems, 2: inside a system's world.
    val stage by remember { derivedStateOf { when { t.value < 0.26f || t.value > 0.97f -> 0; t.value < 0.5f -> 1; else -> 2 } } }
    val worldTab by remember { derivedStateOf { if (t.value in 0.76f..0.97f) 1 else 0 } }
    val set = sampleSet()
    val (sysId, sysShort) = Samples[0]
    val sysColor = Palette.forName(sysId)
    Box(Modifier.fillMaxSize().arrive(0).sheet(18.dp)) {
        Turning(stage, Modifier.fillMaxSize()) { s ->
            Box(Modifier.fillMaxSize()) {
                // The backdrop: the game's key art, or the system's own art in its world.
                when (s) {
                    1 -> SetHeroPreview(set, sysId, sysShort, Modifier.fillMaxSize().fadeMask(0f to 0.9f, 0.7f to 0.45f, 1f to 0.15f), logo = false)
                    2 -> {
                        Box(Modifier.fillMaxSize().background(sysColor.copy(alpha = 0.3f)))
                        SetHeroPreview(set, sysId, sysShort, Modifier.fillMaxSize().fadeMask(0f to 0.55f, 0.6f to 0.2f, 1f to 0f), logo = false)
                    }
                    else -> SampleCover(5, Modifier.fillMaxSize().fadeMask(0f to 0.85f, 0.65f to 0.4f, 1f to 0.1f))
                }
                // A soft dark scrim, so the words stay legible on any art.
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.NightDeep.copy(alpha = 0.2f), Palette.NightDeep.copy(alpha = 0.6f)))))
                if (s == 1) {
                    // A system: its name big, how many games.
                    Column(Modifier.offset(18.dp, 56.dp)) {
                        Text(sysShort, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold).onArt(), color = Palette.Text, maxLines = 1)
                        FitText(Tx.p(R.plurals.home_games_count, 24), MaterialTheme.typography.labelLarge.onArt(), color = Palette.Text)
                    }
                    Row(Modifier.offset(16.dp, 158.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (k in 0 until 4) {
                            SampleTile(
                                k, 50.dp,
                                if (k == 0) Modifier.graphicsLayer { scaleX = 1.1f; scaleY = 1.1f }.border(2.dp, Palette.Text, RoundedCornerShape(14.dp)) else Modifier,
                            )
                        }
                    }
                } else {
                    // The highlighted game: its cover, name, facts and story.
                    val k = if (s == 2) 6 else 5
                    Row(Modifier.offset(16.dp, 46.dp).width(328.dp)) {
                        Box(Modifier.size(70.dp, 98.dp).graphicsLayer { shadowElevation = 8f * density; clip = true; shape = RoundedCornerShape(10.dp) }) {
                            SampleCover(k, Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            FitText(
                                if (s == 2) "Comet Kids" else "Moss Garden", // tx-ok: made-up games
                                MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold).onArt(), color = Palette.Text, minScale = 0.6f,
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Tag(if (s == 2) sysShort else "1996", if (s == 2) sysColor else Palette.Butter, filled = true) // tx-ok: a year
                                Tag(Tx.s(R.string.home_carousel_players, "2"), Palette.Mint, filled = true)
                                Tag(formatPlayTime(if (s == 2) 31 * HOUR else 9 * HOUR), Palette.Sky, filled = true)
                            }
                            Spacer(Modifier.height(9.dp))
                            StoryBars(listOf(0.95f, 0.85f, 0.6f), Modifier.width(200.dp), Palette.Text.copy(alpha = 0.7f))
                        }
                    }
                    Row(Modifier.offset(16.dp, 158.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        for (j in 0 until 5) {
                            Box(
                                Modifier.size(42.dp, 56.dp)
                                    .then(if (j == 0) Modifier.graphicsLayer { scaleX = 1.1f; scaleY = 1.1f }.border(2.dp, Palette.Text, RoundedCornerShape(8.dp)) else Modifier)
                                    .clip(RoundedCornerShape(8.dp)),
                            ) { SampleCover(k + j * 3, Modifier.fillMaxSize()) }
                        }
                    }
                }
            }
        }
        // The tabs: Console's own, or the system's in its world.
        val tabs = if (stage == 2) listOf(R.string.home_world_recent, R.string.home_world_top, R.string.home_world_all, R.string.home_world_more)
        else listOf(R.string.look_home_rows_continue, R.string.look_home_rows_systems, R.string.look_home_rows_collections)
        Tabs(
            tabs.map { Tx.s(it) }, if (stage == 2) worldTab else stage, if (stage == 2) sysColor else Palette.Lavender,
            Modifier.offset(10.dp, 10.dp).width(340.dp).arrive(1),
        )
        // A opens the system; B comes back.
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 8.dp).arrive(2)
                .clip(RoundedCornerShape(50)).background(Palette.Card.copy(alpha = 0.85f)).padding(horizontal = 6.dp, vertical = 3.dp),
        ) {
            if (stage == 2) ButtonHint("B", Tx.s(R.string.common_back), tappable = false)
            else ButtonHint("A", Tx.s(R.string.home_spot_hint_open), tappable = false)
        }
    }
}

// --- 3. Carousel is a cinema ------------------------------------------------------------------------------------

/**
 * One game at a time: its art filling the screen, its box in the middle. L1 / R1 spin to the next reel (the strip on
 * top: Recent, All games, a system), and X turns the box round to its back: story, facts, screenshots, play stats.
 */
@Composable
internal fun CarouselVisual() {
    val t = rememberLoop(9000, still = 0.18f)
    val reel by remember { derivedStateOf { (t.value * 3).toInt().coerceIn(0, 2) } }
    // Within a reel: the box turns round, holds, and turns back.
    fun turn(v: Float): Float { val u = (v * 3) % 1f; return seg(u, 0.3f, 0.42f) * (1f - seg(u, 0.74f, 0.86f)) }
    val back by remember { derivedStateOf { turn(t.value) > 0.5f } }
    val (sysId, sysShort) = Samples[2]
    val reels = listOf(
        StripGroup("recent", Tx.s(R.string.home_world_recent), Palette.Peach),
        StripGroup("all", Tx.s(R.string.home_world_all), Palette.Sky),
        StripGroup(sysId, sysShort, Palette.forName(sysId)),
    )
    val names = listOf("Lantern Isle", "Pebble Racer", "Moon Hop") // tx-ok: made-up games
    Box(Modifier.fillMaxSize().arrive(0).sheet(18.dp)) {
        Turning(reel, Modifier.fillMaxSize()) { r ->
            val k = 3 + r * 2
            Box(Modifier.fillMaxSize()) {
                // The game's art fills the screen, dimmed a little under the box.
                SampleCover(k, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.NightDeep.copy(alpha = 0.15f), Palette.NightDeep.copy(alpha = 0.55f)))))
                // The box, turning round on X.
                Box(
                    Modifier.align(Alignment.Center).offset(y = (-10).dp).size(92.dp, 124.dp)
                        .graphicsLayer {
                            rotationY = 180f * turn(t.value)
                            cameraDistance = 14f * density
                            shadowElevation = 14f * density
                            shape = RoundedCornerShape(8.dp)
                            clip = true
                        },
                ) {
                    if (!back) {
                        SampleCover(k, Modifier.fillMaxSize())
                        Box(Modifier.align(Alignment.TopStart).padding(6.dp).size(40.dp, 6.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.8f)))
                    } else {
                        // The back, drawn the right way round once it has turned.
                        Column(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }.background(Palette.CardHigh).padding(7.dp)) {
                            FitText(names[r], MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Palette.Text, minScale = 0.6f)
                            Spacer(Modifier.height(4.dp))
                            StoryBars(listOf(1f, 0.9f, 0.7f), gap = 3.dp)
                            Spacer(Modifier.height(5.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (j in 0..1) Box(Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(3.dp))) { SampleCover(k + 5 + j, Modifier.fillMaxSize()) }
                            }
                            Spacer(Modifier.height(5.dp))
                            Stat(formatPlayTime((7 + r * 5) * HOUR), Tx.s(R.string.home_spotlight_played))
                        }
                    }
                }
            }
        }
        GroupStrip(reels, reels[reel].key, Modifier.align(Alignment.TopCenter).padding(top = 8.dp).arrive(1))
        // The name under the box, and what X does.
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).arrive(2), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(names[reel], style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold).onArt(), color = Palette.Text, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier.arrive(3).clip(RoundedCornerShape(50)).background(Palette.Card.copy(alpha = 0.85f)).padding(horizontal = 6.dp, vertical = 3.dp),
            ) { ButtonHint("X", Tx.s(if (back) R.string.home_carousel_front else R.string.home_carousel_back), tappable = false) }
        }
    }
}

// --- 4. Library -------------------------------------------------------------------------------------------------

/**
 * Every game in one dense list under search's filter chips, the order on top (L1 / R1 change it: by name, then most
 * played, the rows reordering), the highlight walking down; beside it the highlighted game's art, facts, story and
 * play stats.
 */
@Composable
internal fun LibraryListVisual() {
    val t = rememberLoop(7600, still = 0.3f)
    val byMost by remember { derivedStateOf { t.value in 0.5f..0.98f } }
    val at by remember { derivedStateOf { (((t.value % 0.5f) / 0.5f) * 4).toInt().coerceIn(0, 2) } }
    data class G(val name: String, val sys: Int, val hours: Long, val k: Int)
    val games = listOf(
        G("Amber Road", 0, 4, 2), G("Comet Kids", 1, 31, 6), G("Lantern Isle", 3, 12, 3), // tx-ok: made-up games
        G("Moss Garden", 2, 58, 5), G("Pebble Racer", 1, 2, 8), G("Sky Lanterns", 4, 19, 9), // tx-ok: made-up games
    )
    val order = if (byMost) SortOrder.MostPlayed else SortOrder.Name
    val shown = if (byMost) games.sortedByDescending { it.hours } else games
    val g = shown[at]
    val filters = listOf(
        R.string.menus_search_filter_system, R.string.menus_search_filter_genre, R.string.menus_search_filter_year,
        R.string.menus_search_filter_rating, R.string.menus_search_filter_status, R.string.menus_search_filter_played,
    )
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.offset(10.dp, 10.dp).size(210.dp, 212.dp).arrive(0).sheet(16.dp).padding(horizontal = 8.dp, vertical = 7.dp)) {
            // Search's filter chips, running off the end.
            Box(Modifier.fillMaxWidth().height(20.dp).clipToBounds()) {
                Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    filters.forEachIndexed { i, f ->
                        Row(
                            Modifier.height(20.dp).clip(RoundedCornerShape(50))
                                .background(if (i == 0) Palette.Mint.copy(alpha = 0.22f) else Palette.Text.copy(alpha = 0.07f))
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(Tx.s(f), style = MaterialTheme.typography.labelSmall, color = if (i == 0) Palette.Mint else Palette.Text, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.height(5.dp))
            // The order, between L1 and R1.
            Row(Modifier.fillMaxWidth().height(22.dp).arrive(1), verticalAlignment = Alignment.CenterVertically) {
                ButtonHint("L1", "", Palette.Lavender, tappable = false)
                Spacer(Modifier.width(5.dp))
                FitText(order.label, MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), Modifier.weight(1f, fill = false), color = Palette.Text, minScale = 0.6f)
                Spacer(Modifier.width(5.dp))
                ButtonHint("R1", "", Palette.Lavender, tappable = false)
            }
            Spacer(Modifier.height(4.dp))
            // The rows: a small cover, the name, the value the order is by.
            Turning(byMost) { most ->
                val rows = if (most) games.sortedByDescending { it.hours } else games
                Column {
                    rows.forEachIndexed { i, r ->
                        val on = i == at
                        Row(
                            Modifier.fillMaxWidth().height(21.dp)
                                .then(if (on) Modifier.clip(RoundedCornerShape(50)).background(Palette.Mint.copy(alpha = 0.2f)).border(1.5.dp, Palette.Mint, RoundedCornerShape(50)) else Modifier)
                                .padding(horizontal = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(15.dp, 18.dp).clip(RoundedCornerShape(3.dp))) { SampleCover(r.k, Modifier.fillMaxSize()) }
                            Spacer(Modifier.width(6.dp))
                            FitText(r.name, MaterialTheme.typography.labelMedium, Modifier.weight(1f), color = Palette.Text, minScale = 0.7f)
                            FitText(
                                if (most) formatPlayTime(r.hours * HOUR) else Samples[r.sys].second,
                                MaterialTheme.typography.labelSmall, color = Palette.Muted, minScale = 0.6f,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            // L2 / R2 jump by letter; X finds among what's shown.
            Row(Modifier.fillMaxWidth().arrive(2), verticalAlignment = Alignment.CenterVertically) {
                FitText(Tx.s(R.string.home_jump_hint), MaterialTheme.typography.labelSmall, Modifier.weight(1f), color = Palette.Muted, minScale = 0.6f)
                Spacer(Modifier.width(4.dp))
                ButtonHint("X", Tx.s(R.string.home_stage_hint_find), tappable = false)
            }
        }
        // Beside it: the highlighted game.
        Column(Modifier.offset(228.dp, 10.dp).size(122.dp, 212.dp).arrive(3).sheet(16.dp)) {
            Turning(g.name, Modifier.fillMaxWidth().height(78.dp).clipToBounds()) { n ->
                SampleCover(shown.first { it.name == n }.k, Modifier.fillMaxSize().fadeMask(0f to 1f, 0.7f to 1f, 1f to 0.3f))
            }
            Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                FitText(g.name, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Text, minScale = 0.6f)
                Spacer(Modifier.height(3.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Tag(Samples[g.sys].second, Palette.forName(Samples[g.sys].first))
                    Tag("199${g.k}", Palette.Butter) // tx-ok: a year
                }
                Spacer(Modifier.height(7.dp))
                StoryBars(listOf(1f, 0.92f, 0.8f, 0.5f), gap = 4.dp)
                Spacer(Modifier.height(8.dp))
                Row {
                    Stat(formatPlayTime(g.hours * HOUR), Tx.s(R.string.home_spotlight_played), Modifier.weight(1f))
                    Stat("${g.k + 3}", Tx.p(R.plurals.home_spotlight_sessions, g.k + 3), Modifier.weight(1f)) // tx-ok: a number
                }
            }
        }
    }
}

// --- 5. Spotlight and Stage -------------------------------------------------------------------------------------

/**
 * First Spotlight: big covers down the rail with their whole names, and the game's logo, chips, story and play stats
 * right on its art. Then Stage: X opens Find, a few letters narrow the row to what matches, and A lands on the game.
 */
@Composable
internal fun SpotlightVisual() {
    val t = rememberLoop(9200, still = 0.3f)
    val stage by remember { derivedStateOf { t.value in 0.5f..0.98f } }
    Box(Modifier.fillMaxSize().arrive(0).sheet(18.dp)) {
        Turning(stage, Modifier.fillMaxSize()) { onStage -> if (onStage) StagePart(t) else SpotlightPart() }
    }
}

@Composable
private fun SpotlightPart() {
    Box(Modifier.fillMaxSize()) {
        // The game's art fills the screen; the words sit right on it.
        SampleCover(5, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Palette.NightDeep.copy(alpha = 0.55f)))))
        // The rail: big covers, whole names.
        Column(Modifier.offset(10.dp, 10.dp).width(78.dp).arrive(1), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Moss Garden" to 5, "The Long Way Home" to 7).forEachIndexed { i, (name, k) -> // tx-ok: made-up games
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(62.dp, 80.dp)
                            .then(if (i == 0) Modifier.border(2.dp, Palette.Text, RoundedCornerShape(9.dp)) else Modifier)
                            .graphicsLayer { shadowElevation = 6f * density; clip = true; shape = RoundedCornerShape(9.dp) },
                    ) { SampleCover(k, Modifier.fillMaxSize()) }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        name, style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal, lineHeight = 12.sp).onArt(),
                        color = Palette.Text, textAlign = TextAlign.Center, maxLines = 2,
                    )
                }
            }
        }
        // The logo, the chips, the story and the play stats, on the art.
        Column(Modifier.offset(104.dp, 26.dp).width(240.dp)) {
            Row(Modifier.arrive(2), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp)) { GlyphIcon(Glyph.Star, Palette.Butter) }
                Spacer(Modifier.width(6.dp))
                Text(
                    "MOSS GARDEN", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black, letterSpacing = 1.sp).onArt(), // tx-ok: a made-up logo
                    color = Palette.Text, maxLines = 1,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.arrive(3), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Tag("SNES", Palette.Mint, filled = true) // tx-ok: a system's name
                Tag("1996", Palette.Butter, filled = true) // tx-ok: a year
                Tag(Tx.s(R.string.home_carousel_players, "2"), Palette.Sky, filled = true)
            }
            Spacer(Modifier.height(12.dp))
            StoryBars(listOf(0.95f, 0.88f, 0.7f), Modifier.width(210.dp).arrive(4), Palette.Text.copy(alpha = 0.75f))
            Spacer(Modifier.height(18.dp))
            Row(Modifier.width(220.dp).arrive(5)) {
                Stat(formatPlayTime(14 * HOUR), Tx.s(R.string.home_spotlight_played), Modifier.weight(1f), onArt = true)
                Stat("9", Tx.p(R.plurals.home_spotlight_sessions, 9), Modifier.weight(1f), onArt = true) // tx-ok: a number
            }
        }
        Caption(Glyph.Rail, Tx.s(R.string.home_layout_spotlight), Palette.Butter, Modifier.align(Alignment.BottomEnd).padding(10.dp).arrive(6))
    }
}

@Composable
private fun StagePart(t: androidx.compose.runtime.State<Float>) {
    val (sysId, sysShort) = Samples[0]
    val names = listOf("Amber Road", "Moss Garden", "Comet Kids", "Moon Hop", "Pebble Racer") // tx-ok: made-up games
    // Find opens, "mo" is typed, the row narrows; A lands on the first match and Find closes.
    val typed by remember { derivedStateOf { "mo".take((seg(t.value, 0.6f, 0.72f) * 3).toInt()) } } // tx-ok: a made-up search
    val finding by remember { derivedStateOf { t.value in 0.56f..0.84f } }
    val landed by remember { derivedStateOf { t.value > 0.84f } }
    val focus = if (landed || typed.length == 2) 1 else 0
    Box(Modifier.fillMaxSize()) {
        SetHeroPreview(sampleSet(), sysId, sysShort, Modifier.fillMaxSize().fadeMask(0f to 0.95f, 0.55f to 0.6f, 1f to 0.1f), logo = false)
        Caption(Glyph.Stage, Tx.s(R.string.home_layout_stage), Palette.Sky, Modifier.offset(12.dp, 12.dp))
        // Find, over the row.
        Row(
            Modifier.offset(12.dp, 58.dp).size(190.dp, 32.dp)
                .graphicsLayer { alpha = if (finding) 1f else 0f; translationY = if (finding) 0f else 6.dp.toPx() }
                .clip(RoundedCornerShape(50)).background(Palette.Card.copy(alpha = 0.95f)).border(1.5.dp, Palette.Sky, RoundedCornerShape(50))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(14.dp)) { GlyphIcon(Glyph.Search, Palette.Sky) }
            Spacer(Modifier.width(6.dp))
            if (typed.isEmpty()) FitText(Tx.s(R.string.home_stage_hint_find), MaterialTheme.typography.labelLarge, color = Palette.Muted)
            // The typed letters are Latin: the caret follows them on their right in every language.
            LeftToRight {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (typed.isNotEmpty()) Text(typed, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Palette.Text, maxLines = 1)
                    Box(Modifier.padding(start = 2.dp).size(2.dp, 16.dp).background(Palette.Sky))
                }
            }
        }
        // The highlighted game's name, then the row.
        Text(
            names[focus], Modifier.offset(16.dp, 112.dp), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold).onArt(),
            color = Palette.Text, maxLines = 1,
        )
        Row(Modifier.offset(16.dp, 146.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            names.forEachIndexed { j, n ->
                val match = typed.isEmpty() || n.startsWith(typed, ignoreCase = true)
                val on = j == focus
                Box(
                    Modifier.size(52.dp, 70.dp)
                        .graphicsLayer {
                            val s = if (on) 1.12f else 1f
                            scaleX = s; scaleY = s
                            translationY = if (on) -4.dp.toPx() else 0f
                            alpha = if (match) 1f else 0.3f
                        }
                        .then(if (on) Modifier.border(2.dp, Palette.Text, RoundedCornerShape(10.dp)) else Modifier)
                        .clip(RoundedCornerShape(10.dp)),
                ) { SampleCover(j * 3 + 2, Modifier.fillMaxSize()) }
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).padding(end = 10.dp, top = 12.dp)
                .clip(RoundedCornerShape(50)).background(Palette.Card.copy(alpha = 0.85f)).padding(horizontal = 6.dp, vertical = 3.dp),
        ) {
            if (finding && typed.length == 2) ButtonHint("A", Tx.s(R.string.home_find_open), tappable = false)
            else ButtonHint("X", Tx.s(R.string.home_stage_hint_find), tappable = false)
        }
    }
}

// --- 6. The Monitor on any button -------------------------------------------------------------------------------

/**
 * Settings › Two screens › Tandem Monitor › Open the Monitor with: the choice moves from the middle button to a button
 * you pick, with a double press. Beside it a handheld without a middle button: its bottom-left button is pressed once
 * (the press goes through to the game) and again, and the Monitor opens over the game.
 */
@Composable
internal fun ShortcutVisual() {
    val t = rememberLoop(7000, still = 0.82f)
    val picked by remember { derivedStateOf { t.value in 0.24f..0.98f } }
    val open by remember { derivedStateOf { t.value in 0.66f..0.96f } }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.offset(10.dp, 10.dp).size(206.dp, 212.dp).arrive(0).sheet(16.dp).padding(horizontal = 10.dp, vertical = 8.dp)) {
            FitText(
                "⁨${Tx.s(R.string.settings_page_screens)}⁩ › ⁨${Tx.s(R.string.monitor_title)}⁩", // tx-ok: a crumb of two names
                MaterialTheme.typography.labelSmall, color = Palette.Muted, minScale = 0.6f,
            )
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphChip(Glyph.HoldButton, Palette.Peach, size = 24.dp, round = true)
                Spacer(Modifier.width(7.dp))
                FitText(Tx.s(R.string.monitor_open_with), MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Palette.Text, minScale = 0.6f)
            }
            Spacer(Modifier.height(6.dp))
            val options = listOf(R.string.monitor_open_device, R.string.monitor_open_pick, R.string.common_off)
            options.forEachIndexed { i, o ->
                val on = (i == 1) == picked && i != 2
                Row(
                    Modifier.fillMaxWidth().height(27.dp).arrive(1 + i)
                        .then(if (on) Modifier.clip(RoundedCornerShape(50)).background(Palette.Peach.copy(alpha = 0.18f)) else Modifier)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(12.dp).clip(CircleShape).border(2.dp, if (on) Palette.Peach else Palette.Muted, CircleShape).padding(3.dp)) {
                        if (on) Box(Modifier.fillMaxSize().clip(CircleShape).background(Palette.Peach))
                    }
                    Spacer(Modifier.width(8.dp))
                    FitText(Tx.s(o), MaterialTheme.typography.labelLarge, color = Palette.Text, minScale = 0.6f)
                }
            }
            Spacer(Modifier.height(8.dp))
            FitText(Tx.s(R.string.monitor_gesture), MaterialTheme.typography.labelSmall, Modifier.arrive(4), color = Palette.Muted)
            Spacer(Modifier.height(4.dp))
            // Press, Double press, Hold: Double press is picked.
            Row(
                Modifier.fillMaxWidth().height(28.dp).arrive(5).clip(RoundedCornerShape(50)).background(Palette.Text.copy(alpha = 0.07f)).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                listOf(R.string.monitor_gesture_press, R.string.monitor_gesture_double, R.string.monitor_gesture_hold).forEachIndexed { i, g ->
                    val on = i == 1 && picked
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50)).background(if (on) Palette.Peach else Color.Transparent)
                            .graphicsLayer { alpha = if (picked) 1f else 0.45f },
                        contentAlignment = Alignment.Center,
                    ) { FitText(Tx.s(g), MaterialTheme.typography.labelSmall, Modifier.padding(horizontal = 4.dp), color = if (on) Palette.OnAccent else Palette.Text, minScale = 0.55f) }
                }
            }
        }
        // A handheld without a middle button, its bottom-left button pressed twice.
        Box(Modifier.offset(226.dp, 40.dp).size(126.dp, 86.dp).arrive(6).sheet(22.dp, shadow = 10f).background(Palette.CardHigh)) {
            // A physical thing: the same way round in every language.
            LeftToRight {
                Box(Modifier.fillMaxSize()) {
                    // The screen: a game, then the Monitor over it.
                    Box(Modifier.offset(26.dp, 8.dp).size(74.dp, 56.dp).clip(RoundedCornerShape(5.dp))) {
                        SampleCover(7, Modifier.fillMaxSize())
                        Box(
                            Modifier.fillMaxSize().graphicsLayer { alpha = if (open) 1f else 0f; translationY = if (open) 0f else 8.dp.toPx() }
                                .background(Palette.Card.copy(alpha = 0.94f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                MonitorPip(PipFace.Happy, 24.dp)
                                Text("60", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Mint, maxLines = 1) // tx-ok: a number
                            }
                        }
                    }
                    // The D-pad and the face buttons.
                    Canvas(Modifier.offset(6.dp, 22.dp).size(16.dp)) {
                        val a = size.width / 3
                        drawRect(Palette.Muted, Offset(a, 0f), androidx.compose.ui.geometry.Size(a, size.height))
                        drawRect(Palette.Muted, Offset(0f, a), androidx.compose.ui.geometry.Size(size.width, a))
                    }
                    Canvas(Modifier.offset(104.dp, 20.dp).size(18.dp)) {
                        val r = size.width / 6
                        listOf(Offset(0.5f, 0.17f), Offset(0.17f, 0.5f), Offset(0.83f, 0.5f), Offset(0.5f, 0.83f)).forEach {
                            drawCircle(Palette.Muted, r, Offset(it.x * size.width, it.y * size.height))
                        }
                    }
                    // The bottom-left button, with a ring for each press.
                    Box(Modifier.offset(8.dp, 68.dp).size(14.dp, 7.dp)) {
                        Canvas(Modifier.fillMaxSize()) {
                            for (at in listOf(0.46f, 0.6f)) {
                                val p = ((t.value - at) / 0.08f)
                                if (p in 0f..1f) {
                                    drawCircle(Palette.Peach.copy(alpha = 1f - p), size.width * (0.6f + 1.2f * p), center, style = Stroke(2.dp.toPx()))
                                }
                            }
                            val down = (t.value in 0.46f..0.49f) || (t.value in 0.6f..0.63f)
                            drawRoundRect(
                                if (down) Palette.Peach else Palette.Muted, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
                            )
                        }
                    }
                }
            }
        }
        // What each press did: the first reached the game, the second opened the Monitor.
        Column(Modifier.offset(232.dp, 138.dp).width(116.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            @Composable
            fun Press(n: String, glyph: Glyph, label: String, color: Color, at: Float, i: Int) {
                Row(
                    Modifier.arrive(7 + i).graphicsLayer { alpha = if (t.value in at..0.98f) 1f else 0.25f }
                        .clip(RoundedCornerShape(50)).background(Palette.CardHigh).padding(start = 3.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                        Text(n, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Palette.OnAccent, maxLines = 1)
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(16.dp)) { GlyphIcon(glyph, color) }
                    Spacer(Modifier.width(5.dp))
                    FitText(label, MaterialTheme.typography.labelMedium, color = Palette.Text, minScale = 0.6f)
                }
            }
            Press("1", Glyph.Gamepad, Tx.s(R.string.home_spot_game), Palette.Sky, 0.46f, 0) // tx-ok: a number
            Press("2", Glyph.Gauge, Tx.s(R.string.monitor_chip), Palette.Peach, 0.6f, 1) // tx-ok: a number
        }
    }
}

// --- 7. A calmer Monitor ----------------------------------------------------------------------------------------

/** The frame rate over a loop, 0 to 1: steady at 60, one brief dip that changes nothing, then down to 25 and staying. */
private fun fpsAt(x: Float): Float {
    val wobble = sin(x * 97f) * 1.2f + sin(x * 41f) * 0.8f
    val dip = if (x in 0.22f..0.26f) -16f * sin((x - 0.22f) / 0.04f * Math.PI.toFloat()) else 0f
    val fall = 35f * seg(x, 0.44f, 0.52f)
    return (59f - fall + wobble + dip).coerceIn(10f, 60f)
}

/** What the big number reads: the rate without the graph's wobble (the Monitor averages it). */
private fun shownFps(x: Float): Int {
    val dip = if (x in 0.22f..0.26f) -16f * sin((x - 0.22f) / 0.04f * Math.PI.toFloat()) else 0f
    return (60f - 35f * seg(x, 0.44f, 0.52f) + dip).toInt()
}

/**
 * The bottom screen's own top bar, the fps pill beside the battery; under it the Monitor: the rate against the game's
 * own target (60), the graph of the loop with the target dashed, and Pip's faces along it. A brief dip leaves Pip be;
 * only when 25 of 60 holds does the face change, and then it stays.
 */
@Composable
internal fun CalmVisual() {
    val t = rememberLoop(8000, still = 0.88f)
    val fps by remember { derivedStateOf { shownFps(t.value) } }
    val behind by remember { derivedStateOf { t.value > 0.56f } }
    val face by remember { derivedStateOf { if (t.value > 0.62f) PipFace.Worried else PipFace.Happy } }
    Box(Modifier.fillMaxSize()) {
        // The top bar: the fps pill beside the battery.
        Row(
            Modifier.offset(10.dp, 10.dp).size(340.dp, 32.dp).arrive(0).sheet(50.dp, shadow = 4f).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("9:41", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Palette.Text, maxLines = 1) // tx-ok: a time
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.arrive(1).clip(RoundedCornerShape(50)).background((if (behind) Palette.Butter else Palette.Mint).copy(alpha = 0.22f))
                    .border(1.5.dp, if (behind) Palette.Butter else Palette.Mint, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(12.dp)) { GlyphIcon(Glyph.Gauge, if (behind) Palette.Butter else Palette.Mint) }
                Spacer(Modifier.width(4.dp))
                Text("$fps ${Tx.s(R.string.monitor_mini_display)}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Palette.Text, maxLines = 1) // tx-ok: a number and its unit
            }
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(20.dp)) { BatteryIcon(80, Palette.Text) }
            Spacer(Modifier.width(3.dp))
            Text(Tx.s(R.string.common_percent, 80), style = MaterialTheme.typography.labelMedium, color = Palette.Text, maxLines = 1)
        }
        // The Monitor.
        Column(Modifier.offset(10.dp, 52.dp).size(340.dp, 170.dp).arrive(2).sheet(18.dp).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$fps", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold), // tx-ok: a number
                    color = Palette.Text, maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    FitText(Tx.s(R.string.monitor_target, "60"), MaterialTheme.typography.titleSmall, color = Palette.Muted)
                    Box(Modifier.padding(top = 2.dp)) {
                        Tag(Tx.s(if (behind) R.string.monitor_hub_behind else R.string.monitor_hub_on_pace), if (behind) Palette.Butter else Palette.Mint)
                    }
                }
                MonitorPip(face, 48.dp, Modifier.arrive(3))
            }
            Spacer(Modifier.height(6.dp))
            // The loop's frame rate drawn as it comes, the target dashed along the top.
            Canvas(Modifier.fillMaxWidth().height(62.dp).arrive(4).mirroredInRtl()) {
                val top = 4.dp.toPx()
                fun y(f: Float) = top + (size.height - top) * (1f - f / 64f)
                drawLine(
                    Palette.Text.copy(alpha = 0.45f), Offset(0f, y(60f)), Offset(size.width, y(60f)), 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                )
                val upTo = t.value
                val n = 120
                val path = Path()
                val fill = Path()
                fill.moveTo(0f, size.height)
                for (k in 0..n) {
                    val x = k / n.toFloat()
                    if (x > upTo) break
                    val px = x * size.width
                    val py = y(fpsAt(x))
                    if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    fill.lineTo(px, py)
                }
                fill.lineTo(upTo * size.width, size.height)
                fill.close()
                drawPath(fill, Brush.verticalGradient(listOf(Palette.Mint.copy(alpha = 0.3f), Color.Transparent)))
                drawPath(path, Palette.Mint, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(Palette.Text, 3.5.dp.toPx(), Offset(upTo * size.width, y(fpsAt(upTo))))
            }
            Spacer(Modifier.height(6.dp))
            // Pip's faces along the loop: one change, held, despite the dip.
            Box(Modifier.fillMaxWidth().height(24.dp).arrive(5)) {
                Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(2.dp).clip(RoundedCornerShape(50)).background(Palette.Muted.copy(alpha = 0.3f)))
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    MonitorPip(PipFace.Happy, 22.dp)
                    Spacer(Modifier.weight(0.6f))
                    Box(Modifier.graphicsLayer { alpha = if (t.value > 0.62f) 1f else 0.2f }) { MonitorPip(PipFace.Worried, 22.dp) }
                    Spacer(Modifier.weight(0.4f))
                }
            }
        }
    }
}
