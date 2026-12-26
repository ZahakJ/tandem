package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** A game with a picture in the folder for covers and a scan in the one for box fronts: which is the cover, and what Redo covers does. */
@RunWith(RobolectricTestRunner::class)
class CoverFoldersTest {
    private var n = 0
    // A name of its own for each: folders are listed once a minute.
    private val ds = Platform("nds", "nds", "nds", listOf("nds"), setOf("nds"), emptySet(), listOf("nds-covers-${System.nanoTime()}"), emptyList())
    private val media = File(Library.romsDir, "downloaded_media/${ds.artIds[0]}")

    private fun art(folder: String, name: String) = File(media, "$folder/$name.png").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64)) }
    private fun game() = Game(ds, File(Library.romsDir, "nds/Moon Hop ${++n}.nds"), "Moon Hop $n", null)
    private fun covers(g: Game) = PlatformLibrary(ds, listOf(g), ArtIndex(ds.artIds)).coverPictures(g).map { (f, s) -> f.parentFile!!.name to s }

    @After fun tearDown() { media.deleteRecursively(); Store.updateAll((1..n).associate { "nds/Moon Hop $it.nds" to { _: GameMeta -> GameMeta() } }) }

    @Test fun theCoverChosenByHandIsKnownAsThat() {
        val g = game()
        val own = art("icon", "${g.stem}__tandem"); art("icon", g.stem); art("box2dfront", g.stem)
        Store.update(g.key) { it.copy(box = own.path, lockedFields = setOf(MediaKind.Box.field)) }
        assertEquals("icon" to CoverSource.Chosen, covers(g).first())
        // Its path lost from the details: found by its name.
        Store.update(g.key) { it.copy(box = null) }
        assertEquals("icon" to CoverSource.Chosen, covers(g).first())
        // One a scrape brought is a cover like any other.
        Store.update(g.key) { it.copy(box = File(media, "icon/${g.stem}.png").path, lockedFields = emptySet()) }
        assertFalse(covers(g).any { it.second == CoverSource.Chosen })
    }

    @Test fun redoCoversFindsASquareOneWhereThereIsOnlyTheScan() {
        val o = ScrapeOptions.reshape(ScrapeSettings(coverShape = CoverShape.Square))
        val scan = game().also { art("box2dfront", it.stem) }
        val both = game().also { art("box2dfront", it.stem); art("covers", it.stem) }
        val none = game()
        val locked = game().also { g -> art("box2dfront", g.stem); Store.update(g.key) { it.copy(lockedFields = setOf(MediaKind.Box.field)) } }
        assertTrue(Media.otherChoice(scan, o))
        for (g in listOf(both, none, locked)) assertFalse(g.title, Media.otherChoice(g, o))
        assertFalse(Media.otherChoice(scan, ScrapeOptions.reshape(ScrapeSettings(coverShape = CoverShape.Tall))))
    }
}
