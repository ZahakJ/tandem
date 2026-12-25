package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.data.GridShown
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import java.util.concurrent.CountDownLatch

/**
 * A cold start with storage that answers late, and games with several pictures each: a small icon picked in the details
 * and a scan of the box, which is the cover chosen. The cover a game had last time is the first one drawn, and it stays.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-mdpi")
class CoverStartShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "covers").apply { mkdirs() } }

    /** The covers asked for, in order: the block and size, and the picture. */
    private val asked = java.util.Collections.synchronizedList(ArrayList<Pair<String, String>>())
    private var on by mutableStateOf(false)
    private val pictures = java.util.concurrent.Executors.newFixedThreadPool(4) { r -> Thread(r).apply { isDaemon = true } }.asCoroutineDispatcher()

    private fun picture(f: File, w: Int, h: Int, color: Int): File {
        f.parentFile!!.mkdirs()
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); b.eraseColor(color)
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
        return f
    }

    private fun several() {
        val roms = File(dir, "roms")
        val updates = HashMap<String, (io.github.zahakj.tandem.data.GameMeta) -> io.github.zahakj.tandem.data.GameMeta>()
        Libraries.all = Libraries.all.orEmpty().map { lib ->
            lib.games.forEachIndexed { i, g ->
                val media = File(roms, "downloaded_media/${lib.platform.id}")
                val icon = picture(File(media, "icon/${g.stem}.png"), 96, 134, 0xFF803020.toInt() + i * 0x1000)
                picture(File(media, "box2dfront/${g.stem}.png"), 600, 840, 0xFF206080.toInt() + i * 0x1000)
                updates[g.key] = { it.copy(box = icon.path) }
            }
            PlatformLibrary(lib.platform, lib.games, ArtIndex(listOf(lib.platform.id), false, listOf(roms), roms))
        }
        Store.updateAll(updates)
    }

    /** The pictures load on threads of their own, so a slow storage holds up the reading of the lists alone. */
    private fun loader() {
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(ctx).dispatcher(pictures).eventListener(object : coil.EventListener {
                override fun onStart(request: coil.request.ImageRequest) {
                    val key = request.memoryCacheKey?.key ?: return
                    val file = request.data as? File ?: return
                    if (key.startsWith("cover:")) asked += file.nameWithoutExtension + " " + key.substringAfterLast(':').substringBefore('#') to file.path
                }
            }).build(),
        )
    }

    private fun field(name: String) = CoverArts::class.java.getDeclaredField(name).apply { isAccessible = true }

    /** As Tandem starts: nothing in memory, the lists from the disk. */
    private fun cold() {
        for (n in listOf("known", "last", "sizes")) (field(n).get(CoverArts) as MutableMap<*, *>).clear()
        field("warmedFor").set(CoverArts, null)
        // A write the test before never got to.
        field("saveDue").set(CoverArts, false)
        field("file").set(CoverArts, null); CoverArts.load(ctx)
        assertEquals(File(ctx.filesDir, "covers.tsv").isFile, (field("last").get(CoverArts) as Map<*, *>).isNotEmpty())
        loader()
    }

    private fun frames(n: Int, pause: Long = 4) = repeat(n) {
        Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); ShadowSystemClock.advanceBy(Duration.ofMillis(16))
        Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(pause)
    }

    private fun start(layout: String) {
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().library()
        several()
        File(ctx.filesDir, "covers.tsv").delete()
        cold()
        Lang.choose("en")
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = layout)) }
        IconGrid.openFolder = null; FolderPopup.close()
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Themes.Driver()
                if (on) SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
            }
        }
    }

    private fun check(layout: String, name: String = layout, before: () -> Unit = {}, open: () -> Unit = { on = true }, shut: () -> Unit = { on = false }) {
        start(layout)
        before()
        // Once, so there is a last time; and what it ended on.
        open(); frames(200, 10)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5)); frames(30, 10)
        val chosen = HashMap<String, String>()
        synchronized(asked) { for ((block, path) in asked) chosen[block] = path }
        val games = Libraries.games.associateBy { it.stem }
        assertTrue("$layout: every cover is the box in the details: ${chosen.size} $chosen", chosen.any { (block, path) -> games[block.substringBeforeLast(' ')]?.meta?.box != path })
        SettingsClarityShot.picture(rule.activity).let { b -> File(dir, "$name-first.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }
        val kept = File(ctx.filesDir, "covers.tsv")
        for (i in 0 until 100) { if (kept.isFile) break; Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)); Thread.sleep(50) }
        assertTrue("$layout: the covers were not kept (${field("file").get(CoverArts)}, ${(field("last").get(CoverArts) as Map<*, *>).size} lists)", kept.isFile)
        shut(); frames(60)
        cold(); asked.clear()

        val free = CountDownLatch(1)
        repeat(160) { CoroutineScope(Dispatchers.IO).launch { free.await() } }
        open(); frames(60, 8)
        val soon = synchronized(asked) { asked.toList() }
        val picture = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        free.countDown(); frames(200, 10)
        val all = synchronized(asked) { asked.toList() }
        File(dir, "$name.txt").writeText(all.joinToString("\n") { "${it.first}  ${it.second}" })
        val changed = all.groupBy({ it.first }, { it.second }).filterValues { it.distinct().size > 1 }
        assertTrue("$layout: covers that changed: $changed", changed.isEmpty())
        assertTrue("$layout: no covers before the lists were read", soon.isNotEmpty())
        val wrong = soon.filter { (block, path) -> chosen[block]?.let { it != path } == true }
        assertTrue("$layout: not last time's cover: $wrong", wrong.isEmpty())
        IconGrid.openFolder = null
    }

    @Test fun gridFolder() {
        var id: String? = null
        check("grid", "folder", before = {
            on = true
            frames(60)
            id = IconGridStore.createFolder("Games", Libraries.games.take(14).map { "game:${it.key}" }, null, GridShown(emptyList(), emptySet(), 4), 0)
            frames(30)
        }, open = { IconGrid.openFolder = id }, shut = { IconGrid.openFolder = null })
    }
    @Test fun gridHome() = check("grid", before = { IconGridStore.createFolder("One", listOf("game:${Libraries.games.first().key}"), null, GridShown(emptyList(), emptySet(), 4), 0); for (g in Libraries.games.take(6)) IconGridStore.add("game:${g.key}", false) })
    /** These homes open on their systems: a system's games, first opened. */
    private fun system(layout: String) = check(layout, before = { on = true; frames(80) }, open = { Nav.goNow(Route.System("snes")) }, shut = { Nav.back() })
    @Test fun shelves() = system("shelves")
    @Test fun carousel() = system("carousel")
    @Test fun library() = system("library")

    /** New art for a cover that shows: it comes in over the old one, never through the dark. */
    @Test fun newArtComesInWithoutDimming() {
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().library()
        val g = Libraries.games.first { it.platform.id == "snes" }
        val old = picture(File(dir, "one/old.png"), 600, 600, 0xFFC80000.toInt())
        val new = picture(File(dir, "one/new.png"), 600, 600, 0xFF00C800.toInt())
        Store.updateAll(mapOf(g.key to { m -> m.copy(box = old.path, hero = null, titleScreen = null, screenshot = null) }))
        cold()
        coil.Coil.setImageLoader(coil.ImageLoader.Builder(ctx).build())
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme { Box(Modifier.fillMaxSize().background(Color.Black)) { Box(Modifier.padding(20.dp).size(300.dp)) { GameCover(g) } } } }
        fun light(): Pair<Int, Int> { val b = SettingsClarityShot.picture(rule.activity); val c = b.getPixel(170, 170); b.recycle(); return (c shr 16 and 255) to (c shr 8 and 255) }
        for (i in 0 until 40) { frames(10, 10); if (light() == 200 to 0) break }
        assertEquals(200 to 0, light())
        Store.updateAll(mapOf(g.key to { m -> m.copy(box = new.path) }))
        val seen = ArrayList<Pair<Int, Int>>()
        repeat(80) { frames(1, 10); seen += light() }
        assertEquals(200 to 0, seen.first())
        assertEquals(200, seen.last().second)
        assertTrue("$seen", seen.all { it.first + it.second >= 185 })
        assertTrue("no fade at all: $seen", seen.any { it.first in 20..180 })
    }
}
