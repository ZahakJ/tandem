package io.github.zahakj.tandem

import io.github.zahakj.tandem.saves.Content
import io.github.zahakj.tandem.saves.GameSave
import io.github.zahakj.tandem.saves.Hashes
import io.github.zahakj.tandem.saves.KeptShell
import io.github.zahakj.tandem.saves.LocalSave
import io.github.zahakj.tandem.saves.PlainStore
import io.github.zahakj.tandem.saves.SaveFile
import io.github.zahakj.tandem.saves.SavePart
import io.github.zahakj.tandem.saves.Snapshot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/**
 * A debug build leaves the handheld's real files alone (TestGuard, src/debug), a release changes them as it is told.
 * The app's own code is asked, on real files; run it for both: testDebugUnitTest and testReleaseUnitTest.
 */
class RealFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    private val debug = BuildConfig.BUILD_TYPE == "debug"
    private val guard: Class<*>? = runCatching { Class.forName("io.github.zahakj.tandem.TestGuard") }.getOrNull()
    private val storage: File by lazy { tmp.newFolder("storage").canonicalFile }

    private fun stand(path: String?) { guard?.getDeclaredField("standIn")?.apply { isAccessible = true }?.set(null, path) }
    @Before fun begin() = stand(storage.path)
    @After fun end() = stand(null)

    private fun file(path: String, text: String = "real") = File(storage, path).apply { parentFile!!.mkdirs(); writeText(text) }

    /** The player's own files and other apps': a debug build may not touch them. */
    private val real = listOf("ROMs/gba", "Android/data/org.other.app/files", "Android/data/${BuildConfig.APPLICATION_ID}2")
    /** The app's own folder and the one for tests: every build may. */
    private val free = listOf("Android/data/${BuildConfig.APPLICATION_ID}/files", "Android/media/${BuildConfig.APPLICATION_ID}", "TandemTest/ROMs/gba")

    /** [act] on a file in each folder, and whether [done]: everywhere in a release, only in the free ones in a debug build. */
    private fun everywhere(act: (File) -> Unit, done: (File) -> Boolean) {
        for (at in real + free) {
            val f = file("$at/game.gba")
            try { act(f) } catch (e: IOException) { assertTrue("$at: $e", debug && at in real) }
            assertEquals(at, !(debug && at in real), done(f))
        }
    }

    @Test fun onlyADebugBuildHasTheGuard() = assertEquals(debug, guard != null)

    @Test fun aGame() = everywhere({ DeletePlanner.delete(listOf(DeleteFile(it, 4)), listOf(storage)) }, { !it.exists() })

    @Test fun aFolder() = everywhere({ DeletePlanner.delete(listOf(DeleteFile(it.parentFile!!, 4, true)), listOf(storage)) }, { !it.parentFile!!.exists() })

    @Test fun aSave() {
        everywhere({ PlainStore().delete(it.path) }, { !it.exists() })
        everywhere({ PlainStore().write(it.path, "new".byteInputStream()) }, { it.readText() == "new" })
        everywhere({ PlainStore().rename(it.path, it.path + ".moved") }, { !it.exists() && File(it.path + ".moved").delete() })
        everywhere({ f -> val new = File("${f.path}.new").apply { writeText("new") }; PlainStore().swap(new.path, f.path) }, { it.readText() == "new" })
    }

    /** What is written into a shell that already runs, as at saves with root. */
    @Test fun aRunningShell() {
        val script = file("TandemTest/save-store.sh", "shift\nrm -rf \"$1\"\necho ok\n")
        val sh = KeptShell(script.path) { ProcessBuilder("sh").start() }
        sh.use { everywhere({ f -> sh.ask(listOf("delete", f.path)) }, { !it.exists() }) }
    }

    /** A file that wasn't there is made in every build: a picture of the game, a download. */
    @Test fun aNewFile() {
        val f = File(storage, "ROMs/gba/new.sav")
        PlainStore().write(f.path, "a".byteInputStream())
        PlainStore().write(f.path, "b".byteInputStream())
        assertEquals("b", f.readText())
        PlainStore().delete(f.path)
        assertTrue(!f.exists())
    }

    /**
     * The player's own Tandem finishes a swap it finds begun, so a test app may leave none: also where the save in place
     * is in the backups already and nothing stops it before the journal.
     */
    @Test fun aSaveBroughtInFromAnotherDevice() {
        fun content(text: String) = Content(Snapshot("test.plain", listOf(SaveFile("sav", text.length.toLong(), Hashes.of(text.byteInputStream()).first))), 0) { text.byteInputStream() }
        for (at in listOf("ROMs", "TandemTest/ROMs")) {
            val sav = file("$at/gba/game.srm", "old")
            var n = 0
            fun save() = LocalSave(PlainStore(), GameSave("game", "test.plain", listOf(SavePart("sav", sav.path, false)), "$storage/$at/tandem/saves/game/app")) { Hashes.sha("${n++}").take(16) }
            fun put(text: String) = save().let { it.install(content(text), it.read()!!.snapshot.hash) }
            // As the player's own Tandem did before: both saves are in the backups, "old" is in place.
            stand(null); assertTrue(put("new")); assertTrue(put("old")); assertTrue(put("new")); assertTrue(put("old")); stand(storage.path)
            val stays = debug && at == "ROMs"
            assertEquals(at, !stays, try { put("new") } catch (e: IOException) { false })
            assertEquals(at, if (stays) "old" else "new", sav.readText())
            // Their Tandem comes next.
            stand(null)
            assertTrue(at, !save().swapping())
            save().recover()
            assertEquals(at, if (stays) "old" else "new", sav.readText())
        }
    }

    /** What isn't on the handheld's storage at all, as in the other tests. */
    @Test fun elsewhere() {
        val f = File(tmp.newFolder("elsewhere"), "x").apply { writeText("x") }
        PlainStore().delete(f.path)
        assertTrue(!f.exists())
    }
}
