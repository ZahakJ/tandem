package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.HourPiece
import io.github.zahakj.tandem.data.HourSitting
import io.github.zahakj.tandem.data.HourSpan
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.data.JournalHours
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatTimes
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.sqrt
import java.time.format.TextStyle as Named

/*
 * When it was played, the Journal's layout Hours: the hours of the day go across. A week has a lane for each day with
 * its sittings where they were, as the game's art. A month has a lane for each day of the week and lays all of its weeks
 * over one another, so the hours that come back show. A year has a lane for each month, filled where the most was played
 * in the color of its game. data/JournalHours.kt decides which hours show. All of it is one drawing.
 */

/** The lanes of the span in view. */
@Composable
internal fun HoursArt(ink: RowInk, modifier: Modifier = Modifier) {
    val span = JournalUi.span
    val from = StatTimes.around(span, JournalUi.day, JournalData.first).from
    SpanTurn(from, modifier.testTag("journal-hours")) { Lanes(span, it, ink) }
}

/** The games of [played], the one played longest first. */
internal fun mostFirst(played: List<HourSitting>): List<String> =
    played.groupBy { it.key }.mapValues { (_, l) -> l.sumOf { it.minutes } }.entries.sortedByDescending { it.value }.map { it.key }

/** A sitting where it is drawn. */
private class PlacedSitting(val sitting: HourSitting, val lane: Int, val rect: Rect)

@Composable
private fun Lanes(span: StatSpan, from: LocalDate, ink: RowInk) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val d = LocalDensity.current
    val rtl = isRtl
    val lang = Lang.revision.intValue
    val days = JournalData.days
    val today = JournalData.today
    val first = JournalData.first
    val to = remember(span, from, first) { StatTimes.around(span, from, first).to }
    val played = remember(days, from, to, today) { JournalHours.sittings(days, from, minOf(to, today), JournalData.zone) }
    val hours = remember(played) { HourSpan.of(played) }
    val year = span == StatSpan.Year
    val lanes = if (year) 12 else 7
    val wide = maxWidth >= 640.dp
    val low = maxHeight < 200.dp
    val room = d.fontScale.coerceIn(1f, 1.4f)

    // The words: a lane's name, and the hours along the foot where there is height for them.
    val measurer = rememberTextMeasurer(cacheSize = 48)
    val base = LocalTextStyle.current
    val name = base.copy(fontSize = if (low) 12.sp else 15.sp, lineHeight = if (low) 15.sp else 20.sp, fontWeight = FontWeight.SemiBold)
    val names = remember(span, from, wide, name, lang, d) {
        (0 until lanes).map { i ->
            val style = if (wide || year && !low) Named.SHORT_STANDALONE else Named.NARROW_STANDALONE
            val s = if (year) YearMonth.of(from.year, i + 1).month.getDisplayName(style, Lang.regional) else first.plus(i.toLong()).getDisplayName(style, Lang.regional)
            fun of(st: TextStyle) = measurer.measure(s, st, maxLines = 1, softWrap = false)
            of(name) to of(name.copy(fontWeight = FontWeight.ExtraBold))
        }
    }
    val small = base.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
    val marks = remember(hours, small, lang, low, d) { if (low) emptyList() else (0..hours.hours step hours.every).map { it to measurer.measure(StatsText.hour(hours.hour(it)), small, maxLines = 1, softWrap = false) } }

    val out = with(d) { 3.dp.toPx() }
    val whole = constraints.maxWidth.toFloat()
    val nameW = names.maxOf { it.second.size.width } + with(d) { (if (wide) 20.dp else 12.dp).toPx() }
    val foot = if (low) 0f else with(d) { (25.dp * room).toPx() }
    val laneH = ((constraints.maxHeight - foot - out * 2) / lanes).coerceAtLeast(1f)
    val gap = laneH * if (year) 0.16f else 0.18f
    val field = (whole - nameW - out).coerceAtLeast(1f)
    fun left(minute: Int) = nameW + field * minute / hours.minutes
    /** From the reading side, as every place here is kept, to where it is drawn. */
    fun side(x: Float, w: Float) = if (rtl) whole - x - w else x

    val at = when (span) { StatSpan.Year -> JournalUi.day.monthValue - 1; else -> (JournalUi.day.dayOfWeek.value - first.value + 7) % 7 }
    val least = with(d) { 5.dp.toPx() }
    val placed = remember(played, hours, nameW, field, laneH, rtl, first) {
        if (year) emptyList() else played.flatMap { s ->
            val lane = (s.day.dayOfWeek.value - first.value + 7) % 7
            hours.pieces(s).filter { it.minutes > 0 }.map { p: HourPiece ->
                val w = (field * p.minutes / hours.minutes).coerceAtLeast(least)
                val x = left(p.from).coerceAtMost(whole - out - w)
                PlacedSitting(s, lane, Rect(Offset(side(x, w), out + lane * laneH + gap / 2), Size(w, laneH - gap)))
            }
        }
    }
    // The games played most first: their pictures are there first.
    val keys = remember(played) { mostFirst(played) }
    val months = remember(played, year) { if (year) JournalHours.months(played, from.year) else emptyMap() }
    val most = if (year) (1..12).map { JournalData.month(YearMonth.of(from.year, it)).most?.first } else emptyList()
    val inks = if (year) rememberInks(remember(most) { most.filterNotNull().distinct() }) else emptyMap()
    val arts = if (year) emptyMap() else rememberArts(
        keys, remember(placed) { StatsArt.sizes(placed.map { it.sitting.key to it.rect.size }) },
        // The mountains are one press away, and so is the picture to save: theirs are there.
        whole = remember(keys) { pictured(JournalUi.scene) },
    )
    val plain = if (year) emptyMap() else rememberPlainTiles(keys)
    val arrivals = rememberArrivals(keys, arts)
    val pictures = remember(arts) { arts.mapValues { it.value.asImageBitmap() } }
    val rest = StatsInks.rest
    val top = remember(months) { months.values.maxOfOrNull { it.max() } ?: 0 }

    val y by animateFloatAsState(at.toFloat(), Motion.glide(), label = "hours-y")
    val ring = !JournalUi.inDay
    val day = JournalUi.day
    val on by rememberUpdatedState(day)
    val month = span == StatSpan.Month
    // What a tile without a picture says: where no other lies over it, so it reads. The day in view is over all the others.
    val words = rememberTileWords()
    val under = remember(placed, plain, words, month) {
        if (!month) emptyMap() else placed.filter { plain[it.sitting.key]?.bare == true }.associateWith { p -> words.of(plain.getValue(p.sitting.key), p.rect, placed.filter { it !== p && it.lane == p.lane }.map { it.rect }) }
    }
    val above = remember(placed, plain, words, month, if (month) day else null) {
        val own = placed.filter { !month || it.sitting.day == day }
        own.withIndex().filter { plain[it.value.sitting.key]?.bare == true }.associate { (i, p) -> p to words.of(plain.getValue(p.sitting.key), p.rect, own.drop(i + 1).filter { it.lane == p.lane }.map { it.rect }) }
    }
    fun tap(p: Offset) {
        val lane = ((p.y - out) / laneH).toInt()
        if (lane !in 0 until lanes) return
        if (year) { JournalUi.tapMonth(YearMonth.of(from.year, lane + 1)); return }
        val hit = placed.lastOrNull { it.lane == lane && it.rect.inflate(least).contains(p) }?.sitting?.day
        (hit ?: JournalHours.nearest(on, first.plus(lane.toLong()), from, minOf(to, today)))?.let { JournalUi.tapDay(it) }
    }
    val onTap by rememberUpdatedState(::tap)
    Canvas(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onTap(it) } }) {
        val foots = out + laneH * lanes
        // The hours named stand on a thin line each, behind what was played.
        for (n in 0..hours.hours step hours.every) drawRect(ink.ink.copy(alpha = 0.09f), Offset(side(left(n * 60), 1f), out), Size(1f, foots - out))
        for ((n, l) in marks) {
            val w = l.size.width.toFloat()
            val x = (left(n * 60) - w / 2).coerceIn(0f, (whole - w).coerceAtLeast(0f))
            drawText(l, ink.quiet, Offset(side(x, w), foots + (foot - l.size.height) / 2))
        }
        for (i in 0 until lanes) {
            val l = names[i].let { if (i == at) it.second else it.first }
            val later = if (year) YearMonth.of(from.year, i + 1) > YearMonth.from(today) else span == StatSpan.Week && from.plusDays(i.toLong()) > today
            drawText(l, if (i == at) ink.ink else if (later) ink.quiet.copy(alpha = 0.6f) else ink.quiet, Offset(side(0f, l.size.width.toFloat()), out + laneH * i + (laneH - l.size.height) / 2))
        }
        if (year) for (i in 0 until 12) {
            val sums = months[YearMonth.of(from.year, i + 1)]
            val color = most[i]?.let { inks[it] } ?: rest
            val space = minOf(3.dp.toPx(), field / hours.hours * 0.2f)
            val w = field / hours.hours - space
            for (n in 0 until hours.hours) {
                val much = sums?.get(hours.hour(n)) ?: 0
                // By its root, so an hour with a little is seen beside one with a lot.
                val c = if (much == 0 || top == 0) ink.ink.copy(alpha = 0.055f) else color.copy(alpha = 0.2f + 0.8f * sqrt(much.toFloat() / top))
                drawRoundRect(c, Offset(side(left(n * 60) + space / 2, w), out + laneH * i + gap / 2), Size(w, laneH - gap), CornerRadius(minOf(5.dp.toPx(), laneH * 0.2f)))
            }
        } else {
            fun draw(p: PlacedSitting, says: TileSays?, alpha: Float) = sitting(p.rect, pictures[p.sitting.key], plain[p.sitting.key], says, alpha, arrivals.of(p.sitting.key))
            // A month's weeks lie over one another; the day in view is on top, whole.
            if (month) for (p in placed) if (p.sitting.day != day) draw(p, under[p], 0.42f)
            for (p in placed) if (!month || p.sitting.day == day) draw(p, above[p], 1f)
        }
        if (ring) {
            val line = 2.5.dp.toPx()
            val x = nameW - out * 1.6f
            val w = whole - x - line / 2
            drawRoundRect(ink.part, Offset(side(x, w), out + laneH * y + line / 2), Size(w, laneH - line), CornerRadius(minOf(12.dp.toPx(), laneH * 0.36f)), Stroke(line))
        }
    }
    // What a lane is, for those who hear it.
    for (i in 0 until lanes) {
        val said = if (year) YearMonth.of(from.year, i + 1).let { listOf(JournalText.monthYear(it), formatPlayLong(JournalData.month(it).seconds)) }
            else if (span == StatSpan.Week) from.plusDays(i.toLong()).let { listOf(JournalText.date(it), JournalText.day(days[it])) }
            else listOf(first.plus(i.toLong()).getDisplayName(Named.FULL_STANDALONE, Lang.regional))
        val h = with(d) { laneH.toDp() }
        Box(Modifier.offset(y = with(d) { out.toDp() } + h * i).fillMaxWidth().height(h).semantics {
            contentDescription = said.joinToString(", ")
            onClick { tap(Offset(whole / 2, out + laneH * (i + 0.5f))); true }
        }.testTag(if (year) "journal-month-tile" else "journal-day"))
    }
}

/** [art], as much of it as a stretch of time has room for, or its [plain] tile with what it [says] while there is none; [come]: how far the art has come in over the tile. */
private fun DrawScope.sitting(r: Rect, art: ImageBitmap?, plain: PlainTile?, says: TileSays?, alpha: Float, come: Float) {
    val round = CornerRadius(minOf(9.dp.toPx(), r.height * 0.32f, r.width * 0.45f))
    // A quiet tile is a light on the page and covers nothing; one that steps back is still seen.
    val rest = if (plain?.bare == true) alpha else 0.4f + 0.6f * alpha
    if (art == null) { plain?.let { plainTile(it, says, r, round, rest) }; return }
    // The tile goes as the art comes.
    val seen = alpha * come
    if (come < 1f) plain?.let { plainTile(it, null, r, round, rest * (1f - come)) }
    val path = Path().apply { addRoundRect(RoundRect(r, round)) }
    // Filled: as wide as the picture where the stretch is wide, as high as it where it is short.
    val s = maxOf(r.width / art.width, r.height / art.height)
    val w = (r.width / s).toInt().coerceIn(1, art.width)
    val h = (r.height / s).toInt().coerceIn(1, art.height)
    clipPath(path) {
        drawImage(
            art, IntOffset((art.width - w) / 2, ((art.height - h) * 0.45f).toInt()), IntSize(w, h), IntOffset(r.left.toInt(), r.top.toInt()),
            IntSize(r.width.toInt() + 1, r.height.toInt() + 1), seen, filterQuality = FilterQuality.Medium,
        )
    }
}
