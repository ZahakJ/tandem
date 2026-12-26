package io.github.zahakj.tandem.saves

import io.github.zahakj.tandem.ShizukuLike
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

/** The two ways to the saves on a device: Tandem's own (PlainStore), and save-store.sh as root ([RootStore]), here run by this computer's own shell. */
class SaveStoresTest {
    @get:Rule val tmp = TemporaryFolder()
    /** A made-up app's folder, in a /data of the test's own: the script touches nothing else. */
    private val app by lazy { File(tmp.root, "data/data/some.app/files").apply { mkdirs() } }
    private val script by lazy { io.github.zahakj.tandem.scriptIn(tmp.root, "save-store.sh") }
    private fun run(args: List<String>): String = ProcessBuilder(listOf("sh", script) + args).redirectError(ProcessBuilder.Redirect.to(File("/dev/null"))).start().let { p -> p.inputStream.bufferedReader().readText().also { p.waitFor(20, TimeUnit.SECONDS) } }
    private fun root(work: (String) -> Boolean = { false }) = RootStore(File(app, "cache"), work, ::run)
    private fun SaveStore.text(p: String) = String(read(p).use { it.readBytes() })
    private fun SaveStore.put(p: String, t: String) = write(p, t.byteInputStream())

    private fun both(f: (LocalStore, String) -> Unit) { for ((i, s) in listOf(PlainStore(), root()).withIndex()) f(s, File(app, "d$i").apply { mkdirs() }.path) }

    @Test fun filesComeAndGo() = both { s, d ->
        assertEquals(emptyList<SaveStore.Entry>(), s.list("$d/none"))
        val odd = "It's a \"save\" \$HOME; `x` & é 日本"
        s.put("$d/a b/$odd/main.dat", "one"); s.put("$d/a b/$odd/main.dat", "two!")
        assertEquals("two!", s.text("$d/a b/$odd/main.dat"))
        assertEquals(listOf(odd to true), s.list("$d/a b").map { it.name to it.folder })
        s.list("$d/a b/$odd").single().let { assertEquals("main.dat" to 4L, it.name to it.size); assertTrue(Math.abs(it.modified - System.currentTimeMillis()) < 60_000) }
        s.rename("$d/a b", "$d/new/place")
        assertEquals("two!", s.text("$d/new/place/$odd/main.dat")); assertFalse(File("$d/a b").exists())
        s.put("$d/x", "x")
        assertThrows(java.io.IOException::class.java) { s.rename("$d/x", "$d/new/place") }
        assertThrows(SaveMissing::class.java) { s.read("$d/nothing") }
        assertThrows(SaveMissing::class.java) { s.rename("$d/nothing", "$d/y") }
        s.delete("$d/new"); s.delete("$d/new")
        assertEquals(listOf("x"), s.list(d).map { it.name })
    }

    @Test fun linksAreNotFollowed() = both { s, d ->
        File(tmp.root, "mine").apply { mkdirs(); File(this, "keep").writeText("k") }
        File("$d/in").mkdirs()
        java.nio.file.Files.createSymbolicLink(File("$d/in/link").toPath(), File(tmp.root, "mine").toPath())
        assertThrows(java.io.IOException::class.java) { s.list("$d/in") }
        s.delete("$d/in")
        assertTrue(File(tmp.root, "mine/keep").isFile)
    }

    /** A link to elsewhere inside a save: nothing there is changed, and the save isn't moved. */
    @Test fun aLinkInsideStaysWhereItIs() {
        val s = root(); val d = app.path; val out = File(tmp.root, "out").apply { writeText("theirs"); setReadable(true, false) }
        val before = java.nio.file.Files.getPosixFilePermissions(out.toPath())
        s.put("$d/save/a", "1"); java.nio.file.Files.createSymbolicLink(File("$d/save/link").toPath(), out.toPath())
        assertThrows(java.io.IOException::class.java) { s.rename("$d/save", "$d/moved") }
        assertEquals("theirs", out.readText()); assertEquals(before, java.nio.file.Files.getPosixFilePermissions(out.toPath())); assertTrue(File("$d/save/a").isFile)
        assertThrows(java.io.IOException::class.java) { s.put("$d/save/link", "x") }
        assertEquals("theirs", out.readText())
    }

    /** A file is replaced in one move: cut short or without room, the one that was there is whole, and what is left over isn't part of the save. */
    @Test fun aFileIsWholeOrTheOldOne() {
        val s = root(); val d = app.path; s.put("$d/save/a", "old"); val tmpFile = File(app, "cache/in").apply { parentFile!!.mkdirs(); writeText("new") }
        fun with(name: String, does: String): String {
            val bin = File(tmp.root, "bin").apply { deleteRecursively(); mkdirs() }
            File(bin, name).apply { writeText("#!/bin/sh\nPATH=\"\$REAL\"\n$does\n"); setExecutable(true) }
            return ProcessBuilder("sh", script, "write", tmpFile.path, "$d/save/a").apply { environment()["REAL"] = System.getenv("PATH"); environment()["PATH"] = "${bin.path}:${System.getenv("PATH")}" }
                .redirectError(ProcessBuilder.Redirect.to(File("/dev/null"))).start().inputStream.bufferedReader().readText().trim()
        }
        assertEquals("full", with("cp", "echo ha > \"\$3\"; echo 'cp: No space left on device' >&2; exit 1")); assertEquals("old", s.text("$d/save/a"))
        assertEquals(listOf("a"), File("$d/save").list()!!.toList())
        with("mv", "kill -9 \$PPID"); assertEquals("old", s.text("$d/save/a")); assertEquals(listOf("a"), s.list("$d/save").map { it.name })
        s.put("$d/save/a", "new"); assertEquals(listOf("a"), File("$d/save").list()!!.toList())
    }

    /** A move cut short: the save is whole where it was, or in both places, and the same move again finishes it. */
    @Test fun aMoveCutShort() {
        val s = root(); val d = app.path; s.put("$d/a/save/f", "mine")
        fun cut(name: String, does: String): String {
            val bin = File(tmp.root, "bin").apply { deleteRecursively(); mkdirs() }
            File(bin, name).apply { writeText("#!/bin/sh\nPATH=\"\$REAL\"\n$does\n"); setExecutable(true) }
            return ProcessBuilder("sh", script, "move", "$d/a/save", "$d/b/save").apply { environment()["REAL"] = System.getenv("PATH"); environment()["PATH"] = "${bin.path}:${System.getenv("PATH")}" }
                .redirectError(ProcessBuilder.Redirect.to(File("/dev/null"))).start().inputStream.bufferedReader().readText().trim()
        }
        val owner = java.nio.file.Files.getPosixFilePermissions(File("$d/a/save/f").apply { setReadable(true, false) }.toPath())
        assertEquals("full", cut("cp", "echo 'cp: No space left on device' >&2; exit 1"))
        cut("mv", "kill -9 \$PPID")
        assertEquals("mine", s.text("$d/a/save/f")); assertEquals("as it was, modes and all", owner, java.nio.file.Files.getPosixFilePermissions(File("$d/a/save/f").toPath())); assertEquals(emptyList<String>(), s.list("$d/b").map { it.name })
        cut("mv", "mv \"\$@\"; kill -9 \$PPID")
        assertEquals("mine", s.text("$d/a/save/f")); assertEquals("mine", s.text("$d/b/save/f"))
        s.rename("$d/a/save", "$d/b/save")
        assertFalse(File("$d/a/save").exists()); assertEquals("mine", s.text("$d/b/save/f")); assertEquals(listOf("save"), File("$d/b").list()!!.toList())
        // Another one there is no such thing.
        s.put("$d/a/save/f", "other"); assertThrows(java.io.IOException::class.java) { s.rename("$d/a/save", "$d/b/save") }; assertEquals("other", s.text("$d/a/save/f")); assertEquals("mine", s.text("$d/b/save/f"))
    }

    /** What can't be looked at is no "nothing there", and nothing outside an app's folder is worked on. */
    @Test fun whatCantBeSeenIsSaid() {
        val s = root(); val d = app.path
        s.put("$d/shut/save/a", "1"); val shut = File("$d/shut")
        org.junit.Assume.assumeTrue(shut.setExecutable(false, false) && !File("$d/shut/save").exists())
        try {
            for (f in listOf<() -> Unit>({ s.list("$d/shut/save") }, { s.read("$d/shut/save/a") }, { s.put("$d/shut/save/a", "2") }, { s.delete("$d/shut/save") }))
                assertFalse(assertThrows(java.io.IOException::class.java) { f() } is SaveMissing)
        } finally { shut.setExecutable(true, false) }
        assertEquals("1", s.text("$d/shut/save/a"))
        val mine = File(tmp.root, "mine").apply { mkdirs(); File(this, "keep").writeText("k") }
        for (p in listOf(mine.path, "mine", "", "$d/../../../../mine", "$d//", File(tmp.root, "data/data/some.app").path)) assertEquals(p, "failed", run(listOf("delete", p)).trim())
        assertTrue(File(mine, "keep").isFile && File(d).isDirectory)
    }

    /** Peanuts Native's working copy goes and comes with the save it belongs to. */
    @Test fun theWorkingCopyFollows() {
        val s = root { it.endsWith("/title") }; val d = app.path
        s.put("$d/saves/title/main.dat", "old"); s.put("$d/saves/title.work/main.dat", "older"); s.put("$d/saves/title.work/left", "x")
        s.put("$d/stage/save/main.dat", "new")
        s.rename("$d/saves/title", "$d/home/old"); s.rename("$d/stage/save", "$d/saves/title")
        assertEquals("new", s.text("$d/saves/title/main.dat")); assertEquals("new", s.text("$d/saves/title.work/main.dat"))
        assertEquals(setOf("title", "title.work"), s.list("$d/saves").map { it.name }.toSet())
        assertEquals(1, s.list("$d/saves/title.work").size)
    }

    private fun aged(f: File): Long { assertTrue(f.setLastModified(1_700_000_000_000)); return f.lastModified() }
    private fun fresh(f: File) = Math.abs(f.lastModified() - System.currentTimeMillis()) < 60_000

    /** A file, and every file of a folder, says it was put there now; a link's target doesn't. */
    @Test fun putThereNow() = both { s, d ->
        s.put("$d/one.sav", "1"); s.put("$d/dir/a b/x", "2"); s.put("$d/dir/y", "3"); s.put("$d/other", "4")
        val all = listOf("one.sav", "dir/a b/x", "dir/y", "other").map { File(d, it) }; all.forEach(::aged)
        s.touch("$d/one.sav"); s.touch("$d/dir")
        assertEquals(listOf(true, true, true, false), all.map(::fresh)); assertEquals("1", s.text("$d/one.sav")); assertEquals("3", s.text("$d/dir/y"))
        assertThrows(java.io.IOException::class.java) { s.touch("$d/none") }; assertFalse(File(d, "none").exists())
        File(d, "empty").mkdirs(); s.touch("$d/empty")
        val far = File(tmp.root, "far" + File(d).name).apply { writeText("theirs") }; val was = aged(far)
        java.nio.file.Files.createSymbolicLink(File(d, "dir/link").toPath(), far.toPath()); runCatching { s.touch("$d/dir") }
        assertEquals(was, far.lastModified())
    }

    /** Peanuts Native's working copy gets the very same time. */
    @Test fun theWorkingCopySaysTheSame() {
        val s = root { it.endsWith("/title") }; val d = app.path
        for (f in listOf("title/a", "title/b", "title.work/a", "title.work/b")) { s.put("$d/saves/$f", "x"); aged(File("$d/saves/$f")) }
        s.touch("$d/saves/title")
        val times = File("$d/saves").walk().filter { it.isFile }.map { java.nio.file.Files.getLastModifiedTime(it.toPath()) }.toList()
        assertEquals(4, times.size); assertEquals(1, times.toSet().size); assertTrue(fresh(File("$d/saves/title.work/b")))
    }

    /**
     * A save brought in over another, on a drive that leaves the replaced one's time on it: a file and a folder both say
     * they were put there now, and a time that can't be set leaves the save brought in all the same.
     */
    @Test fun aSaveBroughtInSaysWhen() = both { s, d ->
        val keeps = object : LocalStore by s {
            override fun swap(from: String, to: String) { s.swap(from, to); aged(File(to)) }
            override fun rename(from: String, to: String) { s.rename(from, to); File(to).walk().filter { it.isFile }.forEach(::aged) }
        }
        val stuck = object : LocalStore by keeps { override fun touch(path: String) = throw java.io.IOException("no times here") }
        for ((k, store) in listOf(keeps, stuck).withIndex()) {
            val at = "$d/$k"; s.put("$at/game.sav", "old"); s.put("$at/save/f", "old")
            val parts = listOf(SavePart("sav", "$at/game.sav", false), SavePart("save", "$at/save", true))
            val new = mapOf("sav" to "new", "save/f" to "new too")
            val snap = Snapshot("test.plain", new.map { (p, t) -> SaveFile(p, t.length.toLong(), Hashes.of(t.byteInputStream()).first) })
            var n = 0; val l = LocalSave(store, GameSave("game", "test.plain", parts, "$at/home")) { Hashes.sha("${n++}").take(16) }
            assertTrue(l.install(Content(snap, 0) { f -> new.getValue(f.path).byteInputStream() }, l.read()!!.snapshot.hash))
            assertEquals("new", s.text("$at/game.sav")); assertEquals("new too", s.text("$at/save/f")); assertFalse(l.swapping()); assertEquals(1, l.backups().size)
            assertEquals(k == 0, fresh(File("$at/game.sav"))); assertEquals(k == 0, fresh(File("$at/save/f")))
        }
    }

    @Test fun usersBiggestFirst() {
        val s = root(); val d = app.path
        s.put("$d/u/A/T/f", "x".repeat(9)); s.put("$d/u/B/T/f", "x".repeat(90_000)); s.put("$d/u/C/other/f", "x"); File("$d/u/D/T").mkdirs()
        assertEquals(listOf("B", "A"), s.users("$d/u", "T"))
        assertEquals(emptyList<String>(), s.users("$d/none", "T"))
    }

    @Test fun noRootSaysSo() {
        assertThrows(NoRoot::class.java) { RootStore(tmp.root) { null }.list("/x") }
        assertThrows(NoRoot::class.java) { RootStore(tmp.root) { "" }.list("/x") }
    }

    @Test(timeout = 60_000) fun oneShellForAll() {
        var started = 0
        KeptShell(script, longestMs = 3_000) { started++; ProcessBuilder("sh").start() }.use { k ->
            val s = RootStore(File(app, "cache"), sh = k::ask); val d = app.path
            for (i in 1..20) s.put("$d/k/$i", "v$i")
            assertEquals(20, s.list("$d/k").size); assertEquals("v7", s.text("$d/k/7"))
            assertEquals(1, started)
            k.close()
            assertEquals("v7", s.text("$d/k/7")); assertEquals(2, started)
        }
        KeptShell(script) { null }.use { assertEquals(null, it.ask(listOf("list", "/"))) }
    }

    /** What Shizuku starts says "it hasn't exited" with another exception than Java's own: still one shell for all. */
    @Test(timeout = 60_000) fun oneShellThroughShizuku() {
        var started = 0; var last: Process? = null
        KeptShell(script, longestMs = 3_000) { started++; ShizukuLike(ProcessBuilder("sh").start().also { last = it }) }.use { k ->
            val s = RootStore(File(app, "cache"), sh = k::ask); val d = app.path
            for (i in 1..5) s.put("$d/k/$i", "v$i")
            assertEquals(5, s.list("$d/k").size); assertEquals(1, started)
            last!!.destroyForcibly().waitFor()
            assertEquals("v3", s.text("$d/k/3")); assertEquals(2, started)
        }
    }

    /** A step that never ends, or a root that never answers, holds nobody for longer than its time. */
    @Test(timeout = 60_000) fun nothingWaitsForever() {
        fun ms(f: () -> Unit): Long { val t = System.nanoTime(); f(); return (System.nanoTime() - t) / 1_000_000 }
        val d = File(app, "s").apply { mkdirs() }.path; File("$d/f").writeText("x")
        // Hangs on any step about "stuck", as a storage that has gone away would.
        val slow = "while IFS= read -r l; do case \"\$l\" in *stuck*) sleep 100 ;; *) eval \"\$l\" ;; esac; done"
        var started = 0
        KeptShell(script, longestMs = 700) { started++; ShizukuLike(ProcessBuilder("sh", "-c", slow).start()) }.use { k ->
            val s = RootStore(File(app, "cache"), sh = k::ask)
            assertEquals(1, s.list(d).size)
            val took = ms { val e = assertThrows(java.io.IOException::class.java) { s.list("$d/stuck") }; assertFalse("root is there", e is NoRoot) }
            assertTrue("$took ms", took in 600..5_000)
            assertEquals("the next one goes on", 1, s.list(d).size); assertEquals(2, started)
        }
        // Root that asks somebody who isn't there, a `su` that says no, and a start that hangs: no root, soon.
        for (start in listOf<() -> Process?>({ ProcessBuilder("sleep", "100").start() }, { ProcessBuilder("sh", "-c", "echo Permission denied; exit 1").start() }, { Thread.sleep(100_000); null }))
            KeptShell(script, longestMs = 500, start = start).use { k ->
                val took = ms { assertThrows(NoRoot::class.java) { RootStore(File(app, "cache"), sh = k::ask).list(d) } }
                assertTrue("$took ms", took < 5_000)
            }
    }

    /** The build that tries this with made-up saves: root is let near nothing else. */
    @Test fun theFence() {
        val mine = listOf(File("/data/media/0/check"), File("/data/user/0/app/cache/saves"))
        fun ok(vararg a: String) = fence(a.asList(), mine)
        ok("list", "/data/media/0/check"); ok("move", "/data/media/0/check/a", "/data/media/0/check/b", "work"); ok("users", "/data/media/0/check/u", "0100ABCD12340000")
        ok("read", "/data/media/0/check/a", "/data/user/0/app/cache/saves/read1", "/data/user/0/app/cache/saves")
        for (bad in listOf("/", "/data/media/0/check2", "/data/media/0/Android/data", "/data/media/0/check/../x", "/data/media/0/check/./x", "x/y"))
            assertThrows(bad, java.io.IOException::class.java) { ok("list", bad) }
        assertThrows(java.io.IOException::class.java) { ok("move", "/data/media/0/check/a", "/data/media/0/ROMs/a") }
    }

    // --- Where saves are ----------------------------------------------------------------------------------------------

    private fun plain(cfg: String?) = PlainSaves(File(tmp.root, "sd"), { cfg })
    private fun at(f: Found) = (f as Found.Save).save.parts.first().path.removePrefix(tmp.root.path + "/")
    private fun rom(p: String = "sd/ROMs/gba/My Game (EU).gba") = File(tmp.root, p).apply { parentFile!!.mkdirs(); writeText("r") }

    /** PlayStation: the card RetroArch keeps for the game is found, and one just formatted is known to hold nothing. */
    @Test fun playStationCards() {
        val roms = File(tmp.root, "sd/ROMs"); val r = rom("sd/ROMs/psx/My Game.chd")
        fun ask(core: String) = plain("savefile_directory = \"${File(tmp.root, "sd").path}/s\"").retroArch("psx", "com.retroarch.aarch64", core, r, roms)
        assertEquals(Found.Not(Found.Why.Emulator), ask("mednafen_psx_hw"))
        val save = (ask("pcsx_rearmed") as Found.Save).save
        val card = ByteArray(Ps1Card.SIZE).also { c -> c[0] = 'M'.code.toByte(); c[1] = 'C'.code.toByte(); c[127] = 0x0E; for (i in 1..15) c[i * 128] = 0xA0.toByte() }
        fun blank(bytes: ByteArray): Boolean {
            File(save.parts.first().path).apply { parentFile!!.mkdirs(); writeBytes(bytes) }
            return PlainSaves.blanks().blank(LocalSave(PlainStore(), save) { "0" }.read()!!)
        }
        assertTrue(blank(card))
        assertFalse(blank(card.copyOf().also { it[128] = 0x51 }))
    }

    @Test fun melonDsAndItsDualScreenFork() {
        for (p in listOf("me.magnum.melonds", "me.magnum.melonds.dev", "me.magnum.melondualds")) assertTrue(p, PlainSaves.isBeside(p))
        for (p in listOf("com.dsemu.drastic", "com.retroarch.aarch64", "me.magnum.other")) assertTrue(p, !PlainSaves.isBeside(p))
        val roms = File(tmp.root, "sd/ROMs"); val r = File(roms, "nds/Owl Night (EU).nds").apply { parentFile!!.mkdirs(); writeText("g") }
        assertEquals("nothing saved yet", Found.Not(Found.Why.PlayFirst), plain(null).beside("nds", "me.magnum.melondualds", r, roms))
        val sav = File(roms, "nds/Owl Night (EU).sav").apply { writeText("s") }
        assertEquals(sav.path, tmp.root.path + "/" + at(plain(null).beside("nds", "me.magnum.melondualds", r, roms)))
    }

    @Test fun retroArchFolders() {
        val sd = File(tmp.root, "sd").path; val roms = File(tmp.root, "sd/ROMs"); val r = rom()
        fun ask(cfg: String?) = plain(cfg).retroArch("gba", "com.retroarch.aarch64", "mgba", r, roms)
        assertEquals("sd/RetroArch/saves/mGBA/My Game (EU).srm", at(ask("savefile_directory = \"$sd/RetroArch/saves\"")))
        assertEquals("sd/s/gba/My Game (EU).srm", at(ask("savefile_directory = \"$sd/s\"\nsort_savefiles_enable = \"false\"\nsort_savefiles_by_content_enable = \"true\"")))
        assertEquals("sd/s/gba/mGBA/My Game (EU).srm", at(ask("savefile_directory = \"$sd/s\"\nsort_savefiles_by_content_enable = \"true\"")))
        assertEquals("sd/ROMs/gba/My Game (EU).srm", at(ask("savefiles_in_content_dir = \"true\"")))
        assertEquals("sd/ROMs/gba/My Game (EU).srm", at(ask("savefile_directory = \"\"")))
        // The app's own folder: not Tandem's to read.
        assertEquals(Found.Not(Found.Why.Emulator), ask("savefile_directory = \"$sd/Android/data/com.retroarch.aarch64/files/saves\""))
        // Without the settings: only where a save is, and only when it is in one place.
        assertEquals(Found.Not(Found.Why.Settings), ask(null))
        val here = File(sd, "RetroArch/saves/mGBA/My Game (EU).srm").apply { parentFile!!.mkdirs(); writeText("s") }
        assertEquals(here.path, tmp.root.path + "/" + at(ask(null)))
        File(sd, "RetroArch/saves/My Game (EU).srm").writeText("t")
        assertEquals(Found.Not(Found.Why.Settings), ask(null))
        assertEquals(Found.Not(Found.Why.Emulator), plain(null).retroArch("dreamcast", "com.retroarch.aarch64", "flycast", r, roms))
        assertEquals(Found.Not(Found.Why.Emulator), plain(null).retroArch("segacd", "com.retroarch.aarch64", "genesis_plus_gx", r, roms))
    }

    @Test fun namesOnThePc() {
        assertEquals(PlainSaves.id("gba", "My Game (EU)"), PlainSaves.id("gba", "my game (eu)"))
        val all = listOf("My Game (EU)", "My Game [EU]", "日本", "..", "a/b", "é", "e").map { PlainSaves.id("gba", it) }
        assertEquals(all.size, all.toSet().size)
        assertTrue(all.all { Regex("[a-z0-9-]+").matches(it) })
    }

    // --- Switch ------------------------------------------------------------------------------------------------------

    private val t = "0100ABCD12340000"; private val u1 = "1".repeat(32); private val u2 = "2".repeat(32); private val none = SwitchSaves.NOBODY
    private fun parts(f: Found) = (f as Found.Save).save.parts.map { it.name to it.path.removePrefix(app.path + "/") }

    @Test fun edenAndPeanutsPlaces() {
        val s = root(); val d = app.path; val chosen = HashMap<String, String>()
        fun eden(title: String = t) = SwitchSaves(s, chosen, "$d/ROMs").eden(title, "eden", "$d/eden")
        assertEquals("no account yet", Found.Not(Found.Why.PlayFirst), eden())
        s.put("$d/eden/$u1/other/f", "x")
        assertEquals(listOf("save" to "eden/$u1/$t"), parts(eden()))
        s.put("$d/eden/$u2/$t/f", "mine")
        assertEquals(listOf("save" to "eden/$u2/$t"), parts(eden()))
        // Another account's save grows larger: the game goes on with the one it had.
        s.put("$d/eden/$u1/$t/f", "x".repeat(200_000)); s.put("$d/eden/$none/$t/g", "dev")
        assertEquals(listOf("save" to "eden/$u2/$t", "device" to "eden/$none/$t"), parts(eden()))
        s.put("$d/eden/$none/0100000000001000/f", "only the console's")
        assertEquals(listOf("save" to "eden/$none/0100000000001000"), parts(eden("0100000000001000")))
        fun pea() = SwitchSaves(s, chosen, "$d/ROMs").peanuts(t, "pea", "$d/pea", "3".repeat(32))
        assertEquals(listOf("save" to "pea/$t"), parts(pea()))
        s.put("$d/pea/${t}_device/f", "x")
        assertEquals(listOf("save" to "pea/$t", "device" to "pea/${t}_device"), parts(pea()))
        val acnh = SwitchSaves(s, chosen, "$d/ROMs").eden(io.github.zahakj.tandem.AcnhSave.TITLE, "eden", "$d/eden") as Found.Save
        assertEquals("eden/$none/${io.github.zahakj.tandem.AcnhSave.TITLE}", parts(acnh).single().second)
        assertEquals(AcnhPortable.PORTABLE, acnh.save.shared)
    }

    /** A part that a stopped swap has moved out still belongs to the save, and so does the account it was. */
    @Test fun aPartOnItsWay() {
        val s = root(); val d = app.path; val chosen = HashMap<String, String>()
        fun pea() = SwitchSaves(s, chosen, "$d/ROMs").peanuts(t, "pea", "$d/pea", "3".repeat(32))
        fun eden() = SwitchSaves(s, chosen, "$d/ROMs").eden(t, "eden", "$d/eden")
        s.put("$d/pea/$t/f", "x"); s.put("$d/eden/$u1/other/f", "x"); s.put("$d/eden/$none/$t/g", "dev"); chosen["eden/$t"] = u2
        val home = "$d/ROMs/tandem/saves/switch-${t.lowercase()}"
        s.put("$home/pea/old/device/f", "x"); assertEquals("nothing under way", 1, parts(pea()).size)
        s.put("$home/pea/journal", "x")
        assertEquals(listOf("save" to "pea/$t", "device" to "pea/${t}_device"), parts(pea()))
        s.put("$home/eden/old/save/f", "x"); s.put("$home/eden/journal", "x")
        assertEquals(listOf("save" to "eden/$u2/$t", "device" to "eden/$none/$t"), parts(eden()))
        assertEquals(setOf("switch-${t.lowercase()}"), LocalSave.halfDone(listOf(File("$d/ROMs"))))
    }

    /** The same made-up game in Eden on one device and in Peanuts on another, by way of a PC, there and back: byte for byte. */
    @Test fun thereAndBack() {
        val s = root { "/pea/" in it }; val d = app.path
        val pcDir = File(tmp.root, "pc").apply { mkdirs() }
        val pc = object : SaveStore {
            val p = PlainStore(); fun at(x: String) = if (x.isEmpty()) pcDir.path else "${pcDir.path}/$x"
            override fun list(dir: String) = p.list(at(dir)); override fun read(path: String) = p.read(at(path))
            override fun write(path: String, data: java.io.InputStream) = p.write(at(path), data); override fun delete(path: String) = p.delete(at(path))
        }
        val id = (SaveEngine.setUp(pc, "a".repeat(32)) as SetUp.Created).id
        fun engine(dev: String) = SaveEngine(pc, s, Device(dev.repeat(16), dev), id, SwitchSaves.converters())
        val chosen = HashMap<String, String>()
        fun a() = (SwitchSaves(s, chosen, "$d/A/ROMs").eden(t, "eden", "$d/eden") as Found.Save).save
        fun b() = (SwitchSaves(s, chosen, "$d/B/ROMs").peanuts(t, "pea", "$d/pea", "3".repeat(32)) as Found.Save).save
        s.put("$d/eden/$u1/$t/slot0/data.bin", "first"); s.put("$d/eden/$u1/$t/sys", "s")
        assertTrue(engine("a").sync(a()) is Outcome.Uploaded)
        File(d, "pea").mkdirs()
        assertTrue(engine("b").sync(b()) is Outcome.Downloaded)
        assertEquals("first", s.text("$d/pea/$t/slot0/data.bin")); assertEquals("first", s.text("$d/pea/$t.work/slot0/data.bin"))
        s.put("$d/pea/$t/slot0/data.bin", "second")
        assertTrue(engine("b").sync(b()) is Outcome.Uploaded)
        assertTrue(engine("a").sync(a()) is Outcome.Downloaded)
        assertEquals("second", s.text("$d/eden/$u1/$t/slot0/data.bin")); assertEquals("s", s.text("$d/eden/$u1/$t/sys"))
        assertTrue(engine("a").sync(a()) is Outcome.Same)
    }
}
