package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the Shop's card lays its newest covers out ([ShopWall]). */
class ShopWallTest {
    private fun tall(w: ShopWall) = w.rows * w.width / w.shape + (w.rows - 1) * ShopWall.GAP

    @Test fun neverPastItsRoom() {
        for (room in listOf(200f, 400f, 700f)) for (tall in listOf(60f, 150f, 230f, 330f)) for (games in listOf(1, 3, 5, 12)) ShopWall.of(room, tall, games).let { w ->
            assertTrue("$room x $tall", w.columns * w.width + (w.columns - 1) * ShopWall.GAP <= room + 0.1f && tall(w) <= tall + 0.1f)
        }
    }

    /** The Thor's bottom screen: two lines, and little left under them. */
    @Test fun fillsATallCard() {
        val w = ShopWall.of(400f, 330f, 12)
        assertEquals(2, w.rows)
        assertTrue("${tall(w)}", tall(w) > 330f * 0.8f)
    }

    /** The room the card has there, with and without downloads above: no hole beside the last cover. */
    @Test fun fillsItsWidth() {
        for (tall in listOf(362f, 280f)) ShopWall.of(446f, tall, 12).let { w ->
            assertEquals("$tall", 446f, w.columns * w.width + (w.columns - 1) * ShopWall.GAP, 12f)
        }
    }

    @Test fun aFewGamesStandInOneLine() = assertEquals(1, ShopWall.of(400f, 330f, 3).rows)
}
