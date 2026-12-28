package io.github.zahakj.tandem.ui

import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.bottom.LookDials
import io.github.zahakj.tandem.bottom.OwnKinds
import io.github.zahakj.tandem.bottom.OwnMake
import io.github.zahakj.tandem.bottom.OwnPiece
import io.github.zahakj.tandem.bottom.OwnSeg
import io.github.zahakj.tandem.bottom.OwnAbsent
import io.github.zahakj.tandem.bottom.OwnValues
import io.github.zahakj.tandem.bottom.Piece
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** One of the twelve values, read: its words, and its share of a whole where it has one. */
internal class OwnRead(val text: String, val share: Float? = null)

/** A colour of the look by name, or one picked. */
internal fun ownColour(name: String, t: ThemeSpec): Color = when (name) {
    "mint" -> t.mint; "sky" -> t.sky; "peach" -> t.peach; "butter" -> t.butter; "lavender" -> t.lavender; "accent" -> t.accent; "text" -> t.text
    else -> LookDials.colour(name)?.let { Color(it) } ?: t.mint
}

/** What [ownValues] read, and of the values that are not there, those that may still come ([waiting], see [OwnAbsent]). */
internal class OwnReads(private val read: Map<String, OwnRead?>, val waiting: Set<String>) : Map<String, OwnRead?> by read

/** The values a piece of one's own asks for, read from what the page already has. Null: this device or game has none, or not yet. */
@Composable
internal fun ownValues(names: List<String>, env: PieceEnv): OwnReads {
    val info = env.info
    val s = env.snap?.takeIf { it.at != 0L }
    val locale = io.github.zahakj.tandem.Lang.locale
    val minute = env.now / 60_000
    // The battery from the Monitor's reading where the page has one; else asked once a minute.
    val asked by produceState<Int?>(null, minute, OwnValues.BATTERY in names && s?.battery == null) {
        if (OwnValues.BATTERY in names && s?.battery == null) value = withContext(Dispatchers.IO) {
            runCatching { env.ctx.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 } }.getOrNull()
        } ?: value
    }
    // What Tandem has kept of the game's set: nothing is asked of the network from a page in a game.
    val kept by produceState(env.sample?.trophies to (env.sample != null), info.key, OwnValues.TROPHIES in names) {
        if (env.sample == null && OwnValues.TROPHIES in names) value = withContext(Dispatchers.IO) { Libraries.byKey(info.key)?.let { g -> runCatching { RetroAchievements.stored(g) }.getOrNull() } } to true
    }
    val trophies = kept.first
    val read = names.distinct().associateWith { name ->
        when (name) {
            OwnValues.TIME -> OwnRead(remember(minute, locale) { java.text.SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(Tx.context)) "H:mm" else "h:mm", locale).format(Date(env.now)) })
            OwnValues.DATE -> OwnRead(remember(env.now / 3_600_000, locale) { java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale).format(Date(env.now)) })
            OwnValues.FRAMES -> env.readout?.takeIf { env.timed }?.let { r -> OwnRead(asOne(r.fps.roundToInt().toString()), (r.target ?: s?.target)?.takeIf { it > 0f }?.let { (r.fps / it).coerceIn(0f, 1f) }) }
            OwnValues.BATTERY -> (s?.battery ?: asked)?.let { OwnRead(pct(it), it / 100f) }
            OwnValues.PLAYTIME -> OwnRead(formatPlayLong(totalSeconds(info, env.now)))
            OwnValues.RUN -> OwnRead(asOne(sessionText(env.now - info.start + info.earlier, seconds = true)))
            OwnValues.TROPHIES -> trophies?.takeIf { it.total > 0 }?.let { OwnRead(asOne(it.earned.toString() + " / " + it.total), it.earned.toFloat() / it.total) }
            OwnValues.GAME -> info.title.takeIf { it.isNotBlank() }?.let { OwnRead(it) }
            OwnValues.HEAT -> s?.let(::heat)?.let { OwnRead(asOne(Tx.s(R.string.monitor_celsius, it.roundToInt().toString())), (it / 100f).coerceIn(0f, 1f)) }
            OwnValues.FAN -> s?.fanPct?.let { OwnRead(pct(it), it / 100f) }
            OwnValues.GPU -> s?.gpuBusy?.let { OwnRead(pct(it), it / 100f) }
            OwnValues.POWER -> s?.power?.takeIf { !it.charging }?.let { OwnRead(asOne(Tx.s(R.string.monitor_watts, String.format(Locale.ROOT, if (it.watts >= 9.95f) "%.0f" else "%.1f", it.watts)).replace(" ", "")), (it.watts / 15f).coerceIn(0f, 1f)) }
            else -> null
        }
    }
    // With a sample of the editor's there is nothing to wait for.
    val sampled = s != null || env.sample != null
    return OwnReads(read, read.filter { (name, r) -> r == null && !OwnAbsent.never(name, sampled, s?.access == true, s?.power != null, kept.second) }.keys)
}

/** The name of a value, as the editor and a face's label say it. */
internal fun ownValueName(value: String): String = Tx.s(when (value) {
    OwnValues.TIME -> R.string.bottom_value_time
    OwnValues.DATE -> R.string.bottom_value_date
    OwnValues.FRAMES -> R.string.bottom_value_frames
    OwnValues.BATTERY -> R.string.bottom_value_battery
    OwnValues.PLAYTIME -> R.string.bottom_value_playtime
    OwnValues.RUN -> R.string.bottom_value_run
    OwnValues.TROPHIES -> R.string.bottom_value_trophies
    OwnValues.GAME -> R.string.bottom_value_game
    OwnValues.HEAT -> R.string.bottom_value_heat
    OwnValues.FAN -> R.string.bottom_value_fan
    OwnValues.GPU -> R.string.bottom_value_gpu
    else -> R.string.bottom_value_power
})

/** A piece of the player's own, drawn from its data in the look of the page. */
@Composable
internal fun OwnPieceView(own: OwnPiece, p: Piece, env: PieceEnv) {
    when (OwnMake.kind(own)) {
        OwnKinds.WORDS -> OwnWords(own, p, env)
        OwnKinds.FACE -> OwnFaceView(own, p, env)
        OwnKinds.PICTURE -> OwnPicture(own, p, env)
        // A group is its pieces once placed; kept alone it has nothing of its own to draw.
        else -> Box(Modifier.fillMaxSize())
    }
}

/** A value among the player's own words: one in Arabic letters ("42 دقيقة") keeps its order inside a line in Latin ones too. */
private fun inLine(value: String): String = if (value.any { Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC }) "\u200F$value\u200F" else value

@Composable
private fun OwnWords(own: OwnPiece, p: Piece, env: PieceEnv) {
    val lines = remember(own) { OwnMake.lines(own).map(OwnMake::segs) }
    val read = ownValues(remember(own) { OwnMake.values(own) }, env)
    // A value this device or game has not is left out with nothing in its place; a line left empty goes too.
    val shown = lines.mapNotNull { segs ->
        if (segs.any { it is OwnSeg.Value } && segs.filterIsInstance<OwnSeg.Value>().all { read[it.name] == null }) null
        else segs.joinToString("") { if (it is OwnSeg.Words) it.text else read[(it as OwnSeg.Value).name]?.text.orEmpty().let(::inLine) }.trim().takeIf { it.isNotEmpty() }?.let(::asOne)
    }
    // The first reading is on the way: its card, empty, for that moment (as a face of one's own).
    if (shown.isEmpty() && read.waiting.isNotEmpty() && env.marked == null && env.snap?.takeIf { it.at != 0L } == null) { Card(env) {}; return }
    if (shown.isEmpty()) { OwnEmpty(p, env, Glyph.Text, Tx.s(R.string.bottom_own_no_words)); return }
    val size = OwnMake.size(own)
    val first = when (size) { 0 -> MaterialTheme.typography.titleSmall; 2 -> MaterialTheme.typography.headlineSmall; else -> MaterialTheme.typography.titleMedium }
    val rest = when (size) { 0 -> MaterialTheme.typography.labelSmall; 2 -> MaterialTheme.typography.titleSmall; else -> MaterialTheme.typography.labelLarge }
    Card(env) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            // One square holds the first line alone, on as many rows as it needs: never three lines too small to read.
            (if (p.w == 1) shown.take(1) else shown).forEachIndexed { i, line ->
                // Whole words, as small as they must be for the room there is.
                ShrinkText(
                    line, (if (i == 0) first.copy(fontWeight = FontWeight.Bold) else rest).copy(fontFeatureSettings = Figures), maxLines = if (p.w == 1) 3 else if (shown.size == 1) 2 else 1, minScale = if (p.w == 1) 0.7f else 0.45f,
                    color = if (i == 0) env.look.ink(env.look.t.accent) else env.look.t.text, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun OwnFaceView(own: OwnPiece, p: Piece, env: PieceEnv) {
    val f = remember(own) { OwnMake.face(own) } ?: return
    val t = env.look.t
    val reads = ownValues(listOf(f.value), env)
    val read = reads[f.value]
    // The first reading is on the way: its card, empty, for that moment.
    if (read == null && f.value in reads.waiting && env.marked == null && env.snap?.takeIf { it.at != 0L } == null) { Card(env) {}; return }
    // No reading: said plainly, never an empty dial, an unread nought or another piece.
    if (read == null) { OwnEmpty(p, env, Glyph.Chart, Tx.s(R.string.bottom_own_no_reading, f.label?.takeIf { it.isNotBlank() } ?: ownValueName(f.value))); return }
    val share = read.share?.coerceIn(0f, 1f)
    val color = ownColour(OwnMake.colourAt(f, share), t)
    val label = (f.label ?: ownValueName(f.value)).takeIf { it.isNotBlank() }
    val rtl = (LocalLayoutDirection.current == LayoutDirection.Rtl) != f.fromEnd
    Card(env) {
        when (f.face) {
            "bar", "stars" -> BoxWithConstraints(Modifier.fillMaxSize()) {
              // The figure and the bar grow with the card.
              val tall = maxHeight.value
              val figure = if (tall > 120f) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleSmall
              val thick = if (f.face == "stars") (tall * 0.3f).coerceIn(18f, 56f) else (tall * 0.24f).coerceIn(12f, 44f)
              Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { ShrinkText(read.text, figure.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = Figures), maxLines = 1, minScale = 0.5f) }
                    if (label != null && p.w > 1) { Spacer(Modifier.width(6.dp)); ShrinkText(label, if (tall > 120f) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall, maxLines = 1, minScale = 0.6f, color = t.muted) }
                }
                Spacer(Modifier.height(if (tall > 120f) 10.dp else 5.dp))
                val n = if (f.face == "stars") (f.steps.takeIf { it in 3..10 } ?: 5) else f.steps
                Canvas(Modifier.fillMaxWidth().weight(1f, fill = false).height(thick.dp)) {
                    val s = share ?: 0f
                    val track = t.text.copy(alpha = 0.1f)
                    if (f.face == "stars") {
                        val side = minOf(size.height, size.width / n)
                        val lit = (s * n).roundToInt()
                        for (i in 0 until n) {
                            val slot = if (rtl) n - 1 - i else i
                            sticker("star", if (i < lit) color else track, Offset(slot * (size.width / n) + (size.width / n - side) / 2, (size.height - side) / 2), side)
                        }
                    } else if (n <= 0) {
                        val r = CornerRadius(size.height / 2)
                        drawRoundRect(track, size = size, cornerRadius = r)
                        val w = size.width * s
                        if (w > 0f) drawRoundRect(color, Offset(if (rtl) size.width - w else 0f, 0f), Size(w, size.height), r)
                    } else {
                        val gap = size.width * 0.02f
                        val w = (size.width - gap * (n - 1)) / n
                        val lit = (s * n).roundToInt()
                        for (i in 0 until n) {
                            val slot = if (rtl) n - 1 - i else i
                            drawRoundRect(if (i < lit) color else track, Offset(slot * (w + gap), 0f), Size(w, size.height), CornerRadius(size.height * 0.2f))
                        }
                    }
                }
              }
            }
            else -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val d = minOf(maxWidth, maxHeight).value.coerceAtMost(132f)
                    Canvas(Modifier.size(d.dp).padding(2.dp)) {
                        val w = size.minDimension * 0.09f
                        val box = Size(size.minDimension - w, size.minDimension - w)
                        gauge(if (f.face == "ring") "ring" else "arc", share?.coerceAtLeast(0.02f), color, t, Offset((size.width - box.width) / 2, (size.height - box.height) / 2), box, w)
                    }
                    RingFigure(read.text, (d * 0.6f).dp, MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = Figures, fontSize = androidx.compose.ui.unit.TextUnit((d * 0.26f).coerceIn(8f, 30f), androidx.compose.ui.unit.TextUnitType.Sp)))
                }
                if (label != null && p.h > 1) SmallWords(listOf(label), color = t.muted)
            }
        }
    }
}

/**
 * Whether an own piece is left out of a page in a game: it has no word with a value, no reading or no picture, and
 * none will come ([OwnAbsent]). Its room goes to its neighbours. While its first reading is on the way, and once it
 * has shown something, it keeps its place; being arranged, it says what it waits for ([OwnEmpty]).
 */
@Composable
internal fun ownHasNothing(own: OwnPiece, env: PieceEnv): Boolean {
    // Whether it has shown something since the page came up.
    val shown = remember(own.id) { BooleanArray(1) }
    var waiting: Collection<String> = emptyList()
    val nothing = when (OwnMake.kind(own)) {
        OwnKinds.WORDS -> {
            val read = ownValues(remember(own) { OwnMake.values(own) }, env)
            waiting = read.waiting
            remember(own) { OwnMake.lines(own).map(OwnMake::segs) }.none { segs ->
                !(segs.any { it is OwnSeg.Value } && segs.filterIsInstance<OwnSeg.Value>().all { read[it.name] == null }) &&
                    segs.joinToString("") { if (it is OwnSeg.Words) it.text else read[(it as OwnSeg.Value).name]?.text.orEmpty() }.isNotBlank()
            }
        }
        OwnKinds.FACE -> remember(own) { OwnMake.face(own) }?.let { f -> val read = ownValues(listOf(f.value), env); waiting = read.waiting; read[f.value] == null } ?: true
        OwnKinds.PICTURE -> remember(own) { OwnMake.picture(own) }?.let { (of, gif, _) -> of?.let { BottomPictures.file(env.ctx, it, gif) }?.isFile != true } ?: true
        else -> false
    }
    if (!nothing) shown[0] = true
    return OwnAbsent.leftOut(nothing, shown[0], waiting)
}

/** An own piece with nothing to show yet: what it is and what it waits for, as itself. */
@Composable
private fun OwnEmpty(p: Piece, env: PieceEnv, glyph: Glyph, words: String) {
    Card(env) {
        Column(Modifier.fillMaxSize().testTag("own-empty"), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(if (p.w > 1 && p.h > 1) 28.dp else 18.dp)) { GlyphIcon(glyph, env.look.t.muted) }
            // One square: the drawing alone.
            if (p.w > 1) { Spacer(Modifier.height(4.dp)); ShrinkText(words, MaterialTheme.typography.labelSmall, maxLines = 2, minScale = 0.6f, color = env.look.t.muted, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun OwnPicture(own: OwnPiece, p: Piece, env: PieceEnv) {
    val (of, gif, frame) = remember(own) { OwnMake.picture(own) } ?: return
    val file = of?.let { BottomPictures.file(env.ctx, it, gif) }?.takeIf { it.isFile }
    // No picture chosen yet, or its file is gone: said as itself.
    if (file == null) { OwnEmpty(p, env, Glyph.Image, Tx.s(R.string.bottom_own_no_picture)); return }
    val at = frame?.let { io.github.zahakj.tandem.data.ArtFrame(it[0], it[1], it[2]).tidy() }
    Box(Modifier.fillMaxSize().clip(env.look.shape).background(env.look.card)) {
        if (gif) {
            // Moves as the page's own GIF does: only while the companion is awake.
            val awake by remember(env.steady, env.lively) { androidx.compose.runtime.derivedStateOf { env.lively || env.steady.energy > 0.01f } }
            GifGround(file, at, BottomPictures.plays(true, awake))
        } else if (at != null) BoxWithConstraints(Modifier.fillMaxSize()) { FramedPicture(file, at, constraints.maxWidth, constraints.maxHeight, Modifier.fillMaxSize()) }
        else coil.compose.AsyncImage(file, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    }
}

/** A sticker: its drawing in its colour, turned, with no card; it lies over the page. */
@Composable
internal fun StickerPiece(p: Piece, env: PieceEnv) {
    val st = remember(p.dials) { OwnMake.sticker(p) }
    val color = ownColour(st.colour, env.look.t)
    Box(Modifier.fillMaxSize().padding(4.dp).rotate(st.turn.toFloat()), contentAlignment = Alignment.Center) {
        if (st.shape == "pip") BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { PipCompanion(minOf(maxWidth, maxHeight), env.steady, cheer = { 0f }, face = env.face) }
        else Canvas(Modifier.fillMaxHeight().aspectRatio(1f)) { sticker(st.shape, color, Offset.Zero, size.minDimension) }
    }
}

/** One of the shipped drawings, filled, in a square of [side] at [at]. */
internal fun DrawScope.sticker(shape: String, color: Color, at: Offset, side: Float) {
    fun x(v: Float) = at.x + v * side
    fun y(v: Float) = at.y + v * side
    fun pt(vx: Float, vy: Float) = Offset(x(vx), y(vy))
    fun poly(vararg v: Float): Path = Path().apply { moveTo(x(v[0]), y(v[1])); for (i in 2 until v.size step 2) lineTo(x(v[i]), y(v[i + 1])); close() }
    fun star(points: Int, inner: Float, turn: Float = -90f): Path = Path().apply {
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) 0.48f else 0.48f * inner
            val a = (turn + i * 180f / points) * PI.toFloat() / 180f
            val px = x(0.5f + r * cos(a)); val py = y(0.52f + r * sin(a))
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
    val line = Stroke(side * 0.13f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    when (shape) {
        "star" -> drawPath(star(5, 0.45f), color)
        "spark" -> drawPath(star(4, 0.32f), color)
        "heart" -> drawPath(Path().apply {
            moveTo(x(0.5f), y(0.9f))
            cubicTo(x(-0.1f), y(0.5f), x(0.1f), y(0.02f), x(0.5f), y(0.3f))
            cubicTo(x(0.9f), y(0.02f), x(1.1f), y(0.5f), x(0.5f), y(0.9f))
            close()
        }, color)
        "bolt" -> drawPath(poly(0.6f, 0.04f, 0.18f, 0.56f, 0.46f, 0.56f, 0.36f, 0.96f, 0.82f, 0.4f, 0.54f, 0.4f), color)
        "moon" -> drawPath(Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(x(0.08f), y(0.08f), x(0.92f), y(0.92f)))
            op(this, Path().apply { addOval(androidx.compose.ui.geometry.Rect(x(0.34f), y(0f), x(1.1f), y(0.76f))) }, androidx.compose.ui.graphics.PathOperation.Difference)
        }, color)
        "flag" -> {
            drawLine(color, pt(0.24f, 0.08f), pt(0.24f, 0.94f), side * 0.09f, cap = StrokeCap.Round)
            drawPath(poly(0.28f, 0.1f, 0.88f, 0.18f, 0.7f, 0.34f, 0.88f, 0.52f, 0.28f, 0.52f), color)
        }
        "sun" -> {
            drawCircle(color, side * 0.24f, pt(0.5f, 0.5f))
            for (i in 0 until 8) { val a = i * PI.toFloat() / 4; drawLine(color, pt(0.5f + 0.34f * cos(a), 0.5f + 0.34f * sin(a)), pt(0.5f + 0.46f * cos(a), 0.5f + 0.46f * sin(a)), side * 0.08f, cap = StrokeCap.Round) }
        }
        "cloud" -> {
            drawCircle(color, side * 0.2f, pt(0.32f, 0.58f)); drawCircle(color, side * 0.26f, pt(0.54f, 0.46f)); drawCircle(color, side * 0.18f, pt(0.74f, 0.6f))
            drawRoundRect(color, pt(0.16f, 0.56f), Size(side * 0.72f, side * 0.22f), CornerRadius(side * 0.11f))
        }
        "drop" -> drawPath(Path().apply {
            moveTo(x(0.5f), y(0.06f))
            cubicTo(x(0.86f), y(0.5f), x(0.86f), y(0.94f), x(0.5f), y(0.94f))
            cubicTo(x(0.14f), y(0.94f), x(0.14f), y(0.5f), x(0.5f), y(0.06f))
            close()
        }, color)
        "leaf" -> {
            drawPath(Path().apply {
                moveTo(x(0.14f), y(0.86f))
                cubicTo(x(0.1f), y(0.3f), x(0.5f), y(0.1f), x(0.9f), y(0.1f))
                cubicTo(x(0.9f), y(0.5f), x(0.7f), y(0.9f), x(0.14f), y(0.86f))
                close()
            }, color)
            drawLine(Color.Black.copy(alpha = 0.18f), pt(0.2f, 0.8f), pt(0.66f, 0.34f), side * 0.04f, cap = StrokeCap.Round)
        }
        "flame" -> drawPath(Path().apply {
            moveTo(x(0.5f), y(0.04f))
            cubicTo(x(0.56f), y(0.3f), x(0.86f), y(0.44f), x(0.82f), y(0.68f))
            cubicTo(x(0.8f), y(0.86f), x(0.66f), y(0.96f), x(0.5f), y(0.96f))
            cubicTo(x(0.3f), y(0.96f), x(0.16f), y(0.84f), x(0.18f), y(0.64f))
            cubicTo(x(0.2f), y(0.48f), x(0.32f), y(0.44f), x(0.34f), y(0.3f))
            cubicTo(x(0.42f), y(0.36f), x(0.46f), y(0.24f), x(0.5f), y(0.04f))
            close()
        }, color)
        "note" -> {
            drawOval(color, pt(0.16f, 0.62f), Size(side * 0.34f, side * 0.28f))
            drawLine(color, pt(0.47f, 0.76f), pt(0.47f, 0.14f), side * 0.08f, cap = StrokeCap.Round)
            drawPath(poly(0.47f, 0.1f, 0.84f, 0.22f, 0.84f, 0.44f, 0.47f, 0.32f), color)
        }
        "crown" -> drawPath(poly(0.1f, 0.3f, 0.32f, 0.52f, 0.5f, 0.18f, 0.68f, 0.52f, 0.9f, 0.3f, 0.82f, 0.84f, 0.18f, 0.84f), color)
        "gem" -> {
            drawPath(poly(0.26f, 0.16f, 0.74f, 0.16f, 0.94f, 0.42f, 0.5f, 0.92f, 0.06f, 0.42f), color)
            drawPath(poly(0.06f, 0.42f, 0.94f, 0.42f, 0.5f, 0.92f), Color.Black.copy(alpha = 0.16f))
        }
        "flower" -> {
            for (i in 0 until 5) { val a = (-90f + i * 72f) * PI.toFloat() / 180f; drawCircle(color, side * 0.19f, pt(0.5f + 0.26f * cos(a), 0.5f + 0.26f * sin(a))) }
            drawCircle(Color.White.copy(alpha = 0.85f), side * 0.13f, pt(0.5f, 0.5f))
        }
        "circle" -> drawCircle(color, side * 0.44f, pt(0.5f, 0.5f))
        "ring" -> drawCircle(color, side * 0.37f, pt(0.5f, 0.5f), style = line)
        "square" -> drawRoundRect(color, pt(0.1f, 0.1f), Size(side * 0.8f, side * 0.8f), CornerRadius(side * 0.16f))
        "triangle" -> drawPath(poly(0.5f, 0.1f, 0.94f, 0.88f, 0.06f, 0.88f), color)
        "arrow" -> drawPath(poly(0.06f, 0.38f, 0.56f, 0.38f, 0.56f, 0.14f, 0.96f, 0.5f, 0.56f, 0.86f, 0.56f, 0.62f, 0.06f, 0.62f), color)
        "check" -> drawPath(Path().apply { moveTo(x(0.14f), y(0.54f)); lineTo(x(0.4f), y(0.8f)); lineTo(x(0.88f), y(0.22f)) }, color, style = line)
        "cross" -> { drawLine(color, pt(0.18f, 0.18f), pt(0.82f, 0.82f), side * 0.14f, cap = StrokeCap.Round); drawLine(color, pt(0.82f, 0.18f), pt(0.18f, 0.82f), side * 0.14f, cap = StrokeCap.Round) }
        "plus" -> { drawLine(color, pt(0.5f, 0.12f), pt(0.5f, 0.88f), side * 0.16f, cap = StrokeCap.Round); drawLine(color, pt(0.12f, 0.5f), pt(0.88f, 0.5f), side * 0.16f, cap = StrokeCap.Round) }
        else -> drawPath(star(5, 0.45f), color)
    }
}
