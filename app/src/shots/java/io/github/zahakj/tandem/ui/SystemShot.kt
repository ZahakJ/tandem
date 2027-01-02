package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.AppMemory
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.CacheFolder
import io.github.zahakj.tandem.DeleteRules
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.MemInfo
import io.github.zahakj.tandem.MemoryMap
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.ProcLine
import io.github.zahakj.tandem.ProcState
import io.github.zahakj.tandem.RunningGame
import io.github.zahakj.tandem.SizedPath
import io.github.zahakj.tandem.StorageKind
import io.github.zahakj.tandem.StorageProbe
import io.github.zahakj.tandem.StorageReport
import io.github.zahakj.tandem.StorageRules
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.sin
import kotlin.random.Random

/**
 * The System app (SystemApp.kt) on made-up data: the Memory and Storage tabs at the Thor's top screen (1920×1080 px at
 * 369 dpi, 832×468 dp, under the top bar's 52 dp), and what the bottom screen shows for each (1080×1240 px, 468×538 dp),
 * in English and Arabic. The storage browser lists real (sparse) files made in Robolectric's shared storage. Only with
 * `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class SystemShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val gb = 1024L * 1024 * 1024
    private val mb = 1024L * 1024

    private fun art(name: String, w: Int, h: Int, seed: Int): String {
        val f = File(dir, "art/$name.png")
        if (f.isFile) return f.path
        f.parentFile!!.mkdirs()
        val r = Random(seed)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val a = android.graphics.Color.HSVToColor(floatArrayOf(r.nextFloat() * 360f, 0.55f, 0.85f))
        val b = android.graphics.Color.HSVToColor(floatArrayOf(r.nextFloat() * 360f, 0.7f, 0.35f))
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a, b, Shader.TileMode.CLAMP) })
        val t = Paint().apply { color = android.graphics.Color.WHITE; textSize = w / 7f; isAntiAlias = true; isFakeBoldText = true }
        c.drawText(name.take(8), w * 0.08f, h * 0.55f, t)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.path
    }

    /** A Switch game running in Eden, a PSP game Tandem knows, and their library. */
    private fun library(): Pair<Game, Game> {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx)
        val pfs = Platforms.all(ctx)
        val sw = pfs.first { it.id == "switch" }
        val psp = pfs.first { it.id == "psp" }
        val quest = Game(sw, File(Library.romsDir, "switch/Coral Quest.nsp"), "Coral Quest", null)
        val crisis = Game(psp, File(Library.romsDir, "psp/Owl Lane.iso"), "Owl Lane", null)
        Store.updateAll(mapOf(
            quest.key to { m: io.github.zahakj.tandem.data.GameMeta -> m.copy(box = art("Coral", 300, 300, 3)) },
            crisis.key to { m: io.github.zahakj.tandem.data.GameMeta -> m.copy(box = art("Owl", 300, 300, 5)) },
        ))
        Libraries.all = listOf(PlatformLibrary(sw, listOf(quest), ArtIndex(emptyList(), true, emptyList())), PlatformLibrary(psp, listOf(crisis), ArtIndex(emptyList(), true, emptyList())))
        return quest to crisis
    }

    private fun app(pkg: String, state: ProcState, vararg mbs: Long, uid: Int = 10_200) =
        AppMemory(pkg, mbs.mapIndexed { i, m -> ProcLine(1000 + i, uid, m * 1024, if (i == 0) pkg else "$pkg:p$i", m * 1024) }, state, uid, true)

    /** [on]: that game of a library already there, else one of its own. */
    internal fun fakeMemory(on: Game? = null) {
        val quest = on ?: library().first
        MemoryPage.still = true
        MemoryPage.info = MemInfo(total = 11_800 * mb, available = 4_700 * mb, free = 640 * mb, cached = 3_900 * mb, buffers = 30 * mb, swapTotal = 4 * gb, swapFree = 3_300 * mb)
        MemoryPage.history.clear()
        for (i in 0 until 60) MemoryPage.history.add(0.52f + 0.08f * sin(i / 7f) + (if (i > 44) 0.07f else 0f))
        val eden = RunningGame("dev.eden.eden_emulator", "Eden", quest, System.currentTimeMillis() - 3_600_000)
        val rows = listOf(
            MemRow(app("dev.eden.eden_emulator", ProcState.Background, 2_850, 310), "Eden", quest, eden, true, MemoryMap.Guard.Ok, true),
            MemRow(app("io.github.zahakj.tandem", ProcState.Front, 238), "Tandem", null, null, false, MemoryMap.Guard.Self, false),
            MemRow(AppMemory(MemoryMap.NATIVE, listOf(ProcLine(1, 0, 690 * 1024, "system_server", 690 * 1024), ProcLine(2, 0, 120 * 1024, "surfaceflinger", 120 * 1024)), ProcState.System, 0), null, null, null, false, MemoryMap.Guard.Core, false),
            MemRow(AppMemory(MemoryMap.KERNEL, listOf(ProcLine(0, 0, 0, "kernel", 780 * 1024)), ProcState.System, 0), null, null, null, false, MemoryMap.Guard.Core, false),
            MemRow(app("app.tidepool", ProcState.Cached, 412, 160, 90), "Tidepool", null, null, false, MemoryMap.Guard.Ok, true),
            MemRow(app("app.driftwood", ProcState.Active, 296), "Driftwood", null, null, false, MemoryMap.Guard.Ok, true),
            MemRow(app("com.android.systemui", ProcState.System, 270, uid = 10_090), "System UI", null, null, false, MemoryMap.Guard.Core, false),
            MemRow(app("com.retroarch.aarch64", ProcState.Cached, 188), "RetroArch", null, null, true, MemoryMap.Guard.Ok, true),
            MemRow(app("app.pebble", ProcState.Background, 172), "Pebble", null, null, false, MemoryMap.Guard.Ok, false),
            MemRow(app("app.keyboard", ProcState.Active, 120), "Keyboard", null, null, false, MemoryMap.Guard.Core, false),
        )
        MemoryPage.rows = rows
        MemoryPage.bulk = rows.filter { it.key == "app.tidepool" || it.key == "app.pebble" }
        MemoryPage.privileged = true
        MemoryPage.paused = false
    }

    internal fun fakeStorage(on: Game? = null) {
        if (on == null) library()
        StoragePage.still = true
        val roms = StorageProbe.rel(Library.romsDir) ?: "ROMs"
        // Real (sparse) files, so the browser lists something: sizes are what the scan would have found.
        val files = listOf("switch/Coral Quest.nsp" to 16_200L, "switch/Night Bloom.nsp" to 4_100L, "psp/Owl Lane.iso" to 1_700L, "ps2/Echo Shrine.iso" to 3_900L, "snes/Comet Courier.sfc" to 4L)
        for ((name, m) in files) {
            val f = File(StorageProbe.file(roms), name)
            f.parentFile!!.mkdirs()
            RandomAccessFile(f, "rw").use { it.setLength(m * mb) }
        }
        File(StorageProbe.file(roms), "downloaded_media/switch/covers").mkdirs()
        val dirs = mapOf(
            "" to 371 * gb, roms to 268 * gb, "$roms/switch" to 141 * gb, "$roms/ps2" to 62 * gb, "$roms/psp" to 21 * gb, "$roms/snes" to 300 * mb,
            "$roms/downloaded_media" to 19 * gb, "$roms/windows" to 38 * gb,
        )
        StoragePage.storageRules = StorageRules.build(
            listOf(roms), mapOf("$roms/switch" to "switch", "$roms/ps2" to "ps2", "$roms/psp" to "psp", "$roms/snes" to "snes", "$roms/windows" to "windows"),
            listOf("$roms/downloaded_media"), listOf("$roms/tandem"), listOf("ROMs", "Download", "DCIM"),
        )
        StoragePage.rules = DeleteRules(listOf(roms), listOf("$roms/tandem", "Android/data/io.github.zahakj.tandem"))
        val base = "/storage/emulated/0/Android/data"
        StoragePage.report = StorageReport(
            at = System.currentTimeMillis() - 4 * 60_000, total = 476 * gb, free = 105 * gb,
            kinds = mapOf(
                StorageKind.Games.name to 211 * gb, StorageKind.Pc.name to 38 * gb, StorageKind.Media.name to 19 * gb, StorageKind.Emulators.name to 27 * gb,
                StorageKind.Tandem.name to 900 * mb, StorageKind.Apps.name to 41 * gb, StorageKind.Other.name to 22 * gb,
            ),
            systems = listOf(SizedPath("$roms/switch", 141 * gb), SizedPath("$roms/ps2", 62 * gb), SizedPath("$roms/windows", 38 * gb), SizedPath("$roms/psp", 21 * gb), SizedPath("$roms/snes", 300 * mb)),
            dirs = dirs,
            largest = listOf(SizedPath("$roms/switch/Coral Quest.nsp", 16_200 * mb, System.currentTimeMillis() - 40L * 86_400_000), SizedPath("Download/Ubuntu.iso", 5_800 * mb)),
            caches = listOf(
                CacheFolder("$base/dev.eden.eden_emulator/files/shader", "dev.eden.eden_emulator", 2_300 * mb, System.currentTimeMillis() - 2L * 86_400_000),
                CacheFolder("$base/org.dolphinemu.dolphinemu/files/Cache", "org.dolphinemu.dolphinemu", 640 * mb, System.currentTimeMillis() - 70L * 86_400_000),
                CacheFolder("$base/xyz.aethersx2.android/files/cache", "xyz.aethersx2.android", 410 * mb, System.currentTimeMillis() - 45L * 86_400_000),
            ),
            privileged = true, complete = true,
        )
        StoragePage.stack.clear()
        StoragePage.focused = null
    }

    private fun content(screen: @androidx.compose.runtime.Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize()) { screen() } }
            }
        }
        repeat(12) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            Thread.sleep(40)
        }
    }

    private fun shoot(name: String) {
        val bmp = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun top(tag: String, tab: Int, name: String, setup: () -> Unit) {
        setup()
        Lang.choose(tag)
        SystemUi.tab = tab
        content { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SystemScreen() } }
        shoot(name)
    }

    private fun bottom(tag: String, tab: Int, name: String, setup: () -> Unit) {
        setup()
        Lang.choose(tag)
        SystemUi.tab = tab
        content { SystemBottomView() }
        shoot(name)
    }

    @Test fun memory() = top("en", SystemUi.MEMORY, "system-memory-en") { fakeMemory() }
    /** The page on what a handheld really said (src/test/resources/memory): each app's share. */
    @Test fun memoryMeasured() = top("en", SystemUi.MEMORY, "system-memory-measured-en") { measured() }
    @Test fun memoryMeasuredArabic() = top("ar", SystemUi.MEMORY, "system-memory-measured-ar") { measured() }
    @Test fun memoryMeasuredCore() = bottom("en", SystemUi.MEMORY, "system-memory-measured-core-en") { measured(); MemoryPage.focused = MemoryMap.KERNEL }
    @Test fun memoryNotMeasured() = top("en", SystemUi.MEMORY, "system-memory-unmeasured-en") { measured { ps -> ps.map { it.copy(fairKb = null) } } }

    private fun measured(size: ((List<ProcLine>) -> List<ProcLine>)? = null) {
        fakeMemory()
        val parts = javaClass.classLoader!!.getResource("memory/android16-swap.txt")!!.readText().split(Regex("(?m)^== ")).drop(1).associate { it.substringBefore('\n') to it.substringAfter('\n') }
        val mem = MemoryMap.parseMemInfo(parts.getValue("mem"))!!
        val ps = MemoryMap.parsePs(parts.getValue("ps"))
        val shares = io.github.zahakj.tandem.MemoryShares.run { of(parse(parts.getValue("dump"))!!, parseSwap(parts.getValue("swap")), mem, ps, 0) }
        val apps = io.github.zahakj.tandem.MemoryShares.fit(MemoryMap.group((size ?: shares::now)(ps), MemoryMap.parseLru(parts.getValue("lru"))), mem)
        MemoryPage.info = mem
        MemoryPage.rows = apps.map { a -> MemRow(a, when (a.pkg) { MemoryMap.NATIVE, MemoryMap.KERNEL -> null; "io.github.zahakj.tandem" -> "Tandem"; "com.android.systemui" -> "System UI"; else -> "App " + a.pkg.substringAfterLast(".n") }, null, null, false, MemoryMap.guard(a, "io.github.zahakj.tandem", emptySet(), null), false) }
        MemoryPage.bulk = emptyList()
    }
    @Test fun memoryArabic() = top("ar", SystemUi.MEMORY, "system-memory-ar") { fakeMemory() }
    @Test fun storage() = top("en", SystemUi.STORAGE, "system-storage-en") { fakeStorage() }
    @Test fun storageArabic() = top("ar", SystemUi.STORAGE, "system-storage-ar") { fakeStorage() }
    @Test fun storageFolder() = top("en", SystemUi.STORAGE, "system-storage-folder-en") {
        fakeStorage(); StoragePage.stack.add(StorageView.Folder(StorageProbe.rel(Library.romsDir) ?: "ROMs"))
    }
    @Test fun storageCaches() = top("en", SystemUi.STORAGE, "system-storage-caches-en") { fakeStorage(); StoragePage.stack.add(StorageView.Caches(false)) }

    /**
     * Y on a Vita installer in Download: the menu as the app root draws it, above the blurred screen (it used to be
     * composed inside the screen and blurred with it, leaving only the dim).
     */
    private fun storageMenu(tag: String, name: String, largest: Boolean) {
        fakeStorage()
        val files = listOf("Persona 4 Golden.pkg" to 3_400L, "LittleBigPlanet.vpk" to 1_900L, "Tearaway.pkg" to 2_600L)
        for ((n, m) in files) {
            val f = File(StorageProbe.file("Download"), n)
            f.parentFile!!.mkdirs()
            RandomAccessFile(f, "rw").use { it.setLength(m * mb) }
        }
        StoragePage.stack.add(if (largest) StorageView.Largest else StorageView.Folder("Download"))
        val rel = "Download/Persona 4 Golden.pkg"
        StoragePage.menu = StorageEntry(
            "file:$rel", "Persona 4 Golden.pkg", "PKG", 3_400 * mb, Palette.Sky, Glyph.Text, rel = rel, modified = System.currentTimeMillis() - 3L * 86_400_000,
        )
        Lang.choose(tag)
        SystemUi.tab = SystemUi.STORAGE
        Nav.route = Route.Tool(SystemUi.ID)
        try {
            content {
                Box(Modifier.fillMaxSize().menuBackdrop()) {
                    CompositionLocalProvider(LocalBehindMenus provides true) { Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SystemScreen() } }
                }
                StorageMenu()
            }
            shoot(name)
        } finally { StoragePage.menu = null; Nav.route = Route.Home }
    }

    @Test fun storageMenu() = storageMenu("en", "system-storage-menu-en", largest = false)
    @Test fun storageMenuArabic() = storageMenu("ar", "system-storage-menu-ar", largest = false)
    @Test fun storageMenuLargest() = storageMenu("en", "system-storage-menu-largest-en", largest = true)

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun memoryBottomApp() = bottom("en", SystemUi.MEMORY, "system-memory-bottom-app-en") { fakeMemory(); MemoryPage.focused = "dev.eden.eden_emulator" }

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun memoryBottomLocked() = bottom("en", SystemUi.MEMORY, "system-memory-bottom-locked-en") { fakeMemory(); MemoryPage.focused = "com.android.systemui" }

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun memoryBottom() = bottom("en", SystemUi.MEMORY, "system-memory-bottom-en") { fakeMemory(); MemoryPage.focused = null }

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun storageBottom() = bottom("en", SystemUi.STORAGE, "system-storage-bottom-en") { fakeStorage() }

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun storageBottomEntry() = bottom("en", SystemUi.STORAGE, "system-storage-bottom-entry-en") {
        fakeStorage()
        val roms = StorageProbe.rel(Library.romsDir) ?: "ROMs"
        StoragePage.focused = StorageEntry("dir:$roms/ps2", "ps2", "Games", 62 * gb, Palette.Mint, Glyph.Folder, rel = "$roms/ps2", isDir = true, modified = System.currentTimeMillis() - 9L * 86_400_000)
    }

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun storageBottomArabic() = bottom("ar", SystemUi.STORAGE, "system-storage-bottom-ar") { fakeStorage() }

    /** The Monitor tab's bottom screen (a live glance at memory, the biggest apps and storage), over a bright, busy wallpaper. */
    private fun monitorBottom(tag: String, name: String) {
        fakeMemory()
        MonitorDemo.snap = io.github.zahakj.tandem.monitor.Snapshot()
        MonitorDemo.disk = 61 * gb to 238 * gb
        try {
            Lang.choose(tag)
            SystemUi.tab = SystemUi.MONITOR
            content { Box(Modifier.fillMaxSize()) { BusyWall(); SystemBottomView() } }
            shoot(name)
        } finally { MonitorDemo.snap = null; MonitorDemo.disk = null }
    }

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun monitorBottom() = monitorBottom("en", "system-monitor-bottom-en")

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun monitorBottomArabic() = monitorBottom("ar", "system-monitor-bottom-ar")

    @Config(qualifiers = "w1080dp-h1240dp-port-mdpi")
    @Test fun memoryBottomBusy() {
        fakeMemory(); MemoryPage.focused = null
        Lang.choose("en")
        SystemUi.tab = SystemUi.MEMORY
        content { Box(Modifier.fillMaxSize()) { BusyWall(); SystemBottomView() } }
        shoot("system-memory-bottom-busy-en")
    }
}
