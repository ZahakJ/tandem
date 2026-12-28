package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platform
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** A game's clip is found beside its pictures, also in a game folder on a card. */
@RunWith(RobolectricTestRunner::class)
class VideoSnapTest {
    @get:Rule val tmp = TemporaryFolder()

    private val id = "nds-clips-${System.nanoTime()}"
    private val ds = Platform("nds", "nds", "nds", listOf("nds"), setOf("nds"), emptySet(), listOf(id), emptyList())

    private fun clip(root: File, ext: String = "mp4") = File(root, "downloaded_media/$id/videos/Moon Hop.$ext").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(8)) }

    @After fun tearDown() { File(Library.romsDir, "downloaded_media/$id").deleteRecursively() }

    @Test fun aClipInTheGamesOwnFolderPlays() {
        val card = tmp.newFolder("card")
        val there = Game(ds, File(card, "nds/Moon Hop.nds"), "Moon Hop", null, card)
        val main = Game(ds, File(Library.romsDir, "nds/Moon Hop.nds"), "Moon Hop", null)
        assertNull(videoSnapFor(there))
        val own = clip(card, "webm")
        assertEquals(own, videoSnapFor(there))
        assertNull(videoSnapFor(main))
        // One in ROMs is for a game in any folder.
        val shared = clip(Library.romsDir, "mkv")
        assertEquals(shared, videoSnapFor(main))
        assertEquals(own, videoSnapFor(there))
        own.delete()
        assertEquals(shared, videoSnapFor(there))
    }
}
