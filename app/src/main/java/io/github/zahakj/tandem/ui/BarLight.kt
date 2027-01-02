package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.data.Store

/*
 * The highlight of Tandem's round icons, in the bar (SystemBar.kt) and where its icons are picked (BarPicker.kt): the
 * icon lights up. Light spreads from its middle over the whole disc, in the colour of the words beside it, and the glyph
 * takes the icon's own colour; it grows a little and throws that colour around it. No line stands round it.
 *
 * Why it can be seen on any wallpaper: the words beside the bar are dark or light as the picture asks (StripInk, ArtSpot),
 * and the disc goes with them; the glyph on it stands out 3 to 1 whatever lies behind (BarLightTest).
 */
internal object BarLight {
    /** How much of the disc's width its glyph takes. */
    const val GLYPH = 0.58f

    /** Where the light begins, of the disc's half: as wide as the glyph, which is never seen in two colours. */
    const val FROM = 0.72f

    /** An icon lit: the disc [fill], brightest in its middle ([core]), and the glyph [mark] on it. */
    class Lit(val fill: Color, val core: Color, val mark: Color)

    /**
     * [tone] lit among words of [ink]: the disc nearly as light (or as dark) as they are, with a breath of its own hue. A dark
     * one has its light inside: it glows in its own hue from the middle, and the glyph is the brightest of it.
     */
    fun of(tone: Color, ink: Color): Lit {
        val light = ink.luminance() > 0.35f
        val fill = lerp(if (light) lerp(ink, Color.White, 0.7f) else lerp(ink, Color.Black, 0.55f), tone, if (light) 0.06f else 0.08f).copy(alpha = 1f)
        val core = if (light) lerp(fill, Color.White, 0.25f) else lerp(fill, tone, 0.5f)
        return Lit(fill, core, readable(if (light) tone else lerp(tone, Color.White, 0.3f), core, light))
    }

    /** [c] darker (on a [light] disc) or lighter until it stands out from [on], with some to spare. */
    fun readable(c: Color, on: Color, light: Boolean): Color {
        var d = c.copy(alpha = 1f)
        for (i in 0 until 60) if (contrast(d, on) < 3.4f) d = lerp(d, if (light) Color.Black else Color.White, 0.04f) else break
        return d
    }

    /** How much larger the highlighted icon is: by the player's own zoom, and never past [most], what its place has room for. */
    fun growth(zoom: Float, most: Float): Float = (1f + (zoom - 1f) * 1.8f).coerceIn(1f, most.coerceAtLeast(1f))

    /** On in a step, off in less: a held direction must not leave a trail of half-lit icons behind it. */
    fun spec(on: Boolean): FiniteAnimationSpec<Float> = if (Motion.still) androidx.compose.animation.core.snap() else if (on) Motion.lift() else tween(90, easing = Motion.Begun)
}

/** How far the light had come when it was last on its way in: where it goes out from. Only drawing uses it. */
private class Came { var at = 1f; var seen = 1f }

/** Where a bar of round icons stands: the colour of the words beside it, and how much an icon may grow before it touches an edge. */
internal class BarPlace(val ink: Color, val most: Float)
internal val LocalBarPlace = compositionLocalOf<BarPlace?> { null }

/**
 * [BarButton] with its highlight: [lit] is how far it is lit (0..1), read while drawing. Coming ([on]) the light spreads from
 * behind the glyph to the edge; going it fades from as far as it came. The highlight style chosen decides what is around it: its light (Glow), its light
 * breathing (Pulse), its shadow as it rises (Lift), or only a clean edge in its colour (Outline).
 */
@Composable
internal fun LitBarButton(id: String, size: Dp, on: Boolean, lit: State<Float>, modifier: Modifier = Modifier, own: Color? = null, glyph: Glyph = SystemBar.glyph(id), ink: Color = LocalBarPlace.current?.ink ?: Palette.Text) {
    val theme = Themes.live
    val tone = own ?: SystemBar.tone(id)
    val look = BarLight.of(tone, ink)
    val glow = Palette.highlightFor(tone)
    val style = theme.highlight
    // Asked only whether it is lit: read as it is, every frame of its coming would compose it again.
    val bright by remember(lit) { derivedStateOf { lit.value > 0.5f } }
    val beat = rememberAmbient(style == HighlightStyle.Pulse && bright && !Motion.still)
    val edge = BarLight.readable(glow, look.fill, look.fill.luminance() > 0.35f)
    val line = (theme.highlightThickness * 0.55f).coerceIn(1.5f, 4f).dp
    val reach = (6f + theme.highlightThickness).coerceIn(7f, 12f).dp
    Box(
        modifier.drawWithCache {
            val r = this.size.minDimension / 2f
            val far = r + reach.toPx()
            // Strongest at the disc and gone well before the next one, with no end to be seen: a harder one reads as a ring.
            // Round a dark disc it has to do more, on a ground that is light already.
            val strong = if (look.fill.luminance() > 0.35f) 1f else 1.35f
            fun to(part: Float, a: Float) = (r + (far - r) * part) / far to glow.copy(alpha = a * strong)
            val halo = Brush.radialGradient(
                to(0f, 0.62f), to(0.2f, 0.42f), to(0.45f, 0.2f), to(0.72f, 0.06f), to(1f, 0f), radius = far,
            )
            val drop = 3.dp.toPx()
            val low = Offset(this.size.width / 2f, this.size.height / 2f + drop)
            val shade = Brush.radialGradient(0f to Color.Black.copy(alpha = 0.45f), r * 0.9f / far to Color.Black.copy(alpha = 0.4f), (r + (far - r) * 0.5f) / far to Color.Black.copy(alpha = 0.12f), 1f to Color.Transparent, center = low, radius = far)
            onDrawBehind {
                val a = lit.value.coerceIn(0f, 1f)
                if (a < 0.01f) return@onDrawBehind
                when (style) {
                    HighlightStyle.Glow -> drawCircle(halo, far, alpha = a)
                    HighlightStyle.Pulse -> drawCircle(halo, far, alpha = a * if (beat) 0.45f + 0.55f * Ambient.pingPong(850) else 1f)
                    HighlightStyle.Lift -> drawCircle(shade, far, low, alpha = a)
                    HighlightStyle.Outline -> Unit
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        BarButton(id, size, own, glyph)
        val came = remember { Came() }
        val rest = if (own == null && Store.settings.look.barButtons == "muted") Palette.Text else SystemBar.ink(tone)
        Spacer(Modifier.matchParentSize().drawWithCache {
            val path = Path()
            val r = this.size.minDimension / 2f
            val fill = Brush.radialGradient(0f to look.core, 0.45f to lerp(look.core, look.fill, 0.35f), 0.95f to look.fill, radius = r)
            val stroke = Stroke(line.toPx())
            onDrawBehind {
                val a = lit.value.coerceIn(0f, 1f)
                if (a < 0.01f) return@onDrawBehind
                // Half a pixel over the disc's own soft edge, or that stays as a thin line of its colour.
                if (on) { came.at = a; came.seen = (a * 3f).coerceAtMost(1f) }
                val now = (r + 0.5f) * (BarLight.FROM + (1f - BarLight.FROM) * came.at)
                val seen = if (on) came.seen else came.seen * (a / came.at.coerceAtLeast(0.01f)).coerceAtMost(1f)
                path.reset(); path.addOval(Rect(center, now))
                drawPath(path, fill, alpha = seen)
                val side = r * (1f - BarLight.GLYPH)
                // One glyph that changes color quickly as the disc turns under it: two fading through each other were none halfway.
                inset(side, side) { drawGlyph(glyph, lerp(rest, look.mark, ((seen - 0.2f) / 0.25f).coerceIn(0f, 1f))) }
                if (style == HighlightStyle.Outline) drawCircle(edge, r + 0.5f - stroke.width / 2f, alpha = a, style = stroke)
            }
        })
    }
}
