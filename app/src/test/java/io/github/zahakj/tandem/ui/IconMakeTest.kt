package io.github.zahakj.tandem.ui

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** How an old icon becomes a tile (IconArt.kt): what is behind it never swallows it. */
@RunWith(RobolectricTestRunner::class)
class IconMakeTest {
    private val n = 32
    private val yellow = 0xFFE9C23C.toInt()
    private fun make(inside: (Float, Float) -> Int) = IconMake.of(n) { x, y -> inside((x + 0.5f) / n * 2 - 1, (y + 0.5f) / n * 2 - 1) }

    @Test fun aRoundOneGoesOnInItsRimsColour() = assertEquals(yellow, make { x, y -> if (hypot(x, y) < 0.94f) yellow else 0 }.rim)

    @Test fun aFullSquareIsATileAlready() = assertEquals(0f, make { _, _ -> yellow }.inset, 0f)

    @Test fun aStarIsNoRoundIconAndStandsOut() {
        val star = make { x, y -> val a = atan2(x, -y); if (hypot(x, y) < 0.62f + 0.3f * cos(5 * a)) yellow else 0 }
        assertNull(star.rim)
        assertNotEquals(yellow, star.ground(yellow))
    }

    /** A white plate takes a little of its sign's colour; the sign, and the white inside it, stays. */
    @Test fun aWhitePlateIsCalmed() {
        val white = 0xFFFFFFFF.toInt(); val red = 0xFFD03030.toInt()
        val px = IntArray(n * n) { i -> val r = hypot(i % n - 15.5f, i / n - 15.5f); if (r in 5f..10f) red else white }
        assertTrue(IconPlate.white(px, n))
        IconPlate.calm(px, n, IconPlate.of(androidx.compose.ui.graphics.Color(red)))
        val plate = px[0]
        assertTrue("less white", (plate shr 16 and 0xff) in 215..235 && (plate and 0xff) in 185..225)
        assertEquals("the sign stays", red, px[16 * n + 8])
        assertEquals("white inside it stays", white, px[16 * n + 16])
    }

    @Test fun cornersOfItsOwnAreSeen() {
        val black = 0xFF000000.toInt()
        fun own(inside: (Float, Float) -> Int) = IconMake.ownCorners(128) { x, y -> inside((x + 0.5f) / 64 - 1, (y + 0.5f) / 64 - 1) }
        // A square with corners rounded by a fifth, on black; the same without; a round sign on black, whose black is its ground.
        val r = 0.4f
        assertTrue(own { x, y -> val a = maxOf(kotlin.math.abs(x) - 1 + r, 0f); val b = maxOf(kotlin.math.abs(y) - 1 + r, 0f); if (hypot(a, b) <= r) yellow else black })
        org.junit.Assert.assertFalse(own { _, _ -> yellow })
        org.junit.Assert.assertFalse(own { x, y -> if (hypot(x, y) < 1f) yellow else black })
    }

    @Test fun aColouredTileIsNoWhitePlate() = org.junit.Assert.assertFalse(IconPlate.white(IntArray(n * n) { yellow }, n))
}
