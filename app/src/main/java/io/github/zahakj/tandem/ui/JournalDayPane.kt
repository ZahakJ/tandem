package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.StatSpan
import java.time.LocalDate
import java.time.YearMonth

/*
 * What is highlighted in the span, as a list: a day's sittings in order, each with its note under it, then what was
 * earned and the pictures taken; in the year the month's games; or one of the lists under Y. The rows are the ones
 * Achievements has (AchievementRows.kt).
 */

/** What [now] gives, [frames] frames after it changed: what has to be written anew for it does not hold up what moves. */
@Composable
internal fun <T> aFrameLater(frames: Int = 1, now: () -> T): T {
    // Never read here itself: the frame of the change passes this by.
    val latest = rememberUpdatedState(now)
    var shown by remember { mutableStateOf(Snapshot.withoutReadObservation(now)) }
    // One wait at a time, for the latest: a held button never puts it off.
    LaunchedEffect(frames) { snapshotFlow { latest.value() }.collect { if (shown != it) { repeat(frames) { withFrameNanos { } }; shown = latest.value() } } }
    return shown
}

/** The list beside or under the span, its heading and the buttons at its foot. */
@Composable
internal fun JournalList(modifier: Modifier, ink: RowInk, form: ArtForm) {
    val inset = 14.dp
    val side = when (form) { ArtForm.Wide -> 32.dp; ArtForm.Side -> if (oneNarrow) 20.dp else 30.dp; ArtForm.Band -> 24.dp } - inset
    val step = JournalUi.step
    if (JournalUi.logged) { LogIcons(modifier, ink, form); return }
    Column(modifier.padding(top = when (form) { ArtForm.Wide -> 30.dp; ArtForm.Side -> if (oneNarrow) 4.dp else 28.dp; ArtForm.Band -> 6.dp }, bottom = if (form == ArtForm.Band) 8.dp else 16.dp)) {
        val head = Modifier.padding(horizontal = side + inset)
        val list = Modifier.fillMaxWidth().weight(1f).padding(horizontal = side)
        if (step != null) StepRows(ink, inset, head, list, form)
        // After the span, unless its lines are being gone through. The name and its lines change in one frame: never one day's name over another's games.
        else (if (JournalUi.inDay) JournalUi.day else aFrameLater { JournalUi.day }).let { date -> if (JournalUi.span == StatSpan.Year) MonthRows(date, ink, inset, head, list, form) else DayRows(date, ink, inset, head, list, form) }
        Box(Modifier.fillMaxWidth().padding(horizontal = side + inset).padding(top = if (form == ArtForm.Band) 6.dp else 10.dp), contentAlignment = Alignment.CenterStart) { FitHints(Modifier.underGameMenu().awayUnderFront()) { JournalHints() } }
    }
}

/** What the list is of, and one line about it; beside each other where height is short. */
@Composable
private fun Head(title: String, line: String, ink: RowInk, form: ArtForm, modifier: Modifier) {
    val base = LocalTextStyle.current
    val name: @Composable (Modifier) -> Unit = { FitText(title, base.copy(fontSize = if (form == ArtForm.Wide) 27.sp else if (oneNarrow) 19.sp else 25.sp, lineHeight = if (form == ArtForm.Wide) 36.sp else if (oneNarrow) 25.sp else 33.sp, fontWeight = FontWeight.ExtraBold), it.testTag("journal-date"), color = ink.ink, minScale = 0.6f) }
    val under: @Composable (Modifier) -> Unit = { FitText(line, base.copy(fontSize = if (oneNarrow) 14.sp else 16.sp, lineHeight = if (oneNarrow) 19.sp else 22.sp, fontWeight = FontWeight.SemiBold), it.testTag("journal-line"), color = ink.quiet, minScale = 0.7f) }
    if (form == ArtForm.Band) Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        name(Modifier.weight(1f, fill = false))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { under(Modifier) }
    } else Column(modifier.fillMaxWidth()) { name(Modifier); if (line.isNotBlank()) under(Modifier) }
    Spacer(Modifier.height(if (form == ArtForm.Wide) 16.dp else if (oneNarrow) 4.dp else 12.dp))
}

private val rowHigh: Dp
    @Composable get() = (if (oneNarrow) 56.dp else 62.dp) * textRoom.coerceAtMost(1.4f)

@Composable
private fun DayRows(date: LocalDate, ink: RowInk, inset: Dp, head: Modifier, list: Modifier, form: ArtForm) {
    val d = JournalData.days[date]
    val items = JournalUi.itemsOf(date)
    // With nothing played at all, what the Journal is for.
    if (JournalData.played.isEmpty() && JournalUi.only == null) {
        Box(list.padding(horizontal = inset)) { Text(Tx.s(R.string.journal_empty), Modifier.testTag("journal-empty"), color = ink.quiet, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold) }
        return
    }
    Head(JournalText.weekday(date), listOf(JournalText.short(date), if (d == null) Tx.s(R.string.journal_day_none) else formatPlayLong(d.seconds)).joinParts(), ink, form, head)
    // The game's own note, where the Journal is of one game.
    JournalUi.only?.let { ExtrasStore.notes.games[it]?.trim() }?.takeIf { it.isNotEmpty() }?.let {
        Text(it, head.padding(bottom = 10.dp).testTag("journal-game-note"), color = ink.quiet, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 4, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
    }
    if (items.isEmpty()) { Spacer(list); return }
    val rowH = rowHigh
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val density = LocalDensity.current
    val noteStyle = LocalTextStyle.current.forNames().copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
    BoxWithConstraints(list) {
        // A note is as high as its words.
        val room = constraints.maxWidth - with(density) { (inset * 2 + rowH * 0.7f + 14.dp).roundToPx() }
        val highs = remember(items, room, rowH, noteStyle, density) {
            items.map { item ->
                when (item) {
                    is DayItem.Note -> with(density) { measurer.measure(item.note.text, noteStyle, maxLines = NOTE_LINES, constraints = Constraints(maxWidth = room.coerceAtLeast(1))).size.height.toDp() + 18.dp }
                    is DayItem.NoNote -> rowH * 0.72f
                    else -> rowH
                }
            }
        }
        // The highlight is on the big screen until the day is entered.
        QuietList(date, items.size, if (JournalUi.inDay) JournalUi.pick else -1, rowH, ink, Modifier.fillMaxSize(), inset = inset, highs = highs, tag = "journal-item", onTap = { JournalUi.tapItem(it) }) { i, on ->
            val item = items.getOrNull(i) ?: return@QuietList
            DayLine(item, ink, on, rowH, noteStyle)
        }
    }
}

/** The most lines of a note the day shows; A opens it whole. */
private const val NOTE_LINES = 5

@Composable
private fun DayLine(item: DayItem, ink: RowInk, on: State<Boolean>, rowH: Dp, note: androidx.compose.ui.text.TextStyle) {
    when (item) {
        is DayItem.Sitting -> QuietRow(JournalData.title(item.s.k), JournalText.sitting(item.s), ink, on, rowH, names = true) { RowCover(item.s.k, it, ink) }
        is DayItem.Earned -> QuietRow(FeatText.title(item.feat), item.feat.gameTitle, ink, on, rowH, names = true) { FeatBadge(item.feat.badge, true, it, plate = ink.chip, mark = ink.quiet) }
        is DayItem.Picture -> QuietRow(Tx.s(R.string.journal_picture), listOfNotNull(item.shot.game?.title, Tx.time(java.util.Date(item.shot.time))).joinParts(), ink, on, rowH, names = true) {
            AsyncImage(rememberSizedRequest(item.shot.file, with(LocalDensity.current) { 96.dp.roundToPx() }), null, Modifier.size(it).clip(rounded(it * 0.24f)).background(ink.chip), contentScale = ContentScale.Crop)
        }
        is DayItem.Played -> PlayedLine(item.hill, ink, on, rowH, tight = false)
        // The log has its games as icons.
        is DayItem.Logged -> Unit
        is DayItem.Note, is DayItem.NoNote -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(rowH * 0.7f), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(18.dp)) { drawGlyph(Glyph.Pencil, if (on.value) ink.onMark else ink.quiet) }
            }
            Spacer(Modifier.width(14.dp))
            val text = (item as? DayItem.Note)?.note?.text
            // A note whose sitting is gone says of which game it is.
            val about = (item as? DayItem.Note)?.note?.takeIf { it.sitting == null }?.let { JournalData.title(it.game) }
            Say(
                if (text == null) Tx.s(R.string.journal_note_add) else listOfNotNull(about, text).joinToString(": "), note, Modifier.weight(1f).testTag(if (text == null) "journal-note-add" else "journal-note"), lines = NOTE_LINES,
            ) { if (on.value) ink.onMark else if (text == null) ink.quiet else ink.ink }
        }
    }
}

/** A game with its time, and how that stands against the time before. In a [tight] list the time is under the name, which was cut to a few letters beside it. */
@Composable
private fun PlayedLine(h: Hill, ink: RowInk, on: State<Boolean>, rowH: Dp, tight: Boolean) = QuietRow(h.name, if (tight) listOf(h.value, h.sub).filter { it.isNotBlank() }.joinParts() else h.sub, ink, on, rowH, end = h.value.takeIf { !tight }, names = true) { size ->
    if (h.game != null || h.color == null) RowCover(h.key, size, ink)
    else Box(Modifier.size(size), contentAlignment = Alignment.Center) { Box(Modifier.size(16.dp).background(h.color, CircleShape)) }
}

/** The month in view in the year: its games, the most played first. */
@Composable
private fun MonthRows(date: LocalDate, ink: RowInk, inset: Dp, head: Modifier, list: Modifier, form: ArtForm) {
    val scene = JournalUi.monthOf(date)
    val m = YearMonth.from(date)
    val played = JournalData.month(m).played
    Head(JournalText.month(m), if (scene.hills.isEmpty()) scene.none else listOf(scene.figure, Tx.p(R.plurals.journal_days_played, played)).joinParts(), ink, form, head)
    if (scene.hills.isEmpty()) { Spacer(list); return }
    val rowH = rowHigh
    QuietList(m, scene.hills.size, if (JournalUi.inDay) JournalUi.pick else -1, rowH, ink, list, inset = inset, tag = "journal-item", onTap = { JournalUi.tapItem(it) }) { i, on ->
        scene.hills.getOrNull(i)?.let { PlayedLine(it, ink, on, rowH, oneNarrow && form == ArtForm.Side) }
    }
}

/** All time, by system or by status. */
@Composable
private fun StepRows(ink: RowInk, inset: Dp, head: Modifier, list: Modifier, form: ArtForm) {
    val scene = journalScene()
    Head(scene.title, listOf(scene.figure, scene.line).filter { it.isNotBlank() }.distinct().joinParts(), ink, form, head)
    if (scene.hills.isEmpty()) { Box(list.padding(horizontal = inset)) { Text(scene.how ?: scene.none, Modifier.testTag("journal-none"), color = ink.quiet, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold) }; return }
    val rowH = rowHigh
    QuietList(JournalUi.step ?: Unit, scene.hills.size, JournalUi.at, rowH, ink, list, inset = inset, tag = "journal-row", onTap = { JournalUi.goTo(it) }) { i, on ->
        scene.hills.getOrNull(i)?.let { PlayedLine(it, ink, on, rowH, oneNarrow && form == ArtForm.Side) }
    }
}

/** With one screen a game's own menu lies over the page's buttons: none half seen beside it, as on the home. They keep their room. */
@Composable
internal fun Modifier.underGameMenu(): Modifier =
    if (ScreenRoles.alone && Nav.menuFor != null) graphicsLayer { alpha = 0f }.clearAndSetSemantics {} else this

/** What the buttons do now. */
@Composable
internal fun RowScope.JournalHints() {
    if (toolMenuHints(JournalUi.MENU)) return
    if (ToolChange.plan == JournalUi.plan && !ScreenRoles.alone) { ToolChangeHints(); return }
    if (Nav.menuFor != null) {
        // A game's own menu is open over the page.
        ChooseHint()
        ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, glyph = Glyph.Back)
        return
    }
    val ui = JournalUi
    // Drawn anew only when a hint changes, not with every day.
    val some = aFrameLater { ui.items.isNotEmpty() }
    when {
        ui.step != null -> if (ui.hill?.act != null) {
            if (ui.hill?.key == StatStep.UNSORTED) ButtonHint("A", Tx.s(R.string.story_hint_sort), Palette.Mint, glyph = Glyph.Sort)
            else if (ui.step == StatStep.Library) ButtonHint("A", Tx.s(R.string.journal_hint_open), Palette.Mint, glyph = Glyph.Rows)
            else ButtonHint("A", Tx.s(R.string.apps_upnext_play), Palette.Mint, glyph = Glyph.Play)
        }
        ui.logged -> {
            ButtonHint("L1 R1", JournalLog.spanName(), Palette.Lavender, glyph = Glyph.Calendar)
            if (StatsData.days.isEmpty() && ui.far != LogFar.All) ButtonHint("A", Tx.s(R.string.story_play_something), Palette.Mint, glyph = Glyph.Play)
            else if (if (ui.inDay) ui.gameKey?.let { JournalData.game(it) } != null else ui.leads) ButtonHint("A", Tx.s(R.string.journal_hint_open), Palette.Mint, glyph = Glyph.Rows)
            if (ui.items.size > 1) ButtonHint("X", JournalLog.orderName(ui.order), Palette.Sky, glyph = Glyph.Sort)
        }
        ui.inDay -> when (ui.item) {
            is DayItem.Note, is DayItem.NoNote -> ButtonHint("A", Tx.s(R.string.apps_journal_note), Palette.Mint, glyph = Glyph.Pencil)
            is DayItem.Earned -> ButtonHint("A", Tx.s(R.string.apps_achievements_title), Palette.Mint, glyph = Glyph.Trophy)
            is DayItem.Picture -> ButtonHint("A", Tx.s(R.string.journal_hint_open), Palette.Mint, glyph = Glyph.Image)
            is DayItem.Played -> ButtonHint("A", Tx.s(R.string.story_hint_days), Palette.Mint, glyph = Glyph.Calendar)
            else -> if (ui.gameKey?.let { JournalData.game(it) } != null) ButtonHint("A", Tx.s(R.string.journal_hint_open), Palette.Mint, glyph = Glyph.Rows)
        }
        else -> {
            ButtonHint("L1 R1", StatsText.span(ui.span), Palette.Lavender, glyph = Glyph.Calendar)
            if (some) ButtonHint("A", Tx.s(R.string.journal_hint_open), Palette.Mint, glyph = Glyph.Rows)
            else if (StatsData.days.isEmpty()) ButtonHint("A", Tx.s(R.string.story_play_something), Palette.Mint, glyph = Glyph.Play)
        }
    }
    if (ui.feat != null && !ui.logged && ui.item !is DayItem.Earned) ButtonHint("X", Tx.s(R.string.apps_achievements_title), Palette.Sky, glyph = Glyph.Trophy)
    ButtonHint("Y", Tx.s(R.string.achievements_more), Palette.Butter, glyph = Glyph.Menu)
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, glyph = Glyph.Back)
}
