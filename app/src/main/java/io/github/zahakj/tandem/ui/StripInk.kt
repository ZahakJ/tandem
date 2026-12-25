package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import io.github.zahakj.tandem.data.Store
import kotlin.math.pow

/**
 * The ink of the words in the icon grid's strip (the highlighted item's name at its start, the battery and the clock
 * at its end) over a wallpaper that is a picture or a video: light or dark, whichever reads better on what is really
 * behind them, whatever the theme's own is. Decided once for each wallpaper, from its measured brightness along the
 * top edge ([ArtLight]) under the wallpaper's veil.
 *
 * Both ends take the same ink unless the picture differs so much between them that each reads with its own and
 * neither reads with one. Only where no ink reaches [AIM] (a busy or mid-tone picture) is there help: one soft shade
 * along the whole top edge, fading downwards, as deep as the better ink needs and no deeper ([shade]).
 *
 * [start], [end]: light ink there; null: no picture to measure, the theme's own ink as everywhere else.
 */
@Immutable
internal class StripInk(val start: Boolean?, val end: Boolean?, val shade: Float = 0f, /** The shade lightens (under dark ink). */ val shadeLight: Boolean = false) {
    companion object {
        /** The contrast the words keep against what is behind them. */
        const val MIN = 4.5f

        /** What is aimed for, so that soft edges and a picture's finer grain than its measure still leave [MIN]. */
        const val AIM = 5f

        val Own = StripInk(null, null)

        // The inks' luminance, and the brightest and the darkest ground (encoded) each still reads on at MIN.
        private const val LIGHT = 0.93f
        private const val DARK = 0.012f
        private val LIGHT_OK = ((LIGHT + 0.05f) / AIM - 0.05f).pow(1f / 2.2f)
        private val DARK_OK = (AIM * (DARK + 0.05f) - 0.05f).pow(1f / 2.2f)

        /** The share of the screen's height the strip's words lie in, and of its width each end takes. */
        const val BAND = 0.085f
        const val SIDE = 0.36f

        private fun linear(encoded: Float) = encoded.coerceIn(0f, 1f).pow(2.2f)

        /** Light ink against a ground whose brightest part is [hi] (encoded luma), dark ink against its darkest [lo]. */
        fun light(hi: Float) = (LIGHT + 0.05f) / (linear(hi) + 0.05f)
        fun dark(lo: Float) = (linear(lo) + 0.05f) / (DARK + 0.05f)

        /**
         * From the ground's darkest and brightest parts ([lo], [hi] as encoded luma, the veil counted in) along the
         * whole strip, at its start and at its end. [shadeLuma]: how dark the shade under light ink is. [ownLight]: the
         * theme's own ink, taken where both read as well.
         */
        fun decide(whole: FloatArray, start: FloatArray, end: FloatArray, shadeLuma: Float, ownLight: Boolean): StripInk {
            fun better(span: FloatArray): Boolean {
                val l = light(span[1]); val d = dark(span[0])
                // Both read easily: the theme's own.
                return if (l >= 7f && d >= 7f) ownLight else l >= d
            }
            fun reads(span: FloatArray) = maxOf(light(span[1]), dark(span[0])) >= AIM
            if (reads(whole)) return better(whole).let { StripInk(it, it) }
            if (reads(start) && reads(end)) return StripInk(better(start), better(end))
            // Neither ink on its own: the shade that brings the ground to where one reads, whichever asks for less.
            val forLight = ((whole[1] - LIGHT_OK) / (whole[1] - shadeLuma).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
            val forDark = ((DARK_OK - whole[0]) / (1f - whole[0]).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
            val light = if (kotlin.math.abs(forLight - forDark) < 0.1f) ownLight else forLight < forDark
            return StripInk(light, light, if (light) forLight else forDark, shadeLight = !light)
        }

        /** [light] under a veil of [veil] (0 to 1) whose colour has the encoded luma [veilLuma]. */
        fun of(light: ArtLight, veil: Float, veilLuma: Float, ownLight: Boolean, rtl: Boolean): StripInk {
            fun span(l: Float, r: Float) = light.span(l, 0f, r, BAND).also { for (i in 0..1) it[i] = (1f - veil) * it[i] + veil * veilLuma }
            val a = span(0f, SIDE); val b = span(1f - SIDE, 1f)
            val shade = light.shade
            val shadeLuma = 0.2126f * shade.red + 0.7152f * shade.green + 0.0722f * shade.blue
            return decide(span(0f, 1f), if (rtl) b else a, if (rtl) a else b, minOf(shadeLuma, LIGHT_OK - 0.1f), ownLight)
        }

        val LightInk = Color(0xFFF6F6F2)
        val DarkInk = Color(0xFF16161C)
    }
}

/** The strip's inks as drawn: they change over the time a wallpaper takes to fade in, never at once. */
@Immutable
internal class StripInks(
    private val startLight: State<Float>, private val endLight: State<Float>, private val shadeBy: State<Float>, val now: StripInk,
    private val light: Color, private val dark: Color, val shadeColor: Color,
    /** The theme these were decided under: its own ink is light, and its ground. */
    private val ownLight: Boolean, private val ground: Color,
) {
    val start: Color get() = lerp(dark, light, startLight.value)
    val end: Color get() = lerp(dark, light, endLight.value)
    val shade: Float get() = shadeBy.value
    /**
     * The words' shadow: the usual soft dark one under light ink, none under dark ink; with no picture the theme's own
     * way (that shadow under a dark theme's words, a halo of the ground round a light theme's).
     */
    fun shadow(atEnd: Boolean): Shadow? = when (if (atEnd) now.end else now.start) {
        null -> if (ownLight) LightShadow else Shadow(ground.copy(alpha = 0.9f), Offset.Zero, 10f)
        true -> LightShadow
        false -> null
    }
    fun style(base: TextStyle, atEnd: Boolean): TextStyle = base.copy(shadow = shadow(atEnd))
}

private val LightShadow = TextStyle.Default.onArt().shadow

/** The inks for the icon grid's strip on this screen (see [StripInk]). */
@Composable
internal fun rememberStripInks(): StripInks {
    val slot = LocalScreenSlot.current
    val look = Store.settings.look
    val theme = Themes.live
    val night = Palette.Night
    val own = theme.dark
    val text = Palette.Text
    val rtl = isRtl
    // The wallpaper chosen, and whether it is the one that is up yet: a new one waits under the one before until it
    // has its picture (WallpaperHold), and until then the strip is read against the old one, in the old theme's ink.
    val key = remember(slot, look.wallTop, look.wallBottom, theme) { wallpaperKey(slot, look.wallTop, look.wallBottom, theme) }
    val turn = WallpaperTurn.of[slot.ordinal]
    val path = key.takeIf { it.startsWith("file:") && turn.failed != it }?.removePrefix("file:")
    val report = path?.let { ArtUnder.floor(slot, it) }
    val up = (turn.shown == null || turn.shown == key) && (path == null || report?.done == true)
    val veil = look.wallDim.coerceIn(0f, 0.9f)
    val measured = report?.light
    val kept = remember { arrayOfNulls<StripLook>(1) }
    val settled = kept[0] != null
    val now = if (!up) kept[0] ?: StripLook(StripInk.Own, text, text, Color.Black, own, night) else remember(measured, veil, night, own, text, rtl) {
        val ink = if (measured == null) StripInk.Own
        else StripInk.of(measured, veil, 0.2126f * night.red + 0.7152f * night.green + 0.0722f * night.blue, own, rtl)
        // Over a picture the two inks are the same on every theme; with none, the theme's own.
        val picture = ink.start != null
        StripLook(
            ink, if (picture || !own) StripInk.LightInk else text, if (picture || own) StripInk.DarkInk else text,
            if (ink.shadeLight) (if (own) Color.White else night.copy(alpha = 1f)) else measured?.shade ?: Color.Black, own, night,
        )
    }
    if (up) kept[0] = now
    // The first one is simply there. Under a fade of the whole screen (a theme going on) the new ink is part of the
    // new picture; otherwise it comes over the time the wallpaper takes to fade in.
    val still = !settled || Motion.style == AnimationStyle.Off || Store.settings.reduceMotion || ThemeFade.busy
    val spec = if (still) snap<Float>() else tween(600)
    val a = animateFloatAsState(if (now.ink.start ?: now.own) 1f else 0f, spec, label = "strip-ink-start")
    val b = animateFloatAsState(if (now.ink.end ?: now.own) 1f else 0f, spec, label = "strip-ink-end")
    val s = animateFloatAsState(now.ink.shade, spec, label = "strip-shade")
    return remember(a, b, s, now) { StripInks(a, b, s, now.ink, now.light, now.dark, now.shade, now.own, now.ground) }
}

/** One decision with the colours it was made in, kept while the wallpaper it was made for is still up. */
private class StripLook(val ink: StripInk, val light: Color, val dark: Color, val shade: Color, val own: Boolean, val ground: Color)

/**
 * The strip's shade, where its words need one: even along the whole top edge and over the words, then fading away
 * below them. It lies on the wallpaper, so with the home drawn smaller it still runs to the screen's edges.
 */
@Composable
internal fun StripShade(inks: StripInks, modifier: Modifier) {
    val color = inks.shadeColor
    Spacer(modifier.drawWithCache {
        val brush = Brush.verticalGradient(0f to color, 0.4f to color, 1f to color.copy(alpha = 0f), startY = 0f, endY = size.height)
        onDrawBehind {
            val a = inks.shade
            if (a >= 0.004f) drawRect(brush, Offset(-size.width, -size.height), Size(size.width * 3f, size.height * 2f), alpha = a)
        }
    })
}
