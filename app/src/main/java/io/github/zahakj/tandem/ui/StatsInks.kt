package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Scale
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

/** The games' wide pictures as bitmaps, small, kept for the page in view and those beside it, and let go with the page. */
internal object StatsArt {
    private const val WIDE = 480

    /** A picture as its file was at [time]: another one saved in its place is another picture. */
    private class Kept(val path: String, val time: Long, val picture: Bitmap, val row: Bitmap)
    private val kept = LruCache<String, Kept>(40)

    /** Counts the pictures that took another's place. */
    var changes by mutableIntStateOf(0)
        private set

    private fun file(key: String) = StatsData.byKey[key]?.let { g -> Libraries.of(g)?.let { it.hero(g) ?: it.screenshot(g) ?: it.box(g) } }

    fun now(key: String): Bitmap? = kept.get(key)?.let { k -> k.picture.takeIf { k.path == file(key)?.path } }

    /** The small one for a row of the list: in the graphics chip's memory already, so the frame that first shows it need not send it there. */
    fun row(key: String): Bitmap? = kept.get(key)?.let { k -> k.row.takeIf { k.path == file(key)?.path } }

    suspend fun load(ctx: Context, key: String): Bitmap? {
        val (f, time) = withContext(Dispatchers.IO) { file(key)?.let { it to it.lastModified() } } ?: return null
        val had = kept.get(key)
        if (had != null && had.path == f.path && had.time == time) return had.picture
        // In plain memory: a mountain is drawn from it, and so is the saved picture. Kept here only, not by the loader too.
        val r = ImageRequest.Builder(ctx).data(f).size(WIDE, WIDE * 9 / 16).scale(Scale.FILL).precision(Precision.EXACT).allowHardware(false).memoryCachePolicy(CachePolicy.READ_ONLY).build()
        val b = ((coil.Coil.imageLoader(ctx).execute(r) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return null
        val row = withContext(Dispatchers.Default) { Bitmap.createScaledBitmap(b, (b.width / 2).coerceAtLeast(1), (b.height / 2).coerceAtLeast(1), true).onGpu() }
        kept.put(key, Kept(f.path, time, b, row))
        if (had != null) changes++
        return b
    }

    fun keep(keys: Set<String>) { for (k in kept.snapshot().keys) if (k !in keys) kept.remove(k) }
    /** Every picture kept now. */
    fun held(): Set<Bitmap> = kept.snapshot().values.mapTo(HashSet()) { it.picture }
    fun clear() = kept.evictAll()
}

/** The pictures of [keys], all that are to be had at once, and again when one is replaced. */
@Composable
internal fun rememberArts(keys: List<String>): Map<String, Bitmap> {
    val ctx = LocalContext.current
    val libs = Libraries.all
    val meta = Store.meta
    var read by remember { mutableIntStateOf(0) }
    val arts = remember(keys, read) { keys.mapNotNull { k -> StatsArt.now(k)?.let { k to it } }.toMap() }
    LaunchedEffect(keys, libs, meta) {
        for (k in keys) StatsArt.load(ctx, k)
        if (keys.any { StatsArt.now(it) !== arts[it] }) read++
    }
    return arts
}
