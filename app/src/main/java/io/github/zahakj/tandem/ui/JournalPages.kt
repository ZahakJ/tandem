package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ToolPlans
import java.time.YearMonth

/*
 * The Journal's pages: what each layout puts on the big screen, on the other one, and on one screen alone. The month
 * leads: the calendar takes the big screen but for a side as wide as its words, and the day is on the other.
 */

/** The big screen, or the only one. */
@Composable
internal fun JournalPage() {
    val single = ScreenRoles.alone
    Box(Modifier.fillMaxSize().journalGround().pointerInput(Unit) { detectTapGestures { } }.testTag("journal")) {
        when (JournalUi.layout) {
            ToolPlans.DAY -> if (single) OneDay() else DayLarge(Modifier.fillMaxSize())
            ToolPlans.PLAYED -> if (single) OnePlayed() else TopPlayed()
            else -> if (single) OneMonth() else TopMonth()
        }
        ToolMenuCard(JournalUi.MENU, page = true)
    }
}

/** The other screen. */
@Composable
fun JournalDeck(modifier: Modifier = Modifier) {
    if (ToolChange.plan == JournalUi.plan) { ToolChangeDeck(modifier); return }
    Box(modifier) { DayDeck(Modifier.fillMaxSize()); ToolMenuCard(JournalUi.MENU, page = false) }
}

@Composable
private fun DayDeck(modifier: Modifier) {
    Column(
        modifier.background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 18.dp).padding(top = 14.dp, bottom = 12.dp).testTag("journal-deck"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (JournalUi.layout) {
            ToolPlans.DAY -> DayCalendar(Modifier.fillMaxWidth().weight(1f))
            ToolPlans.PLAYED -> DayPane(Modifier.fillMaxWidth().weight(1f))
            else -> { WeekStrip(Modifier.fillMaxWidth().height(64.dp)); DayPane(Modifier.fillMaxWidth().weight(1f)) }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { KeyHintBar(Modifier.underGameMenu()) { JournalHints() } }
    }
}

/** The night with a little light in the far top corner, in the colour of the month's most played game. */
@Composable
private fun Modifier.journalGround(): Modifier {
    val month = aFrameLater(5) { YearMonth.from(JournalUi.day) }
    val ctx = LocalContext.current
    val ink = JournalData.month(month).most?.first?.let { JournalData.game(it) }?.let { CoverColors.of(ctx, it) }
    val deep = Palette.NightDeep
    val rtl = isRtl
    val glow = androidx.compose.animation.animateColorAsState(if (ink != null) lerp(deep, ink, 0.2f) else lerp(deep, Palette.Card, 0.7f), Motion.timed(400), label = "journal-glow")
    return drawBehind {
        drawRect(deep)
        drawRect(Brush.radialGradient(listOf(glow.value, deep.copy(alpha = 0f)), center = Offset(if (rtl) size.width * 0.1f else size.width * 0.9f, 0f), radius = size.width * 0.8f))
    }
}

/** The Journal's mark and name; of one game alone, that game's name. */
@Composable
internal fun JournalName(modifier: Modifier = Modifier) {
    val only = JournalUi.only
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(26.dp).background(Palette.Peach, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) { TIconGlyph(TIcon.Journal, Palette.OnAccent, Modifier.size(16.dp), cut = Palette.Peach) }
        Text(
            if (only != null) JournalData.title(only) else Tx.s(R.string.apps_journal_title), Modifier.testTag("journal-name"), color = Palette.Text, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis, style = if (only != null) LocalTextStyle.current.forNames() else LocalTextStyle.current,
        )
    }
}

/** The month on the big screen of two. */
@Composable
private fun TopMonth() {
    Row(Modifier.fillMaxSize().padding(start = 28.dp, end = 16.dp, top = 14.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        MonthSide(Modifier.width(sideWidth()).fillMaxHeight().padding(top = 8.dp, bottom = 10.dp))
        JournalCalendar(Modifier.weight(1f).fillMaxHeight())
    }
}

private val MonthSize = 32.sp
private val TimeSize = 21.sp

/**
 * As wide as the longest of the year's months and a long month's time, no wider: the same in every month, so the
 * calendar stands still from one to the next.
 */
@Composable
private fun sideWidth(): Dp {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val style = LocalTextStyle.current
    val density = LocalDensity.current
    val lang = Lang.revision.intValue
    return remember(lang, density, style) {
        fun wide(s: String, size: androidx.compose.ui.unit.TextUnit) = measurer.measure(s, style.copy(fontSize = size, fontWeight = FontWeight.Black), maxLines = 1, softWrap = false).size.width
        val months = (1..12).maxOf { wide(JournalText.month(YearMonth.of(2026, it)), MonthSize) }
        with(density) { maxOf(months, wide(formatPlayLong(118 * 3600L + 48 * 60L), TimeSize)).toDp() + 2.dp }.coerceIn(124.dp, 176.dp)
    }
}

/** Beside the calendar: which month, how much was played, and what most. */
@Composable
private fun MonthSide(modifier: Modifier) {
    // Its words are written once the slide is under way.
    val month = aFrameLater(3) { YearMonth.from(JournalUi.day) }
    val sum = JournalData.month(month)
    Column(modifier) {
        JournalName()
        Spacer(Modifier.height(20.dp))
        FitText(JournalText.month(month), LocalTextStyle.current.copy(fontSize = MonthSize, lineHeight = 38.sp, fontWeight = FontWeight.Black), Modifier.testTag("journal-month"), color = Palette.Text, minScale = 0.6f)
        Text(JournalText.year(month), color = Palette.Muted, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        if (sum.played == 0) Text(Tx.s(R.string.journal_day_none), color = Palette.Muted, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
        else {
            FitText(formatPlayLong(sum.seconds), LocalTextStyle.current.copy(fontSize = TimeSize, lineHeight = 26.sp, fontWeight = FontWeight.Black), Modifier.testTag("journal-time"), color = Palette.Mint, minScale = 0.6f)
            FitText(Tx.p(R.plurals.journal_days_played, sum.played), LocalTextStyle.current.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold), color = Palette.Muted)
        }
        Spacer(Modifier.height(20.dp))
        val most = sum.most
        if (most != null && JournalUi.only == null) Column(Modifier.testTag("journal-most")) {
            FitText(Tx.s(R.string.journal_most_played), LocalTextStyle.current.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold), color = Palette.Muted)
            CoverTile(most.first, Modifier.padding(top = 7.dp, bottom = 7.dp).size(72.dp, 66.dp))
            Text(JournalData.title(most.first), color = Palette.Text, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
            Text(formatPlayLong(most.second), color = Palette.Muted, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** The month and its day side by side, on one screen. */
@Composable
private fun OneMonth() {
    Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 22.dp, top = 12.dp, bottom = 10.dp)) {
        OneHead(Modifier.padding(start = 8.dp))
        Row(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            JournalCalendar(Modifier.weight(1.32f).fillMaxHeight(), gap = 5.dp)
            DayPane(Modifier.weight(1f).fillMaxHeight())
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { KeyHintBar(Modifier.underGameMenu()) { JournalHints() } }
    }
}

/** The days played on the big screen. */
@Composable
private fun TopPlayed() {
    Column(Modifier.fillMaxSize().padding(top = 18.dp, bottom = 12.dp)) {
        OneHead(Modifier.padding(horizontal = 30.dp))
        if (JournalData.played.isEmpty()) Nothing(Modifier.fillMaxWidth().weight(1f)) else PlayedDays(Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp))
    }
}

@Composable
private fun Nothing(modifier: Modifier) = Box(modifier, contentAlignment = Alignment.Center) {
    Text(Tx.s(R.string.journal_empty), color = Palette.Muted, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun OnePlayed() {
    Column(Modifier.fillMaxSize().padding(top = 12.dp, bottom = 10.dp)) {
        OneHead(Modifier.padding(horizontal = 26.dp))
        Row(Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp, bottom = 8.dp, end = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayedDays(Modifier.weight(1.25f).fillMaxHeight(), least = 164.dp)
            DayPane(Modifier.weight(1f).fillMaxHeight().padding(top = 10.dp))
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { KeyHintBar(Modifier.underGameMenu()) { JournalHints() } }
    }
}

@Composable
private fun OneDay() {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().weight(1f)) {
            DayLarge(Modifier.weight(1f).fillMaxHeight(), narrow = true)
            DayCalendar(Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp, end = 14.dp, top = 14.dp, bottom = 8.dp))
        }
        Box(Modifier.fillMaxWidth().padding(bottom = 10.dp, top = 6.dp), contentAlignment = Alignment.Center) { KeyHintBar(Modifier.underGameMenu()) { JournalHints() } }
    }
}

/** One line over it all: the Journal, the month and its time. */
@Composable
private fun OneHead(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        JournalName(Modifier.widthIn(max = 260.dp))
        Spacer(Modifier.width(22.dp))
        MonthLine(Modifier.weight(1f))
    }
}

/** "December 2026" and its time. */
@Composable
internal fun MonthLine(modifier: Modifier = Modifier) {
    val month by remember { derivedStateOf { YearMonth.from(JournalUi.day) } }
    val sum = JournalData.month(month)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FitText(JournalText.monthYear(month), LocalTextStyle.current.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black), Modifier.weight(1f, fill = false).testTag("journal-month"), color = Palette.Text)
        Spacer(Modifier.width(12.dp))
        if (sum.played > 0) Text(formatPlayLong(sum.seconds), Modifier.testTag("journal-time"), color = Palette.Mint, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
