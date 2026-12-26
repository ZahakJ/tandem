package io.github.zahakj.tandem.saves

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PeanutsNative
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.remote.PcConfig
import io.github.zahakj.tandem.remote.PcStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.net.Socket

/** Saves the whole way: turned on, a made-up game played and closed, its save on a real rclone and back (TANDEM_TEST_RCLONE; skipped without it). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SaveLinkShot {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val program = System.getenv("TANDEM_TEST_RCLONE").orEmpty()
    private val pcFolder = File(System.getProperty("java.io.tmpdir"), "tandem-saves-${System.nanoTime()}").apply { mkdirs() }
    private var pc: Process? = null

    private fun until(what: String, ms: Long = 20_000, f: () -> Boolean) {
        val end = System.nanoTime() + ms * 1_000_000
        while (true) { ShadowLooper.idleMainLooper(); if (f()) return; if (System.nanoTime() > end) throw AssertionError("$what: ${Libraries.games.map { it.title to SaveLink.state(it.key) }}"); Thread.sleep(20) }
    }

    /** Both tests' apps at once: which ones are installed is read a single time. */
    private fun apps() {
        val all = listOf("com.retroarch.aarch64", "io.github.zahakj.edenduo") + PeanutsNative.PACKAGES
        for (p in all) shadowOf(ctx.packageManager).installPackage(PackageInfo().apply { packageName = p; applicationInfo = ApplicationInfo().apply { packageName = p; name = p } })
        Emulators.refresh(ctx)
        assumeTrue("another test read the apps first", all.all(Emulators::isInstalled))
    }

    /** Runs the command Tandem shows, as the player would. */
    private fun share(vararg more: String, pass: String? = null) {
        val s = SaveLink.setUp!!
        val words = (s.before + "PLACE" + s.after).split(' ').filter { it.isNotEmpty() }.map { if (it == "PLACE") pcFolder.path else if (it.startsWith(":")) "127.0.0.1$it" else it }
        ShadowLooper.idleMainLooper()
        val line = if (pass == null) words else words.dropLast(1) + pass
        pc = ProcessBuilder(listOf(program) + line.drop(1) + more).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.to(File("/dev/null"))).start()
        for (i in 0 until 200) { if (runCatching { Socket("127.0.0.1", s.port).close() }.isSuccess) return; Thread.sleep(25) }
        error("rclone didn't start")
    }
    private fun stop() { pc?.destroyForcibly()?.waitFor(); pc = null }
    private fun on(join: Boolean = false): TurnedOn { var r: TurnedOn? = null; SaveLink.turnOn(join) { r = it }; until("turned on") { r != null }; return r!! }

    @After fun over() { stop(); SaveLink.turnOff(); PcStore.update { PcConfig() }; pcFolder.deleteRecursively(); Library.romsDir.deleteRecursively(); Libraries.all = emptyList(); PeanutsNative.forget() }

    /** Switch saves are for builds made to try them: in any other they aren't covered, and nobody is asked for root. */
    @Test fun switchIsOffUnlessBuiltIn() {
        assumeTrue(program.isNotEmpty())
        Store.init(ctx); PcStore.initIn(ctx.noBackupFilesDir)
        val pkg = "io.github.zahakj.edenduo"
        apps()
        val nx = Platforms.all(ctx).first { it.id == "switch" }
        val g = Game(nx, File(Library.romsDir, "switch/Coral Quest [0100ABCD12340000].nsp").apply { parentFile!!.mkdirs(); writeText("g") }, "Coral Quest", null)
        Libraries.all = listOf(PlatformLibrary(nx, listOf(g), ArtIndex(listOf("switch"), true, emptyList())))
        for (p in PeanutsNative.PACKAGES) PeanutsNative.take(p, """{"library":[]}""")
        assertEquals(pkg, nx.playerFor(g)?.packageName)
        val root = io.github.zahakj.tandem.monitor.RootShell
        val was = Triple(SaveLink.switchSaves, root.there, root.ask); var asked = 0
        // Only for saves: what runs is looked at through root as well, as everywhere in Tandem.
        root.there = { Throwable().stackTrace.any { "KeptShell" in it.className } }; root.ask = { asked++; false }
        try {
            SaveLink.init(ctx)
            val port = kotlin.random.Random.nextInt(30_001, 40_000)
            PcStore.update { PcConfig(PcConfig.FOLDER, "127.0.0.1:$port", "tandem", "games", name = "PC") }
            share()
            SaveLink.switchSaves = false
            assertEquals(TurnedOn.Ready, on())
            until("not covered") { SaveLink.state(g.key).status == SaveStatus.NotCovered }
            assertEquals(ctx.getString(io.github.zahakj.tandem.R.string.saves_not_emulator), SaveLink.state(g.key).why)
            assertNull(SaveLink.beforeLaunch(g, nx.playerFor(g)!!)); SaveLink.fetch(g, nx.playerFor(g)!!)
            assertEquals("nobody was asked for root", 0, asked)
            // Covered since: turning on again looks at it again.
            SaveLink.switchSaves = true
            SaveLink.turnOff(); assertEquals(TurnedOn.Ready, on())
            until("needs root") { SaveLink.state(g.key).why == ctx.getString(io.github.zahakj.tandem.R.string.saves_not_root) }
            SaveLink.syncNow(g.key); Thread.sleep(300); ShadowLooper.idleMainLooper()
            assertEquals("asked once", 1, asked)
            // Nor again when Tandem comes back to the front: only another version looks once more at what wasn't covered.
            fun front() { SaveLink.settle(); Thread.sleep(600); ShadowLooper.idleMainLooper(); Thread.sleep(300); ShadowLooper.idleMainLooper() }
            front()
            SaveLink.switchSaves = false; SaveLink.syncNow(g.key)
            val emulator = ctx.getString(io.github.zahakj.tandem.R.string.saves_not_emulator)
            until("not covered again") { SaveLink.state(g.key).why == emulator }
            SaveLink.switchSaves = true
            front(); assertEquals("the same version", emulator, SaveLink.state(g.key).why)
            SaveLink.version = 1
            SaveLink.settle(); until("looked at after an update") { SaveLink.state(g.key).why == ctx.getString(io.github.zahakj.tandem.R.string.saves_not_root) }
        } finally { SaveLink.switchSaves = was.first; root.there = was.second; root.ask = was.third }
    }

    /**
     * Two Peanuts apps with a save of the same game, on a made-up device under a folder of the test's own: which one
     * counts is known only once both apps' libraries are read, and until then nothing goes. And a game whose save never
     * answers holds up only itself.
     */
    @Test fun switchSavesOfTheAppThatPlaysTheGame() {
        assumeTrue(program.isNotEmpty())
        Store.init(ctx); PcStore.initIn(ctx.noBackupFilesDir); apps()
        val (one, plus) = PeanutsNative.PACKAGES
        val device = File(System.getProperty("java.io.tmpdir"), "tandem-device-${System.nanoTime()}").apply { mkdirs() }
        val nx = Platforms.all(ctx).first { it.id == "switch" }
        fun game(n: String, title: String) = Game(nx, File(Library.romsDir, "switch/$n [$title].nup").apply { parentFile!!.mkdirs(); writeText(n) }, n, null)
        val stuck = game("Aster Reef", "0100ABCD00010000"); val a = game("Coral Quest", "0100ABCD12340000"); val b = game("Owl Night", "0100ABCD56780000")
        Libraries.all = listOf(PlatformLibrary(nx, listOf(stuck, a, b), ArtIndex(listOf("switch"), true, emptyList())))
        fun save(pkg: String, title: String, text: String) = File(device, "data/media/0/Android/data/$pkg/files/saves/$title/main.dat").apply { parentFile!!.mkdirs(); writeText(text) }
        val old = save(one, "0100ABCD12340000", "the older one"); save(plus, "0100ABCD12340000", "played last"); save(plus, "0100ABCD56780000", "owl")
        save(plus, "0100ABCD00010000", "never read")
        fun library(vararg g: Pair<Game, String>) = g.joinToString(",", "{\"library\":[", "]}") { (x, state) -> "{\"title_id\":\"${x.file.name.substringAfter('[').take(16)}\",\"name\":\"${x.title}\",\"state\":\"$state\",\"game\":\"${x.file.path}\"}" }
        val was = SaveLink.switchSaves to SaveLink.stepMs
        val slow = "while IFS= read -r l; do case \"\$l\" in *0100ABCD0001*) sleep 100 ;; *) eval \"\$l\" ;; esac; done"
        try {
            SaveLink.init(ctx); SaveLink.only = device; SaveLink.switchSaves = true; SaveLink.stepMs = 1_500
            SaveLink.script = { io.github.zahakj.tandem.scriptIn(device, "save-store.sh") }; SaveLink.cache = File(device, "data/user/0/tandem/cache")
            SaveLink.shell = { io.github.zahakj.tandem.ShizukuLike(ProcessBuilder("sh", "-c", slow).start()) }
            val port = kotlin.random.Random.nextInt(40_001, 50_000)
            PcStore.update { PcConfig(PcConfig.FOLDER, "127.0.0.1:$port", "tandem", "games", name = "PC") }
            share()
            val say = ctx.getString(io.github.zahakj.tandem.R.string.saves_not_app)
            fun sent() = pcFolder.walk().filter { it.isFile && it.name != SaveEngine.MARKER }.toList()

            // Neither library is read; then only the official app's, which has the game too: it would be the wrong one.
            assertEquals(TurnedOn.Ready, on()); until("it says so") { Libraries.games.all { SaveLink.state(it.key).why == say } }
            assertTrue(PeanutsNative.take(one, library(a to "build")))
            SaveLink.syncNow(a.key); Thread.sleep(500); until("still") { SaveLink.state(a.key).why == say }
            SaveLink.ended(b.key); until("after a game as well") { SaveLink.state(b.key).why == say }
            assertEquals(emptyList<File>(), sent())

            // Both read: the save of the app that has built the game goes, and only that.
            assertTrue(PeanutsNative.take(plus, library(stuck to "ready", a to "ready", b to "ready")))
            assertEquals(plus, nx.playerFor(a)?.packageName)
            SaveLink.turnOff(); assertEquals(TurnedOn.Ready, on())
            until("the others are sent", 40_000) { listOf(a, b).all { SaveLink.state(it.key).status == SaveStatus.UpToDate } }
            assertEquals("the stuck one waits", SaveStatus.Waiting, SaveLink.state(stuck.key).status)
            val texts = sent().map { it.readText() }
            assertTrue("played last" in texts && "owl" in texts && "the older one" !in texts && "never read" !in texts)
            assertEquals("the older one", old.readText())
        } finally {
            SaveLink.script = null; SaveLink.cache = null; SaveLink.shell = null; SaveLink.only = null; SaveLink.switchSaves = was.first; SaveLink.stepMs = was.second
            device.deleteRecursively()
        }
    }

    @Test fun allTheWay() {
        assumeTrue(program.isNotEmpty())
        Store.init(ctx); PcStore.initIn(ctx.noBackupFilesDir)
        val pkg = "com.retroarch.aarch64"
        apps()
        val gba = Platforms.all(ctx).first { it.id == "gba" }
        val spec = gba.allPlayers.first { it.packageName == pkg && "mgba" in it.extras["LIBRETRO"]!!.values.first() }
        fun game(n: String) = Game(gba, File(Library.romsDir, "gba/$n.gba").apply { parentFile!!.mkdirs(); writeText(n) }, n, null)
        val a = game("Coral Quest"); val b = game("Owl Night")
        Libraries.all = listOf(PlatformLibrary(gba, listOf(a, b), ArtIndex(listOf("gba"), true, emptyList())))
        assertEquals(pkg, gba.playerFor(a)?.packageName)
        val srm = File(Environment.getExternalStorageDirectory(), "RetroArch/saves/mGBA/Coral Quest.srm").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(32_768) { 1 }) }

        SaveLink.init(ctx)
        assertEquals("nothing is connected", null, SaveLink.setUp)
        assertEquals(TurnedOn.NoPc, on())
        val port = kotlin.random.Random.nextInt(20_000, 30_000)
        PcStore.update { PcConfig(PcConfig.FOLDER, "127.0.0.1:$port", "tandem", "games", name = "PC") }
        assertEquals("PC", SaveLink.place); assertEquals(SaveStatus.Off, SaveLink.state(a.key).status)
        // Everything that can go wrong at the start has its own answer.
        assertEquals(TurnedOn.NoPc, on())
        share(pass = "another"); assertEquals(TurnedOn.Denied, on()); stop()
        share("--read-only"); assertEquals(TurnedOn.ReadOnly, on()); stop()
        File(pcFolder, "holiday.txt").writeText("x"); share(); assertEquals(TurnedOn.NotEmpty, on()); stop(); File(pcFolder, "holiday.txt").delete()
        assertTrue("nothing was written", pcFolder.list()!!.isEmpty())

        share()
        assertEquals(TurnedOn.Ready, on())
        until("the save there is sent") { SaveLink.state(a.key).status == SaveStatus.UpToDate }
        until("the other can't be placed yet") { SaveLink.state(b.key).status == SaveStatus.NotCovered && SaveLink.state(b.key).why != null }

        // Played: it goes once the file has stopped changing.
        srm.writeBytes(ByteArray(32_768) { 2 }); SaveLink.ended(a.key)
        until("waits first") { SaveLink.state(a.key).status == SaveStatus.Waiting }
        until("sent after the game") { SaveLink.state(a.key).status == SaveStatus.UpToDate }

        // Lost here: brought back before the game starts.
        srm.delete()
        assertNull(SaveLink.beforeLaunch(a, spec)); SaveLink.fetch(a, spec)
        assertTrue("found by the game", !srm.exists()) // without its settings or a save here, Tandem doesn't guess where one goes
        srm.writeBytes(ByteArray(32_768) { 2 })

        // The PC is off: the game starts all the same, soon, with what is here; and the save goes when it is back.
        stop()
        srm.writeBytes(ByteArray(32_768) { 3 })
        val from = System.nanoTime()
        assertNull(SaveLink.beforeLaunch(a, spec)); SaveLink.fetch(a, spec)
        val took = (System.nanoTime() - from) / 1_000_000
        println("SAVES: a game waits $took ms for a PC that is off")
        assertTrue("$took ms", took < 3_500)
        assertTrue(srm.readBytes().all { it == 3.toByte() })
        SaveLink.ended(a.key); until("waits for the PC") { SaveLink.state(a.key).status == SaveStatus.Waiting }
        Thread.sleep(500); share(); SaveLink.settle()
        until("sent when it is back", 30_000) { SaveLink.state(a.key).status == SaveStatus.UpToDate }

        // Earlier saves, and one of them back.
        var all: List<SaveCard>? = null
        SaveLink.versions(a.key) { all = it }; until("earlier saves") { all != null }
        assertTrue("${all!!.size} earlier", all!!.size >= 2)
        SaveLink.restore(a.key, all!!.last().id)
        until("restored") { srm.readBytes().all { it == 1.toByte() } && SaveLink.state(a.key).status == SaveStatus.UpToDate }

        // After a start the home asks for every game while it draws: that opens no sealed password.
        PcStore.flush(); PcStore.initIn(ctx.noBackupFilesDir)
        assertTrue(SaveLink.on); assertEquals(SaveStatus.UpToDate, SaveLink.state(a.key).status)
        assertNull("not read", PcStore.known)
        // Another PC connected meanwhile: they were never turned on for that one.
        PcStore.update { it.copy(savesOn = false) }; assertEquals(SaveStatus.Off, SaveLink.state(a.key).status)
        PcStore.update { it.copy(savesOn = true) }

        // Turned off, it asks nobody. On again, it is the same folder; joined from nothing, it asks first.
        SaveLink.turnOff(); assertEquals(SaveStatus.Off, SaveLink.state(a.key).status)
        assertEquals(TurnedOn.Ready, on())
        PcStore.update { it.copy(savesOn = false, savesId = "") }
        assertEquals(TurnedOn.Existing, on()); assertEquals(TurnedOn.Ready, on(join = true))

        // Turning on looks at every game again: one that is up to date moves nothing either way.
        fun again() { SaveLink.turnOff(); assertEquals(TurnedOn.Ready, on()); Thread.sleep(1_500) }
        fun there() = pcFolder.walk().filter { it.isFile }.associate { it.path to (it.lastModified() to it.readBytes().toList().hashCode()) }
        Thread.sleep(1_500); until("up to date") { SaveLink.state(a.key).status == SaveStatus.UpToDate }
        val pcs = there(); val mine = srm.lastModified()
        again(); until("still up to date") { SaveLink.state(a.key).status == SaveStatus.UpToDate }
        assertEquals(pcs, there()); assertEquals(mine, srm.lastModified())
        // And a question stays one: nothing is decided, here or there.
        File(Environment.getExternalStorageDirectory(), "ROMs/tandem/saves").also { assertTrue(it.isDirectory) }.deleteRecursively(); srm.writeBytes(ByteArray(32_768) { 9 })
        SaveLink.syncNow(a.key); until("asked") { SaveLink.state(a.key).status == SaveStatus.NeedsChoice }
        again(); until("still asked") { SaveLink.state(a.key).status == SaveStatus.NeedsChoice }
        assertEquals(1, SaveLink.state(a.key).others.size)
        assertEquals(pcs, there()); assertTrue(srm.readBytes().all { it == 9.toByte() })

        // Tandem was killed in the middle of putting a save in place: the next start finishes it, also with saves off, but never under an open game.
        SaveLink.turnOff()
        val storage = Environment.getExternalStorageDirectory()
        val dying = object : LocalStore by PlainStore() { override fun swap(from: String, to: String): Unit = throw java.io.IOException("killed") }
        val half = PlainSaves(storage, { null }, dying).retroArch("gba", pkg, "mgba", a.file, Library.romsDir) as Found.Save
        val new = ByteArray(32_768) { 4 }; val (sha, n) = Hashes.of(new.inputStream())
        val l = LocalSave(dying, half.save) { "0123456789abcdef" }
        assertTrue(runCatching { l.install(Content(Snapshot(half.save.kind, listOf(SaveFile("srm", n, sha))), 0) { new.inputStream() }, l.read()!!.snapshot.hash) }.isFailure)
        assertTrue(l.swapping()); assertTrue("the old one is there whole", srm.readBytes().all { it == 9.toByte() })
        val seen = SaveLink.running
        fun runs(game: Boolean) = io.github.zahakj.tandem.Processes.Snapshot(if (game) setOf(pkg) else emptySet(), null)
        try {
            for (o in listOf(runs(true), null)) { SaveLink.running = { o }; SaveLink.looked = false; SaveLink.settle(); Thread.sleep(500); assertTrue("$o", l.swapping()) }
            SaveLink.running = { runs(false) }; SaveLink.looked = false; SaveLink.settle()
            until("finished at the start") { !l.swapping() }
            assertTrue(srm.readBytes().contentEquals(new))
        } finally { SaveLink.running = seen }
    }
}
