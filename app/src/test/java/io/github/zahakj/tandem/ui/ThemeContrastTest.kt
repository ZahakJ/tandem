package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * WCAG contrast for every built-in theme, worked out from the colour tokens in Theme.kt:
 * - body text ([ThemeSpec.text]) and quieter detail text ([ThemeSpec.muted]) on every surface: AA, 4.5:1;
 * - accent colours used as text (pills, values, headings: bold, short) on cards: 3:1, AA for large or bold text;
 * - [ThemeSpec.onAccent] on the main accent (a selected chip, a bright tile): 4.5:1.
 */
class ThemeContrastTest {
    private fun channel(c: Float): Double = if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun lum(c: Color): Double = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    private fun contrast(a: Color, b: Color): Double {
        val x = lum(a); val y = lum(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    private fun failures(t: ThemeSpec): List<String> {
        val out = ArrayList<String>()
        val surfaces = listOf("background" to t.background, "backgroundDeep" to t.backgroundDeep, "card" to t.card, "cardHigh" to t.cardHigh)
        for ((sn, s) in surfaces) {
            contrast(t.text, s).let { if (it < 4.5) out += "text on $sn %.2f".format(it) }
            contrast(t.muted, s).let { if (it < 4.5) out += "muted on $sn %.2f".format(it) }
        }
        val accents = listOf("mint" to t.mint, "peach" to t.peach, "lavender" to t.lavender, "sky" to t.sky, "butter" to t.butter, "accent" to t.accent)
        for ((an, a) in accents) for ((sn, s) in surfaces.filter { it.first.startsWith("card") }) {
            contrast(a, s).let { if (it < 3.0) out += "$an on $sn %.2f".format(it) }
        }
        contrast(t.onAccent, t.accent).let { if (it < 4.5) out += "onAccent on accent %.2f".format(it) }
        return out
    }

    @Test fun everyBuiltInThemeIsReadable() {
        assertTrue("expected 5 built-in themes, found ${BuiltInThemes.list.size}", BuiltInThemes.list.size == 5)
        val bad = BuiltInThemes.list.mapNotNull { t -> failures(t).takeIf { it.isNotEmpty() }?.let { "${t.id}: ${it.joinToString()}" } }
        assertTrue("Contrast below WCAG AA:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /** A built-in theme passes the guard as it is: nothing in it is nudged. */
    @Test fun noBuiltInThemeNeedsTheGuard() {
        for (t in BuiltInThemes.list) assertTrue(t.id, Themes.guarded(t) == t)
    }

    /** A light theme's accents are deep enough to be body text (4.5:1) on each of its surfaces. */
    @Test fun aLightThemesAccentsReadAsBodyText() {
        val light = BuiltInThemes.list.filter { !it.dark }
        assertTrue("expected Paper and Mist", light.map { it.id } == listOf("paper", "mist"))
        val bad = ArrayList<String>()
        for (t in light) for ((an, a) in listOf("mint" to t.mint, "peach" to t.peach, "lavender" to t.lavender, "sky" to t.sky, "butter" to t.butter, "accent" to t.accent)) {
            for (s in Themes.surfaces(t)) contrast(a, s).let { if (it < 4.5) bad += "${t.id} $an %.2f".format(it) }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** Each theme has six colours of its own (its accent is none of the five named ones), and no two themes share a palette. */
    @Test fun everyThemeHasItsOwnColours() {
        for (t in BuiltInThemes.list.filter { it.id != "pastel-night" }) {
            val six = t.accents + t.accent
            assertTrue("${t.id} repeats a colour", six.toSet().size == 6)
        }
        for (a in BuiltInThemes.list) for (b in BuiltInThemes.list) if (a.id < b.id) {
            assertTrue("${a.id} and ${b.id} share colours", (a.accents + a.accent).intersect((b.accents + b.accent).toSet()).isEmpty())
            assertTrue("${a.id} and ${b.id} share a ground", a.background != b.background && a.card != b.card)
        }
    }

    /** A chip over artwork: plain words at 4.5:1 and every accent at 3:1 on it, whether the art behind is black or white. */
    @Test fun aChipOverArtIsReadableInEveryTheme() {
        val bad = ArrayList<String>()
        for (t in BuiltInThemes.list) {
            val chip = chipFill(t)
            Contrast.worst(chipInk(t), chip).let { if (it < 4.5f) bad += "${t.id} words %.2f".format(it) }
            for (a in t.accents + t.accent) Contrast.worst(a, chip).let { if (it < 3f) bad += "${t.id} ${a.toHex()} %.2f".format(it) }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
        // A dark theme's chip is the one it always had.
        assertTrue(chipFill(BuiltInThemes.PastelNight) == BuiltInThemes.PastelNight.backgroundDeep.copy(alpha = 0.78f))
        assertTrue(chipInk(BuiltInThemes.PastelNight) == Color.White)
    }

    /** Words on a tile of an accent mixed with the ground (a folder, "see all"): white on a dark theme, readable on a light one. */
    @Test fun wordsOnAColouredTileRead() {
        val bad = ArrayList<String>()
        for (t in BuiltInThemes.list) for (a in t.accents + t.accent) for (mix in listOf(0.45f, 0.62f)) {
            val fill = androidx.compose.ui.graphics.lerp(a, t.background, mix)
            val ink = inkOn(fill, Color.White, t)
            if (t.dark && ink != Color.White) bad += "${t.id} ${a.toHex()} not white"
            contrast(ink, fill).let { if (it < if (t.dark) 3.0 else 4.5) bad += "${t.id} ${a.toHex()} %.2f".format(it) }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /**
     * The letter on a button badge reads (4.5:1) on the badge's own colour in every look: a badge is the theme's mint,
     * sky, butter, lavender, peach or quiet grey whatever accent is picked, so the accent's ink can be wrong for it.
     */
    @Test fun aButtonLetterReadsOnItsBadge() {
        val bad = ArrayList<String>()
        for ((n, t) in everyLook()) for (b in t.accents + t.muted + t.accent) {
            contrast(badgeInk(b, t), b).let { if (it < 4.5) bad += "$n ${b.toHex()} %.2f".format(it) }
        }
        assertTrue(bad.take(20).joinToString("\n"), bad.isEmpty())
        // A theme worn as it comes keeps its own ink on its badges.
        for (t in BuiltInThemes.list) for (b in t.accents) assertTrue("${t.id} ${b.toHex()}", badgeInk(b, t) == t.onAccent)
    }

    /**
     * The highlight ring stands out (3:1) from every surface in every look, whatever the item's colour or the accent;
     * a dark theme's ring is the lightened colour it always was.
     */
    @Test fun theHighlightRingStandsOut() {
        val bad = ArrayList<String>()
        val colours = AccentSwatches.map { it.second } + BuiltInThemes.list.flatMap { it.accents + it.accent }
        for ((n, t) in everyLook()) for (lighten in listOf(0f, 0.25f, 0.62f)) {
            for (c in colours + t.accent) {
                val ring = ringFor(c, t, lighten)
                if (t.dark) {
                    val was = if (lighten > 0f) androidx.compose.ui.graphics.lerp(c, Color.White, lighten) else c
                    if (ring != was) bad += "$n ${c.toHex()} changed"
                } else for (s in Themes.surfaces(t)) contrast(ring, s).let { if (it < 3.0) bad += "$n ${c.toHex()} %.2f".format(it) }
            }
            // On a dark theme the lightened ring of any of its own colours, or of the accent in use, stands out too.
            if (t.dark && lighten > 0f) for (c in t.accents + t.accent) for (s in Themes.surfaces(t)) {
                contrast(ringFor(c, t, lighten), s).let { if (it < 3.0) bad += "$n ${c.toHex()} %.2f".format(it) }
            }
        }
        assertTrue(bad.take(20).joinToString("\n"), bad.isEmpty())
    }

    /** Every look Tandem can put together from its own parts: each built-in theme, with its own accent or any swatch, and every starter look worn on top of each. */
    private fun everyLook(): List<Pair<String, ThemeSpec>> {
        val out = ArrayList<Pair<String, ThemeSpec>>()
        val accents = listOf<String?>(null) + AccentSwatches.map { it.second.toHex() }
        for (t in BuiltInThemes.list) for (a in accents) {
            val look = io.github.zahakj.tandem.data.Look(theme = t.id, accent = a)
            out += "${t.id}+${a ?: "own"}" to Themes.resolve(look, reduceMotion = false)
            for (s in StarterLooks.all) out += "${t.id}+${a ?: "own"}>${s.id}" to Themes.resolve(s.change(look), reduceMotion = false)
        }
        return out
    }

    @Test fun everyLookIsReadable() {
        val bad = everyLook().mapNotNull { (n, t) -> failures(t).takeIf { it.isNotEmpty() }?.let { "$n: ${it.joinToString()}" } }
        assertTrue("Contrast below WCAG AA:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /** Get a look shows each look's accent as text on the card of the theme worn now (the owner's purple on Paper). */
    @Test fun aLooksAccentReadsOnTheThemeWornNow() {
        val bad = ArrayList<String>()
        for ((n, now) in everyLook()) for (s in StarterLooks.all) {
            val accent = Themes.resolve(s.change(io.github.zahakj.tandem.data.Look()), reduceMotion = false).accent
            for (surface in listOf(now.card, now.card.copy(alpha = 0.72f))) {
                val c = Contrast.readable(accent, surface, now.text)
                val w = Contrast.worst(c, surface)
                if (w < 4.5f) bad += "${s.id} on $n: %.2f".format(w)
            }
        }
        assertTrue(bad.take(20).joinToString("\n"), bad.isEmpty())
    }

    @Test fun aPackWithPaleTextIsNudged() {
        val pack = BuiltInThemes.Paper.copy(id = "pack:pale", text = Color(0xFFCCCCCC), muted = Color(0xFFDDDDDD), butter = Color(0xFFFFF59D), onAccent = Color.White, accent = Color(0xFFFFE49A))
        val g = Themes.guarded(pack)
        assertTrue(failures(g).joinToString(), failures(g).isEmpty())
        assertTrue(failures(Themes.guarded(BuiltInThemes.PastelNight)).isEmpty())
        assertTrue(Themes.guarded(BuiltInThemes.PastelNight) == BuiltInThemes.PastelNight)
    }
}
