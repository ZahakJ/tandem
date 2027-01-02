package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import io.github.zahakj.tandem.data.OverGame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The menu's words on every color a game's picture can give it, and how much of the screen each look takes. */
class MenuInkTest {
    @Test fun everyWordReads() {
        for (colors in OverGame.COLORS) for (h in 0 until 360 step 5) for (s in listOf(0.12f, 0.5f, 1f)) {
            val i = MenuInk.of(PlayInk.Tone(h.toFloat(), s), colors)
            val who = "$colors hue $h strength $s"
            for (g in listOf(i.top, i.low)) {
                assertTrue("$who: words", MenuInk.contrast(i.ink, g) >= 7f)
                assertTrue("$who: quiet words ${MenuInk.contrast(i.quiet.compositeOver(g), g)}", MenuInk.contrast(i.quiet.compositeOver(g), g) >= 4.5f)
                assertTrue("$who: the key stands out ${MenuInk.contrast(i.key, g)}", MenuInk.contrast(i.key, g) >= 3f)
            }
            assertTrue("$who: words on the key ${MenuInk.contrast(i.onKey, i.key)}", MenuInk.contrast(i.onKey, i.key) >= 4.5f)
        }
    }

    /** A game keeps its color: the ground is never the gray the menu was. */
    @Test fun aColorfulGameGivesColor() {
        for (h in 0 until 360 step 15) {
            val c = MenuInk.of(PlayInk.Tone(h.toFloat(), 0.8f), OverGame.GAME).top
            fun spread(x: Color) = maxOf(x.red, x.green, x.blue) - minOf(x.red, x.green, x.blue)
            assertTrue("hue $h: ${spread(c)}", spread(c) >= 0.15f)
        }
    }

    /** A dark yellow is olive and a dull orange is mud: no game's color makes a ground of either. */
    @Test fun neverMuddy() {
        for (h in 0 until 360 step 3) for (s in listOf(0.4f, 0.7f, 1f)) {
            val i = MenuInk.of(PlayInk.Tone(h.toFloat(), s), OverGame.GAME)
            for (c in listOf(i.top, i.low)) {
                val most = maxOf(c.red, c.green, c.blue); val span = most - minOf(c.red, c.green, c.blue)
                val hue = (60f * when (most) { c.red -> (c.green - c.blue) / span; c.green -> 2f + (c.blue - c.red) / span; else -> 4f + (c.red - c.green) / span } + 360f) % 360f
                assertTrue("hue $h strength $s: a ground of hue $hue", hue !in 38f..88f)
                if (hue < 38f) assertTrue("hue $h strength $s: only ${span / most} of color", span / most >= 0.5f)
            }
        }
    }

    /** The window is the memory and what is put together over the game each frame: no look has a larger one than the plain. */
    @Test fun noLookTakesMoreScreen() {
        for ((w, h) in listOf(569f to 427f, 640f to 480f, 759f to 427f, 831f to 467f, 960f to 540f)) for (font in listOf(1f, 1.3f)) {
            val d = androidx.compose.ui.unit.Dp(w)
            val plain = inGameMenuWidth(io.github.zahakj.tandem.MenuState.Page.Items, d, font, OverGame.PLAIN).value * h
            for (look in listOf(OverGame.SIDE, OverGame.CARD)) assertTrue(inGameMenuWidth(io.github.zahakj.tandem.MenuState.Page.Items, d, font, look).value * h <= plain)
            // The bar's window: a twentieth more at the very most, with large text; a quarter of it is the empty air Pip stands in.
            assertTrue("$w x $h at $font: ${w * menuBarHeight(font).value} of $plain", w * menuBarHeight(font).value <= plain * 1.05f)
        }
    }
}
