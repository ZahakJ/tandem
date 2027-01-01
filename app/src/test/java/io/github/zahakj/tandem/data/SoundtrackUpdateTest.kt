package io.github.zahakj.tandem.data

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Cloud is the music of a new setup only: a Tandem that was there before goes on playing what it played. */
class SoundtrackUpdateTest {
    @get:Rule val tmp = TemporaryFolder()

    /** Reads [dir]'s settings as a start of Tandem does, writing them back when it would. */
    private fun start(dir: File): Settings {
        val file = File(dir, "settings.json")
        val (s, write) = Store.readSettings(file)
        if (write) file.writeText(Store.json.encodeToString(s))
        return s
    }

    private fun stored(dir: File) = File(dir, "settings.json").readText()

    @Test fun aNewSetupStartsWithCloud() {
        val dir = tmp.newFolder()
        val s = start(dir)
        assertEquals("cloud", s.look.soundtrackId)
        assertNull(s.look.soundtrack)
        assertFalse(s.welcomeDone)
        // It is written at once, so closing Tandem before any setting changes doesn't make it an older setup.
        assertTrue(stored(dir).contains("\"calmDefault\":true"))
        File(dir, "library.json").writeText("{}")
        assertEquals("cloud", start(dir).look.soundtrackId)
        assertEquals("cloud", start(dir).look.soundtrackId)
    }

    @Test fun whoeverNeverChoseKeepsPlazaAndItIsWrittenDown() {
        // Settings as 0.14 and 0.15 wrote them: no soundtrack named, since Plaza was what none meant.
        for (old in listOf("""{"welcomeDone":true}""", """{"welcomeDone":true,"look":{"music":true,"musicVolume":0.3}}""", """{"look":{"myMusic":false}}""")) {
            val dir = tmp.newFolder()
            File(dir, "settings.json").writeText(old)
            val s = start(dir)
            assertEquals("plaza", s.look.soundtrack)
            assertEquals("plaza", s.look.soundtrackId)
            assertFalse(s.look.soundtrackPicked)
            assertTrue(stored(dir), stored(dir).contains("\"soundtrack\":\"plaza\""))
            // Nothing else of theirs changed, and the next starts change nothing more.
            assertEquals(Store.json.decodeFromString<Settings>(old).look.copy(soundtrack = "plaza"), s.look)
            val text = stored(dir)
            assertEquals(s, start(dir))
            assertEquals(text, stored(dir))
            assertFalse(Store.readSettings(File(dir, "settings.json")).second)
        }
    }

    @Test fun aChosenSoundtrackStays() {
        for (id in listOf("plaza", "terrace")) for (picked in listOf(true, false)) {
            val dir = tmp.newFolder()
            File(dir, "settings.json").writeText(Store.json.encodeToString(Settings(welcomeDone = true, look = Look(soundtrack = id, soundtrackPicked = picked))).also {
                assertFalse(it.contains("calmDefault"))
            })
            val s = start(dir)
            assertEquals(id, s.look.soundtrackId)
            assertEquals(picked, s.look.soundtrackPicked)
            assertEquals(id, start(dir).look.soundtrackId)
        }
    }

    /** Lagoon was taken out: whoever had it goes on with Shore, from settings of any age, and it is written down once. */
    @Test fun lagoonGoesOnAsShore() {
        for (calm in listOf("", ""","calmDefault":true""")) for (picked in listOf(true, false)) for (music in listOf(true, false)) {
            val dir = tmp.newFolder()
            val old = """{"welcomeDone":true,"look":{"soundtrack":"lagoon","soundtrackPicked":$picked,"music":$music,"musicVolume":0.3}$calm}"""
            File(dir, "settings.json").writeText(old)
            val s = start(dir)
            // Nothing else of theirs changed: music that was on is on, as loud as it was.
            assertEquals(Store.json.decodeFromString<Settings>(old).look.copy(soundtrack = "shore"), s.look)
            assertEquals("shore", s.look.soundtrackId)
            assertEquals(music, s.look.music)
            assertTrue(stored(dir), "\"soundtrack\":\"shore\"" in stored(dir) && "lagoon" !in stored(dir))
            assertFalse(Store.readSettings(File(dir, "settings.json")).second)
            assertEquals(s, start(dir))
        }
    }

    /** A backup from before brings Shore back too, over whatever was chosen since. */
    @Test fun aBackupThatNamesLagoonBringsShore() {
        val files = tmp.newFolder()
        File(files, "settings.json").writeText("""{"welcomeDone":true,"calmDefault":true,"look":{"soundtrack":"plaza"}}""")
        val b = BackupFiles.write(tmp.newFolder(), mapOf("settings.json" to { """{"look":{"soundtrack":"lagoon","soundtrackPicked":true}}""" }), setOf(BackupCategory.Look), automatic = false)
        BackupFiles.restore(b, files, setOf(BackupCategory.Look))
        val s = start(files)
        assertEquals("shore", s.look.soundtrack)
        assertTrue(s.look.soundtrackPicked && s.look.music)
    }

    /** A saved setup keeps the sound of now, so one that names Lagoon leaves Shore playing. */
    @Test fun aSavedSetupThatNamesLagoonLeavesTheMusicAlone() {
        val setup = SetupRules.decode("""[{"id":"a","name":"Dusk","look":{"theme":"paper","soundtrack":"lagoon","soundtrackPicked":true}}]""").single()
        val now = Settings(look = Look(soundtrack = "shore", soundtrackPicked = true), calmDefault = true)
        val s = SetupRules.restore(setup, now, HomeSettings(), WidgetConfig()).first
        assertEquals("paper", s.look.theme)
        assertEquals("shore", s.look.soundtrackId)
        assertEquals("shore", setup.look.soundtrackId)
    }

    /** The music app, left on Lagoon, carries on with Shore. */
    @Test fun theMusicAppCarriesOnWithShore() {
        assertEquals("shore", MusicPrefs(place = MusicPlace("own", own = "lagoon", ms = 5)).within().place!!.own)
        assertEquals(MusicPlace("own", own = "lamp"), MusicPrefs(place = MusicPlace("own", own = "lamp")).within().place)
        assertNull(MusicPrefs().within().place)
    }

    /** Calm and Meadow Tales went long ago and played as Plaza since: that is what such a setup heard. */
    @Test fun aSoundtrackGoneLongAgoWasPlaza() {
        for (id in listOf("calm", "meadow", "something-else")) {
            val dir = tmp.newFolder()
            File(dir, "settings.json").writeText("""{"welcomeDone":true,"look":{"soundtrack":"$id","soundtrackPicked":true}}""")
            val s = start(dir)
            assertEquals("plaza", s.look.soundtrack)
            assertFalse(s.look.soundtrackPicked)
        }
    }

    @Test fun settingsThatCannotBeReadAreNoNewSetup() {
        // Missing, with other data of Tandem's beside it: Plaza, as before, and nothing is written over.
        val dir = tmp.newFolder()
        File(dir, "icon-grid.json").writeText("{}")
        val (s, write) = Store.readSettings(File(dir, "settings.json"))
        assertEquals("plaza", s.look.soundtrack)
        assertTrue(s.welcomeDone)
        assertFalse(write)
        // Broken: the same, and the broken file is not replaced.
        val broken = tmp.newFolder()
        File(broken, "settings.json").writeText("\u0000garbage")
        val (b, writeBroken) = Store.readSettings(File(broken, "settings.json"))
        assertEquals("plaza", b.look.soundtrack)
        assertFalse(writeBroken)
    }

    @Test fun onceUpdatedCloudCanBeChosenAndNoChoiceMeansCloud() {
        val dir = tmp.newFolder()
        File(dir, "settings.json").writeText("""{"welcomeDone":true}""")
        val s = start(dir)
        // They pick Cloud, Lamp or Shore: it stays over the next starts.
        for (id in listOf("cloud", "lamp", "shore")) {
            File(dir, "settings.json").writeText(Store.json.encodeToString(s.copy(look = s.look.copy(soundtrack = id, soundtrackPicked = true))))
            assertEquals(id, start(dir).look.soundtrackId)
        }
        // After the update, an id Tandem doesn't know is forgotten and reads as the default.
        val unknown = Store.keepSoundtrack(s.copy(look = s.look.copy(soundtrack = "window", soundtrackPicked = true)))
        assertNull(unknown.look.soundtrack)
        assertFalse(unknown.look.soundtrackPicked)
        assertEquals("cloud", unknown.look.soundtrackId)
    }
}
