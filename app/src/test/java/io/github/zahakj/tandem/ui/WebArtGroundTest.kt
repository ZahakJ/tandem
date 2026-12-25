package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A logo's tile: its system's colour, unless the logo is much the same colour and would not read on it. */
class WebArtGroundTest {
    @Test fun aLogoThatStandsOutKeepsItsSystemsColour() {
        val blue = Color(0xFF2F6FDB)
        assertEquals(blue, WebArt.groundFor(Color.White, blue))
        assertEquals(Color(0xFFE8E8F0), WebArt.groundFor(Color.Black, Color(0xFFE8E8F0)))
    }

    @Test fun aLogoInItsSystemsColourGetsAGroundItReadsOn() {
        // A blue mark on a blue tile, a pale mark on a pale tile, a dark mark on a dark tile.
        for ((ink, color) in listOf(Color(0xFF3B8EEA) to Color(0xFF2F7FE0), Color(0xFFDDE6F5) to Color(0xFFBFD4F2), Color(0xFF1E2A44) to Color(0xFF26355A))) {
            val ground = WebArt.groundFor(ink, color)
            assertTrue("$ink on $ground", Contrast.ratio(ink, ground) >= 2.2f)
        }
    }
}
