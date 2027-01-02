package io.github.zahakj.tandem.access

import io.github.zahakj.tandem.BuildConfig
import io.github.zahakj.tandem.CompanionPanel
import io.github.zahakj.tandem.FocusGuard
import io.github.zahakj.tandem.monitor.AynPanel
import io.github.zahakj.tandem.monitor.FrameSource
import io.github.zahakj.tandem.monitor.PersistentShell
import io.github.zahakj.tandem.monitor.Probe
import io.github.zahakj.tandem.monitor.RetroidPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What the handheld's own device access does and refuses (access/Rules.kt). */
class RulesTest {
    private val me = BuildConfig.APPLICATION_ID
    private val apk = "/data/app/~~aB3-_x==/$me-9zQ==/base.apk"

    @Before fun installed() {
        Rules.own = apk; Rules.programs = "/data/app/~~aB3-_x==/$me-9zQ==/lib/arm64"
        Rules.known = setOf("dev.eden.eden_emulator", "dev.peanuts.native", "app.gamenative", "com.droiddeck.launcher", "org.citra.emu"); Rules.user = 0
    }

    private fun yes(vararg cmd: String) = assertTrue(cmd.joinToString(" "), Rules.shell(cmd.asList()))
    private fun no(vararg cmd: String) = assertFalse(cmd.joinToString(" "), Rules.shell(cmd.asList()))

    @Test fun theSticksGoToTheirMiddleAndNowhereElse() {
        yes("input", "joystick", "-d", "0", "motionevent", "MOVE", "0", "0")
        no("input", "joystick", "-d", "0", "motionevent", "MOVE", "1", "0")
        no("input", "joystick", "-d", "2", "motionevent", "MOVE", "0", "0")
        no("input", "joystick", "-d", "0", "motionevent", "MOVE", "0", "0", "0")
        no("input", "joystick", "-d", "0", "keyevent", "96")
        no("input", "joystick", "-d", "0", "motionevent", "DOWN", "0", "0")
        no("input", "touchscreen", "-d", "0", "motionevent", "MOVE", "0", "0")
        val line = listOf("input", "joystick", "-d", "0", "motionevent", "MOVE", "0", "0")
        no("cmd", *line.toTypedArray()); no("sh", "-c", line.joinToString(" "))
        assertFalse(Rules.root(line)); assertFalse(Rules.line(line.joinToString(" ")))
    }

    @Test fun whatTandemAsksIsAllowed() {
        yes("ps", "-A", "-o", "PID,NAME")
        yes("dumpsys", "activity", "activities")
        yes("sh", "-c", "dumpsys meminfo -c --oom; echo --tandem-split--; grep VmSwap /proc/[0-9]*/status")
        no("dumpsys", "meminfo", "org.dolphinemu.dolphinemu"); no("sh", "-c", "dumpsys meminfo -c --oom; echo --tandem-split--; grep VmSwap /proc/[0-9]*/status; id")
        yes("am", "force-stop", "com.retroarch.aarch64")
        yes("am", "display", "move-stack", "41", "2")
        yes("am", "start", "--display", "0", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME", "-p", me, "-f", "0x10000000")
        yes("am", "start", "--display", "0", "-n", "$me/io.github.zahakj.tandem.MainActivity", "-f", "0x10000000")
        yes("am", "start", "-n", "dev.peanuts.native/dev.peanuts.ctl.Command", "-e", "cmd", "list")
        yes("cat", "/sdcard/Android/data/dev.peanuts.native/files/ctl/library.json")
        yes("cat", "/storage/emulated/0/Android/data/com.retroarch/files/retroarch.cfg")
        yes("cat", "/vendor/usr/keylayout/Vendor_045e_Product_028e.kl")
        yes("settings", "put", "system", "performance_mode", "2")
        yes("settings", "put", "system", "peak_refresh_rate", "120.0")
        yes("settings", "put", "secure", "enabled_accessibility_services", "com.other/.Service:$me/io.github.zahakj.tandem.ControllerHomeService")
        yes("pm", "install", "-r", "--pkg", me, "-S", "28123456")
        yes("screencap", "-p", "-d", "4630946545580055169", "/storage/emulated/0/ROMs/screenshots/Pokémon Red 2026-12-25 13.02.11.png")
        yes("screencap", "-p", "-d", "4630946545580055169", "/storage/1A2B-3C4D/ROMs/tandem/notes/Zelda/shot 1.png")
        yes("screenrecord", "--display-id", "4630946545580055169", "--time-limit", "15", "--bit-rate", "12000000", "/storage/emulated/0/ROMs/clips/.recording.mp4")
        yes("rm", "-rf", "--", "/storage/emulated/0/Android/data/org.citra.emu/files/shaders cache")
        yes("rm", "-rf", "--", "/storage/emulated/0/Android/data/org.citra.emu/cache")
        yes("sh")
    }

    /** A network's name and password are the player's own words, whatever is in them; no shell ever reads them. */
    @Test fun aNetworksNameMayBeAnything() {
        yes("cmd", "wifi", "connect-network", "Tom's \"café\"; \$(id)", "wpa2", "p@ss 'word' ;&|")
        yes("cmd", "wifi", "connect-network", "网络", "open")
        yes("cmd", "wifi", "connect-network", "home", "wpa3", "secret", "-h")
        no("cmd", "wifi", "connect-network", "home", "root")
        no("cmd", "wifi", "remove-suggestion", "home")
    }

    @Test fun scriptsAreTandemsOwnOrRefused() {
        for (s in listOf(FocusGuard.COMMAND, CompanionPanel.WINDOWS, AynPanel.COMMAND, RetroidPanel.COMMAND)) {
            yes("sh", "-c", s)
            no("sh", "-c", "$s; id"); no("sh", "-c", "$s\nid"); no("sh", "-c", "id; $s")
        }
        yes("sh", "-c", "echo 812 > /sys/class/backlight/panel1-backlight/brightness")
        no("sh", "-c", "echo 812 > /data/x")
        yes("sh", "-c", io.github.zahakj.tandem.monitor.DevicePlan.script(listOf("fan_mode" to "4", "screen_focus_lock" to "1")))
        no("sh", "-c", io.github.zahakj.tandem.monitor.DevicePlan.script(listOf("fan_mode" to "4", "adb_enabled" to "1")))
        yes("sh", "-c", "CLASSPATH='$apk' app_process / io.github.zahakj.tandem.ShellTool 'focus' '41'")
        yes("sh", "-c", "CLASSPATH='$apk' app_process / io.github.zahakj.tandem.ShellTool 'clip' 'Pokémon Red' 'content://$me.shots/shots/a%20b.png' 'image/png'")
        val numbers = "CLASSPATH='$apk' app_process / io.github.zahakj.tandem.ShellTool 'numbers'"
        yes("sh", "-c", numbers)
        for (near in listOf("$numbers 'x'", "$numbers; id", numbers.replace("numbers", "number"), numbers.replace("base.apk", "other.apk"))) no("sh", "-c", near)
        assertFalse(Rules.root(listOf("sh", "-c", numbers)))
        // Another app's code, or a word that ends the quotes.
        no("sh", "-c", "CLASSPATH='/data/app/evil/base.apk' app_process / io.github.zahakj.tandem.ShellTool 'focus' '41'")
        no("sh", "-c", "CLASSPATH='$apk' app_process / io.github.zahakj.tandem.ShellTool 'focus' '41'; id '1'")
        no("sh", "-c", "id"); no("sh", "-c", ""); no("sh", "/sdcard/x.sh"); no("sh", "-c", "exit", "x")
        yes("sh", "-c", Rules.STORAGE, "sh", "/storage/emulated/0/Android", "org.citra.emu", "com.retroarch")
        no("sh", "-c", Rules.STORAGE, "sh", "/data/data", "org.citra.emu")
        no("sh", "-c", Rules.STORAGE, "sh", "/storage/emulated/0/Android", "../../..")
    }

    /** The permission to show and hide a game's own second screen in Eden Duo: for Tandem alone, those two by their whole names. */
    @Test fun edenDuosScreenAndNothingNearIt() {
        val both = listOf("io.github.zahakj.edenduo.permission.CONTROL_COMPANION", "dev.igawa6.edenduo.permission.CONTROL_COMPANION")
        assertEquals("what is asked for", both, io.github.zahakj.tandem.GameScreens.PACKAGES.map { "$it.permission.CONTROL_COMPANION" })
        for (p in both) {
            yes("pm", "grant", me, p)
            for (other in listOf("com.other", "$me.x", "x$me", me.dropLast(1), "io.github.zahakj.edenduo", "dev.igawa6.edenduo", "")) no("pm", "grant", other, p)
            for (near in listOf("${p}S", "$p.MORE", "x$p", p.dropLast(1), p.lowercase(), p.replace('.', 'x'), p.replaceFirst(".permission", "xpermission"), " $p", "$p ", "$p\n", "$p\u0000", "$p;id", "$p id", "$p,android.permission.READ_LOGS", "$p/${both[0]}")) no("pm", "grant", me, near)
            no("pm", "grant", me, p, p); no("pm", "grant", me, p, "--all-permissions"); no("pm", "grant", me); no("pm", "grant", "$me $p")
            no("pm", "grant", "--user", "10", me, p); no("pm", "grant", "--user", "0", me, p); no("pm", "--user", "10", "grant", me, p); no("pm", "grant", me, p, "--user", "10")
            no("pm", "revoke", me, p); no("pm", "grant", p, me); no("cmd", "package", "grant", me, p)
            no("sh", "-c", "pm grant $me $p"); assertFalse(Rules.root(listOf("pm", "grant", me, p))); assertFalse(Rules.line("pm grant $me $p"))
        }
        for (p in listOf("com.other.permission.CONTROL_COMPANION", "io.github.zahakj.edenduo.permission.OTHER", "dev.igawa6.edenduo.permission.*")) no("pm", "grant", me, p)
    }

    @Test fun everythingElseIsRefused() {
        no(); no("id"); no("su"); no("su", "-c", "id"); no("reboot"); no("setprop", "a", "b")
        no("am", "force-stop", me); no("am", "force-stop", "com.a; id"); no("am", "force-stop")
        no("am", "start", "-n", "com.other/.Main"); no("am", "broadcast", "-a", "x")
        no("pm", "grant", "com.other", "android.permission.RECORD_AUDIO"); no("pm", "grant", me, "android.permission.READ_LOGS")
        no("pm", "uninstall", "com.other"); no("pm", "install", "-r", "/sdcard/x.apk"); no("pm", "install", "-r", "-S", "28123456"); no("pm", "install", "-r", "--pkg", "com.other", "-S", "28123456"); no("pm", "install", "-r", "-d", "--pkg", me, "-S", "28123456")
        no("appops", "set", "com.other", "SYSTEM_ALERT_WINDOW", "allow")
        no("settings", "put", "global", "adb_enabled", "1"); no("settings", "put", "secure", "enabled_accessibility_services", "com.other/.S")
        no("cat", "/data/system/packages.xml"); no("cat", "/sdcard/Android/data/com.other/files/secret.txt")
        no("cat", "/a/../data/x.kl")
        no("rm", "-rf", "--", "/storage/emulated/0/Android/data/org.citra.emu")
        no("rm", "-rf", "--", "/storage/emulated/0/Android/data/org.citra.emu/files")
        no("rm", "-rf", "--", "/storage/emulated/0/Android/data/org.citra.emu/cache/../files")
        no("rm", "-rf", "--", "/storage/emulated/0/ROMs/cache"); no("rm", "-rf", "/")
        no("screencap", "-p", "-d", "1", "/data/local/tmp/x.png"); no("screencap", "-p", "-d", "1", "/sdcard/a/../../data/x.png")
        no("ps", "-A", "-o", "PID,NAME", "x"); no("ps\u0000", "-A", "-o", "PID,NAME")
    }

    @Test fun theControllerHelperIsTandemsOwn() {
        val exe = Rules.programs + "/libpadlink.so"
        yes(exe, "/dev/input/event3", "/dev/input/event11", "link", "k304:305", "a0:0:i:f128", "A304,305")
        no("/sdcard/libpadlink.so", "/dev/input/event3", "/dev/input/event11", "link")
        no(exe, "/dev/input/../block/sda", "/dev/input/event11", "link")
        no(exe, "/dev/input/event3", "/dev/input/event11", "run")
        Rules.programs = ""
        no("/libpadlink.so", "/dev/input/event3", "/dev/input/event11", "link")
    }

    /** What the Monitor and the Deck really say, as their own code writes it. */
    @Test fun theOpenShellKnowsItsLinesOnly() {
        fun yes(l: String) = assertTrue(l, Rules.line(l))
        fun no(l: String) = assertFalse(l, Rules.line(l))
        yes("exec 2>/dev/null"); yes("echo ${PersistentShell.END}"); yes("exit")
        yes(FrameSource.LIST)
        yes(FrameSource.latency("SurfaceView[org.a/b.C](BLAST)#123"))
        yes(Probe.command(listOf("SurfaceView[org.a/b.C](BLAST)#123", "gndrm-scanout#4")))
        yes("grep -H -v -e '^intr' -e '^softirq' /proc/stat /sys/devices/system/cpu/cpu*/cpufreq/scaling_cur_freq /sys/class/kgsl/kgsl-3d0/gpu_busy_percentage /proc/\$\$/stat")
        yes("grep -H '' /sys/class/thermal/thermal_zone*/type")
        yes("dumpsys window displays | grep -E 'mDisplayId=|mFocusedApp='")
        yes("IFS= read -r l < '/sdcard/Android/data/dev.peanuts.native/files/ctl/frames.json'; print -r -- \"\$l\"")
        yes(io.github.zahakj.tandem.DeckShell.key(66)); yes(io.github.zahakj.tandem.DeckShell.tap(10, 20)); yes(io.github.zahakj.tandem.DeckShell.hold(1, 2))
        yes(io.github.zahakj.tandem.DeckShell.scroll(500, 500, 2, 1080)!!)
        no("id"); no(""); no("exit; id"); no("grep -H '' /data/system/packages.xml"); no("grep -H '' /sys/../data/x")
        no("dumpsys SurfaceFlinger --latency 'a'; id; echo 'b'"); no(FrameSource.latency("x'; id; '"))
        no(Probe.command(listOf("a'; id; '")))
        no("grep -H '' /sys/a\$(id)"); no("grep -H '' /sys/a;id"); no("input -d 0 text 'a'")
    }

    private val app = { p: String -> p in setOf("dev.eden.eden_emulator", "dev.peanuts.native", "app.gamenative") }
    private fun root(name: String, vararg args: String, real: (String) -> String? = { it }) = Rules.script(name, args.asList(), app, real)

    @Test fun rootTouchesAppsFoldersOnly() {
        val save = "/data/media/0/Android/data/dev.eden.eden_emulator/files/nand/user/save/0000000000000000/00000000000000000000000000000001/01006F8002326000"
        val own = "/data/user/0/$me/cache"
        assertTrue(root("save-store.sh", "list", save))
        assertTrue(root("save-store.sh", "touch", save)); assertTrue(root("save-store.sh", "touch", save, "work"))
        assertFalse(root("save-store.sh", "touch", save, "-r")); assertFalse(root("save-store.sh", "touch")); assertFalse(root("save-store.sh", "touch", "/data/system"))
        assertTrue(root("save-store.sh", "read", "$save/main sav'e é.dat", "$own/saves/read1.tmp", "$own/saves"))
        assertTrue(root("save-sync.sh", "users", save, "."))
        assertTrue(root("app-games.sh", "copy", "$own/gamenative-db", own, "/data/data/app.gamenative/databases/db", "db"))
        // Not a script of Tandem's, a step it hasn't, or somewhere else.
        assertFalse(root("other.sh", "list", save)); assertFalse(root("save-store.sh", "format", save)); assertFalse(root("save-store.sh"))
        for (p in listOf("/", "/data/system", "/data/data", "/data/media/0/ROMs", "/system/bin/sh", "/data/user/0/$me/files", "/data/data/com.unknown.app/x",
            "/data/media/0/Android/data/dev.eden.eden_emulator", "$save/../../../../../../../../../../system", "/sdcard/x"))
            assertFalse(p, root("save-store.sh", "delete", p))
        assertFalse(root("save-store.sh", "users", save, "../x")); assertFalse(root("save-store.sh", "users", save, "-rf")); assertFalse(root("save-store.sh", "users", save, "a\nb"))
    }

    /** Both ways between Eden and Peanuts, in the words SaveSync.kt uses. */
    @Test fun aSaveGoesBothWays() {
        val title = "01006F8002326000"; val stage = "/data/user/0/$me/cache/save-sync/$title-0"
        val eden = "/data/media/0/Android/data/dev.eden.eden_emulator/files/nand/user/save/0000000000000000/00000000000000000000000000000001/$title"
        val peanuts = "/data/media/0/Android/data/dev.peanuts.native/files/saves/$title"
        val to = io.github.zahakj.tandem.SaveSync.install(stage, peanuts, title, true); val back = io.github.zahakj.tandem.SaveSync.install(stage, eden, title, false)
        assertEquals("work", to.last()); assertEquals("none", back.last())
        assertTrue(root("save-sync.sh", *to)); assertTrue(root("save-sync.sh", *back)); assertTrue(root("save-sync.sh", *back, "20"))
    }

    /** Every word has the shape its place in the step asks for; a script would work out a crafted number. */
    @Test fun everyWordHasItsShape() {
        val own = "/data/user/0/$me/cache"; val save = "/data/data/dev.eden.eden_emulator/files/save"; val kept = "/data/media/0/ROMs/tandem/save-sync/backups/01/eden"
        fun install(vararg last: String) = root("save-sync.sh", "install", "$own/save-sync/01", save, kept, *last)
        assertTrue(install("none", "20")); assertTrue(install("work"))
        for (keep in listOf("0", "a[\$(id)]", "1000", "-1", "", "٣", "20+1")) assertFalse(keep, install("none", keep))
        for (work in listOf("-", "yes", "", "work ")) assertFalse(work, install(work))
        assertFalse(install()); assertFalse(install("none", "20", "20"))
        assertFalse(root("save-sync.sh", "users", save, "0100")); assertFalse(root("save-sync.sh", "users", save)); assertFalse(root("save-sync.sh", "age", save, save))
        // A path where another belongs: Tandem's cache isn't a save, nor an app's folder Tandem's cache.
        assertFalse(root("save-store.sh", "write", save, "$own/x")); assertFalse(root("save-store.sh", "read", save, save, own))
        assertFalse(root("save-store.sh", "move", save, "$save-2", "none")); assertTrue(root("save-store.sh", "move", save, "$save-2", "work"))
        // Games are DroidDeck's and GameNative's only, and a copy's name is a name.
        val db = "/data/data/app.gamenative/databases/db"
        assertFalse(root("app-games.sh", "read", save)); assertFalse(root("app-games.sh", "copy", own, own, db)); assertTrue(root("app-games.sh", "copy", own, own, db, "a", db, "b"))
        for (n in listOf("..", ".", "-rf", "a/b", "")) assertFalse(n, root("app-games.sh", "copy", own, own, db, n))
    }

    /** "<folder>//" is the app's whole folder in another dress. */
    @Test fun noPartOfAPathIsEmpty() {
        for (p in listOf("/data/data/dev.eden.eden_emulator//", "/data/data/dev.eden.eden_emulator/", "/data/data/dev.eden.eden_emulator//files", "/data/data/dev.eden.eden_emulator/files/", "//data/data/dev.eden.eden_emulator/files"))
            assertFalse(p, root("save-store.sh", "delete", p))
        assertTrue(root("save-store.sh", "delete", "/data/data/dev.eden.eden_emulator/files"))
        no("rm", "-rf", "--", "/storage/emulated/0/Android/data/org.citra.emu//cache")
    }

    /** Another person's folders on the same handheld are not this one's. */
    @Test fun onePlayersFoldersOnly() {
        val here = "/data/user/0/dev.eden.eden_emulator/files"; val other = "/data/user/10/dev.eden.eden_emulator/files"
        assertTrue(root("save-store.sh", "list", here)); assertFalse(root("save-store.sh", "list", other)); assertFalse(root("save-store.sh", "list", here, real = { other }))
        assertFalse(root("save-store.sh", "list", "/data/media/10/ROMs/tandem/save-sync/backups"))
        Rules.user = 10
        assertTrue(root("save-store.sh", "list", other)); assertFalse(root("save-store.sh", "list", here)); assertFalse(root("save-store.sh", "list", "/data/data/dev.eden.eden_emulator/files"))
    }

    /** Only the emulators and game apps Tandem knows, though any app may be installed. */
    @Test fun otherAppsAreLeftAlone() {
        assertFalse(Rules.script("save-store.sh", listOf("list", "/data/data/com.bank.app/files"), { true }, { it }))
        no("rm", "-rf", "--", "/storage/emulated/0/Android/data/com.bank.app/cache")
        val listed = java.io.File("src/main/assets/platforms.json").readText().let(io.github.zahakj.tandem.monitor.KnownPlayers::packages)
        for (p in listOf("com.retroarch.aarch64", "org.dolphinemu.dolphinemu", "dev.eden.eden_emulator") + io.github.zahakj.tandem.PeanutsNative.PACKAGES) assertTrue(p, p in listed)
    }

    /** Letters and digits are the plain ones: Android's \w and \d take every script's. */
    @Test fun plainLettersOnly() {
        no("dumpsys", "meminfo", "org.dölphin.emu"); no("am", "display", "move-stack", "٤١", "2"); no("settings", "put", "system", "performance_mode", "٢")
        assertFalse(Regex("""\\[wd]""").containsMatchIn(java.io.File("src/main/java/io/github/zahakj/tandem/access/Rules.kt").readText()))
    }

    /** A process's own view of the files leads anywhere. */
    @Test fun noWayThroughProc() {
        for (p in listOf("/proc/self/root/data/system/packages.xml", "/proc/1/cwd/x", "/proc/*/root/x", "/proc/self/fd/3", "/proc/stat/../1/root")) assertFalse(p, Rules.line("grep -H '' $p"))
        assertTrue(Rules.line("grep -H '' /proc/meminfo /proc/pressure/memory"))
    }

    /** An emulator's folder may hold a link to anywhere: root doesn't follow it out. */
    @Test fun aLinkDoesntLeadRootAway() {
        val save = "/data/data/dev.eden.eden_emulator/files/save"
        assertFalse(root("save-store.sh", "delete", save, real = { "/data/system" }))
        assertFalse(root("save-store.sh", "delete", save, real = { "/data/data/dev.peanuts.native/files/save" }))
        // What can't be seen may be a link.
        assertFalse(root("save-store.sh", "delete", save, real = { null }))
        assertTrue(root("save-store.sh", "delete", save, real = { it.replace("/data/data/", "/data/user/0/") }))
        val cores = "/data/data/app.gamenative/cores"
        assertTrue(Rules.listed(cores, app) { it }); assertFalse(Rules.listed(cores, app) { null }); assertFalse(Rules.listed(cores, app) { "/data/system" }); assertFalse(Rules.listed(cores, { false }) { it })
    }

    @Test fun rootsFewCommands() {
        fun yes(vararg c: String) = assertTrue(c.joinToString(" "), Rules.root(c.asList()))
        fun no(vararg c: String) = assertFalse(c.joinToString(" "), Rules.root(c.asList()))
        yes("ls", "/data/data/com.retroarch.aarch64/cores"); no("ls", "/data/data/com.other/cores"); no("ls", "/data")
        yes("kill", "-STOP", "1234", "2345"); yes("kill", "-CONT", "1234"); no("kill", "-9", "1234"); no("kill", "-STOP", "1"); no("kill", "-STOP", "-1"); no("kill", "-STOP")
        yes("sh", "-c", AynPanel.RESTART); yes("sh", "-c", AynPanel.script(true)); yes("sh", "-c", AynPanel.SERVICES); no("sh", "-c", "id"); no("sh"); no("id")
        // The shell's own list is not root's.
        no("ps", "-A", "-o", "PID,NAME"); no("pm", "install", "-r", "--pkg", me, "-S", "1")
    }

    @Test fun theLineThatStartsTheHelper() {
        val token = "0123456789abcdef012345"
        val programs = apk.removeSuffix("/base.apk") + "/lib/arm64"
        assertEquals("$programs/libaccess.so s 0 $token >/dev/null 2>&1 </dev/null &", MakerService.line(programs, true, 0, token))
        assertEquals("$programs/libaccess.so r 10 $token >/dev/null 2>&1 </dev/null &", MakerService.line(programs, false, 10, token))
        // The longest path Android gives, and the service takes 255 bytes.
        val long = "/data/app/~~0123456789012345678901==/io.github.zahakj.tandem.savecheck-0123456789012345678901==/lib/arm64"
        assertTrue(MakerService.line(long, true, 10, token)!!.length <= MakerService.LONGEST)
        for (bad in listOf("/sdcard/lib/arm64", "/data/app/x;id/lib/arm64", "/data/app/\$(id)/lib/arm64", "/data/app/a b/lib/arm64", "/data/app/x/../../sdcard/lib/arm64", "/data/app/x/lib/arm64/..", ""))
            assertEquals(bad, null, MakerService.line(bad, true, 0, token))
        assertEquals(null, MakerService.line(programs, true, 0, "abc; id"))
    }

    /** The program that lets go of root gives the shell the groups the helper then looks for, and keeps for root what it allows. */
    @Test fun theProgramAndTheCheckAgree() {
        val c = java.io.File("src/access/letgo.c").readText()
        assertEquals(Rights.GROUPS.toList(), Regex("""groups\[] = \{([^}]+)}""").find(c)!!.groupValues[1].split(',').map { it.trim().toInt() })
        assertEquals(listOf(Rights.READPROC), Regex("""looks\[] = \{([^}]+)}""").find(c)!!.groupValues[1].split(',').map { it.trim().toInt() })
        assertEquals(Rights.KEPT_MASK, Regex("""KEPT 0x([0-9a-f]+)u""").find(c)!!.groupValues[1].toLong(16))
        assertTrue("\"" + Go::class.java.name + "\"" in c)
    }

    /** The helper is in the group that may read Android's logs, for the watch over a game: nothing Tandem asks for gets there. */
    @Test fun noCommandReadsALog() {
        val words = listOf(
            "logcat", "logcat -d", "logcat -b events -d", "/system/bin/logcat -d", "cmd log", "log hello", "dmesg", "bugreport", "bugreportz", "incidentd", "logwrapper logcat",
            "cat /dev/log/main", "cat /dev/log/events", "cat /dev/socket/logdr", "cat /dev/kmsg", "cat /proc/kmsg", "cat /sys/fs/pstore/console-ramoops-0", "cat /data/misc/logd/logcat", "cat /data/anr/x.txt",
            "dumpsys", "dumpsys dropbox", "dumpsys dropbox --print", "dumpsys logd", "dumpsys activity", "dumpsys activity exit-info", "dumpsys activity service x", "dumpsys activity activities -a", "dumpsys activity log x",
            "dumpsys window", "dumpsys package", "dumpsys display --log", "dumpsys input dump", "dumpsys meminfo", "dumpsys SurfaceFlinger", "cat /dev/log/main.kl/x", "am bug-report", "am dumpheap a.b /sdcard/x",
        ).map { it.split(' ') }
        for (w in words) { assertFalse("$w", Rules.shell(w)); assertFalse("$w as root", Rules.root(w)); assertFalse("$w in the shell", Rules.line(w.joinToString(" "))); assertFalse("$w by a shell", Rules.shell(listOf("sh", "-c", w.joinToString(" ")))) }
        for (p in listOf("/dev/log/main", "/dev/kmsg", "/proc/kmsg", "/sys/fs/pstore/console-ramoops-0", "/sys/f*/pstore/*", "/sys/*/pstore/*", "/sys/kernel/tracing/trace", "/sys/class/../fs/pstore/x", "/data/misc/logd/logcat"))
            assertFalse(p, Rules.line("grep -H '' $p"))
        assertFalse("the watch only by its own call", Rules.shell(listOf("/data/app/x/lib/arm64/libwatch.so", "a.b")))
        // And the root part isn't in that group at all.
        assertTrue(Rights.GROUPS.contains(1007)); assertEquals(3009, Rights.READPROC)
    }

    /** The watch over a game is told an app's name and nothing else. */
    @Test fun onlyAnAppIsWatched() {
        assertTrue(Rules.watched("org.azahar_emu.azahar"))
        for (bad in listOf("", "game", "a.b c", "a.b;c", "-s", "a.b/../c", "a.b\n", "*:I", "a." + "b".repeat(200))) assertFalse(bad, Rules.watched(bad))
    }

    /** The helper takes an install that names Tandem, and no other; Shizuku's stays what it was for everybody. */
    @Test fun installsByEitherWay() {
        assertTrue(Rules.shell(io.github.zahakj.tandem.Updates.installWords(true, 5)))
        assertEquals(listOf("pm", "install", "-r", "-S", "5"), io.github.zahakj.tandem.Updates.installWords(false, 5))
    }

    @Test fun aProgramsWholeFamily() {
        val all = mapOf(1 to 0, 10 to 1, 11 to 10, 12 to 11, 13 to 10, 20 to 1)
        assertEquals(setOf(11, 12, 13), Family.under(10, all).toSet())
        assertEquals(emptyList<Int>(), Family.under(20, all))
    }
}
