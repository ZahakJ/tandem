package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    // A dark theme, a light theme, and a pack with a translucent pale card and pale secondary text (the owner's case).
    private val dark = Triple(Color(0xFF262338), Color(0xFFF2EEFF), Color(0xFF9C97B8))
    private val light = Triple(Color(0xFFFFFBF2), Color(0xFF2B2622), Color(0xFFA39A90))
    private val pack = Triple(Color(0x66FFFFFF), Color(0xFFFFFFFF), Color(0xFFE0E0E0))

    /** Backdrops a wallpaper can put behind a card: black, white, and a busy picture's bright and saturated spots. */
    private val busy = listOf(Color.Black, Color.White, Color(0xFFFFE14D), Color(0xFF3AA0FF), Color(0xFFFF3B6B), Color(0xFF7F7F7F), Color(0xFF00C853))

    @Test fun wcagNumbers() {
        assertEquals(21f, Contrast.ratio(Color.Black, Color.White), 0.01f)
        assertEquals(1f, Contrast.ratio(Color.Red, Color.Red), 0.001f)
        // #767676 on white is the classic 4.54:1.
        assertEquals(4.54f, Contrast.ratio(Color(0xFF767676), Color.White), 0.02f)
    }

    @Test fun worstCaseCoversEveryBackdrop() {
        val surface = Color(0xFF262338).copy(alpha = 0.6f)
        val text = Color(0xFFF2EEFF)
        val worst = Contrast.worst(text, surface)
        for (b in busy) assertTrue("$b", Contrast.ratio(text, Contrast.over(surface, b)) >= worst - 0.01f)
    }

    @Test fun textOnALegibleSurfaceReadsOnAnyWallpaper() {
        for ((card, text, muted) in listOf(dark, light, pack)) {
            val theme = BuiltInThemes.PastelNight.copy(card = card, text = text, muted = muted, background = card.copy(alpha = 1f))
            val l = Legible.of(theme)
            for (b in busy) {
                val behind = Contrast.over(l.surface, b)
                assertTrue("text on $card over $b: ${Contrast.ratio(l.text, behind)}", Contrast.ratio(l.text, behind) >= Contrast.BODY)
                assertTrue("muted on $card over $b: ${Contrast.ratio(l.muted, behind)}", Contrast.ratio(l.muted, behind) >= Contrast.BODY)
                for (accent in listOf(theme.butter, theme.peach, theme.mint, Color(0xFFFFF59D))) {
                    assertTrue("large accent over $b", Contrast.ratio(l.accent(accent, Contrast.LARGE), behind) >= Contrast.LARGE)
                    assertTrue("accent over $b", Contrast.ratio(l.accent(accent), behind) >= Contrast.BODY)
                }
            }
        }
    }

    @Test fun readableStaysCloseWhenItCan() {
        val surface = Color(0xFF1B1830)
        val already = Color(0xFFB8F2D0)
        assertEquals(already, Contrast.readable(already, surface, Color.White))
        // Too dark on dark: it moves, and only as far as it must.
        val moved = Contrast.readable(Color(0xFF3A3550), surface, Color.White)
        assertTrue(Contrast.worst(moved, surface) >= Contrast.BODY)
        assertTrue(moved != Color.White)
    }

    @Test fun surfaceIsOnlyAsOpaqueAsItMustBe() {
        val s = Contrast.surfaceFor(Color.White, Color(0xFF000000), floor = 0.3f)
        assertTrue(s.alpha < 1f)
        assertTrue(Contrast.worst(Color.White, s) >= Contrast.BODY)
    }
}
