package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.pow
import kotlinx.coroutines.asCoroutineDispatcher
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.findRootCoordinates

/*
 * Text that always reads, whatever is behind it (docs/UI-RULES.md, "Text on wallpaper").
 *
 * Screens draw straight over the wallpaper, and a theme pack's wallpaper can be anything: a bright, busy picture under
 * the theme's pale secondary text made help lines and empty-page notes vanish. Secondary text never sits on the
 * wallpaper itself. It sits on a [LegibleSurface]: the theme's card colour, made just opaque enough that the theme's
 * text and a muted colour (shifted if it must be) reach WCAG's 4.5:1 against that card laid over ANY backdrop, from
 * black to white. Measured, not guessed: [Contrast] works the ratios out from the colours, and ContrastTest checks
 * them on light, dark and busy samples.
 */

/** WCAG 2 contrast maths (pure, tested in ContrastTest). */
object Contrast {
    /** Body text. */
    const val BODY = 4.5f
    /** Large text (18 sp, or 14 sp bold) and graphics. */
    const val LARGE = 3f

    private fun channel(c: Float): Float = if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

    /** Relative luminance, 0 (black) to 1 (white), of an opaque colour. */
    fun luminance(c: Color): Float = 0.2126f * channel(c.red) + 0.7152f * channel(c.green) + 0.0722f * channel(c.blue)

    fun ratio(la: Float, lb: Float): Float = (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)

    fun ratio(a: Color, b: Color): Float = ratio(luminance(a), luminance(b))

    /** [top] (with its alpha) laid over the opaque [bottom], as Android blends them. */
    fun over(top: Color, bottom: Color): Color {
        val a = top.alpha
        return Color(top.red * a + bottom.red * (1 - a), top.green * a + bottom.green * (1 - a), top.blue * a + bottom.blue * (1 - a), 1f)
    }

    /**
     * The lowest contrast opaque [text] can have against [surface] (with its alpha) laid over any backdrop between
     * [dark] and [light]: the ratio falls as the surface's luminance nears the text's, so the worst case is one of the
     * two ends, or 1 when the text's luminance lies between them.
     */
    fun worst(text: Color, surface: Color, dark: Color = Color.Black, light: Color = Color.White): Float {
        val lt = luminance(text)
        val l1 = luminance(over(surface, dark))
        val l2 = luminance(over(surface, light))
        if (lt > minOf(l1, l2) && lt < maxOf(l1, l2)) return 1f
        return minOf(ratio(lt, l1), ratio(lt, l2))
    }

    /** [surface] made just opaque enough (in steps of 0.02, from [floor]) for [text] to reach [min] over any backdrop. */
    fun surfaceFor(text: Color, surface: Color, min: Float = BODY, floor: Float = 0.7f, dark: Color = Color.Black, light: Color = Color.White): Color {
        var a = floor.coerceIn(0f, 1f)
        while (a < 1f && worst(text, surface.copy(alpha = a), dark, light) < min) a = (a + 0.02f).coerceAtMost(1f)
        return surface.copy(alpha = a)
    }

    /**
     * [color] as close to itself as it can stay while reaching [min] on [surface] over any backdrop: shifted towards
     * [toward] (the theme's text) first, then towards black or white, whichever reads better.
     */
    fun readable(color: Color, surface: Color, toward: Color, min: Float = BODY, dark: Color = Color.Black, light: Color = Color.White): Color {
        val c = color.copy(alpha = 1f)
        if (worst(c, surface, dark, light) >= min) return c
        for (i in 1..10) { val t = lerp(c, toward.copy(alpha = 1f), i / 10f); if (worst(t, surface, dark, light) >= min) return t }
        val ink = if (worst(Color.White, surface, dark, light) >= worst(Color.Black, surface, dark, light)) Color.White else Color.Black
        for (i in 1..10) { val t = lerp(toward.copy(alpha = 1f), ink, i / 10f); if (worst(t, surface, dark, light) >= min) return t }
        return ink
    }

    /** White at [alpha] or more, in steps of 0.02, until it reaches [BODY] on the grey [ground]. */
    fun whiteOn(ground: Float, alpha: Float): Color {
        val g = Color(ground, ground, ground)
        var a = alpha
        while (a < 1f && ratio(over(Color.White.copy(alpha = a), g), g) < BODY) a = (a + 0.02f).coerceAtMost(1f)
        return Color.White.copy(alpha = a)
    }
}

/** The colours of one [LegibleSurface]: its fill, and text, secondary text and accents that read on it. */
class Legible(val surface: Color, val text: Color, val muted: Color, private val toward: Color) {
    /** An accent made readable here (a title in the theme's colour, a value). */
    fun accent(c: Color, min: Float = Contrast.BODY): Color = Contrast.readable(c, surface, toward, min)

    companion object {
        /** The colours for the live theme: its card, opaque enough for its own text, over any backdrop. */
        fun of(t: ThemeSpec, base: Color = t.card, floor: Float = 0.9f): Legible {
            val surface = Contrast.surfaceFor(t.text, base.copy(alpha = 1f), Contrast.BODY, floor)
            val text = Contrast.readable(t.text, surface, t.text)
            val muted = Contrast.readable(t.muted, surface, t.text)
            return Legible(surface, text, muted, t.text)
        }
    }
}

/** The surface the text inside is on, so nested helpers ([HelpLine]) don't lay a second one. */
val LocalLegible = staticCompositionLocalOf<Legible?> { null }

/** The live theme's [Legible], remembered per theme. */
@Composable
fun legible(): Legible {
    LocalLegible.current?.let { return it }
    val t = Themes.live
    return remember(t.card, t.text, t.muted) { Legible.of(t) }
}

/**
 * A rounded card of the theme's own colour behind secondary text, help and empty-page notes that would otherwise sit
 * on the wallpaper. Inside, [Legible.text] and [Legible.muted] (from [legible]) always reach 4.5:1.
 */
@Composable
fun LegibleSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(Radius.L),
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.(Legible) -> Unit,
) {
    val nested = LocalLegible.current != null
    val l = legible()
    CompositionLocalProvider(LocalLegible provides l) {
        // Already on one: no second card inside the first.
        Column((if (nested) modifier else modifier.background(l.surface, shape)).padding(padding)) { content(l) }
    }
}

/**
 * One line of help: a small glyph and the line, ellipsized, on its own soft surface unless it is already on one.
 * Help is never more than this; the rest belongs in the guide.
 */
@Composable
fun HelpLine(text: String, modifier: Modifier = Modifier, glyph: Glyph? = Glyph.Info, color: Color? = null) {
    val on = LocalLegible.current
    val l = on ?: legible()
    val ink = color?.let { l.accent(it) } ?: l.muted
    val inner = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (glyph != null) { Box(Modifier.size(14.dp)) { GlyphIcon(glyph, ink) }; Spacer(Modifier.width(8.dp)) }
            Text(text, style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (on != null) Box(modifier) { inner() }
    else Box(modifier.background(l.surface, BarShape).padding(horizontal = 12.dp, vertical = 6.dp)) { inner() }
}

/**
 * An empty page, a sign-in prompt or a note (UI-RULES.md "Panels, empty pages"): a card with an icon (Pip by
 * default), one line, at most one short detail line and the buttons that do the obvious thing. Centred, never wider
 * than [maxWidth], on a [LegibleSurface] so it reads on any wallpaper.
 */
@Composable
fun PromptCard(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    glyph: Glyph? = null,
    color: Color = Palette.Accent,
    mood: Int = 2,
    maxWidth: Dp = 460.dp,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        LegibleSurface(Modifier.widthIn(max = maxWidth), RoundedCornerShape(24.dp), padding = 20.dp) { l ->
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (glyph != null) GlyphChip(glyph, l.accent(color, Contrast.LARGE), 44.dp, round = true) else Pip(64.dp, mood = mood)
                Spacer(Modifier.height(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = l.text, textAlign = TextAlign.Center, maxLines = linesOf(2), overflow = TextOverflow.Ellipsis)
                if (!detail.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = l.muted, textAlign = TextAlign.Center, maxLines = linesOf(3), overflow = TextOverflow.Ellipsis)
                }
                if (actions != null) {
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically, content = actions)
                }
            }
        }
    }
}

/** "L1 R1 Switch tab" beside a tab strip, on its own soft pill so it reads on any wallpaper; or both together in the lower screen's row, and no pill here. */
@Composable
fun TabSwitchHint(label: String) {
    if (!hintsHere() && label.isNotEmpty()) return PairHint("L1", "R1", label)
    val l = legible()
    Row(Modifier.background(l.surface, BarShape).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        ButtonHint("L1", "", l.muted)
        Spacer(Modifier.width(6.dp))
        ButtonHint("R1", label, l.muted)
    }
}

/*
 * Text over art (docs/UI-RULES.md, "Text on art"), the way a console's home screen does it: measured, not guessed.
 *
 * Every picture shown as a backdrop (KenBurns, Prism's) is measured once, off the main thread, from a tiny decode
 * (about 64 px, a JPEG's own downscale, so no full decode): a 32 x 18 grid of its brightness as cropped on screen and
 * the colour of its darker parts. Text over it ([ArtSpot]) asks how bright the art is behind its own place and gets
 * a scrim only as deep as that needs: nothing on dark art (which therefore looks exactly as before), more on a white
 * sky or snow, tinted from the art's own shadows so it reads as part of the picture, and fading in with the art. The
 * words keep their colour; only their soft shadow ([overArt], [artText]) grows with the scrim. No layers, blurs or
 * bitmaps are drawn: one cached gradient per spot, its alpha animated.
 */

/** A picture's brightness where text can sit on it: a [COLS] x [ROWS] grid of luma (0 to 1) as cropped on screen. */
@androidx.compose.runtime.Immutable
class ArtLight(
    private val luma: FloatArray, /** Its darker parts' colour, deepened: the scrim's tint. */ val shade: Color,
    /** The grey each cell is as light as ([greyOf]): a strong green or yellow is lighter than its luma says. */
    private val grey: FloatArray = luma,
) {
    /** This picture as seen through [f]: partly faded into the colour behind it, or under a shade of it. */
    fun faded(f: ArtFade): ArtLight {
        val g = f.ground
        val gl = 0.2126f * g.red + 0.7152f * g.green + 0.0722f * g.blue
        val gg = greyOf(g)
        fun through(v: FloatArray, under: Float) = FloatArray(v.size) { k ->
            val s = f.shows((k % COLS + 0.5f) / COLS, (k / COLS + 0.5f) / ROWS).coerceIn(0f, 1f)
            v[k] * s + under * (1f - s)
        }
        return ArtLight(through(luma, gl), shade, through(grey, gg))
    }

    /** The lightest cell of the share [l], [t], [r], [b], as a grey. */
    fun lightest(l: Float, t: Float, r: Float, b: Float): Float {
        var most = 0f
        cells(l, t, r, b) { most = maxOf(most, grey[it]) }
        return most
    }

    /** [need] for every word of the place, not most of them: its lightest cell counts (its darkest, for dark words). */
    fun needOfAll(l: Float, t: Float, r: Float, b: Float, lightText: Boolean = true, /** The lightest grey they read on. */ reads: Float = GROUND_MOST): Float {
        if (lightText) return lightest(l, t, r, b).let { if (it <= reads) 0f else cover(it, shadeLuma, reads - 0.03f) }
        var least = 1f
        cells(l, t, r, b) { least = minOf(least, grey[it]) }
        return 1f - ramp(least, 0.22f, 0.58f)
    }

    private inline fun cells(l: Float, t: Float, r: Float, b: Float, each: (Int) -> Unit) {
        val c0 = (l.coerceIn(0f, 1f) * COLS).toInt().coerceIn(0, COLS - 1)
        val c1 = (kotlin.math.ceil(r.coerceIn(0f, 1f) * COLS).toInt() - 1).coerceIn(c0, COLS - 1)
        val r0 = (t.coerceIn(0f, 1f) * ROWS).toInt().coerceIn(0, ROWS - 1)
        val r1 = (kotlin.math.ceil(b.coerceIn(0f, 1f) * ROWS).toInt() - 1).coerceIn(r0, ROWS - 1)
        for (y in r0..r1) for (x in c0..c1) each(y * COLS + x)
    }

    /** Every cell that [part] of the picture (0 to 1) touches: its middle and the grey it is as light as. */
    internal inline fun under(part: androidx.compose.ui.geometry.Rect, each: (x: Float, y: Float, grey: Float) -> Unit) {
        val c0 = (part.left * COLS).toInt().coerceIn(0, COLS - 1)
        val c1 = (kotlin.math.ceil(part.right * COLS).toInt() - 1).coerceIn(c0, COLS - 1)
        val r0 = (part.top * ROWS).toInt().coerceIn(0, ROWS - 1)
        val r1 = (kotlin.math.ceil(part.bottom * ROWS).toInt() - 1).coerceIn(r0, ROWS - 1)
        for (y in r0..r1) for (x in c0..c1) each((x + 0.5f) / COLS, (y + 0.5f) / ROWS, greyAt(x, y))
    }

    @PublishedApi internal fun greyAt(x: Int, y: Int): Float = grey[y * COLS + x]

    /**
     * How much text over the share [l], [t], [r], [b] of the picture (0 to 1) needs help: 0 on dark art, 1 on bright
     * art for [lightText] (the other way round for a light theme's dark text). Leans on the brightest tenth, since a
     * single white patch behind a word is what loses it.
     */
    fun need(l: Float, t: Float, r: Float, b: Float, lightText: Boolean = true): Float {
        val c0 = (l.coerceIn(0f, 1f) * COLS).toInt().coerceIn(0, COLS - 1)
        val c1 = (kotlin.math.ceil(r.coerceIn(0f, 1f) * COLS).toInt() - 1).coerceIn(c0, COLS - 1)
        val r0 = (t.coerceIn(0f, 1f) * ROWS).toInt().coerceIn(0, ROWS - 1)
        val r1 = (kotlin.math.ceil(b.coerceIn(0f, 1f) * ROWS).toInt() - 1).coerceIn(r0, ROWS - 1)
        val n = (c1 - c0 + 1) * (r1 - r0 + 1)
        val v = FloatArray(n)
        var i = 0
        var sum = 0f
        for (y in r0..r1) for (x in c0..c1) { val l2 = luma[y * COLS + x]; v[i++] = l2; sum += l2 }
        v.sort()
        val avg = sum / n
        return if (lightText) cover(0.4f * avg + 0.6f * v[((n - 1) * 0.9f).toInt()], shadeLuma)
        else 1f - ramp(0.4f * avg + 0.6f * v[((n - 1) * 0.1f).toInt()], 0.22f, 0.58f)
    }

    private val shadeLuma = 0.2126f * shade.red + 0.7152f * shade.green + 0.0722f * shade.blue

    /** The darkest and the brightest tenth (encoded luma) of the share [l], [t], [r], [b] of the picture. */
    fun span(l: Float, t: Float, r: Float, b: Float): FloatArray {
        val c0 = (l.coerceIn(0f, 1f) * COLS).toInt().coerceIn(0, COLS - 1)
        val c1 = (kotlin.math.ceil(r.coerceIn(0f, 1f) * COLS).toInt() - 1).coerceIn(c0, COLS - 1)
        val r0 = (t.coerceIn(0f, 1f) * ROWS).toInt().coerceIn(0, ROWS - 1)
        val r1 = (kotlin.math.ceil(b.coerceIn(0f, 1f) * ROWS).toInt() - 1).coerceIn(r0, ROWS - 1)
        val v = FloatArray((c1 - c0 + 1) * (r1 - r0 + 1))
        var i = 0
        for (y in r0..r1) for (x in c0..c1) v[i++] = luma[y * COLS + x]
        v.sort()
        return floatArrayOf(v[((v.size - 1) * 0.1f).toInt()], v[((v.size - 1) * 0.9f).toInt()])
    }

    companion object {
        const val COLS = 32
        const val ROWS = 18

        /**
         * The deepest a scrim gets ([need] 1): enough for white words to reach about 5:1 on pure white, with the
         * shade's own colour (sRGB blends: about 0.43 encoded is the brightest ground white words keep 5:1 on).
         */
        const val COVER_MAX = 0.62f
        internal const val WHITE_OK = 0.43f

        /** The lightest ground left under a scrim, as a grey: a strong colour stays a little lighter than [WHITE_OK]. */
        internal const val GROUND_MOST = 0.46f

        /** The same for a large title, which reads from 3:1. */
        internal const val GROUND_LARGE = 0.57f

        /** The grey as light as [c] (its relative luminance), 0 to 1 as it is written. */
        fun greyOf(c: Color): Float {
            val l = Contrast.luminance(c)
            return if (l <= 0.0031308f) 12.92f * l else 1.055f * l.pow(1f / 2.4f) - 0.055f
        }

        /** One colour all over. */
        fun flat(c: Color): ArtLight = of(intArrayOf(c.toArgb()), 1, 1)

        /**
         * The scrim [ground] (encoded luma) needs under white words for WCAG's 4.5:1 with a little to spare, as a share
         * of [COVER_MAX]: the alpha a with (1 - a) * ground + a * shade = [WHITE_OK].
         */
        internal fun cover(ground: Float, shade: Float, ok: Float = WHITE_OK): Float {
            if (ground <= ok) return 0f
            val a = (ground - ok) / (ground - shade).coerceAtLeast(0.05f)
            return (a / COVER_MAX).coerceIn(0f, 1f)
        }

        private fun ramp(v: Float, a: Float, b: Float): Float { val t = ((v - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

        /** From [w] x [h] ARGB pixels of the picture as cropped on screen (already small). Pure, for tests. */
        fun of(px: IntArray, w: Int, h: Int): ArtLight {
            val luma = FloatArray(COLS * ROWS)
            val rs = FloatArray(COLS * ROWS); val gs = FloatArray(COLS * ROWS); val bs = FloatArray(COLS * ROWS)
            for (cy in 0 until ROWS) for (cx in 0 until COLS) {
                val x0 = cx * w / COLS; val x1 = maxOf(x0 + 1, (cx + 1) * w / COLS).coerceAtMost(w)
                val y0 = cy * h / ROWS; val y1 = maxOf(y0 + 1, (cy + 1) * h / ROWS).coerceAtMost(h)
                var r = 0f; var g = 0f; var b = 0f; var n = 0
                for (y in y0 until y1) for (x in x0 until x1) {
                    val p = px[y * w + x]
                    r += (p shr 16 and 0xff); g += (p shr 8 and 0xff); b += (p and 0xff); n++
                }
                val k = cy * COLS + cx
                if (n > 0) { rs[k] = r / n / 255f; gs[k] = g / n / 255f; bs[k] = b / n / 255f }
                luma[k] = 0.2126f * rs[k] + 0.7152f * gs[k] + 0.0722f * bs[k]
            }
            // The darker third of the picture, its colour kept but deepened to a scrim's darkness.
            val order = luma.indices.sortedBy { luma[it] }.take(COLS * ROWS / 3)
            var r = 0f; var g = 0f; var b = 0f
            for (k in order) { r += rs[k]; g += gs[k]; b += bs[k] }
            r /= order.size; g /= order.size; b /= order.size
            val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
            val k = minOf(0.6f, 0.07f / maxOf(l, 0.001f))
            return ArtLight(luma, Color(r * k, g * k, b * k), FloatArray(luma.size) { greyOf(Color(rs[it], gs[it], bs[it])) })
        }
    }
}

/**
 * Measures pictures for [ArtLight], once each: a small LRU by picture (and crop), filled on one background-priority
 * thread, never the main one, and only for art that stays on screen a moment ([SETTLE_MS]), so skimming a row decodes
 * nothing extra. A file is read straight from its own downscale (a JPEG decodes at 1/8 size or less), about 64 px.
 */
object ArtLights {
    private val cache = android.util.LruCache<String, ArtLight>(96)

    fun clear() = cache.evictAll()
    private val thread = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "ArtLight").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    /** How long a picture stays before it is measured. */
    const val SETTLE_MS = 320L

    /** The time the last measurement took, in ms (logged, for the perf check). */
    @Volatile var lastMs = 0f

    private fun keyOf(data: Any): String =
        if (data is java.io.File) data.path + "@" + Images.stampOf(data.path) else data.toString()

    private fun keyOf(model: Any, aspect: Float, align: Alignment, rtl: Boolean): String =
        keyOf((model as? coil.request.ImageRequest)?.data ?: model) + "|" + (aspect * 50).toInt() + "|" + align + "|" + rtl

    /** What [measure] would say at once, for a picture it has measured before; else null. */
    fun known(model: Any, aspect: Float, align: Alignment, rtl: Boolean): ArtLight? = if (aspect <= 0f) null else cache.get(keyOf(model, aspect, align, rtl))

    /** [model] (a file or a Coil request) as shown cropped into a box of [aspect] at [align]. */
    suspend fun measure(ctx: android.content.Context, model: Any, aspect: Float, align: Alignment, rtl: Boolean, settle: Boolean = true): ArtLight? {
        if (aspect <= 0f) return null
        val data = (model as? coil.request.ImageRequest)?.data ?: model
        val key = keyOf(model, aspect, align, rtl)
        cache.get(key)?.let { return it }
        if (settle) kotlinx.coroutines.delay(SETTLE_MS)
        return kotlinx.coroutines.withContext(thread) {
            cache.get(key) ?: run {
                val t0 = android.os.SystemClock.currentThreadTimeMillis()
                val bmp = small(ctx, data) ?: return@run null
                val w = bmp.width; val h = bmp.height
                if (w <= 0 || h <= 0) return@run null
                val cw: Int; val ch: Int
                // A framed picture (ArtFrame.kt) says itself which part shows.
                val part = (align as? FrameAlign)?.let { io.github.zahakj.tandem.data.Framing.window(it.frame, w.toFloat(), h.toFloat(), aspect) }
                if (part != null) { cw = ((part[2] - part[0]) * w).toInt().coerceIn(1, w); ch = ((part[3] - part[1]) * h).toInt().coerceIn(1, h) }
                else if (w.toFloat() / h > aspect) { ch = h; cw = (h * aspect).toInt().coerceIn(1, w) } else { cw = w; ch = (w / aspect).toInt().coerceIn(1, h) }
                val at = if (part != null) androidx.compose.ui.unit.IntOffset((part[0] * w).toInt(), (part[1] * h).toInt()) else align.align(androidx.compose.ui.unit.IntSize(cw, ch), androidx.compose.ui.unit.IntSize(w, h),
                    if (rtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr)
                val px = IntArray(cw * ch)
                bmp.getPixels(px, 0, cw, at.x.coerceIn(0, w - cw), at.y.coerceIn(0, h - ch), cw, ch)
                if (data is java.io.File) bmp.recycle()
                ArtLight.of(px, cw, ch).also {
                    lastMs = (android.os.SystemClock.currentThreadTimeMillis() - t0).toFloat()
                    android.util.Log.d("ArtLight", "measured ${w}x$h in ${lastMs.toInt()} ms cpu")
                    cache.put(key, it)
                }
            }
        }
    }

    /** About 64 px of the picture: a file by its own downscale, anything else through Coil at that size. */
    private suspend fun small(ctx: android.content.Context, data: Any): android.graphics.Bitmap? {
        // A video (a wallpaper): a frame of it, from the still kept for it anyway. A copy, as the caller lets it go.
        if (data is java.io.File && data.extension.lowercase() in ThemePacks.videoExtensions) return runCatching {
            val still = (WallpaperSurfaces.standIn?.invoke(data) ?: Stills.cached(data, true) ?: Stills.cached(data, false) ?: Stills.load(data, true))?.asAndroidBitmap() ?: return null
            val w = 64; val h = (64f * still.height / still.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
            android.graphics.Bitmap.createScaledBitmap(still, w, h, true).let { if (it === still) still.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else it }
        }.getOrNull()
        if (data is java.io.File) return runCatching {
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(data.path, o)
            if (o.outWidth <= 0 || o.outHeight <= 0) return null
            var sample = 1
            while (minOf(o.outWidth, o.outHeight) / (sample * 2) >= 64) sample *= 2
            android.graphics.BitmapFactory.decodeFile(data.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = io.github.zahakj.tandem.data.Shrink.held(o.outWidth, o.outHeight, sample) })
        }.getOrNull()
        val req = coil.request.ImageRequest.Builder(ctx).data(data).size(64, 64)
            .precision(coil.size.Precision.INEXACT).scale(coil.size.Scale.FILL).allowHardware(false)
            .memoryCachePolicy(coil.request.CachePolicy.DISABLED).build()
        return ((coil.Coil.imageLoader(ctx).execute(req) as? coil.request.SuccessResult)?.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
    }
}

/**
 * How much of a picture is seen at a point of it (x and y, 0 to 1), and the colour seen for the rest: a fade into what is
 * behind it, or a shade over it. Around a backdrop ([LocalArtFade]) it makes what is measured what is on screen.
 */
class ArtFade(val ground: Color, val shows: (Float, Float) -> Float) {
    companion object {
        /** The value at [t] between [stops] (place to value), as a gradient has it. */
        fun along(t: Float, vararg stops: Pair<Float, Float>): Float {
            if (t <= stops.first().first) return stops.first().second
            for (i in 1 until stops.size) if (t <= stops[i].first) {
                val (a, x) = stops[i - 1]; val (b, y) = stops[i]
                return x + (y - x) * ((t - a) / (b - a).coerceAtLeast(1e-4f))
            }
            return stops.last().second
        }
    }
}

/** What the backdrops inside are seen through; give it a remembered one. */
val LocalArtFade = staticCompositionLocalOf<ArtFade?> { null }

/** One card with art and words of its own ([ArtCard]). */
class ArtOwn internal constructor()

/** The card the art and the words here belong to; null: the words ask whatever art is under them. */
val LocalArtOwn = staticCompositionLocalOf<ArtOwn?> { null }

/**
 * A card whose words ask only its own picture. Two cards in one place, one making way for the other, otherwise ask the
 * newer picture both: a dim game's words came in with the shade a bright one needed. Its shade is there with its picture.
 */
@Composable
fun ArtCard(content: @Composable () -> Unit) = CompositionLocalProvider(LocalArtOwn provides remember { ArtOwn() }, content = content)

/** One backdrop on screen: where it lies (root px, uncropped) and, once measured, its [ArtLight]. */
@androidx.compose.runtime.Stable
class ArtReport internal constructor(val slot: ScreenSlot, /** A wallpaper: under any art, whichever came last. */ val floor: Boolean = false, /** The card it is on. */ val own: ArtOwn? = null) {
    var bounds by androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
    var light by androidx.compose.runtime.mutableStateOf<ArtLight?>(null)
    /** The file it shows, and whether that has been measured (with or without a result). */
    var path: String? = null
    var done by androidx.compose.runtime.mutableStateOf(false)
}

/** The backdrops on screen now, newest last. */
object ArtUnder {
    private val reports = androidx.compose.runtime.mutableStateListOf<ArtReport>()

    internal fun add(r: ArtReport) { reports.add(r) }
    internal fun remove(r: ArtReport) { reports.remove(r) }

    /** The newest measured backdrop on [slot] covering at least half of [rect] (root px); on a card ([own]) only its own. */
    fun under(slot: ScreenSlot, rect: androidx.compose.ui.geometry.Rect, own: ArtOwn? = null): ArtReport? {
        if (rect.width <= 0f || rect.height <= 0f) return null
        for (pass in 0..1) for (i in reports.indices.reversed()) {
            val r = reports[i]
            if (r.slot != slot || r.light == null || r.floor != (pass == 1) || own != null && r.own !== own) continue
            val o = r.bounds.intersect(rect)
            if (o.width > 0f && o.height > 0f && o.width * o.height >= 0.5f * rect.width * rect.height) return r
        }
        return null
    }

    /** The wallpaper on [slot] that shows the file at [path], measured or not yet. */
    fun floor(slot: ScreenSlot, path: String): ArtReport? = reports.lastOrNull { it.slot == slot && it.floor && it.path == path }

    /** [ArtLight.need] of whatever art is under [rect] on [slot]; 0 with none. */
    fun need(slot: ScreenSlot, rect: androidx.compose.ui.geometry.Rect, lightText: Boolean, own: ArtOwn? = null): Float {
        val r = under(slot, rect, own) ?: return 0f
        val b = r.bounds
        if (b.width <= 0f || b.height <= 0f) return 0f
        return r.light!!.need((rect.left - b.left) / b.width, (rect.top - b.top) / b.height, (rect.right - b.left) / b.width, (rect.bottom - b.top) / b.height, lightText)
    }

    /** [ArtLight.needOfAll] of whatever art is under [rect] on [slot]; 0 with none. */
    fun needOfAll(slot: ScreenSlot, rect: androidx.compose.ui.geometry.Rect, lightText: Boolean, reads: Float, own: ArtOwn? = null): Float = on(slot, rect, own) { l, t, r, b -> needOfAll(l, t, r, b, lightText, reads) } ?: 0f

    /** [ArtLight.lightest] of whatever art is under [rect] on [slot]; null with none. */
    fun lightest(slot: ScreenSlot, rect: androidx.compose.ui.geometry.Rect, own: ArtOwn? = null): Float? = on(slot, rect, own) { l, t, r, b -> lightest(l, t, r, b) }

    private inline fun on(slot: ScreenSlot, rect: androidx.compose.ui.geometry.Rect, own: ArtOwn?, ask: ArtLight.(Float, Float, Float, Float) -> Float): Float? {
        val r = under(slot, rect, own) ?: return null
        val b = r.bounds
        if (b.width <= 0f || b.height <= 0f) return null
        return r.light!!.ask((rect.left - b.left) / b.width, (rect.top - b.top) / b.height, (rect.right - b.left) / b.width, (rect.bottom - b.top) / b.height)
    }

    private val whole = HashMap<ScreenSlot, androidx.compose.runtime.State<Float>>()

    /** The need over the whole of the newest backdrop on [slot], stepped: for text with no [ArtSpot] of its own. */
    fun wholeNeed(slot: ScreenSlot): androidx.compose.runtime.State<Float> = whole.getOrPut(slot) {
        androidx.compose.runtime.derivedStateOf {
            val dark = Themes.live.dark
            val r = reports.lastOrNull { it.slot == slot && it.light != null && !it.floor } ?: reports.lastOrNull { it.slot == slot && it.light != null }
            step(r?.light?.need(0f, 0f, 1f, 1f, dark) ?: 0f)
        }
    }

    /** Text shadows change in quarter steps, so a new picture recomposes text only when it matters. */
    internal fun step(v: Float): Float = kotlin.math.round(v * 4f) / 4f
}

/**
 * Reports the picture this modifier's node shows ([model], cropped at [alignment]) to [ArtUnder], measured once.
 * Put it on a backdrop's image before any graphicsLayer that moves it.
 */
@Composable
fun rememberArtReport(model: Any?, alignment: Alignment = Alignment.Center, floor: Boolean = false): Modifier {
    if (model == null) return Modifier
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val slot = LocalScreenSlot.current
    val rtl = isRtl
    val own = LocalArtOwn.current
    val report = remember(slot, own) { ArtReport(slot, floor, own) }
    // The words of a game's card ask their own picture, and have its answer before it is drawn when it was measured before.
    val card = LocalWordShade.current
    remember(report, card) { card?.art = report }
    report.path = (model as? java.io.File)?.path
    androidx.compose.runtime.DisposableEffect(report) { ArtUnder.add(report); onDispose { ArtUnder.remove(report) } }
    val aspect = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val a = aspect.floatValue
    // Measured again when another picture is saved at the same path.
    val stamp = report.path?.let(Images::stampOf) ?: 0
    val fade = LocalArtFade.current
    androidx.compose.runtime.LaunchedEffect(model, stamp, a, alignment, rtl, fade) {
        if (a <= 0f) return@LaunchedEffect
        // A wallpaper is measured at once and counted with the pictures a fade of the whole look waits for (ArtLoads):
        // what is read against it (the icon grid's strip) is decided before the wallpaper shows.
        // A card's own picture is measured at once too, so its shade comes with it and not after.
        if (floor) ArtLoads.begin()
        try { report.light = runCatching { ArtLights.measure(ctx, model, a, alignment, rtl, settle = !floor && own == null)?.let { l -> if (fade != null) l.faded(fade) else l } }.getOrNull() }
        finally { if (floor) ArtLoads.end() }
        report.done = true
    }
    return remember(report, if (card != null) listOf(card, model, alignment, rtl) else null) {
        Modifier.onGloballyPositioned { c ->
            if (card != null && report.light == null && c.size.height > 0) {
                ArtLights.known(model, c.size.width.toFloat() / c.size.height, alignment, rtl)?.let { card.known = true; report.light = it }
            }
            val p = c.positionInRoot()
            val b = androidx.compose.ui.geometry.Rect(p.x, p.y, p.x + c.size.width, p.y + c.size.height)
            if (b != report.bounds) report.bounds = b
            val ar = c.size.width.toFloat() / c.size.height.coerceAtLeast(1)
            if (kotlin.math.abs(ar - aspect.floatValue) > 0.01f) aspect.floatValue = ar
        }
    }
}

/** Reports a backdrop drawn by Tandem itself, at its lightest about [color], so that words on it ask it as they ask a picture. */
@Composable
fun Modifier.artGround(color: Color): Modifier = artGround(remember(color) { ArtLight.flat(color) })

/** The same for one whose [light] is known all over. */
@Composable
fun Modifier.artGround(light: ArtLight): Modifier {
    val slot = LocalScreenSlot.current
    val own = LocalArtOwn.current
    val report = remember(slot, own) { ArtReport(slot, own = own) }
    remember(report, light) { report.light = light; light }
    androidx.compose.runtime.DisposableEffect(report) { ArtUnder.add(report); onDispose { ArtUnder.remove(report) } }
    return this.then(remember(report) {
        Modifier.onGloballyPositioned { c ->
            val p = c.positionInRoot()
            val b = androidx.compose.ui.geometry.Rect(p.x, p.y, p.x + c.size.width, p.y + c.size.height)
            if (b != report.bounds) report.bounds = b
        }
    })
}

/** How the scrim behind an [ArtSpot] is shaped. */
enum class ArtScrim {
    /** None: only the words' shadow follows the art. */
    None,
    /** A soft ellipse behind a block of words (a logo and its facts). */
    Soft,
    /** A band from the top edge down past the words (tabs, headers under the top bar), across the whole width. */
    Top,
}

/**
 * The place of some text over art and how much help it needs there: [need] (animated, for the scrim), [shade] (the
 * art's own dark colour) and [textNeed] (stepped, for the words' shadow). [region] is the share of the place the
 * words take (mirrored in right to left).
 */
@androidx.compose.runtime.Stable
class ArtSpot internal constructor(val region: androidx.compose.ui.geometry.Rect, /** Light words on it (a dark theme's, or [rememberArtSpot]'s white). */ val lightText: Boolean = true, /** Every word reads, also on the one light patch of a busy picture. */ val every: Boolean = false, /** The lightest grey under light words they read on. */ val reads: Float = ArtLight.GROUND_MOST) {
    /** The words' share of their node in its own px: the same while the node moves, so moving builds no scrim anew. */
    internal val share = androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
    internal lateinit var groundState: androidx.compose.runtime.State<Float?>
    /** The lightest grey under light words once the scrim is there; null where nothing is measured. */
    val ground: Float? get() = groundState.value
    internal val rect = androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
    internal val box = androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
    internal var rootWidth = 0f
    internal val anim = androidx.compose.animation.core.Animatable(0f)
    internal lateinit var target: androidx.compose.runtime.State<Float>
    internal lateinit var shadeState: androidx.compose.runtime.State<Color?>
    internal lateinit var stepped: androidx.compose.runtime.State<Float>

    val need: Float get() = anim.value
    val shade: Color? get() = shadeState.value
    val textNeed: Float get() = stepped.value
}

/** How far the soft pane of [ArtScrim.Soft] reaches past its words: 14 of pad and its blur. */
internal val PaneReach = 56.dp

/** An [ArtSpot] for text placed by [artScrim] (or [ArtSpot.place]). */
@Composable
fun rememberArtSpot(region: androidx.compose.ui.geometry.Rect = WholeRegion, white: Boolean = false, every: Boolean = false, reads: Float = ArtLight.GROUND_MOST): ArtSpot {
    val slot = LocalScreenSlot.current
    val lightText = white || Themes.live.dark
    val spot = remember(region, lightText, every, reads) { ArtSpot(region, lightText, every, reads) }
    val own = LocalArtOwn.current
    remember(spot, slot, lightText, own) {
        spot.target = androidx.compose.runtime.derivedStateOf { if (every) ArtUnder.needOfAll(slot, spot.rect.value, lightText, reads, own) else ArtUnder.need(slot, spot.rect.value, lightText, own) }
        spot.groundState = androidx.compose.runtime.derivedStateOf { if (!lightText) null else ArtUnder.lightest(slot, spot.rect.value, own)?.let { minOf(it, reads) } }
        spot.shadeState = androidx.compose.runtime.derivedStateOf { ArtUnder.under(slot, spot.rect.value, own)?.light?.shade }
        spot.stepped = androidx.compose.runtime.derivedStateOf { ArtUnder.step(spot.target.value) }
        Unit
    }
    val still = Motion.style == AnimationStyle.Off || io.github.zahakj.tandem.data.Store.settings.reduceMotion
    androidx.compose.runtime.LaunchedEffect(spot, slot, lightText, still, own) {
        var first = own != null
        androidx.compose.runtime.snapshotFlow { spot.target.value to (spot.shade != null) }.collectLatest { (t, measured) ->
            val now = still || first
            if (measured) first = false
            if (now) spot.anim.snapTo(t) else spot.anim.animateTo(t, Motion.timed(450))
        }
    }
    return spot
}

/** The whole place. */
val WholeRegion = androidx.compose.ui.geometry.Rect(0f, 0f, 1f, 1f)

/** Measures where this spot's text lies; [artScrim] does it too. */
@Composable
fun Modifier.placeArtSpot(spot: ArtSpot): Modifier {
    val rtl = isRtl
    return this.then(remember(spot, rtl) {
        Modifier.onGloballyPositioned { c ->
            val p = c.positionInRoot()
            val w = c.size.width.toFloat(); val h = c.size.height.toFloat()
            spot.rootWidth = c.findRootCoordinates().size.width.toFloat()
            val g = spot.region
            val (l, r) = if (rtl) (1f - g.right) to (1f - g.left) else g.left to g.right
            val b = androidx.compose.ui.geometry.Rect(p.x, p.y, p.x + w, p.y + h)
            if (b != spot.box.value) spot.box.value = b
            val rr = androidx.compose.ui.geometry.Rect(p.x + l * w, p.y + g.top * h, p.x + r * w, p.y + g.bottom * h)
            if (rr != spot.rect.value) spot.rect.value = rr
            val own = androidx.compose.ui.geometry.Rect(l * w, g.top * h, r * w, g.bottom * h)
            if (own != spot.share.value) spot.share.value = own
        }
    })
}

/**
 * Places [spot] and draws its scrim behind this node: [shape] of the art's own dark colour (the theme's ground under
 * a light theme's dark words), at an alpha that is the spot's [ArtSpot.need], so zero on dark art. One cached brush,
 * rebuilt only when the art or the place changes; drawing outside the node's bounds, never clipped by it.
 */
@Composable
fun Modifier.artScrim(spot: ArtSpot, shape: ArtScrim): Modifier {
    val placed = placeArtSpot(spot)
    // Already over a scrim of its own (the details' words around a story): no second one under part of it.
    if (shape == ArtScrim.None || LocalArtScrimmed.current) return placed
    val dark = spot.lightText
    val ground = Palette.Night
    // Remembered: a recomposition around it (the Start panel opening) neither rebuilds the brush nor redraws.
    val step = StudioStep.of[LocalScreenSlot.current.ordinal]
    return placed.then(remember(spot, shape, dark, ground, step) { Modifier.drawWithCache {
        val ink = (if (dark) spot.shade ?: Color.Black else ground.copy(alpha = 1f))
        val clear = ink.copy(alpha = 0f)
        // The places are the screen's. A home drawn smaller (beside the Studio) has them that much smaller than this
        // node's own px, so they are brought back: the scrim still starts at the screen's edges.
        val v = step.scale().let { if (it < 0.9995f) it else 1f }
        // The words' share of this node, in its own px.
        val share = spot.share.value
        val l = share.left / v; val t = share.top / v
        val rw = share.width / v; val rh = share.height / v
        when (shape) {
            ArtScrim.Soft -> {
                // A rounded pane of the art's shade just past the words, its edge blurred away (an analytic round-rect
                // blur on the GPU, recorded once; no layer, no RenderEffect): flat and as deep as the words need right
                // under them, nothing a little way off. The old ellipse thinned out under a wide block's ends.
                // Where every word counts it reaches further, so that the first and the last line have all of it too, and it
                // goes out more slowly.
                val feather = (if (spot.every) 40.dp else 26.dp).toPx()
                val padX = (if (spot.every) 40.dp else 14.dp).toPx(); val padY = (if (spot.every) 30.dp else 8.dp).toPx()
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(255, (ink.red * 255).toInt(), (ink.green * 255).toInt(), (ink.blue * 255).toInt())
                    maskFilter = android.graphics.BlurMaskFilter(feather, android.graphics.BlurMaskFilter.Blur.NORMAL)
                }
                val r = android.graphics.RectF(l - padX, t - padY, l + rw + padX, t + rh + padY)
                val corner = minOf(28.dp.toPx(), r.height() / 2f)
                onDrawWithContent {
                    val a = spot.need * ArtLight.COVER_MAX
                    if (a > 0.004f && rw > 0f) {
                        paint.alpha = (a * 255f).toInt().coerceIn(0, 255)
                        drawContext.canvas.nativeCanvas.drawRoundRect(r, corner, corner, paint)
                    }
                    drawContent()
                }
            }
            else -> {
                // From the screen's top edge (above this node) to a word-height past the words.
                val box = spot.box.value
                val top = -box.top / v
                val end = t + rh + rh * 1.4f
                val brush = Brush.verticalGradient(0f to ink.copy(alpha = ArtLight.COVER_MAX), ((t + rh - top) / (end - top)).coerceIn(0.05f, 0.95f) to ink.copy(alpha = 0.46f), 1f to clear, startY = top, endY = end)
                val x0 = -box.left / v
                val wide = maxOf(spot.rootWidth / v, size.width + box.left / v)
                onDrawWithContent {
                    val a = spot.need
                    if (a > 0.004f) drawRect(brush, androidx.compose.ui.geometry.Offset(x0, top), androidx.compose.ui.geometry.Size(wide, end - top), alpha = a)
                    drawContent()
                }
            }
        }
    } })
}

/** Hands [spot]'s stepped need to the [overArt] and [artText] words inside. */
@Composable
fun ProvideArtNeed(spot: ArtSpot, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalArtNeed provides spot.textNeed, LocalArtScrimmed provides true, LocalArtGround provides remember(spot) { { spot.ground } }, content = content)

/**
 * Words on art as one block: measured where they lie, one soft ground behind all of them (none on dark art), and
 * [artText], [artWhite] and [artInk] inside know how light it is. Beside a logo or chips it goes under them ([underTheRest]). [on] false: only the column.
 * [pane] false: no ground of its own, since [sideShade] deepens the card's.
 */
@Composable
fun ArtWords(
    modifier: Modifier = Modifier, spot: ArtSpot = rememberArtSpot(white = true, every = true), on: Boolean = true, pane: Boolean = true,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top, horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) = Column(if (on) modifier.artScrim(spot, if (pane) ArtScrim.Soft else ArtScrim.None) else modifier, verticalArrangement, horizontalAlignment) {
    if (on) ProvideArtNeed(spot) { content() } else content()
}

/**
 * On a card's whole background, over its art: its side where [spots] begin gets deeper, in the art's own dark colour, as far
 * as their words go and then out to nothing. From edge to edge, so it is the card's own fade and never a block behind words.
 */
@Composable
fun Modifier.sideShade(vararg spots: ArtSpot): Modifier {
    val rtl = isRtl
    val place = remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    return onGloballyPositioned { c ->
        val p = c.positionInRoot()
        val b = androidx.compose.ui.geometry.Rect(p.x, p.y, p.x + c.size.width, p.y + c.size.height)
        if (b != place.value) place.value = b
    }.then(remember(rtl, *spots) {
        // How far the words go, as a share of the card: the same while it moves.
        val far = androidx.compose.runtime.derivedStateOf {
            val b = place.value
            if (b.width <= 0f) 0f else spots.maxOf { s -> s.rect.value.let { if (it.width <= 0f) 0f else if (rtl) b.right - it.left else it.right - b.left } / b.width }.let { kotlin.math.ceil(it * 50f) / 50f }.coerceIn(0f, 1f)
        }
        Modifier.drawWithCache {
            val ink = spots.firstNotNullOfOrNull { it.shade } ?: Color.Black
            val end = far.value
            val out = end + 0.36f
            fun at(t: Float, a: Float) = t to ink.copy(alpha = ArtLight.COVER_MAX * a)
            val x = if (rtl) size.width else 0f
            val brush = Brush.horizontalGradient(
                at(0f, 1f), at(end / out, 1f), at((end + 0.09f) / out, 0.84f), at((end + 0.18f) / out, 0.5f), at((end + 0.27f) / out, 0.16f), at(1f, 0f),
                startX = x, endX = if (rtl) size.width * (1f - out) else size.width * out,
            )
            onDrawWithContent {
                drawContent()
                val a = spots.maxOf { it.need }
                if (a > 0.004f && end > 0f) drawRect(brush, alpha = a)
            }
        }
    })
}

/** Drawn before its siblings in a column, so that the shade round [ArtWords] never lies over a logo or chips. */
fun Modifier.underTheRest(): Modifier = zIndex(-1f)

/** [ArtSpot.ground] of the words here; null: not measured. */
val LocalArtGround = androidx.compose.runtime.compositionLocalOf<(() -> Float?)?> { null }

/** White at [alpha], or as much more as it takes to read on the art measured here. */
@Composable
fun artWhite(alpha: Float): Color {
    val g = LocalArtGround.current ?: return Color.White.copy(alpha = alpha)
    // Only another colour recomposes the words, not every step of what they lie on.
    val c by remember(g, alpha) { androidx.compose.runtime.derivedStateOf { g()?.let { Contrast.whiteOn(it, alpha) } ?: Color.White.copy(alpha = alpha) } }
    return c
}

/** [c] on the art measured here: itself where it reads, else only as much paler as it takes. */
@Composable
fun artInk(c: Color): Color {
    val g = LocalArtGround.current ?: return c
    val seen by remember(g, c) { androidx.compose.runtime.derivedStateOf { g()?.let { Contrast.readable(c, Color(it, it, it), Color.White) } ?: c } }
    return seen
}

/**
 * A game's logo with Tandem's own lines under it. On a dark look [spot]'s scrim lies around all of it, drawn by the
 * caller. In a light look it is a pale pane, and it lies behind the lines alone when the game has a logo ([own]): a white
 * logo has a dark shade of its own, and one over the other looked like stains. A name in letters is a line like the rest.
 */
@Composable
fun LogoAndLines(spot: ArtSpot, own: Boolean, modifier: Modifier = Modifier, gap: androidx.compose.ui.unit.Dp = 0.dp, align: Alignment.Horizontal = Alignment.Start, logo: @Composable () -> Unit, lines: @Composable () -> Unit) {
    val light = !Themes.live.dark
    val spaced = androidx.compose.foundation.layout.Arrangement.spacedBy(gap)
    val all: @Composable () -> Unit = {
        logo()
        if (light && own) Column(Modifier.artScrim(spot, ArtScrim.Soft), spaced, align) { ProvideArtNeed(spot, lines) }
        else lines()
    }
    Column(if (light && !own) modifier.artScrim(spot, ArtScrim.Soft) else modifier, spaced, align) {
        if (light && !own) ProvideArtNeed(spot, all) else all()
    }
}

/** Whether [game] has a logo picture, or stands there with its name in letters. */
@Composable
fun hasLogo(game: io.github.zahakj.tandem.Game): Boolean =
    remember(game.key, game.meta, io.github.zahakj.tandem.inside.GamePictures.revision) { io.github.zahakj.tandem.Libraries.of(game)?.logo(game) != null }

/** Inside a [ProvideArtNeed]: the words here are over that spot's scrim already. */
val LocalArtScrimmed = staticCompositionLocalOf { false }

/** How much the words here need help from their shadow (0 to 1, stepped); null: ask the whole backdrop. */
val LocalArtNeed = androidx.compose.runtime.compositionLocalOf<Float?> { null }

/** The words' need here: their [ArtSpot]'s, else the whole backdrop's. */
@Composable
fun artNeed(): Float = LocalArtNeed.current ?: ArtUnder.wholeNeed(LocalScreenSlot.current).value

/** The widest blur an art shadow grows to on bright art. */
private val GlowMax = 8.dp

/**
 * Text over the art: a soft dark shadow under light words on dark themes, a soft halo of the background around dark
 * words on light ones, growing into a wide soft glow where the art behind is bright ([artNeed]); on dark art it is the
 * plain shadow it always was.
 */
@Composable
fun TextStyle.overArt(): TextStyle {
    val need = artNeed()
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { GlowMax.toPx() }
    return if (Themes.live.dark) onArt(need, px) else halo(need, px)
}

/** White words over art whatever the theme (a dark shadow always), growing with the art's brightness like [overArt]. */
@Composable
fun TextStyle.artText(): TextStyle {
    val need = artNeed()
    return onArt(need, with(androidx.compose.ui.platform.LocalDensity.current) { GlowMax.toPx() })
}

/** A light theme's halo: the ground around dark words, widening with [need]. */
fun TextStyle.halo(need: Float, maxBlurPx: Float): TextStyle =
    copy(shadow = Shadow(Palette.Night.copy(alpha = 0.9f + 0.1f * need), Offset.Zero, 10f + (maxBlurPx - 10f).coerceAtLeast(0f) * need))

/**
 * A shadow for the theme's own words over art: [artShadow]'s dark one under a dark theme's light words; under a light
 * theme's dark words a halo of the ground instead, and none at all where the art needs no help (a dark shadow behind
 * dark letters is only a smudge).
 */
fun wordShadow(need: Float, base: Shadow?, maxBlurPx: Float): Shadow? = when {
    Themes.live.dark -> artShadow(need, base, maxBlurPx)
    need <= 0f -> null
    else -> Shadow(Palette.Night.copy(alpha = 0.9f + 0.1f * need), Offset.Zero, 10f + (maxBlurPx - 10f).coerceAtLeast(0f) * need)
}

/**
 * [base] (null: none) as a shadow that grows with [need] into a wide soft glow of [ink]: [base] itself at 0, so text
 * over dark art is drawn exactly as it was.
 */
fun artShadow(need: Float, base: Shadow?, maxBlurPx: Float, ink: Color = Color.Black): Shadow? {
    if (need <= 0f) return base
    val b = base ?: Shadow(ink.copy(alpha = 0f), Offset.Zero, 0f)
    return Shadow(
        ink.copy(alpha = b.color.alpha + (0.96f - b.color.alpha).coerceAtLeast(0f) * need),
        Offset(b.offset.x, b.offset.y + (1f - b.offset.y) * need),
        b.blurRadius + (maxBlurPx - b.blurRadius).coerceAtLeast(0f) * need,
    )
}
