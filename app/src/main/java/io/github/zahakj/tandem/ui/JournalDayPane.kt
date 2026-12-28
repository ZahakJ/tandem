package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ExtrasStore
import java.time.LocalDate
import kotlin.math.roundToInt

/*
 * The day in view as a list: its sittings in order, each with its time, how long it was and a bar as long as its share
 * of the day's longest, then its notes. Beside or under the calendar in every layout.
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

/** The one-line words of a day, each kind in its style, measured once and kept: a day gone back to costs nothing to write. */
internal class DayType(private val measurer: TextMeasurer, base: TextStyle, names: TextStyle) {
    val date = base.copy(fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black)
    val line = base.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
    val title = names.copy(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold)
    val sitting = base.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)

    fun of(text: String, style: TextStyle, most: Int = Constraints.Infinity): TextLayoutResult =
        measurer.measure(text, style, maxLines = 1, softWrap = false, overflow = if (most == Constraints.Infinity) TextOverflow.Clip else TextOverflow.Ellipsis, constraints = Constraints(maxWidth = most))

    /** Measures the words of [day] before they are asked for. */
    fun ready(day: LocalDate) {
        val d = JournalData.days[day]
        of(JournalText.date(day), date)
        of(JournalText.day(d), line)
        d?.sessions?.take(5)?.forEach { of(JournalData.title(it.k), title); of(JournalText.sitting(it), sitting) }
    }
}

/** One line of a day: as wide as it is, smaller where there is no room (down to [minScale]), then cut short. */
@Composable
private fun DayWord(type: DayType, text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, minScale: Float = 1f) {
    // New with the words, so what draws them is new too.
    val made = remember(type, text, style) { arrayOfNulls<TextLayoutResult>(1) }
    Spacer(
        modifier.semantics { this.text = AnnotatedString(text) }.layout { inner, c ->
            val whole = type.of(text, style)
            val by = if (c.hasBoundedWidth && whole.size.width > c.maxWidth) maxOf(minScale, c.maxWidth.toFloat() / whole.size.width) else 1f
            val r = if (whole.size.width * by > c.maxWidth + 1f) type.of(text, style, (c.maxWidth / by).toInt()) else whole
            made[0] = r
            val w = (r.size.width * by).roundToInt().coerceIn(c.minWidth, c.maxWidth)
            val h = (r.size.height * by).roundToInt().coerceIn(c.minHeight, c.maxHeight)
            val p = inner.measure(Constraints.fixed(w, h))
            layout(w, h) { p.place(0, 0) }
        }.drawBehind {
            val r = made[0] ?: return@drawBehind
            val by = minOf(1f, size.height / r.size.height)
            translate(if (rtl) size.width - r.size.width * by else 0f) { scale(by, Offset.Zero) { drawText(r, color) } }
        },
    )
}

/** The day's date, what it held, and its lines. */
@Composable
internal fun DayPane(modifier: Modifier = Modifier, heading: Boolean = true) {
    val inDay = JournalUi.inDay
    // After the calendar, unless its lines are being gone through. The date and its lines change in one frame: never one day's name over another's games.
    val date = if (inDay) JournalUi.day else aFrameLater { JournalUi.day }
    val d = JournalData.days[date]
    val items = JournalUi.itemsOf(date)
    val pick = JournalUi.pick
    val measurer = rememberTextMeasurer(cacheSize = 160)
    val base = LocalTextStyle.current
    val names = base.forNames()
    val type = remember(measurer, base, names) { DayType(measurer, base, names) }
    // The days a press away, one a frame, in the frames after this one was written.
    val now = JournalData.days
    LaunchedEffect(type, date, now) {
        withFrameNanos { }
        for (by in longArrayOf(-1, 1, -7, 7)) { withFrameNanos { }; type.ready(date.plusDays(by)) }
    }
    // Known before the first line is made, also after a day without any.
    BoxWithConstraints(modifier.testTag("journal-pane"), propagateMinConstraints = true) { val narrow = maxWidth < 300.dp; Column {
        if (heading) {
            DayWord(type, JournalText.date(date), type.date, Palette.Text, Modifier.fillMaxWidth().testTag("journal-date"), minScale = 0.7f)
            DayWord(type, JournalText.day(d), type.line, if (d != null) Palette.Mint else Palette.Muted, Modifier.padding(top = 1.dp, bottom = 10.dp).testTag("journal-line"))
        }
        if (items.isEmpty()) {
            // With nothing played at all, what the Journal is for.
            if (JournalData.played.isEmpty() && JournalUi.only == null) Text(
                Tx.s(R.string.journal_empty), Modifier.testTag("journal-empty"), color = Palette.Muted, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
            )
            return@Column
        }
        val longest = d?.sessions?.maxOf { it.d } ?: 0L
        val several = (d?.sessions?.size ?: 0) > 1
        // Another day begins at the top of the list, whose rows are filled anew, not made anew: a held D-pad steps a day a frame.
        run {
            val list = rememberLazyListState()
            val shown = remember { arrayOf(date) }
            SideEffect { if (shown[0] != date) { shown[0] = date; list.requestScrollToItem(0) } }
            KeepInView(list, if (inDay) pick else 0, 12.dp)
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f).fadingEdges(list, dpad = false), list, contentPadding = PaddingValues(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(items) { i, item ->
                    Line(inDay && pick == i, i) {
                        when (item) {
                            is DayItem.Sitting -> SittingLine(type, item, longest, narrow)
                            is DayItem.Note -> NoteLine(if (several || item.note.sitting == null) JournalData.title(item.note.game) else null, item.note.text)
                            is DayItem.NoNote -> NoteLine(null, null)
                        }
                    }
                }
                // The game's own note, where the Journal is of one game.
                val own = JournalUi.only?.let { ExtrasStore.notes.games[it]?.trim() }
                if (!own.isNullOrEmpty()) item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).testTag("journal-game-note")) { Words(Tx.s(R.string.apps_journal_game_note), own, 4) }
                }
            }
        }
    } }
}

/** A note of the day in a place of its own height, two lines of it at most. */
@Composable
internal fun NoteOfDay(item: DayItem, i: Int, on: Boolean) = Line(on, i) {
    val several = (JournalUi.today?.sessions?.size ?: 0) > 1
    if (item is DayItem.Note) NoteLine(if (several || item.note.sitting == null) JournalData.title(item.note.game) else null, item.note.text, 1) else NoteLine(null, null)
}

@Composable
private fun Line(on: Boolean, i: Int, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape((Themes.live.corner * 0.75f).dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (on) Palette.CardHigh else Palette.Card).border(2.dp, if (on) chosenInk else Color.Transparent, shape)
            .clickable { JournalUi.tapItem(i) }.heightIn(min = 54.dp).padding(horizontal = 10.dp, vertical = 6.dp).testTag("journal-item"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), content = content,
    )
}

@Composable
private fun RowScope.SittingLine(type: DayType, item: DayItem.Sitting, longest: Long, narrow: Boolean) {
    val s = item.s
    val game = JournalData.game(s.k)
    val ink = inkOnPaper(tone(game?.let { CoverColors.of(LocalContext.current, it) }, Palette.Sky), Palette.Card.copy(alpha = 1f))
    val track = Palette.Text.copy(alpha = if (Themes.live.dark) 0.1f else 0.16f)
    CoverTile(s.k, Modifier.size(48.dp, 44.dp))
    val share = if (longest > 0) (s.d.toFloat() / longest).coerceIn(0.06f, 1f) else 0f
    // Under the words where there is no room beside them.
    val bar: @Composable (Modifier) -> Unit = { m ->
        Box(m.height(if (narrow) 4.dp else 5.dp).drawBehind {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = r)
            val w = size.width * share
            drawRoundRect(ink, Offset(if (rtl) size.width - w else 0f, 0f), Size(w, size.height), r)
        })
    }
    Column(Modifier.weight(1f)) {
        DayWord(type, JournalData.title(s.k), type.title, Palette.Text)
        DayWord(type, JournalText.sitting(s), type.sitting, Palette.Muted, minScale = 0.75f)
        if (narrow) bar(Modifier.padding(top = 4.dp, bottom = 1.dp).fillMaxWidth())
    }
    if (!narrow) bar(Modifier.width(64.dp))
}

@Composable
private fun RowScope.NoteLine(about: String?, text: String?, lines: Int = 5) {
    Box(Modifier.size(48.dp, 44.dp), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.Pencil, if (text != null) Palette.Butter else Palette.Muted, Modifier.size(20.dp)) }
    if (text == null) Text(Tx.s(R.string.journal_note_add), Modifier.weight(1f), color = Palette.Muted, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    else Words(about?.let { listOf(Tx.s(R.string.apps_journal_note), it).joinParts() } ?: Tx.s(R.string.apps_journal_note), text, lines)
}

@Composable
private fun RowScope.Words(label: String, text: String, lines: Int) {
    Column(Modifier.weight(1f)) {
        Text(label, color = Palette.Muted, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(text, Modifier.testTag("journal-note"), color = Palette.Text, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = lines, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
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
    // Drawn anew only when a hint changes, not with every day.
    val some = aFrameLater { JournalUi.items.isNotEmpty() }
    if (Nav.menuFor != null) {
        // A game's own menu is open over the page.
        ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
        ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
        return
    }
    if (JournalUi.inDay) {
        when (JournalUi.item) {
            is DayItem.Sitting -> if (JournalUi.gameKey?.let { JournalData.game(it) } != null) ButtonHint("A", Tx.s(R.string.journal_hint_open), Palette.Mint)
            else -> ButtonHint("A", Tx.s(R.string.apps_journal_note), Palette.Mint)
        }
        if (JournalUi.feat != null) ButtonHint("X", Tx.s(R.string.apps_achievements_title), Palette.Sky)
    } else {
        ButtonHint("◀▶", Tx.s(R.string.journal_hint_day), Palette.Sky)
        MonthHints()
        if (some) ButtonHint("A", Tx.s(R.string.journal_hint_open), Palette.Mint)
    }
    ButtonHint("Y", Tx.s(R.string.trophies_more), Palette.Butter)
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

@Composable
private fun MonthHints() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PairHint("L1", "R1", Tx.s(R.string.journal_hint_month), Palette.Text)
    }
}
