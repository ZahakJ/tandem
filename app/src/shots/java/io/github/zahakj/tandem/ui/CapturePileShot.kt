package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.OwnData
import io.github.zahakj.tandem.data.OwnStatus
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.SearchFilter
import io.github.zahakj.tandem.data.Store
import androidx.compose.ui.layout.boundsInRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The player's own captures as a small pile on a game's details: before and after, three and one, a game without any,
 * and the album a tap opens. captures/<what>-<language>.png; only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class CapturePileShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "captures").apply { mkdirs() } }
    private lateinit var tag: String

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun save(name: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    private val games: List<Game> get() = Libraries.games

    private fun open(tag: String, layout: String = "shelves") {
        this.tag = tag
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = layout)) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null; SearchState.filter = SearchFilter()
        while (Nav.back()) Unit
        Nav.search = false; Nav.route = Route.Home
        Nav.focusTick++
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 960.toDp() }).height(with(d) { 540.toDp() }).clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { if (Store.settings.look.swapScreens) BottomContent() else Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { if (Store.settings.look.swapScreens) Box(Modifier.fillMaxSize()) { Main(1) } else BottomContent() } } }
                }
            }
        }
        settle(5000)
    }

    private val storage = Gallery.storage

    @org.junit.After fun putBack() { Gallery.storage = storage; GalleryUi.landAlbum = null; ScreenRoles.hasBottom = true; ScreenRoles.bottomShowing = false; Store.updateSettings { it.copy(look = it.look.copy(swapScreens = false)) } }

    /** [n] captures of [g] where Tandem's own land, each a picture of its own; the last is the newest. */
    private fun shoot(root: File, g: Game, n: Int) {
        val to = File(root, "ROMs/screenshots").apply { mkdirs() }
        repeat(n) { i ->
            val b = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b)
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 360f, android.graphics.Color.HSVToColor(floatArrayOf(40f + i * 95f, 0.5f, 1f)), android.graphics.Color.HSVToColor(floatArrayOf(80f + i * 95f, 0.7f, 0.5f)), android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 640f, 360f, p); p.shader = null
            p.color = android.graphics.Color.HSVToColor(floatArrayOf(110f + i * 95f, 0.6f, 0.35f)); c.drawCircle(200f + i * 90f, 420f, 230f, p)
            p.color = android.graphics.Color.WHITE; c.drawCircle(480f - i * 60f, 90f, 34f, p)
            val f = File(to, "${g.title} ${i + 1}.png")
            f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            f.setLastModified(1_700_000_000_000 + i * 60_000L)
        }
    }

    private fun piles() = rule.onAllNodes(androidx.compose.ui.test.hasTestTag("capture-pile"), useUnmergedTree = true)

    private fun tour(tag: String) {
        val root = File(rule.activity.cacheDir, "storage").apply { deleteRecursively(); mkdirs() }
        Gallery.storage = { root }
        open(tag)
        val (three, one, none) = games
        shoot(root, three, 4); shoot(root, one, 1)
        Gallery.version++
        fun show(g: Game, name: String) { rule.runOnUiThread { Selection.current = Selected.GameItem(g) }; settle(3000); save(name) }
        show(three, "before")
        assertEquals("a Tandem from before keeps its details as they were", 0, piles().fetchSemanticsNodes().size)
        rule.runOnUiThread { updateLook { it.copy(capturePile = true) } }
        settle(3000)
        show(three, "after")
        assertEquals(1, piles().fetchSemanticsNodes().size)
        assertEquals("the newest three", listOf(4, 3, 2).map { "${three.title} $it.png" }, OwnCaptures.byGame.getValue(three.key).map { it.name })
        show(one, "one"); assertEquals(1, piles().fetchSemanticsNodes().size)
        show(none, "none"); assertEquals("no captures, no pile", 0, piles().fetchSemanticsNodes().size)
        // The guard against a double press counts from a clock that has only just begun here.
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(2))
        rule.runOnUiThread { openCaptures(three) }
        settle(4000); save("album")
        assertEquals("the Gallery is on the game's own album", io.github.zahakj.tandem.data.GalleryTimeline.gameAlbum(three.key), GalleryUi.album)
    }

    /** The grid and one row have a details page of their own; the pile is on both. */
    @Test fun homes() {
        val root = File(rule.activity.cacheDir, "storage").apply { deleteRecursively(); mkdirs() }
        Gallery.storage = { root }
        open("en", "grid")
        val g = games.first()
        shoot(root, g, 4); Gallery.version++
        for ((name, row) in listOf("grid" to null, "row" to io.github.zahakj.tandem.data.OneRow.SHOWCASE)) for (on in listOf(false, true)) {
            rule.runOnUiThread { updateLook { it.copy(oneRow = row, gridRows = if (row == null) 3 else 1, gridScroll = "horizontal", capturePile = on) }; Selection.current = Selected.GameItem(g) }
            settle(4000); save(if (on) "after-$name" else "before-$name")
            assertEquals("$name, $on", if (on) 1 else 0, piles().fetchSemanticsNodes().size)
            if (on) clear(name, 960f, 1580f)
        }
    }

    /** The prints as they are drawn have at least [least] dp to each edge of their screen, from [left] to [right] px. */
    private fun clear(name: String, left: Float, right: Float, least: Float = 18f) {
        val r = piles().fetchSemanticsNodes().single().boundsInRoot
        val dp = 369f / 320f
        assertTrue("$name: $r", (right - r.right) / dp >= least && (r.left - left) / dp >= least && r.top / dp >= least)
    }

    /** With the screens swapped the details are on the wide one; the pile is as clear there, and as on one screen there are no details, no pile either. */
    @Test fun screens() {
        val root = File(rule.activity.cacheDir, "storage").apply { deleteRecursively(); mkdirs() }
        Gallery.storage = { root }
        for (layout in listOf("shelves", "grid")) {
            if (layout == "shelves") open("en", layout) else rule.runOnUiThread { updateLook { it.copy(homeLayout = layout, swapScreens = false) } }
            val g = games.first()
            shoot(root, g, 4); Gallery.version++
            rule.runOnUiThread { ScreenRoles.bottomShowing = true; updateLook { it.copy(oneRow = null, capturePile = true, swapScreens = true) } }
            // The home on its new screen says what it highlights first.
            settle(4000); rule.runOnUiThread { Selection.current = Selected.GameItem(g) }
            settle(4000); save("swapped-$layout")
            clear("swapped, $layout", 0f, 960f)
        }
        rule.runOnUiThread { ScreenRoles.bottomShowing = false; ScreenRoles.hasBottom = false; updateLook { it.copy(swapScreens = false) } }
        settle(3000); save("one-screen")
    }

    @Test fun english() = tour("en")
    @Test fun arabic() = tour("ar")
}
