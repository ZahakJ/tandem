package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.DeletePlanner
import io.github.zahakj.tandem.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Pictures in a folder another frontend writes to as well: what Tandem saves where, and which one shows. */
class ArtFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    private val sw = Platform("switch", "Nintendo Switch", "Switch", listOf("switch"), setOf("nsp", "xci", "nup"), emptySet(), listOf("switch"), emptyList())
    private val roms by lazy { tmp.newFolder("ROMs") }
    private val listFile by lazy { File(tmp.root, "downloaded-media.txt") }
    private val list by lazy { DownloadList(listFile) }

    private fun folder(kind: String) = File(roms, "downloaded_media/switch/$kind").apply { mkdirs() }
    private fun game(file: String = "Kite.xci") = Game(sw, File(roms, "switch/$file"), file.substringBeforeLast('.'), null)
    private fun index() = ArtIndex(listOf("switch"), false, listOf(roms), roms)

    private fun save(
        kind: String, text: String, chosen: Boolean, ext: String = "png", locked: Boolean = false, picks: List<String> = emptyList(),
        kept: Set<String> = emptySet(), file: String = "Kite.xci", twin: Boolean = false,
    ): File? = ArtPlace(folder(kind), "Kite", ArtNames.own("Kite", file.substringAfterLast('.'), "switch", twin), kept, list)
        .save(ext, chosen, locked, picks) { it.writeText(text) }

    /** As Cocoon saves an edit: whatever has the game's exact name goes, then its own file is written. */
    private fun cocoon(kind: String, ext: String, text: String): File {
        folder(kind).listFiles().orEmpty().filter { it.nameWithoutExtension == "Kite" }.forEach { it.delete() }
        return File(folder(kind), "Kite.$ext").apply { writeText(text); setLastModified(System.currentTimeMillis() + 60_000) }
    }

    @Test fun aChosenPictureOutlivesAnotherAppsEdit() {
        for ((dir, kind) in listOf("icon" to ArtIndex.Kind.Box, "hero" to ArtIndex.Kind.Hero, "box2dfront" to ArtIndex.Kind.Front, "box2dside" to ArtIndex.Kind.Spine)) {
            save(dir, "download", chosen = false)
            val mine = save(dir, "mine", chosen = true)!!
            assertEquals("Kite__tandem.png", mine.name)
            cocoon(dir, "jpg", "theirs, newer")
            assertEquals("mine", mine.readText())
            assertEquals(mine, index().find(kind, game()))
        }
        assertEquals("Kite__tandem.png", index().wides(game()).single().name)
    }

    @Test fun withoutAChosenPictureTheSharedOneShows() {
        val down = save("hero", "download", chosen = false)!!
        assertEquals("Kite.png", down.name)
        assertEquals(down, index().find(ArtIndex.Kind.Hero, game()))
        val theirs = cocoon("hero", "png", "theirs")
        assertEquals(theirs, index().find(ArtIndex.Kind.Hero, game()))
    }

    @Test fun goingBackShowsTheSharedOneBeforeTheNextScan() {
        save("hero", "download", chosen = false)
        val mine = save("hero", "mine", chosen = true)!!
        val only = save("icon", "mine", chosen = true)!!
        val cover = File(folder("covers"), "Kite.png").apply { writeText("cover") }
        val before = index()
        assertEquals(only, before.find(ArtIndex.Kind.Box, game()))
        for (f in listOf(mine, only)) { f.delete(); FileChecks.forget(f.path) }
        assertEquals("Kite.png", before.find(ArtIndex.Kind.Hero, game())?.name)
        assertEquals(cover, before.find(ArtIndex.Kind.Box, game()))
    }

    @Test fun aDownloadNeverTouchesWhatIsNotTandemsOwn() {
        // Never Tandem's, in the same format and in another.
        for (ext in listOf("png", "jpg")) {
            val theirs = cocoon("icon", ext, "theirs")
            assertEquals("Kite__tandem.png", save("icon", "download", chosen = false)?.name)
            assertEquals("theirs", theirs.readText())
        }
        // Tandem's once, edited since.
        val down = save("hero", "download", chosen = false)!!
        cocoon("hero", "png", "edited")
        assertEquals("Kite__tandem.png", save("hero", "again", chosen = false)?.name)
        assertEquals("edited", down.readText())
        // The same size, only the date says so.
        val same = save("logo", "download", chosen = false)!!
        same.setLastModified(same.lastModified() + 60_000)
        assertEquals("Kite__tandem.png", save("logo", "again", chosen = false)?.name)
    }

    @Test fun scrapingAgainLeavesOneFile() {
        save("icon", "one", chosen = false, ext = "jpg")
        save("icon", "two", chosen = false, ext = "png")
        assertEquals(listOf("Kite.png"), folder("icon").list()!!.toList())
        // Kept aside for another app's file, then that file goes.
        val theirs = cocoon("hero", "png", "theirs")
        save("hero", "one", chosen = false, ext = "jpg")
        save("hero", "two", chosen = false, ext = "png")
        assertEquals(setOf("Kite.png", "Kite__tandem.png"), folder("hero").list()!!.toSet())
        theirs.delete()
        save("hero", "three", chosen = false)
        assertEquals(listOf("Kite.png"), folder("hero").list()!!.toList())
        // Choosing again replaces the last choice only.
        save("logo", "shared", chosen = false)
        save("logo", "first", chosen = true, ext = "jpg")
        save("logo", "second", chosen = true, ext = "png")
        assertEquals(setOf("Kite.png", "Kite__tandem.png"), folder("logo").list()!!.toSet())
    }

    @Test fun aDownloadNeverReplacesALockedPicture() {
        val mine = save("hero", "mine", chosen = true)!!
        cocoon("hero", "png", "theirs")
        assertNull(save("hero", "download", chosen = false, locked = true, picks = listOf(mine.path)))
        assertEquals("mine", mine.readText())
        // Chosen with an older Tandem, under the plain name.
        val old = save("icon", "old choice", chosen = false)!!
        assertNull(save("icon", "download", chosen = false, locked = true, picks = listOf(old.path)))
        assertEquals("old choice", old.readText())
        // Chosen again: it gets its own name and the old file stays as it is.
        assertEquals("Kite__tandem.png", save("icon", "new choice", chosen = true)?.name)
        assertEquals("old choice", old.readText())
    }

    @Test fun twoCopiesOfAGameKeepTheirOwnChoices() {
        val keys = setOf("switch/Kite.xci", "switch/Kite.nup", "switch/Kite.v2.nsp", "n64/Moss.z64")
        assertTrue(ArtNames.hasTwin("switch/Kite.xci", "Kite", keys))
        assertFalse(ArtNames.hasTwin("n64/Moss.z64", "Moss", keys))
        assertFalse(ArtNames.hasTwin("switch/Kite.xci", "Kite", keys - "switch/Kite.nup"))
        val a = save("box2dfront", "xci", chosen = true, twin = true)!!
        val b = save("box2dfront", "nup", chosen = true, file = "Kite.nup", twin = true)!!
        b.setLastModified(a.lastModified() + 60_000)
        assertEquals(a, index().find(ArtIndex.Kind.Front, game()))
        assertEquals(b, index().find(ArtIndex.Kind.Front, game("Kite.nup")))
    }

    @Test fun aMissingPictureFallsBackToTheFolder() {
        val down = save("icon", "download", chosen = false)!!
        val before = index()
        val theirs = cocoon("icon", "jpg", "theirs")
        assertEquals(theirs, FileChecks.shown(down.path))
        theirs.delete()
        FileChecks.clear()
        assertNull(FileChecks.shown(down.path))
        // The last scan still lists the lost file: another folder's picture shows, never the lost one.
        assertNull(before.find(ArtIndex.Kind.Box, game(), down.path))
        val cover = File(folder("covers"), "Kite.png").apply { writeText("cover") }
        assertEquals(cover, index().find(ArtIndex.Kind.Box, game(), down.path))
        // Tandem's own copy lost: the shared one.
        val shared = File(folder("hero"), "Kite.jpg").apply { writeText("shared") }
        assertEquals(shared, FileChecks.shown(File(folder("hero"), "Kite__tandem.png").path))
    }

    @Test fun clearingLeavesWhatChangedSince() {
        val gone = save("icon", "download", chosen = false)!!
        save("hero", "download", chosen = false)
        val theirs = cocoon("hero", "png", "edited by another app")
        val kept = save("logo", "download", chosen = false)!!
        val mine = save("box2dfront", "mine", chosen = true)!!
        // Read again from its file, as after a restart.
        val (n, bytes) = DownloadList(listFile).clear(setOf(kept.path))
        assertEquals(1 to "download".length.toLong(), n to bytes)
        assertFalse(gone.exists())
        assertTrue(theirs.exists() && kept.exists() && mine.exists())
        assertEquals(listOf(kept), DownloadList(listFile).files())
    }

    /** On Android "kite.png" and "Kite.png" are one file, so clearing the older one away took the new one. This disk has both. */
    @Test fun aPictureUnderTheSameNameInOtherLettersIsNotClearedAway() {
        for (chosen in listOf(false, true)) {
            val name = if (chosen) "kite__TANDEM" else "kite"
            val same = File(folder("icon"), "$name.png").apply { writeText("before") }
            val other = File(folder("icon"), "$name.jpg").apply { writeText("another format") }
            if (!chosen) { list.add(same); list.add(other) }
            val now = save("icon", "new", chosen)!!
            assertEquals("new", now.readText())
            assertTrue(same.name, same.isFile)
            assertFalse(other.name, other.exists())
            folder("icon").listFiles()!!.forEach { it.delete() }
        }
    }

    /** What the library wrote down spells the folder another way: the player's picture is still the player's. */
    @Test fun aPinnedPictureInAFolderSpelledAnotherWayStays() {
        fun spelled(f: File) = f.path.replace("/ROMs/", "/Roms/")
        val pinned = save("hero", "pinned", chosen = false)!!
        val now = save("hero", "new", chosen = false, kept = setOf(spelled(pinned)))!!
        assertEquals("pinned", pinned.readText()); assertEquals("Kite__tandem.png", now.name)
        // A choice of another game's, which a download under the plain name took for its own older copy.
        val own = save("logo", "own", chosen = true)!!
        val down = save("logo", "new", chosen = false, kept = setOf(spelled(own)))
        assertEquals("own", own.readText()); assertTrue(down == null || down != own)
        // And the game's own pick, locked.
        val pick = File(folder("icon"), "Kite.png").apply { writeText("pick") }
        assertNull(save("icon", "new", chosen = false, locked = true, picks = listOf(spelled(pick))))
        assertEquals("pick", pick.readText())
    }

    @Test fun clearingKeepsAPictureNamedInOtherLetters() {
        val f = save("icon", "kept", chosen = false)!!
        assertEquals(0, DownloadList(listFile).clear(setOf(f.path.replace("/ROMs/", "/Roms/"))).first)
        assertTrue(f.isFile)
    }

    @Test fun anOlderListLearnsWhatChanged() {
        val hour = 3_600_000L
        val now = System.currentTimeMillis()
        fun file(name: String, ago: Long) = File(folder("icon"), name).apply { writeText(name); setLastModified(now - ago) }
        val a = file("a.png", 5 * hour)
        val edited = file("b.png", 1 * hour)
        val c = file("c.png", 3 * hour)
        val lost = File(folder("icon"), "lost.png")
        val late = file("d.png", -5 * hour)
        listFile.writeText(listOf(a, edited, c, lost, late).joinToString("") { it.path + "\n" })
        assertEquals(listOf(a, c), DownloadList(listFile).files())
        // Known from now on, so a later edit shows too; one that was missing never becomes Tandem's.
        lost.writeText("another app's")
        c.writeText("edited after")
        assertEquals(listOf(a), DownloadList(listFile).files())
    }

    // A front or spine chosen with an older Tandem: under the plain name, in a list of paths only, in no game's details.
    private val scans = listOf(MediaKind.Front, MediaKind.Spine)
    private fun oldScans() = scans.map { k -> File(folder(k.dir), "Kite.jpg").apply { writeText("old choice") } }
        .also { files -> listFile.writeText(files.joinToString("") { it.path + "\n" }) }
    private val scansLocked = GameMeta(lockedFields = scans.map { it.field }.toSet())
    private val media get() = File(roms, "downloaded_media")
    /** With the system known, and when it isn't (its games on a card that is out). */
    private val picksEither get() = listOf(ArtPicks({ listOf(media) }) { listOf(it) }, ArtPicks({ listOf(media) }) { null })

    @Test fun clearingKeepsAnOldFrontAndSpine() {
        val old = oldScans()
        val down = File(folder("box2dfront"), "Moss.jpg").apply { writeText("download") }
        listFile.appendText(down.path + "\n")
        val meta = mapOf("switch/Kite.xci" to scansLocked, "switch/Moss.xci" to GameMeta())
        for (picks in picksEither) assertEquals(old.map { it.path }.toSet(), picks.all(meta))
        assertEquals(1, DownloadList(listFile).clear(picksEither[0].all(meta)).first)
        assertTrue(old.all { it.readText() == "old choice" })
        assertFalse(down.exists())
        // Unlocked, they are downloads like any other.
        assertEquals(2, DownloadList(listFile).clear(picksEither[0].all(mapOf("switch/Kite.xci" to GameMeta()))).first)
    }

    @Test fun aDownloadNeverReplacesAnOldFrontOrSpine() {
        val old = oldScans()
        for (picks in picksEither) for (k in scans) {
            val mine = picks.of("switch/Kite.xci", scansLocked, k, setOf("switch/Kite.xci"))
            assertEquals(1, mine.size)
            for (ext in listOf("jpg", "png")) {
                assertNull(save(k.dir, "download", chosen = false, ext = ext, locked = true, picks = mine))
                assertNull(save(k.dir, "download", chosen = false, ext = ext, locked = true))
            }
        }
        assertTrue(old.all { it.readText() == "old choice" })
        assertEquals(listOf("Kite.jpg"), folder("box2dfront").list()!!.toList())
    }

    @Test fun aTwinNeverReplacesAnOldFrontOrSpine() {
        val old = oldScans()
        val meta = mapOf("switch/Kite.xci" to scansLocked, "switch/Kite.nup" to GameMeta(), "switch/Moss.xci" to scansLocked)
        for (picks in picksEither) {
            val kept = picks.ofOthers("switch/Kite.nup", "Kite", meta)
            assertEquals(old.map { it.path }.toSet(), kept)
            for (k in scans) assertEquals("Kite__tandem-nup.png", save(k.dir, "theirs", chosen = false, kept = kept, file = "Kite.nup", twin = true)?.name)
        }
        assertTrue(old.all { it.readText() == "old choice" })
    }

    @Test fun anOldFrontChosenAgainIsOnlyTheNewOne() {
        val old = oldScans()
        val new = save("box2dfront", "new choice", chosen = true)!!
        val keys = setOf("switch/Kite.xci")
        assertEquals(listOf(new.path), picksEither[0].of("switch/Kite.xci", scansLocked, MediaKind.Front, keys))
        // Another copy came later: whose "Kite__tandem" is can't be told, so neither goes.
        assertEquals(setOf(new.path, old[0].path), picksEither[0].of("switch/Kite.xci", scansLocked, MediaKind.Front, keys + "switch/Kite.nup").toSet())
    }

    @Test fun anUnpackedGamesOldFrontIsFoundByItsWholeName() {
        val f = File(folder("box2dfront"), "Kite v1.0.jpg").apply { writeText("old choice") }
        assertEquals(listOf(f.path), picksEither[0].of("switch/Kite v1.0", scansLocked, MediaKind.Front, setOf("switch/Kite v1.0")))
    }

    @Test fun deletingAGameTakesItsOwnPicturesToo() {
        save("icon", "download", chosen = false)
        save("icon", "mine", chosen = true)
        val media = File(roms, "downloaded_media")
        val found = DeletePlanner.artFiles("Kite", listOf(File(media, "switch")), media, emptySet())
        assertEquals(setOf("Kite.png", "Kite__tandem.png"), found.map { it.file.name }.toSet())
    }
}
