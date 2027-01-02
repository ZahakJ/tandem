package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.ComposeShader
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.zahakj.tandem.Backdrop
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/*
 * The icon grid's other screen as one big picture (Look.gridDetails "picture"): what is highlighted fills it with its own
 * art, sharp and still, with its logo and one short line in the lower corner.
 *
 * What is highlighted next is made ready whole (its picture, its logo) before anything moves, so there is never a screen
 * without a picture. Then it comes in from the side the highlight went to, through one wide soft edge. No more than the
 * picture on show and the next one are held: nothing of theirs is in the image cache, and with Tandem out of sight
 * (a game is in front) neither is: a small one of what was shown waits there.
 *
 * What has no art for a whole screen (a system, a folder, an app, a widget, a game with only a small cover) is never blown
 * up: its cover or its icon stands sharp on a ground of its own colour.
 */
internal object BigPicture {
    /** A present's page was here since: what stood before it is not what it opens from. */
    var wrapped = false

    /** What a setup just put on puts first, and until when: the highlight finds its way there over others, which never come in. */
    private var due: Pair<String, Long>? = null
    fun due(key: String) { due = key to android.os.SystemClock.uptimeMillis() + 700 }

    /** How long [key] waits for the one that is due. */
    fun waits(key: String?): Long = due?.takeIf { it.first != key }?.let { it.second - android.os.SystemClock.uptimeMillis() }?.coerceIn(0, 700) ?: 0

    /** The other screen's look on the icon grid. */
    const val ID = "picture"

    /** One change, in ms; the words have changed before it is over. */
    const val TURN_MS = 300f
    /** What is left of a change once something else is highlighted already. */
    const val HURRY_MS = 120f
    /** How wide the soft edge is that a picture comes in through, as a share of the screen. */
    const val EDGE = 0.7f
    /** Between two things on their grounds the edge is this narrow, on each side of its middle: they never show through each other. */
    const val PARTS = 0.09f
    /** How far a picture travels meanwhile, as a share of the screen. */
    const val TRAVEL = 0.05f
    /** Of the change, when the old words are gone and the new ones are there. */
    const val WORDS_OUT = 0.3f
    const val WORDS_IN = 0.8f

    val on: Boolean get() = IconGrid.enabled && Store.settings.look.gridDetails == ID

    /** Something's big picture is on a screen: its words make room for the buttons there ([KeysFoot]). */
    val up: Boolean get() = shows > 0
    var shows by mutableIntStateOf(0)

    /**
     * Whether a picture of this [kind] and size may fill a [w] x [h] px screen: key art may be enlarged up to twice (most of
     * it is a banner lower than the screen), a screenshot only a little, a box never.
     */
    fun fills(kind: Backdrop.Kind, sw: Int, sh: Int, w: Int, h: Int): Boolean = when (kind) {
        Backdrop.Kind.Box -> false
        Backdrop.Kind.Key -> ArtFit.coverZoom(sw, sh, w, h) <= 2f
        else -> ArtFit.coverZoom(sw, sh, w, h) <= ArtFit.SOFT
    }

    /**
     * How large a picture of [sw] x [sh] px stands in a room of [w] x [h]: no more than half again its size. A picture as
     * small as an old handheld's screen is made of dots, and grows by whole dots.
     */
    fun stands(sw: Int, sh: Int, w: Float, h: Float): Float {
        val k = minOf(w / sw, h / sh)
        return if (dots(sw, sh) && k >= 2f) kotlin.math.floor(k) else minOf(k, ArtFit.SOFT)
    }

    fun dots(sw: Int, sh: Int): Boolean = maxOf(sw, sh) <= 400 && sw >= sh

    /** Which way the highlight went from one place to another: along one axis, 0 when it stayed. */
    fun way(dx: Float, dy: Float): Offset = when {
        dx == 0f && dy == 0f -> Offset.Zero
        abs(dx) >= abs(dy) -> Offset(if (dx > 0f) 1f else -1f, 0f)
        else -> Offset(0f, if (dy > 0f) 1f else -1f)
    }

    /** Where a change is after [dt] more ms of one that takes [ms], going to [to]. */
    fun step(at: Float, to: Float, dt: Float, ms: Float): Float = if (ms <= 0f) to else if (to > at) minOf(to, at + dt / ms) else maxOf(to, at - dt / ms)

    /** How much of the old words, and of the new ones, shows at [t] of a change: never both. */
    fun leaving(t: Float): Float = (1f - t / WORDS_OUT).coerceIn(0f, 1f)
    /** What stands on the ground has gone and come a little sooner than the words, so the ground is never bare. */
    fun thing(t: Float, leaves: Boolean): Float = if (leaves) (1f - t / 0.5f).coerceIn(0f, 1f) else ((t - 0.32f) / 0.5f).coerceIn(0f, 1f)
    fun coming(t: Float): Float = ((t - WORDS_OUT) / (WORDS_IN - WORDS_OUT)).coerceIn(0f, 1f)

    /** Where the middle of the edge is at [e] of the way: from 0 on the side it goes over to, to 1 on the side it comes from. */
    fun line(e: Float): Float = 1f - e * (1f + EDGE) + EDGE / 2f

    /**
     * The part of an [sw] x [sh] picture that a [w] x [h] screen shows, when all of it would take more than twice the
     * screen's memory (a very long banner): left, top, width and height in its own px. Null: it is read whole.
     */
    fun part(sw: Int, sh: Int, w: Int, h: Int, scale: ContentScale, align: Alignment): IntArray? {
        if (sw <= 0 || sh <= 0 || w <= 0 || h <= 0) return null
        val read = minOf(1f, ArtFit.coverZoom(sw, sh, w, h))
        if (sw * read * (sh * read) <= 2f * w * h) return null
        val k = scale.computeScaleFactor(Size(sw.toFloat(), sh.toFloat()), Size(w.toFloat(), h.toFloat())).scaleX
        // Smaller than the screen, its ground shows round it.
        if (sw * k < w - 1f || sh * k < h - 1f) return null
        val at = align.align(IntSize((sw * k).toInt(), (sh * k).toInt()), IntSize(w, h), LayoutDirection.Ltr)
        val pw = (w / k).roundToInt().coerceIn(1, sw); val ph = (h / k).roundToInt().coerceIn(1, sh)
        return intArrayOf((-at.x / k).roundToInt().coerceIn(0, sw - pw), (-at.y / k).roundToInt().coerceIn(0, sh - ph), pw, ph)
    }
}

/** What is to be shown; the same while [id] is. */
private class Wanted(val spot: Spot, val line: String, val id: List<Any?>) {
    override fun equals(other: Any?) = other is Wanted && other.id == id
    override fun hashCode() = id.hashCode()
}

/** One thing ready to be shown. [full] fills the screen; [thing] stands on the ground instead. */
private class BigScene(
    val want: Wanted, val full: Bitmap?, val align: Alignment, val scale: ContentScale, val thing: Bitmap?, val logo: Bitmap?,
    /** Its words and the clock in its corner: light or dark, and what shade they need. */
    val ink: BigInk,
    /** The same picture a quarter of the screen wide and less: all that is kept of it behind a game. */
    val small: Bitmap? = null,
    /** Its picture was given back: the small one stands in until it is there again. */
    val bare: Boolean = false,
) {
    val shader = full?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    fun bared() = BigScene(want, small, align, scale, thing, logo, ink, small, bare = true)
}

private class BigStage {
    var shown by mutableStateOf<BigScene?>(null)
    var next by mutableStateOf<BigScene?>(null)
    /** How far [next] has come in, 0 to 1. */
    var turn by mutableFloatStateOf(0f)
    var way = Offset.Zero

    /**
     * How much of [s]'s words shows. What is neither on show nor on its way shows nothing: it stays composed for a
     * frame after it has gone.
     */
    fun words(s: BigScene): Float = when {
        s === next -> BigPicture.coming(turn)
        s !== shown -> 0f
        next != null -> BigPicture.leaving(turn)
        else -> 1f
    }

    /** The same for the thing on its ground. Where the edge parts two of them both are whole. */
    fun thing(s: BigScene): Float = when {
        s !== next && s !== shown -> 0f
        next == null || parts -> 1f
        else -> BigPicture.thing(turn, leaves = s !== next)
    }
    private val eased: Float get() = androidx.compose.animation.core.FastOutSlowInEasing.transform(turn)
    /** How light the clock's letters are now, 0 to 1. */
    fun clock(): Float {
        val from = shown?.ink?.clock; val to = next?.ink?.clock
        fun v(l: Boolean?) = if (l == false) 0f else 1f
        return if (to == null) v(from) else if (from == null) v(to) else v(from) + (v(to) - v(from)) * eased
    }
    /** The shade under the words or the clock now. */
    fun shade(of: (BigInk) -> BigShade?): Brush? = if (next == null) BigShade.brush(shown?.ink?.let(of), null, 0f) else BigShade.brush(shown?.ink?.let(of), next?.ink?.let(of), eased)

    val parts: Boolean get() = next != null && shown != null && way != Offset.Zero

    /** The pictures are given back; a small one of what was shown stays, and is there at once when it is seen again. */
    fun rest() {
        val large = listOfNotNull(shown, next, spent).filter { !it.bare }.mapNotNull { it.full }
        shown = (next ?: shown)?.let { if (it.bare) it else it.bared() }; next = null; spent = null; turn = 0f
        // Out of sight no new frame comes to let go of the last one, so their memory is given back here. Nothing draws them again: what is shown is the small one.
        // A picture no wider than the small one would be is its own small one, and stays.
        large.forEach { if (it !== shown?.small) it.recycle() }
    }

    suspend fun go(to: Float, ms: () -> Float) {
        var last = 0L
        if (ms() <= 0f) turn = to
        while (turn != to) withFrameNanos { now ->
            // A frame that came late does not make a jump.
            val dt = if (last == 0L) 16f else ((now - last) / 1e6f).coerceIn(0f, 34f)
            last = now
            turn = BigPicture.step(turn, to, dt, ms())
        }
    }

    /** What a page that opens leaves behind of it: as [rest], without giving back what may still be drawn for a frame. */
    fun leave(slot: ScreenSlot) { left = (next ?: shown)?.let { slot to if (it.bare) it else it.bared() } }

    companion object {
        private var left: Pair<ScreenSlot, BigScene>? = null

        /** What was left on [slot] is there in the first frame, small, until what is highlighted now ([want]) is: sharper when it is the same, turned to when not. The home's other screen is never empty. */
        fun back(slot: ScreenSlot, want: Wanted?) = BigStage().apply { shown = left?.takeIf { want != null && it.first == slot && !BigPicture.wrapped && BigPicture.waits(null) == 0L }?.second; left = null; BigPicture.wrapped = false }
    }

    /** What has gone: nothing draws it any more two frames later. */
    private var spent: BigScene? = null

    /** The new one is the one on show. The old one's memory is given back now, not whenever the next collection comes. */
    suspend fun land() {
        val b = next ?: return
        spend(shown); shown = b; next = null; turn = 0f
        clear()
    }

    /** The picture of what stands there as a small one: no change to be seen, only sharper. */
    suspend fun sharpen(s: BigScene) { spend(shown); shown = s; clear() }

    /** Turned round, the one on its way is what goes. */
    suspend fun turnBack() { spend(next); next = null; turn = 0f; clear() }

    /** One that still waits is left to the collector: it may have been drawn a moment ago. */
    private fun spend(s: BigScene?) { spent = s }

    suspend fun clear() {
        val s = spent ?: return
        repeat(2) { withFrameNanos { } }
        spent = null
        s.full?.recycle(); s.small?.recycle(); s.thing?.recycle(); s.logo?.recycle()
    }
}

/** What a game's one quiet line says: its system, how long it was played and when last. */
internal fun quietLine(g: io.github.zahakj.tandem.Game): String = listOf(
    g.platform.name, g.meta.playSeconds.let { if (it >= 60) formatPlayLong(it) else "" }, if (g.meta.lastPlayed > 0) playedAgo(g.meta.lastPlayed) else "",
).filter { it.isNotBlank() }.joinParts()

/** The line under the name: what it belongs to, and how long it was played. */
private fun bigLine(s: Spot): String {
    val g = s.game
    return when {
        g != null -> {
            val running = RunningGames.list.any { it.game?.key == g.key }
            if (g.remote == null && !running) return quietLine(g)
            listOf(g.platform.name, if (g.remote != null) ShopWords.state(g) else Tx.s(R.string.home_spot_running))
        }
        s.empty -> listOf(Tx.s(if (IconGrid.moving?.carried == true) R.string.home_spot_empty_paste else R.string.home_spot_empty_add))
        // A widget's size is no news here.
        s.widget -> listOf(s.type)
        s.app != null -> listOf(s.type)
        else -> listOf(s.detail.ifBlank { s.type }, s.blurb.takeIf { it.length <= 32 }.orEmpty())
    }.filter { it.isNotBlank() }.joinParts()
}

/** The [part] of the picture at [file] that a screen [w] px wide shows, no larger than it is shown; null when it cannot be read so. */
private fun cut(file: File, part: IntArray, whole: Pair<Int, Int>, w: Int): Bitmap? {
    val s = minOf(1f, w.toFloat() / part[2])
    val to = android.util.Size((whole.first * s).roundToInt().coerceAtLeast(1), (whole.second * s).roundToInt().coerceAtLeast(1))
    val l = (part[0] * s).toInt(); val t = (part[1] * s).toInt()
    val r = android.graphics.Rect(l, t, minOf(to.width, l + (part[2] * s).roundToInt().coerceAtLeast(1)), minOf(to.height, t + (part[3] * s).roundToInt().coerceAtLeast(1)))
    return listOf(ImageDecoder.ALLOCATOR_DEFAULT, ImageDecoder.ALLOCATOR_SOFTWARE).firstNotNullOfOrNull { kept ->
        runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { d, _, _ -> d.allocator = kept; d.setTargetSize(to.width, to.height); d.crop = r } }.getOrNull()
    }
}

/** A picture by itself, held by nobody but who asked: the image cache never hears of it. */
private suspend fun alone(ctx: android.content.Context, file: File, w: Int, h: Int, fill: Boolean): Bitmap? = (coil.Coil.imageLoader(ctx).execute(
    coil.request.ImageRequest.Builder(ctx).data(file).size(w, h).scale(if (fill) coil.size.Scale.FILL else coil.size.Scale.FIT)
        .precision(coil.size.Precision.INEXACT).memoryCachePolicy(coil.request.CachePolicy.DISABLED).build(),
).drawable as? BitmapDrawable)?.bitmap

/** Where the light of a ground goes from its middle: how far, and its colour there. */
private val GroundStops = floatArrayOf(0f, 0.45f, 1f)
private fun groundColors(color: Color) = intArrayOf(lerp(color, Color.White, 0.08f).toArgb(), lerp(color, Deep, 0.34f).toArgb(), lerp(color, Deep, 0.74f).toArgb())
private fun groundLight(size: Size, rtl: Boolean): Offset {
    val at = thingAt(size.width / size.height)
    return Offset(size.width * ((if (rtl) -at.horizontalBias else at.horizontalBias) * 0.5f + 0.5f), size.height * 0.44f)
}

/** A picture of [b] the processor can read: itself, or a copy the caller gives back. */
private fun readable(b: Bitmap): Bitmap? = if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b

/** How light the screen is all over with [b] on it as it is shown there, or with the ground alone. */
private fun light(b: Bitmap?, align: Alignment, scale: ContentScale, color: Color, w: Int, h: Int, rtl: Boolean): Lit {
    val k = if (b == null) 1f else scale.computeScaleFactor(Size(b.width.toFloat(), b.height.toFloat()), Size(w.toFloat(), h.toFloat())).scaleX
    val at = if (b == null) androidx.compose.ui.unit.IntOffset.Zero else align.align(IntSize((b.width * k).toInt(), (b.height * k).toInt()), IntSize(w, h), LayoutDirection.Ltr)
    val size = Size(w.toFloat(), h.toFloat()); val colors = groundColors(color); val lit = groundLight(size, rtl)
    fun ground(x: Float, y: Float): Int {
        val t = ((Offset(x, y) - lit).getDistance() / (size.maxDimension * 0.78f)).coerceIn(0f, 1f)
        val i = if (t < GroundStops[1]) 0 else 1
        return androidx.core.graphics.ColorUtils.blendARGB(colors[i], colors[i + 1], (t - GroundStops[i]) / (GroundStops[i + 1] - GroundStops[i]))
    }
    val cols = ArtLight.COLS * 4; val rows = ArtLight.ROWS * 4
    val px = IntArray(cols * rows) { i ->
        val sx = (i % cols + 0.5f) / cols * w; val sy = (i / cols + 0.5f) / rows * h
        val x = ((sx - at.x) / k).toInt(); val y = ((sy - at.y) / k).toInt()
        if (b != null && sx >= at.x && sy >= at.y && x < b.width && y < b.height) b.getPixel(x, y) else ground(sx, sy)
    }
    return Lit(ArtLight.of(px, cols, rows), FloatArray(px.size) { ArtLight.greyOf(Color(px[it])) }, cols, rows)
}

/** What was measured of a screen: how light it is, and finer, the grey of every point looked at. */
private class Lit(val light: ArtLight, private val greys: FloatArray, private val cols: Int, private val rows: Int) {
    /** Whether enough of [part] is clearly lighter or darker than the rest of it, such as windows in a wall. */
    fun busy(part: Rect): Boolean {
        val v = ArrayList<Float>()
        for (y in (part.top * rows).toInt() until (part.bottom * rows).roundToInt().coerceAtMost(rows)) for (x in (part.left * cols).toInt() until (part.right * cols).roundToInt().coerceAtMost(cols)) v += greys[y * cols + x]
        if (v.isEmpty()) return false
        v.sort(); val middle = v[v.size / 2]
        return v.count { abs(it - middle) > 0.15f } > v.size * 0.1f
    }
}

/** What [b], a logo, is made of: its solid pixels, some of them. */
private fun solid(b: Bitmap): IntArray {
    val soft = readable(b) ?: return IntArray(0)
    val px = ArrayList<Int>()
    for (j in 0 until 32) for (i in 0 until 96) { val p = soft.getPixel((i * 2 + 1) * soft.width / 192, (j * 2 + 1) * soft.height / 64); if (p ushr 24 > 128) px += p }
    if (soft !== b) soft.recycle()
    return px.toIntArray()
}

/** The size of a logo on a screen [w] wide and [h] high. */
private fun markSize(logo: Bitmap, w: Dp, h: Dp) = (w > h * 1.35f).let { wide ->
    logoSize(logo.width.toFloat() / logo.height, if (wide) minOf(w * 0.44f, 400.dp) else minOf(w * 0.62f, 360.dp), if (wide) minOf(h * 0.28f, 140.dp) else 120.dp)
}
/** The most a name takes of the screen's width. */
private fun nameShare(w: Dp, h: Dp, ground: Boolean) = if (w > h * 1.35f && ground) 0.5f else 0.7f

/** How large the letters are here: of a name and of its line, in px, and what a dp is. */
private data class BigType(val name: Float, val line: Float, val density: Float, val font: Float) {
    private fun wide(s: String, size: Float) = Paint().run { textSize = size; typeface = android.graphics.Typeface.DEFAULT_BOLD; measureText(s) * 1.1f }

    /** Where the words of [s] are on a [w] x [h] px screen, 0 to 1. */
    fun words(s: Wanted, logo: Bitmap?, ground: Boolean, w: Int, h: Int, rtl: Boolean): Rect {
        val wd = (w / density).dp; val hd = (h / density).dp
        val most = w * nameShare(wd, hd, ground)
        val mark = logo?.let { markSize(it, wd, hd) }
        val long = wide(s.spot.title, name)
        val across = maxOf(mark?.let { it.width.value * density } ?: minOf(long, most), if (s.line.isEmpty()) 0f else wide(s.line, line) + 16f * density)
        val up = (mark?.let { it.height.value * density } ?: (name * 1.35f * if (long > most) 2 else 1)) + (if (s.line.isEmpty()) 0f else line * 1.5f + 10f * density) + 24f * density
        return side(30f * density, minOf(w.toFloat(), 30f * density + across), 1f - up / h, 1f - 20f * density / h, w, rtl)
    }

    /** Where the clock and the battery are: as wide as they are as a rule, for a shade nobody needs only dims the picture. */
    fun clock(w: Int, h: Int, rtl: Boolean): Rect = side(w - (26f + clockWide() * font) * density, w - 20f * density, 14f * density / h, (18f + 22f * font) * density / h, w, rtl)

    private fun clockWide(): Float = 64f + when (Store.settings.look.batteryShow) {
        io.github.zahakj.tandem.data.BatteryShow.OFF -> 0f
        io.github.zahakj.tandem.data.BatteryShow.ICON -> 28f
        io.github.zahakj.tandem.data.BatteryShow.PERCENT -> 46f
        else -> 68f
    }

    private fun side(l: Float, r: Float, top: Float, foot: Float, w: Int, rtl: Boolean) =
        if (rtl) Rect(1f - r / w, top.coerceIn(0f, 1f), 1f - l / w, foot.coerceIn(0f, 1f)) else Rect(l / w, top.coerceIn(0f, 1f), r / w, foot.coerceIn(0f, 1f))
}

private suspend fun ready(ctx: android.content.Context, want: Wanted, w: Int, h: Int, slot: ScreenSlot, rtl: Boolean, type: BigType): BigScene = withContext(Dispatchers.IO) {
    val s = want.spot
    val g = s.game
    val low = slot == ScreenSlot.Bottom
    var fill: File? = null; var thing: File? = null; var logo: File? = null
    var align: Alignment = Alignment.Center
    if (g != null) {
        val lib = Libraries.of(g)
        val cands = lib?.screenBackdrops(g, low).orEmpty()
        val c = ArtPick.choose(cands, w, h, low)
        // A picture the player chose for this screen is shown as they chose it.
        if (c != null && (lib?.pinned(g, low) == c.file || BigPicture.fills(c.kind, c.width, c.height, w, h))) { fill = c.file; align = c.align }
        else thing = lib?.box(g) ?: cands.firstOrNull { it.kind == Backdrop.Kind.Box }?.file ?: c?.file
        logo = lib?.logo(g)
    } else {
        // Its own art is asked the same as a game's: too small for the screen, it stands on the ground.
        if (s.subject != null) thing = s.subject else if (!s.wall) s.hero?.let { f ->
            val (sw, sh) = ArtPick.shownSize(f) ?: (0 to 0)
            if (BigPicture.fills(Backdrop.Kind.Key, sw, sh, w, h)) fill = f else thing = f
        }
        logo = s.logo
    }
    val frame = fill?.let { ArtFrames.of(it, slot.art) }
    if (frame != null) align = FrameAlign(frame)
    val scale = frame?.let(::FrameScale) ?: ContentScale.Crop
    val whole = fill?.let(ArtPick::shownSize)
    val part = whole?.let { (sw, sh) -> BigPicture.part(sw, sh, w, h, scale, align) }
    val some = if (fill != null && part != null) cut(fill!!, part, whole, w) else null
    val full = some ?: fill?.let { alone(ctx, it, w, h, fill = true) }
    val seenAt = if (some != null) Alignment.Center else align
    val seenBy = if (some != null) ContentScale.Crop else scale
    val thinged = if (full != null) null else (thing ?: fill)?.let { alone(ctx, it, w / 2, h * 2 / 3, fill = false) }
    // How light it is where the words and the clock stand, and the small one to keep, made while the logo is read.
    val lighted = async {
        val soft = full?.let(::readable)
        val l = light(soft, seenAt, seenBy, s.color, w, h, rtl)
        val k = minOf(1f, 480f / (soft?.width ?: 1))
        val small = soft?.let { Bitmap.createScaledBitmap(it, (it.width * k).roundToInt().coerceAtLeast(1), (it.height * k).roundToInt().coerceAtLeast(1), true) }
        if (soft !== full && small !== soft) soft?.recycle()
        l to small
    }
    val mark = logo?.let { alone(ctx, it, w / 2, h / 4, fill = false) }
    val (lit, small) = lighted.await()
    fun ink(logo: Bitmap?) = BigInk.of(lit.light, type.words(want, logo, full == null, w, h, rtl), type.clock(w, h, rtl), logo?.let(::solid), dark = full != null, busy = lit::busy, bright = full != null && !Themes.live.dark)
    val first = ink(mark)
    // A logo as dark as its picture can't be seen: the name says it.
    BigScene(want, full, seenAt, seenBy, thinged, mark.takeIf { first.logo }, if (first.logo) first else ink(null), small)
}

/** [spot] null: nothing with a picture is highlighted, and the wallpaper has the screen. */
@Composable
internal fun BigPictureView(spot: Spot?, onStatusPill: (Dp) -> Unit) {
    val ctx = LocalContext.current
    val slot = LocalScreenSlot.current
    val density = LocalDensity.current
    val rtl = isRtl
    SideEffect { onStatusPill(0.dp) }
    val want = spot?.let { s ->
        val line = bigLine(s)
        val files = listOfNotNull(s.hero, s.logo, s.subject).map { it.path to Images.stampOf(it.path) }
        val g = s.game
        Wanted(s, line, listOf(s.key, s.title, line, s.color, s.art, files, g?.meta, g?.meta?.hero?.let(Images::stampOf), Themes.live.dark, Lang.revision.intValue))
    }
    val wanted by rememberUpdatedState(want)
    val stage = remember { BigStage.back(slot, want) }
    DisposableEffect(stage) { onDispose { stage.leave(slot) } }
    // Out of sight behind a game, the pictures are given back at once.
    val owner = LocalLifecycleOwner.current
    var seen by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(owner) {
        val watch = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP) { seen = false; stage.rest() } else if (e == Lifecycle.Event.ON_START) seen = true
        }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch) }
    }
    val type = MaterialTheme.typography
    val letters by rememberUpdatedState(with(density) { BigType(type.displaySmall.fontSize.toPx(), type.titleSmall.fontSize.toPx(), this.density, fontScale) })
    val calm = Themes.still || Store.settings.reduceMotion
    val off = Motion.style == AnimationStyle.Off
    val ms by rememberUpdatedState(if (off) 0f else if (Motion.style == AnimationStyle.Minimal) BigPicture.TURN_MS / 2 else BigPicture.TURN_MS)
    val still by rememberUpdatedState(calm)
    BoxWithConstraints(Modifier.fillMaxSize().testTag("big-picture")) {
        val w = constraints.maxWidth; val h = constraints.maxHeight
        val wide = maxWidth; val high = maxHeight
        LaunchedEffect(stage, w, h, slot, rtl) {
            snapshotFlow { wanted to seen }.collectLatest { (now, there) ->
                if (!there) { stage.rest(); return@collectLatest }
                BigPicture.waits(now?.spot?.key).let { if (it > 0) kotlinx.coroutines.delay(it) }
                // A change under way ends first, quickly: a third picture is never held. Turned round, it goes back.
                if (stage.next != null) {
                    if (stage.shown != null && stage.shown?.want == now) { stage.go(0f) { minOf(ms, BigPicture.HURRY_MS * 2) }; stage.turnBack(); return@collectLatest }
                    if (stage.next?.want != now) stage.go(1f) { minOf(ms, BigPicture.HURRY_MS) } else stage.go(1f) { ms }
                    stage.land()
                }
                stage.clear()
                val old = stage.shown
                if (now == null) { stage.shown = null; return@collectLatest }
                if (old != null && !old.bare && old.want == now) return@collectLatest
                val scene = ready(ctx, now, w, h, slot, rtl, letters)
                // Back from a game: the same thing is there already, only its picture is small.
                if (old != null && old.bare && old.want.spot.key == now.spot.key) { stage.sharpen(scene); return@collectLatest }
                stage.way = if (still || old == null || old.bare || old.want.spot.key == now.spot.key) Offset.Zero else wayTo(old.want.spot.key, now.spot.key)
                stage.turn = 0f
                stage.next = scene
                stage.go(1f) { ms }
                stage.land()
            }
        }
        val clockHere = !PageAlong.kept(topBarShowsStatus()) && !PageAlong.kept(gridShowsStatus())
        WallpaperCover.Cover(slot, stage.shown != null)
        if (spot != null) DisposableEffect(Unit) { BigPicture.shows++; onDispose { BigPicture.shows-- } }
        // While the buttons of a menu stand at the foot (KeysFoot) the words stand over them, and the shade goes with them.
        val keys = KeyHints.row != null && !io.github.zahakj.tandem.Screensaver.active
        val raised = androidx.compose.animation.core.animateFloatAsState(if (keys) 1f else 0f, if (off) androidx.compose.animation.core.snap() else if (keys) Motion.timed(140, easing = Motion.Prompt) else Motion.timed(180, Motion.turnOutMs * 2 / 3), label = "big-words-up")
        val foot = with(density) { WORDS_FOOT.toPx() }
        // The same over the buttons a folder open on the home has here.
        val says = spot != null && (HintsBelow.content != null || IconGrid.moving != null)
        var saysHigh by remember { mutableFloatStateOf(0f) }
        val over = androidx.compose.animation.core.animateFloatAsState(if (says) saysHigh else 0f, if (off) androidx.compose.animation.core.snap() else Motion.timed(140, easing = Motion.Prompt), label = "big-words-over")
        val lift = remember(foot) { { maxOf(raised.value * (KeyHints.raised - foot), over.value - foot * 0.5f, 0f) } }
        Spacer(Modifier.fillMaxSize().swapSweep(slot).drawWithCache {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            onDrawBehind {
                val a = stage.shown; val b = stage.next
                val t = stage.turn
                val e = androidx.compose.animation.core.FastOutSlowInEasing.transform(t)
                drawIntoCanvas { c ->
                    val to = c.nativeCanvas
                    if (a != null) paint(to, paint, a, size, rtl, stage.way * -e, null, 1f)
                    if (b != null) {
                        val through = if (a == null || stage.way == Offset.Zero || t >= 1f) null else edge(size, stage.way, e)
                        paint(to, paint, b, size, rtl, stage.way * (1f - e), through, if (through == null) e else 1f)
                    }
                }
                // Nothing under either but this: from side to side, as deep as the words need.
                val up = lift()
                // Past its own end it goes on as deep as it ended.
                stage.shade { it.foot }?.let { b -> translate(0f, -up) { drawRect(b, size = Size(size.width, size.height + up)) } }
                if (clockHere) stage.shade { it.top }?.let { drawRect(it) }
            }
        })
        val px = density.density
        Box(Modifier.fillMaxSize().swapArrive(slot, 160f, 0f, 24f * px)) {
            for (scene in listOfNotNull(stage.shown, stage.next)) key(scene) {
                BigFront(scene, wide, high, { stage.words(scene) }, lift, Modifier.goesAlong(stage, scene, Size(w.toFloat(), h.toFloat())))
            }
        }
        // The clock only where neither the grid nor the top bar has it: small, with nothing behind it.
        if (clockHere) QuietStatus({ stage.clock() }, Modifier.align(Alignment.TopEnd).padding(horizontal = 22.dp, vertical = 16.dp))
        // Its buttons are the grid's own. Only what a folder open there, or a tile in hand, hands down is said here.
        if (spot != null && says) SpotHints(spot, Modifier.align(Alignment.BottomEnd).onSizeChanged { saysHigh = it.height.toFloat() }.padding(16.dp).awayUnderMenus().testTag("big-hints"))
    }
}

/**
 * What stands on [scene]'s ground goes the picture's way, a little further, and is cut off where the edge is: of two of
 * them one ends where the other begins. [screen] in px.
 */
@Composable
private fun Modifier.goesAlong(stage: BigStage, scene: BigScene, screen: Size): Modifier {
    var at by remember { mutableStateOf(Offset.Zero) }
    fun eased() = androidx.compose.animation.core.FastOutSlowInEasing.transform(stage.turn)
    fun by(size: Size): Offset {
        val e = eased()
        val by = if (stage.next == null) Offset.Zero else if (stage.next === scene) stage.way * (1f - e) else stage.way * -e
        return Offset(by.x * size.width * 0.3f, by.y * size.height * 0.3f)
    }
    return onPlaced { at = it.positionInParent() }.graphicsLayer {
        val by = by(size)
        translationX = by.x; translationY = by.y
        fadeWhole(stage.thing(scene))
    }.drawWithContent {
        if (!stage.parts) { drawContent(); return@drawWithContent }
        val way = stage.way
        val here = at + by(size)
        fun on(u: Float) = Offset(if (way.x == 0f) 0f else (if (way.x > 0f) u else 1f - u) * screen.width - here.x, if (way.y == 0f) 0f else (if (way.y > 0f) u else 1f - u) * screen.height - here.y)
        val line = BigPicture.line(eased())
        val mask = Brush.linearGradient(listOf(Color.Transparent, Color.Black), on(line), on(if (stage.next === scene) line + BigPicture.PARTS else line - BigPicture.PARTS))
        // Its shadow reaches past it.
        val room = Rect(Offset.Zero, size).inflate(56.dp.toPx())
        drawIntoCanvas { c ->
            c.saveLayer(room, androidx.compose.ui.graphics.Paint())
            drawContent()
            drawRect(mask, room.topLeft, room.size, blendMode = BlendMode.DstIn)
            c.restore()
        }
    }
}

@Composable
private fun QuietStatus(light: () -> Float, modifier: Modifier) {
    // Its letters turn dark or light with the picture.
    val lit by remember { androidx.compose.runtime.derivedStateOf(light) }
    val ink = lerp(BigInk.Dark, Color.White, lit)
    val now by rememberMinute()
    val show = Store.settings.look.batteryShow
    val charge = rememberCharge(show != io.github.zahakj.tandem.data.BatteryShow.OFF)
    val style = MaterialTheme.typography.titleSmall.onArt().let { s -> s.copy(shadow = s.shadow?.let { it.copy(color = it.color.copy(alpha = it.color.alpha * lit)) }) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        charge?.let { BatteryReadout(it, show, style, icon = 18.dp, ink = ink, low = lerp(lerp(Palette.Peach, BigInk.Dark, 0.55f), Palette.Peach, lit)) }
        Clock.format(now)?.let { Text(it, style = style, color = ink, maxLines = 1) }
    }
}

/** The way from one icon to another as they stand on the grid now; none when one of them is not on the screen any more. */
private fun wayTo(from: String, to: String): Offset {
    val a = SwapFx.tiles[from]?.takeIf { it.isAttached }?.boxInRoot()?.center ?: return Offset.Zero
    val b = SwapFx.tiles[to]?.takeIf { it.isAttached }?.boxInRoot()?.center ?: return Offset.Zero
    return BigPicture.way(b.x - a.x, b.y - a.y)
}

/** What a picture shows through at [e] of its way in: nothing ahead of the edge, all of it behind. It starts on the side the highlight went to. */
private fun edge(size: Size, way: Offset, e: Float): Shader {
    // Along the way, from 0 on the side it goes over to 1 on the side it comes from.
    val from = 1f - e * (1f + BigPicture.EDGE)
    fun at(u: Float): Offset {
        val x = if (way.x > 0f) u else 1f - u
        val y = if (way.y > 0f) u else 1f - u
        return Offset(if (way.x != 0f) x * size.width else 0f, if (way.y != 0f) y * size.height else 0f)
    }
    val p = at(from); val q = at(from + BigPicture.EDGE)
    return LinearGradient(p.x, p.y, q.x, q.y, intArrayOf(0x00000000, 0x80000000.toInt(), 0xFF000000.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
}

/** The ground under what has no picture for the screen: its own colour, lit where the thing stands. */
private fun ground(color: Color, size: Size, rtl: Boolean): Shader {
    val at = groundLight(size, rtl)
    return RadialGradient(at.x, at.y, size.maxDimension * 0.78f, groundColors(color), GroundStops, Shader.TileMode.CLAMP)
}

private val Deep = Color(0xFF0B0B12)

/** Where a thing stands: to the side on a wide screen, over the words on one about as tall as wide. */
private fun thingAt(aspect: Float) = if (aspect > 1.35f) BiasAlignment(0.56f, -0.1f) else BiasAlignment(0f, -0.42f)

/** [scene]'s picture or its ground, [off] (-1 to 1 on an axis) out of its place, through [through]. */
private fun paint(to: android.graphics.Canvas, paint: Paint, scene: BigScene, size: Size, rtl: Boolean, off: Offset, through: Shader?, alpha: Float) {
    fun lay(shader: Shader) {
        paint.shader = if (through == null) shader else ComposeShader(shader, through, PorterDuff.Mode.DST_IN)
        paint.alpha = (alpha * 255f).toInt()
    }
    val full = scene.full
    val shader = scene.shader
    val k = if (full == null) null else scene.scale.computeScaleFactor(Size(full.width.toFloat(), full.height.toFloat()), size).scaleX
    val whole = full != null && k != null && full.width * k >= size.width - 1f && full.height * k >= size.height - 1f
    if (!whole) { lay(ground(scene.want.spot.color, size, rtl)); to.drawRect(0f, 0f, size.width, size.height, paint) }
    if (full == null || shader == null || k == null) return
    val dw = full.width * k; val dh = full.height * k
    val at = scene.align.align(IntSize(dw.toInt(), dh.toInt()), IntSize(size.width.toInt(), size.height.toInt()), LayoutDirection.Ltr)
    // Grown just enough that no side of it comes into view on the way.
    val grown = 1f + 2f * BigPicture.TRAVEL * maxOf(abs(off.x), abs(off.y))
    val m = Matrix().apply {
        setScale(k, k); postTranslate(at.x.toFloat(), at.y.toFloat())
        postScale(grown, grown, size.width / 2f, size.height / 2f)
        postTranslate(off.x * BigPicture.TRAVEL * size.width, off.y * BigPicture.TRAVEL * size.height)
    }
    shader.setLocalMatrix(m)
    lay(shader)
    if (whole) to.drawRect(0f, 0f, size.width, size.height, paint)
    else { val r = android.graphics.RectF(0f, 0f, full.width.toFloat(), full.height.toFloat()); m.mapRect(r); to.drawRect(r, paint) }
}

/** How far over the screen's lower edge the words stand. */
private val WORDS_FOOT = 24.dp

/** The name or the logo on its line, always on the same foot, and the thing on the ground. */
@Composable
private fun BigFront(scene: BigScene, w: Dp, h: Dp, shown: () -> Float, lift: () -> Float, thing: Modifier) {
    val s = scene.want.spot
    val wide = w > h * 1.35f
    val dark = !scene.ink.words
    Box(Modifier.fillMaxSize()) {
        if (scene.full == null && !s.empty) Box(Modifier.align(thingAt(w / h)).then(thing)) { Thing(scene, if (wide) w * 0.42f else w * 0.7f, h * if (wide) 0.64f else 0.5f) }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 30.dp, end = 30.dp, bottom = WORDS_FOOT).graphicsLayer { fadeWhole(shown()); translationY = -lift() }.testTag("big-words")) {
            val logo = scene.logo
            if (logo != null) {
                Image(remember(logo) { logo.asImageBitmap() }, s.title, Modifier.size(markSize(logo, w, h)), contentScale = ContentScale.Fit)
            } else Text(
                s.title, Modifier.widthIn(max = w * nameShare(w, h, scene.full == null)),
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black).forNames().let { if (dark) it else it.onArt() }, color = if (dark) BigInk.Dark else Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (scene.want.line.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(8.dp).background(lerp(s.color, if (dark) Deep else Color.White, 0.2f), RoundedCornerShape(2.5.dp)))
                    Text(scene.want.line, style = MaterialTheme.typography.titleSmall.let { if (dark) it else it.onArt() }, color = if (dark) BigInk.Dark else Color.White.copy(alpha = 0.92f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** A cover, a console or an icon, sharp at a size it has. */
@Composable
private fun Thing(scene: BigScene, w: Dp, h: Dp) {
    val s = scene.want.spot
    val cover = scene.thing
    if (cover != null) {
        val density = LocalDensity.current
        val cut = s.subject != null
        val k = with(density) { BigPicture.stands(cover.width, cover.height, w.toPx(), h.toPx()) }
        val size = with(density) { androidx.compose.ui.unit.DpSize((cover.width * k).toDp(), (cover.height * k).toDp()) }
        Image(
            remember(cover) { cover.asImageBitmap() }, null,
            Modifier.size(size).then(if (cut) Modifier else Modifier.restsOn(10.dp).graphicsLayer { shape = RoundedCornerShape(10.dp); clip = true }),
            contentScale = ContentScale.Fit, filterQuality = if (BigPicture.dots(cover.width, cover.height) && k >= 2f) FilterQuality.None else FilterQuality.High,
        )
        return
    }
    val side = minOf(w, h) * 0.86f
    val art = s.art ?: s.app?.let { pkg -> Dock.builtIn(pkg)?.let { TileArt.Tandem(it.icon, it.color) } ?: TileArt.App(pkg) } 
    when {
        // A game with no picture at all: its system's, as its name is there in large letters already.
        s.game != null -> s.game.platform.let { p -> Box(Modifier.restsOn(side * 0.2f)) { BigIcon(systemTileArt(p.id, p.shortName, SystemColors.of(p.id)), s.color, side, shadow = false) } }
        s.coverCard || s.wall || art == null -> Box(Modifier.restsOn(side * 0.16f)) { CoverCard(s, side, shadow = false) }
        TileFaces.isFree(s.style, art) -> BigIcon(art, s.color, side, s.style)
        else -> Box(Modifier.restsOn(side * 0.2f)) { BigIcon(art, s.color, side, s.style, shadow = false) }
    }
}

/** A soft shadow under what stands on the ground, drawn once. It fades with the thing, which one of Android's own does not. */
private fun Modifier.restsOn(corner: Dp): Modifier = drawWithCache {
    val soft = 18.dp.toPx(); val down = 8.dp.toPx(); val round = corner.toPx()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x6B000000; maskFilter = android.graphics.BlurMaskFilter(soft, android.graphics.BlurMaskFilter.Blur.NORMAL) }
    onDrawBehind { drawIntoCanvas { it.nativeCanvas.drawRoundRect(0f, down, size.width, size.height + down, round, round, paint) } }
}
