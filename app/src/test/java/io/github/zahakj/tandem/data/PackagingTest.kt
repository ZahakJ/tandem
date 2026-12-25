package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Shelf's packaging table, the real-box-scan test and cutting a spine out of a wraparound scan. */
class PackagingTest {
    private fun spec(id: String) = assertNotNullSpec(Packaging.of(listOf(id)), id)
    private fun assertNotNullSpec(s: PackSpec?, id: String): PackSpec { assertNotNull(id, s); return s!! }

    @Test fun everySpecIsAPlausibleBox() {
        for (s in Packaging.all) {
            assertTrue(s.key, s.heightMm in 100f..200f)
            assertTrue(s.key, s.coverRatio in 0.56f..1.5f)
            assertTrue(s.key, s.spineRatio in 0.04f..0.3f)
            assertTrue(s.key, s.frontBand in 0.04f..0.15f)
            assertTrue(s.key, s.spineBand in 0.05f..0.2f)
            assertTrue(s.key, s.wordmark.isNotBlank())
        }
    }

    @Test fun casesHaveTheirRealShapes() {
        // A Switch case is slim and tall, a PS2 case taller and thicker, DS and 3DS nearly square, jewel cases
        // thin squares, SNES and N64 boxes wide.
        val switch = spec("switch"); val ps2 = spec("ps2"); val ds = spec("nds"); val psx = spec("psx"); val snes = spec("snes")
        assertTrue(switch.coverRatio < 0.65f)
        assertTrue(ps2.heightMm > switch.heightMm && ps2.spineMm > switch.spineMm)
        assertTrue(ds.coverRatio in 0.85f..0.95f)
        assertEquals(1f, psx.coverRatio, 0.01f)
        assertTrue(psx.spineRatio < 0.1f)
        assertTrue(snes.coverRatio > 1.3f && snes.cardboard)
        assertFalse(switch.cardboard)
    }

    @Test fun systemsAreFoundByAnyOfTheirNames() {
        assertEquals("n3ds", Packaging.of(listOf("3ds"))?.key)
        assertEquals("psx", Packaging.of(listOf("someid", "ps1"))?.key)
        assertEquals("genesis", Packaging.of(listOf("megadrive"))?.key)
        assertNull(Packaging.of(listOf("windows", "arcade")))
        assertEquals("MEGA DRIVE", Packaging.of(listOf("genesis"), Region.EU)?.wordmark)
        assertEquals("SEGA GENESIS", Packaging.of(listOf("genesis"), Region.US)?.wordmark)
        assertEquals(1f, Packaging.of(listOf("saturn"), Region.JP)!!.coverRatio, 0.01f)
        assertEquals("SUPER FAMICOM", Packaging.of(listOf("snes"), Region.JP)?.wordmark)
        assertEquals(3, listOf(Region.US, Region.EU, Region.JP).map { Packaging.of(listOf("dreamcast"), it)!!.band }.distinct().size)
        assertTrue(Packaging.of(listOf("nds"), Region.EU)!!.spineMm > Packaging.of(listOf("nds"))!!.spineMm)
    }

    @Test fun realScansAreToldFromIconsAndGrids() {
        val switch = spec("switch")
        assertTrue(Packaging.isScan(0.62f, switch))
        assertTrue(Packaging.isScan(1050f / 1700f, switch))
        assertFalse("a square store icon gets the band", Packaging.isScan(1f, switch))
        assertFalse("a 2:3 launcher grid gets the band", Packaging.isScan(600f / 900f, switch))
        assertTrue("from the physical box folder, near the case's shape", Packaging.isScan(0.7f, switch, fromScans = true))
        assertTrue("nothing known: shown as it is", Packaging.isScan(null, switch))
        assertTrue("no packaging: shown as it is", Packaging.isScan(1f, null))
        val ds = spec("nds")
        assertTrue(Packaging.isScan(0.89f, ds))
        assertFalse(Packaging.isScan(1f, ds))
        // Another system's box-front folder or printed band is a scan whatever its shape (a 3DS front with its spine).
        assertTrue(Packaging.isScan(1.2f, spec("n3ds"), fromScans = true))
        assertTrue(Packaging.isScan(1.2f, spec("n3ds"), banded = true))
    }

    @Test fun aSquareIconSavedAsASwitchBoxFrontIsNoScan() {
        // Switch 2 games' box2dfront pictures are sometimes their square store icons (scrapes, Cocoon's edits), and a
        // dark icon can pass for the Switch 2 case's black band: neither is a scan, so neither sets the case's shape.
        for (s in listOf(spec("switch"), Packaging.of(listOf("switch"), switch2 = true)!!)) {
            assertFalse(Packaging.isScan(1f, s, fromScans = true))
            assertFalse(Packaging.isScan(1f, s, banded = true))
            assertFalse("a hero in the box-front folder", Packaging.isScan(16f / 9f, s, fromScans = true))
        }
    }

    @Test fun aSwitchCaseIsAlwaysItsCoversShape() {
        val two = Packaging.of(listOf("switch"), switch2 = true)!!
        val sw = spec("switch")
        // Whatever the picture measured (a square icon, a stale shape, a scan a little off), the case keeps 99 : 161.
        for (s in listOf(sw, two)) for (measured in listOf(null, 1f, 0.7f, 1.5f)) {
            assertEquals(99f / 161f, Packaging.frontRatio(s, measured, measured), 0.0001f)
        }
        // Other systems: a scan keeps its shape, other art takes the cover's, no packaging takes the picture's.
        val ds = spec("nds")
        assertEquals(0.9f, Packaging.frontRatio(ds, 0.9f, null), 0.0001f)
        assertEquals(ds.coverRatio, Packaging.frontRatio(ds, null, null), 0.0001f)
        assertEquals(1.5f, Packaging.frontRatio(null, null, 3f), 0.0001f)
        assertEquals(Packaging.PORTRAIT, Packaging.frontRatio(null, null, null), 0.0001f)
    }

    @Test fun spineIsCutFromTheMiddleOfAWraparound() {
        val switch = spec("switch")
        // A Switch insert: 99 mm back, 10 mm spine, 99 mm front, 161 mm tall, at 10 px a millimetre.
        val r = Packaging.spineIn(2080, 1610, switch)
        assertNotNull(r)
        assertEquals(1040f, (r!!.first + r.last) / 2f, 4f)
        assertEquals(100f, (r.last - r.first + 1).toFloat(), 6f)
        // The front is the right part, or the left for a box that opens right to left.
        assertEquals(2079, Packaging.frontIn(2080, 1610, switch, rightToLeft = false)!!.last)
        assertEquals(0, Packaging.frontIn(2080, 1610, switch, rightToLeft = true)!!.first)
    }

    @Test fun picturesThatArentWraparoundsAreLeftWhole() {
        val switch = spec("switch")
        assertNull("a front scan", Packaging.spineIn(990, 1610, switch))
        assertNull("a picture far too wide", Packaging.spineIn(4000, 1000, switch))
        assertNull(Packaging.frontIn(990, 1610, switch, rightToLeft = false))
        assertTrue(Packaging.isSpineShaped(100, 1610))
        assertTrue("stored on its side", Packaging.isSpineShaped(1610, 100))
        assertFalse(Packaging.isSpineShaped(990, 1610))
    }

    @Test fun aPrintedBandMarksARealScan() {
        val spec = Packaging.of(listOf("n3ds"), Region.US)!!
        val w = 90; val h = 100
        val white = 0xFFF2F2F0.toInt(); val art = 0xFF2050A0.toInt()
        // A scan: the art, with the white strip down its right edge.
        val scan = IntArray(w * h) { i -> if (i % w >= w - 9) white else art }
        assertTrue(Packaging.hasBand(scan, w, h, spec))
        // Store art: the picture runs to every edge.
        assertFalse(Packaging.hasBand(IntArray(w * h) { art }, w, h, spec))
    }

    @Test fun switchCoversStandAtTheirCasesShape() {
        assertTrue(Packaging.casesFirst("switch"))
        assertFalse(Packaging.casesFirst("n3ds"))
        assertFalse(Packaging.casesFirst("ps2"))
        val sw = spec("switch")
        val two = Packaging.of(listOf("switch"), switch2 = true)!!
        assertTrue(Packaging.isCase(sw) && Packaging.isCase(two))
        assertFalse(Packaging.isCase(spec("wii")))
        for (s in listOf(sw, two)) {
            // A square store icon and a 2 : 3 grid aren't scans; a real box (99 × 161), one from the box-front folder
            // near its shape or one with the band printed is.
            assertFalse(Packaging.isScan(1f, s))
            assertFalse(Packaging.isScan(600f / 900f, s))
            assertTrue(Packaging.isScan(396f / 644f, s))
            assertTrue(Packaging.isScan(0.7f, s, fromScans = true))
            assertTrue(Packaging.isScan(0.75f, s, banded = true))
        }
    }

    @Test fun switchAndSwitch2CasesLookApart() {
        val sw = spec("switch")
        val two = Packaging.of(listOf("switch"), switch2 = true)!!
        assertEquals("switch", Packaging.of(listOf("switch"), switch2 = false)!!.key)
        assertEquals(sw.coverRatio, two.coverRatio, 0.0001f)
        assertTrue(sw.band != two.band)
        assertTrue(sw.bandInk != two.bandInk)
        assertTrue(two.wordmark.endsWith("2") && !sw.wordmark.endsWith("2"))
    }

    @Test fun aBoxFrontBeatsAnIconButNotAPickedBox() {
        assertTrue(Packaging.frontBeats(null))
        assertTrue(Packaging.frontBeats("/storage/emulated/0/ROMs/downloaded_media/switch/icon/Kite Raiders.jpg"))
        assertTrue(Packaging.frontBeats("/storage/emulated/0/ROMs/downloaded_media/switch/icon/Moss__cocoon_edit_82_a4.jpg"))
        assertFalse(Packaging.frontBeats("/storage/emulated/0/ROMs/downloaded_media/switch/covers/Kite Raiders.png"))
        assertFalse(Packaging.frontBeats("/storage/emulated/0/Pictures/my box.png"))
    }
}
