package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Scale
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/*
 * The colours and pictures Stats draws its mountains with. A game keeps its cover's own colour wherever it can; two
 * games on one page are never nearly the same.
 */

object StatsInks {
    /** Nearer than this in OKLab, two colours are taken for the same. */
    const val APART = 0.105f

    /** The same for a light look, where all of them are dark and so stand closer. */
    const val APART_LIGHT = 0.07f

    /** For a game whose cover says nothing. */
    private val own = listOf(Color(0xFF8EECC8), Color(0xFFFFB38A), Color(0xFF7CC4FF), Color(0xFFFF9EC4), Color(0xFFC3A6FF), Color(0xFFFFE08A))
    private val small = listOf(0f, 12f, -12f, 24f, -24f, 36f, -36f, 48f, -48f)
    private val shades = listOf(0f, 0.2f, 0.36f)
    private val turns = listOf(0f, 24f, -24f, 48f, -48f, 72f, -72f, 100f, -100f, 130f, -130f, 160f, 180f)

    /**
     * A colour each for the games of a page, the most played first: each its [covers] colour as [fit] makes it for the
     * look, turned along the wheel as little as it takes to stand [APART] from those before it. In a [light] look one may
     * be a deeper shade first: it still looks like its cover then.
     */
    fun of(covers: List<Color?>, light: Boolean = false, fit: (Color) -> Color = { it }): List<Color> {
        val out = ArrayList<Color>()
        val apart = if (light) APART_LIGHT else APART
        fun tries(base: Color) = sequence {
            if (light) for (t in small) for (deep in shades) yield(lerp(fit(turned(base, t)), Color.Black, deep))
            for (t in turns) yield(fit(turned(base, t)))
        }
        for ((i, cover) in covers.withIndex()) {
            val base = cover ?: own[i % own.size]
            var best = fit(base)
            var far = -1f
            for (c in tries(base)) {
                val d = out.minOfOrNull { distance(it, c) } ?: 1f
                if (d > far) { best = c; far = d }
                if (d >= apart) break
            }
            // Grey and black have no other hue to turn to.
            if (far < apart) for (o in own) { val c = fit(o); val d = out.minOf { distance(it, c) }; if (d > far) { best = c; far = d } }
            out += best
        }
        return out
    }

    internal fun turned(c: Color, by: Float): Color {
        if (by == 0f) return c
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c.toArgb(), hsv)
        hsv[0] = (hsv[0] + by + 360f) % 360f
        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    private fun lin(v: Float) = if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)

    /** How far apart two colours look (OKLab). */
    fun distance(a: Color, b: Color): Float {
        fun lab(c: Color): FloatArray {
            val r = lin(c.red); val g = lin(c.green); val u = lin(c.blue)
            val l = cbrt(0.4122215f * r + 0.5363325f * g + 0.0514460f * u)
            val m = cbrt(0.2119035f * r + 0.6806995f * g + 0.1073970f * u)
            val s = cbrt(0.0883025f * r + 0.2817188f * g + 0.6299787f * u)
            return floatArrayOf(0.2104543f * l + 0.7936178f * m - 0.0040720f * s, 1.9779985f * l - 2.4285922f * m + 0.4505937f * s, 0.0259040f * l + 0.7827718f * m - 0.8086758f * s)
        }
        val x = lab(a); val y = lab(b)
        return sqrt((0..2).fold(0f) { t, i -> t + (x[i] - y[i]) * (x[i] - y[i]) })
    }

    /** A colour that stands out from the look's ground as a shape does (3:1). */
    fun shape(c: Color): Color = Contrast.readable(c, Palette.NightDeep.copy(alpha = 1f), Palette.Text, Contrast.LARGE)

    /** The games that have no colour of their own: grey, and seen on a card too. */
    val rest: Color get() = lerp(Palette.CardHigh.copy(alpha = 1f), Palette.Muted, if (Themes.live.dark) 0.4f else 0.75f)

    /** Where nothing is: the rest of a bar, a day without play. */
    val none: Color get() = if (Themes.live.dark) Palette.CardHigh else lerp(Palette.NightDeep.copy(alpha = 1f), Palette.Text, 0.13f)

    /** The words of a time still to come: quieter, and still easy to read. */
    val later: Color get() = Palette.Muted.copy(alpha = if (Themes.live.dark) 0.6f else 0.88f)

    /** [c] for words on the look's ground (4.5:1). */
    fun words(c: Color, on: Color = Palette.NightDeep): Color = Contrast.readable(c, Contrast.over(on, Palette.NightDeep.copy(alpha = 1f)), Palette.Text)
}

/** The covers' own colours of [keys], null for one that says nothing or is still being read. */
internal fun coversOf(ctx: Context, keys: List<String>): List<Color?> =
    keys.map { k -> StatsData.byKey[k]?.let { CoverColors.of(ctx, it) }?.let { c -> tone(c, Color.Unspecified).takeIf { it != Color.Unspecified } } }

/** The games' colours on a page, for [keys] in their order: covers still being read count as none until they are. */
@Composable
internal fun rememberInks(keys: List<String>): Map<String, Color> {
    val ctx = LocalContext.current
    val covers = coversOf(ctx, keys)
    val look = Themes.live
    return remember(keys, covers, look) { StatsAhead.inks(keys, covers, look) }
}

/**
 * The games' wide pictures as bitmaps, kept for the page in view and those beside it, and let go with the page: each as large
 * as a mountain wants it.
 */
internal object StatsArt {
    /** What a mountain is drawn from. */
    val WHOLE = IntSize(480, 270)
    /** Bytes of all that are kept: the page in view and the ones left last, so going back finds them. */
    const val KEPT = 24 * 1024 * 1024
    /** The most one picture may take: a page of mountains has six, and tall covers among them. */
    const val SHARE = 8 * 1024 * 1024 / 6

    /** A picture as its file was at [time]: another one saved in its place is another picture. */
    private class Kept(val path: String, val time: Long, val picture: Bitmap)
    private val kept = object : LruCache<String, Kept>(KEPT) { override fun sizeOf(key: String, value: Kept) = value.picture.allocationByteCount }

    /** The files that could not be read, by game. */
    private val unread = ConcurrentHashMap<String, String>()
    /** Counts the changes in them. */
    var misses by mutableIntStateOf(0)
        private set

    private fun file(key: String): File? {
        // One no longer in the library may still have its pictures.
        val g = StatsData.byKey[key] ?: return Store.get(key).let { m -> listOfNotNull(m.hero, m.screenshot, m.box).map(::File).firstOrNull { it.isFile } }
        return Libraries.of(g)?.let { it.hero(g) ?: it.screenshot(g) ?: it.box(g) }
    }

    /** Which picture [key] has now and when it was saved; null: none. */
    suspend fun mark(key: String): String? = withContext(Dispatchers.IO) { file(key)?.let { "${it.path}:${it.lastModified()}" } }

    /** The picture there is. */
    fun now(key: String): Bitmap? = kept.get(key)?.takeIf { it.path == file(key)?.path }?.picture

    /** Whether [key] has no picture to wait for: none at all, or one that could not be read. */
    fun bare(key: String): Boolean = file(key).let { it == null || unread[key] == it.path }

    /** [key]'s picture, of [SHARE] bytes at most. */
    suspend fun load(ctx: Context, key: String): Bitmap? {
        val (f, time) = withContext(Dispatchers.IO) { file(key)?.let { it to it.lastModified() } } ?: return null
        fun had() = kept.get(key)?.takeIf { it.path == f.path && it.time == time }?.picture
        had()?.let { return it }
        // In plain memory: a mountain is drawn from it, and so is the saved picture. Kept here only, not by the loader too.
        val r = ImageRequest.Builder(ctx).data(f).size(WHOLE.width, WHOLE.height).scale(Scale.FILL).precision(Precision.EXACT).allowHardware(false).memoryCachePolicy(CachePolicy.READ_ONLY).build()
        val whole = ((coil.Coil.imageLoader(ctx).execute(r) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
        if (whole == null) { if (unread.put(key, f.path) != f.path) misses++; return null }
        if (unread.remove(key) != null) misses++
        // Another may have asked for it meanwhile.
        had()?.let { return it }
        val b = if (whole.allocationByteCount <= SHARE) whole else withContext(Dispatchers.Default) { within(whole, SHARE) }
        kept.put(key, Kept(f.path, time, b))
        return b
    }

    /** [b] no larger than [bytes]: a tall cover or a long strip. */
    private fun within(b: Bitmap, bytes: Int): Bitmap {
        val k = sqrt(bytes / 4f / (b.width.toFloat() * b.height))
        return if (k >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
    }

    fun keep(keys: Set<String>) { for (k in kept.snapshot().keys) if (k !in keys) kept.remove(k) }
    /** No room for one more without letting another go. */
    val full: Boolean get() = kept.size() > KEPT - SHARE
    /** Every picture kept now. */
    fun held(): Set<Bitmap> = kept.snapshot().values.mapTo(HashSet()) { it.picture }
    fun clear() { kept.evictAll(); unread.clear() }
}

/** So many pictures are read at a time. */
private const val TOGETHER = 6
/** What has been read shows at once when all of it has, and where that takes longer, every so many milliseconds. */
private const val WAVE = 600L

/**
 * The pictures of [keys]. What is to be had is there at once; the others come together, and again when one is replaced.
 */
@Composable
internal fun rememberArts(keys: List<String>): Map<String, Bitmap> {
    val ctx = LocalContext.current
    val libs = Libraries.all
    val meta = Store.meta
    var arts by remember(keys) { mutableStateOf(keys.mapNotNull { k -> StatsArt.now(k)?.let { k to it } }.toMap()) }
    LaunchedEffect(keys, libs, meta, io.github.zahakj.tandem.inside.GamePictures.revision) {
        val read = HashMap<String, Bitmap?>()
        var shown = System.nanoTime()
        for (some in keys.chunked(TOGETHER)) {
            coroutineScope {
                some.map { k -> k to async { StatsArt.load(ctx, k) } }.forEach { (k, b) -> read[k] = b.await() }
            }
            if (some.last() != keys.last() && System.nanoTime() - shown < WAVE * 1_000_000) continue
            if (read.any { (k, b) -> arts[k] !== b }) arts = HashMap(arts).apply { for ((k, b) in read) if (b == null) remove(k) else put(k, b) }
            read.clear()
            shown = System.nanoTime()
        }
    }
    return arts
}
