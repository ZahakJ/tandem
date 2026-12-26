package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

/** One of Tandem's root scripts as it is, but for its /data, which is one in [root]: made-up folders only. */
internal fun scriptIn(root: File, name: String): String {
    val real = listOf("src/main/assets/$name", "app/src/main/assets/$name").map(::File).first { it.isFile }.readText()
    check(real.lines().count { it == "base=/data" } == 1)
    return File(root, name).apply { writeText(real.replace("\nbase=/data\n", "\nbase='${root.path}/data'\n")) }.path
}

/** save-sync.sh on made-up saves, with what can go wrong on a handheld: cut short, full, links, folders that can't be looked into. */
class SaveSyncScriptTest {
    @get:Rule val tmp = TemporaryFolder()
    private val title = "0100ABCD12340000"
    private val data get() = File(tmp.root, "data")
    private val stage by lazy { File(data, "user/0/tandem/cache/save-sync/$title-0") }
    private val eden by lazy { File(data, "media/0/Android/data/eden/files/save/$title") }
    private val peanuts by lazy { File(data, "media/0/Android/data/peanuts/files/saves/$title") }
    private val kept get() = File(data, "media/0/ROMs/tandem/save-sync/backups/$title/peanuts")
    private val bin by lazy { File(tmp.root, "bin").apply { mkdirs() } }

    private fun run(vararg args: String): String {
        val path = System.getenv("PATH")
        // The script's own number, for a stand-in that ends it from deep inside.
        val p = ProcessBuilder(listOf("sh", "-c", "echo \$\$ > \"\$0\"; exec \"\$@\"", File(tmp.root, "pid").path, "sh", scriptIn(tmp.root, "save-sync.sh")) + args).redirectError(ProcessBuilder.Redirect.to(File("/dev/null")))
        p.environment()["PATH"] = "${bin.path}:$path"; p.environment()["REAL"] = path
        return p.start().let { it.inputStream.bufferedReader().readText().trim().also { _ -> it.waitFor() } }
    }
    /** [does] in place of the program [name]; the real one is reached with PATH="$REAL". */
    private fun instead(name: String, does: String) = File(bin, name).apply { writeText("#!/bin/sh\nPATH=\"\$REAL\"\n$does\n"); setExecutable(true) }
    private fun asBefore() { bin.listFiles()!!.forEach { it.delete() } }

    private fun File.save(text: String) = apply { File(this, "slot").mkdirs(); File(this, "slot/main.dat").writeText(text); File(this, "sys").writeText("s") }
    private fun File.text() = File(this, "slot/main.dat").takeIf { it.isFile }?.readText()
    private fun install(work: String = "none", keep: String = "20", dst: File = peanuts) = run("install", stage.path, dst.path, kept.path, work, keep)
    private fun backups() = kept.list().orEmpty().sorted()
    private fun beside() = peanuts.parentFile!!.list()!!.sorted()

    @Test fun bothWays() {
        eden.save("from eden"); File(data, "user/0/tandem/cache").mkdirs(); peanuts.parentFile!!.mkdirs()
        assertEquals("staged", run("stage", eden.path, stage.path, File(data, "user/0/tandem/cache").path))
        fun words(dst: File, to: Boolean) = SaveSync.install(stage.path, dst.path, title, to).also { it[3] = tmp.root.path + it[3] }
        assertTrue(run(*words(peanuts, true)).startsWith("synced"))
        assertEquals("from eden", peanuts.text()); assertEquals("from eden", File(peanuts.path + ".work").text())
        assertEquals(run("age", eden.path), run("age", peanuts.path))
        peanuts.save("from peanuts")
        run("stage", peanuts.path, stage.path, File(data, "user/0/tandem/cache").path)
        assertTrue(run(*words(eden, false)).startsWith("synced"))
        assertEquals("from peanuts", eden.text()); assertFalse(File(eden.path + ".work").exists())
        assertEquals("from eden", File(data, "media/0/ROMs/tandem/save-sync/backups/$title/eden").listFiles()!!.single().text())
    }

    /** Killed when the old save is set aside and the new one isn't there yet. */
    @Test fun cutShortBetweenTheMoves() {
        stage.save("new"); peanuts.save("old")
        instead("mv", "mv \"$@\"; case \"$2\" in *.old) kill -9 \$PPID ;; esac")
        assertFalse("synced" in install())
        assertFalse(peanuts.exists()); assertEquals("old", File(peanuts.path + ".old").text())
        // The next one can't go through either: the old save is back all the same.
        asBefore(); instead("cp", "echo 'No space left on device' >&2; exit 1")
        assertFalse("synced" in install()); assertEquals("old", peanuts.text()); assertEquals(listOf(title), beside())
        asBefore()
        assertTrue("synced" in install()); assertEquals("new", peanuts.text()); assertEquals(listOf(title), beside())
        assertTrue(backups().all { File(kept, it).text() == "old" })
    }

    /** Killed in the same place where there was no save before: the whole new one stays. */
    @Test fun cutShortWithoutAnOldOne() {
        stage.save("new"); peanuts.parentFile!!.mkdirs()
        instead("mv", "mv \"$@\"; case \"$2\" in *.new) kill -9 \$PPID ;; esac")
        install(); assertFalse(peanuts.exists()); asBefore()
        instead("cp", "exit 1"); install(); asBefore()
        assertEquals("new", peanuts.text()); assertEquals(listOf(title), beside())
    }

    /** An empty folder the app made meanwhile doesn't cost the one set aside. */
    @Test fun anEmptyOneIsNoSave() {
        stage.save("new"); peanuts.mkdirs(); File(peanuts.path + ".old").save("old")
        assertTrue("synced" in install()); assertEquals("old", File(kept, backups().single()).text())
    }

    /** Set aside when it was cut short, it counts as the save there is, for each step that asks. */
    @Test fun theOneAsideCounts() {
        val aside = File(peanuts.path + ".old").save("old"); File(aside, "slot/main.dat").setLastModified(1_700_000_000_000); File(aside, "sys").setLastModified(1_600_000_000_000)
        assertEquals("1700000000", run("age", peanuts.path)); peanuts.mkdirs(); assertEquals("1700000000", run("age", peanuts.path))
        assertEquals("saves", run("users", peanuts.parentFile!!.parent, title))
        assertEquals("staged", run("stage", peanuts.path, stage.path, File(data, "user/0/tandem/cache").apply { mkdirs() }.path))
        assertEquals("old", stage.text()); assertEquals("old", peanuts.text())
    }

    /** Cut short, and then the emulator made a blank save: nobody can tell which is wanted, so both are kept. */
    @Test fun aBlankOneMadeSince() {
        peanuts.save("blank"); File(peanuts.path + ".old").save("old"); stage.save("new")
        instead("cp", "exit 1"); assertFalse("synced" in install()); assertEquals("old", File(peanuts.path + ".old").text()); assertEquals("blank", peanuts.text()); asBefore()
        assertTrue("synced" in install(keep = "1"))
        assertEquals("both, whatever number is kept", setOf("old", "blank"), backups().map { File(kept, it).text() }.toSet()); assertEquals(listOf(title), beside())
    }

    /** Killed while the new one is read back in its place. */
    @Test fun cutShortReadingBack() {
        stage.save("new"); peanuts.save("old")
        // The backup before it reads the old one there too: let that pass.
        instead("mv", "mv \"\$@\"; case \"\$1\" in *.new) touch '${tmp.root}/placed' ;; esac")
        instead("cksum", "[ -e '${tmp.root}/placed' ] && kill -9 \$(cat '${tmp.root}/pid'); cksum \"\$@\"")
        assertFalse("synced" in install()); asBefore()
        assertEquals("new", peanuts.text()); assertEquals("old", File(peanuts.path + ".old").text())
        assertTrue("synced" in install()); assertEquals("new", peanuts.text()); assertEquals(listOf(title), beside())
        assertTrue(backups().any { File(kept, it).text() == "old" })
    }

    /** One that can't be read back and had nothing before it isn't left there. */
    @Test fun nothingUnread() {
        stage.save("new"); peanuts.parentFile!!.mkdirs()
        instead("mv", "mv \"\$@\"; case \"\$1\" in *.new) echo x >> \"\$2/sys\" ;; esac")
        assertFalse("synced" in install()); assertEquals(emptyList<String>(), beside())
    }

    /** The working copy is never the new one beside the old save. */
    @Test fun theWorkingCopyGoesBack() {
        val work = File(peanuts.path + ".work"); stage.save("new"); peanuts.save("old"); work.save("old work")
        instead("cp", "case \"\$3\" in */$title.sync) exit 1 ;; esac; cp \"\$@\"")
        assertFalse("synced" in install("work")); assertEquals("old", peanuts.text()); assertEquals("old work", work.text()); assertEquals(listOf(title, "$title.work"), beside())
        // Killed between the two: the next one makes them the same, and the old working copy is kept.
        instead("cp", "case \"\$3\" in */$title.sync) kill -9 \$(cat '${tmp.root}/pid') ;; esac; cp \"\$@\"")
        install("work"); assertEquals("new", work.text()); assertEquals("old", peanuts.text()); asBefore()
        assertTrue("synced" in install("work")); assertEquals("new", work.text()); assertEquals("new", peanuts.text()); assertEquals(listOf(title, "$title.work"), beside())
        assertTrue(backups().any { File(kept, it).text() == "old work" })
    }

    /** Two asked for at once go one after the other (Launcher.kt), and each finds a whole save. */
    @Test(timeout = 60_000) fun twoAtOnce() {
        peanuts.save("0"); val stages = (1..4).map { n -> File(data, "user/0/tandem/cache/save-sync/$n").save("$n") }
        instead("cp", "sleep 0.1; cp \"\$@\"")
        val said = java.util.Collections.synchronizedList(ArrayList<String>())
        stages.map { s -> kotlin.concurrent.thread { said += Shell.oneScript { run("install", s.path, peanuts.path, kept.path, "work", "20") } } }.forEach { it.join() }
        assertEquals(4, said.count { it.startsWith("synced") }); assertEquals(listOf(title, "$title.work"), beside())
        val last = peanuts.text()!!
        assertEquals(last, File(peanuts.path + ".work").text())
        assertEquals("each one that was there is kept", ((0..4).map { "$it" } - last).toSet(), backups().map { File(kept, it).text() }.toSet())
    }

    /** One that doesn't read back as it should gives its place back to the old one. */
    @Test fun readBack() {
        stage.save("new"); peanuts.save("old")
        instead("mv", "mv \"$@\"; case \"$1\" in *.new) echo x >> \"$2/sys\" ;; esac")
        assertFalse("synced" in install()); assertEquals("old", peanuts.text()); assertEquals("s", File(peanuts, "sys").readText()); assertEquals(listOf(title), beside())
    }

    @Test fun storageFull() {
        stage.save("new"); peanuts.save("old")
        // No room for the backup, half of which is there already.
        instead("cp", "mkdir -p \"$3\"; echo half > \"$3/half\"; echo 'No space left on device' >&2; exit 1")
        assertTrue(install().startsWith("failed")); assertEquals("old", peanuts.text()); assertEquals(emptyList<String>(), backups()); assertEquals(listOf(title), beside())
        // Room for that, but not for the new save.
        instead("cp", "case \"$3\" in *.sync) mkdir -p \"$3\"; echo half > \"$3/half\"; exit 1 ;; esac; cp \"$@\"")
        assertTrue(install("work").startsWith("failed")); assertEquals("old", peanuts.text()); assertEquals(1, backups().size); assertEquals(listOf(title), beside())
        instead("cp", "exit 1")
        eden.save("e"); assertTrue(run("stage", eden.path, stage.path, data.path + "/user/0/tandem/cache").startsWith("failed")); assertFalse(stage.exists())
    }

    /** What a link leads to is never read, copied, given away or deleted. */
    @Test fun aLinkInside() {
        val out = File(tmp.root, "out").apply { mkdirs(); File(this, "keep").writeText("k") }
        val before = Files.getPosixFilePermissions(out.toPath())
        stage.save("new"); peanuts.save("old"); Files.createSymbolicLink(File(peanuts, "link").toPath(), out.toPath())
        assertTrue(install().startsWith("failed")); assertEquals("old", peanuts.text()); assertEquals(emptyList<String>(), backups())
        File(peanuts, "link").delete(); Files.createSymbolicLink(File(stage, "link").toPath(), out.toPath())
        assertTrue(install().startsWith("failed")); assertEquals("old", peanuts.text())
        assertTrue(run("stage", stage.path, "${stage.path}2", data.path + "/user/0/tandem/cache").startsWith("failed"))
        // The save itself a link.
        File(stage, "link").delete(); peanuts.deleteRecursively(); Files.createSymbolicLink(peanuts.toPath(), out.toPath())
        assertTrue(install().startsWith("failed")); assertTrue(Files.isSymbolicLink(peanuts.toPath()))
        assertEquals("k", File(out, "keep").readText()); assertEquals(before, Files.getPosixFilePermissions(out.toPath()))
    }

    /** A folder that can't be listed may hold a save: it stays, and nothing says "no save". */
    @Test fun aFolderThatCantBeListed() {
        stage.save("new"); peanuts.save("old")
        assumeTrue(peanuts.setReadable(false, false) && peanuts.list() == null)
        try {
            assertTrue(install().startsWith("failed")); assertTrue(run("age", peanuts.path).startsWith("failed"))
            assertTrue(run("users", peanuts.parentFile!!.parent, title).startsWith("failed"))
        } finally { peanuts.setReadable(true, false) }
        assertEquals("old", peanuts.text()); assertEquals("0", run("age", peanuts.path + "-none"))
    }

    /** A file where the save should be is kept too. */
    @Test fun aFileInItsPlace() {
        stage.save("new"); peanuts.parentFile!!.mkdirs(); peanuts.writeText("a file")
        assertTrue("synced" in install()); assertEquals("new", peanuts.text()); assertEquals("a file", File(kept, backups().single()).readText())
    }

    @Test fun twoInOneSecond() {
        instead("date", "echo 20261225-120000"); peanuts.save("one")
        stage.save("two"); assertTrue("synced" in install()); stage.save("three"); assertTrue("synced" in install())
        assertEquals(listOf("20261225-120000", "20261225-120000-02"), backups())
        assertEquals(listOf("one", "two"), backups().map { File(kept, it).text() })
        assertEquals("nothing inside the first", setOf("slot", "sys"), File(kept, "20261225-120000").list()!!.toSet())
    }

    /** The oldest go, by name; what isn't a backup of ours stays, and the one just made does whatever the clock says. */
    @Test fun oldBackupsGo() {
        for (i in 10..15) File(kept, "202612$i-120000").save("$i")
        for (n in listOf("my own copy", "20261201", "2026-12-01", "20261201-120000.txt")) File(kept, n).save("mine")
        instead("date", "echo 20200101-000000"); stage.save("new"); peanuts.save("old")
        assertTrue("synced" in install(keep = "2"))
        assertEquals(setOf("20261214-120000", "20261215-120000", "20200101-000000", "my own copy", "20261201", "2026-12-01", "20261201-120000.txt"), backups().toSet())
        assertTrue(install(keep = "a[$(touch ${tmp.root}/ran)]").startsWith("failed")); assertFalse(File(tmp.root, "ran").exists())
        assertTrue(install(keep = "0").startsWith("failed")); assertTrue(install(work = "-").startsWith("failed"))
    }

    /** Nothing outside an app's folder and the kept saves, whatever the words. */
    @Test fun nowhereElse() {
        stage.save("new"); val out = File(tmp.root, "out").save("theirs")
        for (dst in listOf(out.path, "out", "", "/", "${peanuts.path}/../../../../../../../../out", "${data.path}/data/some.app", "${data.path}/data/some.app/", "${data.path}//data/some.app/x", "${data.path}/media/0/x/Android/data/some.app/y", "${data.path}/user/0x/some.app/y", "${data.path}/media/0/ROMs/x", "${data.path}/data/a;b/x")) {
            assertTrue(dst, run("install", stage.path, dst, kept.path, "none").startsWith("failed"))
            assertTrue(dst, run("install", stage.path, peanuts.path, dst, "none").startsWith("failed"))
            assertTrue(dst, run("stage", stage.path, dst, stage.parent).startsWith("failed"))
        }
        assertEquals("theirs", out.text()); assertEquals("new", stage.text())
    }

    @Test fun usersBiggestFirst() {
        val r = File(data, "media/0/Android/data/eden/files/save")
        for ((u, n) in listOf("A" to 9, "B" to 90_000)) File(r, "$u/$title").save("x".repeat(n))
        File(r, "C/$title").mkdirs(); File(r, "It's a user").mkdirs()
        assertEquals("B\nA", run("users", r.path, title)); assertEquals("", run("users", r.path + "-none", title))
    }
}
