package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.JournalDay
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

/*
 * The Journal's two other layouts. The day: one day large over the picture of the game played most, with what happened
 * in it in order (sittings, pictures taken, trophies earned) and the calendar beside it. Days played: only the days with
 * play or a note, the newest first, each a card.
 */

/** What stands along the bottom of the day, in the order it happened. */
private sealed interface Mark {
    class Sitting(val s: PlaySession) : Mark
    class Picture(val shot: Shot) : Mark
    class Trophy(val feat: Feat) : Mark
}

private fun dayMarks(date: LocalDate, d: JournalDay?, room: Int): Pair<List<Mark>, Int> {
    val zone = JournalData.zone
    val marks = ArrayList<Pair<Long, Mark>>()
    d?.sessions?.forEach { marks += it.s to Mark.Sitting(it) }
    JournalData.pictures[date]?.forEach { marks += it.time to Mark.Picture(it) }
    // A trophy with a day but no hour stands after the day's play.
    JournalData.earned(date).forEach { f -> marks += f.earnedAt.coerceAtLeast(date.atStartOfDay(zone).toInstant().toEpochMilli()) to Mark.Trophy(f) }
    return JournalDays.trail(marks, room)
}

/** One day over its game's picture: its date, what it held, and what happened in order. */
@Composable
internal fun DayLarge(modifier: Modifier = Modifier, narrow: Boolean = false) {
    val ctx = LocalContext.current
    val date = JournalUi.day
    val d = JournalUi.today
    val on = JournalUi.item as? DayItem.Sitting
    val main = (on?.s?.k ?: d?.main)?.let { JournalData.game(it) }
    val ink = tone(main?.let { CoverColors.of(ctx, it) })
    val longest = remember(date, JournalData.days) { JournalDays.longestThisWeek(date, JournalData.days, JournalData.today, JournalData.first) }
    Box(modifier) {
        DayPicture(main, ink)
        val side = if (narrow) 24.dp else 44.dp
        JournalName(Modifier.padding(start = side, top = 22.dp, end = side))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = side, end = side, bottom = if (narrow) 18.dp else 34.dp)) {
            Text(JournalText.short(date), Modifier.testTag("journal-kicker"), color = Palette.Peach, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (Themes.live.dark) LitTitle(JournalText.weekday(date), ink, "journal-title", if (narrow) 38.sp else 56.sp)
            else DeepTitle(JournalText.weekday(date), inkOnPaper(ink, Contrast.over(Palette.NightDeep.copy(alpha = LightShade), Color.Black)), if (narrow) 38.sp else 56.sp)
            Text(
                JournalText.day(d) + (if (longest) "  " + Tx.s(R.string.journal_day_longest) else ""), Modifier.padding(top = 2.dp).testTag("journal-day-sum"), color = Palette.Text, fontSize = if (narrow) 16.sp else 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = if (Themes.live.dark) LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), 10f)) else LocalTextStyle.current,
            )
            Trail(date, d, on?.s, narrow, Modifier.padding(top = if (narrow) 14.dp else 22.dp).height(if (narrow) 104.dp else 142.dp))
        }
    }
}

/**
 * The picture behind a day: its game's, or a soft light on a day without one. The last day's stays until the new one
 * is there, so going from day to day never shows an empty screen; the days around this one are made ready meanwhile.
 */
@Composable
private fun DayPicture(main: Game?, ink: Color) {
    val ctx = LocalContext.current.applicationContext
    val strict = LocalScreenSlot.current == ScreenSlot.Bottom
    var room by remember { mutableStateOf(IntSize.Zero) }
    val stack = remember { mutableStateListOf<Game>().apply { main?.let(::add) } }
    // The light is under the first picture after a day without one.
    var lit by remember { mutableStateOf(main == null) }
    // The games whose picture is there.
    val shown = remember { mutableStateListOf<String>() }
    val ready = main != null && main.key in shown
    val games = if (main == null) emptyList() else stack.filter { it.key != main.key }.takeLast(2) + main
    SideEffect { if (stack.toList() != games) { stack.clear(); stack.addAll(games) }; if (main == null) { lit = true; shown.clear() } }
    LaunchedEffect(main?.key, ready) {
        if (main == null || !ready) return@LaunchedEffect
        // Past the picture's own fade-in, nothing under it shows.
        delay(PictureIn)
        lit = false
        stack.removeAll { it.key != main.key }
        shown.removeAll { it != main.key }
    }
    val date = JournalUi.day
    LaunchedEffect(date, room, strict) {
        if (room == IntSize.Zero) return@LaunchedEffect
        // Not for the days a held D-pad runs over.
        delay(90)
        val near = listOf(date.minusDays(1), date.plusDays(1), date.minusDays(7), date.plusDays(7)).mapNotNull { JournalData.days[it]?.main?.let(JournalData::game) }.distinctBy { it.key }.filter { it.key != main?.key }
        if (near.isNotEmpty()) withContext(Dispatchers.Default) { warmArt(ctx, near, room, strict) }
    }
    Box(Modifier.fillMaxSize().onSizeChanged { room = it }) {
        if (main == null || lit) Box(Modifier.fillMaxSize().trophyLight(ink, Palette.NightDeep, 120.dp, own = true, rtl = isRtl))
        for (g in games) key(g.key) { HeroArt(g, Modifier.fillMaxSize(), video = false, onShown = { if (g.key !in shown) shown += g.key }) }
        if (main != null) Box(Modifier.fillMaxSize().dayShade(Palette.NightDeep, isRtl, light = !Themes.live.dark))
    }
}

/** A little longer than a picture, or the colour standing in for a slow one, takes to fade in (HeroArt), in ms. */
private const val PictureIn = 340L

/**
 * The tone a page's title ends in: the cover's own hue, as bright as it goes and well coloured, so it reads on a
 * dark cover as on a pale one. A cover with no colour to speak of, or no cover, gives [none].
 */
internal fun tone(cover: Color?, none: Color = Palette.Peach): Color {
    if (cover == null) return none
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(cover.toArgb(), hsv)
    if (hsv[1] < 0.12f) return none
    hsv[1] = hsv[1].coerceIn(0.5f, 0.72f)
    hsv[2] = 1f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** How much of a light look's ground lies over a day's picture where its words begin. */
private const val LightShade = 0.88f

/** [ink] on a light look's ground: the same hue, as deep as it takes to stand out from [on]. A dark look's stays as it is. */
internal fun inkOnPaper(ink: Color, on: Color, min: Float = Contrast.LARGE): Color {
    if (Themes.live.dark || Contrast.ratio(ink.copy(alpha = 1f), on) >= min) return ink
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(ink.toArgb(), hsv)
    hsv[1] = maxOf(hsv[1], 0.68f)
    while (hsv[2] > 0.05f) {
        hsv[2] -= 0.04f
        val c = Color(android.graphics.Color.HSVToColor(hsv))
        if (Contrast.ratio(c, on) >= min) return c
    }
    return Palette.Text
}

/** A page's title on a light look: the same letters as [LitTitle]'s, printed deep in the cover's hue and not lit. */
@Composable
private fun DeepTitle(text: String, ink: Color, size: TextUnit) = Text(
    text, Modifier.testTag("journal-title"), color = ink, fontSize = size, lineHeight = size * 1.12f, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 2, overflow = TextOverflow.Ellipsis,
    style = balanced().forNames(),
)

/** The shade over a day's picture: deep on the side the words begin, and along the bottom under the trail. Dark words on a [light] look need more of it. */
internal fun Modifier.dayShade(deep: Color, rtl: Boolean, light: Boolean = false): Modifier = drawWithCache {
    val dark = deep.copy(alpha = if (light) LightShade else 0.8f)
    val mid = dark.copy(alpha = if (light) 0.62f else 0.4f)
    val side = Brush.horizontalGradient(if (rtl) listOf(Color.Transparent, mid, dark) else listOf(dark, mid, Color.Transparent), endX = size.width * 0.86f)
    // On a light look it covers the trail from its top, for the dark count after it.
    val foot = if (light) Brush.verticalGradient(0.42f to Color.Transparent, 0.68f to deep.copy(alpha = 0.78f), 1f to deep.copy(alpha = 0.95f))
        else Brush.verticalGradient(0.5f to Color.Transparent, 0.8f to deep.copy(alpha = 0.72f), 1f to deep.copy(alpha = 0.94f))
    val head = Brush.verticalGradient(0f to deep.copy(alpha = 0.6f), 0.24f to Color.Transparent)
    onDrawBehind { drawRect(side); drawRect(foot); drawRect(head) }
}

/**
 * A game as a small wide picture: its wide art, a screenshot or its cover, cropped to the place, with none of a
 * tile's marks on it. A game with no picture, or no longer in the library, is drawn as a session's cover is.
 */
@Composable
internal fun DayArt(key: String) {
    val g = JournalData.game(key)
    val meta = g?.meta
    val file = remember(key, meta) { g?.let { game -> Libraries.of(game)?.let { it.hero(game) ?: it.screenshot(game) ?: it.box(game) } } }
    // Asked for as the big picture is: one already there is drawn at once.
    if (file != null) AsyncImage(rememberSizedRequest(file, with(LocalDensity.current) { 158.dp.roundToPx() * 2 }), null, Modifier.fillMaxSize().background(Palette.Card), contentScale = ContentScale.Crop) else SessionArt(key, g)
}

/** The day in order, joined by a line: as many as fit, and how many more. */
@Composable
private fun Trail(date: LocalDate, d: JournalDay?, on: PlaySession?, narrow: Boolean, modifier: Modifier) = BoxWithConstraints(modifier.fillMaxWidth().testTag("journal-trail")) {
    // Room for three: each wide enough for a game's name.
    val least = if (!narrow) 92.dp else if (maxWidth < 360.dp) 62.dp else 76.dp
    val link = if (narrow) 5.dp else 12.dp
    val space = link + 10.dp
    val room = ((maxWidth + space) / (least + space)).toInt().coerceIn(1, 7)
    val pictures = JournalData.pictures
    val feats = TrophyFeats.all
    val zone = JournalData.zone
    val (every, _) = remember(date, d, pictures, feats, zone) { dayMarks(date, d, Int.MAX_VALUE) }
    if (every.isEmpty()) return@BoxWithConstraints
    // A day longer than the screen is wide keeps its sittings, and of the rest what still fits; then the part with the sitting in view.
    val fits = (if (every.size > room) room - 1 else room).coerceAtLeast(1)
    val all = if (every.size <= fits) every else {
        var spare = fits - every.count { it is Mark.Sitting }
        every.filter { it is Mark.Sitting || spare-- > 0 }
    }
    val from = all.indexOfFirst { it is Mark.Sitting && it.s == on }.let { if (it < fits) 0 else it - fits + 1 }
    val marks = all.drop(from).take(fits)
    val more = every.size - marks.size
    val width = ((maxWidth - space * (marks.size - 1) - (if (more > 0) 36.dp else 0.dp)) / marks.size).coerceIn(56.dp, 158.dp)
    val high = maxHeight - 40.dp
    Row(verticalAlignment = Alignment.Top) {
        for ((i, m) in marks.withIndex()) {
            if (i > 0) Box(Modifier.height(high), contentAlignment = Alignment.Center) { Box(Modifier.padding(horizontal = 5.dp).size(link, 3.dp).background(Palette.Text.copy(alpha = 0.45f), RoundedCornerShape(2.dp))) }
            when (m) {
                is Mark.Sitting -> TrailItem(width, high, JournalData.title(m.s.k), if (width < 88.dp) formatPlayLong(m.s.d) else JournalText.sitting(m.s), m.s == on, { JournalUi.tapItem(d?.sessions?.indexOf(m.s) ?: -1) }) { DayArt(m.s.k) }
                is Mark.Picture -> TrailItem(width, high, Tx.s(R.string.journal_picture), Tx.time(java.util.Date(m.shot.time)), false, null) { AsyncImage(m.shot.file, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                is Mark.Trophy -> TrailItem(width, high, m.feat.title, m.feat.gameTitle, false, null) {
                    Box(Modifier.fillMaxSize().background(Palette.Card.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) { Medal(m.feat, minOf(high * 0.72f, 58.dp), 3.dp) }
                }
            }
        }
        if (more > 0) Box(Modifier.width(36.dp).height(high), contentAlignment = Alignment.Center) {
            Text(Tx.s(R.string.journal_trail_more, more), color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
}

@Composable
private fun TrailItem(width: Dp, high: Dp, title: String, line: String, on: Boolean, tap: (() -> Unit)?, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape((Themes.live.corner * 0.6f).dp)
    Column(Modifier.width(width).then(if (tap != null) Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = tap) else Modifier)) {
        Box(Modifier.fillMaxWidth().height(high).then(if (on) Modifier.border(3.dp, chosenInk, shape).padding(5.dp) else Modifier).clip(shape)) { content() }
        FitText(title, LocalTextStyle.current.forNames().copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.ExtraBold), Modifier.padding(top = 5.dp), color = Palette.Text, minScale = 0.85f)
        FitText(line, LocalTextStyle.current.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold), color = Palette.Text.copy(alpha = 0.78f), minScale = 0.7f)
    }
}

/** The calendar beside the large day: the month and its time over it, and the note under it. */
@Composable
internal fun DayCalendar(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MonthLine(Modifier.padding(horizontal = 8.dp))
        JournalCalendar(Modifier.fillMaxWidth().weight(1f), gap = 5.dp)
        val items = JournalUi.items
        val at = if (JournalUi.item.let { it is DayItem.Note || it is DayItem.NoNote }) JournalUi.pick
            else items.indexOfFirst { i -> i is DayItem.Note && (JournalUi.session == null || i.note.sitting == JournalUi.session) }.takeIf { it >= 0 } ?: items.indexOfFirst { it !is DayItem.Sitting }
        // Its place is kept on a day without one, so the calendar never changes size under the highlight.
        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(62.dp)) { if (at >= 0) NoteOfDay(items[at], at, JournalUi.inDay && JournalUi.pick == at) }
    }
}

/** The days with play as cards, the newest first. */
@Composable
internal fun PlayedDays(modifier: Modifier = Modifier, least: Dp = 190.dp) {
    val days = JournalData.played
    val list = rememberLazyListState(days.indexOf(JournalUi.day).coerceAtLeast(0))
    val at = days.indexOf(JournalUi.day)
    val ctx = LocalContext.current
    val density = LocalDensity.current
    // No calendar here to say how large the small covers beside the day's lines are.
    SideEffect { if (JournalCovers.tile == IntSize.Zero) JournalCovers.tile = with(density) { IntSize(96.dp.roundToPx(), 72.dp.roundToPx()) } }
    fun far(to: Int) = kotlin.math.abs(list.firstVisibleItemIndex - to) > 6
    BoxWithConstraints(modifier) {
        val high = maxHeight - 20.dp
        // What a card leaves its cover, and the card as wide as a cover that tall: on a tall screen its sides aren't cut off.
        val tall = high - PlayedWords - with(density) { 21.sp.toDp() }
        val card = (tall / 1.5f + 20.dp).coerceIn(least, least * 1.35f)
        val art = with(density) { IntSize((card - 20.dp).roundToPx(), tall.coerceAtLeast(80.dp).roundToPx()) }
        LaunchedEffect(at) {
            if (at < 0) return@LaunchedEffect
            // The day in view stands first, the ones before it still a card's edge away.
            val lead = -with(density) { (if (at > 0) 34.dp else 0.dp).roundToPx() }
            if (Motion.still) list.scrollToItem(at, lead) else if (!far(at)) list.animateScrollToItem(at, lead)
        }
        // Too far to scroll there: that day stands first in the very frame of the press.
        val was = remember { intArrayOf(at) }
        SideEffect { if (was[0] != at) { was[0] = at; if (at >= 0 && far(at)) list.requestScrollToItem(at, -with(density) { (if (at > 0) 34.dp else 0.dp).roundToPx() }) } }
        // The next cards' covers before they come into view, and those L1 and R1 go to, with the colours of their days' lines.
        LaunchedEffect(at, art, days) {
            val here = days.getOrNull(at)?.let { YearMonth.from(it) } ?: return@LaunchedEffect
            val before = days.indexOfFirst { YearMonth.from(it) < here }
            val after = days.indexOfLast { YearMonth.from(it) > here }.let { l -> if (l < 0) -1 else days.indexOfFirst { YearMonth.from(it) == YearMonth.from(days[l]) } }
            val next = ((at - 3)..(at + 7)) + listOf(before, after).filter { it >= 0 }.flatMap { (it - 1)..(it + 5) }
            for (i in next.distinct()) days.getOrNull(i)?.let { JournalData.days[it] }?.let { d ->
                JournalCovers.of(ctx, d.main ?: return@let, art)
                d.games.take(4).forEach { JournalCovers.of(ctx, it) }
            }
            CoverColors.warm(ctx, next.distinct().mapNotNull { days.getOrNull(it) }.flatMap { JournalData.days[it]?.games.orEmpty() }.distinct().mapNotNull { JournalData.game(it) })
        }
        LazyRow(
            Modifier.fillMaxSize().fadingEdges(list, horizontal = true, dpad = false), list, contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 10.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(days, key = { _, d -> d.toEpochDay() }) { _, d -> PlayedCard(d, d == JournalUi.day, card, art) }
        }
    }
}

/** A card without its cover and the date's line: the room round it, the gaps, and the two lines under the cover. */
private val PlayedWords = 98.dp

@Composable
private fun PlayedCard(date: LocalDate, on: Boolean, width: Dp, art: IntSize) {
    val d = JournalData.days[date]
    val notes = JournalData.notes[date].orEmpty()
    val shape = RoundedCornerShape((Themes.live.corner * 0.9f).dp)
    val lift = animateFloatAsState(if (on) 1f else 0f, Motion.focus(), label = "day-card")
    Column(
        Modifier.graphicsLayer { val s = 1f + 0.02f * lift.value; scaleX = s; scaleY = s }.width(width).fillMaxHeight().clip(shape).background(if (on) Palette.CardHigh else Palette.Card).border(2.5.dp, if (on) chosenInk else Color.Transparent, shape)
            .clickable { JournalUi.tapDay(date) }.padding(10.dp).testTag("journal-played"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FitText(JournalText.brief(date), LocalTextStyle.current.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black), Modifier.weight(1f), color = Palette.Text, minScale = 0.65f)
            if (d != null) Text(formatPlayLong(d.seconds), color = Palette.Mint, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        val games = d?.games.orEmpty()
        Box(Modifier.fillMaxWidth().weight(1f).testTag("journal-played-cover")) {
            if (games.isNotEmpty()) CoverTile(games[0], Modifier.fillMaxSize(), art)
            else Box(Modifier.fillMaxSize().background(Palette.CardHigh.copy(alpha = 0.6f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.Pencil, Palette.Butter, Modifier.size(34.dp)) }
        }
        // The same three places on every card, so the covers stand on one line.
        Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (games.size == 1) Text(JournalData.title(games[0]), color = Palette.Text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
            else if (games.size > 1) {
                for (k in games.drop(1).take(2)) CoverTile(k, Modifier.size(34.dp, 32.dp))
                Text(Tx.p(R.plurals.journal_games, games.size), Modifier.weight(1f), color = Palette.Text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.fillMaxWidth().height(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (JournalUi.noteMarks) notes.firstOrNull()?.let {
                Box(Modifier.size(14.dp)) { GlyphIcon(Glyph.Pencil, Palette.Butter) }
                Text(it.text, color = Palette.Muted, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
            }
        }
    }
}
