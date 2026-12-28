package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.HourTile
import io.github.zahakj.tandem.data.StatHours
import io.github.zahakj.tandem.data.StatPage
import io.github.zahakj.tandem.data.StatSpan
import java.time.LocalDate
import java.time.format.TextStyle as DayStyle
import kotlin.math.max
import kotlin.math.min

/*
 * The hours: a column a day under the sky of that hour, and each sitting where it began, as tall as it was long. The
 * time before is outlined. A year is a row a month and a square a day, in the colour of the day's main game.
 */

private val SKY = listOf(0f to 0xFF0B0A1E, 5f to 0xFF231D4A, 7f to 0xFFC98A8E, 10f to 0xFF7FAEDB, 16f to 0xFF5E86B8, 18.5f to 0xFFF0A070, 20.5f to 0xFF7A4A86, 22.5f to 0xFF231D4A, 24f to 0xFF0B0A1E)
private fun skyAt(h: Float): Color {
    val i = SKY.indexOfLast { it.first <= h }.coerceIn(0, SKY.size - 2)
    val (a, x) = SKY[i]; val (b, y) = SKY[i + 1]
    return lerp(Color(x), Color(y), ((h - a) / (b - a)).coerceIn(0f, 1f))
}

@Composable
internal fun HoursView(page: StatPage, withBefore: Boolean, inks: Map<String, Color>, arts: Map<String, Bitmap>, focus: String?, small: Boolean, modifier: Modifier = Modifier, still: Boolean = Motion.still, tap: (LocalDate) -> Unit = {}) {
    val time = page.time
    val version = StatsData.version
    val lang = Lang.revision.intValue
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val rtl = isRtl
    val text = Palette.Text
    val muted = Palette.Muted
    val later = StatsInks.later
    val deep = Palette.NightDeep.copy(alpha = 1f)
    val rest = StatsInks.rest
    val none = StatsInks.none.copy(alpha = 1f)
    val dark = Themes.live.dark
    val base = LocalTextStyle.current
    val plain = base.copy(fontSize = if (small) 10.sp else 12.sp, lineHeight = if (small) 13.sp else 16.sp, fontWeight = FontWeight.Bold)
    val strong = plain.copy(fontSize = if (small) 11.sp else 13.sp, fontWeight = FontWeight.Black)
    val grow = remember(page) { Animatable(if (still) 1f else 0.05f) }
    LaunchedEffect(page) { if (grow.value < 1f) grow.animateTo(1f, tween(420)) }
    val onTap by rememberUpdatedState(tap)
    fun line(s: String, style: TextStyle) = measurer.measure(s, style, maxLines = 1, softWrap = false)
    fun even(l: List<String>, style: TextStyle, room: Float): List<TextLayoutResult>? {
        val all = l.map { line(it, style) }
        val k = room / (all.maxOfOrNull { it.size.width } ?: 1).coerceAtLeast(1)
        return if (k >= 1f) all else if (k < 0.66f) null else l.map { line(it, style.copy(fontSize = style.fontSize * k)) }
    }
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val gap = with(density) { 6.dp.toPx() }
        if (time.span == StatSpan.Year) {
            val days = remember(page, version) { StatsData.mounts.days.filter { it.from in time }.associateBy { it.from } }
            val most = days.values.maxOfOrNull { it.seconds } ?: 1L
            val months = (0..11).map { time.from.plusMonths(it.toLong()) }
            if (small) {
                MonthsView(page, days, most, inks, focus, { grow.value }, plain, rest, Modifier.fillMaxSize()) { onTap(it) }
                return@BoxWithConstraints
            }
            val names = remember(page, lang, plain) { months.map { line(it.month.getDisplayName(DayStyle.SHORT_STANDALONE, Lang.locale), plain) } }
            val sums = remember(page, version, lang, strong) { months.map { m -> days.values.filter { it.from.month == m.month }.sumOf { it.seconds }.let { if (it > 0) line(StatsText.hours(it), strong) else null } } }
            val lx = names.maxOf { it.size.width } + gap * 1.5f
            val rx = (sums.maxOfOrNull { it?.size?.width ?: 0 } ?: 0) + gap * 1.5f
            val pitch = min((w - lx - rx) / 31f, h / 12f)
            val row = max(pitch, min(h / 12f, pitch * 1.5f))
            val top = (h - row * 12) / 2
            Canvas(Modifier.fillMaxSize().testTag("stats-hours").pointerInput(page, rtl) {
                detectTapGestures { p ->
                    val x = if (rtl) size.width - p.x else p.x
                    val m = ((p.y - top) / row).toInt(); val d = ((x - lx) / pitch).toInt() + 1
                    if (m in 0..11 && d in 1..31) onTap(time.from.plusMonths(m.toLong()).let { it.withDayOfMonth(d.coerceAtMost(it.lengthOfMonth())) })
                }
            }) {
                val cs = pitch * 0.84f
                for ((i, m) in months.withIndex()) {
                    val y = top + i * row
                    fun at(x: Float, wide: Float) = if (rtl) size.width - x - wide else x
                    val now = m.month == StatsData.today.month && m.year == StatsData.today.year
                    drawText(names[i], if (now) text else muted, Offset(at(lx - gap * 1.5f - names[i].size.width, names[i].size.width.toFloat()), y + (row - names[i].size.height) / 2))
                    for (d in 1..m.lengthOfMonth()) {
                        val day = m.withDayOfMonth(d)
                        val b = days[day]
                        val x = at(lx + (d - 1) * pitch, cs)
                        val c = b?.bands?.firstOrNull()?.let { inks[it.key] ?: rest }
                        val seen = ((grow.value * 1.6f - (i * 31 + d) / 372f * 0.6f)).coerceIn(0f, 1f)
                        val dim = if (focus != null && b != null && b.bands.none { it.key == focus }) 0.25f else 1f
                        val of = if (focus != null && b != null && b.bands.any { it.key == focus }) inks[focus] ?: text else c
                        drawRoundRect(if (of == null) none else lerp(deep, of, 0.5f + 0.5f * (b!!.seconds.toFloat() / most)), Offset(x, y + (row - cs) / 2), Size(cs, cs), CornerRadius(cs * 0.22f), alpha = if (of == null) (if (day > StatsData.today) 0.35f else 0.8f) else seen * dim)
                    }
                    sums[i]?.let { drawText(it, text, Offset(at(lx + 31 * pitch + gap, it.size.width.toFloat()), y + (row - it.size.height) / 2), alpha = grow.value) }
                }
            }
            return@BoxWithConstraints
        }
        val n = time.length
        val tiles = remember(page, version) { StatHours.tiles(StatsData.days.values.filter { it.date in time && it.date <= StatsData.today }, JournalData.zone).filter { it.day in time } }
        val outlines = remember(page, version, withBefore) {
            if (!withBefore) emptyList() else StatHours.tiles(StatsData.days.values.filter { it.date in time.before }, JournalData.zone).filter { it.day in time.before }
                .mapNotNull { o -> val i = (o.day.toEpochDay() - time.before.from.toEpochDay()).toInt(); if (i < n) i to o else null }
        }
        val axis = remember(tiles, outlines) { StatHours.axis(tiles + outlines.map { it.second }) }
        val hours = remember(axis, lang, plain) { (axis.first..axis.last step 3).map { it to line(StatsText.hour(it % 24), plain) } }
        val lx = hours.maxOf { it.second.size.width } + gap
        val col = (w - lx) / n
        val week = time.span == StatSpan.Week
        val heads = remember(page, lang, col, plain) {
            if (week) (0..6).map { time.from.plusDays(it.toLong()).dayOfWeek }.let { l -> even(l.map { it.getDisplayName(DayStyle.SHORT_STANDALONE, Lang.locale) }, plain, col - gap) ?: l.map { line(it.getDisplayName(DayStyle.NARROW_STANDALONE, Lang.locale), plain) } }.withIndex().toList()
            else (0 until n step 7).map { IndexedValue(it, line(Dates.dayNumber(time.from.plusDays(it.toLong())), plain)) }
        }
        val played = remember(page, version) { (0 until n).associateWith { StatsData.days[time.from.plusDays(it.toLong())]?.seconds ?: 0L }.filter { it.value > 0 && it.key < n } }
        val foot = remember(page, version, lang, col, strong) { if (!week) null else played.keys.toList().let { k -> (even(k.map { formatPlayLong(played.getValue(it)) }, strong, col - gap / 2) ?: even(k.map { StatsText.hours(played.getValue(it)) }, strong, col - gap / 2))?.let { k.zip(it) } } }
        val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
        val sky = remember(axis) { (0..24).map { it / 24f to skyAt(axis.first + (axis.last - axis.first) * it / 24f) }.toTypedArray() }
        val head = heads.maxOf { it.value.size.height } + gap
        val low = if (foot != null) (foot.maxOfOrNull { it.second.size.height } ?: 0) + gap else 0f
        val high = h - head - low
        val light = remember(sky, head, high) { Brush.verticalGradient(*sky, startY = head, endY = head + high) }
        val field = remember(lx, w, head, high, rtl, density) { Path().apply { addRoundRect(RoundRect(if (rtl) 0f else lx, head, if (rtl) w - lx else w, head + high, CornerRadius(with(density) { 14.dp.toPx() }))) } }
        val dash = remember(density) { with(density) { Stroke(1.3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))) } }
        val edge = remember(density) { with(density) { Stroke(2.dp.toPx()) } }
        val body = remember { Path() }
        Canvas(Modifier.fillMaxSize().testTag("stats-hours").pointerInput(page, rtl) {
            detectTapGestures { p -> val i = (((if (rtl) size.width - p.x else p.x) - lx) / col).toInt(); if (i in 0 until n) onTap(time.from.plusDays(i.toLong())) }
        }) {
            fun at(x: Float, wide: Float) = if (rtl) size.width - x - wide else x
            fun y(hour: Float) = head + (hour - axis.first) / (axis.last - axis.first) * high
            for ((i, l) in heads) {
                val day = time.from.plusDays(i.toLong())
                val x = lx + (i + 0.5f) * col - l.size.width / 2f
                drawText(l, if (day == StatsData.today) text else if (day > StatsData.today) later else muted, Offset(at(x.coerceAtMost(w - l.size.width), l.size.width.toFloat()), 0f))
            }
            for ((hour, l) in hours) drawText(l, muted, Offset(at(lx - gap - l.size.width, l.size.width.toFloat()), (y(hour.toFloat()) - l.size.height / 2f).coerceIn(head - gap / 2, size.height - low - l.size.height + gap / 2)))
            clipPath(field) {
                drawRect(light, Offset(0f, head), Size(w, high))
                for ((hour, _) in hours) drawRect(Color.White, Offset(0f, y(hour.toFloat())), Size(w, 1f), alpha = 0.16f)
                for (i in 1 until n) drawRect(Color.Black, Offset(at(lx + i * col, 1f), head), Size(1.dp.toPx(), high), alpha = 0.22f)
                // The days to come: darker by night, paper on a light look.
                val first = (StatsData.today.toEpochDay() - time.from.toEpochDay() + 1).coerceIn(0L, n.toLong()).toInt()
                if (first < n) drawRect(if (dark) Color.Black else deep, Offset(at(lx + first * col, (n - first) * col), head), Size((n - first) * col, high), alpha = if (dark) 0.42f else 0.74f)
                val round = min(7.dp.toPx(), col * 0.2f)
                for ((i, o) in outlines) drawRoundRect(if (dark || i < first) Color.White else text, Offset(at(lx + (i + 0.08f) * col, col * 0.84f), y(o.start)), Size(col * 0.84f, max(2f, y(o.end) - y(o.start))), CornerRadius(round), style = dash, alpha = 0.6f * grow.value)
                for (tile in tiles) {
                    val i = (tile.day.toEpochDay() - time.from.toEpochDay()).toInt()
                    tile(tile, dark, at(lx + (i + 0.13f) * col, col * 0.74f), y(tile.start), col * 0.74f, (y(tile.end) - y(tile.start)) * grow.value, round, inks[tile.key] ?: rest, arts[tile.key].takeIf { week }, paint, body, edge, focus == null || focus == tile.key)
                }
            }
            foot?.forEach { (i, l) -> drawText(l, text, Offset(at(lx + (i + 0.5f) * col - l.size.width / 2f, l.size.width.toFloat()), size.height - l.size.height), alpha = grow.value) }
        }
    }
}

/** The year on one screen: twelve small calendars, so a day is large enough to see. */
@Composable
private fun MonthsView(page: StatPage, days: Map<LocalDate, io.github.zahakj.tandem.data.Mount>, most: Long, inks: Map<String, Color>, focus: String?, grow: () -> Float, style: TextStyle, rest: Color, modifier: Modifier, tap: (LocalDate) -> Unit) {
    val first = JournalData.first
    val measurer = rememberTextMeasurer()
    val rtl = isRtl
    val lang = Lang.revision.intValue
    val months = remember(page) { (0..11).map { page.time.from.plusMonths(it.toLong()) } }
    val names = remember(page, lang, style) { months.map { measurer.measure(it.month.getDisplayName(DayStyle.SHORT_STANDALONE, Lang.locale), style, maxLines = 1, softWrap = false) } }
    val deep = Palette.NightDeep.copy(alpha = 1f)
    val none = StatsInks.none.copy(alpha = 1f)
    val text = Palette.Text
    val muted = Palette.Muted
    BoxWithConstraints(modifier.testTag("stats-hours")) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val label = names.maxOf { it.size.height }.toFloat()
        // Three or four side by side, whichever gives the larger days.
        fun pitch(cols: Int) = min(w / (cols * 8 - 1), (h / (12 / cols) - label) / 6.6f)
        val cols = if (pitch(4) >= pitch(3)) 4 else 3
        val p = pitch(cols)
        val across = if (cols > 1) (w - 7 * p) / (cols - 1) else 0f
        val down = h / (12 / cols)
        fun place(d: LocalDate): Offset {
            val m = d.monthValue - 1
            val i = (page.time.from.plusMonths(m.toLong()).dayOfWeek.value - first.value + 7) % 7 + d.dayOfMonth - 1
            return Offset(m % cols * across + i % 7 * p, m / cols * down + label + i / 7 * p)
        }
        Canvas(Modifier.fillMaxSize().pointerInput(page, rtl) {
            detectTapGestures { at ->
                val x = if (rtl) size.width - at.x else at.x
                var d = page.time.from
                while (d in page.time) { val o = place(d); if (x >= o.x && x < o.x + p && at.y >= o.y && at.y < o.y + p) { tap(d); break }; d = d.plusDays(1) }
            }
        }) {
            val cs = p * 0.84f
            fun left(x: Float, wide: Float) = if (rtl) size.width - x - wide else x
            for ((i, m) in months.withIndex()) {
                val now = m.month == StatsData.today.month && m.year == StatsData.today.year
                drawText(names[i], if (now) text else muted, Offset(left(i % cols * across, names[i].size.width.toFloat()), i / cols * down))
                for (n in 1..m.lengthOfMonth()) {
                    val d = m.withDayOfMonth(n)
                    val o = place(d)
                    val b = days[d]
                    val mine = focus != null && b != null && b.bands.any { it.key == focus }
                    val c = if (mine) inks[focus] ?: text else b?.bands?.firstOrNull()?.let { inks[it.key] ?: rest }
                    val seen = (grow() * 1.6f - (i * 31 + n) / 372f * 0.6f).coerceIn(0f, 1f)
                    drawRoundRect(if (c == null) none else lerp(deep, c, 0.5f + 0.5f * (b!!.seconds.toFloat() / most)), Offset(left(o.x, cs), o.y), Size(cs, cs), CornerRadius(cs * 0.22f), alpha = if (c == null) (if (d > StatsData.today) 0.35f else 0.8f) else seen * if (focus != null && !mine) 0.25f else 1f)
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.tile(t: HourTile, dark: Boolean, x: Float, y: Float, w: Float, h: Float, round: Float, c: Color, art: Bitmap?, paint: Paint, p: Path, edge: Stroke, lit: Boolean) {
    // A few minutes are still a line to see.
    val high = max(h, 2.dp.toPx())
    val r = min(round, high / 2)
    val a = if (lit) 1f else 0.28f
    if (art == null || high < 6.dp.toPx()) {
        drawRoundRect(c, Offset(x, y), Size(w, high), CornerRadius(r), alpha = a)
        // The deep colors of a light look need an edge on this sky.
        val line = min(1.dp.toPx(), w * 0.2f)
        if (!dark && high > 4 * line) drawRoundRect(Color.White, Offset(x + line / 2, y + line / 2), Size(w - line, high - line), CornerRadius(r), alpha = 0.75f * a, style = Stroke(line))
        return
    }
    p.reset(); p.addRoundRect(RoundRect(x, y, x + w, y + high, CornerRadius(r)))
    clipPath(p) {
        val k = max(w / art.width, high / art.height)
        val sw = w / k; val sh = high / k
        val sx = (art.width - sw) / 2; val sy = (art.height - sh) / 2
        paint.alpha = (a * 255).toInt()
        drawContext.canvas.nativeCanvas.drawBitmap(art, Rect(sx.toInt(), sy.toInt(), (sx + sw).toInt(), (sy + sh).toInt()), RectF(x, y, x + w, y + high), paint)
        paint.alpha = 255
    }
    drawPath(p, c, alpha = a, style = edge)
}
