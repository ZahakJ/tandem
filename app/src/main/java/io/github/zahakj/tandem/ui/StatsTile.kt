package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.inside.GamePictures
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.launch

/*
 * What stands in a small place for a game's picture (StatsArt): a quiet shade of the page while it is read; for a game
 * without one its system's color and its name, or its system's machine where the name has no room. As PlainGameArt, for
 * pages that are one drawing.
 */

/** A game's tile without its picture. [bare]: it has none; else one is still being read, and the tile says nothing. */
internal class PlainTile(val name: String, val system: String, val bare: Boolean, color: Color, text: Color, night: Color) {
    val from = if (bare) lerp(color, night, 0.2f) else text.copy(alpha = 0.1f)
    val to = if (bare) lerp(color, night, 0.55f) else from
    /** Reads on the whole of the tile. */
    val ink = if (bare) Contrast.readable(Contrast.readable(lerp(color, text, 0.7f), from, text), to, text) else text
}

/** The tiles of [keys], whatever is drawn over them: which of them have no picture is looked up once. */
@Composable
internal fun rememberPlainTiles(keys: List<String>): Map<String, PlainTile> {
    val look = Themes.live
    return remember(keys, look, StatsArt.misses, StatsData.version, Libraries.all, Store.meta, GamePictures.revision) {
        keys.associateWith { k ->
            val g = StatsData.byKey[k]
            val system = g?.platform?.id ?: k.substringBefore('/')
            PlainTile(sessionTitle(k, g), system, StatsArt.bare(k), SystemColors.of(system).copy(alpha = 1f), look.text, look.background.copy(alpha = 1f))
        }
    }
}

/**
 * Pictures read together, coming in over their tiles as one. A fade moves nothing, so it is there with less motion too, and
 * with a handheld that saves its battery; not where animations are off.
 */
internal class Wave(private val arts: List<Bitmap>) {
    var come by mutableFloatStateOf(0f)
        private set

    /**
     * Counted in frames that were shown, from the first one that has the pictures: a late one, as the first with many new
     * pictures is, takes no more of the fade than two in time.
     */
    suspend fun run() {
        val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        if (scale > 0f) {
            arts.forEach { it.prepareToDraw() }
            var last = withFrameNanos { it }
            var at = 0f
            while (at < 1f) {
                val now = withFrameNanos { it }
                at += (now - last).coerceAtMost(LATE) / (COMES * scale)
                last = now
                come = at.coerceAtMost(1f).let { it * it * (3f - 2f * it) }
            }
        }
        come = 1f
    }

    private companion object { const val COMES = 250_000_000f; const val LATE = 33_000_000L }
}

/** How far each picture of a page has come in over its tile: those that were there from the first are, the others come softly, all that were read together as one. */
internal class Arrivals(private val seen: MutableSet<String>) {
    private val waves = HashMap<String, Wave>()

    /** Read while drawing, so a page that fades in is only drawn again. */
    fun of(key: String): Float = waves[key]?.come ?: 1f

    /** Those of [arts] not seen before, as one wave; null: there are none. */
    fun next(arts: Map<String, Bitmap>): Wave? {
        val new = arts.filterKeys { seen.add(it) }
        if (new.isEmpty() || Motion.style == AnimationStyle.Off) return null
        return Wave(new.values.toList()).also { for (k in new.keys) waves[k] = it }
    }
}

/** The [Arrivals] of a page of [keys] whose pictures are [arts] so far. */
@Composable
internal fun rememberArrivals(keys: List<String>, arts: Map<String, Bitmap>): Arrivals {
    val a = remember(keys) { Arrivals(arts.keys.toMutableSet()) }
    val wave = remember(a, arts) { a.next(arts) }
    // Each wave goes on to its end, whatever comes after it.
    val scope = rememberCoroutineScope()
    LaunchedEffect(wave) { if (wave != null) scope.launch { wave.run() } }
    return a
}

/** What a tile says and where: its name [text], or its system's machine. */
internal class TileSays(val place: Rect, val text: TextLayoutResult?) { val hold = SketchHold() }

/** The widest part of [r] none of [over] lies on, as high as [r]; null: there is none. */
internal fun clearPart(r: Rect, over: List<Rect>): Rect? {
    var best: Rect? = null
    var x = r.left
    fun part(to: Float) { if (to > x && to - x > (best?.width ?: 0f)) best = Rect(x, r.top, to, r.bottom) }
    for (o in over.filter { it.right > r.left && it.left < r.right }.sortedBy { it.left }) { part(o.left); x = maxOf(x, o.right) }
    part(r.right)
    return best
}

/** Sets the names of tiles in the type they have room for. */
internal class TileWords(private val measurer: TextMeasurer, private val style: TextStyle, private val d: Density) {
    private val widths = HashMap<String, Int>()
    private fun width(s: String) = widths.getOrPut(s) { measurer.measure(s, style, maxLines = 1, softWrap = false).size.width }.coerceAtLeast(1)

    /** What [tile] at [r] says beside those that lie [over] it. */
    fun of(tile: PlainTile, r: Rect, over: List<Rect>): TileSays? = with(d) {
        val place = clearPart(r, over) ?: return null
        val wide = place.width - 10.dp.toPx()
        // No word is cut in two: it gets smaller down to what still reads.
        fun fit(w: Int) = (LARGE * wide / w).coerceAtMost(LARGE)
        fun lines(size: Float) = ((place.height - 6.dp.toPx()) / (size * 1.2f).sp.toPx()).toInt()
        // With room for one line, the whole name gets smaller.
        val size = fit(tile.name.split(' ').maxOf(::width)).let { if (lines(it) > 1) it else fit(width(tile.name) + 1) }
        if (size >= SMALL) {
            val st = style.copy(fontSize = size.sp, lineHeight = (size * 1.2f).sp)
            val lines = lines(size)
            if (lines >= 1) {
                val t = measurer.measure(tile.name, st, TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = wide.toInt().coerceAtLeast(1)))
                if (lines > 1 || !t.hasVisualOverflow) return TileSays(place, t)
            }
        }
        if (minOf(place.width - 6.dp.toPx(), place.height) < 12.dp.toPx()) null else TileSays(place, null)
    }

    companion object {
        const val LARGE = 13f
        const val SMALL = 10f
    }
}

@Composable
internal fun rememberTileWords(): TileWords {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val style = LocalTextStyle.current.forNames().copy(fontSize = TileWords.LARGE.sp, lineHeight = (TileWords.LARGE * 1.2f).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    val d = LocalDensity.current
    return remember(measurer, style, d) { TileWords(measurer, style, d) }
}

/** [tile] over [r]. What it [says] stays readable where the tile steps back ([alpha]). */
internal fun DrawScope.plainTile(tile: PlainTile, says: TileSays?, r: Rect, round: CornerRadius, alpha: Float) {
    drawRoundRect(Brush.linearGradient(listOf(tile.from, tile.to), r.topLeft, r.bottomRight), r.topLeft, r.size, round, alpha = alpha)
    val p = says?.place ?: return
    val seen = alpha + (1f - alpha) * 0.6f
    if (says.text != null) {
        drawText(says.text, tile.ink, Offset(p.center.x - says.text.size.width / 2f, p.center.y - says.text.size.height / 2f), alpha = seen)
        return
    }
    val side = minOf(p.width - 6.dp.toPx(), p.height * 0.62f, 34.dp.toPx())
    val x = p.center.x - side / 2
    val y = p.center.y - side / 2
    val art = ConsoleArt.of(tile.system, ArtSubjects.of(tile.system))
    if (art != null) drawKeptSketch(says.hold, art, x, y, side, side, tile.ink to tile.to, seen) {
        SketchLook.Tones({ s -> lerp(tile.ink, tile.to, when (s) { Stuff.Body -> 0f; Stuff.Second -> 0.3f; Stuff.Light -> 0.12f; Stuff.Screen -> 0.6f; Stuff.Dark -> 0.78f }) })
    } else drawDeviceShape(Devices.of(tile.system), x, y, side, side, SolidColor(tile.ink.copy(alpha = seen)), tile.to.copy(alpha = seen))
}
