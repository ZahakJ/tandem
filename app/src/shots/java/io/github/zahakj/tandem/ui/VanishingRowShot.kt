package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.ArtNames
import io.github.zahakj.tandem.data.LogoFit
import io.github.zahakj.tandem.data.Media
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Rows of the edit screen that go away when pressed (Remove on a picture's page, Reset on the logo's, Use the found
 * manual, Let Tandem choose): the highlight must land on a row that is there, and the D-pad must move it on. It stayed
 * where Remove had been and nothing moved it, after a picture was picked and removed in one visit. Only with
 * `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class VanishingRowShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var game: Game
    private val behind = FocusRequester()

    private fun settle(ms: Long = 1500) {
        repeat((ms / 100).toInt()) {
            rule.mainClock.advanceTimeBy(100)
            // The pictures are looked up on another thread.
            Thread.sleep(8)
            rule.waitForIdle()
        }
    }

    /** One press, handed on as MainActivity does. */
    private fun press(code: Int) {
        rule.runOnUiThread {
            FocusCards.rescue(rule.activity.window.decorView.rootView)
            val now = android.os.SystemClock.uptimeMillis()
            for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                rule.activity.dispatchKeyEvent(KeyEvent(now, now, action, code, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
            }
        }
        settle()
    }

    private fun png(color: Int): ByteArray = java.io.ByteArrayOutputStream().also {
        Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    /**
     * What choosing a picture leaves behind: the game's own file, in its details and locked (Scraper.useLocal, which
     * makes a JPEG of it; the JPEG reader crashes Robolectric's Java here).
     */
    private fun pick(kind: MediaKind) {
        val f = File(Media.dirFor(game, kind).apply { mkdirs() }, ArtNames.own(game.stem, "3ds", "n3ds", false).first() + ".png")
        f.writeBytes(png(android.graphics.Color.BLUE))
        Store.update(game.key) { kind.set(it, f.path).copy(lockedFields = it.lockedFields + kind.field) }
        settle()
    }

    @Before fun open() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx)
        val n3ds = Platforms.all(ctx).first { it.id == "n3ds" }
        game = Game(n3ds, File("/sdcard/ROMs/3ds/Test Game.3ds"), "Test Game", null)
        scan()
        Lang.choose("en")
        rule.mainClock.autoAdvance = false
        GameEditor.close()
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme {
                    // As in TandemApp: a card on the page behind, and the page deaf to the D-pad while a popup is open.
                    Box(Modifier.fillMaxSize().onPreviewKeyEvent { Layers.top != null && !Layers.focusInPopup && it.isNavKey() }) {
                        FocusCard(Modifier.size(80.dp).focusRequester(behind), onClick = {}) {}
                        GameEditorOverlays()
                    }
                }
            }
        }
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        settle()
        GameEditor.edit(game)
        settle()
    }

    @After fun close() {
        File(io.github.zahakj.tandem.Library.romsDir, "downloaded_media").deleteRecursively()
        GameEditor.close(); Store.update(game.key) { io.github.zahakj.tandem.data.GameMeta() }
    }

    /** The library as a scan finds it, with [shared] pictures of the game in the art folders. */
    private fun scan(vararg shared: MediaKind) {
        for (k in shared) File(Media.dirFor(game, k).apply { mkdirs() }, "${game.stem}.png").writeBytes(png(android.graphics.Color.RED))
        Libraries.all = listOf(PlatformLibrary(game.platform, listOf(game), ArtIndex(game.platform.artIds)))
    }

    private fun openPage(section: GameEditSection, page: String): String {
        GameEditor.section = section
        GameEditor.page = page
        settle()
        return GameEditor.routeOf(game, section) + ":page:" + page
    }

    private fun at(what: String, route: String, item: String) = assertEquals(what, item, FocusMemory.holder(route))

    private fun downTo(route: String, item: String) {
        repeat(8) { if (FocusMemory.holder(route) != item) press(KeyEvent.KEYCODE_DPAD_DOWN) }
        at("on the way down", route, item)
    }

    private fun removeTwice(kind: MediaKind) {
        val route = openPage(GameEditSection.Art, GameEditPlan.slotId(kind))
        pick(kind)
        for (round in 1..3) {
            downTo(route, "remove")
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            at("$kind: Remove went away, round $round", route, "pick")
            press(KeyEvent.KEYCODE_DPAD_UP)
            at("$kind: Up, round $round", route, "results")
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            at("$kind: Down, round $round", route, "pick")
            // Undo the first time, a new picture the second.
            if (round == 1) { rule.runOnUiThread { Toasts.act() }; settle() } else pick(kind)
        }
    }

    @Test fun removeAHero() = removeTwice(MediaKind.Hero)
    /** As on the Thor: the art folder has a hero too, so nothing takes Remove's place on the page. */
    @Test fun removeAHeroOverAFolders() {
        scan(MediaKind.Hero)
        settle()
        removeTwice(MediaKind.Hero)
    }
    /** On the Thor the focus then fell to a card of the page behind, where the D-pad is ignored: a press brings it back. */
    @Test fun focusFallenBehindComesBack() {
        val route = openPage(GameEditSection.Art, GameEditPlan.slotId(MediaKind.Hero))
        downTo(route, "pick")
        rule.runOnUiThread { behind.requestFocus() }
        settle()
        assertEquals("the focus is behind the editor", null, FocusMemory.holder(route))
        press(KeyEvent.KEYCODE_DPAD_UP)
        at("back on its row", route, "pick")
        press(KeyEvent.KEYCODE_DPAD_UP)
        at("and it moves", route, "results")
    }

    /** Undo puts the very same picture back: nothing asks for it to be read again. */
    @Test fun undoKeepsThePicture() {
        val route = openPage(GameEditSection.Art, GameEditPlan.slotId(MediaKind.Hero))
        pick(MediaKind.Hero)
        val path = Store.get(game.key).hero!!
        val before = Images.stampOf(path)
        downTo(route, "remove")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(false, File(path).isFile)
        rule.runOnUiThread { Toasts.act() }
        settle()
        assertEquals(true, File(path).isFile)
        assertEquals(path, Store.get(game.key).hero)
        assertEquals(before, Images.stampOf(path))
    }

    @Test fun removeABox() = removeTwice(MediaKind.Box)
    @Test fun removeALogo() = removeTwice(MediaKind.Logo)

    @Test fun resetTheLogo() {
        val route = openPage(GameEditSection.Art, "logofit")
        for (round in 1..2) {
            Store.update(game.key) { it.copy(logoFit = LogoFit(scale = 60)) }
            settle()
            downTo(route, "reset")
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            at("Reset went away, round $round", route, "dy")
            press(KeyEvent.KEYCODE_DPAD_UP)
            at("Up, round $round", route, "dx")
            press(KeyEvent.KEYCODE_DPAD_DOWN)
        }
    }

    @Test fun forgetTheManual() {
        val route = openPage(GameEditSection.Play, "manual")
        val pdf = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "m.pdf").apply { writeText("x") }
        for (round in 1..2) {
            Store.update(game.key) { it.copy(manual = pdf.path) }
            settle()
            downTo(route, "auto")
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            at("round $round", route, "pick")
        }
    }

    @Test fun letTandemChoose() {
        GameEditor.section = GameEditSection.Art
        pick(MediaKind.Hero)
        GameEditor.chooseArt(game, MediaKind.Hero)
        settle()
        val route = "art:${game.key}:${MediaKind.Hero.name}"
        at("opens", route, "device")
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        at("beside it", route, "auto")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        at("Let Tandem choose went away", route, "device")
    }
}
