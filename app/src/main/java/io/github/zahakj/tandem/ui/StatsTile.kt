package io.github.zahakj.tandem.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.inside.GamePictures
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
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
 * A picture coming in over its tile. A fade moves nothing, so it is there with less motion too, and
 * with a handheld that saves its battery; not where animations are off.
 */
internal class Wave {
    var come by mutableFloatStateOf(0f)
        private set

    /**
     * Counted in frames that were shown, from the first one that has the picture: a late one, as the first with many new
     * ones is, takes no more of the fade than two in time.
     */
    suspend fun run() {
        val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        if (scale > 0f) {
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

/**
 * A game's cover in a place of [size], over its quiet tile and as large as it is drawn: one that was read before is there with
 * the first frame, another comes in softly. A game without one has the tile alone, with its name or its system's machine.
 */
@Composable
internal fun TiledCover(key: String, size: Dp, modifier: Modifier = Modifier) = Box(modifier.size(size).clip(rounded(size * 0.24f))) {
    val tile = rememberPlainTiles(remember(key) { listOf(key) }).getValue(key)
    val words = rememberTileWords()
    val px = with(LocalDensity.current) { size.toPx() }
    val g = JournalData.game(key)
    // A picture only its cover knows of is one too.
    val bare = tile.bare && (g == null || CoverArts.of(LocalContext.current, g).isNullOrEmpty())
    val says = remember(tile, words, px) { if (tile.bare) words.of(tile, Rect(0f, 0f, px, px), emptyList()) else null }
    val cover = remember(key) { CoverIn() }
    Spacer(Modifier.fillMaxSize().drawBehind { cover.drawn = true; if (cover.come < 1f || bare) plainTile(tile, says, Rect(Offset.Zero, this.size), CornerRadius.Zero, 1f) })
    if (bare) return@Box
    val scope = rememberCoroutineScope()
    val shown = { cover.shown(scope) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = cover.come }) {
        if (g != null) GameCover(g, size, fill = true, still = true, onShown = shown) else { SessionArt(key, null); LaunchedEffect(key) { shown() } }
    }
}

/** How far [key]'s picture is in where a page draws it itself; [there]: it has been read, or there is none to wait for. */
@Composable
internal fun rememberCoverIn(key: Any?, there: Boolean): CoverIn {
    val cover = remember(key) { CoverIn() }
    val scope = rememberCoroutineScope()
    SideEffect { if (there) cover.shown(scope) }
    return cover
}

/** How far a cover's picture is in: all the way where its tile was never seen without it. */
internal class CoverIn {
    /** Its tile has been seen without it. */
    var drawn = false
    private var there by mutableStateOf(false)
    private var wave by mutableStateOf<Wave?>(null)
    val come: Float get() = if (!there) 0f else wave?.come ?: 1f

    fun shown(scope: CoroutineScope) {
        if (there) return
        if (drawn && Motion.style != AnimationStyle.Off) wave = Wave().also { scope.launch { it.run() } }
        there = true
    }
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
