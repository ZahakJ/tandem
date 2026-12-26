package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.PlayNextPicks
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx

/*
 * Play next with three ideas at once: the one in view in the middle, the one before and the one after at its sides,
 * as posters. The same line, reasons, choices and buttons as the page with one idea (PlayNextUi.kt); only the
 * drawing differs.
 */

/** The ideas beside the one in view: before it and after it, each only when it is another game. */
internal fun besideIdea(at: Int, n: Int): Pair<Int?, Int?> {
    if (n < 2) return null to null
    val after = (at + 1) % n
    val before = (at - 1 + n) % n
    return (before.takeIf { n > 2 }) to after
}

@Composable
internal fun PlayNextThree(line: PlayNextPicks.Line, at: Int, single: Boolean) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.Night, Palette.NightDeep)))) {
        Row(Modifier.align(Alignment.TopStart).padding(start = 48.dp, top = 26.dp, end = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(30.dp).background(Palette.Mint, CircleShape), contentAlignment = Alignment.Center) { TIconGlyph(TIcon.UpNext, Palette.NightDeep, Modifier.size(17.dp)) }
            Text(Tx.s(R.string.playnext_title), color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Black)
            line.ideas.note?.let { Text(PlayText.note(it), color = Palette.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp)) }
        }
        val (before, after) = besideIdea(at, line.size)
        Row(
            Modifier.align(Alignment.Center).padding(top = 30.dp, bottom = if (single) 40.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(34.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (before != null) Poster(line, before, false) else if (after != null) Box(Modifier.width(220.dp))
            Poster(line, at, true)
            if (after != null) Poster(line, after, false)
        }
    }
}

@Composable
private fun Poster(line: PlayNextPicks.Line, i: Int, front: Boolean) {
    val idea = line[i] ?: return
    val game = line.game(i) ?: return
    val w: Dp = if (front) 236.dp else 196.dp
    val h: Dp = if (front) 300.dp else 248.dp
    val shape = RoundedCornerShape(if (front) 26.dp else 22.dp)
    Column(Modifier.width(if (front) 300.dp else 220.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(PlayText.kind(idea.kind), color = PlayText.color(idea.kind), fontSize = if (front) 15.sp else 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // The poster is its cover's shape, as large as fits its place: a wide or square cover is whole, never cut to it.
        val ctx = LocalContext.current
        val kept = CoverArts.chosen(ctx, game) ?: CoverArts.of(ctx, game)?.let { CoverArts.shapeOf(it) }
        val size = kept?.fit(w, h) ?: DpSize(w, h)
        Box(Modifier.size(w, h), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.size(size.width, size.height).graphicsLayer { alpha = if (front) 1f else 0.72f }.clip(shape).background(Palette.Card)
                    .then(if (front) Modifier.border(3.dp, Palette.Text, shape) else Modifier).clickable(enabled = !front) { PlayNextUi.goTo(i) }
                    .testTag(if (front) "playnext-poster" else "playnext-poster-$i"),
            ) {
                // Inside its own edge, so the ring never crosses the picture's.
                Box(Modifier.fillMaxSize().padding(if (front) 3.dp else 0.dp).clip(RoundedCornerShape(if (front) 23.dp else 22.dp))) {
                    GameCover(game, w, only = kept)
                }
            }
        }
        Text(
            game.title, color = if (front) Palette.Text else Palette.Muted, fontSize = if (front) 20.sp else 15.sp, lineHeight = if (front) 24.sp else 19.sp, fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, style = balanced(),
            modifier = if (front) Modifier.testTag("playnext-title") else Modifier,
        )
        Box(Modifier.fillMaxWidth().height(if (front) 50.dp else 40.dp), contentAlignment = Alignment.TopCenter) {
            Text(
                PlayText.reason(idea), color = if (front) Palette.Text else Palette.Muted, fontSize = if (front) 16.sp else 13.sp, lineHeight = if (front) 22.sp else 18.sp,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, style = balanced(),
            )
        }
    }
}
