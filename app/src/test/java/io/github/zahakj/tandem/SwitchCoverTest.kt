package io.github.zahakj.tandem

import io.github.zahakj.tandem.data.CoverShapeCache
import io.github.zahakj.tandem.data.Packaging
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * A Switch 2 game kept as a Peanuts package (.nup) with no box picked, its art only named after its title, as the
 * Shelf finds and draws it; and `cover-shapes.tsv` dropping shapes measured from a picture that is no longer the
 * cover. Made-up titles.
 */
class SwitchCoverTest {
    @get:Rule val tmp = TemporaryFolder()

    private val sw = Platform("switch", "Nintendo Switch", "Switch", listOf("switch"), setOf("nsp", "xci", "nup"), emptySet(), listOf("switch"), emptyList())

    private fun art(root: File, kind: String, name: String): File =
        File(root, "downloaded_media/switch/$kind/$name.png").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64)) }

    @Test fun aPackageFindsItsBoxFrontByItsTitle() {
        val roms = tmp.newFolder("ROMs")
        // Peanuts spells the package its own way; the scrape named the art after the game's title.
        val game = Game(sw, File(roms, "switch/COMET_RALLY/COMET_RALLY.nup"), "Comet Rally: Turbo", null, titleId = "0400BB0022330000")
        val icon = art(roms, "icon", "Comet Rally Turbo")
        val front = art(roms, "box2dfront", "Comet Rally Turbo")
        val hero = art(roms, "hero", "Comet Rally Turbo")
        val lib = PlatformLibrary(sw, listOf(game), ArtIndex(listOf("switch"), false, listOf(roms), roms))
        assertTrue(game.nup)
        assertEquals(front, lib.boxFront(game))
        // The box front comes before the square icon for a Switch cover.
        assertEquals(front, lib.box(game))
        assertEquals(hero, lib.hero(game))
        assertTrue(icon.isFile)
    }

    @Test fun aPackageWithOnlyAnIconFindsIt() {
        val roms = tmp.newFolder("ROMs")
        val game = Game(sw, File(roms, "switch/Star Kite.nup"), "Star Kite", null, titleId = "0400CC0033440000")
        val icon = art(roms, "icon", "Star Kite")
        val lib = PlatformLibrary(sw, listOf(game), ArtIndex(listOf("switch"), false, listOf(roms), roms))
        assertEquals(null, lib.boxFront(game))
        assertEquals(icon, lib.box(game))
    }

    @Test fun theShelfDrawsASwitch2PackageAsItsCaseWhateverItsArt() {
        val two = Packaging.of(listOf("switch"), switch2 = true)!!
        // What the Shelf's lookup (ShelfPacks) and its case (frontRatio) make of each picture the package may have.
        for ((aspect, fromScans) in listOf(1f to true, 1f to false, 0.62f to true, 0.7f to true, 16f / 9f to true)) {
            val scan = Packaging.isScan(aspect, two, fromScans = fromScans)
            val ratio = Packaging.frontRatio(two, if (scan) aspect else null, aspect)
            assertEquals("$aspect from scans $fromScans", 99f / 161f, ratio, 0.0001f)
            if (aspect >= 1f) assertFalse("$aspect is never shown as it is", scan)
        }
        assertTrue(Packaging.isScan(0.62f, two, fromScans = true))
    }

    @Test fun shapesFromBeforeTheCasesAreDropped() {
        // The format before: key, ratio, size. Switch 2 games' square icons, measured before they were drawn as cases.
        val old = listOf(
            "switch/The Legend of Kites Ocarina of Wind.nup\t1.0\t130466",
            "switch/Splash Raiders\t1.0\t281252",
            "switch/Star Kite.nup\t1.0\t147536",
        )
        assertFalse(CoverShapeCache.current(old))
        assertTrue(CoverShapeCache.read(old) { tmp.root }.isEmpty())
    }

    @Test fun aShapeIsKeptOnlyForTheSamePicture() {
        val roms = tmp.newFolder("ROMs")
        val boxed = art(roms, "box2dfront", "Moss Valley").apply { setLastModified(1_700_000_000_000) }
        val other = art(roms, "covers", "Moss Valley").apply { setLastModified(1_700_000_000_000) }
        val edited = art(roms, "covers", "Lantern Road").apply { setLastModified(1_700_000_000_000) }
        val lines = listOf(
            CoverShapeCache.HEADER,
            CoverShapeCache.line("gb/Moss Valley.gb", 1.1f, CoverShapeCache.Stamp.of(boxed)),
            CoverShapeCache.line("gb/Lantern Road.gb", 0.9f, CoverShapeCache.Stamp.of(edited)),
            CoverShapeCache.line("snes/Gone.sfc", 1.4f, CoverShapeCache.Stamp.of(other)),
            CoverShapeCache.line("switch/Star Kite.nup", 1f, CoverShapeCache.Stamp.of(other)),
            "a broken line",
        )
        edited.writeBytes(ByteArray(128))
        val covers = mapOf("gb/Moss Valley.gb" to boxed, "gb/Lantern Road.gb" to edited)
        val kept = CoverShapeCache.read(CoverShapeCache.text(lines.drop(1)).lines()) { covers[it] }
        // Moss Valley's cover is still the picture measured; Lantern Road's changed; Gone isn't in the library; a
        // Switch game's shape is never taken from the file (its case decides).
        assertEquals(setOf("gb/Moss Valley.gb"), kept.keys)
        assertEquals(1.1f, kept.getValue("gb/Moss Valley.gb").first, 0.0001f)
        // The same game whose cover is now another picture is measured again.
        assertTrue(CoverShapeCache.read(lines) { if (it == "gb/Moss Valley.gb") other else null }.isEmpty())
    }
}
