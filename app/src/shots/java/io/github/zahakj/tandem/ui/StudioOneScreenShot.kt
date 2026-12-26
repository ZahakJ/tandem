package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Make it yours on a handheld with one screen, and on one whose other screen an app has: the home and its options are
 * both on the one there is, whole, at every size and shape.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1720dp-h1100dp-land-mdpi")
class StudioOneScreenShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "one").apply { mkdirs() } }

    /** A screen in dp at two pixels each, and the text size. */
    private data class Size(val w: Int, val h: Int, val font: Float = 1f) { override fun toString() = "${w}x$h" + if (font == 1f) "" else "-large" }
    private val sizes = listOf(Size(640, 480), Size(640, 480, 1.3f), Size(540, 540), Size(620, 540, 1.3f), Size(640, 360), Size(640, 360, 1.3f), Size(854, 480))
    private var size by mutableStateOf(sizes[0])
    private val faults = ArrayList<String>()
    private val sheet = ArrayList<Pair<String, Bitmap>>()

    private fun settle(ms: Int = 1200) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(6) }
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = n.children.flatMap { listOf(it) + all(it) }
    private fun tag(n: SemanticsNode): String? = n.config.getOrNull(SemanticsProperties.TestTag)

    /** A picture, and what is wrong: [want] words that have to be read, and every tile whole. */
    private fun look(name: String, tiles: Boolean = true) {
        settle()
        val full = SettingsClarityShot.picture(rule.activity)
        val w = size.w * 2; val h = size.h * 2
        sheet += "$size $name" to Bitmap.createBitmap(full, 0, 0, w, h)
        full.recycle()
        val root = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        fun whole(n: SemanticsNode): Rect = root.layoutInfo.coordinates.localBoundingBoxOf(n.layoutInfo.coordinates, clipBounds = false)
        val nodes = all(root)
        val home = nodes.firstOrNull { tag(it) == StudioStep.HOME }?.let(::whole)
        // On a wide screen the options are a panel beside the home: its cells are the tiles there.
        val seen = nodes.filter { (tag(it) == PictureFit.TILE || tag(it) == "side-cell") && it.boundsInRoot.height > 1f && it.boundsInRoot.width > 1f }
        val side = Studio.side
        if (tiles && seen.isEmpty()) faults += "$size $name: no options"
        for (t in seen) {
            val r = whole(t); val b = t.boundsInRoot
            if (b.height < r.height * 0.93f) faults += "$size $name: a tile is cut, ${b.height} of ${r.height} px high"
            if (r.height < (if (side) 40 else 72) * 2 * 0.93f) faults += "$size $name: a tile is only ${r.height} px high"
            if (home != null && side && home.right > r.left + 1f && home.left < r.right - 1f) faults += "$size $name: the home (${home.left} to ${home.right}) is under the options (${r.left} to ${r.right})"
            if (home != null && !side && home.bottom > r.top + 1f) faults += "$size $name: the home (to ${home.bottom}) is under the options (from ${r.top})"
        }
    }

    private fun open(layout: String, lang: String, second: Boolean = false) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(lang)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = layout)) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); IconGrid.openFolder = null; TextEntry.request = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        ScreenRoles.hasBottom = second
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, size.font), LocalLibraryGuest provides true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.size(size.w.dp, size.h.dp).clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                }
            }
        }
        settle(5000)
    }

    private fun walk(layout: String, lang: String, which: List<Size>, second: Boolean = false) {
        open(layout, lang, second)
        for (s in which) {
            size = s
            settle(1500)
            Studio.show()
            look("parts")
            Studio.show(spot = "tiles")
            look("board")
            Studio.tapKnob("Home layout")
            look("held")
            Studio.tapB()
            Studio.show(tab = Studio.Tab.Tune)
            look("tune")
            Studio.row()?.let { Studio.tapKnob(it.en) }
            look("dial", tiles = false)
            Studio.tapB()
            Studio.show(tab = Studio.Tab.Discover); look("discover")
            Studio.show(tab = Studio.Tab.Setups); look("setups")
            Studio.show(tab = Studio.Tab.Share); look("share")
            Store.updateSettings { it.copy(look = it.look.copy(accent = if (it.look.accent == null) "#FF8866" else null)) }
            Studio.close(); settle(2500)
            look("leave", tiles = false)
            if (!Studio.leaving) faults += "$s: no question"
            Studio.leaveWith(1)
            settle()
        }
        sheetOut("$layout-$lang" + if (second) "-taken" else "")
        assertTrue(faults.distinct().joinToString("\n"), faults.isEmpty())
    }

    private fun sheetOut(name: String) {
        val cols = 9
        val rows = sheet.chunked(cols)
        val cw = 430
        val out = Bitmap.createBitmap(cols * (cw + 8) + 8, rows.sumOf { r -> r.maxOf { it.second.height * cw / it.second.width } + 30 } + 8, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        c.drawColor(0xFF101014.toInt())
        val text = android.graphics.Paint().apply { color = android.graphics.Color.WHITE; textSize = 16f; isAntiAlias = true }
        val smooth = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        var y = 8
        for (r in rows) {
            val h = r.maxOf { it.second.height * cw / it.second.width }
            r.forEachIndexed { i, (label, b) ->
                val x = 8 + i * (cw + 8)
                c.drawBitmap(b, null, android.graphics.Rect(x, y, x + cw, y + b.height * cw / b.width), smooth)
                c.drawText(label, x.toFloat(), (y + h + 17).toFloat(), text)
                File(dir, "${name}-${label.replace(' ', '-')}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                b.recycle()
            }
            y += h + 30
        }
        File(dir, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        sheet.clear()
    }

    @After fun back() { if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }; ScreenRoles.hasBottom = true; ScreenRoles.bottomTaken = false; guest?.let(io.github.zahakj.tandem.LibraryGuest::detach); Lang.choose("en") }
    private var guest: io.github.zahakj.tandem.SecondaryHomeActivity? = null

    @Test fun grid() = walk("grid", "en", sizes)
    /** An app has the other screen, under Tandem's library or over it: the options come to where the library is, and go back. */
    @Test fun anAppHasTheOtherScreen() {
        ScreenRoles.bottomTaken = true
        walk("grid", "en", listOf(sizes[0], sizes[6]), second = true)
    }

    @Test fun theOptionsFollow() {
        open("grid", "en", second = true)
        size = sizes[6]; settle(1500)
        fun here(): Boolean { settle(); return all(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()).any { (tag(it) == PictureFit.TILE || tag(it) == "side-cell") && it.boundsInRoot.height > 1f } }
        Studio.show(spot = "tiles")
        assertTrue("the other screen is Tandem's: they are there", !here())
        val offered = Studio.spots().map { it.id }
        ScreenRoles.bottomTaken = true
        assertTrue("an app was moved down", here())
        assertTrue("what the other screen offers stays on offer", Studio.spots().map { it.id } == offered)
        ScreenRoles.bottomTaken = false
        assertTrue("Tandem's again", !here())
        val a = org.robolectric.Robolectric.buildActivity(io.github.zahakj.tandem.SecondaryHomeActivity::class.java).get().also { guest = it }
        io.github.zahakj.tandem.LibraryGuest.attach(a, null)
        assertTrue("an app has the top screen, the library is down here", here())
        io.github.zahakj.tandem.LibraryGuest.detach(a)
        assertTrue("the top screen is Tandem's again", !here())
    }

    @Test fun carousel() = walk("carousel", "en", sizes.take(3))
    @Test fun consoleArabic() = walk("console", "ar", listOf(sizes[1], sizes[3], sizes[5]))
}
