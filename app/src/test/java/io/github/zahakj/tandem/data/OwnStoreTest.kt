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
