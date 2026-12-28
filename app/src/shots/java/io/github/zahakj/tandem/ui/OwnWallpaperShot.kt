package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.AnimatedImageDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A wallpaper of your own (OwnWallpaper.kt), in Tandem itself. The browser offers pictures, GIFs and videos together
 * and nothing Tandem can't show; the one picked is copied and is the screen's wallpaper; settings search finds the
 * rows by what people would type; and a GIF is read as frames that play, on both screens, and stands still when a
 * video would. Pictures: <shots>/ownwallpaper/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class OwnWallpaperShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "ownwallpaper").apply { mkdirs() } }

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun picture(save: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$save.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    /** A GIF of two frames, one red and one blue, a tenth of a second each, looping. */
    private fun gif(f: File, frames: Int = 2): File {
        fun u(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
        var bytes = "GIF89a".toByteArray() + u(2, 0, 2, 0, 0x80, 0, 0) + u(0xFF, 0, 0, 0, 0, 0xFF)
        if (frames > 1) bytes += u(0x21, 0xFF, 0x0B) + "NETSCAPE2.0".toByteArray() + u(3, 1, 0, 0, 0)
        val data = listOf(u(3, 0x04, 0x08, 0x14, 0), u(3, 0x4C, 0x98, 0x14, 0))
        for (i in 0 until frames) bytes += u(0x21, 0xF9, 4, 0, 10, 0, 0, 0) + u(0x2C, 0, 0, 0, 0, 2, 0, 2, 0, 0) + u(2) + data[i % 2]
        f.writeBytes(bytes + u(0x3B))
        return f
    }

    private fun png(f: File, a: Int, b: Int): File {
        val bmp = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawRect(0f, 0f, 640f, 360f, Paint().apply { shader = LinearGradient(0f, 0f, 640f, 360f, a, b, Shader.TileMode.CLAMP) })
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return f
    }

    private fun start(lang: String) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(lang)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, reduceMotion = false, look = it.look.copy(homeLayout = "grid", wallTop = "theme", wallBottom = "theme")) }
        wallpaperDir.deleteRecursively()
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close(); IconGrid.openFolder = null; TextEntry.request = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 960.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1); found = rememberSettingsHits() } } }
                    }
                    Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(5000)
    }

    /** What settings search can find, as Tandem has it now. */
    private var found: List<Hit> = emptyList()

    /** The moving pictures on screen now. */
    private fun moving(): List<AnimatedImageDrawable> {
        val out = ArrayList<AnimatedImageDrawable>()
        fun walk(v: View) {
            if (v is ImageView) (v.drawable as? AnimatedImageDrawable)?.let(out::add)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(rule.activity.window.decorView)
        return out
    }

    /**
     * Wait for work on other threads (a copy, a file being read), up to [seconds] by the computer's own clock: that work
     * takes real time, however far the test's clock has gone. Fails with [what] and what there was instead ([now]).
     */
    private fun until(what: String, seconds: Int = 30, now: () -> Any? = { null }, done: () -> Boolean) {
        val began = System.nanoTime()
        while (!done()) {
            if (System.nanoTime() - began > seconds * 1_000_000_000L) throw AssertionError("$what: not within $seconds seconds" + (now()?.let { ", but $it" } ?: ""))
            Thread.sleep(50)
            settle(200)
        }
    }

    private fun pick(lang: String) {
        start(lang)
        val from = File(dir, "from-$lang").apply { deleteRecursively(); mkdirs() }
        png(File(from, "Lake at dawn.png"), 0xFF2B5876.toInt(), 0xFF4E4376.toInt())
        gif(File(from, "Fireflies.gif"))
        File(from, "Rainy window.mp4").writeBytes(ByteArray(2_000_000) { (it % 97).toByte() })
        File(from, "Old phone clip.mov").writeBytes(ByteArray(64))
        File(from, "Portrait.heic").writeBytes(ByteArray(64))
        val ctx = rule.activity
        rule.runOnUiThread { pickWallpaper(ctx, ScreenSlot.Bottom) }
        settle()
        assertNotNull("the browser opens", PictureBrowser.ask)
        assertTrue(PictureBrowser.ask!!.wallpaper)
        assertEquals(Tx.s(R.string.look_wall_own_title), PictureBrowser.ask!!.title)
        rule.runOnUiThread { PictureBrowser.dir = from; Nav.focusTick++ }
        settle(2500)
        picture("browser-$lang")
        assertEquals(
            "pictures, GIFs and videos together, and nothing Tandem can't show",
            listOf("Fireflies.gif", "Lake at dawn.png", "Rainy window.mp4"),
            PictureBrowser.list(from, video = false, newest = false, wallpaper = true).map { it.name },
        )
        // The video is picked: copied whole into the wallpapers folder, and the bottom screen's wallpaper.
        rule.runOnUiThread { PictureBrowser.pick(File(from, "Rainy window.mp4"), ctx) }
        val made = File(wallpaperDir, "Rainy window.mp4")
        until("the video is the bottom wallpaper", now = { Store.settings.look.wallBottom }) { Store.settings.look.wallBottom == "file:${made.path}" }
        assertEquals("file:${made.path}", Store.settings.look.wallBottom)
        assertEquals("the top screen keeps its own", "theme", Store.settings.look.wallTop)
        assertEquals(2_000_000L, made.length())
        assertEquals("nothing else is left in the folder", listOf("Rainy window.mp4"), wallpaperDir.list()!!.toList())
        assertEquals(Tx.s(R.string.look_wall_own_done, "Rainy window.mp4"), Toasts.message)
        // A kind Tandem can't show, handed over by Android's own picker: said, and nothing copied.
        rule.runOnUiThread { pickWallpaper(ctx, ScreenSlot.Top) }
        settle()
        rule.runOnUiThread { PictureBrowser.close(); PictureAsk.deliver(android.net.Uri.fromFile(File(from, "Old phone clip.mov"))) }
        until("it says that it can't show it", now = { Toasts.message }) { Toasts.message == Tx.s(R.string.look_wall_own_type) }
        assertEquals(Tx.s(R.string.look_wall_own_type), Toasts.message)
        assertEquals("theme", Store.settings.look.wallTop)
        assertEquals(listOf("Rainy window.mp4"), wallpaperDir.list()!!.toList())
        // Settings search finds the rows by what people type.
        val rows = setOf(Tx.s(R.string.look_wall_top), Tx.s(R.string.look_wall_bottom))
        val ranks = StringBuilder("language\ttyped\tplaces of the two wallpaper rows\tresults\n")
        val hits = found
        for (q in listOf("wallpaper", "background", "video", "gif")) {
            val all = matchHits(hits, normalize(q), 40)
            val found = all.filter { it.title in rows && it.help.orEmpty().let { h -> h == Tx.s(R.string.look_wall_top_help) || h == Tx.s(R.string.look_wall_bottom_help) } }
            assertEquals("\"$q\" finds both wallpaper rows ($lang)", 2, found.size)
            ranks.append("$lang\t$q\t${found.map { all.indexOf(it) + 1 }}\tof ${all.size}\n")
        }
        rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(wallBottom = "theme")) }; SettingsSearch.show(); SettingsSearch.query = "gif" }
        settle(2500)
        picture("search-$lang")
        File(dir, "search-$lang.tsv").writeText(ranks.toString())
        rule.runOnUiThread { SettingsSearch.close() }
        settle()
    }

    @Test fun pickAVideo() = pick("en")
    @Test fun pickAVideoArabic() = pick("ar")

    /**
     * A GIF on both screens: each plays its frames, and both stand still with Reduce motion, under a popup, and
     * inside Settings, as a video wallpaper does. A GIF of one frame is a plain picture.
     */
    @Test fun aGifMoves() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        Lang.choose("en")
        SettingsSearch.close()
        val from = File(dir, "gifs").apply { deleteRecursively(); mkdirs() }
        val two = gif(File(from, "Fireflies.gif"))
        val one = gif(File(from, "Still.gif"), frames = 1)
        assertNotNull("a GIF of two frames is read as frames that play", readMoving(two))
        assertEquals("a GIF of one frame is a plain picture", null, readMoving(one))
        Store.updateSettings { it.copy(reduceMotion = false, look = it.look.copy(wallTop = "file:${two.path}", wallBottom = "file:${two.path}")) }
        val covered = androidx.compose.runtime.mutableStateOf(false)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TandemTheme {
                Themes.Driver()
                WallpaperCover.Cover(ScreenSlot.Bottom, covered.value)
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    for (slot in ScreenSlot.entries) CompositionLocalProvider(LocalScreenSlot provides slot) {
                        Box(Modifier.width(if (slot == ScreenSlot.Top) 960.dp else 620.dp).fillMaxHeight().clipToBounds()) { Wallpaper(slot, Palette.Lavender) }
                    }
                }
            }
        }
        until("a moving picture on each screen", now = { "${moving().size} there" }) { moving().size == 2 }
        settle(1500)
        assertEquals("one on each screen", 2, moving().size)
        // A moving picture starts with its next draw.
        fun drawn(save: String = "gif-both-screens") { picture(save); settle(300); picture(save) }
        drawn()
        assertTrue("both play", moving().all { it.isRunning })
        rule.runOnUiThread { Store.updateSettings { it.copy(reduceMotion = true) } }
        settle(1500)
        assertTrue("Reduce motion: both stand still", moving().none { it.isRunning })
        rule.runOnUiThread { Store.updateSettings { it.copy(reduceMotion = false) } }
        settle(1500)
        drawn()
        assertTrue("and play again without it", moving().all { it.isRunning })
        rule.runOnUiThread { SettingsSearch.show() }
        settle(2000)
        assertTrue("under a popup: both stand still", moving().none { it.isRunning })
        rule.runOnUiThread { SettingsSearch.close() }
        settle(2000)
        drawn()
        assertTrue(moving().all { it.isRunning })
        // Something opaque fills the bottom screen: that one stands still, the other plays on.
        rule.runOnUiThread { covered.value = true }
        settle(1500)
        drawn()
        assertEquals("the covered screen stands still, the other plays", 1, moving().count { it.isRunning })
        rule.runOnUiThread { covered.value = false }
        settle(1500)
        // One frame only: nothing to play.
        rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(wallTop = "file:${one.path}", wallBottom = "file:${one.path}")) } }
        settle(4000)
        drawn("gif-one-frame")
        assertFalse("a still GIF plays nothing", moving().any { it.isRunning })
    }
}
