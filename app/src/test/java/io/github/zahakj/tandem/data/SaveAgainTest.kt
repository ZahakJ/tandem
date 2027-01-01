package io.github.zahakj.tandem.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/** A save that meets a full storage is made again by itself, and never ends the app or costs the file that was there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SaveAgainTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val dir: File = ctx.filesDir
    private val thrown = java.util.Collections.synchronizedList(ArrayList<Throwable>())
    private var before: Thread.UncaughtExceptionHandler? = null

    /** The next write beside [name] finds the storage full, as /dev/full says it; the one after it finds room. */
    private fun fullOnce(name: String) {
        val at = File(dir, "$name.tmp").apply { delete() }
        Files.createSymbolicLink(at.toPath(), File("/dev/full").toPath())
    }

    private fun until(what: String, ms: Long = 8_000, ok: () -> Boolean) {
        val end = System.nanoTime() + ms * 1_000_000
        while (!ok()) { assertTrue(what, System.nanoTime() < end); Thread.sleep(20) }
    }

    @Before fun listen() {
        before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> thrown += e }
        dir.mkdirs()
        // Every test has a folder of its own; the stores would go on with the one of the test before.
        fun forget(of: Any, vararg fields: String) = fields.forEach { n -> of.javaClass.getDeclaredField(n).apply { isAccessible = true; set(of, null) } }
        forget(Store, "metaFile", "settingsFile"); forget(HomeStore, "dir"); forget(SystemPrefs, "file"); forget(ExtrasStore, "dir")
        Store.init(ctx); HomeStore.init(ctx); SystemPrefs.init(ctx); ExtrasStore.init(ctx)
        Store.flush(); HomeStore.flush()
    }

    @After fun quiet() {
        Store.flush(); HomeStore.flush()
        Thread.setDefaultUncaughtExceptionHandler(before)
    }

    @Test fun theLibraryIsSavedOnceThereIsRoom() {
        val f = File(dir, "library.json")
        Store.update("snes/Old Lantern.sfc") { it.copy(favorite = true) }; Store.flush()
        val was = f.readText()
        fullOnce("library.json")
        Store.update("snes/New Lantern.sfc") { it.copy(favorite = true) }; Store.flush()
        assertEquals("the good file stays", was, f.readText())
        until("saved again with nobody changing anything") { "New Lantern" in f.readText() }
        assertTrue("Old Lantern" in f.readText())
    }

    @Test fun theSettingsAreSavedOnceThereIsRoom() {
        val f = File(dir, "settings.json")
        Store.updateSettings { it.copy(showHidden = false) }; Store.flush()
        fullOnce("settings.json")
        Store.updateSettings { it.copy(showHidden = true) }; Store.flush()
        until("saved again") { Store.json.decodeFromString(Settings.serializer(), f.readText()).showHidden }
    }

    @Test fun theMusicIsSavedOnceThereIsRoom() {
        MusicStore.javaClass.getDeclaredField("dir").apply { isAccessible = true; set(MusicStore, null) }; MusicStore.init(ctx)
        val f = File(dir, MusicStore.FILE)
        fullOnce(MusicStore.FILE)
        MusicStore.update { it.copy(level = if (it.level == .25f) .75f else .25f) }
        until("saved again") { f.isFile && ".25" in f.readText() || f.isFile && ".75" in f.readText() }
        assertEquals("nothing thrown on the store's thread", emptyList<Throwable>(), thrown.toList())
    }

    /** A play session, a system's settings and a journal note: thrown on the store's thread, it closed Tandem. */
    @Test fun aFullStorageNeverClosesTandem() {
        for (n in listOf("home.json", "systems.json", "extras.json")) fullOnce(n)
        HomeStore.updateSettings { it.copy(privateMode = !it.privateMode) }; HomeStore.flush()
        SystemPrefs.update { it.copy(gameApps = it.gameApps + "made.up.app") }
        ExtrasStore.seen("made-up", 7)
        until("all three are written") { File(dir, "home.json").isFile && File(dir, "systems.json").let { it.isFile && "made.up.app" in it.readText() } && File(dir, "extras.json").let { it.isFile && "made-up" in it.readText() } }
        assertEquals("nothing thrown on a store's thread", emptyList<Throwable>(), thrown.toList())
    }
}
