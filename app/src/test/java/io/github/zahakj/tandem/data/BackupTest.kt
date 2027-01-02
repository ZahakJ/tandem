package io.github.zahakj.tandem.data

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Versioned backups (Backup.kt): manifest, categories, retention and restoring category by category, on temp folders. */
class BackupTest {
    @get:Rule val tmp = TemporaryFolder()

    private val root: File by lazy { tmp.newFolder("backup") }
    private val files: File by lazy { tmp.newFolder("files") }
    private val all = BackupCategory.entries.toSet()

    private val texts = mapOf(
        "library.json" to """{"snes/Mario.sfc":{"favorite":true},"snes/Zelda.sfc":{},"gb/Tetris.gb":{"hidden":true}}""",
        "settings.json" to """{"sort":"Recent","look":{"theme":"oled"},"hiddenFolders":[{"system":"snes","folder":"RPG"}],"welcomeDone":true}""",
        "sessions.json" to """[{"k":"snes/Mario.sfc","s":1,"d":60},{"k":"gb/Tetris.gb","s":2,"d":30}]""",
        "journal.json" to """{"games":{"snes/Mario.sfc":"note"}}""",
        "achievements.json" to """{"user":"me","key":"ra-secret","enabled":true}""",
        "extras.json" to """{"intensity":2}""",
        "icon-grid.json" to """{"order":["s:snes","folder:a","app:x"],"added":["app:x","game:gb/Tetris.gb"],"folders":[{"id":"a","name":"A","items":["s:gb","s:nes"]},{"id":"b","name":"B"}]}""",
        "home.json" to """{"dock":["a","b"]}""",
        "widgets.json" to """{"widgets":[{"id":"w","type":"clock"},{"id":"v","type":"stats"}]}""",
        "systems.json" to """{"singleScreen":true}""",
        "controllers.json" to """{"holdHome":"recents"}""",
        "scraping.json" to """{"ssUser":"u","ssPassword":"p","sgdbKey":"k","region":"eu"}""",
    )

    private fun sources(m: Map<String, String> = texts): Map<String, () -> String?> = m.mapValues { (_, v) -> { v } }

    private fun obj(f: File): JsonObject = Json.parseToJsonElement(f.readText()).jsonObject

    private fun picture(dir: File, name: String, bytes: Int): File = File(dir.apply { mkdirs() }, name).apply { writeBytes(ByteArray(bytes) { (it % 251).toByte() }) }

    @Test fun theBottomScreensPicturesGoIntoABackupAndComeBack() {
        val home = File(root, "files/" + BackupFiles.BOTTOM_PICTURES_HOME)
        val kite = picture(home, "pkite.webp", 3000); picture(home, "pfilm.gif", 5000)
        // Not used by anything, and not a picture of Tandem's: both stay out.
        picture(home, "pold.webp", 100); picture(home, "notes.txt", 100)
        val things = """{"setups":[{"id":"myrace","background":{"kind":"picture","of":"pkite"}}],"pieces":[{"id":"p1","parts":[{"of":"pfilm"}]}]}"""
        val backups = File(root, "b")
        val s = BackupFiles.write(backups, sources(texts + (BackupFiles.BOTTOM_THINGS to things)), all, automatic = false, now = 1000, pictures = home)
        assertEquals(2, s.manifest.pictures); assertEquals(0, s.manifest.picturesLeftOut)
        assertEquals(setOf("pkite.webp", "pfilm.gif"), s.manifest.pictureNames.toSet())
        // The media scan is told to stay out of the backups, and of the pictures' folder on its own.
        assertEquals(setOf("pkite.webp", "pfilm.gif", BackupFiles.NO_MEDIA), File(s.dir, BackupFiles.BOTTOM_PICTURES).list()!!.toSet())
        assertTrue(File(backups, BackupFiles.NO_MEDIA).isFile)
        // Without the look, no pictures.
        assertFalse(File(BackupFiles.write(backups, sources(texts + (BackupFiles.BOTTOM_THINGS to things)), setOf(BackupCategory.Games), automatic = false, now = 2000, pictures = home).dir, BackupFiles.BOTTOM_PICTURES).exists())
        // On a handheld without them, they come back as they were; one that is there stays untouched, whatever its size.
        val files = File(root, "other")
        val there = picture(File(files, BackupFiles.BOTTOM_PICTURES_HOME), "pfilm.gif", 4000).apply { setLastModified(5000) }
        assertEquals(RestoreOutcome.Restored, BackupFiles.restore(s, files, setOf(BackupCategory.Look)).outcomes[BackupCategory.Look])
        assertArrayEquals(kite.readBytes(), File(files, BackupFiles.BOTTOM_PICTURES_HOME + "/pkite.webp").readBytes())
        assertEquals(5000L, there.lastModified()); assertEquals(4000L, there.length())
        assertTrue(File(files, BackupFiles.BOTTOM_PICTURES_HOME).list()!!.none { it.endsWith("tmp") })
        // Restoring game data alone brings no pictures.
        val games = File(root, "games")
        BackupFiles.restore(s, games, setOf(BackupCategory.Games))
        assertFalse(File(games, BackupFiles.BOTTOM_PICTURES_HOME).exists())
    }

    /** What a full storage kept from being saved is in the file before a part of a backup joins it, or nothing is put back. */
    @Test fun aChangeStillWaitingToBeSavedOutlivesAPartOfABackup() {
        val s = BackupFiles.write(File(root, "b"), sources(), all, automatic = false, now = 1000)
        val files = File(root, "owed").apply { mkdirs() }
        val f = File(files, "settings.json").apply { writeText("""{"kept":"old","look":{"theme":"paper"}}""") }
        val held = File(f.path + ".tmp/held").apply { mkdirs() }
        val writer = java.util.concurrent.Executors.newSingleThreadExecutor()
        val waits = SafeSave.waits
        SafeSave.waits = listOf(60_000L)
        try {
            assertFalse(writer.submit<Boolean> { SafeSave.text(f, writer) { """{"kept":"new","look":{"theme":"paper"}}""" } }.get())
            fun look() = BackupFiles.restore(s, files, setOf(BackupCategory.Look)).outcomes[BackupCategory.Look]
            assertTrue("${look()}", look() is RestoreOutcome.Failed)
            assertTrue("nothing changed", "old" in f.readText() && "paper" in f.readText())
            held.parentFile!!.deleteRecursively()
            assertEquals(RestoreOutcome.Restored, look())
            assertTrue(f.readText(), "new" in f.readText() && "oled" in f.readText())
        } finally { SafeSave.waits = waits; SafeSave.instead(f) {}; writer.shutdown() }
    }

    /** The stores read files again that this part of a backup never touched: one of those still waiting stops it as well. */
    @Test fun aFileNotInThatPartIsWaitedForToo() {
        val s = BackupFiles.write(File(root, "b"), sources(), all, automatic = false, now = 1000)
        val files = File(root, "other").apply { mkdirs() }
        val f = File(files, "library.json").apply { writeText("old") }
        File(f.path + ".tmp/held").mkdirs()
        val writer = java.util.concurrent.Executors.newSingleThreadExecutor()
        val waits = SafeSave.waits
        SafeSave.waits = listOf(60_000L)
        var read = ""
        try {
            assertFalse(writer.submit<Boolean> { SafeSave.text(f, writer) { "new" } }.get())
            fun look() = BackupFiles.restore(s, files, setOf(BackupCategory.Look), reload = { read = f.readText() }).outcomes[BackupCategory.Look]
            assertTrue(look() is RestoreOutcome.Failed); assertEquals("", read)
            File(f.path + ".tmp").deleteRecursively()
            assertEquals(RestoreOutcome.Restored, look()); assertEquals("new", read)
        } finally { SafeSave.waits = waits; SafeSave.instead(f) {}; writer.shutdown() }
    }

    /** A save only queued on its store's thread is waited for. */
    @Test fun aQueuedSaveIsInTheFileFirst() {
        val s = BackupFiles.write(File(root, "b"), sources(), all, automatic = false, now = 1000)
        val files = File(root, "queued").apply { mkdirs() }
        val f = File(files, "settings.json").apply { writeText("""{"kept":"old"}""") }
        val writer = SafeSave.writer()
        try {
            writer.execute { Thread.sleep(300) }
            writer.execute { SafeSave.text(f, writer) { """{"kept":"new"}""" } }
            assertEquals(RestoreOutcome.Restored, BackupFiles.restore(s, files, setOf(BackupCategory.Look)).outcomes[BackupCategory.Look])
            assertTrue(f.readText(), "new" in f.readText() && "oled" in f.readText())
        } finally { writer.shutdown() }
    }

    @Test fun picturesStopAtTheLimitSmallestFirst() {
        val home = File(root, "files/" + BackupFiles.BOTTOM_PICTURES_HOME)
        picture(home, "pa.webp", 400); picture(home, "pb.webp", 300); picture(home, "pc.gif", 500)
        val text = listOf("""["pa","pb","pc"]""")
        val to = File(root, "out")
        assertEquals(listOf("pb.webp", "pa.webp") to 1, BackupFiles.takePictures(home, to, text, 800))
        assertEquals(setOf("pa.webp", "pb.webp", BackupFiles.NO_MEDIA), to.list()!!.toSet())
        assertEquals(emptyList<String>() to 0, BackupFiles.takePictures(File(root, "none"), File(root, "out2"), text, 800))
        assertTrue(BackupFiles.PICTURES_BYTES_AUTOMATIC < BackupFiles.PICTURES_BYTES)
    }

    @Test fun automaticBackupsKeepAPictureOnceAndWriteNoneWhileAGameIsInFront() {
        val home = File(root, "files/" + BackupFiles.BOTTOM_PICTURES_HOME)
        picture(home, "pkite.webp", 3000)
        val backups = File(root, "b")
        fun auto(now: Long, things: String, quiet: Boolean = false) =
            BackupFiles.write(backups, sources(texts + (BackupFiles.BOTTOM_THINGS to things)), all, automatic = true, now = now, pictures = home, quiet = quiet)
        val first = auto(1000, """["pkite"]""")
        val pool = File(backups, BackupFiles.PICTURE_POOL)
        val kept = File(pool, "pkite.webp").apply { setLastModified(5000) }
        // The second one writes nothing again and still names what it needs; neither has copies of its own.
        val second = auto(2000, """["pkite"]""")
        assertEquals(5000L, kept.lastModified())
        assertEquals(listOf("pkite.webp"), second.manifest.pictureNames)
        assertFalse(File(first.dir, BackupFiles.BOTTOM_PICTURES).exists()); assertTrue(File(pool, BackupFiles.NO_MEDIA).isFile)
        // With a game in front a new picture is not written: the snapshot says it is missing one, and holds the one already kept.
        picture(home, "pnew.gif", 4000)
        val quiet = auto(3000, """["pkite","pnew"]""", quiet = true)
        assertEquals(listOf("pkite.webp"), quiet.manifest.pictureNames); assertEquals(1, quiet.manifest.picturesLeftOut)
        assertFalse(File(pool, "pnew.gif").exists())
        // Each restores whole from the store; the list of snapshots does not take the store for one.
        val files = File(root, "other")
        assertEquals(RestoreOutcome.Restored, BackupFiles.restore(second, files, setOf(BackupCategory.Look)).outcomes[BackupCategory.Look])
        assertEquals(3000L, File(files, BackupFiles.BOTTOM_PICTURES_HOME + "/pkite.webp").length())
        assertEquals(3, BackupFiles.list(backups).size)
        // Once no automatic snapshot names a picture, it goes from the store; while one does, it stays.
        auto(4000, """["pkite","pnew"]""")
        assertTrue(File(pool, "pnew.gif").isFile)
        val last = auto(4500, """["pkite","pnew"]""")
        assertEquals(4, BackupFiles.prune(backups, keep = 1, shared = 1))
        assertEquals(setOf("pkite.webp", "pnew.gif", BackupFiles.NO_MEDIA), pool.list()!!.toSet())
        // With the older ones gone, the one that is left still restores whole.
        val after = File(root, "after")
        val whole = BackupFiles.restore(last, after, setOf(BackupCategory.Look))
        assertEquals(RestoreOutcome.Restored, whole.outcomes[BackupCategory.Look]); assertEquals(0, whole.picturesMissing)
        assertEquals(setOf("pkite.webp", "pnew.gif"), File(after, BackupFiles.BOTTOM_PICTURES_HOME).list()!!.toSet())
        // A picture gone from the store: the restore goes through and says that one is missing.
        File(pool, "pnew.gif").delete()
        val holed = BackupFiles.restore(last, File(root, "holed"), setOf(BackupCategory.Look))
        assertEquals(1, holed.picturesMissing); assertTrue(holed.message(), "pictures" in holed.message())
        picture(pool, "pnew.gif", 4000)
        auto(5000, """[]"""); BackupFiles.prune(backups, keep = 1, shared = 1)
        assertEquals(setOf(BackupFiles.NO_MEDIA), pool.list()!!.toSet())
    }

    @Test fun deletingABackupTakesItsPicturesFromTheStore() {
        val home = File(root, "files/" + BackupFiles.BOTTOM_PICTURES_HOME)
        picture(home, "pkite.webp", 3000); picture(home, "pfilm.gif", 5000)
        val backups = File(root, "b")
        fun auto(now: Long, things: String) = BackupFiles.write(backups, sources(texts + (BackupFiles.BOTTOM_THINGS to things)), all, automatic = true, now = now, pictures = home)
        val both = auto(1000, """["pkite","pfilm"]""")
        val one = auto(2000, """["pkite"]""")
        val pool = File(backups, BackupFiles.PICTURE_POOL)
        // The picture only the deleted one named goes with it; the one another still names stays.
        assertTrue(BackupFiles.delete(both))
        assertEquals(setOf("pkite.webp", BackupFiles.NO_MEDIA), pool.list()!!.toSet())
        assertTrue(BackupFiles.delete(one))
        assertEquals(setOf(BackupFiles.NO_MEDIA), pool.list()!!.toSet())
        // Listing the backups marks a folder that had no mark yet.
        File(backups, BackupFiles.NO_MEDIA).delete()
        BackupFiles.guard(backups)
        assertTrue(File(backups, BackupFiles.NO_MEDIA).isFile)
    }

    @Test fun aManifestCannotNameAPictureOutsideTheBackup() {
        val backups = File(root, "b")
        val s = BackupFiles.write(backups, sources(), all, automatic = true, now = 1000)
        picture(File(backups, BackupFiles.PICTURE_POOL), "pin.webp", 300)
        val outside = picture(File(root, "x"), "abc.webp", 500)
        assertEquals(outside.canonicalFile, File(File(backups, BackupFiles.PICTURE_POOL), "../../x/abc.webp").canonicalFile)
        val crafted = BackupSnapshot(s.dir, s.manifest.copy(pictureNames = listOf("../../x/abc.webp", "pin.webp", "sub/pin.webp", "..")))
        val to = File(root, "pictures")
        assertEquals(1, BackupFiles.putPictures(crafted, to))
        assertEquals(listOf("pin.webp"), to.list()!!.toList())
    }

    @Test fun anOldBackupWithoutPicturesRestoresAsBefore() {
        val s = BackupFiles.write(File(root, "b"), sources(texts + (BackupFiles.BOTTOM_THINGS to """{"setups":[{"background":{"of":"pkite"}}]}""")), all, automatic = false, now = 1000)
        assertEquals(0, s.manifest.pictures); assertFalse(File(s.dir, BackupFiles.BOTTOM_PICTURES).exists())
        val files = File(root, "other")
        val mine = picture(File(files, BackupFiles.BOTTOM_PICTURES_HOME), "pmine.webp", 700)
        assertEquals(RestoreOutcome.Restored, BackupFiles.restore(s, files, setOf(BackupCategory.Look)).outcomes[BackupCategory.Look])
        // What is on the handheld stays: a restore never takes a picture away.
        assertEquals(700L, mine.length())
        // And a manifest written before the count existed reads as none.
        assertEquals(0, Json { ignoreUnknownKeys = true }.decodeFromString<BackupManifest>("""{"created":5,"categories":["look"]}""").pictures)
    }

    @Test fun manifestHoldsCategoriesCountsAndVersion() {
        val s = BackupFiles.write(root, sources(), all, automatic = false, app = "0.2.0", now = 1_700_000_000_000)
        assertTrue(s.dir.name.matches(Regex("""\d{4}-\d\d-\d\d_\d\d-\d\d-\d\d""")))
        val m = BackupFiles.list(root).single().manifest
        assertEquals(listOf("games", "look", "layout", "systems"), m.categories)
        assertEquals("0.2.0", m.app)
        assertFalse(m.automatic)
        assertEquals(BackupCounts(games = 3, tiles = 5, folders = 2, widgets = 2, sessions = 2), m.counts)
        assertEquals(texts.keys, m.files.toSet())
        assertTrue(File(s.dir, BackupFiles.MANIFEST).isFile)
        // No temporary files left behind.
        assertTrue(root.listFiles()!!.none { it.name.startsWith(".") && it.name != BackupFiles.NO_MEDIA })
        assertTrue(s.dir.listFiles()!!.none { it.name.endsWith("tmp") })
        assertEquals("3 games · 5 tiles · 2 folders · 2 widgets · 2 days ago", BackupFiles.summary(m, m.created + 2 * 86_400_000L + 1000))
    }

    @Test fun keysAreLeftOutUnlessAsked() {
        val without = BackupFiles.write(root, sources(), all, automatic = false, now = 1000)
        val scrape = obj(File(without.dir, "scraping.json"))
        assertFalse("sgdbKey" in scrape || "ssPassword" in scrape || "ssUser" in scrape)
        assertEquals("\"eu\"", scrape["region"].toString())
        assertFalse("key" in obj(File(without.dir, "achievements.json")))
        assertFalse(BackupFiles.list(root).first().manifest.keys)

        val with = BackupFiles.write(root, sources(), all, automatic = false, withKeys = true, now = 2000)
        assertTrue("sgdbKey" in obj(File(with.dir, "scraping.json")))
        assertTrue(BackupFiles.list(root).first().manifest.keys)
    }

    @Test fun aKeyFileThatCantBeReadStaysOutUnlessKeysAreAsked() {
        // Half-written: the keys can't be taken out of it, so without "keys" it isn't copied at all.
        val broken = texts + ("scraping.json" to """{"ssUser":"u","ssPassword":"p","sgdbKey":"k"""")
        val without = BackupFiles.write(root, sources(broken), all, automatic = false, now = 1000)
        assertFalse(File(without.dir, "scraping.json").exists())
        assertFalse("scraping.json" in without.manifest.files)
        assertTrue(File(without.dir, "systems.json").isFile)

        val with = BackupFiles.write(root, sources(broken), all, automatic = false, withKeys = true, now = 2000)
        assertTrue(File(with.dir, "scraping.json").isFile)
    }

    @Test fun discordTokenIsNeverBackedUp() {
        // DiscordPresence keeps its token in noBackupFilesDir/discord.json; a backup must never pick it up.
        assertFalse("discord.json" in BackupFiles.allFiles)
    }

    @Test fun privateModePinAndOfflineStateAreNeverBackedUp() {
        // Both live in noBackupFilesDir (PrivacyPin.kt, Offline.kt): not even a backup with keys may hold them.
        val pin = io.github.zahakj.tandem.PinVault.FILE
        val offline = io.github.zahakj.tandem.Offline.FILE
        assertFalse(pin in BackupFiles.allFiles || offline in BackupFiles.allFiles)
        val s = BackupFiles.write(root, sources(texts + (pin to """{"hash":"h"}""") + (offline to """{"airplane":true}""")), all, automatic = false, withKeys = true)
        assertFalse(File(s.dir, pin).exists() || File(s.dir, offline).exists())
        assertFalse(pin in BackupFiles.list(root).single().manifest.files)
    }

    @Test fun onlyChosenCategoriesAreWritten() {
        val s = BackupFiles.write(root, sources(), setOf(BackupCategory.Look), automatic = false)
        assertEquals(setOf("settings.json", "extras.json", BackupFiles.MANIFEST), s.dir.list()!!.toSet())
        val settings = obj(File(s.dir, "settings.json"))
        // Hidden folders belong to Game data: not in a Look-only backup.
        assertFalse("hiddenFolders" in settings)
        assertTrue("look" in settings && "sort" in settings && "welcomeDone" in settings)
        assertEquals(setOf(BackupCategory.Look), BackupFiles.list(root).single().manifest.holds)

        val games = BackupFiles.write(root, sources(), setOf(BackupCategory.Games), automatic = false, now = 5000)
        val gs = obj(File(games.dir, "settings.json"))
        assertTrue("hiddenFolders" in gs)
        assertFalse("look" in gs || "sort" in gs)
    }

    @Test fun missingFilesAreSkipped() {
        val s = BackupFiles.write(root, sources() + (BackupFiles.APP_PREFS to { null }), all, automatic = false)
        assertFalse(File(s.dir, BackupFiles.APP_PREFS).exists())
        val with = BackupFiles.write(root, sources() + (BackupFiles.APP_PREFS to { "{\"a\":1}" }), all, automatic = false, now = 9000)
        assertTrue(File(with.dir, BackupFiles.APP_PREFS).isFile)
    }

    @Test fun keepsFiveAutomaticAndEveryManual() {
        val day = 86_400_000L
        repeat(7) { i -> BackupFiles.write(root, sources(), all, automatic = true, reason = "Quick look", now = 1_700_000_000_000 + i * day) }
        repeat(2) { i -> BackupFiles.write(root, sources(), all, automatic = false, now = 1_600_000_000_000 + i * day) }
        assertEquals(2, BackupFiles.prune(root))
        val left = BackupFiles.list(root)
        assertEquals(5, left.count { it.manifest.automatic })
        assertEquals(2, left.count { !it.manifest.automatic })
        // Newest first; the two oldest automatic ones went.
        assertEquals(left.map { it.manifest.created }.sortedDescending(), left.map { it.manifest.created })
        assertEquals(1_700_000_000_000 + 2 * day, left.filter { it.manifest.automatic }.minOf { it.manifest.created })
    }

    @Test fun sameSecondGetsItsOwnFolder() {
        val a = BackupFiles.write(root, sources(), all, automatic = true, now = 1000)
        val b = BackupFiles.write(root, sources(), all, automatic = false, now = 1000)
        assertTrue(a.dir != b.dir)
        assertEquals(2, BackupFiles.list(root).size)
        assertTrue(BackupFiles.delete(b))
        assertEquals(listOf(a.dir), BackupFiles.list(root).map { it.dir })
    }

    @Test fun partialFailureRestoresTheRest() {
        val s = BackupFiles.write(root, sources(), setOf(BackupCategory.Games, BackupCategory.Look, BackupCategory.Layout), automatic = false)
        File(s.dir, "library.json").writeText("{not json")
        File(files, "library.json").writeText("""{"keep":{}}""")
        File(files, "icon-grid.json").writeText("""{"order":["old"]}""")
        File(files, "systems.json").writeText("""{"launchAnimation":false}""")
        val reloaded = ArrayList<BackupCategory>()
        val r = BackupFiles.restore(s, files, all, reload = { reloaded += it })
        assertTrue(r.outcomes[BackupCategory.Games] is RestoreOutcome.Failed)
        assertEquals(RestoreOutcome.Restored, r.outcomes[BackupCategory.Look])
        assertEquals(RestoreOutcome.Restored, r.outcomes[BackupCategory.Layout])
        assertEquals(RestoreOutcome.NotInBackup, r.outcomes[BackupCategory.Systems])
        assertEquals(listOf(BackupCategory.Look, BackupCategory.Layout), reloaded)
        // The failed category wrote nothing, not even its other files.
        assertEquals("""{"keep":{}}""", File(files, "library.json").readText())
        assertFalse(File(files, "sessions.json").exists())
        assertEquals(texts["icon-grid.json"], File(files, "icon-grid.json").readText())
        assertEquals("""{"launchAnimation":false}""", File(files, "systems.json").readText())
        val msg = r.message()
        assertTrue(msg, msg.contains("Restored Look, Layout & folders") && msg.contains("Game data failed") && msg.contains("Systems & emulators not in this backup"))
    }

    @Test fun aFailedCheckStopsOnlyItsCategory() {
        val s = BackupFiles.write(root, sources(), all, automatic = false)
        val r = BackupFiles.restore(s, files, all, check = { file, _ -> require(file != "controllers.json") })
        assertTrue(r.outcomes[BackupCategory.Systems] is RestoreOutcome.Failed)
        assertEquals(3, r.restored.size)
        assertFalse(File(files, "systems.json").exists())
    }

    @Test fun restoreMergesSharedFilesAndKeepsKeysAndPrivateMode() {
        val s = BackupFiles.write(root, sources(), all, automatic = false)
        File(files, "settings.json").writeText("""{"sort":"Name","showHidden":false,"hiddenFolders":[],"autoImportDone":true}""")
        File(files, "scraping.json").writeText("""{"sgdbKey":"mine","region":"us"}""")
        File(files, "achievements.json").writeText("""{"user":"me","key":"device-key"}""")
        File(files, "home.json").writeText("""{"privateMode":true}""")
        BackupFiles.restore(s, files, setOf(BackupCategory.Look, BackupCategory.Systems, BackupCategory.Layout, BackupCategory.Games))

        val settings = obj(File(files, "settings.json"))
        assertEquals("\"Recent\"", settings["sort"].toString())
        assertTrue("look" in settings)
        // Fields of no category stay as they are on the device.
        assertEquals("true", settings["autoImportDone"].toString())
        assertFalse("welcomeDone" in settings)
        assertEquals("false", settings["showHidden"].toString())
        assertEquals(1, (settings["hiddenFolders"] as kotlinx.serialization.json.JsonArray).size)

        val scrape = obj(File(files, "scraping.json"))
        assertEquals("\"mine\"", scrape["sgdbKey"].toString())
        assertEquals("\"eu\"", scrape["region"].toString())
        assertEquals("\"device-key\"", obj(File(files, "achievements.json"))["key"].toString())
        // Private mode is never switched off by a restore.
        assertEquals("true", obj(File(files, "home.json"))["privateMode"].toString())
    }

    @Test fun onlyLookLeavesHiddenFoldersAlone() {
        val s = BackupFiles.write(root, sources(), all, automatic = false)
        File(files, "settings.json").writeText("""{"hiddenFolders":[{"system":"gb"},{"system":"nes"}]}""")
        BackupFiles.restore(s, files, setOf(BackupCategory.Look))
        val settings = obj(File(files, "settings.json"))
        assertEquals(2, (settings["hiddenFolders"] as kotlinx.serialization.json.JsonArray).size)
        assertTrue("look" in settings)
    }

    @Test fun oldSingleSlotBackupIsListedLast() {
        File(root, "library.json").writeText(texts.getValue("library.json"))
        File(root, "settings.json").writeText(texts.getValue("settings.json"))
        BackupFiles.write(root, sources(), all, automatic = false)
        val list = BackupFiles.list(root)
        assertEquals(2, list.size)
        val old = list.last()
        assertTrue(old.legacy)
        assertEquals(setOf(BackupCategory.Games, BackupCategory.Look), old.manifest.holds)
        assertEquals(3, old.manifest.counts.games)
        val r = BackupFiles.restore(old, files, all)
        assertEquals(listOf(BackupCategory.Games, BackupCategory.Look), r.restored)
        assertEquals(BackupFiles.prune(root), 0)
        assertTrue(BackupFiles.delete(old))
        assertEquals(1, BackupFiles.list(root).size)
        assertTrue(File(root, list.first().dir.name).isDirectory)
    }

    private fun setup(id: String, name: String, theme: String = "paper", saved: Long = 5) = SavedSetup(id, name, saved, look = Look(theme = theme), dock = listOf("org.app.one"))
    private fun setupsIn(dir: File): List<SavedSetup> = SetupRules.read(File(dir, SetupStore.FILE).readText()).also { assertEquals(0, it.unread) }.setups
    private fun withSetups(dir: String, text: String, now: Long = 1000) =
        BackupFiles.write(File(root, dir), sources(texts + (SetupStore.FILE to text)), all, automatic = false, now = now)

    /** A setup saved by the player is in the backup with the look, and comes back on a handheld that has none. */
    @Test fun savedSetupsComeBack() {
        val list = listOf(setup("setup-1", "Cozy"), setup("setup-2", "Night", "oled"))
        val s = withSetups("b", SetupRules.encode(list))
        assertTrue(SetupStore.FILE in s.manifest.files)
        val games = File(root, "onlygames")
        BackupFiles.restore(s, games, setOf(BackupCategory.Games)); assertFalse(File(games, SetupStore.FILE).exists())
        val files = File(root, "fresh")
        assertEquals(RestoreOutcome.Restored, BackupFiles.restore(s, files, setOf(BackupCategory.Look)).outcomes[BackupCategory.Look])
        assertEquals(list, setupsIn(files))
        assertFalse(File(BackupFiles.write(File(root, "g"), sources(texts + (SetupStore.FILE to "[]")), setOf(BackupCategory.Games), automatic = false, now = 1).dir, SetupStore.FILE).exists())
    }

    /** What the player has now stays, a different one of the same name comes beside it, and doing it again adds nothing. */
    @Test fun setupsOnTheDeviceAreNeverReplaced() {
        val now = listOf(setup("setup-1", "Cozy", "oled", saved = 9), setup("setup-3", "New"))
        files.mkdirs(); File(files, SetupStore.FILE).writeText(SetupRules.encode(now))
        val s = withSetups("b", SetupRules.encode(listOf(setup("setup-1", "Cozy"), setup("setup-2", "Night"), setup("setup-3", "New"))))
        repeat(2) {
            assertEquals(RestoreOutcome.Restored, BackupFiles.restore(s, files, setOf(BackupCategory.Look)).outcomes[BackupCategory.Look])
            assertEquals(now + setup("setup-1-2", "Cozy 2") + setup("setup-2", "Night"), setupsIn(files))
        }
    }

    @Test fun aBackupFromBeforeSetupsLeavesThemAlone() {
        val mine = SetupRules.encode(listOf(setup("setup-1", "Cozy")))
        File(files, SetupStore.FILE).writeText(mine)
        val s = BackupFiles.write(File(root, "b"), sources(), all, automatic = false, now = 1000)
        assertFalse(SetupStore.FILE in s.manifest.files)
        assertEquals(RestoreOutcome.Restored, BackupFiles.restore(s, files, setOf(BackupCategory.Look)).outcomes[BackupCategory.Look])
        assertEquals(mine, File(files, SetupStore.FILE).readText())
    }

    /** One setup this Tandem can't read stays out and is said; the others, the theme and the colors come back. */
    @Test fun oneSetupThatCantBeReadStaysOutAlone() {
        val good = SetupRules.encode(listOf(setup("setup-1", "Good"))).removeSurrounding("[", "]")
        val night = SetupRules.encode(listOf(setup("setup-2", "Night"))).removeSurrounding("[", "]")
        val mine = setup("setup-9", "Mine")
        val bad = mapOf(
            "no name" to """{"id":"x"}""", "blank" to """{"id":"x","name":" "}""", "a wrong kind" to """{"id":"x","name":"n","look":7}""", "no object" to "7",
            "a widget from a newer one" to """{"id":"x","name":"n","widgets":[{"id":"w","type":"Clock","size":"Gigantic"}]}""", "nothing" to "null",
            "long name" to """{"id":"x","name":"${"n".repeat(1001)}"}""", "long id" to """{"id":"${"x".repeat(101)}","name":"n"}""",
            "a huge dock" to """{"id":"x","name":"n","dock":[${List(1001) { "\"a\"" }.joinToString(",")}]}""",
        )
        for ((why, one) in bad) {
            File(files, SetupStore.FILE).writeText(SetupRules.encode(listOf(mine))); File(files, "settings.json").writeText("""{"look":{"theme":"mist"}}""")
            val r = BackupFiles.restore(withSetups("one", "[$good,$one,$night]"), files, setOf(BackupCategory.Look))
            assertEquals(why, RestoreOutcome.Restored, r.outcomes[BackupCategory.Look])
            assertEquals(why, 1, r.setupsUnread)
            assertEquals(why, "Restored Look · One saved setup couldn't be read", r.message())
            assertEquals(why, listOf(mine, setup("setup-1", "Good"), setup("setup-2", "Night")), setupsIn(files))
            assertTrue(why, "oled" in File(files, "settings.json").readText())
            assertFalse(why, File(files, SetupStore.FILE + SetupRules.UNREAD).exists())
        }
        val two = BackupFiles.restore(withSetups("two", "[7,$good,8,$good]"), files, setOf(BackupCategory.Look))
        assertTrue(two.message(), two.message().endsWith("2 saved setups couldn't be read"))
        assertEquals("the same one twice is one", 1, setupsIn(files).count { it.name.startsWith("Good") })
        // Without the look nothing is said about setups.
        assertEquals(0, BackupFiles.restore(withSetups("g", "[7]"), files, setOf(BackupCategory.Games)).setupsUnread)
    }

    /** The player's own file can't be read, whole or in part: it is kept beside the new one before anything is written over it. */
    @Test fun aSetupsFileThatCantBeReadIsKeptBeforeItIsWrittenOver() {
        val good = SetupRules.encode(listOf(setup("setup-1", "Good"))).removeSurrounding("[", "]")
        val f = File(files, SetupStore.FILE); val copy = File(f.path + SetupRules.UNREAD)
        val s = withSetups("b", SetupRules.encode(listOf(setup("setup-2", "Night"))))
        fun look() = BackupFiles.restore(s, files, setOf(BackupCategory.Look)).outcomes[BackupCategory.Look]
        f.writeText("[$good,{\"id\":"); assertEquals(RestoreOutcome.Restored, look())
        assertEquals("[$good,{\"id\":", copy.readText()); assertEquals(listOf("Night"), setupsIn(files).map { it.name })
        // What is readable now leaves the copy alone; another one that isn't takes its place, and there is only ever one.
        look(); assertEquals("[$good,{\"id\":", copy.readText())
        f.writeText("[$good,7]"); assertEquals(RestoreOutcome.Restored, look())
        assertEquals("[$good,7]", copy.readText()); assertEquals(listOf("Good", "Night"), setupsIn(files).map { it.name })
        assertEquals(1, files.list()!!.count { it.startsWith(SetupStore.FILE + ".") })
        // Nothing in it is nothing to keep.
        for (empty in listOf("", " \n", "\u0000\u0000")) { f.writeText(empty); look() }
        assertEquals("[$good,7]", copy.readText())
        // It can't be kept: nothing is written over.
        copy.delete(); File(copy, "held").mkdirs(); f.writeText("[$good,7]")
        assertTrue(look() is RestoreOutcome.Failed); assertEquals("[$good,7]", f.readText())
        copy.deleteRecursively()
        // Larger than Tandem ever writes: moved, not copied.
        f.writeText("{" + " ".repeat(SetupRules.BYTES.toInt())); SetupRules.keepUnread(f)
        assertFalse(f.exists()); assertTrue(copy.length() > SetupRules.BYTES)
    }

    /** No list at all: the player's setups and look stay as they were, the other parts go on. */
    @Test fun aBadSetupsFileIsRefusedWhole() {
        val good = SetupRules.encode(listOf(setup("setup-1", "Good"))).removeSurrounding("[", "]")
        val mine = SetupRules.encode(listOf(setup("setup-9", "Mine")))
        File(files, SetupStore.FILE).writeText(mine); File(files, "settings.json").writeText("""{"look":{"theme":"mist"}}""")
        val bad = mapOf(
            "cut" to "[$good,{", "empty" to "", "an object" to good, "nested" to "[".repeat(100_000),
            "many" to (0..SetupRules.MOST).joinToString(",", "[", "]") { """{"id":"i$it","name":"n"}""" },
            "large" to "[$good" + " ".repeat(SetupRules.BYTES.toInt()) + "]",
        )
        for ((why, text) in bad) {
            val r = BackupFiles.restore(withSetups("bad", text), files, setOf(BackupCategory.Look, BackupCategory.Systems))
            assertTrue(why, r.outcomes[BackupCategory.Look] is RestoreOutcome.Failed)
            assertEquals(why, "couldn't read setups.json", r.failed[BackupCategory.Look])
            assertEquals(why, RestoreOutcome.Restored, r.outcomes[BackupCategory.Systems])
            assertEquals(why, mine, File(files, SetupStore.FILE).readText())
            assertEquals(why, """{"look":{"theme":"mist"}}""", File(files, "settings.json").readText())
        }
    }

    @Test fun agoReadsNaturally() {
        val now = 10L * 86_400_000L
        assertEquals("just now", BackupFiles.ago(now - 10_000, now))
        assertEquals("5 minutes ago", BackupFiles.ago(now - 5 * 60_000, now))
        assertEquals("an hour ago", BackupFiles.ago(now - 61 * 60_000, now))
        assertEquals("yesterday", BackupFiles.ago(now - 30 * 3_600_000L, now))
        assertEquals("3 days ago", BackupFiles.ago(now - 3 * 86_400_000L, now))
    }

    @Test fun thoseBeforeSomethingSharedPushNoOtherOut() {
        val day = 86_400_000L
        repeat(5) { i -> BackupFiles.write(root, sources(), all, automatic = true, reason = "Quick look", now = 1_700_000_000_000 + i * day) }
        repeat(9) { i -> BackupFiles.write(root, sources(), all, automatic = true, reason = if (i % 2 == 0) "Bottom screen" else "Shared look", now = 1_710_000_000_000 + i * day); BackupFiles.prune(root) }
        val left = BackupFiles.list(root).map { it.manifest }
        assertEquals(5, left.count { it.reason == "Quick look" })
        // And the newest of their own.
        assertEquals((6..8).map { 1_710_000_000_000 + it * day }.reversed(), left.filter { it.reason in BackupFiles.SHARED }.map { it.created })
    }
}
