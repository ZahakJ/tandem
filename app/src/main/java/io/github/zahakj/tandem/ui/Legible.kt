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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.pow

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
    shape: Shape = RoundedCornerShape(20.dp),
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
    else Box(modifier.background(l.surface, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp)) { inner() }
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
                Text(title, style = MaterialTheme.typography.titleMedium, color = l.text, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!detail.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = l.muted, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (actions != null) {
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically, content = actions)
                }
            }
        }
    }
}

/** "L1 R1 Switch tab" beside a tab strip, on its own soft pill so it reads on any wallpaper. */
@Composable
fun TabSwitchHint(label: String) {
    val l = legible()
    Row(Modifier.background(l.surface, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        ButtonHint("L1", "", l.muted)
        Spacer(Modifier.width(6.dp))
        ButtonHint("R1", label, l.muted)
    }
}
