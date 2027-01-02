package io.github.zahakj.tandem.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.graphics.BitmapFactory
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import coil.compose.AsyncImage
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.data.FolderStyle
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.TileFrame

/*
 * What an icon of the grid looks like, wherever it is drawn: on the grid, in the hand, in its menu and where it is
 * designed. Three kinds: its picture cut to its shape; the same in a frame of its own colour (Make it yours › Icon
 * frame); or free, the picture whole with its own outline and a soft shadow under it (the icon's Shape).
 */

object TileFaces {
    /** Only a picture has an outline of its own: what Tandem draws, and a picture that moves, fill their tile. */
    fun canBeFree(item: GridItem): Boolean = canBeFree(item.art)

    private fun canBeFree(art: TileArt): Boolean = when (val a = art.bare) {
        is TileArt.Picture -> true
        // A game on the PC keeps its tile, and the mark on it.
        // Without a box there is no picture to show; one not read yet may well be there.
        is TileArt.GameBox -> a.game.remote == null && CoverArts.of(a.game).let { it == null || CoverArts.boxOf(it) != null }
        is TileArt.Rendered -> a.spec is PictureArt
        else -> false
    }

    /** The file of the picture a free tile shows, once it is known; null for one of Tandem's own. */
    fun picture(item: GridItem): File? = when (val a = item.art.bare) {
        is TileArt.Picture -> a.file
        is TileArt.GameBox -> {
            // While its pictures are read again the list is the one from before: a box it doesn't have yet is the newer one.
            val arts = CoverArts.of(a.game)
            val own = a.game.meta.box
            if (own != null && arts?.any { it.file.path == own } != true && File(own).isFile) File(own) else arts?.let { CoverArts.boxOf(it)?.file }
        }
        else -> null
    }

    /** This tile is drawn as its picture alone. */
    fun isFree(style: FolderStyle?, art: TileArt): Boolean = style?.shape == FolderStyle.SHAPE_FREE && canBeFree(art)

    /** (A present is a whole tile until it is opened: its paper covers one.) */
    fun isFree(item: GridItem): Boolean = isFree(item.style, item.art) && !NewWrap.hides(item.game)

    /** The frame's colour: pale beside a light theme, deep in a dark one, and nearer the icon's own as it is [lit]. */
    fun tone(own: Color, lit: Float, dark: Boolean, ground: Color): Color {
        val rest = if (dark) lerp(own, ground, 0.42f) else lerp(own, Color.White, 0.62f)
        return lerp(rest, own, lit.coerceIn(0f, 1f) * if (dark) 0.75f else 0.8f)
    }
}

/** Which pictures have an outline of their own, and how wide they are for their height. Asked once for each file. */
internal object CutOuts {
    class Cut(val free: Boolean, val ratio: Float)

    private val known = mutableStateMapOf<String, Cut>()
    private fun key(f: File) = f.path + "|" + f.lastModified()

    /** What is known of [key]. */
    fun of(key: String): Cut? = known[key]

    /** What is known of [f], without reading it. */
    fun seen(f: File): Cut? = known[key(f)]

    /** Reads it small: its corners tell. One that can't be read is left as it is. */
    fun look(f: File): Cut {
        val key = key(f)
        return known[key] ?: runCatching {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, o)
            val ratio = o.outWidth.toFloat() / o.outHeight
            val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = maxOf(1, maxOf(o.outWidth, o.outHeight) / 64) })!!
            val x = b.width - 1
            val y = b.height - 1
            val clear = b.hasAlpha() && listOf(b.getPixel(0, 0), b.getPixel(x, 0), b.getPixel(0, y), b.getPixel(x, y)).count { it ushr 24 < 40 } >= 2
            b.recycle()
            Cut(clear, ratio)
        }.getOrDefault(Cut(true, 1f)).also { known[key] = it }
    }

    /** [f]'s, read off the main thread; null until then. */
    @Composable
    fun rememberCut(f: File): Cut? {
        val key = remember(f) { key(f) }
        val cut = of(key)
        if (cut == null) LaunchedEffect(key) { withContext(Dispatchers.IO) { look(f) } }
        return cut
    }
}

/** A game's box whole, as the covers have it: its file was looked up with them, off the main thread. */
@Composable
internal fun FreeBox(game: Game, size: Dp) {
    val box = CoverArts.of(game)?.let { CoverArts.boxOf(it) } ?: return
    AsyncImage(rememberSizedRequest(box.file, tilePx(size)), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
}

/** The colour of [item]'s highlight: its frame's where it has one, so that the two are never of different colours. */
@Composable
internal fun tileColor(item: GridItem): Color =
    if (TileFrame.share(Store.settings.look.tileFrame) > 0f && !TileFaces.isFree(item)) frameColor(item).value else item.color

/** The colour [item]'s frame takes: the one it was given, a game's from its cover, else its own. */
@Composable
private fun frameColor(item: GridItem): State<Color> {
    val game = item.game?.takeIf { item.style?.color == null }
    val cover = if (game == null) null else CoverColors.of(LocalContext.current, game)
    // A cover read for the first time eases in; the rest never change by themselves.
    return if (game == null) rememberUpdatedState(item.color) else animateColorAsState(cover ?: item.color, Motion.fade(200), label = "frame-color")
}

/**
 * [item]'s face, [w] by [h], with [corner] already worked out for it ([FolderLooks.cornerOf]). [side]: one cell of the
 * grid, which the frame goes by. [big]: it covers more than one cell. [dims]: a hidden one is fainter, as on the grid; in the
 * hand, its menu and the editor it is not: an editor shows the game as it is. [lit]: how far it has the highlight, read while drawing.
 */
@Composable
internal fun TileFace(
    item: GridItem, w: Dp, h: Dp, side: Dp, corner: Dp, modifier: Modifier = Modifier,
    big: Boolean = false, wraps: Boolean = true, dims: Boolean = false, lit: () -> Float = { 0f },
) {
    val share = TileFrame.share(Store.settings.look.tileFrame)
    val dim = if (dims && item.hidden) HiddenAlpha else 1f
    if (TileFaces.isFree(item)) {
        val file = TileFaces.picture(item)
        val cut = file?.let { CutOuts.rememberCut(it) }
        if (file != null && cut?.free != true) {
            // Not known yet: nothing, for as long as a picture takes to come anyway.
            Box(modifier.size(w, h).graphicsLayer { alpha = dim }, contentAlignment = Alignment.Center) { if (cut != null) WholePicture(item, file, cut.ratio, w, h, side * share, corner, lit) }
            return
        }
        Box(modifier.size(w, h).freeShadow().graphicsLayer { alpha = dim }) { TileArtView(item.art, maxOf(w, h), corner = 0f, free = true) }
        return
    }
    val shape = rounded(corner)
    if (share <= 0f) {
        Box(modifier.size(w, h).graphicsLayer { this.shape = shape; clip = true; alpha = dim }) {
            if (big) { BigTileArt(item, w, h, Modifier.underPaper(item.game.takeIf { wraps })); if (wraps) item.game?.let { WrapOver(it) } } else TileArtView(item.art, w, corner = corner / w, wraps = wraps, told = !wraps)
        }
        return
    }
    val color = frameColor(item)
    val dark = Themes.live.dark
    val ground = Palette.Night.copy(alpha = 1f)
    val edge = side * share
    val inner = (corner - edge).coerceAtLeast(0.dp)
    val innerShape = rounded(inner)
    Box(
        modifier.size(w, h).graphicsLayer { alpha = dim }.drawBehind { drawFrame(TileFaces.tone(color.value, lit(), dark, ground), corner.toPx(), dark) },
        contentAlignment = Alignment.Center,
    ) {
        val iw = w - edge * 2
        val ih = h - edge * 2
        Box(Modifier.size(iw, ih).graphicsLayer { this.shape = innerShape; clip = true }) {
            if (big) { BigTileArt(item, iw, ih, Modifier.underPaper(item.game.takeIf { wraps })); if (wraps) item.game?.let { WrapOver(it) } } else TileArtView(item.art, iw, corner = inner / iw, wraps = wraps, told = !wraps)
        }
    }
}

/** A picture without an outline of its own, free: whole all the same, as a tile of its own proportions with round corners and [edge] of a frame. */
@Composable
private fun WholePicture(item: GridItem, file: File, ratio: Float, w: Dp, h: Dp, edge: Dp, corner: Dp, lit: () -> Float) {
    val color = frameColor(item)
    val dark = Themes.live.dark
    val ground = Palette.Night.copy(alpha = 1f)
    val ih = minOf(h - edge * 2, (w - edge * 2) / ratio)
    val iw = ih * ratio
    val round = corner * ((minOf(iw, ih) + edge * 2) / minOf(w, h))
    val innerShape = rounded((round - edge).coerceAtLeast(0.dp))
    Box(
        Modifier.size(iw + edge * 2, ih + edge * 2).drawBehind { if (edge > 0.dp) drawFrame(TileFaces.tone(color.value, lit(), dark, ground), round.toPx(), dark) },
        contentAlignment = Alignment.Center,
    ) { AsyncImage(rememberSizedRequest(file, tilePx(maxOf(w, h))), null, Modifier.size(iw, ih).graphicsLayer { shape = innerShape; clip = true }, contentScale = ContentScale.Crop) }
}

/** The frame as one piece under the picture, with a fine light edge so that it stands off a ground of its own colour. */
private fun DrawScope.drawFrame(tone: Color, corner: Float, dark: Boolean) {
    drawRoundRect(tone, cornerRadius = CornerRadius(corner))
    val line = 1.dp.toPx()
    drawRoundRect(
        Color.White.copy(alpha = if (dark) 0.14f else 0.6f), Offset(line / 2, line / 2), Size(size.width - line, size.height - line),
        CornerRadius((corner - line / 2).coerceAtLeast(0f)), style = Stroke(line),
    )
}

/** Where a picture without a tile stands: a soft oval at its foot. */
private fun Modifier.freeShadow(): Modifier = drawWithCache {
    val r = size.minDimension * 0.34f
    val at = Offset(size.width / 2f, size.height * 0.95f)
    val ink = Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.3f), Color.Black.copy(alpha = 0.14f), Color.Transparent), at, r)
    onDrawBehind { scale(size.width / size.minDimension, 0.2f, at) { drawCircle(ink, r, at) } }
}

/** Icon frame's picture: three icons in [frame], as round as the grid has them, so large that thin and thick are told apart. */
@Composable
internal fun TileFrameScene(frame: String, roundness: Float) {
    val t = Themes.live
    Box(
        Modifier.fillMaxSize().background(t.background).clipToBounds().drawBehind {
            // A low picture shows the upper part of them.
            val tile = size.width / 3.9f
            val gap = tile * 0.2f
            val top = maxOf(size.height * 0.16f, (size.height - tile) / 2f)
            val left = (size.width - tile * 3 - gap * 2) / 2f
            listOf(t.peach, t.sky, t.lavender).forEachIndexed { i, c -> drawFramedTile(Offset(left + i * (tile + gap), top), tile, c, frame, roundness, t) }
        },
    )
}

/** A small icon as the previews draw it: its colour for a picture, in its frame. */
internal fun DrawScope.drawFramedTile(at: Offset, side: Float, color: Color, frame: String, roundness: Float, t: ThemeSpec, lit: Boolean = false) {
    val corner = side * roundness.coerceIn(0f, 0.5f)
    val edge = side * TileFrame.share(frame)
    if (edge > 0f) drawRoundRect(TileFaces.tone(color, if (lit) 1f else 0f, t.dark, t.background), at, Size(side, side), CornerRadius(corner))
    val from = at + Offset(edge, edge)
    val s = side - edge * 2
    drawRoundRect(
        Brush.linearGradient(listOf(lerp(color, Color.White, 0.18f), color, lerp(color, Color.Black, 0.25f)), from, from + Offset(s, s)),
        from, Size(s, s), CornerRadius(TileFrame.inner(corner, edge)),
    )
}
