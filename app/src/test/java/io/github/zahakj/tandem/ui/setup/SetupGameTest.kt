package io.github.zahakj.tandem.ui.setup

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SetupGameTest {
    private val loop = HopGame.LOOP * HopGame.HOP_MS

    /** Nothing in the game jumps from one frame to the next, a round's end and the whole loop's included. */
    @Test fun nothingJumps() {
        for (hops in listOf(::played, ::paused)) for (ms in 0L until 2 * loop step 8) {
            val a = hops(ms); val b = hops(ms + 8)
            fun near(what: String, x: Float, y: Float, most: Float) = assertTrue("$what at $ms: $x, then $y", abs(x - y) <= most)
            near("Pip across", HopGame.pipX(a) - HopGame.camera(a), HopGame.pipX(b) - HopGame.camera(b), 6f)
            near("Pip's height", HopGame.pipY(a), HopGame.pipY(b), 14f)
            near("its length", HopGame.tall(a), HopGame.tall(b), 0.03f)
            near("its lean", HopGame.lean(a), HopGame.lean(b), 1f)
        }
    }

    /** Held still it doesn't move at all, every time mid-hop at the same place, and goes on from exactly there. */
    @Test fun heldStillMidHop() {
        for (round in 0L until 24) {
            val from = round * ROUND
            val held = paused(from + HOLD.toLong())
            assertEquals(HopGame.HELD, held % 5f, 0.001f)
            assertTrue(HopGame.pipY(held) < minOf(HopGame.TOPS[3], HopGame.TOPS[4]) - 50f)
            for (ms in HOLD.toLong()..ON.toLong() step 50) assertEquals(held, paused(from + ms), 0f)
            assertEquals(held + 84f / HopGame.HOP_MS, paused(from + ON.toLong() + 84), 0.001f)
        }
    }

    /** Held still, the pause key touches no sparkle, no ledge and not Pip, on two screens and beside the question on one. */
    @Test fun nothingUnderThePauseKey() {
        val q = HopGame.HELD
        for (wide in listOf(1920f, 1240f, 998f, 920f, 690f)) {
            fun x(world: Float) = HopGame.stand(wide) + world - HopGame.camera(q)
            val at = Offset(HopGame.keyX(wide), HopGame.KEY_Y)
            val key = Rect(at.x - 108f, at.y - 108f, at.x + 108f, at.y + 123f)
            assertTrue("off the screen at $wide", key.right < wide - 40f)
            for (i in 0..9) { val l = x(HopGame.STEP * i); val top = HopGame.TOPS[i % HopGame.TOPS.size]; assertFalse("ledge $i at $wide", key.overlaps(Rect(l - 111f, top, l + 111f, top + 141f))) }
            for (i in 3..9) if (HopGame.sparkles(i)) assertFalse("sparkle $i at $wide", key.overlaps(Rect(Offset(x(HopGame.STEP * (i + HopGame.SPARK)), HopGame.sparkY(i)), 36f)))
            val feet = HopGame.pipY(q)
            assertFalse("Pip at $wide", key.overlaps(Rect(x(HopGame.pipX(q)) - 100f, feet - 200f, x(HopGame.pipX(q)) + 100f, feet + 10f)))
        }
    }

    /** On its feet when it lands, on the ledge that is there. */
    @Test fun landsOnTheLedges() {
        for (i in 0 until HopGame.LOOP) {
            assertEquals(HopGame.TOPS[i % HopGame.TOPS.size], HopGame.pipY(i + 0.001f), 0.01f)
            assertEquals(i * HopGame.STEP, HopGame.pipX(i + 0.001f), 0.01f)
            assertEquals(HopGame.pipY(i + 0.9999f), HopGame.pipY(i + 1f), 1f)
        }
    }
}
