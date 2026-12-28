package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Corner hints was a setting of its own up to 0.16.2: what was written with it still says where the hints stand, all the rest in place. */
class GoneSettingTest {
    @get:Rule val tmp = TemporaryFolder()

    private val gone = "\"cornerHints\":true,"
    private fun settings(extra: String) = """{"sort":"Recent","showTitles":true,"look":{"theme":"oled",$extra"homeLayout":"shelves","dockCount":7,"corner":22.0},"hiddenFolders":[{"system":"snes","folder":"RPG"}],"welcomeDone":true}"""

    private fun read(text: String): Settings = Store.readSettings(File(tmp.newFolder(), "settings.json").apply { writeText(text) }).first

    private fun whole(s: Settings) {
        assertEquals("oled", s.look.theme); assertEquals("shelves", s.look.homeLayout); assertEquals(7, s.look.dockCount)
        assertEquals(SortOrder.Recent, s.sort); assertTrue(s.showTitles); assertEquals(1, s.hiddenFolders.size)
    }

    @Test fun theSettingsFile() {
        val s = read(settings(gone))
        whole(s); assertTrue(s.welcomeDone)
        assertEquals(read(settings("")).let { it.copy(look = it.look.copy(cornerHints = true)) }, s)
    }

    /** Button hints: icons for whoever never touched the setting, and words stay with whoever chose them (only what was changed is written down). */
    @Test fun buttonHintsStayAsTheyWere() {
        assertEquals("icons", Settings().look.hintStyle)
        assertEquals("icons", read(settings("")).look.hintStyle)
        assertEquals("icons", read(settings(gone)).look.hintStyle)
        val words = read(settings("\"hintStyle\":\"words\","))
        assertEquals("words", words.look.hintStyle); whole(words)
        assertEquals("written again and read, still words", "words", read(Store.json.encodeToString(Settings.serializer(), words)).look.hintStyle)
        assertEquals("words", SetupRules.decode("""[{"id":"a","name":"Mine","saved":5,"look":{"hintStyle":"words"}}]""")[0].look.hintStyle)
    }

    /** Where the hints stand: a choice counts, and before there was one the layout and the older settings say it. */
    @Test fun wherePlacesComeFrom() {
        val never = read(settings("")).look
        assertEquals(null, never.hintsAt); assertEquals(null, never.zoomHintAt)
        assertEquals("top", HintsAt.hints(null, withHome = true, homeBelow = false)); assertEquals("bottom", HintsAt.hints(null, withHome = false, homeBelow = false))
        // The home on the lower screen: its own hints are there with it.
        assertEquals("bottom", HintsAt.hints(null, withHome = true, homeBelow = true)); assertEquals("top", HintsAt.hints(null, withHome = false, homeBelow = true))
        for (v in listOf("top", "bottom", "off")) { assertEquals(v, HintsAt.hints(v, withHome = false, homeBelow = true)); assertEquals(v, HintsAt.zoom(v, shown = false)) }
        assertEquals("a place Tandem doesn't know", "top", HintsAt.hints("side", withHome = true, homeBelow = false))
        assertEquals("bottom", HintsAt.zoom(null, never.zoomHint))
        val hidden = read(settings("\"zoomHint\":false,")).look
        assertEquals("off", HintsAt.zoom(hidden.zoomHintAt, hidden.zoomHint))
    }

    @Test fun aBackup() {
        val s = BackupFiles.write(tmp.newFolder("backups"), mapOf("settings.json" to { settings(gone) }), setOf(BackupCategory.Games, BackupCategory.Look), automatic = false, now = 1000)
        val files = tmp.newFolder("files")
        val done = BackupFiles.restore(s, files, setOf(BackupCategory.Games, BackupCategory.Look), check = { _, text -> read(text) })
        assertEquals(RestoreOutcome.Restored, done.outcomes[BackupCategory.Look])
        whole(read(File(files, "settings.json").readText()))
    }

    @Test fun savedSetups() {
        fun list(extra: String) = SetupRules.decode("""[{"id":"a","name":"Mine","saved":5,"look":{"theme":"oled",$extra"dockCount":7}},{"id":"b","name":"Other"}]""")
        assertEquals(listOf("Mine", "Other"), list(gone).map { it.name })
        assertEquals(7, list(gone)[0].look.dockCount)
        assertEquals(list("").map { it.look.copy(cornerHints = it.name == "Mine") }, list(gone).map { it.look })
    }

    @Test fun aSharedLook() {
        fun look(extra: String): SharedLook {
            val out = ByteArrayOutputStream()
            ZipOutputStream(out).use { z ->
                for ((name, text) in listOf(LookFile.MANIFEST to """{"format":"${LookFile.FORMAT}","version":1,"name":"Mint","parts":["layout"],"look":{"corner":22.0,$extra"homeLayout":"shelves"}}""", "theme.json" to """{"name":"Mint","base":"pastel-night"}""")) {
                    z.putNextEntry(ZipEntry(name)); z.write(text.toByteArray()); z.closeEntry()
                }
            }
            return LookFile.read(ByteArrayInputStream(out.toByteArray()), tmp.newFolder()).manifest.look
        }
        assertEquals("shelves", look(gone).homeLayout); assertEquals(22f, look(gone).corner)
        assertEquals(look(""), look(gone))
    }
}
