package io.github.zahakj.tandem

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** What a debug build refuses to change (TestGuard.kt). That the app's own code goes by it is RealFilesTest's. */
class TestGuardTest {
    @get:Rule val tmp = TemporaryFolder()
    @After fun end() { TestGuard.standIn = null }

    private val own = BuildConfig.APPLICATION_ID

    @Test fun realFilesByEveryName() {
        for (p in listOf(
            "/storage/emulated/0/ROMs", "/storage/emulated/0", "/storage/1234-ABCD/ROMs/gba/a.gba", "/sdcard/ROMs/a", "/sdcard", "/storage/self/primary/DCIM/a",
            "/mnt/sdcard/a", "/mnt/media_rw/1234-ABCD/a", "/mnt/user/0/primary/a", "/mnt/user/0/emulated/0/a", "/mnt/runtime/write/emulated/0/a", "/data/media/0/ROMs/a", "/data/media/0",
            "/", "/storage", "/storage/emulated", "/data", "/data/media", "/data/data", "/data/data/org.other.app/files/a", "/data/user/0/org.other.app", "/data/user_de/0/org.other.app/a",
            "/storage/emulated/0/Android/data/$own/../org.other.app/a", "/storage/emulated/0/Android/data", "/storage/emulated/0/Android/data/${own}2/a", "/storage/emulated/0/TandemTest2/a",
            "/storage/emulated/0/ROMs/TandemTest/a", "/storage/emulated/0/TandemTest/../ROMs/a", "//storage//emulated/0/./ROMs/a", "/storage/emulated/TandemTest",
        )) assertFalse(p, TestGuard.allows(p))
        for (p in listOf(
            "/storage/emulated/0/Android/data/$own/files/save-check/one", "/data/media/0/Android/data/$own/files/save-check/one/ROMs/a", "/storage/1234-ABCD/Android/data/$own/files/a",
            "/storage/emulated/0/Android/media/$own", "/storage/emulated/0/TandemTest/ROMs/a", "/sdcard/TandemTest", "/storage/1234-ABCD/TandemTest/a", "/data/user/0/$own/cache/a", "/data/data/$own/files/a",
            "/data/local/tmp/a", "/tmp/junit/a", "/home/x/a",
        )) assertTrue(p, TestGuard.allows(p))
    }

    @Test fun commandsThatChangeThem() {
        for (l in listOf(
            "rm -rf -- /storage/emulated/0/ROMs", "'rm' '-f' '/sdcard/a b'", "rm -rf /sdcard/*", "rm -rf /s*", "rm -rf /{sdcard,x}", "rm -rf \"/sdcard/a\"", "ls; rm /sdcard/a", "ls && rm /sdcard/a", "echo $(rm /sdcard/a)",
            "echo \"`rm /sdcard/a`\"", "echo \"a $(rm /sdcard/a) b\"; ls", "echo \"$(ls)\"; rm /sdcard/a", "su -c 'rm /sdcard/a'", "su -c \"sh -c 'rm /sdcard/a'\"", "su 0 rm /sdcard/a", "toybox rm /sdcard/a", "/system/bin/rm /sdcard/a", "X=1 rm /sdcard/a", "cd /sdcard && rm -rf ROMs",
            "rm -rf \"\$1\"", "rm -rf storage/emulated/0", "mv /sdcard/a /data/local/tmp/a", "mv /data/local/tmp/a /sdcard/a", "cp /data/local/tmp/a /sdcard/a", "cp -t /sdcard /data/local/tmp/a", "echo x > /sdcard/a", "echo x >>/sdcard/a", "echo x 2>/sdcard/a",
            "dd if=/dev/zero of=/sdcard/a", "tee /sdcard/a", "truncate -s 0 /sdcard/a", "sed -i s/a/b/ /sdcard/a", "find /sdcard/ROMs -name x -delete", "find /sdcard -exec rm {} ;", "chmod -R 000 /sdcard/ROMs",
            "sh /data/user/0/$own/files/save-store.sh delete /data/data/org.other.app/files/a", "'su' '-c' ''\\''sh'\\'' '\\''/x/save-sync.sh'\\'' '\\''install'\\'' '\\''/x'\\'' '\\''/data/media/0/ROMs/a'\\'''",
            "sh /x/save-store.sh \"$1\" /data/data/org.other.app/files", "sh /x/save-store.sh $(echo delete) /x", "sh /x/save-sync.sh stage /data/data/org.other.app/files/a /data/user/0/$own/cache/a /data/user/0/$own/cache/b",
            "sh /data/user/0/$own/files/other.sh", "sh /sdcard/Download/a.sh", "ls; . /sdcard/a.sh", "content delete --uri content://media/external/file", "if true; then rm /sdcard/a; fi",
        )) assertTrue(l, TestGuard.changes(l))
        for (l in listOf(
            "ls /sdcard/ROMs", "cat /sdcard/Android/data/org.other.app/files/retroarch.cfg", "cat /sdcard/a 2>/dev/null", "ls /sdcard 2>&1", "mkdir -p /sdcard/ROMs/screenshots", "rm -rf /sdcard/TandemTest/ROMs", "rm -rf /sdcard/TandemTest/*",
            "rm -rf '/storage/emulated/0/Android/data/$own/files/x'", "cp /sdcard/ROMs/a /data/user/0/$own/files/a", "find /sdcard/ROMs -name '*.gba'", "dumpsys window", "echo 'rm /sdcard/a'", "echo 1 > /sys/class/x", "pm install -S 100",
            "sh /data/user/0/$own/files/save-store.sh list /data/data/org.other.app/files", "sh /x/save-store.sh read /data/data/org.other.app/files/a /data/user/0/$own/cache/a /data/user/0/$own/cache",
        )) assertFalse(l, TestGuard.changes(l))
        assertThrows(IOException::class.java) { TestGuard.start(ProcessBuilder("rm", "-f", "/storage/emulated/0/a")) }
        assertThrows(IOException::class.java) { TestGuard.script("save-store.sh", listOf("move", "/data/data/org.other.app/files/a", "/data/data/org.other.app/files/b")) }
        TestGuard.script("save-store.sh", listOf("users", "/data/data/org.other.app/files", "0100"))
    }

    /** What Tandem asks of a handheld all day goes on in a debug build. */
    @Test fun itsOwnCommandsGoOn() {
        for (c in listOf(
            listOf("sh", "-c", io.github.zahakj.tandem.access.Rules.STORAGE, "sh", "/storage/emulated/0/Android", "org.other.app"),
            listOf("sh", "-c", SleepFreeze.GUARD, "guard", "100", "101"), listOf("sh", "-c", FocusGuard.COMMAND), listOf("sh"), listOf("su"),
            listOf("sh", "-c", "exec env CLASSPATH='/data/app/x/base.apk' app_process / io.github.zahakj.tandem.ShellTool content 0 5"),
            listOf("sh", "-c", "pm default-state a/b >/dev/null 2>&1 || pm enable a/b >/dev/null 2>&1; echo done"), listOf("su", "-c", "p=$(pidof a); [ -n \"\$p\" ] && kill \$p; echo done"),
            listOf("sh", "-c", "echo 90 > /sys/class/backlight/b/brightness"), listOf("cat", "/sdcard/Android/data/org.other.app/files/retroarch.cfg"), listOf("su", "-c", "am force-stop org.other.app"),
        )) TestGuard.command(c)
        assertFalse(TestGuard.changes("exec 2>/dev/null\n"))
    }

    /** The handheld's own root access runs the scripts by their whole text (access/Helper.kt): what counts is the step asked for. */
    @Test fun aScriptByItsText() {
        val real = "/data/data/org.other.app/files/save"; val mine = "/data/user/0/$own/cache/save"; val old = "/data/media/0/ROMs/tandem/save-sync/backups/a"
        val text = listOf("save-store.sh", "save-sync.sh", "app-games.sh").associateWith { File("src/main/assets/$it").readText() }
        fun run(name: String, vararg args: String) = TestGuard.command(listOf("sh", "-c", text.getValue(name), name) + args)
        run("save-store.sh", "list", real); run("save-store.sh", "users", real, "0100"); run("save-store.sh", "read", real, mine, mine); run("save-store.sh", "delete", mine)
        run("save-sync.sh", "users", real, "0100"); run("save-sync.sh", "age", real); run("save-sync.sh", "stage", mine, "$mine.stage", mine); run("save-sync.sh", "install", mine, "$mine.new", "$mine.kept", "none")
        run("app-games.sh", "stat", real); run("app-games.sh", "read", real); run("app-games.sh", "copy", mine, mine, real, "a")
        for (f in listOf<() -> Unit>(
            { run("save-store.sh", "write", mine, real) }, { run("save-store.sh", "delete", real) }, { run("save-store.sh", "move", mine, real) }, { run("save-store.sh", "move", real, mine) },
            { run("save-store.sh", "touch", real) }, { run("save-store.sh", "read", real, "/sdcard/a", mine) }, { run("save-sync.sh", "install", mine, real, old, "none") },
            { run("save-sync.sh", "install", mine, mine, old, "none") }, { run("save-sync.sh", "stage", real, "/sdcard/a", mine) }, { run("app-games.sh", "copy", "/sdcard/a", mine, real, "a") },
            // It puts a save back that was set aside, before it copies.
            { run("save-sync.sh", "stage", real, mine, mine) }, { run("save-sync.sh", "install", real, mine, "$mine.kept", "none") }, { run("save-sync.sh", "install", mine, mine, "$mine.kept/../../../org.other.app/a", "none") },
            // What nobody told it of.
            { run("save-store.sh", "mend", real) }, { run("save-sync.sh", "read", real) }, { TestGuard.script("save-new.sh", listOf("list", real)) }, { TestGuard.script("save-new.sh", emptyList()) },
            { run("app-games.sh", "copy", mine, mine, real, "../../../org.other.app/a") }, { run("app-games.sh", "copy", mine, mine, real, "a", real, "../b") },
            // Beside its own folder is another app's.
            { run("save-store.sh", "delete", "/data/user/0/$own") }, { run("save-store.sh", "delete", "/sdcard/TandemTest") },
        )) assertThrows(IOException::class.java) { f() }
    }

    /** A link in the app's own folder leads to a real one: the link may go, what it leads to stays. */
    @Test fun linksLeadNowhere() {
        val storage = tmp.newFolder("storage").canonicalFile
        TestGuard.standIn = storage.path
        val game = File(storage, "ROMs/a.gba").apply { parentFile!!.mkdirs(); writeText("real") }
        val home = File(storage, "Android/data/$own/files").apply { mkdirs() }
        val link = File(home, "link"); Files.createSymbolicLink(link.toPath(), game.parentFile!!.toPath())
        assertFalse(TestGuard.delete(File(link, "a.gba")))
        assertThrows(IOException::class.java) { TestGuard.writeText(File(link, "a.gba"), "x", Charsets.UTF_8) }
        assertThrows(IOException::class.java) { TestGuard.link(game.path, File(home, "second").path) }
        TestGuard.deleteRecursively(home)
        assertEquals("real", game.readText())
        assertFalse(home.exists())
    }

    @Test fun ownFilesOverRealOnes() {
        val storage = tmp.newFolder("storage").canonicalFile
        TestGuard.standIn = storage.path
        val game = File(storage, "ROMs/a.gba").apply { parentFile!!.mkdirs(); writeText("real") }
        val mine = File(storage, "TandemTest/a.gba").apply { parentFile!!.mkdirs(); writeText("made up") }
        assertFalse(TestGuard.renameTo(mine, game))
        assertThrows(IOException::class.java) { TestGuard.copyTo(mine, game, true, 1024) }
        assertThrows(IOException::class.java) { TestGuard.`copyRecursively$default`(mine.parentFile!!, game.parentFile!!, true, null, 4, null) }
        // A new look among those of the player's own Tandem.
        val look = File(storage, "ROMs/tandem/themes/Look")
        assertThrows(IOException::class.java) { TestGuard.`copyRecursively$default`(mine.parentFile!!, look, false, null, 6, null) }
        assertFalse(TestGuard.renameTo(mine.parentFile!!, look))
        assertFalse(look.exists())
        assertFalse(TestGuard.deleteRecursively(storage))
        assertEquals("real", game.readText())
        assertEquals("made up", mine.readText())
        // A new name beside it is fine, and that file may go again.
        val new = File(storage, "ROMs/b.gba")
        assertTrue(TestGuard.renameTo(mine, new))
        assertTrue(TestGuard.delete(new))
    }
}
