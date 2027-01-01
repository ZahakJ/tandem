package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.CompanionItem
import io.github.zahakj.tandem.CompanionNav
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.FitRows
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.OpenStyle
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.monitor.NowPlaying
import io.github.zahakj.tandem.monitor.VerdictKind
import kotlin.math.roundToInt

/*
 * The pieces without a box that show how the game runs: the frame rate as large as its place, the graph, the readings,
 * the device's switches and the way to Controls. They stand on the page's ground in its own colours (PlayInk); the
 * figures are the Monitor's own (statOf, LiveFrameGraph), so the two never say the same thing differently. The title, the
 * lists, the pictures and the levels are the game page's (InGamePage.kt).
 */

/** [ink] as a look, so a piece in a box on the same page has the page's colours. */
internal fun lookOf(ink: PlayInk, from: BottomLook): BottomLook = from.with(t = from.t.copy(
    background = ink.ground, backgroundDeep = ink.ground, card = ink.raised, cardHigh = ink.raised, text = ink.ink, muted = ink.quiet, accent = ink.mark, onAccent = ink.onMark,
))

/** A look's colours for the pieces without a box. */
internal fun inkOf(look: BottomLook): PlayInk = look.t.let { PlayInk(it.background, it.card, it.text, it.muted, it.accent, it.onAccent) }

/** Whether [p] is drawn here. */
internal fun isReading(p: Piece): Boolean = OpenStyle.has(p) && (p.kind == Kinds.FRAMES || p.kind == Kinds.GRAPH || p.kind == Kinds.READINGS || (p.kind == Kinds.BUTTONS && (p.dial("set") == "chips" || p.dial("set") == "bar")))

private const val LEGEND = 17f
private const val STAT_GAP = 10f

/** Readings side by side in a piece [w] squares wide: each keeps its words whole. */
private fun statsAcross(w: Int): Int = (w * 2 / 3).coerceIn(1, 4)

/** How tall [p] wants to be; a boxed piece on such a page has its usual square's height. */
internal fun openNeed(p: Piece, chips: Int, scale: Float): FitRows.Need = when {
    // A graph in a box has its words over it: in one low square its line would lie flat.
    !OpenStyle.has(p) -> FitRows.Need(fixed = if (p.kind == Kinds.GRAPH && p.h == 1) 104f * scale else 54f * scale * p.h + FitRows.GAP * (p.h - 1), grows = p.h > 1 || p.kind == Kinds.TITLE)
    p.kind == Kinds.FRAMES -> FitRows.Need(fixed = 84f * scale)
    p.kind == Kinds.GRAPH -> FitRows.Need(fixed = 44f + LEGEND * scale, grows = true)
    p.kind == Kinds.READINGS -> ((Kinds.reads(p).size + statsAcross(p.w) - 1) / statsAcross(p.w)).let { FitRows.Need(fixed = it * 44f * scale + (it - 1) * STAT_GAP) }
    p.dial("set") == "chips" -> FitRows.Need(units = (chips + p.w / 2 - 1) / (p.w / 2).coerceAtLeast(1), fixed = 4f)
    p.dial("set") == "bar" -> FitRows.Need(units = 1)
    else -> FitRows.Need(fixed = 64f * scale)
}

@Composable
internal fun OpenReading(p: Piece, env: PieceEnv, still: Boolean) {
    val ink = inkOf(env.look)
    when (p.kind) {
        Kinds.FRAMES -> OpenFrames(env, ink)
        Kinds.GRAPH -> OpenGraph(env, ink)
        Kinds.READINGS -> OpenReadings(p, env, ink)
        else -> if (p.dial("set") == "chips") OpenChips(p, env, ink, still) else OpenBar(env, ink, still)
    }
}

/** The frame rate on the art, beside the title: the figure, then what it aims at. A line while nothing is timed. */
@Composable
private fun OpenFrames(env: PieceEnv, ink: PlayInk) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val r = env.readout?.takeIf { env.timed }
    val d = LocalDensity.current
    // As large as its place; it never grows with large text past that.
    val size = with(d) { minOf(maxHeight - 14.dp, maxWidth * 0.42f, 64.dp).toSp() }
    val words = pageSmallWords()
    // Nothing is timed: as small as any unknown figure, not a dash as large as the number.
    if (r == null) { Text(asOne("–") + " " + Tx.s(R.string.monitor_mini_display), Modifier.align(Alignment.BottomEnd).padding(bottom = 14.dp), style = words, color = ink.quiet, maxLines = 1); return@BoxWithConstraints }
    Row(Modifier.align(Alignment.BottomEnd).padding(bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
        Text(
            asOne(r.fps.roundToInt().toString()), color = if (r.stale) ink.quiet else ink.ink, maxLines = 1, softWrap = false,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = size, lineHeight = size, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp, fontFeatureSettings = Figures),
        )
        Column(Modifier.padding(start = 8.dp, bottom = 7.dp)) {
            r.target?.takeIf { it > 0f }?.let { Text(Tx.s(R.string.monitor_target, it.roundToInt().toString()), style = words, color = ink.ink, maxLines = 1) }
            Text(Tx.s(R.string.monitor_mini_display), style = words, color = ink.quiet, maxLines = 1)
        }
    }
}

/** The live graph on the page's ground, its legend under it and how even the frames are. */
@Composable
private fun OpenGraph(env: PieceEnv, ink: PlayInk) {
    val snap = env.snap ?: return
    val small = pageSmallWords().copy(fontSize = 11.sp, lineHeight = 15.sp)
    if (snap.at == 0L) return
    if (!env.timed || snap.frames == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            Text(
                Tx.s(if (env.info.noGame) R.string.monitor_hub_no_game else if (!snap.timed) R.string.monitor_v_no_access else R.string.monitor_hub_no_frames),
                style = pageSmallWords(), color = ink.quiet, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    val low = onGround(Palette.Sky, ink)
    Column(Modifier.fillMaxSize()) {
        LiveFrameGraph(
            snap, Modifier.weight(1f).fillMaxWidth(), bar = ink.mark, off = if (verdictSeen(snap).kind == VerdictKind.Smooth) ink.mark else onGround(Palette.Peach, ink),
            line = ink.quiet, lowFps = snap.lowFps, lowColor = low,
        )
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("- - " + Tx.s(R.string.monitor_hub_target), style = small, color = ink.quiet, maxLines = 1)
            Spacer(Modifier.width(14.dp))
            Box(Modifier.width(12.dp).height(2.dp).background(low))
            Text(Tx.s(R.string.monitor_hub_low), Modifier.padding(start = 6.dp), style = small, color = ink.quiet, maxLines = 1)
            val note = if (snap.fg && !graphIsGame(snap)) Tx.s(R.string.monitor_fg_graph) else judder(snap)?.first
            Text(note.orEmpty(), Modifier.weight(1f).padding(start = 12.dp), style = small, color = ink.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}

/** The readings in even columns: a sign and its name, the figure, a thin line of how full it is. No boxes. */
@Composable
private fun OpenReadings(p: Piece, env: PieceEnv, ink: PlayInk) {
    val snap = env.snap ?: return
    val across = statsAcross(p.w)
    val run = if (env.info.noGame) null else NowPlaying.clock((env.now - env.info.start + env.info.earlier).coerceAtLeast(0))
    val rows = Kinds.reads(p).map { statOf(it, snap, run, env.timed) }.chunked(across)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(STAT_GAP.dp)) {
        for (row in rows) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            for (s in row) OpenStat(s, ink, snap.at != 0L, Modifier.weight(1f).fillMaxHeight())
            repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun OpenStat(s: Stat, ink: PlayInk, /** Something was read by now: before that a figure is awaited, not unknown. */ read: Boolean, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.Bottom) {
    val small = pageSmallWords().copy(fontSize = 11.sp, lineHeight = 14.sp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        GlyphIcon(s.glyph, ink.quiet, Modifier.size(12.dp))
        Spacer(Modifier.width(6.dp))
        FitText(s.label, small, color = ink.quiet)
    }
    Row(Modifier.padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        val figure = MaterialTheme.typography.titleSmall.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = Figures)
        Text(asOne(s.value ?: if (read) "–" else " "), style = figure, color = s.color?.let { onGround(it, ink) } ?: ink.ink, maxLines = 1, softWrap = false)
        if (s.charging) ChargeBolt(small, ink.ink, Modifier.padding(start = 4.dp))
        s.extra?.let { Box(Modifier.padding(start = 6.dp)) { FitText(asOne(it), small, color = ink.quiet) } }
    }
    // The line is there without a level too, unseen, so every figure stands on one height.
    Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(3.dp).background(ink.ink.copy(alpha = if (s.fill != null) 0.12f else 0f), CircleShape)) {
        s.fill?.let { Box(Modifier.fillMaxWidth(it.coerceIn(0f, 1f)).fillMaxHeight().background(s.color?.let { c -> onGround(c, ink) } ?: ink.mark, CircleShape)) }
    }
}

/** What the device can be set to, each on a little ground of its own as the captures are: what it is, and how it stands. */
@Composable
private fun OpenChips(p: Piece, env: PieceEnv, ink: PlayInk, still: Boolean) {
    val lines = env.chips.chunked((p.w / 2).coerceAtLeast(1))
    Column(Modifier.fillMaxSize()) {
        for (line in lines) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (c in line) {
                val item = CompanionItem.Chip(c.index)
                val give = given(item, still)
                Row(
                    Modifier.weight(1f).fillMaxHeight().background(ink.ink.copy(alpha = 0.06f), RoundedCornerShape(AnswerCorner))
                        .place(item).press(item, role = Role.Button, tap = env.tap).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PageSign(c.glyph, ink.mark, give)
                    Column(Modifier.padding(start = 12.dp)) {
                        FitText(c.name, pageSmallWords().copy(fontSize = 11.sp, lineHeight = 14.sp), color = ink.quiet)
                        FitText(c.word, MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, lineHeight = 18.sp), color = ink.ink)
                    }
                }
            }
        }
    }
}

/** Under the Monitor: Controls, and which screens show the game where the device can change that; each begins where a reading does. */
@Composable
private fun OpenBar(env: PieceEnv, ink: PlayInk, still: Boolean) = Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
    val cells = CompanionNav.bar(env.screens != null).map { i -> if (i == CompanionItem.Screens) PageCell(i, env.screens.orEmpty(), Glyph.Screens) else PageCell(i, Tx.s(R.string.monitor_hub_controls), Glyph.Sliders) }
    for (c in cells) PageCellFace(c, ink, quiet = false, button = false, part = false, still, Modifier.weight(1f).fillMaxHeight(), env.tap, ends = cells.size > 1 && c === cells.last())
    if (cells.size == 1) Spacer(Modifier.weight(1f))
}
