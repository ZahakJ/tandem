package io.github.zahakj.tandem.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platforms
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CyclicBarrier
import kotlin.concurrent.thread

/**
 * Android starts Tandem without its activity: a download goes on by itself after Tandem was closed for its memory.
 * What such a start saves must never cost the player what was kept, however it falls together with the home opening.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StoresFirstTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val dir: File = ctx.filesDir
    private val thrown = java.util.Collections.synchronizedList(ArrayList<Throwable>())
    private var before: Thread.UncaughtExceptionHandler? = null

    private val library = (0 until 400).associate { i ->
        "snes/Made up $i.sfc" to GameMeta(title = "Made up $i", favorite = i % 7 == 0, playCount = i, playSeconds = i * 60L, description = "A game that is not there. ".repeat(12), firstSeen = 1_700_000_000_000L + i)
    }

    /** The process as Android starts it: nothing read yet. */
    private fun closed() {
        fun forget(of: Any, vararg fields: String) = fields.forEach { n -> of.javaClass.getDeclaredField(n).apply { isAccessible = true; set(of, null) } }
        forget(Store, "metaFile", "settingsFile"); forget(HomeStore, "dir"); forget(ExtrasStore, "dir")
        Store.javaClass.getDeclaredMethod("put", Map::class.java, Collection::class.java).apply { isAccessible = true }.invoke(Store, emptyMap<String, GameMeta>(), null)
        Store.javaClass.getDeclaredMethod("setAllSettings", Settings::class.java).apply { isAccessible = true }.invoke(Store, Settings())
        HomeStore.javaClass.getDeclaredMethod("setSettings", HomeSettings::class.java).apply { isAccessible = true }.invoke(HomeStore, HomeSettings())
        HomeStore.javaClass.getDeclaredMethod("setSessions", List::class.java).apply { isAccessible = true }.invoke(HomeStore, emptyList<PlaySession>())
        ExtrasStore.javaClass.getDeclaredMethod("setNotes", JournalNotes::class.java).apply { isAccessible = true }.invoke(ExtrasStore, JournalNotes())
    }

    private fun onDisk(): Map<String, GameMeta> = SafeJson.read(File(dir, "library.json"), Store.json) { emptyMap() }

    private fun atOnce(vararg what: () -> Unit) {
        val start = CyclicBarrier(what.size)
        what.map { w -> thread { runCatching { start.await(); w() }.onFailure { thrown += it } } }.forEach { it.join() }
    }

    @Before fun listen() {
        before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> thrown += e }
        dir.mkdirs()
        Store.init(ctx); HomeStore.init(ctx); ExtrasStore.init(ctx); Store.flush(); HomeStore.flush()
        File(dir, "library.json").writeText(Store.json.encodeToString(library))
        File(dir, "settings.json").writeText("""{"autoImportDone":true,"welcomeDone":true,"showHidden":true,"calmDefault":true}""")
    }

    @After fun quiet() {
        Store.flush(); HomeStore.flush()
        for (n in listOf("library.json", "library.json.before", "settings.json", "home.json", "sessions.json", "journal.json")) File(dir, n).delete()
        Thread.setDefaultUncaughtExceptionHandler(before)
    }

    /** What a game that has landed does, in a process with nothing but the service: its folder is read, and its record begins. */
    @Test fun aGameLandsWithTandemClosed() {
        val f = File(Library.romsDir, "snes/Paper Lantern.sfc").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(2048)) }
        try {
            closed()
            Library.scan(Platforms.load(ctx))
            Store.updateSettings { it.copy(checkUpdates = false) }
            Store.flush()
            // And then Tandem is opened.
            Store.init(ctx); Store.flush()
            assertEquals("nothing may crash", emptyList<Throwable>(), thrown.toList())
            assertTrue("the new game is known", onDisk().getValue("snes/Paper Lantern.sfc").firstSeen > 0)
            assertEquals("every game is as it was", library, onDisk().filterKeys { it in library })
            assertEquals(library, Store.meta.filterKeys { it in library })
            val s = SafeJson.read(File(dir, "settings.json"), Store.json) { Settings() }
            assertTrue("the settings are the player's", s.showHidden && s.welcomeDone && s.autoImportDone && !s.checkUpdates)
        } finally { f.delete() }
    }

    /** The same while the home opens: over and over, since it is a matter of moments. */
    @Test fun aGameLandsWhileTandemOpens() {
        repeat(60) { round ->
            closed()
            File(dir, "library.json").writeText(Store.json.encodeToString(library))
            atOnce({ Store.init(ctx) }, { Thread.sleep(0, (round * 60_000) % 999_999); Store.update("snes/New.sfc") { it.copy(box = "/new.png") } })
            Store.flush()
            assertEquals("round $round: every game is as it was", library, onDisk().filterKeys { it in library })
            assertEquals("round $round: the new one is there", "/new.png", onDisk()["snes/New.sfc"]?.box)
        }
        assertEquals(emptyList<Throwable>(), thrown.toList())
    }

    /** Two threads begin at once, as the pause in sleep and the home may: the second one waits for what the first reads. */
    @Test fun theSecondOneWaitsForWhatIsRead() {
        val sessions = (0 until 3000).map { PlaySession("snes/Made up ${it % 400}.sfc", 1_700_000_000_000L + it * 7_200_000L, 1800) }
        val notes = JournalNotes(sessions = sessions.associate { "${it.k}@${it.s}" to "Found the lighthouse." })
        repeat(40) { round ->
            closed()
            File(dir, "sessions.json").writeText(Store.json.encodeToString(sessions))
            File(dir, "home.json").writeText("""{"privateMode":true,"saver":"aurora"}""")
            File(dir, "journal.json").writeText(Store.json.encodeToString(notes))
            atOnce({ HomeStore.init(ctx) }, { HomeStore.init(ctx); HomeStore.updateSettings { it.copy(showDock = false) }; HomeStore.addSession("snes/New.sfc", 1_800_000_000_000L, 60) })
            atOnce({ ExtrasStore.init(ctx) }, { ExtrasStore.init(ctx); ExtrasStore.updateNotes { n -> n.copy(sessions = n.sessions + ("new" to "x")) } })
            HomeStore.flush()
            val h = SafeJson.read(File(dir, "home.json"), Store.json) { HomeSettings() }
            assertTrue("round $round: private mode and the screensaver stay", h.privateMode && h.saver == "aurora" && !h.showDock)
            assertEquals("round $round", sessions.size + 1, SafeJson.read<List<PlaySession>>(File(dir, "sessions.json"), Store.json) { emptyList() }.size)
            assertEquals("round $round", notes.sessions.size + 1, ExtrasStore.notes.sessions.size)
        }
    }

    @Test fun aNearlyEmptyLibraryKeepsTheFullOneBesideIt() {
        closed(); Store.init(ctx)
        Store.updateAll(mapOf("snes/New.sfc" to { m: GameMeta -> m.copy(favorite = true) }))
        Store.flush()
        val kept = File(dir, "library.json.before")
        assertTrue("an ordinary change keeps nothing", !kept.exists())
        // Whatever empties it in memory, the next save would write that.
        Store.javaClass.getDeclaredMethod("put", Map::class.java, Collection::class.java).apply { isAccessible = true }.invoke(Store, emptyMap<String, GameMeta>(), null)
        Store.update("snes/New.sfc") { it.copy(favorite = false) }; Store.flush()
        assertTrue(kept.isFile)
        assertTrue(SafeJson.read<Map<String, GameMeta>>(kept, Store.json) { emptyMap() }.keys.containsAll(library.keys))
        // A scan that puts discs together takes one away too: that is not the player.
        Store.remove("snes/New.sfc"); Store.reload(); Store.flush()
        assertTrue(kept.isFile)
        // The player deletes a game (DeleteGame): nothing of what was stays behind.
        Store.forgetKept(); Store.flush()
        assertTrue("no copy after deleting", !kept.exists())
    }

    /** One that can't be read is set aside whole before anything is written in its place. */
    @Test fun aLibraryThatCannotBeReadIsSetAside() {
        val bad = "not a library at all ".repeat(400)
        closed()
        File(dir, "library.json").writeText(bad)
        Store.update("snes/New.sfc") { it.copy(favorite = true) }; Store.flush()
        val aside = dir.listFiles().orEmpty().filter { it.name.startsWith("library.json.broken-") }
        assertEquals(listOf(bad), aside.map { it.readText() })
        aside.forEach { it.delete() }
        assertEquals(setOf("snes/New.sfc"), onDisk().keys)
    }

    /** A library.json nobody can make sense of, on storage where [with] fails; what was set aside is looked at by the test. */
    private fun unreadable(with: () -> Unit, test: (bad: String, aside: () -> List<String>) -> Unit) {
        val bad = "not a library at all ".repeat(400)
        val write = SafeJson.write; val move = SafeJson.move
        fun files() = dir.listFiles().orEmpty().filter { it.name.startsWith("library.json.broken-") }.sortedBy { it.name }
        closed()
        File(dir, "library.json").writeText(bad)
        File(dir, "library.json.broken-1").writeText("an earlier one")
        try { with(); test(bad) { files().map { it.readText() } } } finally { SafeJson.write = write; SafeJson.move = move; files().forEach { it.delete() } }
    }

    private val full: (File, ByteArray) -> Unit = { f, b -> f.writeBytes(b.copyOf(100)); throw java.io.IOException("No space left on device") }

    @Test fun whatCannotBeCopiedIsMovedAside() = unreadable({ SafeJson.write = full }) { bad, aside ->
        Store.update("snes/New.sfc") { it.copy(favorite = true) }; Store.flush()
        assertEquals(listOf("an earlier one", bad), aside())
        assertEquals(setOf("snes/New.sfc"), onDisk().keys)
        assertFalse(Store.held)
        closed()
        Store.init(ctx)
        assertTrue("the next start has it", Store.get("snes/New.sfc").favorite)
        Store.update("snes/Other.sfc") { it.copy(favorite = true) }; Store.flush()
        assertEquals("once", listOf("an earlier one", bad), aside())
        assertEquals(setOf("snes/New.sfc", "snes/Other.sfc"), onDisk().keys)
    }

    @Test fun whatCannotEvenBeMovedIsLeftAndSaid() = unreadable({ SafeJson.write = full; SafeJson.move = { _, _ -> false } }) { bad, aside ->
        Store.update("snes/New.sfc") { it.copy(favorite = true) }; Store.flush()
        assertEquals(bad, File(dir, "library.json").readText())
        assertEquals(listOf("an earlier one"), aside())
        assertTrue("shown all the same", Store.get("snes/New.sfc").favorite)
        assertTrue("and said", Store.held)
        closed()
        Store.init(ctx)
        assertFalse(Store.held)
        Store.update("snes/Later.sfc") { it.copy(favorite = true) }; Store.flush()
        assertTrue("the next start says it too", Store.held)
        assertEquals(bad, File(dir, "library.json").readText())
        SafeJson.move = { from, to -> from.renameTo(to) }
        Store.update("snes/Other.sfc") { it.copy(favorite = true) }; Store.flush()
        assertFalse(Store.held)
        assertEquals(listOf("an earlier one", bad), aside())
        assertEquals(setOf("snes/Later.sfc", "snes/Other.sfc"), onDisk().keys)
    }

    /** A download that has just landed asks for a scan: it reads what is kept before it looks at anything. */
    @Test fun aScanAskedForByTheServiceReadsFirst() {
        closed()
        Stores.javaClass.getDeclaredField("read").apply { isAccessible = true; setBoolean(Stores, false) }
        assertTrue(Store.meta.isEmpty())
        val job = io.github.zahakj.tandem.ui.LibraryScan.request(ctx, announce = false, onlyIfChanged = true)!!
        val until = System.currentTimeMillis() + 20_000
        while (!job.isCompleted && System.currentTimeMillis() < until) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            Thread.sleep(5)
        }
        assertTrue("the scan ended", job.isCompleted)
        Store.flush()
        assertTrue("the player's settings, not a first start's", Store.settings.autoImportDone && Store.settings.showHidden)
        assertEquals(library, Store.meta.filterKeys { it in library })
        assertEquals(library, onDisk().filterKeys { it in library })
        assertEquals(emptyList<Throwable>(), thrown.toList())
    }

    /** With nowhere to read from yet, a change shows at once, is written nowhere, and is made once on what is read. */
    @Test fun aChangeBeforeThereIsAPlaceIsMadeOnce() {
        val app = Stores.app
        Stores.app = null
        try {
            closed()
            Store.update("snes/Made up 7.sfc") { it.copy(playCount = it.playCount + 1) }
            Store.remove("snes/Made up 8.sfc")
            Store.updateSettings { it.copy(checkUpdates = false) }
            Store.flush()
            assertEquals("seen at once", 1, Store.get("snes/Made up 7.sfc").playCount)
            assertEquals("nothing is written", library, onDisk())
            Store.init(ctx); Store.flush()
            assertEquals("once, on what was kept", 8, Store.get("snes/Made up 7.sfc").playCount)
            assertEquals(library - "snes/Made up 7.sfc" - "snes/Made up 8.sfc", onDisk() - "snes/Made up 7.sfc")
            assertTrue(Store.settings.showHidden && !Store.settings.checkUpdates)
        } finally { Stores.app = app }
    }
}
