package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** ScanCache remembers missing folders too, so a start trusting the cache never looks for them again. */
class ScanCacheTest {
    @Test fun aMissingFolderIsRememberedAndFoundOnceItAppears() {
        val root = Files.createTempDirectory("scan").toFile()
        val dir = File(root, "downloaded_media/snes/covers")
        val before = ScanCache.generation
        assertTrue(ScanCache.list(dir, trust = false).files.isEmpty())
        // Missing, and still missing: nothing changed.
        assertTrue(ScanCache.list(dir, trust = true).files.isEmpty())
        assertEquals(before, ScanCache.generation)
        dir.mkdirs()
        File(dir, "Game.png").writeText("x")
        // A start trusts what it remembers; the scan after it checks again and finds the folder.
        assertTrue(ScanCache.list(dir, trust = true).files.isEmpty())
        assertEquals(listOf("Game.png"), ScanCache.list(dir, trust = false).files)
        assertTrue(ScanCache.generation > before)
        root.deleteRecursively()
    }

    /** After a start: what the file said of a missing folder is what the scan after it says too, or its system would be made anew. */
    @Test fun aMissingFolderFromTheFileStaysTheSame() {
        val dir = File(Files.createTempDirectory("scan").toFile(), "downloaded_media/snes/covers")
        @Suppress("UNCHECKED_CAST")
        val listings = ScanCache::class.java.getDeclaredField("listings").apply { isAccessible = true }.get(ScanCache) as MutableMap<String, ScanCache.Listing>
        listings[dir.path] = ScanCache.Listing(0, emptyList(), emptyList())
        val before = ScanCache.generation
        org.junit.Assert.assertSame(ScanCache.list(dir, trust = true), ScanCache.list(dir, trust = false))
        assertEquals(before, ScanCache.generation)
    }

    @Test fun aFolderThatGoesAwayCountsAsAChange() {
        val root = Files.createTempDirectory("scan").toFile()
        val dir = File(root, "snes").apply { mkdirs() }
        File(dir, "Game.sfc").writeText("x")
        assertEquals(listOf("Game.sfc"), ScanCache.list(dir, trust = false).files)
        val before = ScanCache.generation
        dir.deleteRecursively()
        assertTrue(ScanCache.list(dir, trust = false).files.isEmpty())
        assertTrue(ScanCache.generation > before)
        root.deleteRecursively()
    }
}
