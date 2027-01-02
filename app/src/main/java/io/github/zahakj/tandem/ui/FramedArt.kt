package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ArtFrame
import io.github.zahakj.tandem.data.ArtScreen
import io.github.zahakj.tandem.data.Framing
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import java.io.File
import kotlin.math.roundToInt

/*
 * Pictures shown through the frame chosen for them (data/ArtFrame.kt), wherever a picture fills a screen. A frame is
 * a ContentScale and an Alignment, so whatever draws a cropped picture draws a framed one the same way, from the
 * picture's own size once it is read. A picture with no frame is drawn as before, by code that never comes here.
 */

/** A screen's size in px as pictures are read for it. */
internal fun screenPx(slot: ScreenSlot): Pair<Int, Int> =
    ArtFraming.stages[slot]?.let { it.width to it.height } ?: if (slot == ScreenSlot.Top) 1920 to 1080 else 1240 to 1080

/** The screen whose frames a picture on this one shows through, whichever half of Tandem is there. */
internal val ScreenSlot.art: ArtScreen get() = if (this == ScreenSlot.Bottom) ArtScreen.Bottom else ArtScreen.Top

/** The scale of [frame]: over whatever just fills the space, never less than shows all of the picture. */
data class FrameScale(val frame: ArtFrame) : ContentScale {
    override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor {
        if (srcSize.width <= 0f || srcSize.height <= 0f) return ScaleFactor(1f, 1f)
        val k = Framing.cover(srcSize.width, srcSize.height, dstSize.width, dstSize.height) * frame.zoom.coerceIn(0.02f, Framing.MAX_ZOOM)
        return ScaleFactor(k, k)
    }
}

/** The place of [frame]: absolute, a picture is never mirrored. */
data class FrameAlign(val frame: ArtFrame) : Alignment {
    override fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection): IntOffset {
        fun edge(d: Int, s: Int, c: Float) = (s / 2f - c * d).coerceIn(minOf(0f, (s - d).toFloat()), maxOf(0f, (s - d).toFloat())).roundToInt()
        return IntOffset(edge(size.width, space.width, frame.x), edge(size.height, space.height, frame.y))
    }
}

/** The frames in use: a game's, from its details; a wallpaper's, from the look or the theme it came with. */
object ArtFrames {
    /** Every framed picture of every game, by its path: built again when a detail of any game changes. */
    private class Index(val from: Any, val top: Map<String, ArtFrame>, val bottom: Map<String, ArtFrame>)
    @Volatile private var index: Index? = null

    /** The frame of the game picture at [file] on [screen], or null: whoever shows the picture need not know its game. */
    fun of(file: File, screen: ArtScreen): ArtFrame? {
        val meta = Store.meta
        val now = index?.takeIf { it.from === meta } ?: run {
            val top = HashMap<String, ArtFrame>()
            val bottom = HashMap<String, ArtFrame>()
            for (m in meta.values) { m.topFrames?.let(top::putAll); m.bottomFrames?.let(bottom::putAll) }
            Index(meta, top, bottom).also { index = it }
        }
        return (if (screen == ArtScreen.Top) now.top else now.bottom)[file.path]?.tidy()?.takeIf { it.fits(file) }
    }

    /** A wallpaper's key among [Look.wallFrames]. */
    fun wallKey(slot: ScreenSlot, path: String): String = (if (slot == ScreenSlot.Top) "top|" else "bottom|") + path

    /** The frame of the wallpaper at [file] on [slot]: the player's own, else the one its theme came with. */
    fun wall(slot: ScreenSlot, file: File, look: Look, theme: ThemeSpec): ArtFrame? =
        look.wallFrames[wallKey(slot, file.path)]?.tidy()?.takeIf { it.fits(file) } ?: themes(slot, file, theme)

    /** The frame [theme] gives its own wallpaper. */
    fun themes(slot: ScreenSlot, file: File, theme: ThemeSpec): ArtFrame? =
        if (slot == ScreenSlot.Top) theme.frameTop.takeIf { file == theme.wallpaperTop } else theme.frameBottom.takeIf { file == theme.wallpaperBottom }
}

/** [ArtFrames.of], looked up again when a game's details change or a new picture is saved over [file]. */
@Composable
fun rememberArtFrame(file: File?, screen: ArtScreen): ArtFrame? {
    val stamp = file?.let { Images.stampOf(it.path) } ?: 0
    // Only a frame of its own that changed draws it again.
    return remember(file, screen, stamp) { androidx.compose.runtime.derivedStateOf { file?.let { ArtFrames.of(it, screen) } } }.value
}

/** [ArtFrames.wall] under the look and theme in use. */
@Composable
fun rememberWallFrame(file: File, slot: ScreenSlot): ArtFrame? {
    val frames = Store.settings.look.wallFrames
    val theme = Themes.live
    return remember(file, slot, frames, theme) { ArtFrames.wall(slot, file, Store.allSettings.look, theme) }
}

/**
 * [file] read sharp enough to be shown [frame]'s way on a [w] x [h] px space. Every sharpness shares one place in the
 * memory cache, so a closer look starts from the picture as it was and never from nothing.
 */
@Composable
fun rememberFramedRequest(file: File, w: Int, h: Int, frame: ArtFrame): ImageRequest = rememberFramedRequest(file, w, h, frame.zoom)

@Composable
internal fun rememberFramedRequest(file: File, w: Int, h: Int, zoom: Float): ImageRequest {
    val ctx = LocalContext.current
    val stamp = Images.stampOf(file.path)
    val atOnce = LocalArtAtOnce.current
    return remember(file, stamp, w, h, zoom, atOnce) { framedRequest(ctx, file, w, h, zoom, stamp).let { if (atOnce) it.newBuilder().crossfade(0).build() else it } }
}

internal fun framedRequest(ctx: android.content.Context, file: File, w: Int, h: Int, zoom: Float, stamp: Int = 0): ImageRequest {
    val key = coil.memory.MemoryCache.Key("framed:" + file.path + ":" + stamp + if (w < SMALL) ":small" else "")
    return ImageRequest.Builder(ctx).data(file).size(FramedSize(file, w, h, zoom)).precision(coil.size.Precision.INEXACT)
        .memoryCacheKey(key).placeholderMemoryCacheKey(key).build()
}

/** Under this width a copy is a small one, kept apart from the screen's own. */
private const val SMALL = 800

/** The size a picture is read at: as it lies on the screen, no larger than it is, and never more than [MOST] in all. */
internal data class FramedSize(val file: File, val w: Int, val h: Int, val zoom: Float) : coil.size.SizeResolver {
    override suspend fun size(): coil.size.Size = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val (pw, ph) = ArtPick.shownSize(file) ?: return@withContext coil.size.Size(w, h)
        val k = Framing.cover(pw.toFloat(), ph.toFloat(), w.toFloat(), h.toFloat()) * zoom
        val most = kotlin.math.sqrt(MOST / (pw.toFloat() * ph))
        val z = minOf(1f, k, most)
        coil.size.Size((pw * z).roundToInt().coerceAtLeast(1), (ph * z).roundToInt().coerceAtLeast(1))
    }

    private companion object {
        /** In px: 64 MB. Android draws no picture past 100. */
        const val MOST = 16_000_000f
    }
}

/**
 * The edges of a picture lying whole on the screen melt into what is behind it, each only as far as it is away from
 * the screen's own edge: at the edge itself nothing fades. [place] is read while drawing.
 */
internal fun Modifier.frameEdges(place: (w: Float, h: Float) -> Framing.Place?): Modifier =
    // A picture that covers the screen has no edge to melt, and needs no layer of its own.
    graphicsLayer {
        compositingStrategy = if (place(size.width, size.height)?.covers(size.width, size.height) != false) CompositingStrategy.Auto else CompositingStrategy.Offscreen
    }.drawWithContent {
        drawContent()
        val p = place(size.width, size.height)?.takeIf { !it.covers(size.width, size.height) } ?: return@drawWithContent
        val ex = p.width * SOFT_EDGE
        val ey = p.height * SOFT_EDGE
        fun side(gap: Float, edge: Float) = 1f - (gap / edge.coerceAtLeast(1f)).coerceIn(0f, 1f)
        fun fade(alpha: Float, from: Offset, to: Offset, at: Offset, area: Size) {
            if (alpha < 0.999f) drawRect(Brush.linearGradient(listOf(Color.Black.copy(alpha = alpha), Color.Black), from, to), at, area, blendMode = BlendMode.DstIn)
        }
        val r = p.left + p.width
        val b = p.top + p.height
        fade(side(p.left, ex), Offset(p.left, 0f), Offset(p.left + ex, 0f), Offset(p.left, 0f), Size(ex, size.height))
        fade(side(size.width - r, ex), Offset(r, 0f), Offset(r - ex, 0f), Offset(r - ex, 0f), Size(ex, size.height))
        fade(side(p.top, ey), Offset(0f, p.top), Offset(0f, p.top + ey), Offset(0f, p.top), Size(size.width, ey))
        fade(side(size.height - b, ey), Offset(0f, b), Offset(0f, b - ey), Offset(0f, b - ey), Size(size.width, ey))
    }

/** The share of a whole picture's side that fades (ContainedArt's). */
private const val SOFT_EDGE = 0.06f

/** What fills a screen round a picture shown whole: a blurred copy of it over [tint]. */
@Composable
internal fun FrameFill(file: File, tint: Color, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val stamp = Images.stampOf(file.path)
    val small = remember(file, stamp) { ImageRequest.Builder(ctx).data(file).size(160).memoryCacheKey("blur:" + file.path + "@" + stamp).build() }
    Box(modifier.fillMaxSize().background(Palette.NightDeep).background(Brush.linearGradient(listOf(tint.copy(alpha = 0.5f), tint.copy(alpha = 0.12f))))) {
        AsyncImage(small, null, Modifier.fillMaxSize().blur(36.dp, BlurredEdgeTreatment.Rectangle).graphicsLayer { alpha = 0.75f }, contentScale = ContentScale.Crop)
    }
}

/** [file] smaller than its space, where [frame] puts it: whole, over a blurred copy of itself. It holds still. */
@Composable
internal fun FramedWhole(file: File, frame: ArtFrame, tint: Color, w: Int, h: Int, modifier: Modifier = Modifier, onLoading: (() -> Unit)? = null, onShown: (() -> Unit)? = null, onError: (() -> Unit)? = null) {
    var pic by remember(file) { mutableStateOf(Size.Unspecified) }
    Box(modifier) {
        FrameFill(file, tint)
        AsyncImage(
            rememberFramedRequest(file, w, h, frame), null,
            Modifier.fillMaxSize().frameEdges { sw, sh -> pic.takeIf { it.isSpecified }?.let { Framing.place(frame, it.width, it.height, sw, sh) } },
            onLoading = onLoading?.let { f -> { _ -> f() } }, onSuccess = { pic = it.painter.intrinsicSize; onShown?.invoke() }, onError = onError?.let { f -> { _ -> f() } },
            alignment = remember(frame) { FrameAlign(frame) }, contentScale = remember(frame) { FrameScale(frame) },
        )
    }
}

/** [file] through [frame], still: for the small copies of a screen. [w] x [h] is what it is read for, in px. */
@Composable
internal fun FramedPicture(file: File, frame: ArtFrame, w: Int, h: Int, modifier: Modifier = Modifier, onLoading: (() -> Unit)? = null, onShown: (() -> Unit)? = null, onError: (() -> Unit)? = null) {
    if (frame.zoom < 1f) FramedWhole(file, frame, Color.Transparent, w, h, modifier, onLoading, onShown, onError)
    else AsyncImage(rememberFramedRequest(file, w, h, frame), null, modifier, onLoading = onLoading?.let { f -> { _ -> f() } }, onSuccess = onShown?.let { f -> { _ -> f() } }, onError = onError?.let { f -> { _ -> f() } }, alignment = remember(frame) { FrameAlign(frame) }, contentScale = remember(frame) { FrameScale(frame) })
}

/** What the wallpaper rows' Adjust works on: the picture of an option, and what opens the editor for it. */
class Adjustable(val file: File, val open: () -> Unit)

/** Adjust for the wallpaper [choice] of [slot]; null for one that is drawn, a video, or no longer there. */
internal fun adjustableWall(slot: ScreenSlot, choice: String): Adjustable? {
    val theme = Themes.live
    val file = when {
        choice == "theme" -> if (slot == ScreenSlot.Top) theme.wallpaperTop else theme.wallpaperBottom
        choice.startsWith("file:") -> File(choice.removePrefix("file:"))
        else -> null
    }?.takeIf { ArtFraming.can(it) } ?: return null
    return Adjustable(file) {
        val key = ArtFrames.wallKey(slot, file.path)
        fun now() = Store.allSettings.look
        val saved = now().wallFrames[key]?.tidy()?.takeIf { it.fits(file) }
        ArtFraming.open(slot, file, saved, busiest = false, veil = now().wallDim.coerceIn(0f, 0.9f), given = ArtFrames.themes(slot, file, theme)?.tidy()) { frame ->
            val was = now()
            val used = if (slot == ScreenSlot.Top) was.wallTop else was.wallBottom
            if (frame != saved || used != choice) {
                updateLook { l ->
                    val framed = l.copy(wallFrames = if (frame == null) l.wallFrames - key else l.wallFrames + (key to frame))
                    if (slot == ScreenSlot.Top) framed.copy(wallTop = choice) else framed.copy(wallBottom = choice)
                }
                // In Make it yours it is part of the draft, whose own Undo takes it back.
                if (!Studio.showing) Undo.offer(Tx.s(if (frame == null && saved != null) R.string.frame_auto_toast else R.string.frame_kept_toast)) {
                    updateLook { l ->
                        val old = was.wallFrames[key]
                        val framed = l.copy(wallFrames = if (old == null) l.wallFrames - key else l.wallFrames + (key to old))
                        if (slot == ScreenSlot.Top) framed.copy(wallTop = used) else framed.copy(wallBottom = used)
                    }
                }
            }
            if (Studio.showing) Studio.adjusted() else ChoicePicker.close()
        }
    }
}
