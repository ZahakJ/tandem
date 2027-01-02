package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import io.github.zahakj.tandem.data.BarColors
import io.github.zahakj.tandem.data.OwnPlaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/** The top bar's icons side by side: far enough apart in colour, also for eyes that see fewer colours. Distances in Oklab, in hundredths. */
class BarColorsTest {
    /** Linear sRGB as somebody sees it without red, green or blue cones (Machado, Oliveira and Fernandes 2009, full strength). */
    private val eyes = mapOf(
        "all colours" to floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f),
        "no red" to floatArrayOf(0.152286f, 1.052583f, -0.204868f, 0.114503f, 0.786281f, 0.099216f, -0.003882f, -0.048116f, 1.051998f),
        "no green" to floatArrayOf(0.367322f, 0.860646f, -0.227968f, 0.280085f, 0.672501f, 0.047413f, -0.01182f, 0.04294f, 0.968881f),
        "no blue" to floatArrayOf(1.255528f, -0.076749f, -0.178779f, -0.078411f, 0.930809f, 0.147602f, 0.004733f, 0.691367f, 0.3039f),
    )

    private fun seen(c: Color, m: FloatArray): Color {
        val l = c.convert(ColorSpaces.LinearSrgb)
        fun row(i: Int) = (m[i] * l.red + m[i + 1] * l.green + m[i + 2] * l.blue).coerceIn(0f, 1f)
        return Color(row(0), row(3), row(6), 1f, ColorSpaces.LinearSrgb).convert(ColorSpaces.Oklab)
    }

    private fun apart(a: String, b: String, m: FloatArray) = apart(SystemBar.own(a), SystemBar.own(b), m)

    private fun apart(a: Color, b: Color, m: FloatArray): Float {
        val x = seen(a, m); val y = seen(b, m)
        val l = x.red - y.red; val p = x.green - y.green; val q = x.blue - y.blue
        return 100f * sqrt(l * l + p * p + q * q)
    }

    private fun check(pairs: List<Pair<String, String>>, plain: Float, fewer: Float) {
        val near = pairs.flatMap { (a, b) -> eyes.map { (who, m) -> Triple("$a and $b, $who", apart(a, b, m), if (who == "all colours") plain else fewer) } }.filter { it.second < it.third }
        assertTrue(near.joinToString("\n") { "${it.first}: ${it.second}" }, near.isEmpty())
    }

    @Test fun neighboursAreFarApart() = check(
        (SystemBar.ids.zipWithNext() + OwnPlaces.BAR.zipWithNext() + (SystemBar.ids - "settings" + SystemBar.tools).zipWithNext() + ("handbook" to "settings")).distinct(), 11f, 6f,
    )

    /** The bar as it comes: any two of its four, not only side by side. */
    @Test fun theBarAsItComes() {
        val four = OwnPlaces.BAR - "settings"
        check(four.flatMapIndexed { i, a -> four.drop(i + 1).map { a to it } }, 15f, 7f)
    }

    /** No two of them alike, wherever they are put. */
    @Test fun noneAlike() = check(OwnPlaces.ALL.flatMapIndexed { i, a -> OwnPlaces.ALL.drop(i + 1).map { a to it } }, 7.5f, 0f)

    /** The light glyph stays as readable as it was on the lightest of them, gold. */
    @Test fun theGlyphReads() {
        fun light(c: Color) = c.convert(ColorSpaces.LinearSrgb).let { 0.2126f * it.red + 0.7152f * it.green + 0.0722f * it.blue } + 0.05f
        for (id in OwnPlaces.ALL) { val r = light(SystemBar.ink(SystemBar.own(id))) / light(SystemBar.own(id)); assertTrue("$id: $r", r >= 2.2f) }
    }

    /** A tile is the same hue as the round button. */
    @Test fun tilesKeepTheHue() {
        for (id in OwnPlaces.ALL) {
            fun hue(c: Color) = c.convert(ColorSpaces.Oklab).let { Math.toDegrees(kotlin.math.atan2(it.blue.toDouble(), it.green.toDouble())) }
            assertEquals(id, hue(SystemBar.own(id)), hue(SystemBar.tile(id)), 4.0)
        }
    }

    /** Each colour to choose from carries the light glyph, three to one and more, and no two of them look alike. */
    @Test fun everyChoiceReads() {
        val all = BarColors.ALL - BarColors.THEME
        for (c in all) { val r = SystemBar.glyphContrast(SystemBar.pick(c)!!); assertTrue("$c: $r", r >= 3f) }
        val near = all.flatMapIndexed { i, a -> all.drop(i + 1).map { b -> Triple(a, b, apart(SystemBar.pick(a)!!, SystemBar.pick(b)!!, eyes.getValue("all colours"))) } }.filter { it.third < 6f }
        assertTrue("$near", near.isEmpty())
        assertEquals("a name from a newer Tandem", null, SystemBar.pick("plaid"))
    }

    /** The theme's own colour, for every theme there is, every accent to choose and the ones that fit worst. */
    @Test fun theThemesColourReads() {
        val worst = listOf(Color.White, Color.Black, Color.Yellow, Color.Cyan, Color(0xFF00FF00), Color(0xFF0000FF), Color(0xFF101014))
        for (c in Themes.all.map { it.accent } + AccentSwatches.map { it.second } + worst) {
            val d = SystemBar.pick(BarColors.THEME, c)!!
            val r = SystemBar.glyphContrast(d)
            assertTrue("$c: $r", r in 3f..9.5f)
        }
    }
}
