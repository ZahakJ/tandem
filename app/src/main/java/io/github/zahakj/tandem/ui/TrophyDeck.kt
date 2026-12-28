package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.ShelfTab
import io.github.zahakj.tandem.data.TrophyShelf
import io.github.zahakj.tandem.ui.TrophiesUi.Zone

/*
 * The trophies of the game in view as a list: what is closest, all, what can be missed, what is earned. The one in view
 * is open, with everything that is known of it. On the other screen of two, or beside the cabinet on one.
 */

/** The other screen. */
@Composable
fun TrophiesDeck(modifier: Modifier = Modifier) {
    if (ToolChange.inTool) { ToolChangeDeck(modifier); return }
    Box(modifier) { DeckList(Modifier.fillMaxSize()); ToolMenuCard(TrophiesUi.MENU, page = false) }
}

@Composable
private fun DeckList(modifier: Modifier) {
    Column(modifier.background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 12.dp).testTag("trophies-deck"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TrophyDeckBody(Modifier.fillMaxWidth().weight(1f), compact = false)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { KeyHintBar { TrophyHints() } }
    }
}

@Composable
internal fun TrophyDeckBody(modifier: Modifier, compact: Boolean) {
    if (!TrophyFeats.ready) { Box(modifier); return }
    if (TrophiesUi.accounts) { TrophyMoreList(modifier, compact); return }
    BoxWithConstraints(modifier) {
        CompositionLocalProvider(LocalSlimRows provides (maxWidth / LocalDensity.current.fontScale < 310.dp)) {
            if (TrophiesUi.layout == TrophyLayout.Closest && TrophiesUi.zone != Zone.List) NextClosest(Modifier.fillMaxSize(), compact) else ShelfList(Modifier.fillMaxSize(), compact)
        }
    }
}

/** The list is too slim for a name and its note side by side (one screen at 4:3): the note stands under the name instead. */
private val LocalSlimRows = compositionLocalOf { false }

/** The buttons, for where the highlight is. */
@Composable
internal fun RowScope.TrophyHints() {
    if (toolMenuHints(TrophiesUi.MENU)) return
    val shelf = TrophiesUi.shelf
    if (TrophiesUi.accounts) ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
    else {
        if (TrophiesUi.zone == Zone.Main) ButtonHint("A", Tx.s(R.string.home_view_list), Palette.Mint)
        if (TrophiesUi.zone == Zone.Reach) ButtonHint("A", Tx.s(R.string.trophies_hint_shelf), Palette.Mint)
        if (shelf?.game != null) ButtonHint("X", Tx.s(R.string.apps_upnext_play), Palette.Sky)
        ButtonHint("Y", Tx.s(R.string.trophies_more), Palette.Butter)
    }
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

/** A game's list as it is at one moment. */
private class ShelfView(val s: TrophyShelf, val tab: ShelfTab, val list: List<Feat>, val feat: Feat?)

/** Games passed by quicker than this keep the list still: it is that of the game the highlight stops on. */
private const val PASSING_MS = 260L
private const val REST_MS = 140L

/** A list filled to the last row. */
private const val ALL_ROWS = Int.MAX_VALUE

/** The rows a list that is made ready gets first; the rest a frame later. */
private const val FIRST_ROWS = 3

private const val NO_LIST = -1

/** Which list each of the three places has, and how much of it stands. */
private class Lists(at: Int) {
    val of = List(3) { n -> mutableIntStateOf(if (at.mod(3) == n) at else NO_LIST) }
    val rows = List(3) { mutableIntStateOf(ALL_ROWS) }
    /** The one that shows while the one asked for isn't ready. */
    var front by mutableIntStateOf(at)
    var last: ShelfView? = null
    fun ready(i: Int) = of[i.mod(3)].intValue == i && rows[i.mod(3)].intValue == ALL_ROWS
}

@Composable
private fun ShelfList(modifier: Modifier, compact: Boolean) {
    val live = ShelfView(TrophiesUi.shelf ?: return, TrophiesUi.tab, TrophiesUi.list, TrophiesUi.feat)
    val data = TrophyFeats.cabinet
    val at = data.shelves.indexOfFirst { it.key == live.s.key }.coerceAtLeast(0)
    // The lists of the games before and after it are made ready while nothing else happens, a part in each frame, so a
    // press only puts one in the place of another. One that isn't ready comes two frames after its shelf, so one press never
    // fills both together. The name above the list and its rows always change as one: never a game's name over another's trophies.
    val lists = remember(data) { Lists(at) }
    val came = remember { longArrayOf(0L) }
    // On two screens it comes in the frame after its shelf: both screens are drawn by one thread, and the two changes together
    // are more than a frame holds. On one screen they are one drawing, and change as one.
    val alone = ScreenRoles.alone
    val ahead = TrophiesUi.layout == TrophyLayout.Cabinet && TrophiesUi.zone == Zone.Main
    LaunchedEffect(live.s.key, data, ahead) {
        val now = android.os.SystemClock.uptimeMillis()
        val passing = now - came[0] < PASSING_MS
        came[0] = now
        if (!lists.ready(at)) { if (passing) kotlinx.coroutines.delay(REST_MS) else repeat(2) { withFrameNanos { } } }
        else if (!alone) withFrameNanos { }
        lists.of[at.mod(3)].intValue = at; lists.rows[at.mod(3)].intValue = ALL_ROWS; lists.front = at
        if (!ahead) return@LaunchedEffect
        repeat(8) { withFrameNanos { } } // The shelves' own first.
        for (i in nearest(at, data.shelves.size, 1)) if (!lists.ready(i)) {
            val n = i.mod(3)
            lists.of[n].intValue = i
            for (rows in listOf(0, FIRST_ROWS, ALL_ROWS)) { lists.rows[n].intValue = rows; repeat(2) { withFrameNanos { } } }
        }
    }
    val shown = if (alone && lists.ready(at)) at else lists.front
    val view = if (shown == at) live else lists.last ?: live
    SideEffect { lists.last = view }
    Box(modifier) {
        for (n in 0..2) androidx.compose.runtime.key(n) {
            val here = shown.mod(3) == n
            val v = if (here) view else data.shelves.getOrNull(lists.of[n].intValue)?.let(::viewOf)
            // The same list as long as it is the same tab: its rows then stay as they are.
            if (v != null) ShelfRows(v.s, v.tab, remember(v.s, v.tab) { v.list }, v.feat, if (here) ALL_ROWS else lists.rows[n].intValue, Modifier.placedAt(if (here) 0.dp else null).then(if (here) Modifier else Modifier.clearAndSetSemantics { }).fillMaxSize(), compact)
        }
    }
}

/** A game's list as it will be when its shelf comes into view. */
private fun viewOf(s: TrophyShelf): ShelfView {
    val f = s.feats.getOrNull(TrophiesUi.cursor(s))
    val tab = TrophiesUi.tabFor(s, f)
    return ShelfView(s, tab, s.tab(tab), f)
}

@Composable
private fun ShelfRows(s: TrophyShelf, tab: ShelfTab, list: List<Feat>, feat: Feat?, rows: Int, modifier: Modifier, compact: Boolean) {
    val inList = TrophiesUi.zone == Zone.List
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val w = if (compact) 56.dp else 72.dp
            ShelfCover(s, w, Modifier.size(w, w * 0.72f).clip(rounded((Themes.live.corner * 0.5f).dp)))
            Column(Modifier.weight(1f)) {
                FitText(s.title, LocalTextStyle.current.forNames().copy(fontSize = if (compact) 16.sp else 19.sp, lineHeight = if (compact) 21.sp else 25.sp, fontWeight = FontWeight.ExtraBold), color = Palette.Text, minScale = 0.74f)
                ShelfLine(s, if (compact) 12 else 14)
            }
        }
        // The buttons that change it stand at its ends, as in Make it yours; on one screen there is no room beside the words.
        val sides = !compact && s.tabs.size > 1
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sides) ButtonHint("L1", "", Palette.Lavender)
            Tabs(s.tabs, tab, inList, compact, Modifier.weight(1f))
            if (sides) ButtonHint("R1", "", Palette.Lavender)
        }
        val at = list.indexOfFirst { it.key == feat?.key }
        val gap = if (compact) 6.dp else 8.dp
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (list.isEmpty()) Text(TrophyText.none(tab), color = Palette.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, style = balanced(), modifier = Modifier.align(Alignment.Center).padding(horizontal = 20.dp).testTag("trophies-list-none"))
            // Another game or tab is another list, from its own place, not a long way scrolled. The rows are filled again,
            // not built again.
            val own = rememberLazyListState((at - 1).coerceAtLeast(0))
            val of = remember { arrayOf<Any>(s.key, tab) }
            SideEffect { if (of[0] != s.key || of[1] != tab) { of[0] = s.key; of[1] = tab; own.requestScrollToItem((at - 1).coerceAtLeast(0)) } }
            LaunchedEffect(s.key, tab, feat?.key, list.size) { if (at >= 0) { withFrameNanos { }; own.follow(at) } }
            LazyColumn(Modifier.fillMaxSize().fadingEdges(own).testTag("trophies-list"), own, contentPadding = PaddingValues(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
                // By place, not by trophy: another game fills the rows that stand here. Keyed by trophy, every one of
                // them was built again inside one frame (11 ms of its 16), at each game.
                itemsIndexed(if (rows < list.size) list.subList(0, minOf(list.size.toLong(), (at - 1).coerceAtLeast(0) + rows.toLong()).toInt()) else list, key = { i, _ -> i }) { i, f -> FeatRow(f, i == at, inList, compact) { TrophiesUi.pickRow(f) } }
            }
        }
    }
}

/** Moves as little as it must for row [i] to be whole, with a bit of the next one: that there is more shows. */
private suspend fun androidx.compose.foundation.lazy.LazyListState.follow(i: Int) {
    val info = layoutInfo
    val seen = info.visibleItemsInfo
    val it = seen.firstOrNull { v -> v.index == i }
    val room = info.viewportEndOffset - info.viewportStartOffset
    val margin = room / 7
    val by = when {
        it == null -> { scrollToItem((i - 1).coerceAtLeast(0)); return }
        it.offset < info.viewportStartOffset + margin -> it.offset - info.viewportStartOffset - margin
        it.offset + it.size > info.viewportEndOffset - margin -> it.offset + it.size - info.viewportEndOffset + margin
        else -> return
    }
    if (Motion.still) scroll { scrollBy(by.toFloat()) } else scroll { var had = 0f; androidx.compose.animation.core.animate(0f, by.toFloat(), animationSpec = Motion.timed(140, 0, Motion.Prompt)) { v, _ -> scrollBy(v - had); had = v } }
}

/** What the list shows. The one in use is filled; while the highlight is in the list the row says it can be changed. */
@Composable
private fun Tabs(tabs: List<ShelfTab>, tab: ShelfTab, lit: Boolean, compact: Boolean, modifier: Modifier) {
    val outer = rounded(12.dp)
    Row(
        modifier.height(if (compact) 34.dp else 40.dp).background(Palette.Card, outer).border(1.5.dp, if (lit) Palette.Text.copy(alpha = 0.35f) else Color.Transparent, outer).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (t in tabs) {
            val words = TrophyText.tab(t)
            Box(
                // Room by the length of the words, so a long one isn't squeezed beside a short one with room to spare.
                Modifier.weight(words.length + 5f).fillMaxHeight().clip(rounded(9.dp)).background(if (t == tab) Palette.Butter else Color.Transparent).plainTap { TrophiesUi.pickTab(t) }.padding(horizontal = 4.dp).testTag("trophies-tab-${t.name}"),
                contentAlignment = Alignment.Center,
            ) { FitText(words, androidx.compose.material3.MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = if (t == tab) badgeInk(Palette.Butter, Themes.live) else Palette.Text.copy(alpha = 0.8f), minScale = 0.52f) }
        }
    }
}

/** A trophy in the list. [open]: the one in view, with all of its words and what is known of it. */
@Composable
internal fun FeatRow(f: Feat, open: Boolean, lit: Boolean, compact: Boolean, home: String? = null, tap: () -> Unit) {
    val shape = rounded((Themes.live.corner * 0.75f).dp)
    val ground = if (open) Palette.CardHigh else Palette.Card
    val muted = if (open) Contrast.readable(Palette.Muted, ground, Palette.Text) else Palette.Muted
    val gold = Contrast.readable(Palette.Butter, ground, Palette.Text)
    val warn = Contrast.readable(Palette.Peach, ground, Palette.Text)
    val missable = f.missable && !f.earned
    val note = if (missable) Tx.s(R.string.trophies_view_missable) else TrophyText.right(f)
    val noteInk = if (missable) warn else if (f.earned) muted else gold
    val under = !open && note.isNotBlank() && LocalSlimRows.current
    val detail = if (under) "" else TrophyText.detail(f)
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (compact) 46.dp else 54.dp).clip(shape).background(ground)
            .border(2.dp, if (open) chosenInk.copy(alpha = if (lit) 1f else 0.55f) else Color.Transparent, shape)
            .plainTap(tap).padding(horizontal = 12.dp, vertical = if (open) 10.dp else 7.dp).testTag(if (open) "trophies-open" else "trophies-row"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Medal(f, if (open) (if (compact) 46.dp else 58.dp) else if (compact) 30.dp else 38.dp, 0.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                TrophyText.title(f), color = Palette.Text, fontSize = if (open && !compact) 17.sp else if (compact) 14.sp else 15.sp, lineHeight = if (open && !compact) 22.sp else 19.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = if (open) 2 else 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames(), modifier = if (open) Modifier.testTag("trophies-title") else Modifier,
            )
            if (detail.isNotBlank()) Text(detail, color = muted, fontSize = if (compact) 12.sp else 13.sp, lineHeight = if (compact) 16.sp else 17.sp, fontWeight = FontWeight.SemiBold, maxLines = if (open) 4 else 2, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
            if (home != null) Text(home, color = muted, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
            if (open) {
                val facts = TrophyText.facts(f)
                if (facts.isNotEmpty()) Facts(facts, gold, Modifier.padding(top = 2.dp).testTag("trophies-facts"))
                if (missable) Text(note, color = warn, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
            if (under) Text(note, color = noteInk, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // At the end of the row, in room of its own: the words beside it end before it.
        if (!open && !under) {
            if (note.isNotBlank()) Text(note, color = noteInk, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.widthIn(max = if (compact) 84.dp else 130.dp))
        }
    }
}

/** What is known of a trophy, as many to a line as go in whole: a line never ends on the dot between two. */
@Composable
private fun Facts(facts: List<String>, ink: Color, modifier: Modifier) {
    val style = LocalTextStyle.current.merge(TextStyle(color = ink, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold))
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val room = constraints.maxWidth
        val lines = remember(facts, style, room) {
            val out = mutableListOf(listOf(facts.first()))
            for (x in facts.drop(1)) if (measurer.measure(TrophyText.line(out.last() + x), style, maxLines = 1).size.width <= room) out[out.lastIndex] = out.last() + x else out += listOf(x)
            out.joinToString("\n") { TrophyText.line(it) }
        }
        Text(lines, style = style, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}
