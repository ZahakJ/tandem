package io.github.zahakj.tandem.data

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The player's own statuses and ratings (OwnStore.kt): names, the limit, ids, ratings, the file, and backups of it. */
class OwnStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dropped = OwnStatus("own:a", "Dropped", "cross", "peach")
    private val goty = OwnStatus("own:b", "Personal GOTY", "crown", "butter")

    @Test fun namesAreTidied() {
        assertEquals("Personal GOTY", OwnStatus.tidy("  Personal \n  GOTY "))
        assertEquals("تركتها", OwnStatus.tidy("\u200fتركتها\u200e"))
        assertEquals(24, OwnStatus.tidy("x".repeat(40)).length)
        // Never half of a character made of two.
        assertEquals("🎮".repeat(24), OwnStatus.tidy("🎮".repeat(30)))
    }

    @Test fun aNameIsTakenOnce() {
        val d = OwnData(listOf(dropped, goty))
        val builtIn = listOf("Backlog", "Playing")
        assertEquals(NameTrouble.Empty, d.trouble(" \u200f ", null, builtIn))
        assertEquals(NameTrouble.Taken, d.trouble("dropped", null, builtIn))
        assertEquals(NameTrouble.Taken, d.trouble(" playing ", null, builtIn))
        assertEquals(NameTrouble.Taken, d.trouble("Dropped", "own:b", builtIn))
        // Its own name is no trouble while it is changed.
        assertNull(d.trouble("DROPPED", "own:a", builtIn))
        assertNull(d.trouble("Replaying", null, builtIn))
    }

    @Test fun twelveAtMostAndChangingOneAlwaysWorks() {
        var d = OwnData()
        repeat(OwnStatus.MAX + 3) { d = d.with(OwnStatus("own:$it", "S$it")) }
        assertEquals(OwnStatus.MAX, d.statuses.size)
        d = d.with(OwnStatus("own:3", "Renamed"))
        assertEquals(OwnStatus.MAX, d.statuses.size)
        assertEquals("Renamed", d.statuses[3].name)
    }

    @Test fun idsAreNeverUsedAgain() {
        assertNotEquals(OwnStatus.newId(), OwnStatus.newId())
        assertTrue(OwnStatus.newId().startsWith(OwnStatus.PREFIX))
        assertNull(GameStatus.of(OwnStatus.newId()))
    }

    @Test fun theNextMark() {
        assertEquals("Chapter 6", OwnMark("Chapter 5").next()?.words)
        assertEquals("Chapter 10, the harbour", OwnMark("Chapter 9, the harbour").next()?.words)
        assertEquals("World 3-5", OwnMark("World 3-4").next()?.words)
        assertEquals("in the same digits", "الفصل ٦", OwnMark("الفصل ٥").next()?.words)
        assertNull("nothing to count on", OwnMark("The lighthouse").next())
        assertEquals("the place goes along", 0.48f, OwnMark("Chapter 5", 0.4f).next()!!.way!!, 0.001f)
        assertEquals("but never to the end", OwnMark.MOST, OwnMark("Chapter 5", 0.9f).next()!!.way!!, 0f)
        assertEquals("one chapter says little about the next", 0.5f, OwnMark("Chapter 1", 0.5f).next()!!.way!!, 0f)
        assertEquals("Chapter 6 of 12", OwnMark("Chapter 5 of 12").next()?.words)
        assertEquals("6/12", OwnMark("5/12").next()?.words)
        assertEquals("Act 2, Chapter 6", OwnMark("Act 2, Chapter 5").next()?.words)
        assertNull("no room for one more digit", OwnMark("x".repeat(39) + "9").next())
    }

    /** A file that can be neither read nor copied is never written over: it is moved aside first, or nothing is written. */
    @Test fun aFileThatCouldNotBeReadIsNotWrittenOver() {
        val d = java.nio.file.Files.createTempDirectory("own").toFile()
        val f = java.io.File(d, OwnStore.FILE)
        val was = "not json at all"
        f.writeText(was)
        val write = SafeJson.write; val move = SafeJson.move
        try {
            SafeJson.write = { _, _ -> throw java.io.IOException("full") }
            OwnStore.initIn(d)
            SafeJson.move = { _, _ -> false }
            OwnStore.mark("a", OwnMark("Chapter 5")); OwnStore.flush()
            assertEquals("kept while it can't be moved", was, f.readText())
            SafeJson.move = move
            OwnStore.mark("b", OwnMark("Chapter 6")); OwnStore.flush()
            assertEquals(setOf("a", "b"), OwnStore.decode(f.readText()).marks.keys)
            assertEquals("the old one is beside it", listOf(was), d.listFiles()!!.filter { ".broken-" in it.name }.map { it.readText() })
        } finally { SafeJson.write = write; SafeJson.move = move; OwnStore.update { OwnData() }; OwnStore.flush(); d.deleteRecursively() }
    }

    @Test fun marksAreKeptAndGoAlong() {
        val d = OwnData().marked("snes/a", OwnMark("  Chapter \n 5 ", 2f, 7)).marked("snes/b", OwnMark(" ")).rated("snes/a", 9)
        assertEquals(mapOf("snes/a" to OwnMark("Chapter 5", OwnMark.MOST, 7)), d.marks)
        assertEquals(d, OwnStore.decode(OwnStore.encode(d)))
        assertEquals("Chapter 5", d.rekeyed(mapOf("snes/a" to "snes/z")).marks["snes/z"]?.words)
        assertEquals(9, d.rekeyed(mapOf("snes/a" to "snes/z")).rating("snes/z"))
        assertSame(d, d.rekeyed(mapOf("snes/q" to "snes/z")))
        assertTrue(d.marked("snes/a", null).marks.isEmpty())
        assertEquals("a file from before marks", OwnData(ratings = mapOf("x" to 3)), OwnStore.decode("""{"ratings":{"x":3}}"""))
    }

    @Test fun ratingsStayInHalfStars() {
        val d = OwnData().rated("snes/a", 9).rated("snes/b", 40).rated("snes/c", 0)
        assertEquals(9, d.rating("snes/a"))
        assertEquals(10, d.rating("snes/b"))
        assertNull(d.rating("snes/c"))
        assertNull(d.rated("snes/a", null).rating("snes/a"))
        // A number no star stands for reads as no rating.
        assertNull(OwnData(ratings = mapOf("x" to 77)).rating("x"))
    }

    @Test fun ratingsFollowDiscsThatBecomeOneGame() {
        val to = mapOf("psx/a1" to "psx/a", "psx/a2" to "psx/a")
        assertEquals(mapOf("psx/a" to 8, "gb/t" to 3), OwnData(ratings = mapOf("psx/a1" to 8, "gb/t" to 3)).rekeyed(to).ratings)
        assertEquals(mapOf("psx/a" to 2), OwnData(ratings = mapOf("psx/a" to 2, "psx/a2" to 9)).rekeyed(to).ratings)
        val d = OwnData(ratings = mapOf("gb/t" to 3))
        assertSame(d, d.rekeyed(to))
    }

    @Test fun ownStatusesAreNeitherBeatenNorTouchedByASession() {
        val m = GameMeta(status = "own:a", statusAt = 5)
        assertSame(m, GameStatus.afterSession(m, 100 * GameStatus.PLAYING_AFTER_SECONDS, 100))
        assertNull(m.playStatus)
        assertFalse(dropped.beaten)
        // One from a newer Tandem the same, though nothing here knows it.
        val newer = GameMeta(status = "someday")
        assertSame(newer, GameStatus.afterSession(newer, 100 * GameStatus.PLAYING_AFTER_SECONDS, 100))
        // It can be cleared, and replaced, by hand.
        assertNull(GameStatus.set(newer, null, 9).status)
        assertEquals("own:a", GameStatus.set(newer, dropped, 9).status)
        assertEquals(0, GameStatus.set(newer, dropped, 9).finishedAt)
    }

    @Test fun theFileReadsBackAndKeepsWhatItCan() {
        val d = OwnData(listOf(dropped, goty), mapOf("snes/a" to 9))
        assertEquals(d, OwnStore.decode(OwnStore.encode(d)))
        // A later Tandem's extra fields, and one bad rating, cost nothing else.
        val f = File(tmp.root, "own.json").apply { writeText("""{"later":1,"statuses":[{"id":"own:a","name":"Dropped","icon":"cross","color":"peach","shape":"x"}],"ratings":{"snes/a":9,"snes/b":"?"}}""") }
        assertEquals(OwnData(listOf(dropped), mapOf("snes/a" to 9)), SafeJson.read<OwnData>(f, Store.json) { OwnData() })
    }

    @Test fun backedUpWithGameDataOnlyAndRestored() {
        val root = tmp.newFolder("backup"); val files = tmp.newFolder("files")
        val library = Store.json.encodeToString(mapOf("snes/a" to GameMeta(status = "own:a"), "snes/n" to GameMeta(status = "someday")))
        val own = OwnStore.encode(OwnData(listOf(dropped), mapOf("snes/a" to 9)))
        val sources = mapOf<String, () -> String?>("library.json" to { library }, OwnStore.FILE to { own }, "extras.json" to { "{}" })
        val s = BackupFiles.write(root, sources, setOf(BackupCategory.Games), automatic = false, now = 1000)
        assertTrue(OwnStore.FILE in s.manifest.files)
        assertFalse(OwnStore.FILE in BackupFiles.write(root, sources, setOf(BackupCategory.Look), automatic = false, now = 9000).manifest.files)
        File(files, OwnStore.FILE).writeText("{}")
        BackupFiles.restore(s, files, setOf(BackupCategory.Games))
        assertEquals(own, File(files, OwnStore.FILE).readText())
        assertEquals(library, File(files, "library.json").readText())
    }

    @Test fun anOlderBackupLeavesTheFileAlone() {
        val root = tmp.newFolder("old"); val files = tmp.newFolder("now")
        val s = BackupFiles.write(root, mapOf("library.json" to { """{"snes/a":{"rating":0.5}}""" }), setOf(BackupCategory.Games), automatic = false)
        val own = OwnStore.encode(OwnData(listOf(dropped), mapOf("snes/a" to 9)))
        File(files, OwnStore.FILE).writeText(own)
        BackupFiles.restore(s, files, setOf(BackupCategory.Games))
        assertEquals(own, File(files, OwnStore.FILE).readText())
    }

    /** What leaves the handheld (Bump's cards, Discord, shared looks, the shop's requests) is made without either. */
    @Test fun nothingSentKnowsThem() {
        val src = listOf(File("src"), File("app/src")).first { File(it, "main/java").isDirectory }
        val main = File(src, "main/java/io/github/zahakj/tandem")
        val out = listOf(File(main, "pass"), File(main, "remote"), File(src, "discord")).flatMap { d -> d.walk().filter { it.extension == "kt" } } +
            main.walk().filter { it.name.startsWith("Discord") || it.name in setOf("LookFile.kt", "LookShare.kt", "BugReport.kt", "PassSettings.kt", "PlazaScreen.kt", "MeEditor.kt") }
        assertTrue("nothing looked at", out.size > 10)
        val words = Regex("""OwnStore|OwnStatus|OwnData|myRating|shownStatus|RatingUi|own\.json""")
        assertEquals(emptyList<String>(), out.filter { words.containsMatchIn(it.readText()) }.map { it.name })
    }
}
