package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.data.Region
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which shape each system's games take in the Case view, and that every label lies on its cartridge. */
class CartBodiesTest {
    private fun kind(id: String, region: Region = Region.US) = CartLook.of(id, region).kind

    @Test fun labelsLieInsideTheirBodies() {
        for (k in CartKind.entries) {
            val (l, t, r, b) = k.label.toList()
            assertTrue(k.name, listOf(l, t, r, b).all { it > 0f } && l + r < 0.75f && t + b < 0.75f)
            assertTrue(k.name, k.aspect in 0.55f..1.8f)
            // A disc's label is round.
            if (k.disc) assertEquals(k.name, (1 - l - r) * k.aspect, 1 - t - b, 0.01f)
        }
    }

    @Test fun handheldCardsAreAllDifferent() {
        val ids = listOf("n3ds", "nds", "switch", "switch2", "psvita", "psp", "gb", "gbc", "gba")
        assertEquals(ids.size, ids.map { kind(it) }.distinct().size)
        assertNotEquals(CartLook.of("n3ds").body, CartLook.of("nds").body)
    }

    @Test fun regionsChangeTheShape() {
        assertEquals(CartKind.Snes, kind("snes"))
        assertEquals(CartKind.SuperFamicom, kind("snes", Region.EU))
        assertEquals(CartKind.Famicom, kind("nes", Region.JP))
        assertEquals(CartKind.Nes, kind("nes", Region.EU))
        assertEquals(CartKind.MegaDriveJp, kind("genesis", Region.JP))
    }

    @Test fun namesGiveTheRegion() {
        assertEquals(Region.JP, CartLook.regionIn("Puddle Patrol (Japan) (Rev 1).sfc"))
        assertEquals(Region.US, CartLook.regionIn("Puddle Patrol (USA, Europe).sfc"))
        assertEquals(Region.EU, CartLook.regionIn("Puddle Patrol (E) [!].sfc"))
        assertNull(CartLook.regionIn("Puddle Patrol (Rev 1) [b].sfc"))
    }

    @Test fun gamesThatNeverHadMediaAreNoCartridge() {
        for (id in listOf("windows", "android", "arcade", "moonlight", "ports", "pico8")) assertEquals(id, CartKind.Digital, kind(id))
    }
}
