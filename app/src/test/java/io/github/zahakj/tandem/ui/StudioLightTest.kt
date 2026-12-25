package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The light on a part of the home while it is chosen (StudioLight): the part stays bright with a little air round it
 * and the rest dims over a soft edge; a part that is most of the screen, or has no place, dims nothing. Asked here
 * with each layout's parts as they lie on a 1920 by 1080 screen stepped back for the rail.
 */
class StudioLightTest {
    private val w = 1920f
    private val h = 1080f
    private val air = 16f
    private val feather = 80f

    private fun light(part: StudioArea?) = StudioLight.of(part, w, h, air)

    private val gridBar = StudioArea(640f, 34f, 1280f, 118f)
    private val gridCard = StudioArea(230f, 170f, 700f, 370f)
    private val dock = StudioArea(700f, 850f, 1220f, 930f)

    @Test fun aMeasuredPartStaysBrightWithAirRoundIt() {
        for (part in listOf(gridBar, gridCard, dock)) assertEquals(part.grown(air), light(part))
        // Against the screen's edge too: light needs no room, and nothing is cut through.
        val edge = StudioArea(0f, 0f, 400f, 90f)
        assertEquals(edge.grown(air), light(edge))
    }

    @Test fun aPartThatIsMostOfTheScreenDimsNothing() {
        // Spotlight, Carousel, Stage, Prism and the shelves: what the layout draws is the whole home.
        assertNull(light(StudioArea(60f, 110f, 1860f, 940f)))
        // Just under half the screen is still a part.
        assertEquals(StudioArea(0f, 0f, 1900f, 500f).grown(air), light(StudioArea(0f, 0f, 1900f, 500f)))
    }

    @Test fun aPartWithNoPlaceDimsNothing() {
        assertNull(light(null))
        assertNull(light(StudioArea(300f, 300f, 300f, 400f)))
        assertNull(StudioLight.of(dock, 0f, 0f, air))
    }

    @Test fun theEdgeIsSoft() {
        // Nothing at the bright area's edge, all of it past the feather, and never a step in between.
        assertEquals(0f, StudioLight.dim(0f, feather), 0f)
        assertEquals(0f, StudioLight.dim(-20f, feather), 0f)
        assertEquals(StudioLight.DIM, StudioLight.dim(feather, feather), 0.0001f)
        assertEquals(StudioLight.DIM, StudioLight.dim(4000f, feather), 0.0001f)
        var last = 0f
        for (px in 1 until feather.toInt()) {
            val now = StudioLight.dim(px.toFloat(), feather)
            assertTrue(now >= last && now - last < 0.012f)
            last = now
        }
        assertTrue(StudioLight.DIM - last < 0.012f)
    }

    @Test fun theStripMovesOnlyForADockUnderIt() {
        val strip = 108f
        // The stepped-back home's dock ends above the strip.
        assertFalse(StudioLight.covered(dock, h, strip))
        // A dock that reaches into it.
        assertTrue(StudioLight.covered(StudioArea(700f, 940f, 1220f, 1020f), h, strip))
        // No dock measured, or nothing laid out yet.
        assertFalse(StudioLight.covered(null, h, strip))
        assertFalse(StudioLight.covered(dock, 0f, strip))
        assertFalse(StudioLight.covered(dock, h, 0f))
    }
}
