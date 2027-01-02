package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.data.Widget
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * The clock's faces that fill their tile and say nothing but the time, unless asked: three dials and four ways of
 * digits. A minute is the only thing they wait for; with seconds on, only the second hand (or the seconds' own
 * digits) is drawn again, once a second, and not at all while Tandem is away or the screen is off.
 */
internal object ClockFaces {
    val styles = listOf(
        WidgetStyle("digital", R.string.widgets_opt_style_digital, tint = false),
        WidgetStyle("analog", R.string.widgets_opt_style_analog, tint = false),
        WidgetStyle("big", R.string.widgets_opt_style_big, tint = false),
        WidgetStyle("dial", R.string.widgets_style_dial),
        WidgetStyle("numerals", R.string.widgets_style_numerals),
        WidgetStyle("blocks", R.string.widgets_style_blocks),
        WidgetStyle("dots", R.string.widgets_style_dots),
        WidgetStyle("number", R.string.widgets_style_number),
        WidgetStyle("flip", R.string.widgets_style_flip),
        WidgetStyle("pixel", R.string.widgets_style_pixel),
    )
    private val OLD = setOf("digital", "analog", "big")
    private val DIALS = setOf("dial", "numerals", "blocks")

    fun own(style: String): Boolean = style !in OLD

    private fun styleOf(w: Widget) = WidgetStyles.of(w)?.id.orEmpty()

    val options = listOf(
        WidgetOption("hours", R.string.widgets_opt_hours, listOf("system" to R.string.widgets_opt_hours_system, "12" to R.string.widgets_opt_hours_12, "24" to R.string.widgets_opt_hours_24), "system").only { styleOf(it) !in DIALS },
        // A hand can sweep; digits only count.
        WidgetOption("seconds", R.string.widgets_opt_seconds, listOf("off" to R.string.common_off, "on" to R.string.widgets_seconds_tick, "sweep" to R.string.widgets_seconds_sweep), "off").only { styleOf(it) in DIALS },
        toggleOption("seconds", R.string.widgets_opt_seconds, false).only { styleOf(it).let { s -> s !in DIALS && s != "big" } }.reading { if (it == "sweep") "on" else it },
        toggleOption("date", R.string.widgets_opt_date, true).only { !own(styleOf(it)) },
        toggleOption("weekday", R.string.widgets_opt_weekday, false).only { own(styleOf(it)) },
        toggleOption("day", R.string.widgets_opt_date, false).only { own(styleOf(it)) },
    )

    /** How the seconds of [w] go: "off", "on" (a step at a time) or "sweep". Only a dial sweeps; a sweep chosen there counts in any other style. */
    fun seconds(w: Widget): String {
        val style = styleOf(w)
        return when (w.options["seconds"]) {
            "on" -> if (style == "big") "off" else "on"
            "sweep" -> if (style in DIALS) "sweep" else if (style == "big") "off" else "on"
            else -> "off"
        }
    }
}

/**
 * The time for a clock with seconds, for a draw or a small text to read: on the second, as long as Tandem is in front.
 * [sweep]: on every frame, until nobody has used Tandem for a while ([Ambient.settled]); from then on by the second too.
 */
@Composable
internal fun rememberClockTick(sweep: Boolean): LongState {
    val owner = LocalLifecycleOwner.current
    val glide = sweep && !Motion.still && !Ambient.settled
    val out = remember { mutableLongStateOf(WallClock.now().let { if (glide) it else it - it % 1000 }) }
    LaunchedEffect(owner, glide) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val now = WallClock.now()
                if (glide) { out.longValue = now; androidx.compose.runtime.withFrameNanos { } }
                else {
                    // A sweep that comes to rest waits for the next second: the hand never goes back.
                    val whole = now - now % 1000
                    if (out.longValue - whole !in 1L..999L) out.longValue = whole
                    kotlinx.coroutines.delay(1005 - now % 1000)
                }
            }
        }
    }
    return out
}

/** The time a clock draws and, with [seconds] on ([ClockFaces.seconds]), what its seconds read. Both go by one tick, so they never disagree. */
@Composable
internal fun rememberClock(seconds: String): Pair<Long, LongState?> {
    if (seconds == "off") return rememberNow(60_000) to null
    val tick = rememberClockTick(seconds == "sweep")
    val minute by remember(tick) { derivedStateOf { tick.longValue.let { it - it % 60_000 } } }
    return minute to tick
}

/** The second of its minute, a sweep's in parts. */
internal val LongState.second: Float get() = (longValue % 60_000) / 1000f

@Composable
internal fun FaceWidget(s: WidgetScope, m: Modifier, onClick: (Int) -> Unit) {
    val ctx = LocalContext.current
    val (ms, second) = rememberClock(ClockFaces.seconds(s.widget))
    val now = remember(ms) { LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault()) }
    val is24 = when (s.opt("hours")) { "12" -> false; "24" -> true; else -> android.text.format.DateFormat.is24HourFormat(ctx) }
    val full = listOfNotNull(
        now.format(DateTimeFormatter.ofPattern("EEEE", Lang.locale)).takeIf { s.on("weekday") },
        Dates.lines(ms, DateKind.WidgetDayMonth).first.takeIf { s.on("day") },
    )
    // Most of it is drawn, not written: said once, as a time.
    val said = (listOfNotNull(Clock.format(java.util.Date(ms), if (is24) "24" else "12")) + full).joinParts()
    WidgetCard(s, m, onClick = onClick) { _, _ ->
        BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics { contentDescription = said }) {
            val pad = (min(maxWidth, maxHeight) * 0.07f).coerceIn(4.dp, 14.dp)
            val w = maxWidth - pad * 2
            val h = maxHeight - pad * 2
            val square = s.style in setOf("dial", "numerals", "blocks", "dots")
            val tint = s.tint()
            val quiet = s.quiet()
            // Where two lines would leave the face too little, the day and the date share one.
            val lines = if (full.size == 2 && h < 100.dp && !(square && w > h * 1.6f)) listOf(now.format(DateTimeFormatter.ofPattern(if (Lang.locale.language in setOf("ar", "ja", "zh")) android.text.format.DateFormat.getBestDateTimePattern(Lang.locale, "EEEd") else "EEE d", Lang.locale))) else full
            val longest = lines.maxByOrNull { it.length }.orEmpty()
            val face = @Composable { fw: Dp, fh: Dp -> Face(s.style, now, is24, second, tint, quiet, WidgetStyles.color(s.widget) != null, fw, fh) }
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                // The date beside a dial where the tile is long, else under the face: always there when asked for.
                if (lines.isEmpty()) face(w, h)
                else if (square && w > h * 1.6f) Row(verticalAlignment = Alignment.CenterVertically) {
                    face(h, h)
                    Spacer(Modifier.width(pad))
                    val room = w - h - pad
                    val each = (h / (lines.size + 1)).coerceAtMost(room * 0.28f)
                    Column(Modifier.width(room)) { lines.forEachIndexed { i, l -> DateLine(l, longest, room, each, if (i == 0) Palette.Text else quiet, Alignment.CenterStart) } }
                } else {
                    val each = (h * (if (lines.size == 1) 0.2f else 0.13f)).coerceIn(10.dp, 26.dp)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        face(w, h - each * lines.size - pad / 2)
                        Spacer(Modifier.height(pad / 2))
                        lines.forEachIndexed { i, l -> DateLine(l, longest, w, each, if (i == 0) Palette.Text else quiet, Alignment.Center) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DateLine(text: String, longest: String, w: Dp, h: Dp, color: Color, at: Alignment) =
    BigLine(text, w, h * 0.8f, color, FontWeight.Bold, Modifier.size(w, h), model = longest, alignment = at)

/** The time in [style], filling [w] by [h]. Clocks and digits run from the left in every language. */
@Composable
private fun Face(style: String, now: LocalDateTime, is24: Boolean, second: LongState?, tint: Color, quiet: Color, chosen: Boolean, w: Dp, h: Dp) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    val hours = now.format(DateTimeFormatter.ofPattern(if (is24) "HH" else "h", Lang.locale))
    val mins = now.format(DateTimeFormatter.ofPattern("mm", Lang.locale))
    Box(Modifier.size(w, h), contentAlignment = Alignment.Center) {
        when (style) {
            "numerals", "blocks", "dial" -> DialFace(style, now, second, tint, quiet, min(w, h))
            "dots" -> Dots("$hours:$mins", now.minute, second, tint, quiet, min(w, h))
            "flip" -> Flip(hours, mins, second, if (chosen) tint else Palette.Text, w, h)
            "pixel" -> Pixels(hours, mins, second, tint, w * 0.94f, h)
            // The largest digits there are: on one line where the tile is long, else the hours over the minutes.
            else -> if (w < h * 1.7f) {
                val third = if (second != null) h * 0.18f else 0.dp
                val each = (h - third) / 2
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BigLine(hours, w, each * 0.94f, Palette.Text, FontWeight.Black, Modifier.size(w, each), model = "00")
                    BigLine(mins, w, each * 0.94f, tint, FontWeight.Black, Modifier.size(w, each), model = "00")
                    if (second != null) Seconds(second, quiet, w, third * 0.8f, Modifier.size(w, third))
                }
            } else {
                val model = if (hours.length == 1) "0:00" else "00:00"
                if (second == null) BigLine("$hours:$mins", w, h, tint, FontWeight.Black, model = model)
                else {
                    val tail = w * 0.2f
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BigLine("$hours:$mins", w - tail, h, tint, FontWeight.Black, model = model)
                        Seconds(second, quiet, tail * 0.84f, h, Modifier.size(tail, h))
                    }
                }
            }
        }
    }
}

private fun twoDigits(second: LongState): String = "%02d".format(java.util.Locale.ROOT, second.second.toInt())

/** The seconds' digits, the only thing that is made again when one passes. */
@Composable
private fun Seconds(second: LongState, color: Color, w: Dp, h: Dp, modifier: Modifier) =
    BigLine(twoDigits(second), w, h, color, FontWeight.Bold, modifier.graphicsLayer(), model = "00")

private fun at(c: Offset, r: Float, deg: Float): Offset = Math.toRadians(deg.toDouble()).let { c + Offset(sin(it).toFloat(), -cos(it).toFloat()) * r }

/** A dial with hands: thin lines ("dial"), twelve numerals, or heavy blocks. The second hand has a canvas of its own. */
@Composable
private fun DialFace(style: String, now: LocalDateTime, second: LongState?, tint: Color, quiet: Color, side: Dp) {
    val ink = Palette.Text
    val measurer = rememberTextMeasurer()
    val type = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
    val fontScale = LocalDensity.current.fontScale
    Box(Modifier.size(side)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            val c = center
            val thin = max(1.dp.toPx(), r * 0.022f)
            val small = r < 44.dp.toPx()
            when (style) {
                "numerals" -> {
                    if (!small) for (i in 0 until 60) drawLine(if (i % 5 == 0) ink else quiet.copy(alpha = 0.7f), at(c, r * 0.985f, i * 6f), at(c, r * (if (i % 5 == 0) 0.92f else 0.95f), i * 6f), if (i % 5 == 0) thin else thin * 0.6f, StrokeCap.Round)
                    // A very small dial keeps the four that matter, large enough to read.
                    for (n in 1..12) if (!small || n % 3 == 0) numeral(measurer, "$n", type.tight((r * (if (small) 0.34f else 0.22f) / density / fontScale).let { androidx.compose.ui.unit.TextUnit(it, androidx.compose.ui.unit.TextUnitType.Sp) }), if (n % 3 == 0) ink else quiet, at(c, r * (if (n >= 10 && !small) 0.735f else 0.76f), n * 30f))
                }
                "blocks" -> for (i in 0 until 12) {
                    val main = i % 3 == 0
                    val bw = r * (if (main) 0.15f else 0.075f)
                    val bh = r * (if (main) 0.24f else 0.16f)
                    rotate(i * 30f, c) { drawRoundRect(if (main) tint else quiet, Offset(c.x - bw / 2, c.y - r * 0.985f), Size(bw, bh), CornerRadius(bw * 0.22f)) }
                }
                else -> for (i in 0 until 12) {
                    val main = i % 3 == 0
                    drawLine(if (main) ink else quiet, at(c, r * 0.965f, i * 30f), at(c, r * (if (main) 0.82f else 0.89f), i * 30f), thin * (if (main) 1.7f else 1.2f), StrokeCap.Round)
                }
            }
            val minute = now.minute * 6f
            val hour = (now.hour % 12) * 30f + now.minute * 0.5f
            when (style) {
                "numerals" -> { leaf(hour, r * 0.46f, r * 0.085f, ink); leaf(minute, r * 0.66f, r * 0.065f, ink); drawCircle(tint, r * 0.055f, c) }
                "blocks" -> { slab(hour, r * 0.46f, r * 0.15f, ink); slab(minute, r * 0.68f, r * 0.1f, ink); drawCircle(tint, r * 0.05f, c) }
                else -> {
                    drawLine(ink, at(c, -r * 0.0f, hour), at(c, r * 0.5f, hour), r * 0.085f, StrokeCap.Round)
                    drawLine(ink, c, at(c, r * 0.76f, minute), r * 0.055f, StrokeCap.Round)
                    drawCircle(tint, r * 0.075f, c)
                }
            }
        }
        // Read in the draw: a second passes without the dial or anything round it being drawn or composed again.
        if (second != null) Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val sec = second.second
            val r = size.minDimension / 2
            val width = max(1.dp.toPx(), r * 0.022f)
            drawLine(tint, at(center, -r * 0.16f, sec * 6f), at(center, r * 0.84f, sec * 6f), width, StrokeCap.Round)
            drawCircle(tint, r * 0.05f, center)
        }
    }
}

private fun DrawScope.numeral(measurer: TextMeasurer, text: String, style: androidx.compose.ui.text.TextStyle, color: Color, at: Offset) {
    val t = measurer.measure(text, style, maxLines = 1, softWrap = false)
    drawText(t, color, Offset(at.x - t.size.width / 2f, at.y - t.size.height / 2f))
}

/** A hand that swells and comes to a point. */
private fun DrawScope.leaf(deg: Float, len: Float, wide: Float, color: Color) = rotate(deg, center) {
    val c = center
    drawPath(Path().apply {
        moveTo(c.x - wide * 0.28f, c.y)
        cubicTo(c.x - wide * 0.4f, c.y - len * 0.3f, c.x - wide * 0.75f, c.y - len * 0.55f, c.x, c.y - len)
        cubicTo(c.x + wide * 0.75f, c.y - len * 0.55f, c.x + wide * 0.4f, c.y - len * 0.3f, c.x + wide * 0.28f, c.y)
        close()
    }, color)
}

private fun DrawScope.slab(deg: Float, len: Float, wide: Float, color: Color) = rotate(deg, center) {
    drawRoundRect(color, Offset(center.x - wide / 2, center.y - len), Size(wide, len + wide * 0.7f), CornerRadius(wide * 0.22f))
}

/** The time in the middle of sixty dots, lit up to the minute. */
@Composable
private fun Dots(time: String, minute: Int, second: LongState?, tint: Color, quiet: Color, side: Dp) {
    val ink = Palette.Text
    Box(Modifier.size(side), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            val dot = r * 0.034f
            for (i in 0 until 60) {
                val lit = i <= minute
                drawCircle(if (lit) tint else quiet.copy(alpha = 0.45f), if (i % 5 == 0) dot * 1.35f else dot, at(center, r * 0.95f, i * 6f))
            }
        }
        if (second != null) Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val sec = second.second
            val r = size.minDimension / 2
            drawCircle(ink, r * 0.06f, at(center, r * 0.95f, floor(sec) * 6f))
        }
        BigLine(time, side * 0.7f, side * 0.5f, ink, FontWeight.Black, model = if (time.length == 4) "0:00" else "00:00")
    }
}

// ---------------------------------------------------------------- flip cards

@Composable
private fun Flip(hours: String, mins: String, second: LongState?, ink: Color, w: Dp, h: Dp) {
    val n = if (second != null) 3 else 2
    val upright = h > w * 1.15f
    val gap = (min(w, h) * 0.05f).coerceAtLeast(3.dp)
    val long = ((if (upright) h else w) - gap * (n - 1)) / n
    val cw = if (upright) min(w, long * 1.25f) else long
    val ch = if (upright) min(long, w * 1.1f) else min(h, long * 1.5f)
    val all = @Composable { FlipCard(hours, ink, cw, ch); FlipCard(mins, ink, cw, ch); if (second != null) SecondsCard(second, ink, cw, ch) }
    if (upright) Column(verticalArrangement = Arrangement.spacedBy(gap)) { all() } else Row(horizontalArrangement = Arrangement.spacedBy(gap)) { all() }
}

@Composable
private fun SecondsCard(second: LongState, ink: Color, w: Dp, h: Dp) = FlipCard(twoDigits(second), ink, w, h)

/** Two digits on a card that folds over its middle when they change. At rest ([Ambient.settled]) they change at once: the seconds would fold for ever. */
@Composable
private fun FlipCard(text: String, ink: Color, w: Dp, h: Dp) {
    var shown by remember { mutableStateOf(text) }
    val turn = remember { Animatable(1f) }
    val still = Motion.still || Ambient.settled
    val before = shown
    LaunchedEffect(text) {
        if (text == shown) return@LaunchedEffect
        if (still) { shown = text; return@LaunchedEffect }
        turn.snapTo(0f)
        turn.animateTo(1f, tween(420))
        shown = text
    }
    val moving = before != text && !still
    Box(Modifier.size(w, h)) {
        if (!moving) CardFace(text, ink, w, h, null)
        else {
            CardFace(text, ink, w, h, true)
            CardFace(before, ink, w, h, false)
            // The upper half falls: the old digits down to the middle, the new ones on its back from there.
            Box(Modifier.graphicsLayer { alpha = if (turn.value < 0.5f) 1f else 0f; rotationX = -180f * turn.value; cameraDistance = 14f }) { CardFace(before, ink, w, h, true) }
            Box(Modifier.graphicsLayer { alpha = if (turn.value >= 0.5f) 1f else 0f; rotationX = 180f * (1f - turn.value); cameraDistance = 14f }) { CardFace(text, ink, w, h, false) }
        }
    }
}

/** A card, whole, or its [upper] or lower half. */
@Composable
private fun CardFace(text: String, color: Color, w: Dp, h: Dp, upper: Boolean?) {
    // A step off the tile's own ground, so a card stands on it in every theme.
    val ground = Contrast.over(Palette.Text.copy(alpha = if (Themes.live.dark) 0.1f else 0f), Contrast.over(Palette.CardHigh, Palette.NightDeep.copy(alpha = 1f)))
    val seam = Palette.NightDeep.copy(alpha = 0.85f)
    val ink = Contrast.readable(color, ground, Palette.Text, Contrast.LARGE)
    Box(
        Modifier.size(w, h)
            .drawWithContent {
                val mid = size.height / 2
                clipRect(0f, if (upper == false) mid else 0f, size.width, if (upper == true) mid else size.height) { this@drawWithContent.drawContent() }
                val line = max(1.dp.toPx(), size.height * 0.018f)
                drawRect(seam, Offset(0f, mid - line / 2), Size(size.width, line))
            }
            .clip(RoundedCornerShape(min(w, h) * 0.14f)).background(ground),
        contentAlignment = Alignment.Center,
    ) { BigLine(text, w * 0.84f, h * 0.68f, ink, FontWeight.Black, model = "00") }
}

// ---------------------------------------------------------------- pixel digits

/** Three by five squares to a digit, a row to a number. */
private val PIXELS = listOf(
    intArrayOf(7, 5, 5, 5, 7), intArrayOf(2, 6, 2, 2, 7), intArrayOf(7, 1, 7, 4, 7), intArrayOf(7, 1, 7, 1, 7), intArrayOf(5, 5, 7, 1, 1),
    intArrayOf(7, 4, 7, 1, 7), intArrayOf(7, 4, 7, 5, 7), intArrayOf(7, 1, 1, 1, 1), intArrayOf(7, 5, 7, 5, 7), intArrayOf(7, 5, 7, 1, 7),
)

@Composable
private fun Pixels(hours: String, mins: String, second: LongState?, tint: Color, w: Dp, h: Dp) {
    Box(Modifier.size(w, h)) {
        PixelLines(listOfNotNull(hours, mins, "00".takeIf { second != null }), tint, Modifier.fillMaxSize()) { i -> if (i < 2) listOf(hours, mins)[i] else "" }
        if (second != null) PixelLines(listOf(hours, mins, "00"), tint, Modifier.fillMaxSize().graphicsLayer(), marks = false) { i -> if (i == 2) twoDigits(second) else "" }
    }
}

/** [lines] give the places, [shown] what is drawn in each: the seconds have a canvas of their own over the same places. */
@Composable
private fun PixelLines(lines: List<String>, tint: Color, m: Modifier, marks: Boolean = true, shown: (Int) -> String) {
    val ink = Palette.Text
    Canvas(m) {
        // Side by side with colons, or one over the other: whichever is larger.
        val across = lines.sumOf { it.length * 4 - 1 } + (lines.size - 1) * 3
        val deep = lines.size * 5 + (lines.size - 1) * 1.5f
        val widest = lines.maxOf { it.length * 4 - 1 }
        val flat = min(size.width / across, size.height / 5)
        val tall = min(size.width / widest, size.height / deep)
        // Whole pixels, so every square is as sharp as the next.
        val p = floor(max(flat, tall)).coerceAtLeast(1f)
        val side = (p * 0.88f).let { if (p < 6f) p else floor(it) }
        fun square(x: Float, y: Float, color: Color) = drawRoundRect(color, Offset(x, y), Size(side, side), CornerRadius(side * 0.16f))
        fun digits(text: String, x0: Float, y0: Float, color: Color) = text.forEachIndexed { i, ch ->
            val rows = PIXELS[ch.digitToIntOrNull() ?: 0]
            for (y in 0 until 5) for (x in 0 until 3) if (rows[y] shr (2 - x) and 1 == 1) square(x0 + (i * 4 + x) * p, y0 + y * p, color)
        }
        if (flat >= tall) {
            var x = floor((size.width - across * p) / 2)
            val y = floor((size.height - 5 * p) / 2)
            lines.forEachIndexed { i, t ->
                digits(shown(i), x, y, if (i == 1) tint else ink)
                x += (t.length * 4 - 1) * p
                if (marks && i < lines.lastIndex) { square(x + p, y + p, ink); square(x + p, y + 3 * p, ink) }
                x += 3 * p
            }
        } else {
            val y = floor((size.height - deep * p) / 2)
            lines.forEachIndexed { i, t -> digits(shown(i), floor((size.width - widest * p) / 2) + (widest - (t.length * 4 - 1)) * p, y + floor(i * 6.5f * p), if (i == 1) tint else ink) }
        }
    }
}
