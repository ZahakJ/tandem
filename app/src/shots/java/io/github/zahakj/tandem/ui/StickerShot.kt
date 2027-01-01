package io.github.zahakj.tandem.ui

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.GridSpan
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetPlace
import io.github.zahakj.tandem.data.WidgetStore
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import io.github.zahakj.tandem.data.WidgetSize

/** Stickers on the grid home: a cut-out picture as a tile (the best one could do before), and with no tile. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class StickerShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "stickers").apply { mkdirs() }

    private fun settle(ms: Int) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 16) {
            Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(16)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16)); rule.waitForIdle()
            if (it % 6 == 0) Thread.sleep(8)
        }
    }

    private fun picture(name: String) = File(dir, "$name.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }

    /** How much of the figure's hat is seen in a picture of the film. */
    private fun hat(f: File): Int {
        val b = android.graphics.BitmapFactory.decodeFile(f.path)
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        fun near(a: Int, b: Int) = kotlin.math.abs(a - b) < 10
        return px.count { near(it shr 16 and 0xFF, 0x6C) && near(it shr 8 and 0xFF, 0x5C) && near(it and 0xFF, 0xE7) }
    }

    /** A little figure of our own in big pixels, nothing behind it. */
    private fun figure(): File {
        val rows = listOf("...bbbb...", "..bbbbbb..", "..wdwwdw..", "..wwwwww..", "...wrrw...", "..mmmmmm..", ".wmmmmmmw.", ".w.mmmm.w.", "...dd.dd..", "..ddd.ddd.")
        val ink = mapOf('b' to 0xFF6C5CE7, 'w' to 0xFFFFE3C7, 'd' to 0xFF2D2A4A, 'r' to 0xFFE17070, 'm' to 0xFF55C7A5)
        val px = 40
        val bmp = android.graphics.Bitmap.createBitmap(rows[0].length * px, rows.size * px, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        for ((y, r) in rows.withIndex()) for ((x, k) in r.withIndex()) ink[k]?.let { v ->
            c.drawRect(x * px.toFloat(), y * px.toFloat(), (x + 1) * px.toFloat(), (y + 1) * px.toFloat(), android.graphics.Paint().apply { color = v.toInt() })
        }
        return File(rule.activity.filesDir, "figure.png").also { f -> f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test fun onTheGrid() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(watchFolders = false, welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = it.look.copy(homeLayout = "grid", gridScroll = "horizontal", gridRows = 3, oneRow = null)) }
        Toasts.message = null
        val fig = figure()
        val mine = listOf(
            Widget("sticker-a", "sticker", WidgetSize.Wide, WidgetPlace.Grid, mapOf("file" to fig.path)),
            Widget("sticker-b", "sticker", WidgetSize.Small, WidgetPlace.Grid, mapOf("shape" to "star", "tilt" to "left")),
            Widget("sticker-c", "sticker", WidgetSize.Small, WidgetPlace.Grid, mapOf("shape" to "heart", "tilt" to "right")),
            Widget("sticker-d", "sticker", WidgetSize.Small, WidgetPlace.Grid, mapOf("shape" to "pip")),
            // Its picture is gone: the drawing stands in.
            Widget("sticker-e", "sticker", WidgetSize.Small, WidgetPlace.Grid, mapOf("file" to "/nowhere/gone.png", "shape" to "leaf")),
        )
        val keys = mine.map { GridWidgets.key(it.id) }
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2.3f, 1f)) {
                Themes.Driver()
                SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
            }
        }
        rule.runOnUiThread { IconGridStore.update { IconGridConfig(lanes = 3) } }
        settle(2500); picture("before")
        rule.runOnUiThread {
            WidgetStore.updateWidgets { mine }
            IconGridStore.update { IconGridConfig(order = listOf(keys[0], "", keys[1], "", "", keys[2], keys[3], keys[4]), lanes = 3, added = keys, spans = mapOf(keys[0] to GridSpan(2, 2))) }
        }
        settle(1500)
        rule.runOnUiThread { FocusMemory.remember(Route.Home.key, "s:snes"); Nav.focusTick++ }
        settle(2000); picture("after")
        assertTrue("on the grid", keys.all { it in SwapFx.tiles })
        rule.runOnUiThread { FocusMemory.remember(Route.Home.key, keys[0]); Nav.focusTick++ }
        settle(1200); picture("highlighted")
        // A makes it hop: filmed, thirty pictures a second, with a rest before and after.
        val film = File(dir, "film").apply { mkdirs() }
        var n = 0
        fun roll(frames: Int) = repeat(frames) { settle(32); picture("film/%03d".format(n++)) }
        roll(6)
        for (down in listOf(true, false)) rule.runOnUiThread {
            rule.activity.dispatchKeyEvent(android.view.KeyEvent(if (down) android.view.KeyEvent.ACTION_DOWN else android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_DPAD_CENTER))
        }
        roll(30)
        assertTrue("it hopped", film.listFiles()!!.map { it.readBytes().contentHashCode() }.distinct().size > 6)
        // Smaller in the air (0.86 each way), but never cut off by its card or under its ring.
        val hats = film.listFiles()!!.sortedBy { it.name }.map { hat(it) }
        assertTrue("the hat is whole all the way: $hats", hats[0] > 1000 && hats.min() > hats[0] * 0.725f)
    }
}
