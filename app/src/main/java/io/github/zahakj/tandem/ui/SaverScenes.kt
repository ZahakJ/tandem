package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.util.Date
import kotlin.math.abs

/** The run's time in this window, in steps of [fps] (0: it stands still); the main thread sleeps between them. Both screens read the same clock. */
@Composable
private fun SaverRun.time(fps: Int): State<Long> {
    val t = remember(this) { mutableLongStateOf(ms()) }
    val small = LocalSaverSample.current
    LaunchedEffect(this, small, fps) {
        if (fps <= 0) return@LaunchedEffect
        var last = 0L
        while (true) {
            // The small pictures rest with everything else on the page, and go on from where they stopped.
            if (small && smallRests()) { snapshotFlow { smallRests() }.first { !it }; last = 0L }
            withFrameNanos {
                if (!small) t.longValue = ms()
                else { val now = it / 1_000_000; if (last > 0) t.longValue += now - last; last = now }
            }
            delay(1000L / fps - 6)
        }
    }
    return t
}

/** Whether the small pictures hold still: nobody has pressed anything for a while, or the real one is over them. */
internal fun smallRests(): Boolean = Ambient.settled || io.github.zahakj.tandem.Screensaver.active

/** Reads from the side its words begin at, though the scene around them is never mirrored. */
internal fun TextStyle.asWritten(): TextStyle = copy(textDirection = TextDirection.Content)

/** Set in the small pictures in Settings: they show one evening, whatever the time is, and no veil. */
internal val LocalSaverSample = androidx.compose.runtime.staticCompositionLocalOf { false }

/** The minute the scenes show. */
@Composable
internal fun saverNow(): Date {
    if (LocalSaverSample.current) return SampleTime.date
    val now by rememberMinute()
    return now
}

/** 0..1, once around every [period] ms. */
private fun turn(ms: Long, period: Int, offset: Float = 0f): Float = ((ms % period).toFloat() / period + offset) % 1f

/** -1..1 and back every [period] ms. */
private fun sway(ms: Long, period: Int, offset: Float = 0f): Float = SaverCare.sway(ms, period, offset)

/** [run] on one screen: the top one, or the [bottom] one. With [alone] there is no other. */
@Composable
fun SaverStage(run: SaverRun, bottom: Boolean, alone: Boolean, modifier: Modifier = Modifier, fps: Int = run.saver.fps) = CompositionLocalProvider(
    // A picture of its own, the same way round in every language; its words are read as they are written.
    LocalLayoutDirection provides LayoutDirection.Ltr,
) {
    val t = run.time(fps)
    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black).clipToBounds()) {
        // Drawn for a screen of 832 x 468 dp (468 x 538 below it) and scaled whole to any other: a small handheld, a card in Settings.
        val u = if (bottom) minOf(maxWidth / 468.dp, maxHeight / 538.dp) else minOf(maxWidth / 832.dp, maxHeight / 468.dp)
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density * u.coerceAtLeast(0.02f), 1f)) { when (run.saver) {
            Saver.Covers -> if (bottom) PipScene(t) else CoversScene(run, t)
            Saver.Art -> if (bottom) ArtCompanion(run, t) else ArtScene(run, t, alone)
            Saver.Lake -> if (bottom) WaterScene(run, t) else LakeScene(run, t, alone)
            Saver.Wall -> WallScene(run, t, bottom)
            // All of it stands on the one screen; the other one is off.
            Saver.Clock -> if (!bottom) ClockScene(t)
        } }
        if (!LocalSaverSample.current) Box(Modifier.fillMaxSize().graphicsLayer { alpha = SaverCare.veil(t.value) }.background(Color.Black))
    }
}

// --- Art -------------------------------------------------------------------------------------------------------

/** How long a game's art stays, and how much of that it takes to turn into the next. */
private const val ART_MS = 26_000L
private const val ART_FADE_MS = 2_600L

/** The game's art fills the screen, moving slowly in or out and across; its name stands in another corner each time. With
 * [alone] its box and the time, which the bottom screen has otherwise, stand there with it. */
@Composable
private fun ArtScene(run: SaverRun, t: State<Long>, alone: Boolean) {
    val at by remember(run) { derivedStateOf { (t.value / ART_MS).toInt() } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth; val h = maxHeight
        val px = tilePx(w)
        // The one before stays under it until the new one has come in.
        for (n in listOf(at - 1, at)) if (n >= 0) androidx.compose.runtime.key(n) {
            val g = run.arts[n % run.arts.size]
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = ((t.value - n * ART_MS).toFloat() / ART_FADE_MS).coerceIn(0f, 1f) }) {
                AsyncImage(
                    rememberSizedRequest(g.art!!, px), null,
                    Modifier.fillMaxSize().then(rememberArtReport(g.art)).graphicsLayer {
                        val p = ((t.value - n * ART_MS).toFloat() / (ART_MS + ART_FADE_MS)).coerceIn(0f, 1f)
                        val zoom = if (n % 2 == 0) 1.06f + 0.12f * p else 1.18f - 0.12f * p
                        scaleX = zoom; scaleY = zoom
                        translationX = size.width * 0.028f * (if (n % 4 < 2) 1 - 2 * p else 2 * p - 1)
                        translationY = size.height * 0.02f * (if (n % 3 == 0) 1 - 2 * p else 2 * p - 1)
                    },
                    contentScale = ContentScale.Crop,
                )
            }
        }
        val g = run.arts[at % run.arts.size]
        val start = at % 2 == 0
        val low = at % 4 < 2
        val now = saverNow()
        val words: @Composable (Modifier) -> Unit = { m -> ArtWords(m, horizontalAlignment = if (start) Alignment.Start else Alignment.End) {
            val logo = g.logo
            // Without the clear edge many logo files have, so it stands on the same line as the words under it.
            if (logo != null) AsyncImage(
                LocalContext.current.let { c -> val px = tilePx(w * 0.36f); val stamp = Images.stampOf(logo.path); remember(logo, px, stamp) { prismLogoRequest(c, logo, px, stamp) } },
                null, Modifier.width(w * 0.3f).height(h * 0.2f), contentScale = ContentScale.Fit, alignment = if (start) Alignment.BottomStart else Alignment.BottomEnd,
            ) else Text(
                g.title, style = MaterialTheme.typography.displaySmall.artText().asWritten(), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textAlign = if (start) TextAlign.Start else TextAlign.End,
            )
            Text(g.line, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium.artText().asWritten(), color = artWhite(0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (alone) Text(saverTime(now), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.headlineMedium.artText().asWritten(), color = artWhite(0.9f), maxLines = 1, softWrap = false)
        } }
        Row(
            Modifier.align(if (low) (if (start) Alignment.BottomStart else Alignment.BottomEnd) else (if (start) Alignment.TopStart else Alignment.TopEnd))
                .padding(horizontal = w * 0.055f, vertical = h * 0.08f).widthIn(max = w * (if (alone) 0.62f else 0.46f))
                .graphicsLayer {
                    val into = t.value - at * ART_MS
                    fadeWhole(((into - 1_500f) / 1_600f).coerceIn(0f, 1f) * ((ART_MS - into) / 1_400f).coerceIn(0f, 1f))
                    translationX = 10.dp.toPx() * (into.toFloat() / ART_MS - 0.5f) * (if (start) 1 else -1)
                },
            horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            val box = g.cover?.takeIf { alone }
            if (box != null && start) ArtBox(box, g.tall, h * 0.34f)
            words(Modifier.weight(1f, fill = false))
            if (box != null && !start) ArtBox(box, g.tall, h * 0.34f)
        }
    }
}

/** A game's box, [tall] times as high as wide, as large as fits a square of [side]. */
@Composable
private fun ArtBox(file: java.io.File, tall: Float, side: Dp) = AsyncImage(
    rememberSizedRequest(file, tilePx(side)), null,
    Modifier.size(side / maxOf(tall, 1f), side * minOf(tall, 1f)).shadow(12.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop,
)

/** The bottom screen beside the art: the same game's box in its own glow, the time under it. */
@Composable
private fun ArtCompanion(run: SaverRun, t: State<Long>) {
    val at by remember(run) { derivedStateOf { (t.value / ART_MS).toInt() } }
    val g = run.arts[at % run.arts.size]
    val now = saverNow()
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer {
        val into = t.value - at * ART_MS
        alpha = (into / 1_800f).coerceIn(0f, 1f) * ((ART_MS - into) / 900f).coerceIn(0f, 1f)
    }) {
        // Decoded a few pixels wide, so the screen's own smoothing makes the glow and nothing is blurred each frame.
        val glow = (g.cover ?: g.art!!).let { f -> val c = LocalContext.current; remember(f) { coil.request.ImageRequest.Builder(c).data(f).size(12).memoryCacheKey("saver-glow:" + f.path).crossfade(false).build() } }
        AsyncImage(glow, null, Modifier.fillMaxSize().graphicsLayer { alpha = 0.34f; scaleX = 1.3f; scaleY = 1.3f }, contentScale = ContentScale.Crop)
        val side = minOf(maxWidth, maxHeight) * 0.56f
        Column(
            Modifier.align(Alignment.Center).graphicsLayer {
                translationX = size.width * 0.05f * sway(t.value, 47_000)
                translationY = size.height * 0.04f * sway(t.value, 31_000)
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AsyncImage(
                rememberSizedRequest(g.cover ?: g.art!!, tilePx(side)), null,
                Modifier.size(side).graphicsLayer { rotationZ = 1.6f * sway(t.value, 23_000) }, contentScale = ContentScale.Fit,
            )
            Text(saverTime(now), Modifier.padding(top = side * 0.08f), style = MaterialTheme.typography.headlineMedium.onArt().asWritten(), color = Color.White.copy(alpha = 0.8f))
        }
    }
}

// --- Wall ------------------------------------------------------------------------------------------------------

/** How far under the top screen's top edge the bottom screen begins, so a cover leaving one comes into the other. */
private val WallBelow = 500.dp

private val WallWide = 118.dp
private val WallGap = 12.dp
/** The columns the wall is made of; a wider screen starts over with the first. */
private const val WALL_COLUMNS = 8

/** One column's covers, each with where it starts, and how long they are together (dp). */
private class WallColumn(val games: List<SaverGame>, val starts: List<Float>, val long: Float)

/** Each game is in one column only, so none is beside itself; a small library's go round until the column is longer than both screens. */
private fun wallColumn(run: SaverRun, c: Int): WallColumn {
    val all = run.covers
    val columns = minOf(WALL_COLUMNS, (all.size / 3).coerceAtLeast(1))
    val own = all.filterIndexed { i, _ -> i % columns == Math.floorMod(c, columns) }
    val turned = own.drop(c / columns % own.size.coerceAtLeast(1)) + own.take(c / columns % own.size.coerceAtLeast(1))
    val games = ArrayList<SaverGame>(); val starts = ArrayList<Float>()
    var y = 0f
    while (y < 900f || games.size % turned.size != 0) { val g = turned[games.size % turned.size]; games += g; starts += y; y += WallWide.value * g.tall + WallGap.value }
    return WallColumn(games, starts, y)
}

/**
 * Covers in columns, whole and in their own shape, every other column going the other way, the same ones on both
 * screens. The wall lies in half light, and a soft light wanders over it.
 */
@Composable
private fun WallScene(run: SaverRun, t: State<Long>, bottom: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val step = WallWide + WallGap
        // Counted from the middle, so the columns of the two screens stand over each other.
        val half = ((maxWidth / 2 + SaverCare.WALL_X.dp) / step + 0.5f).toInt()
        val screen = maxHeight.value
        val below = if (bottom) WallBelow.value else 0f
        val req = tilePx(WallWide * 1.5f)
        for (c in -half..half) {
            val column = remember(run, c) { wallColumn(run, c + WALL_COLUMNS) }
            val speed = (if (c % 2 == 0) 1 else -1) * (9f + 2f * abs(c % 3))
            Box(Modifier.offset(x = maxWidth / 2 + step * c.toFloat() - WallWide / 2).graphicsLayer { translationX = SaverCare.wallX(t.value).dp.toPx() }) {
                column.games.forEachIndexed { k, g ->
                    val high = WallWide.value * g.tall
                    AsyncImage(
                        rememberSizedRequest(g.cover!!, req), null,
                        Modifier.size(WallWide, high.dp).graphicsLayer {
                            // Leaves at the top and comes back under the last one, far below both screens.
                            val gone = (t.value / 1000.0 * speed + abs(c * 137f)) % column.long
                            var y = (column.starts[k] - gone - below + high).toFloat() % column.long
                            if (y < 0) y += column.long
                            y -= high
                            translationY = y.dp.toPx()
                            alpha = if (y < screen) 1f else 0f
                        }.clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
        // One light over both screens: it goes down out of the top one and up out of the bottom one.
        Canvas(Modifier.fillMaxSize()) {
            val y = 484.dp.toPx() * (1f + 0.95f * sway(t.value, 83_000, 0.6f)) - (if (bottom) WallBelow.toPx() else 0f)
            val at = Offset(size.width * (0.5f + 0.36f * sway(t.value, 59_000)), y)
            drawRect(Brush.radialGradient(0f to Color.Black.copy(alpha = 0.04f), 0.35f to Color.Black.copy(alpha = 0.14f), 1f to Color.Black.copy(alpha = 0.42f), center = at, radius = 460.dp.toPx()))
        }
    }
}

// --- Clock -----------------------------------------------------------------------------------------------------

/** The time, thin and tall, the date centered under it, on a screen that is off everywhere else. It wanders as far as the room round it goes. */
@Composable
private fun ClockScene(t: State<Long>) {
    val now = saverNow()
    val accent = MaterialTheme.colorScheme.primary
    var own by remember { mutableStateOf(IntSize.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val high = minOf(maxHeight * 0.32f, maxWidth * 0.16f)
        val room = constraints
        Column(
            Modifier.align(Alignment.Center).onSizeChanged { own = it }.graphicsLayer {
                val edge = 36.dp.toPx()
                translationX = ((room.maxWidth - own.width) / 2 - edge).coerceAtLeast(0f) * sway(t.value, 420_000)
                translationY = ((room.maxHeight - own.height) / 2 - edge).coerceAtLeast(0f) * sway(t.value, 290_000, 0.15f)
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val density = LocalDensity.current
            Text(
                saverTime(now), style = TextStyle(fontSize = with(density) { high.toSp() }, lineHeight = with(density) { (high * 1.08f).toSp() }, fontWeight = FontWeight.Light, fontFamily = MaterialTheme.typography.displayLarge.fontFamily).asWritten(),
                color = lerp(Color.White, accent, 0.25f).copy(alpha = 0.82f), maxLines = 1, softWrap = false,
            )
            Text(
                io.github.zahakj.tandem.Dates.text(now.time, io.github.zahakj.tandem.DateKind.Today),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = with(density) { (high * 0.17f).toSp() }, lineHeight = with(density) { (high * 0.24f).toSp() }).asWritten(), color = accent.copy(alpha = 0.65f), maxLines = 1, softWrap = false,
            )
        }
    }
}

/** The time as Tandem's clocks write it. */
internal fun saverTime(d: Date): String = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, io.github.zahakj.tandem.Lang.locale).format(d)
