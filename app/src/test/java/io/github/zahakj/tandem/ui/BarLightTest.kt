package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.data.BarColors
import io.github.zahakj.tandem.data.OwnPlaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The top bar's highlighted icon: lit, it can be told from everything round it, in every colour and on every ground. */
class BarLightTest {
    private val tones = OwnPlaces.ALL.associateWith { SystemBar.own(it) } + (BarColors.ALL - BarColors.THEME).associateWith { SystemBar.pick(it)!! }
    private val inks = Themes.all.associate { it.id to it.text } + mapOf("white words" to Color.White, "black words" to Color(0xFF14141A))

    private fun wrong(least: Float, of: (Color, Color) -> Float) = inks.flatMap { (i, ink) -> tones.map { (t, tone) -> "$t, $i" to of(tone, ink) } }.filter { it.second < least }

    /** The glyph on the lit disc: this holds whatever wallpaper is behind, as both are the icon's own. */
    @Test fun theGlyphStandsOut() {
        val bad = wrong(3f) { tone, ink -> BarLight.of(tone, ink).let { minOf(contrast(it.mark, it.fill), contrast(it.mark, it.core)) } }
        assertTrue("$bad", bad.isEmpty())
    }

    /** The disc goes with the words beside it: on any ground they can be read on (4.5 to 1) it stands out 3 to 1. */
    @Test fun theDiscStandsOutWhereWordsRead() {
        val bad = inks.flatMap { (i, ink) ->
            val grounds = (0..255 step 5).map { Color(it, it, it) }.filter { contrast(ink, it) >= 4.5f }
            tones.flatMap { (t, tone) -> grounds.map { "$t, $i on ${it.red}" to contrast(BarLight.of(tone, ink).fill, it) } }
        }.filter { it.second < 3f }
        assertTrue("${bad.take(20)}", bad.isEmpty())
    }

    /** What changes as an icon lights up is no shade of what it was: its glyph's strokes, or the disc round them, by 2.5 to 1, and it is larger and throws light. */
    @Test fun litIsNotAtRest() {
        val bad = wrong(2.5f) { tone, ink -> BarLight.of(tone, ink).let { maxOf(contrast(it.fill, tone), contrast(it.mark, SystemBar.ink(tone))) } }
        assertTrue("$bad", bad.isEmpty())
    }

    /** It grows with the player's zoom, and never past the room there is. */
    @Test fun growsAsAskedAndAsFarAsThereIsRoom() {
        assertEquals(1f, BarLight.growth(1f, 1.2f), 0.001f)
        assertEquals(1.18f, BarLight.growth(1.1f, 1.2f), 0.001f)
        assertEquals(1.2f, BarLight.growth(1.18f, 1.2f), 0.001f)
        assertEquals(1.1f, BarLight.growth(1.1f, 1.1f), 0.001f)
        assertTrue(listOf(1f, 1.04f, 1.08f).map { BarLight.growth(it, 1.2f) }.zipWithNext().all { (a, b) -> b > a + 0.05f })
    }
}
