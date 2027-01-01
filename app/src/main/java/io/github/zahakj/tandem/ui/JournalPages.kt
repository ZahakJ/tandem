package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.ToolPlans

/*
 * The Journal's pages. The big screen has the span in view: its name, its time in one large figure, one line against the
 * time before and the games it went to, with the week, the month or the year as art. The other screen has what is
 * highlighted there (JournalDayPane.kt). One screen has both, side by side or one over the other.
 */

/** The big screen, or the only one. */
@Composable
internal fun JournalPage() {
    DisposableEffect(Unit) { JournalUi.shown(1); onDispose { JournalUi.shown(-1) } }
    Box(Modifier.fillMaxSize().clipToBounds().background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.testTag("journal")) {
        when {
            ScreenRoles.alone -> OnePlace { OneJournal() }
            ScreenRoles.libraryOnBottom -> JournalList(Modifier.fillMaxSize().background(rowInk.ground), rowInk, ArtForm.Wide)
            else -> SpanSide(Modifier.fillMaxSize(), ArtForm.Wide)
        }
        ToolMenuCard(JournalUi.MENU, page = true)
        if (JournalUi.sheet) SheetOf()
    }
}

/** The other screen. */
@Composable
fun JournalDeck(modifier: Modifier = Modifier) {
    if (ToolChange.plan == JournalUi.plan) { ToolChangeDeck(modifier); return }
    Box(modifier.clipToBounds().background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.testTag("journal-deck")) {
        if (ScreenRoles.libraryOnBottom) SpanSide(Modifier.fillMaxSize(), ArtForm.Wide) else JournalList(Modifier.fillMaxSize(), rowInk, ArtForm.Wide)
        ToolMenuCard(JournalUi.MENU, page = false)
    }
}

/** The picture to save, laid out beside the page: the hills of what is in view. */
@Composable
private fun SheetOf() {
    val scene = JournalUi.scene
    val keys = remember(scene) { pictured(scene) }
    val arts = rememberArts(keys)
    // Read here: one that can't be read is not waited for.
    StatsArt.misses
    StatsSheet(scene, inksOf(scene), arts, ready = keys.all { it in arts || StatsArt.bare(it) }, JournalUi::sheetDone)
}

/** The span or the list in view, made again when what it is made of changes. */
@Composable
internal fun journalScene(): StatView {
    // Read here, so the page is drawn again with them.
    StatsData.version; Lang.revision.intValue; Dates.choice; StatsLook.before
    return JournalUi.scene
}

private val JournalUi.hilly: Boolean get() = step == null && StatsLook.hills

// ------------------------------------------------------------------------------------------------ the span

/** What is behind the words: the breath of the game played most, or the sky the hills stand in. */
@Composable
private fun Behind(scene: StatView, inks: Map<String, Color>, form: ArtForm) {
    if (JournalUi.hilly) StatsSky(leadOf(scene, inks), Modifier.fillMaxSize(), side = form == ArtForm.Wide, bare = { x, y -> if (form == ArtForm.Wide) x < 0.34f && y < 0.62f else y < 0.34f })
    else JournalWash(scene.hills.firstOrNull { it.game != null }?.key)
}

@Composable
private fun SpanSide(modifier: Modifier, form: ArtForm) = BoxWithConstraints(modifier.clipToBounds()) {
    val scene = journalScene()
    if (JournalUi.step != null) { ListArt(scene, form); return@BoxWithConstraints }
    Behind(scene, inksOf(scene), form)
    val u = (maxHeight / 540.dp).coerceIn(0.7f, 1.3f)
    Box(Modifier.fillMaxSize().padding(horizontal = 48.dp * u).padding(top = 40.dp * u, bottom = 24.dp * u)) { Span(scene, form, u) }
}

@Composable
private fun Span(scene: StatView, form: ArtForm, u: Float) {
    val ink = washInk
    if (JournalUi.hilly) { Hilly(scene, ink, u); return }
    val hours = StatsLook.hours
    when (JournalUi.span) {
        StatSpan.Week -> Column(Modifier.fillMaxSize()) {
            PageName(ink, u)
            Spacer(Modifier.height((if (hours) 14.dp else 26.dp) * u))
            // The lanes take all the words leave, the strip is of one height.
            Row(Modifier.fillMaxWidth().then(if (hours) Modifier else Modifier.weight(1f))) {
                SpanWords(scene, ink, u, Modifier.weight(1f))
                if (form == ArtForm.Wide) GameLines(scene, ink, u, Modifier.width(262.dp * u))
            }
            if (hours) HoursArt(ink, Modifier.fillMaxWidth().weight(1f).padding(top = 14.dp * u)) else WeekArt(ink, Modifier.fillMaxWidth().height(238.dp * u))
        }
        else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(46.dp * u)) {
            Column(Modifier.width(236.dp * u).fillMaxHeight()) {
                PageName(ink, u)
                Spacer(Modifier.height(54.dp * u))
                SpanWords(scene, ink, u, Modifier.fillMaxWidth())
                Spacer(Modifier.height(26.dp * u))
                GameLines(scene, ink, u, Modifier.fillMaxWidth())
            }
            if (hours) HoursArt(ink, Modifier.weight(1f).fillMaxHeight().padding(top = 6.dp * u))
            else if (JournalUi.span == StatSpan.Month) JournalCalendar(Modifier.weight(1f).fillMaxHeight().padding(top = 6.dp * u), gap = 8.dp)
            else YearArt(ink, Modifier.weight(1f).fillMaxHeight().padding(top = 12.dp * u))
        }
    }
}

/** The days of the week as their art, or a month's days or a year's months in one row: what stands under the hills. */
@Composable
private fun UnderHills(ink: RowInk, modifier: Modifier) = if (JournalUi.span == StatSpan.Week) WeekArt(ink, modifier) else SpanRow(ink, modifier)

/** The span as a hill for each game, over its days or months. */
@Composable
private fun Hilly(scene: StatView, ink: RowInk, u: Float) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().weight(1f)) {
        Column(Modifier.width(270.dp * u).padding(end = 10.dp)) {
            PageName(ink, u)
            Spacer(Modifier.height(26.dp * u))
            SpanWords(scene, ink, u, Modifier.fillMaxWidth())
        }
        HillsOf(scene, Modifier.weight(1f).fillMaxHeight(), small = false, Land(330.dp * u, 48.dp * u, 160.dp * u, 26.dp * u))
    }
    UnderHills(ink, Modifier.fillMaxWidth().padding(top = 14.dp * u).height((if (JournalUi.span == StatSpan.Week) 118.dp else 92.dp) * u))
}

@Composable
private fun HillsOf(scene: StatView, modifier: Modifier, small: Boolean, land: Land) {
    val inks = inksOf(scene)
    val arts = rememberArts(remember(scene) { pictured(scene) })
    val ctx = LocalContext.current
    LaunchedEffect(scene) { StatsAhead.arts(ctx, scene, ::pictured) }
    StatsPicture(scene, inks, arts, small, land, modifier, focus = JournalUi.today?.main) { i -> scene.hills.getOrNull(i)?.let { JournalUi.keepOne(it.key) } }
}

/** The page's name; of one game alone, that game's. */
@Composable
private fun PageName(ink: RowInk, u: Float, modifier: Modifier = Modifier) {
    val only = JournalUi.only
    Text(
        if (only != null) JournalData.title(only) else Tx.s(R.string.apps_journal_title), modifier.testTag("journal-name"), color = ink.ink.copy(alpha = 0.86f),
        fontSize = (20f * u).sp, lineHeight = (26f * u).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
        style = if (only != null) LocalTextStyle.current.forNames() else LocalTextStyle.current,
    )
}

/** How a line stands against the time before: more in green, anything else quiet. */
@Composable
private fun wayColor(way: Int, ink: RowInk): Color = if (way > 0) { val t = Themes.live; remember(t, ink) { Contrast.readable(t.mint, ink.ground, t.text) } } else ink.quiet

/** Which span, its time, and one line about it. */
@Composable
private fun SpanWords(scene: StatView, ink: RowInk, u: Float, modifier: Modifier, one: Boolean = false) = Column(modifier) {
    val base = LocalTextStyle.current
    val big = if (one) 40f else 62f
    FitText(scene.title, base.copy(fontSize = (20f * u).sp, lineHeight = (26f * u).sp, fontWeight = FontWeight.Bold), Modifier.testTag("journal-span"), color = ink.quiet, minScale = 0.6f)
    if (scene.hills.isEmpty()) {
        Text(scene.none, Modifier.testTag("journal-none"), color = ink.ink, fontSize = (26f * u).sp, lineHeight = (34f * u).sp, fontWeight = FontWeight.ExtraBold, style = balanced())
        // Only the hills have mountains.
        if (JournalUi.hilly && scene.noneMore.isNotEmpty()) Text(scene.noneMore, color = ink.quiet, fontSize = (17f * u).sp, lineHeight = (23f * u).sp, fontWeight = FontWeight.SemiBold, style = balanced())
        return@Column
    }
    FitText(scene.figure, base.copy(fontSize = (big * u).sp, lineHeight = (big * 1.2f * u).sp, fontWeight = FontWeight.ExtraBold), Modifier.testTag("journal-time"), color = ink.ink, minScale = 0.45f)
    ShrinkText(
        scene.change ?: scene.line, base.copy(fontSize = (17f * u).sp, lineHeight = (23f * u).sp, fontWeight = FontWeight.SemiBold), Modifier.testTag("journal-change"),
        maxLines = 2, minScale = 0.8f, color = wayColor(if (scene.change != null) scene.way else 0, ink),
    )
}

/** The games a span went to, the most played first; a tap leads to that game's days. */
@Composable
private fun GameLines(scene: StatView, ink: RowInk, u: Float, modifier: Modifier) {
    if (JournalUi.only != null) return
    val room = textRoom.coerceAtMost(1.4f)
    Column(modifier.testTag("journal-games")) {
        for (h in scene.hills.take(4)) Row(Modifier.fillMaxWidth().height(34.dp * u * room).plainTap { JournalUi.keepOne(h.key) }, verticalAlignment = Alignment.CenterVertically) {
            RowCover(h.key, 24.dp * u, ink)
            Spacer(Modifier.width(10.dp * u))
            Text(h.name, Modifier.weight(1f), color = ink.ink.copy(alpha = 0.9f), fontSize = (16f * u).sp, lineHeight = (21f * u).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
            Spacer(Modifier.width(10.dp * u))
            Text(h.short, color = ink.quiet, fontSize = (15f * u).sp, lineHeight = (21f * u).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
    }
}

/** A game's cover in a row, one that is gone too. */
@Composable
internal fun RowCover(key: String, size: Dp, ink: RowInk) = Box(Modifier.size(size).clip(rounded(size * 0.24f)).background(ink.chip)) {
    val g = JournalData.game(key)
    if (g != null) GameCover(g, size, fill = true, still = true) else SessionArt(key, null)
}

/** A list in view, all time, by system or by status: the art of the game the highlight is on (of a system or a status, one of its games), with its words, and what the list adds up to. */
@Composable
private fun ListArt(scene: StatView, form: ArtForm) = BoxWithConstraints(Modifier.fillMaxSize().background(ArtDark)) {
    val across = maxWidth
    val down = maxHeight
    val h = JournalUi.hill
    val art = h?.game ?: h?.face
    if (art != null) HeldArt(art) else JournalWash(null)
    if (art != null) ArtShade(form)
    val ink = washInk
    val on = if (art != null) Color.White else ink.ink
    val soft = if (art != null) Color.White.copy(alpha = 0.78f) else ink.quiet
    val u = when (form) { ArtForm.Wide -> down / 540.dp; ArtForm.Side -> minOf(down / 540.dp, across / 420.dp); ArtForm.Band -> down / 170.dp }.coerceIn(0.62f, 1.4f)
    val side = when (form) { ArtForm.Wide -> 48.dp * u; ArtForm.Side -> 32.dp * u; ArtForm.Band -> 24.dp }
    val base = LocalTextStyle.current
    Box(Modifier.fillMaxSize().padding(horizontal = side).padding(top = (if (form == ArtForm.Band) 10.dp else 40.dp) * u, bottom = (if (form == ArtForm.Band) 10.dp else 44.dp) * u)) {
        if (form != ArtForm.Band) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp * u)) {
            Text(Tx.s(R.string.apps_journal_title), color = on.copy(alpha = 0.88f), fontSize = (20f * u).sp, lineHeight = (26f * u).sp, fontWeight = FontWeight.Bold, maxLines = 1)
            // The two things known of it as a whole.
            for ((name, value) in scene.facts) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp * u)) {
                Text(name, color = soft, fontSize = (15f * u).sp, lineHeight = (20f * u).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(value, Modifier.weight(1f), color = on, fontSize = (15f * u).sp, lineHeight = (20f * u).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(Modifier.align(Alignment.BottomStart).widthIn(max = if (form == ArtForm.Wide) across * 0.66f else Dp.Infinity), verticalArrangement = Arrangement.spacedBy(if (form == ArtForm.Band) 2.dp else 6.dp)) {
            val size = when (form) { ArtForm.Wide -> 54f; ArtForm.Side -> 40f; ArtForm.Band -> 34f } * u
            ShrinkText(
                h?.name ?: scene.none.ifEmpty { scene.title }, base.forNames().copy(fontSize = size.sp, lineHeight = (size * 1.12f).sp, fontWeight = FontWeight.ExtraBold), Modifier.testTag("journal-list-title"),
                maxLines = if (form == ArtForm.Band) 1 else 2, minScale = 0.5f, color = on,
            )
            val said = if (h == null) "" else listOf(h.value, h.sub, h.more).filter { it.isNotBlank() }.joinParts()
            if (said.isNotBlank()) ShrinkText(said, base.copy(fontSize = (20f * u).sp, lineHeight = (26f * u).sp, fontWeight = FontWeight.SemiBold), maxLines = 2, minScale = 0.8f, color = on.copy(alpha = 0.9f))
        }
    }
}

// ------------------------------------------------------------------------------------------------ one screen

@Composable
private fun OneJournal() = BoxWithConstraints(Modifier.fillMaxSize()) {
    val across = maxWidth
    val down = maxHeight
    val scene = journalScene()
    val low = oneNarrow && across < down * 1.5f
    val list = JournalUi.step != null
    if (!list) Behind(scene, inksOf(scene), ArtForm.Side)
    val ink = washInk
    when {
        list && low -> Column(Modifier.fillMaxSize()) {
            ListArt(scene, ArtForm.Band, Modifier.fillMaxWidth().height(down * 0.33f))
            JournalList(Modifier.fillMaxWidth().weight(1f), rowInk, ArtForm.Band)
        }
        list -> Row(Modifier.fillMaxSize()) {
            ListArt(scene, ArtForm.Side, Modifier.width(across * if (across > down * 1.5f) 0.44f else 0.4f).fillMaxHeight())
            JournalList(Modifier.weight(1f).fillMaxHeight(), rowInk, ArtForm.Side)
        }
        // What runs across has the day under it.
        low && (JournalUi.span == StatSpan.Week || StatsLook.hills || StatsLook.hours && JournalUi.span == StatSpan.Month) -> Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 14.dp)) {
                OneHead(scene, ink)
                Spacer(Modifier.height(10.dp))
                if (StatsLook.hills) HillsOf(scene, Modifier.fillMaxWidth().height(down * 0.3f), small = true, Land(24.dp, 24.dp, down, 8.dp))
                if (StatsLook.hours) HoursArt(ink, Modifier.fillMaxWidth().height(down * 0.36f))
                else UnderHills(ink, Modifier.fillMaxWidth().height(down * (if (StatsLook.hills) 0.15f else 0.31f)))
            }
            JournalList(Modifier.fillMaxWidth().weight(1f), ink, ArtForm.Band)
        }
        low -> Column(Modifier.fillMaxSize().padding(top = 14.dp)) {
            OneHead(scene, ink, Modifier.padding(horizontal = 24.dp))
            Row(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp)) {
                Box(Modifier.weight(1.25f).fillMaxHeight().padding(start = if (JournalUi.span == StatSpan.Month) 14.dp else 24.dp)) {
                    if (StatsLook.hours) HoursArt(ink, Modifier.fillMaxSize().padding(top = 8.dp, bottom = 10.dp)) else if (JournalUi.span == StatSpan.Month) JournalCalendar(Modifier.fillMaxSize(), gap = 5.dp) else YearArt(ink, Modifier.fillMaxSize().padding(top = 8.dp))
                }
                JournalList(Modifier.weight(1f).fillMaxHeight(), ink, ArtForm.Side)
            }
        }
        else -> Row(Modifier.fillMaxSize()) {
            val u = (down / 540.dp).coerceIn(0.7f, 1.2f)
            Column(Modifier.width(across * 0.56f).fillMaxHeight().padding(start = 36.dp * u, end = 10.dp, top = 30.dp * u, bottom = 14.dp)) {
                PageName(ink, u)
                Spacer(Modifier.height((if (JournalUi.span == StatSpan.Week && StatsLook.layout == ToolPlans.ART) 26.dp else 10.dp) * u))
                if (StatsLook.hills) {
                    SpanWords(scene, ink, u, Modifier.fillMaxWidth(), one = true)
                    HillsOf(scene, Modifier.fillMaxWidth().weight(1f), small = true, Land(36.dp * u, across, 150.dp * u, 10.dp))
                    UnderHills(ink, Modifier.fillMaxWidth().height((if (JournalUi.span == StatSpan.Week) 104.dp else 84.dp) * u))
                } else if (StatsLook.hours) {
                    SpanWords(scene, ink, u, Modifier.fillMaxWidth(), one = true)
                    HoursArt(ink, Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp * u))
                } else when (JournalUi.span) {
                    StatSpan.Week -> {
                        SpanWords(scene, ink, u, Modifier.fillMaxWidth())
                        Spacer(Modifier.weight(1f))
                        WeekArt(ink, Modifier.fillMaxWidth().height(224.dp * u))
                    }
                    StatSpan.Month -> { OneHead(scene, ink); JournalCalendar(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp), gap = 6.dp) }
                    StatSpan.Year -> { OneHead(scene, ink); YearArt(ink, Modifier.fillMaxWidth().weight(1f).padding(top = 14.dp)) }
                }
            }
            JournalList(Modifier.weight(1f).fillMaxHeight(), ink, ArtForm.Side)
        }
    }
}

@Composable
private fun ListArt(scene: StatView, form: ArtForm, modifier: Modifier) = Box(modifier.clipToBounds()) { ListArt(scene, form) }

/** A span in the room of two lines: its name over its time, and the line about it at the end. */
@Composable
private fun OneHead(scene: StatView, ink: RowInk, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    val base = LocalTextStyle.current
    Column(Modifier.weight(1f, fill = false)) {
        FitText(scene.title, base.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold), Modifier.testTag("journal-span"), color = ink.quiet, minScale = 0.7f)
        FitText(scene.figure.ifEmpty { scene.none }, base.copy(fontSize = if (scene.hills.isEmpty()) 20.sp else 34.sp, lineHeight = if (scene.hills.isEmpty()) 27.sp else 41.sp, fontWeight = FontWeight.ExtraBold), Modifier.testTag("journal-time"), color = ink.ink, minScale = 0.6f)
    }
    if (scene.hills.isNotEmpty()) Box(Modifier.weight(1f).padding(bottom = 6.dp), contentAlignment = Alignment.BottomEnd) {
        ShrinkText(scene.change ?: scene.line, base.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End), Modifier.testTag("journal-change"), maxLines = 2, minScale = 0.8f, color = wayColor(if (scene.change != null) scene.way else 0, ink))
    }
}
