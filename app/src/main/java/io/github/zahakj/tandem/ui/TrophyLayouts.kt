package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Feat
import kotlinx.coroutines.delay


/*
 * The two other layouts of Trophies. Closest: the one nearest to earned, large before its game's art, with the next
 * closest of the other games in the list. Latest: what was earned, the newest first, going back in time.
 */

/** Closest. */
@Composable
internal fun ClosestPage(single: Boolean) {
    val f = TrophiesUi.line.getOrNull(TrophiesUi.lineAt)
    if (f == null) { Nothing(single); return }
    val side = if (single) 16.dp else 48.dp
    BoxWithConstraints(Modifier.fillMaxSize().testTag("trophies-closest")) {
        val small = maxWidth < 440.dp || maxHeight < 380.dp
        val medal = if (single) (maxWidth * 0.32f).coerceIn(88.dp, 132.dp) else 212.dp
        if (!single) ClosestGround(f, false)
        TrophyHead(TrophyFeats.cabinet, Modifier.padding(start = side, end = side, top = if (single) 16.dp else 20.dp).height(28.dp))
        val words: @Composable (Modifier) -> Unit = { m -> ClosestWords(f, small, single, m) }
        if (single) Column(Modifier.fillMaxSize().padding(start = side, end = side, top = 52.dp), verticalArrangement = Arrangement.SpaceEvenly) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { BigMedal(f, medal, Modifier.padding(end = 8.dp)) }
            words(Modifier.fillMaxWidth())
        } else Row(Modifier.fillMaxSize().padding(start = side, end = 72.dp, top = 48.dp, bottom = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            words(Modifier.weight(1f))
            BigMedal(f, medal, Modifier)
        }
    }
}

/** The longest the art of the game before waits for the next. */
private const val ART_WAIT_MS = 1500L

/** [g]'s art over the whole place. The one before it stays until the new one is in: never a dark screen between two. */
@Composable
private fun HeldArt(g: Game?) {
    if (g == null) return
    val arts = remember { mutableStateListOf(g) }
    var whole by remember { mutableStateOf<String?>(null) }
    if (arts.last().key != g.key) SideEffect {
        // Passed by before it was in: it never shows.
        if (arts.size > 1) arts.removeAt(arts.lastIndex)
        if (arts.last().key != g.key) arts.add(g)
    }
    LaunchedEffect(whole, g.key) {
        if (whole != g.key) return@LaunchedEffect
        if (!Motion.still) delay(320)
        while (arts.size > 1) arts.removeAt(0)
    }
    // A picture that can't be read never says it is in: the art of another game still doesn't stay behind this one's.
    LaunchedEffect(g.key) { delay(ART_WAIT_MS); whole = g.key }
    for (a in arts) key(a.key) { HeroArt(a, Modifier.fillMaxSize(), video = false, onShown = { whole = a.key }) }
}

/** The game's art under the page's own ground, which comes in from the side the words are on and from below; the art stays open behind the trophy. */
@Composable
internal fun ClosestGround(f: Feat, single: Boolean) {
    val g = TrophiesUi.shelfOf(f)?.game?.let { TrophiesUi.game }
    HeldArt(g)
    val rtl = isRtl
    val deep = Palette.NightDeep
    val light = TrophyText.metal(f).first
    // Paper over the foot of a dark picture is a gray band. Nothing is written there on two screens, so the art keeps it.
    val foot = if (single) 0.94f else if (Themes.live.text.luminance() < 0.5f) 0f else 0.85f
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val from = if (rtl) size.width else 0f
            fun at(x: Float) = if (rtl) size.width * (1 - x) else size.width * x
            val across = if (single) Brush.horizontalGradient(0f to deep.copy(alpha = 0.9f), 0.42f to deep.copy(alpha = 0.35f), 0.62f to deep.copy(alpha = 0.72f), 1f to deep.copy(alpha = 0.86f), startX = from, endX = size.width - from)
            else Brush.horizontalGradient(0f to deep, 0.42f to deep.copy(alpha = 0.82f), 0.8f to deep.copy(alpha = 0.18f), 1f to deep.copy(alpha = 0.3f), startX = from, endX = size.width - from)
            val up = Brush.verticalGradient(0f to deep.copy(alpha = 0.94f), 0.13f to deep.copy(alpha = 0.86f), 0.34f to deep.copy(alpha = 0f), (if (single) 0.4f else 0.7f) to deep.copy(alpha = 0f), 1f to deep.copy(alpha = foot))
            val glow = Brush.radialGradient(listOf(light.copy(alpha = 0.34f), light.copy(alpha = 0f)), Offset(at(if (single) 0.43f else 0.76f), size.height * (if (single) 0.3f else 0.47f)), size.minDimension * (if (single) 0.42f else 0.6f))
            onDrawBehind { drawRect(across); drawRect(up); drawRect(glow) }
        },
    )
}

/** The trophy by itself. What is behind it is its game's art, so its frame stands on a plate of the page's own ground. */
@Composable
private fun BigMedal(f: Feat, size: Dp, modifier: Modifier) {
    val mat = size * 0.05f
    Box(modifier.size(size + mat * 2).background(Palette.NightDeep.copy(alpha = 0.62f), rounded(((size + mat * 2).value * medalLook.round).dp)), contentAlignment = Alignment.Center) { Medal(f, size, 1.dp) }
}

@Composable
private fun ClosestWords(f: Feat, small: Boolean, single: Boolean, modifier: Modifier) {
    val light = medalLook.fill(TrophyText.metal(f))
    val gold = Palette.textOn(Palette.Butter)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (small) 4.dp else 7.dp)) {
        Text(Tx.s(if (TrophyFeats.cabinet.reach.any { it.key == f.key }) R.string.trophies_near else R.string.trophies_view_closest), color = gold, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.testTag("trophies-kicker"))
        val title = TrophyText.title(f)
        val size = if (small) (if (title.length > 16) 20 else 24) else if (title.length > 26) 32 else if (title.length > 15) 38 else 46
        Text(title, color = Palette.Text, fontSize = size.sp, lineHeight = (size * 1.2f).sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis, style = balanced().forNames(), modifier = Modifier.testTag("trophies-title-big"))
        TrophyText.detail(f).takeIf { it.isNotBlank() }?.let { Text(it, color = Palette.Text.copy(alpha = 0.94f), fontSize = if (small) 14.sp else 18.sp, lineHeight = if (small) 19.sp else 25.sp, fontWeight = FontWeight.Bold, maxLines = if (small) 2 else 3, overflow = TextOverflow.Ellipsis, style = balanced().forNames()) }
        Spacer(Modifier.height(if (small) 2.dp else 6.dp))
        val s = TrophiesUi.shelfOf(f)
        if (s != null && f.game != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ShelfCover(s, 44.dp, Modifier.size(44.dp, 32.dp).clip(rounded((Themes.live.corner * 0.35f).dp)))
                Text(s.title, color = Palette.Text, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames(), modifier = Modifier.weight(1f, fill = false))
            }
        }
        // How far its game is (neither service says how far one achievement is), or for one of Tandem's how far that is.
        val far = f.progress
        Box(Modifier.width(if (small) 180.dp else 300.dp).padding(top = 2.dp).height(6.dp).clip(rounded(3.dp)).background(Palette.Text.copy(alpha = 0.22f))) { Box(Modifier.fillMaxWidth(far.coerceIn(0.02f, 1f)).fillMaxHeight().background(light)) }
        val facts = listOfNotNull(if (f.game != null) s?.let { TrophyText.count(it) } else null) + TrophyText.facts(f) + listOfNotNull(if (f.missable) Tx.s(R.string.trophies_view_missable) else null)
        Text(TrophyText.line(if (single) facts.take(2) else facts), color = gold, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("trophies-far"))
    }
}

/** The next closest, in place of one game's list: every other game's nearest, on from the one that stands large. */
@Composable
internal fun NextClosest(modifier: Modifier, compact: Boolean) {
    val at = TrophiesUi.lineAt
    val line = TrophiesUi.line
    val rest = remember(line, at) { line.drop(at + 1) + line.take(at) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Tx.s(R.string.trophies_next_closest), color = Palette.Text, fontSize = if (compact) 16.sp else 19.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(Tx.s(R.string.trophies_any_game), color = Palette.Muted, fontSize = 13.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        val state = rememberLazyListState()
        LaunchedEffect(at) { state.scrollToItem(0) }
        LazyColumn(Modifier.fillMaxWidth().weight(1f).fadingEdges(state).testTag("trophies-next"), state, contentPadding = PaddingValues(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)) {
            items(rest, key = { it.key }) { f -> FeatRow(f, open = false, lit = false, compact = compact, home = f.gameTitle.ifBlank { null }) { TrophiesUi.pickLine(line.indexOf(f)) } }
        }
    }
}

/** Latest: a card for each, its day above it. */
@Composable
internal fun LatestPage(single: Boolean) {
    val line = TrophiesUi.line
    if (line.isEmpty()) return Nothing(single)
    val at = TrophiesUi.lineAt
    val side = if (single) 16.dp else 28.dp
    val week = remember(line) { line.count { it.earnedAt >= System.currentTimeMillis() - 7 * 86_400_000L } }
    Column(Modifier.fillMaxSize().padding(top = if (single) 16.dp else 20.dp, bottom = if (single) 0.dp else 20.dp).testTag("trophies-latest"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = side).height(28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TrophyHead(TrophyFeats.cabinet, Modifier.weight(1f), short = single)
            if (week > 0) Text(Tx.p(R.plurals.trophies_this_week, week, week), color = Palette.textOn(Palette.Butter), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        // On past the page's margins to the screen's own edge: a card leaves over it, not cut short of it.
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val wide = ((maxWidth - side * 2) * (if (single) 0.5f else 0.27f)).coerceIn(150.dp, 240.dp)
            val slim = wide * 0.72f
            val state = rememberLazyListState((at - 1).coerceAtLeast(0))
            val step = with(LocalDensity.current) { (slim * 0.55f).roundToPx() }
            // The one in view keeps its place near the start, with a piece of the one before it: there is more both ways.
            LaunchedEffect(at) { if (Motion.still) state.scrollToItem(at, if (at == 0) 0 else -step) else state.animateScrollToItem(at, if (at == 0) 0 else -step) }
            LazyRow(Modifier.fillMaxSize().fadingEdges(state, horizontal = true, length = 32.dp).testTag("trophies-days"), state, contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(line, key = { _, f -> f.key }) { i, f -> DayCard(f, i == at, Modifier.width(if (i == at) wide else slim).fillMaxHeight()) { TrophiesUi.pickLine(i) } }
            }
        }
    }
}

@Composable
private fun DayCard(f: Feat, here: Boolean, modifier: Modifier, tap: () -> Unit) {
    val shape = rounded(Themes.live.corner.dp)
    val light = TrophyText.metal(f).first
    val card = if (here) Palette.CardHigh else Palette.Card
    Column(
        modifier.clip(shape).background(card)
            .drawWithCache { val b = Brush.radialGradient(listOf(lerp(card, light, if (here) 0.34f else 0.14f), card.copy(alpha = 0f)), Offset(size.width / 2, size.height * 0.36f), size.width * 0.7f); onDrawBehind { drawRect(b) } }
            .border(2.dp, if (here) chosenInk else Color.Transparent, shape).plainTap(tap).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (java.time.LocalDate.now() == java.time.Instant.ofEpochMilli(f.earnedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()) Tx.s(R.string.apps_journal_today) else Dates.main(f.earnedAt, DateKind.Added), color = if (here) Palette.textOn(Palette.Butter) else Palette.Muted, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Medal(f, minOf(maxWidth * (if (here) 0.62f else 0.54f), maxHeight * 0.8f), 0.dp) }
        Text(f.title, color = Palette.Text, fontSize = if (here) 18.sp else 14.sp, lineHeight = if (here) 23.sp else 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = balanced().forNames())
        if (here && f.detail.isNotBlank()) Text(f.detail, color = Palette.Muted, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = balanced().forNames())
        Spacer(Modifier.height(12.dp))
        TrophiesUi.shelfOf(f)?.let { s ->
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // On a card too slim for both the game's name goes before its cover.
                val cover = maxWidth >= 110.dp
                Row(Modifier.fillMaxWidth().height(27.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (cover) ShelfCover(s, 36.dp, Modifier.size(36.dp, 27.dp).clip(rounded((Themes.live.corner * 0.35f).dp)))
                    Box(Modifier.weight(1f), contentAlignment = if (cover) Alignment.CenterStart else Alignment.Center) { FitText(s.title, LocalTextStyle.current.forNames().copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold), color = Palette.Text.copy(alpha = 0.86f), minScale = 0.8f) }
                }
            }
        }
    }
}

/** Nothing for this layout, though the cabinet has shelves: all earned in Closest, none yet in Latest. */
@Composable
private fun Nothing(single: Boolean) {
    Box(Modifier.fillMaxSize().padding(horizontal = if (single) 16.dp else 28.dp, vertical = if (single) 16.dp else 20.dp)) {
        TrophyHead(TrophyFeats.cabinet)
        Text(Tx.s(if (TrophiesUi.layout == TrophyLayout.Latest) R.string.trophies_none_earned else R.string.trophies_none_locked), color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, style = balanced(), modifier = Modifier.align(Alignment.Center).testTag("trophies-none"))
    }
}
