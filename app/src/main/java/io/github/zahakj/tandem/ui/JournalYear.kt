package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Lang
import java.time.YearMonth
import java.time.format.TextStyle as Named
import kotlin.math.abs

/** The year: twelve months, each the art of its most played game, its name and its time under it. */
@Composable
internal fun YearArt(ink: RowInk, modifier: Modifier = Modifier) {
    val dir = if (isRtl) -1 else 1
    BoxWithConstraints(
        modifier.testTag("journal-year").pointerInput(dir) {
            var pulled = 0f
            detectHorizontalDragGestures(onDragStart = { pulled = 0f }, onDragEnd = { if (abs(pulled) > size.width * 0.14f) JournalUi.turn(if (pulled * dir < 0) 1 else -1) }) { c, x -> c.consume(); pulled += x }
        },
    ) {
        val year = JournalUi.day.year
        val across = JournalUi.YEAR_ACROSS
        val rows = 12 / across
        val lang = Lang.revision.intValue
        val room = LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
        val small = maxWidth < 420.dp
        val gap = if (small) 9.dp else 14.dp
        val wordH = (if (small) 20.dp else 26.dp) * room
        val under = if (small) 6.dp else 12.dp
        val w = (maxWidth - gap * (across - 1)) / across
        // As wide as a game's art, or lower where three rows need the room.
        val h = minOf(w * 0.8f, (maxHeight - under * (rows - 1)) / rows - wordH)
        if (h <= 8.dp) return@BoxWithConstraints
        val stepX = w + gap
        val stepY = h + wordH + under
        val at = JournalUi.day.monthValue - 1
        val x by animateFloatAsState((at % across).toFloat(), Motion.glide(), label = "year-x")
        val y by animateFloatAsState((at / across).toFloat(), Motion.glide(), label = "year-y")
        val rtl = isRtl
        val corner = if (small) 10.dp else 14.dp
        val base = LocalTextStyle.current
        val measurer = rememberTextMeasurer(cacheSize = 32)
        val time = base.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
        val space = with(LocalDensity.current) { (w - 12.dp).toPx() }
        for (i in 0 until 12) key(i) {
            val month = YearMonth.of(year, i + 1)
            val sum = JournalData.month(month)
            val on = i == at
            val later = month > YearMonth.from(JournalData.today)
            val most = sum.most?.first
            Box(
                Modifier.offset(stepX * (i % across), stepY * (i / across)).size(w, h + wordH).plainTap { JournalUi.tapMonth(month) }
                    .semantics { contentDescription = listOf(JournalText.monthYear(month), formatPlayLong(sum.seconds)).joinToString(", ") }.testTag("journal-month-tile"),
            ) {
                Box(Modifier.fillMaxWidth().height(h).clip(rounded(corner)).background(ink.ink.copy(alpha = if (later) 0.05f else 0.09f))) { if (most != null) key(most) { DayArt(most) } }
                Row(Modifier.fillMaxWidth().align(Alignment.BottomStart).height(wordH).padding(horizontal = 2.dp), verticalAlignment = Alignment.Bottom) {
                    val name = remember(month, lang) { month.month.getDisplayName(Named.SHORT_STANDALONE, Lang.regional) }
                    Text(
                        name, Modifier.weight(1f), color = if (on) ink.ink else if (later) ink.quiet.copy(alpha = 0.6f) else ink.quiet, fontSize = if (small) 12.sp else 15.sp, lineHeight = if (small) 16.sp else 20.sp,
                        fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold, maxLines = 1, softWrap = false,
                    )
                    // To the whole hour where the month's name leaves no room for more; the list says it to the minute.
                    if (sum.seconds > 0 && !small) {
                        val said = StatsText.hours(sum.seconds)
                        val named = measurer.measure(name, time.copy(fontWeight = FontWeight.ExtraBold), maxLines = 1, softWrap = false).size.width
                        val fits = sum.seconds < 3600 || named + measurer.measure(said, time, maxLines = 1, softWrap = false).size.width <= space
                        Text(if (fits) said else StatsText.hours((sum.seconds + 1800) / 3600 * 3600), color = ink.quiet, style = time, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        // Over the pictures, so it is whole on its way too.
        if (!JournalUi.inDay) Box(Modifier.fillMaxSize().drawBehind {
            val out = 4.5.dp.toPx()
            val left = stepX.toPx() * x
            drawRoundRect(ink.part, Offset((if (rtl) size.width - left - w.toPx() else left) - out, stepY.toPx() * y - out), Size(w.toPx() + out * 2, h.toPx() + out * 2), CornerRadius(corner.toPx() + out), Stroke(2.5.dp.toPx()))
        })
    }
}
