package io.github.zahakj.tandem.saves

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PeanutsNative
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.Processes
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.RunningTasks
import io.github.zahakj.tandem.SaveSync
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.ShizukuLike
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.remote.PcStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.IOException

/**
 * Tandem starts after it was killed in the middle of replacing a Switch game's save: that is finished at once only when
 * it can be seen that none of the apps keeping a save of the game has a game open. On a made-up device under a folder of
 * the test's own, with a plain shell in root's place.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SaveStartTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val device = File(System.getProperty("java.io.tmpdir"), "tandem-start-${System.nanoTime()}").apply { mkdirs() }
    private val plus = PeanutsNative.PLUS
    private val eden = "io.github.zahakj.edenduo"
    private val title = "0100ABCD12340000"
    private val live = File(device, "data/media/0/Android/data/$plus/files/saves/$title/main.dat")
    private val home = File(device, "data/media/0/ROMs/tandem/saves/switch-${title.lowercase()}/$plus")
    private val was = SaveLink.switchSaves
    private val seen = SaveLink.running
    private lateinit var game: Game

    @Before fun start() {
        val all = listOf("com.retroarch.aarch64", eden) + PeanutsNative.PACKAGES
        for (p in all) shadowOf(ctx.packageManager).installPackage(PackageInfo().apply { packageName = p; applicationInfo = ApplicationInfo().apply { packageName = p; name = p } })
        Emulators.refresh(ctx); assertTrue(all.all(Emulators::isInstalled))
        Store.init(ctx); PcStore.initIn(ctx.noBackupFilesDir)
        val nx = Platforms.all(ctx).first { it.id == "switch" }
        game = Game(nx, File(Library.romsDir, "switch/Coral Quest [$title].nup").apply { parentFile!!.mkdirs(); writeText("g") }, "Coral Quest", null)
        Libraries.all = listOf(PlatformLibrary(nx, listOf(game), ArtIndex(listOf("switch"), true, emptyList())))
        assertTrue(PeanutsNative.take(PeanutsNative.PKG, """{"library":[]}"""))
        assertTrue(PeanutsNative.take(plus, """{"library":[{"title_id":"$title","name":"Coral Quest","state":"ready","game":"${game.file.path}"}]}"""))
        assertEquals(plus, nx.playerFor(game)?.packageName)
        SaveLink.init(ctx); SaveLink.only = device; SaveLink.switchSaves = true; SaveLink.used = true
        SaveLink.script = { io.github.zahakj.tandem.scriptIn(device, "save-store.sh") }; SaveLink.cache = File(device, "data/user/0/tandem/cache")
        SaveLink.shell = { ShizukuLike(ProcessBuilder("sh").start()) }
    }

    @After fun over() {
        SaveLink.script = null; SaveLink.cache = null; SaveLink.shell = null; SaveLink.only = null; SaveLink.switchSaves = was; SaveLink.running = seen; SaveLink.used = false
        device.deleteRecursively(); Library.romsDir.deleteRecursively(); Libraries.all = emptyList(); PeanutsNative.forget()
    }

    /** What the swap was begun on, the way [SwitchSaves] says it, with plain files. */
    private fun save(s: LocalStore) = LocalSave(s, GameSave("switch-${title.lowercase()}", "switch", listOf(SavePart("save", live.parent!!, true)), home.path,
        accounts = AccountMap(mapOf("account" to SaveSync.PEANUTS_USER)))) { "0123456789abcdef" }

    /** A swap to "newer" stopped with the old save moved out, or before anything was moved. */
    private fun half(moved: Boolean) {
        live.parentFile!!.mkdirs(); live.writeText("older")
        val dying = object : LocalStore by PlainStore() {
            val p = PlainStore()
            override fun rename(from: String, to: String) {
                if (from == live.parent && !moved || to == live.parent) throw IOException("killed")
                p.rename(from, to)
            }
        }
        val b = "newer".toByteArray(); val (sha, n) = Hashes.of(b.inputStream())
        val l = save(dying)
        assertTrue(runCatching { l.install(Content(Snapshot("switch", listOf(SaveFile("save/main.dat", n, sha))), 0) { b.inputStream() }, l.read()!!.snapshot.hash) }.isFailure)
        assertTrue(l.swapping()); assertEquals(!moved, live.exists())
    }
    private fun all() = File(device, "data").walk().filter { it.isFile }.associate { it.path to it.readText() }

    /** Tandem starts, and everything it does with saves then is over. */
    private fun starts(sees: Processes.Snapshot?) {
        SaveLink.running = { sees }; SaveLink.looked = false; SaveLink.settle()
        SaveLink.idle(); ShadowLooper.idleMainLooper(); SaveLink.idle()
    }
    private fun runs(pkg: String, screen: String) = Processes.Snapshot(setOf(pkg), mapOf(pkg to listOf(RunningTasks.Activity(screen, false))))
    private val inGame = runs(plus, "dev.nxnative.android.GameActivity")
    private val atHome = runs(plus, "dev.nxnative.android.MainActivity")
    private val closed = Processes.Snapshot(setOf("com.android.systemui"), emptyMap())

    private fun waits(why: String, sees: Processes.Snapshot?) { val before = all(); starts(sees); assertEquals(why, before, all()); assertTrue(why, save(PlainStore()).swapping()) }
    private fun done(why: String) { assertEquals(why, "newer", live.readText()); assertTrue(why, !save(PlainStore()).swapping()); assertEquals(why, 1, save(PlainStore()).backups().size) }

    @Test fun aGameIsOpen() { half(true); waits("its own app", inGame); waits("another app that keeps one", runs(eden, "org.yuzu.yuzu_emu.activities.EmulationActivity")) }
    @Test fun nobodyCanTell() {
        half(true); waits("nothing seen", null); waits("the app is there, what it shows isn't seen", Processes.Snapshot(setOf(plus), null))
        // Its own launch from Tandem finishes it.
        SaveLink.running = { null }; assertNull(SaveLink.beforeLaunch(game, game.platform.playerFor(game)!!)); done("before the game starts")
    }
    @Test fun theAppIsOpenWithoutAGame() { half(true); starts(atHome); done("its home") }
    @Test fun theAppIsClosed() { half(true); starts(closed); done("closed"); half(false); starts(closed); assertEquals("newer", live.readText()) }

    /** The look fails, and the game was open when last known: its save stays as it is until that is known to be over. */
    @Test fun itMayBeOpen() {
        val hand = io.github.zahakj.tandem.access.Handheld
        try {
            Access.choose(ctx, Access.Way.Handheld); hand.state = io.github.zahakj.tandem.access.Handheld.State.On
            Processes.ask = { null }; Processes.forget(); RunningGames.lookedAt = 0
            ctx.getSharedPreferences("last_played", Context.MODE_PRIVATE).edit().putString(plus, "$plus|${game.file.path}").commit()
            RunningGames.onStarted(ctx, plus); RunningGames.refresh(ctx, 0); SaveLink.running = { null }
            half(true); val before = all(); val spec = game.platform.playerFor(game)!!
            assertNull(SaveLink.beforeLaunch(game, spec)); assertEquals(before, all())
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(RunningGames.UNSURE_MS))
            assertNull(SaveLink.beforeLaunch(game, spec)); done("after a while")
        } finally { Processes.ask = Processes::asked; hand.reset(); RunningGames.ended(plus); Access.choose(ctx, Access.Way.Shizuku); Access.reset() }
    }

    /** Another app's half-moved save isn't put right under its open game when this one starts. */
    @Test fun anotherAppsGame() {
        half(true); val before = all()
        SaveLink.running = { inGame }
        assertNull(SaveLink.beforeLaunch(game, game.platform.allPlayers.first { it.packageName == eden }))
        assertEquals(before, all())
    }

    /** With the handheld's own access chosen, or none, a save step never asks for `su`; a game whose save is half moved doesn't start on it. */
    @Test fun noSuWhereItWasNotChosen() {
        val root = io.github.zahakj.tandem.monitor.RootShell; val had = root.there to root.ask; var asked = 0
        SaveLink.shell = null; SaveLink.running = { closed }
        root.there = { asked++; true }; root.ask = { asked++; false }
        try {
            for (w in listOf(Access.Way.Off, Access.Way.Handheld)) {
                Access.choose(ctx, w); half(true); val before = all()
                val spec = game.platform.playerFor(game)!!
                assertEquals("$w", SaveLink.Half.Access, SaveLink.beforeLaunch(game, spec))
                assertEquals("$w", before, all())
                home.deleteRecursively(); assertNull("$w: nothing under way", SaveLink.beforeLaunch(game, spec)); assertEquals("$w", 0, asked)
                device.listFiles()!!.forEach { it.deleteRecursively() }
            }
        } finally { root.there = had.first; root.ask = had.second; Access.choose(ctx, Access.Way.Shizuku); Access.reset() }
    }

    /** Launches, copies between the apps and other steps at saves, all at once: one step at a time, and nobody waits for ever. */
    @Test(timeout = 90_000) fun oneStepAtATime() {
        half(true); SaveLink.running = { closed }
        val busy = File(device, "busy"); val twice = File(device, "twice")
        SaveLink.shell = { ShizukuLike(ProcessBuilder("sh", "-c", "while IFS= read -r l; do mkdir '$busy' || echo x >> '$twice'; eval \"\${l%; echo tandem-*}\"; rmdir '$busy'; echo \"\${l##*; echo }\"; done").start()) }
        fun other() = Shell.oneScript { if (!busy.mkdir()) twice.appendText("y"); Thread.sleep(2); busy.delete() }
        val spec = game.platform.playerFor(game)!!
        val wrong = java.util.Collections.synchronizedList(ArrayList<Throwable>())
        val all = listOf<() -> Unit>({ SaveLink.beforeLaunch(game, spec) }, { SaveLink.alone { SaveSync.beforeLaunch(ctx, game, plus) } }, { SaveLink.alone { other() } }, { SaveSync.beforeLaunch(ctx, game, plus) }, { other() })
            .map { f -> Thread { try { repeat(5) { f() } } catch (e: Throwable) { wrong += e } }.apply { isDaemon = true; start() } }
        for (t in all) { t.join(80_000); assertTrue("still waiting", !t.isAlive) }
        assertEquals(emptyList<Throwable>(), wrong.toList()); assertTrue("two at once", !twice.exists()); done("finished")
    }

    /** A big save gets longer, never less than the helper gives it. */
    @Test fun aBigSaveGetsLonger() {
        for (mb in listOf(0L, 32, 100, 2_000, 50_000)) assertTrue("$mb", SaveLink.limit(KeptShell.STEP_MS, mb * 1_000_000) > (180_000 + mb * 1_000_000 / 4_000).coerceAtMost(30 * 60_000L))
    }

    /** The game was started from outside Tandem: nothing is touched while it is open, and what was played stays. */
    @Test fun playedFromOutside() {
        for (moved in listOf(true, false)) {
            half(moved); live.parentFile!!.mkdirs(); live.writeText("played")
            waits("open", inGame); waits("not seen", null)
            starts(closed)
            assertEquals("played", live.readText()); val l = save(PlainStore()); assertTrue(!l.swapping())
            assertEquals("older", l.backups().single().let { l.backup(it.second)!! }.let { b -> b.open(b.snapshot.files.single()).reader().readText() })
            home.deleteRecursively()
        }
    }
}
