package io.github.zahakj.tandem.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatTimes
import io.github.zahakj.tandem.data.WeekStripPlan
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as Named
import kotlinx.coroutines.delay
import kotlin.math.abs

/*
 * The week as one strip of art: every sitting is as wide as it was long, a day off is a narrow rest. data/JournalWeek.kt
 * shares the room out; the highlight is one ring that goes from day to day. Another week comes in from its side.
 */

/** The strip of the week the day in view is in, its days' names under it. */
@Composable
internal fun WeekArt(ink: RowInk, modifier: Modifier = Modifier) =
    SpanTurn(JournalDays.weekStart(JournalUi.day, JournalData.first), modifier.testTag("journal-week")) { Strip(it, ink) }

/** The span that begins on [start], drawn by [content]: another one comes in from its side, a sideways pull goes to it. */
@Composable
internal fun SpanTurn(start: LocalDate, modifier: Modifier, content: @Composable (LocalDate) -> Unit) {
    val dir = if (isRtl) -1 else 1
    AnimatedContent(
        start,
        modifier.pointerInput(dir) {
            var pulled = 0f
            detectHorizontalDragGestures(onDragStart = { pulled = 0f }, onDragEnd = { if (abs(pulled) > size.width * 0.14f) JournalUi.turn(if (pulled * dir < 0) 1 else -1) }) { c, x -> c.consume(); pulled += x }
        },
        transitionSpec = {
            val by = (if (targetState > initialState) 1 else -1) * dir
            if (Motion.still) ContentTransform(fadeIn(androidx.compose.animation.core.snap()), fadeOut(androidx.compose.animation.core.snap()), sizeTransform = null)
            else ContentTransform(
                slideInHorizontally(Motion.timed(220, easing = Motion.Prompt)) { it / 8 * by } + fadeIn(Motion.timed(160)),
                slideOutHorizontally(Motion.timed(220, easing = Motion.Prompt)) { -it / 8 * by } + fadeOut(Motion.timed(90)), sizeTransform = SizeTransform(clip = false),
            )
        },
        label = "journal-span",
    ) { content(it) }
}

@Composable
private fun Strip(start: LocalDate, ink: RowInk) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val d = LocalDensity.current
    val lang = Lang.revision.intValue
    val room = d.fontScale.coerceIn(1f, 1.4f)
    val wide = maxWidth >= 640.dp
    val low = maxHeight < 130.dp
    // The time under a day's name, where there is height for it.
    val nameH = 22.dp * room
    val timeH = if (low) 0.dp else 19.dp * room
    val high = maxHeight - nameH - timeH - 8.dp
    if (high <= 12.dp) return@BoxWithConstraints
    val counted = JournalData.days
    val gap = if (wide) 11.dp else 8.dp
    val plan = remember(start, counted, maxWidth, d) {
        with(d) {
            WeekStripPlan.of(
                (0L..6L).map { by -> counted[start.plusDays(by)]?.sessions.orEmpty().map { it.k to it.d } }, constraints.maxWidth.toFloat(),
                gap = gap.toPx(), between = 3.dp.toPx(), rest = (if (wide) 38.dp else 22.dp).toPx(), leastDay = (if (wide) 66.dp else 34.dp).toPx(), leastSitting = 9.dp.toPx(),
            )
        }
    }
    fun px(v: Float): Dp = with(d) { v.toDp() }
    val mark = JournalUi.day
    val at = (mark.toEpochDay() - start.toEpochDay()).toInt().coerceIn(0, 6)
    val rtl = isRtl
    val x by animateFloatAsState(plan.days[at].x, Motion.glide(), label = "week-x")
    val w by animateFloatAsState(plan.days[at].width, Motion.glide(), label = "week-w")
    val corner = 13.dp
    val measurer = rememberTextMeasurer(cacheSize = 24)
    val base = LocalTextStyle.current
    val name = base.copy(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
    val time = base.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    val past = with(d) { (gap * 0.6f).toPx() }
    // The month a step away: its covers are there when it comes.
    val ctx = LocalContext.current
    LaunchedEffect(start, counted) {
        delay(350)
        val size = JournalCovers.tile.takeIf { it.width > 0 } ?: (constraints.maxWidth / 12).let { IntSize(it, it) }
        val month = YearMonth.from(JournalUi.day)
        for (n in 1..month.lengthOfMonth()) counted[month.atDay(n)]?.games?.take(4)?.forEach { JournalCovers.of(ctx, it, size) }
    }
    // Every day played has its time under it, or none has.
    val timed = timeH > 0.dp && plan.days.withIndex().all { (i, slot) ->
        val s = counted[start.plusDays(i.toLong())]?.seconds ?: 0
        s <= 0 || measurer.measure(formatPlayLong(s), time, maxLines = 1, softWrap = false).size.width <= slot.width + past
    }
    for ((i, slot) in plan.days.withIndex()) key(i) {
        val date = start.plusDays(i.toLong())
        val on = i == at
        val held = counted[date]
        val later = date > JournalData.today
        Box(
            Modifier.offset(x = px(slot.x)).width(px(slot.width)).fillMaxHeight().plainTap { JournalUi.tapDay(date) }
                .semantics { contentDescription = listOf(JournalText.date(date), JournalText.day(held)).joinToString(", ") }.testTag("journal-day"),
        ) {
            if (slot.sittings.isEmpty()) Box(Modifier.width(px(slot.width)).height(high).clip(rounded(corner)).background(ink.ink.copy(alpha = if (later) 0.05f else 0.09f)))
            for (s in slot.sittings) Box(
                Modifier.offset(x = px(s.x)).width(px(s.width)).height(high).clip(rounded(minOf(corner, px(s.width) * 0.45f))).background(ink.chip),
            ) { DayArt(s.key) }
            // A day too narrow for its name in short has its letter.
            val long = remember(date, lang) { date.dayOfWeek.getDisplayName(Named.SHORT_STANDALONE, Lang.regional) }
            val letter = remember(date, lang) { date.dayOfWeek.getDisplayName(Named.NARROW_STANDALONE, Lang.regional) }
            val space = slot.width + past
            val fits = wide && slot.sittings.isNotEmpty() && measurer.measure(long, name.copy(fontWeight = FontWeight.ExtraBold), maxLines = 1, softWrap = false).size.width <= space
            Box(Modifier.width(px(slot.width)).padding(top = high + 8.dp), contentAlignment = if (slot.sittings.isEmpty()) Alignment.TopCenter else Alignment.TopStart) {
                Word(if (fits) long else letter, name.copy(fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold, textAlign = TextAlign.Start), if (on) ink.ink else if (later) ink.quiet.copy(alpha = 0.6f) else ink.quiet)
            }
            if (timed && held != null && held.seconds > 0) Box(Modifier.padding(top = high + 8.dp + nameH)) { Word(formatPlayLong(held.seconds), time, if (on) ink.ink else ink.quiet) }
        }
    }
    // Over the pictures, so it is whole on its way too. Only one screen has the highlight: inside a day it is on the day's lines.
    val ring = !JournalUi.inDay
    if (ring) Box(Modifier.fillMaxSize().drawBehind {
        val out = 4.5.dp.toPx()
        val line = 2.5.dp.toPx()
        drawRoundRect(ink.part, Offset((if (rtl) size.width - x - w else x) - out, -out), Size(w + out * 2, high.toPx() + out * 2), CornerRadius(corner.toPx() + out), Stroke(line))
    })
}

/** One line that never wraps and may stand out a little past a narrow day, at its end: a line held to the day's width stood out at its right in Arabic too, where it begins. */
@Composable
private fun Word(text: String, style: androidx.compose.ui.text.TextStyle, color: Color) =
    androidx.compose.material3.Text(text, Modifier.wrapContentWidth(Alignment.Start, unbounded = true), style = style, color = color, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Visible)

/** A month's days, or a year's months, in one row: each the art of what was played most. */
@Composable
internal fun SpanRow(ink: RowInk, modifier: Modifier = Modifier) {
    val span = JournalUi.span
    SpanTurn(StatTimes.around(span, JournalUi.day, JournalData.first).from, modifier.testTag("journal-span-row")) { RowTiles(it, span == StatSpan.Year, ink) }
}

@Composable
private fun RowTiles(from: LocalDate, year: Boolean, ink: RowInk) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val d = LocalDensity.current
    val lang = Lang.revision.intValue
    val n = if (year) 12 else from.lengthOfMonth()
    val wide = maxWidth >= 640.dp
    val nameH = (if (wide) 22.dp else 18.dp) * d.fontScale.coerceIn(1f, 1.4f)
    val high = maxHeight - nameH - 6.dp
    if (high <= 8.dp) return@BoxWithConstraints
    val gap = if (year) (if (wide) 10.dp else 5.dp) else if (wide) 4.dp else 2.dp
    val w = (maxWidth - gap * (n - 1)) / n
    val corner = minOf(if (year) 12.dp else 7.dp, w * 0.3f)
    val at = if (year) JournalUi.day.monthValue - 1 else JournalUi.day.dayOfMonth - 1
    val x by animateFloatAsState(at.toFloat(), Motion.glide(), label = "row-x")
    val rtl = isRtl
    if (!JournalUi.inDay) Box(Modifier.fillMaxSize().drawBehind {
        // Around a narrow day the ring stays out of its neighbors.
        val out = minOf(4.5.dp.toPx(), gap.toPx() * 0.9f)
        val left = (w + gap).toPx() * x
        drawRoundRect(ink.part, Offset((if (rtl) size.width - left - w.toPx() else left) - out, -out), Size(w.toPx() + out * 2, high.toPx() + out * 2), CornerRadius(corner.toPx() + out), Stroke(minOf(2.5.dp.toPx(), out)))
    })
    val measurer = rememberTextMeasurer(cacheSize = 48)
    val name = LocalTextStyle.current.copy(fontSize = if (wide) 14.sp else 12.sp, lineHeight = if (wide) 19.sp else 16.sp, fontWeight = FontWeight.SemiBold)
    fun width(s: String) = measurer.measure(s, name.copy(fontWeight = FontWeight.ExtraBold), maxLines = 1, softWrap = false).size.width
    val space = with(d) { (w + gap * 0.5f).toPx() }
    val names = remember(from, year, w, name, lang, d) {
        if (year) (1..12).map { YearMonth.of(from.year, it).month }.let { all -> all.map { it.getDisplayName(Named.SHORT_STANDALONE, Lang.regional) }.takeIf { l -> l.all { width(it) <= space } } ?: all.map { it.getDisplayName(Named.NARROW_STANDALONE, Lang.regional) } }
        else (1..n).map { Tx.numbers(it.toString()) }
    }
    val every = year || remember(names, space) { names.all { width(it) <= space } }
    for (i in 0 until n) key(i) {
        val month = YearMonth.from(from).let { if (year) YearMonth.of(from.year, i + 1) else it }
        val date = from.plusDays(i.toLong())
        val on = i == at
        val later = if (year) month > YearMonth.from(JournalData.today) else date > JournalData.today
        val main = if (year) JournalData.month(month).most?.first else JournalData.days[date]?.main
        val said = if (year) listOf(JournalText.monthYear(month), formatPlayLong(JournalData.month(month).seconds)) else listOf(JournalText.date(date), JournalText.day(JournalData.days[date]))
        Box(
            Modifier.offset(x = (w + gap) * i).width(w).fillMaxHeight().plainTap { if (year) JournalUi.tapMonth(month) else JournalUi.tapDay(date) }
                .semantics { contentDescription = said.joinToString(", ") }.testTag(if (year) "journal-month-tile" else "journal-day"),
        ) {
            Box(Modifier.width(w).height(high).clip(rounded(corner)).background(ink.ink.copy(alpha = if (later) 0.05f else 0.09f))) { if (main != null) key(main) { DayArt(main) } }
            // Where there is no room for every number: that of the day in view, and each week's first one clear of it.
            if (every || on || i % 7 == 0 && kotlin.math.abs(i - at) > 2) Box(Modifier.width(w).padding(top = high + 6.dp).wrapContentWidth(Alignment.CenterHorizontally, unbounded = true)) {
                Word(names[i], name.copy(fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold), if (on) ink.ink else if (later) ink.quiet.copy(alpha = 0.6f) else ink.quiet)
            }
        }
    }
}
