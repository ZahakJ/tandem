package io.github.zahakj.tandem

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.access.Handheld
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.remote.PcConfig
import io.github.zahakj.tandem.remote.PcStore
import io.github.zahakj.tandem.saves.FakeStore
import io.github.zahakj.tandem.saves.SaveEngine
import io.github.zahakj.tandem.saves.SaveLink
import io.github.zahakj.tandem.saves.SaveStatus
import io.github.zahakj.tandem.saves.SaveStore
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/** What a start that was called off ([LaunchWait]) still does: nothing more with saves, and nothing to the next one's radios. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CalledOffTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val tmp = File(System.getProperty("java.io.tmpdir"), "tandem-off-${System.nanoTime()}").apply { mkdirs() }
    private val seen = SaveLink.running
    private val asks = SaveLink.asks

    @After fun over() {
        SaveLink.turnOff(); SaveLink.idle(); shadowOf(Looper.getMainLooper()).idle()
        SaveLink.pc = null; SaveLink.only = null; SaveLink.running = seen; SaveLink.asks = asks; SaveLink.used = false; PcStore.update { PcConfig() }
        Offline.started(); Offline.radios = ShellRadios; File(ctx.noBackupFilesDir, Offline.FILE).delete()
        HomeStore.updateSettings { it.copy(privateMode = false, offlineHidden = false) }
        Processes.ask = Processes::asked; Processes.forget(); Handheld.reset(); Access.reset(); File(ctx.noBackupFilesDir, "device-access").delete()
        Libraries.all = emptyList(); tmp.deleteRecursively(); Library.romsDir.deleteRecursively()
    }

    // --- The save on its way ---

    private val drive = FakeStore()
    @Volatile private var slow = false
    @Volatile private var coming = false
    /** The PC; when [slow], whatever is as large as the save comes in drops until the line is cut. */
    private inner class Pc(val stopped: () -> Boolean) : SaveStore by drive {
        override fun read(path: String): InputStream {
            if (stopped()) throw IOException("cut")
            val b = drive.read(path).readBytes()
            if (!slow || b.size < 20_000) return ByteArrayInputStream(b)
            coming = true
            return object : ByteArrayInputStream(b) {
                override fun read(to: ByteArray, off: Int, len: Int): Int { Thread.sleep(50); if (stopped()) throw IOException("cut"); return super.read(to, off, minOf(len, 100)) }
            }
        }
    }
    private val first = ByteArray(32_768).also { java.util.Random(1).nextBytes(it) }
    private val newer = ByteArray(32_768).also { java.util.Random(2).nextBytes(it) }
    private lateinit var game: Game
    private lateinit var spec: LaunchSpec
    private lateinit var srm: File

    /** Tandem is now the one on the handheld [name], with a folder of its own. */
    private fun on(name: String) {
        val at = File(tmp, name); SaveLink.only = at
        val gba = Platforms.all(ctx).first { it.id == "gba" }
        spec = gba.allPlayers.first { it.packageName == "com.retroarch.aarch64" && "mgba" in it.extras["LIBRETRO"]!!.values.first() }
        val one = gba.copy(allPlayers = listOf(spec))
        game = Game(one, File(at, "ROMs/gba/Coral Quest.gba").apply { parentFile!!.mkdirs(); writeText("g") }, "Coral Quest", null)
        Libraries.all = listOf(PlatformLibrary(one, listOf(game), ArtIndex(listOf("gba"), true, emptyList())))
        srm = File(at, "RetroArch/saves/mGBA/Coral Quest.srm").apply { parentFile!!.mkdirs() }
        PcStore.update { PcConfig(PcConfig.FOLDER, "127.0.0.1:9", "tandem", "games", name = "PC").copy(savesOn = true, savesId = "ab".repeat(16), savesPassword = "x", savesPort = 9, savesDevice = name.repeat(16)) }
    }
    private fun sync() { SaveLink.syncNow(game.key); SaveLink.idle(); shadowOf(Looper.getMainLooper()).idle(); assertEquals(SaveStatus.UpToDate, SaveLink.state(game.key).status) }

    /** A newer save is on its way, slowly, as the game starts; [then] is done while it comes. */
    private fun fetching(off: () -> Boolean, then: () -> Unit): Boolean? {
        var said: Boolean? = null
        val t = Thread { said = SaveLink.fetch(game, spec, off) }.apply { start() }
        then(); t.join(20_000); assertFalse("it never ends", t.isAlive)
        return said
    }
    private fun until(what: String, ms: Long = 10_000, f: () -> Boolean) { val end = System.nanoTime() + ms * 1_000_000; while (!f()) { assertTrue("never: $what", System.nanoTime() < end); shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) } }

    @Test(timeout = 60_000) fun backWhileANewerSaveComes() {
        shadowOf(ctx.packageManager).installPackage(PackageInfo().apply { packageName = "com.retroarch.aarch64"; applicationInfo = ApplicationInfo().apply { packageName = "com.retroarch.aarch64"; name = "r" } })
        Emulators::class.java.getDeclaredField("ready").apply { isAccessible = true }.setBoolean(Emulators, false); Emulators.refresh(ctx)
        Lang.init(ctx); Store.init(ctx); SystemPrefs.init(ctx); HomeStore.init(ctx); PcStore.initIn(ctx.noBackupFilesDir); SaveLink.init(ctx)
        SaveLink.javaClass.getDeclaredMethod("setFlag", Boolean::class.javaPrimitiveType).apply { isAccessible = true }.invoke(SaveLink, true)
        SaveLink.used = true; SaveLink.running = { Processes.Snapshot(setOf("init"), emptyMap()) }; SaveLink.asks = { true }; SaveLink.pc = { Pc(it) }
        SaveEngine.setUp(drive, "ab".repeat(16))
        on("a"); srm.writeBytes(first); sync()
        on("b"); srm.writeBytes(first); sync(); srm.writeBytes(newer); sync()
        on("a"); SaveLink.pace.forget(); slow = true

        // Called off as it comes: nothing is asked, now or later, and the save here is as it was.
        var off = false
        assertEquals(false, fetching({ off }) {
            until("it comes") { coming }; assertNull(SaveLink.hold); off = true
            val end = System.nanoTime() + 2_500_000_000; while (System.nanoTime() < end) { assertNull("the panel comes up", SaveLink.hold); Thread.sleep(5) }
        })
        assertNull(SaveLink.hold); assertArrayEquals(first, srm.readBytes())

        // With the panel up already it goes too.
        off = false; coming = false
        assertEquals(false, fetching({ off }) { until("the panel") { SaveLink.hold != null }; off = true; until("it goes", 1_000) { SaveLink.hold == null } })
        assertArrayEquals(first, srm.readBytes())

        // Called off before: the PC isn't even asked.
        val calls = drive.calls; assertFalse(SaveLink.fetch(game, spec) { true }); assertEquals(calls, drive.calls)

        // The next start brings it, whole.
        slow = false; SaveLink.pace.forget(); assertTrue(SaveLink.fetch(game, spec)); assertArrayEquals(newer, srm.readBytes())
    }

    // --- Offline for hidden games ---

    private class Fake : Radios {
        @Volatile var plane = false; @Volatile var wlan = true
        override fun airplane() = plane
        // As Android does: Wi-Fi goes with it and comes back with it.
        override fun setAirplane(on: Boolean): Boolean { plane = on; wlan = !on; return true }
        override fun wifi() = wlan
        override fun setWifi(on: Boolean): Boolean { wlan = on; return true }
    }
    private val radios = Fake()

    private fun hidden(): Game {
        Lang.init(ctx); SystemPrefs.init(ctx); Store.init(ctx); HomeStore.init(ctx)
        standIn(ctx, Handheld.State.On)
        Processes.ask = { "00:05 init\n${Processes.SPLIT}\n" }; Processes.forget(); Offline.radios = radios
        val snes = Platforms.all(ctx).first { it.id == "snes" }
        val g = Game(snes, File(Library.romsDir, "snes/Made Up.sfc").apply { parentFile!!.mkdirs(); writeText("g") }, "Made Up", null)
        HomeStore.updateSettings { it.copy(privateMode = true, offlineHidden = true) }; Store.update(g.key) { it.copy(hidden = true) }
        assertTrue(Offline.wanted(g))
        return g
    }

    @Test(timeout = 30_000) fun aStartOnlyUndoesItsOwnOffline() {
        val g = hidden(); val one = Any(); val two = Any()
        assertTrue(Offline.beforeLaunch(ctx, g, "app.one", one)); assertTrue(radios.plane)
        // Another start begins before the first, called off, has ended.
        assertTrue(Offline.beforeLaunch(ctx, g, "app.two", two))
        Offline.launchFailed(ctx, one); Offline.idle(); assertTrue("the second one's", radios.plane)
        Offline.gameEnded(ctx); Offline.idle(); assertTrue("it is still starting", radios.plane)
        // Its game plays; the first one's end still means nothing.
        Offline.started(); Offline.launchFailed(ctx, one); Offline.idle(); assertTrue(radios.plane)
        Offline.gameEnded(ctx); Offline.idle(); assertFalse(radios.plane)
        // A start alone puts back what it changed.
        assertTrue(Offline.beforeLaunch(ctx, g, "app.one", one)); assertTrue(radios.plane)
        Offline.launchFailed(ctx, one); Offline.idle(); assertFalse(radios.plane); assertTrue(radios.wlan)
    }

    /** One that is called off while another hidden game is being played leaves that one offline. */
    @Test(timeout = 30_000) fun aHiddenGameBeingPlayedStaysOffline() {
        val g = hidden(); val one = Any()
        assertTrue(Offline.beforeLaunch(ctx, g, "app.one", Any())); Offline.started()
        val session = ctx.getSharedPreferences("session", Context.MODE_PRIVATE)
        session.edit().putString("key", g.key).commit()
        try {
            assertTrue(Offline.beforeLaunch(ctx, g, "app.two", one)); Offline.launchFailed(ctx, one); Offline.idle(); assertTrue(radios.plane)
            assertTrue("app.one" in File(ctx.noBackupFilesDir, Offline.FILE).readText())
        } finally { session.edit().clear().commit() }
        Offline.gameEnded(ctx); Offline.idle(); assertFalse(radios.plane)
    }

    /** The whole start, called off: no step begins. */
    @Test(timeout = 30_000) fun calledOffNoStepBegins() {
        val g = hidden(); val w = LaunchWait(ctx); assertTrue(w.drop())
        assertTrue(Launcher.start(ctx, Launcher.Plan(g, g.platform.allPlayers.first(), null, null, false), w) is LaunchProblem.Left)
        Offline.idle(); assertFalse(radios.plane)
    }
}
